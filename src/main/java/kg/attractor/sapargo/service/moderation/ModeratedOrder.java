package kg.attractor.sapargo.service.moderation;

import kg.attractor.sapargo.dto.OrderConditionsResponse;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.OrderType;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

public record ModeratedOrder(OrderType type, UUID id, String publicId, String status, OffsetDateTime createdAt,
                             OffsetDateTime updatedAt, User customer, User driver, OrderConditionsResponse conditions,
                             Map<String, UUID> entities, boolean agreed, String link, Runnable cancel) { }
