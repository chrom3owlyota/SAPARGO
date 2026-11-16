package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.RoleName;

public record CancellationStatsResponse(
        RoleName role,
        long agreedOrders,
        long cancelledOrders,
        int sharePercent,
        boolean thresholdExceeded
) {
}