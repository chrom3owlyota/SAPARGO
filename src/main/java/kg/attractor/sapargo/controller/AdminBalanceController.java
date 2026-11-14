package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.AdminBalanceOperationDetails;
import kg.attractor.sapargo.dto.AdminBalanceOperationResponse;
import kg.attractor.sapargo.dto.AdminBalanceOperationResult;
import kg.attractor.sapargo.dto.AdminDriverBalancePage;
import kg.attractor.sapargo.dto.AdminDriverBalanceResponse;
import kg.attractor.sapargo.dto.BalanceAdjustmentRequest;
import kg.attractor.sapargo.dto.BalanceTopUpRequest;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.models.enums.BalanceOperationType;
import kg.attractor.sapargo.service.AdminBalanceService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

@RestController
public class AdminBalanceController {
    private final AdminBalanceService balances;

    public AdminBalanceController(AdminBalanceService balances) {
        this.balances = balances;
    }

    @GetMapping("/api/admin/balances")
    public AdminDriverBalancePage search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String sign,
            @RequestParam(required = false) String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return balances.search(q, sign, sort, page, size);
    }

    @GetMapping("/api/admin/balances/{driverId}")
    public AdminDriverBalanceResponse findByDriver(@PathVariable UUID driverId) {
        return balances.findByDriver(driverId);
    }

    @GetMapping("/api/admin/balances/{driverId}/operations")
    public PageResponse<AdminBalanceOperationResponse> operations(
            @PathVariable UUID driverId,
            @RequestParam(required = false) BalanceOperationType type,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return balances.operations(driverId, type, from, to, page, size);
    }

    @GetMapping("/api/admin/balances/{driverId}/operations/{operationId}")
    public AdminBalanceOperationDetails operation(@PathVariable UUID driverId, @PathVariable UUID operationId) {
        return balances.operation(driverId, operationId);
    }

    @PostMapping("/api/admin/balances/{driverId}/top-ups")
    @ApiResponse(responseCode = "201", description = "Операция проведена", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "200", description = "Операция с этим requestId и теми же данными уже проведена", useReturnTypeSchema = true)
    public ResponseEntity<AdminBalanceOperationResult> topUp(@PathVariable UUID driverId,
                                                             @Valid @RequestBody BalanceTopUpRequest request) {
        return created(balances.topUp(driverId, request));
    }

    @PostMapping("/api/admin/balances/{driverId}/adjustments")
    @ApiResponse(responseCode = "201", description = "Операция проведена", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "200", description = "Операция с этим requestId и теми же данными уже проведена", useReturnTypeSchema = true)
    public ResponseEntity<AdminBalanceOperationResult> adjust(@PathVariable UUID driverId,
                                                              @Valid @RequestBody BalanceAdjustmentRequest request) {
        return created(balances.adjust(driverId, request));
    }

    private static ResponseEntity<AdminBalanceOperationResult> created(AdminBalanceOperationResult result) {
        return ResponseEntity.status(result.repeated() ? HttpStatus.OK : HttpStatus.CREATED).body(result);
    }
}
