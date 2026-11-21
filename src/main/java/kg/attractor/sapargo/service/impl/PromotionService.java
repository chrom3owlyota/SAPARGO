package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.BalanceOperation;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.*;
import kg.attractor.sapargo.repository.AdminListingQueryRepository.Row;
import kg.attractor.sapargo.service.*;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static kg.attractor.sapargo.service.impl.OfferMapper.*;

@Service
@Transactional(readOnly = true)
public class PromotionService {
    private final PromotionRepository promotions;
    private final PromotionPaymentRepository payments;
    private final ListingAvailabilityService listings;
    private final UserService users;
    private final DriverBalanceService balances;
    private final AdminActionService actions;

    public PromotionService(PromotionRepository promotions, PromotionPaymentRepository payments,
            ListingAvailabilityService listings, UserService users, DriverBalanceService balances,
            AdminActionService actions) {
        this.promotions = promotions; this.payments = payments; this.listings = listings;
        this.users = users; this.balances = balances; this.actions = actions;
    }
    public List<PromotionTariff> tariffs() { return promotions.tariffs(); }
    @Transactional
    public PromotionTariff changePrice(PromotionKind kind, BigDecimal price) {
        BigDecimal before = promotions.lockTariff(kind);
        promotions.changePrice(kind, price);
        actions.record(users.getCurrentUser(), AdminActionType.PROMOTION_TARIFF_CHANGED, AdminTargetType.PROMOTION_TARIFF,
                kind.name(), UUID.nameUUIDFromBytes(("promotion-tariff:" + kind).getBytes(StandardCharsets.UTF_8)),
                null, "PROMOTION_TARIFF_CHANGED", Map.of("price", Map.of("from", before, "to", price)));
        return new PromotionTariff(kind, price);
    }
    public OwnerView mine(ListingType type, UUID id) {
        Row row = listings.get(type, id, false); requireOwner(row);
        return new OwnerView(listings.available(row), promotions.forListing(type, id));
    }
    public PromotionResponse detail(UUID id, boolean admin) {
        PromotionResponse promotion = find(id);
        if (!admin && !promotion.ownerId().equals(users.getCurrentUser().getId())) throw notFound();
        return promotion;
    }
    public PageResponse<PromotionPaymentResponse> paymentHistory(UUID id, boolean admin, int page, int size) {
        pageRequest(page, size);
        PromotionResponse promotion = find(id);
        if (!admin && !promotion.ownerId().equals(users.getCurrentUser().getId())) throw notFound();
        return new PageResponse<>(payments.history(id, size, (long) page * size), page, size, payments.count(id));
    }
    public PageResponse<PromotionResponse> queue(PromotionKind kind, String status, int page, int size) {
        pageRequest(page, size);
        if (status != null && !Set.of("AWAITING_PAYMENT", "ACTIVE", "EXPIRED", "DISABLED").contains(status))
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        return new PageResponse<>(promotions.queue(kind, status, size, (long) page * size), page, size, promotions.count(kind, status));
    }
    public List<PromotionRepository.Effect> active(ListingType type, List<UUID> ids) {
        if (ids.isEmpty() || ids.size() > 50) throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        return promotions.active(type, listings.visible(type, ids));
    }
    @Transactional
    public PromotionResponse create(ListingType type, UUID id, PromotionKind kind, BigDecimal expectedPrice) {
        Row row = listings.get(type, id, true); requireOwner(row); requireAvailable(row);
        BigDecimal price = promotions.price(kind);
        if (price.compareTo(expectedPrice) != 0) throw conflict("promotion_price_changed");
        if (promotions.inUse(type, id, kind)) throw conflict("promotion_already_requested");
        return find(promotions.create(type, id, row.authorId(), kind, price));
    }

    @Transactional
    public PromotionPaymentResponse pay(UUID id, PromotionPaymentRequest request) {
        User owner = users.getCurrentUser();
        // Lock order: idempotency key -> listing -> promotion -> existing driver balance.
        payments.lockRequest(request.requestId());
        var prior = payments.byRequest(request.requestId());
        if (prior.isPresent()) {
            PromotionPaymentResponse saved = prior.get();
            if (!saved.ownerId().equals(owner.getId()) || !saved.promotionId().equals(id)
                    || saved.method() != request.method() || saved.requestedOutcome() != request.outcome())
                throw conflict("request_id_reused");
            return saved; // Immutable response, including original period and balance; no reactivation.
        }
        if (request.method() == PromotionPaymentMethod.BALANCE && request.outcome() != PromotionPaymentOutcome.SUCCESS)
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        PromotionResponse initial = find(id);
        if (!initial.ownerId().equals(owner.getId())) throw notFound();
        Row row = listings.get(initial.listingType(), initial.listingId(), true);
        promotions.lock(id);
        PromotionResponse promotion = find(id);
        if (promotion.demoPaidAt() != null) throw conflict("promotion_already_paid");
        if (!"AWAITING_PAYMENT".equals(promotion.status())) throw conflict("promotion_wrong_status");
        requireAvailable(row);
        if (request.outcome() == PromotionPaymentOutcome.FAILED)
            return payments.insert(promotion, owner.getId(), request, null, null);
        if (request.method() == PromotionPaymentMethod.BALANCE && !balances.canPayPromotion(owner, promotion.price()))
            return payments.insufficient(promotion, owner.getId(), request);
        BalanceOperation operation = request.method() == PromotionPaymentMethod.BALANCE
                ? balances.payPromotion(owner, promotion, request.requestId()) : null;
        if (!promotions.activateSystem(id)) throw conflict("promotion_listing_unavailable");
        promotion = find(id);
        return payments.insert(promotion, owner.getId(), request, operation == null ? null : operation.getId(),
                operation == null ? null : operation.getBalanceAfter());
    }
    @Transactional
    public List<PromotionPaymentResponse> payBatch(PromotionBatchPaymentRequest request) {
        User owner = users.getCurrentUser();
        var entries = request.items().stream().sorted(Comparator.comparing(item -> item.promotionId().toString())).toList();
        if (entries.stream().map(PromotionBatchPaymentRequest.Item::promotionId).distinct().count() != entries.size()
                || entries.stream().map(PromotionBatchPaymentRequest.Item::requestId).distinct().count() != entries.size()
                || (request.method() == PromotionPaymentMethod.BALANCE && request.outcome() != PromotionPaymentOutcome.SUCCESS))
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");

        // All keys precede all listing/promotion locks; single payments use the same lock order.
        entries.stream().map(PromotionBatchPaymentRequest.Item::requestId).sorted().forEach(payments::lockRequest);
        long existing = entries.stream().filter(item -> payments.byRequest(item.requestId()).isPresent()).count();
        if (existing != 0 && existing != entries.size()) throw conflict("request_id_reused");
        if (existing == entries.size())
            return entries.stream().map(item -> pay(item.promotionId(),
                    new PromotionPaymentRequest(item.requestId(), request.method(), request.outcome()))).toList();

        var initial = entries.stream().map(item -> find(item.promotionId())).toList();
        for (var promotion : initial) if (!promotion.ownerId().equals(owner.getId())) throw notFound();
        PromotionResponse first = initial.get(0);
        if (initial.stream().anyMatch(item -> item.listingType() != first.listingType() || !item.listingId().equals(first.listingId()))
                || initial.stream().map(PromotionResponse::kind).distinct().count() != initial.size())
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        Row row = listings.get(first.listingType(), first.listingId(), true);
        entries.forEach(item -> promotions.lock(item.promotionId()));
        requireOwner(row);
        requireAvailable(row);
        var locked = entries.stream().map(item -> find(item.promotionId())).toList();
        for (var promotion : locked) {
            if (promotion.demoPaidAt() != null) throw conflict("promotion_already_paid");
            if (!"AWAITING_PAYMENT".equals(promotion.status())) throw conflict("promotion_wrong_status");
        }
        BigDecimal total = locked.stream().map(PromotionResponse::price).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (request.method() == PromotionPaymentMethod.BALANCE && !balances.canPayPromotion(owner, total)) {
            var result = new ArrayList<PromotionPaymentResponse>();
            for (int i = 0; i < entries.size(); i++) result.add(payments.insufficient(locked.get(i), owner.getId(),
                    new PromotionPaymentRequest(entries.get(i).requestId(), request.method(), request.outcome())));
            return result;
        }
        // REQUIRED transaction: a later debit or activation failure rolls back every earlier service.
        return entries.stream().map(item -> pay(item.promotionId(),
                new PromotionPaymentRequest(item.requestId(), request.method(), request.outcome()))).toList();
    }

    @Transactional
    public PromotionResponse disable(UUID id, String reason) {
        PromotionResponse initial = find(id);
        listings.get(initial.listingType(), initial.listingId(), true); promotions.lock(id);
        PromotionResponse promotion = find(id);
        if ("DISABLED".equals(promotion.status()) || "EXPIRED".equals(promotion.status())) return promotion;
        User admin = users.getCurrentUser();
        promotions.disable(id, admin.getId(), reason.trim());
        actions.record(admin, AdminActionType.PROMOTION_DISABLED, AdminTargetType.PROMOTION, promotion.kind().name(),
                id, promotion.ownerId(), reason.trim(), Map.of("status", Map.of("from", promotion.status(), "to", "DISABLED"),
                        "listingType", promotion.listingType(), "listingId", promotion.listingId()));
        return find(id);
    }
    @Transactional
    public void listingRemoved(ListingType type, UUID id, UUID admin) { promotions.disableForListing(type, id, admin); }

    @Scheduled(initialDelay = 30_000, fixedDelay = 30_000)
    @Transactional
    public void expire() { promotions.expire(); }

    private PromotionResponse find(UUID id) { return promotions.find(id).orElseThrow(OfferMapper::notFound); }
    private void requireOwner(Row row) { if (!row.authorId().equals(users.getCurrentUser().getId())) throw notFound(); }
    private void requireAvailable(Row row) { if (!listings.available(row)) throw conflict("promotion_listing_unavailable"); }
    public record OwnerView(boolean available, List<PromotionResponse> requests) { }
}
