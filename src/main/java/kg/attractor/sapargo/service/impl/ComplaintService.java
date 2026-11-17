package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.exception.ApiException;
import org.springframework.http.HttpStatus;
import kg.attractor.sapargo.models.Complaint;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.ComplaintRepository;
import kg.attractor.sapargo.repository.PublicIdRepository;
import kg.attractor.sapargo.service.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import static kg.attractor.sapargo.service.impl.OfferMapper.*;

@Service
@Transactional(readOnly = true)
public class ComplaintService {
    private final ComplaintRepository complaints;
    private final PublicIdRepository publicIds;
    private final UserService users;
    private final OrderHistoryService orders;
    private final AdminActionService actions;
    private final NotificationService notifications;

    public ComplaintService(ComplaintRepository complaints, PublicIdRepository publicIds, UserService users, OrderHistoryService orders,
                            AdminActionService actions, NotificationService notifications) {
        this.complaints = complaints;
        this.publicIds = publicIds;
        this.users = users;
        this.orders = orders;
        this.actions = actions;
        this.notifications = notifications;
    }

    public PageResponse<AdminOrderSummaryResponse> eligible(int page, int size) {
        return orders.complaintOrders(users.getCurrentUser().getId(), page, size);
    }

    @Transactional
    public ComplaintResponse create(ComplaintRequest request) {
        User author = users.findByIdForUpdate(users.getCurrentUser().getId());
        var order = orders.complaintOrder(author.getId(), request.orderType(), request.orderId());
        if (complaints.existsByAuthor_IdAndOrderTypeAndOrderIdAndStatusNot(author.getId(), order.type(),
                order.id(), ComplaintStatus.CLOSED)) throw conflict("complaint_already_open");
        UUID other = order.customer().id().equals(author.getId()) ? order.driver().id() : order.customer().id();
        Complaint complaint = new Complaint();
        complaint.setAuthor(author);
        complaint.setSubject(users.findById(other));
        complaint.setOrderId(order.id());
        complaint.setOrderType(order.type());
        complaint.setDescription(request.description().strip());
        complaint.setReason(request.reason());
        return response(complaints.saveAndFlush(complaint));
    }

    public PageResponse<ComplaintResponse> mine(int page, int size) {
        return toPage(complaints.findByAuthor_Id(users.getCurrentUser().getId(), pageRequest(page, size)),
                this::response);
    }

    public ComplaintResponse mine(UUID id) {
        return response(complaints.findByIdAndAuthor_Id(id, users.getCurrentUser().getId())
                .orElseThrow(OfferMapper::notFound));
    }

    public PageResponse<ComplaintResponse> queue(ComplaintStatus status, ComplaintReason reason, LocalDate date, String query,
                                                 int page, int size) {
        OffsetDateTime since = date == null ? null : date.atStartOfDay(BISHKEK).toOffsetDateTime();
        OffsetDateTime until = date == null ? null : date.plusDays(1).atStartOfDay(BISHKEK).toOffsetDateTime();
        String text = query == null ? "" : query.strip().toLowerCase(java.util.Locale.ROOT);
        if (text.length() > 100) throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        String pattern = "%" + text.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        return toPage(complaints.queue(status, reason, since, until, pattern, pageRequest(page, size)), this::response);
    }

    public ComplaintResponse details(UUID id) {
        return response(complaints.findById(id).orElseThrow(OfferMapper::notFound));
    }

    public UUID requireReview(OrderType type, UUID orderId) {
        return complaints.findFirstByOrderTypeAndOrderIdAndStatusOrderByCreatedAtAsc(
                        type, orderId, ComplaintStatus.IN_REVIEW)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.FORBIDDEN, "complaint_review_required"))
                .getId();
    }

    @Transactional
    public ComplaintResponse review(UUID id) {
        Complaint complaint = complaints.lockById(id).orElseThrow(OfferMapper::notFound);
        if (complaint.getStatus() == ComplaintStatus.CLOSED) throw conflict("complaint_closed");
        if (complaint.getStatus() == ComplaintStatus.NEW) {
            complaint.setStatus(ComplaintStatus.IN_REVIEW);
            actions.record(users.getCurrentUser(), AdminActionType.COMPLAINT_REVIEWED, AdminTargetType.COMPLAINT,
                    "COMPLAINT", id, complaint.getAuthor().getId(), "IN_REVIEW", Map.of("status", "IN_REVIEW"));
        }
        return response(complaint);
    }

    @Transactional
    public ComplaintResponse close(UUID id, ComplaintDecision decision) {
        Complaint complaint = complaints.lockById(id).orElseThrow(OfferMapper::notFound);
        String explanation = decision.explanation().strip();
        if (complaint.getStatus() == ComplaintStatus.CLOSED) {
            if (complaint.getResult() != decision.result() || !explanation.equals(complaint.getExplanation())) {
                throw conflict("complaint_closed");
            }
            return response(complaint);
        }
        User admin = users.getCurrentUser();
        complaint.setStatus(ComplaintStatus.CLOSED);
        complaint.setResult(decision.result());
        complaint.setExplanation(explanation);
        complaint.setResolvedBy(admin);
        complaint.setResolvedAt(OffsetDateTime.now());
        var action = actions.record(admin, AdminActionType.COMPLAINT_CLOSED, AdminTargetType.COMPLAINT,
                "COMPLAINT", id, complaint.getAuthor().getId(), explanation,
                Map.of("result", decision.result().name(), "status", "CLOSED"));
        notifications.complaintResolved(complaint.getAuthor(), action);
        return response(complaint);
    }

    public void checkPhotoAccess(UUID id, UUID actorId) {
        if (actorId == null) throw notFound();
        Complaint complaint = complaints.findById(id).orElseThrow(OfferMapper::notFound);
        if (complaint.getAuthor().getId().equals(actorId)) return;
        if (users.findById(actorId).getRoles().stream().noneMatch(role -> role.getRoleName() == RoleName.ADMIN)) {
            throw notFound();
        }
    }

    @Transactional
    public Complaint lockForPhotos(UUID id, UUID actorId) {
        Complaint complaint = complaints.lockById(id).orElseThrow(OfferMapper::notFound);
        if (!complaint.getAuthor().getId().equals(actorId)) throw notFound();
        if (complaint.getStatus() != ComplaintStatus.NEW) throw conflict("complaint_photos_locked");
        return complaint;
    }

    private ComplaintResponse response(Complaint c) {
        return new ComplaintResponse(c.getId(), c.getOrderType(), c.getOrderId(), publicIds.forOrder(c.getOrderType(), c.getOrderId()), toSummary(c.getAuthor()),
                toSummary(c.getSubject()), c.getReason(), c.getDescription(), c.getStatus(), c.getResult(),
                c.getExplanation(), toBishkek(c.getCreatedAt()), toBishkek(c.getResolvedAt()));
    }
}
