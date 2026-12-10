package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.service.DriverBalanceService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@Tag(name = "Мой баланс")
@RestController
@RequestMapping("/api/balance")
public class DriverBalanceController {
    private final DriverBalanceService balances;
    private final UserService users;

    public DriverBalanceController(DriverBalanceService balances, UserService users) {
        this.balances = balances;
        this.users = users;
    }

    @Operation(summary = "Посмотреть свой баланс",
            description = "`amount`, `currency`, `restricted` (сумма меньше нуля).")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping
    public DriverBalanceResponse current() {
        return balances.current(users.getCurrentUser());
    }

    @Operation(summary = "Пополнить свой баланс (демонстрационная оплата)",
            description = "Только DRIVER, сумма 0.01..1000000000.00 сом, до двух знаков после запятой. "
                    + "requestId обязателен: повтор возвращает исходную операцию без нового зачисления; "
                    + "изменение суммы с тем же ключом возвращает 409. Банковского списания нет.")
    @ApiResponse(responseCode = "200", description = "Пополнение или результат предыдущего запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Некорректная сумма или requestId")
    @ApiResponse(responseCode = "403", description = "Аккаунт без роли DRIVER или отсутствует CSRF")
    @ApiResponse(responseCode = "409", description = "Ключ уже использован для другой операции (request_id_reused)")
    @PostMapping("/top-ups")
    public BalanceOperationResponse topUp(@Valid @RequestBody DriverBalanceTopUpRequest body) {
        return balances.topUp(users.getCurrentUser(), body);
    }

    @Operation(summary = "Получить историю своего баланса",
            description = "Страница `items`, `page`, `size`, `totalElements`. размер 1..100. "
                    + "`direction`: ALL (все), IN (пополнения, сумма больше 0), OUT (списания, сумма меньше 0).")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Неизвестное значение direction (validation_failed)")
    @GetMapping("/operations")
    public PageResponse<BalanceOperationResponse> history(@RequestParam(defaultValue = "0") int page,
                                                          @RequestParam(defaultValue = "20") int size,
                                                          @RequestParam(defaultValue = "ALL") String direction) {
        return balances.history(users.getCurrentUser(), direction, page, size);
    }

    @Operation(summary = "Открыть операцию своего баланса",
            description = "Операция своего аккаунта. для чужой операции 404.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @GetMapping("/operations/{id}")
    public BalanceOperationResponse operation(@PathVariable UUID id) {
        return balances.operation(users.getCurrentUser(), id);
    }
}
