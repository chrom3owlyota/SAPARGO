package kg.attractor.sapargo.dto;

public record CancellationRulesResponse(
        int periodDays,
        int countThreshold,
        int sharePercent,
        int shareMinOrders
) {
}