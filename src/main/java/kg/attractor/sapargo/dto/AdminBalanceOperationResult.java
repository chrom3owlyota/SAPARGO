package kg.attractor.sapargo.dto;

public record AdminBalanceOperationResult(
        AdminBalanceOperationResponse operation,
        AdminDriverBalanceResponse balance,
        boolean repeated
) {
}
