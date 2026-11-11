package kg.attractor.sapargo.dto;

import java.util.List;

public record AdminBalanceOperationDetails(AdminBalanceOperationResponse operation, List<AdminActionResponse> adminActions) {
}
