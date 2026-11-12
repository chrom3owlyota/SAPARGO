package kg.attractor.sapargo.dto;

import java.util.List;

public record AdminDriverBalancePage(
        List<AdminDriverBalanceRow> items,
        int page,
        int size,
        long totalElements,
        long negativeCount
) {
}
