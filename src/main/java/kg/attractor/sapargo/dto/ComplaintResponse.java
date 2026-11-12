package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.*;
import java.time.OffsetDateTime;
import java.util.UUID;

public record ComplaintResponse(UUID id, OrderType orderType, UUID orderId, String orderPublicId, UserSummaryResponse author,
                                UserSummaryResponse subject, ComplaintReason reason, String description,
                                ComplaintStatus status, ComplaintResult result, String explanation,
                                OffsetDateTime createdAt, OffsetDateTime resolvedAt) {
}
