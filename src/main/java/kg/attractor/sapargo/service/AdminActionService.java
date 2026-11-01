package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.AdminActionResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.models.AdminAction;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.AdminActionType;
import kg.attractor.sapargo.models.enums.AdminTargetType;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface AdminActionService {
    java.util.Optional<AdminAction> findOrderCancellation(kg.attractor.sapargo.models.enums.OrderType type, UUID id);

    AdminAction record(User admin, AdminActionType action, AdminTargetType targetType, String targetKind,
                       UUID targetId, UUID userId, String reason, Map<String, ?> changes);

    PageResponse<AdminActionResponse> search(UUID adminId, AdminActionType action, AdminTargetType targetType,
                                             String targetKind, UUID targetId, UUID userId, int page, int size);

    List<AdminActionResponse> forTarget(AdminTargetType targetType, String targetKind, UUID targetId);

    AdminActionResponse toResponse(AdminAction action);
}
