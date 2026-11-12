package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.AdminBalanceOperationDetails;
import kg.attractor.sapargo.dto.AdminBalanceOperationResponse;
import kg.attractor.sapargo.dto.AdminBalanceOperationResult;
import kg.attractor.sapargo.dto.AdminDriverBalancePage;
import kg.attractor.sapargo.dto.AdminDriverBalanceResponse;
import kg.attractor.sapargo.dto.BalanceAdjustmentRequest;
import kg.attractor.sapargo.dto.BalanceTopUpRequest;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.models.enums.BalanceOperationType;

import java.time.LocalDate;
import java.util.UUID;

public interface AdminBalanceService {
    AdminDriverBalancePage search(String query, String sign, String sort, int page, int size);

    AdminDriverBalanceResponse findByDriver(UUID driverId);

    PageResponse<AdminBalanceOperationResponse> operations(UUID driverId, BalanceOperationType type, LocalDate from,
                                                           LocalDate to, int page, int size);

    AdminBalanceOperationDetails operation(UUID driverId, UUID operationId);

    AdminBalanceOperationResult topUp(UUID driverId, BalanceTopUpRequest request);

    AdminBalanceOperationResult adjust(UUID driverId, BalanceAdjustmentRequest request);
}
