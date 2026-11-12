package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.OrderType;

import java.util.List;
import java.util.UUID;

public record OrderHistoryResponse(
        OrderType type,
        UUID id, String publicId,
        String status,
        boolean canComplain,
        boolean cancelledByAdmin,
        String cancellationReason,
        List<StatusHistoryResponse> history
) {
}
