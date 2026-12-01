package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.models.enums.OrderType;
import kg.attractor.sapargo.service.CommissionService;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@Tag(name = "Администрирование · Комиссии")
@RestController
@RequestMapping("/api/admin/commissions")
public class CommissionController {
    private final CommissionService commissions;

    public CommissionController(CommissionService commissions) {
        this.commissions = commissions;
    }

    @Operation(summary = "Получить правила комиссии",
            description = "Только ADMIN. Список сохранённых настроек, включая отключённые.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping
    public List<CommissionSettingResponse> list() {
        return commissions.listSettings();
    }

    @Operation(summary = "Сохранить правило комиссии",
            description = "ADMIN + CSRF. Создать или заменить по ключу `(scope, serviceType, serviceCategory, vehicleType)`.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @PutMapping
    public CommissionSettingResponse upsert(@RequestBody CommissionSettingRequest request) {
        return commissions.upsert(request);
    }

    @Operation(summary = "Рассчитать комиссию по условиям заказа",
            description = "Только ADMIN. Для суммы заказа в сомах применяется первое найденное правило в порядке транспорт, категория услуги, тип услуги, общая ставка. Отключённое правило или ставка 0% дают нулевую комиссию. Расчёт не создаёт финансовую операцию.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/calculate")
    public CommissionCalculationResponse calculate(@RequestParam OrderType serviceType,
                                                    @RequestParam(required = false) String vehicleType,
                                                    @RequestParam(required = false) String serviceCategory,
                                                    @RequestParam BigDecimal amount) {
        if (serviceCategory == null) return commissions.calculate(serviceType, vehicleType, amount);
        return commissions.calculate(serviceType, vehicleType, serviceCategory, amount);
    }

    @Operation(summary = "Удалить правило комиссии",
            description = "Только ADMIN. Удаляет правило по UUID. Повтор после удаления также возвращает 204.")
    @ApiResponse(responseCode = "204", description = "Операция выполнена, тело ответа отсутствует")
    @DeleteMapping("/{id}")
    @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void delete(@PathVariable java.util.UUID id) {
        commissions.delete(id);
    }
}
