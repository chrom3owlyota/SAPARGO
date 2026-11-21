package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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

@Tag(name = "Администрирование · Балансы")
@RestController
public class AdminBalanceController {
    private final AdminBalanceService balances;

    public AdminBalanceController(AdminBalanceService balances) {
        this.balances = balances;
    }

    @Operation(summary = "Найти балансы водителей",
            description = "Только ADMIN. Поиск по имени, email, телефону и UUID. Счётчик водителей с отрицательным балансом относится ко всем водителям.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @GetMapping("/api/admin/balances")
    public AdminDriverBalancePage search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String sign,
            @RequestParam(required = false) String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return balances.search(q, sign, sort, page, size);
    }

    @Operation(summary = "Посмотреть баланс водителя",
            description = "Только ADMIN. Возвращает баланс в KGS, активные ограничения и возможность принимать заказы. Требуется UUID водителя.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @GetMapping("/api/admin/balances/{driverId}")
    public AdminDriverBalanceResponse findByDriver(@PathVariable UUID driverId) {
        return balances.findByDriver(driverId);
    }

    @Operation(summary = "Получить историю операций водителя",
            description = "Только ADMIN. История от новых операций к старым. Обе граничные даты включены по времени Бишкека.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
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

    @Operation(summary = "Посмотреть операцию и связанные действия администратора",
            description = "Только ADMIN. Возвращает операцию указанного водителя и связанные записи журнала. Идентификаторы водителя и операции проверяются вместе.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @GetMapping("/api/admin/balances/{driverId}/operations/{operationId}")
    public AdminBalanceOperationDetails operation(@PathVariable UUID driverId, @PathVariable UUID operationId) {
        return balances.operation(driverId, operationId);
    }

    @Operation(summary = "Пополнить баланс водителя",
            description = "Только ADMIN. Положительная сумма в сомах. Создайте один UUID для намерения пополнить баланс. При повторе передайте тот же requestId, водителя, сумму и основание. Ответ 200 содержит исходную операцию и текущий баланс. Изменение данных с прежним ключом возвращает 409 request_id_reused.")
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed)")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (request_id_reused)")
    @PostMapping("/api/admin/balances/{driverId}/top-ups")
    @ApiResponse(responseCode = "201", description = "Операция проведена", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "200", description = "Операция с этим requestId и теми же данными уже проведена", useReturnTypeSchema = true)
    public ResponseEntity<AdminBalanceOperationResult> topUp(@PathVariable UUID driverId,
                                                             @Valid @RequestBody BalanceTopUpRequest request) {
        return created(balances.topUp(driverId, request));
    }

    @Operation(summary = "Скорректировать баланс водителя",
            description = "Только ADMIN. Положительная сумма увеличивает баланс, отрицательная уменьшает. Ноль недопустим. Для исправления укажите correctsOperationId операции этого водителя. Точный повтор с тем же requestId возвращает 200 без новой проводки, изменение данных с прежним ключом возвращает 409.")
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed)")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (request_id_reused)")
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
