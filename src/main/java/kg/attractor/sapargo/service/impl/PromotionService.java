package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.PromotionResponse;
import kg.attractor.sapargo.dto.PromotionTariff;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.enums.ListingType;
import kg.attractor.sapargo.models.enums.PromotionKind;
import kg.attractor.sapargo.models.enums.PromotionStatus;
import kg.attractor.sapargo.repository.PromotionRepository;
import kg.attractor.sapargo.repository.AdminListingQueryRepository.Row;
import kg.attractor.sapargo.service.ListingAvailabilityService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static kg.attractor.sapargo.service.impl.OfferMapper.*;

@Service
@Transactional(readOnly = true)
public class PromotionService {
    private final PromotionRepository promotions;
    private final ListingAvailabilityService listings;
    private final UserService users;

    public PromotionService(PromotionRepository promotions, ListingAvailabilityService listings, UserService users) {
        this.promotions = promotions;
        this.listings = listings;
        this.users = users;
    }

    public List<PromotionTariff> tariffs() {
        return promotions.tariffs();
    }

    @Transactional
    public PromotionTariff changePrice(PromotionKind kind, BigDecimal price) {
        promotions.changePrice(kind, price);
        return new PromotionTariff(kind, price);
    }

    public OwnerView mine(ListingType type, UUID id) {
        Row row = listings.get(type, id, false);
        requireOwner(row);
        return new OwnerView(listings.available(row), promotions.forListing(type, id));
    }

    public PageResponse<PromotionResponse> queue(int page, int size, PromotionKind kind, PromotionStatus status) {
        pageRequest(page, size);
        return new PageResponse<>(promotions.queue(kind, status, size, (long) page * size),
                page, size, promotions.count(kind, status));
    }

    public List<PromotionRepository.Effect> active(ListingType type, List<UUID> ids) {
        if (ids.isEmpty() || ids.size() > 50) throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        return promotions.active(type, listings.visible(type, ids));
    }

    @Transactional
    public PromotionResponse create(ListingType type, UUID id, PromotionKind kind, BigDecimal expectedPrice) {
        Row row = listings.get(type, id, true);
        requireOwner(row);
        requireAvailable(row);
        BigDecimal price = promotions.price(kind);
        if (price.compareTo(expectedPrice) != 0) throw conflict("promotion_price_changed");
        if (promotions.inUse(type, id, kind)) throw conflict("promotion_already_requested");
        return find(promotions.create(type, id, row.authorId(), kind, price));
    }

    @Transactional
    public PromotionResponse pay(UUID id) {
        Row row = lockListing(id);
        requireOwner(row);
        requireAvailable(row);
        PromotionResponse promotion = find(id);
        if (promotion.demoPaidAt() != null) return promotion;
        if (!"AWAITING_PAYMENT".equals(promotion.status())) throw conflict("promotion_wrong_status");
        promotions.markPaid(id);
        return find(id);
    }

    @Transactional
    public PromotionResponse activate(UUID id) {
        Row row = lockListing(id);
        requireAvailable(row);
        PromotionResponse promotion = find(id);
        if ("ACTIVE".equals(promotion.status())) return promotion;
        if (!"AWAITING_ACTIVATION".equals(promotion.status())) throw conflict("promotion_wrong_status");
        promotions.activate(id, users.getCurrentUser().getId());
        return find(id);
    }

    @Transactional
    public PromotionResponse disable(UUID id) {
        lockListing(id);
        PromotionResponse promotion = find(id);
        if ("DISABLED".equals(promotion.status()) || "EXPIRED".equals(promotion.status())) return promotion;
        promotions.disable(id, users.getCurrentUser().getId());
        return find(id);
    }

    @Transactional
    public void listingRemoved(ListingType type, UUID id, UUID admin) {
        promotions.disableForListing(type, id, admin);
    }

    private Row lockListing(UUID requestId) {
        PromotionResponse request = find(requestId);
        return listings.get(request.listingType(), request.listingId(), true);
    }

    private PromotionResponse find(UUID id) {
        return promotions.find(id).orElseThrow(OfferMapper::notFound);
    }

    private void requireOwner(Row row) {
        if (!row.authorId().equals(users.getCurrentUser().getId())) throw notFound();
    }

    private void requireAvailable(Row row) {
        if (!listings.available(row)) throw conflict("promotion_listing_unavailable");
    }

    public record OwnerView(boolean available, List<PromotionResponse> requests) { }
}
