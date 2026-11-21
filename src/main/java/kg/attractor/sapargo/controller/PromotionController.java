package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.PromotionResponse;
import kg.attractor.sapargo.dto.PromotionTariff;
import kg.attractor.sapargo.dto.PromotionPaymentRequest;
import kg.attractor.sapargo.dto.PromotionPaymentResponse;
import kg.attractor.sapargo.dto.PromotionBatchPaymentRequest;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import kg.attractor.sapargo.models.enums.ListingType;
import kg.attractor.sapargo.models.enums.PromotionKind;
import kg.attractor.sapargo.models.enums.PromotionStatus;
import kg.attractor.sapargo.repository.PromotionRepository.Effect;
import kg.attractor.sapargo.service.impl.PromotionService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Tag(name = "Продвижение")
@RestController
@RequestMapping("/api")
public class PromotionController {
    private final PromotionService service;

    public PromotionController(PromotionService service) {
        this.service = service;
    }

    @Operation(summary = "Посмотреть тарифы продвижения",
            description = "Публичный список действующих цен в сомах по видам продвижения.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/promotions/tariffs")
    public List<PromotionTariff> tariffs() { return service.tariffs(); }

    @Operation(summary = "Получить активные эффекты объявлений",
            description = "Активные эффекты и срок для списка до 50 объявлений одного типа.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/promotions/active")
    public List<Effect> active(@RequestParam ListingType type, @RequestParam List<UUID> ids) {
        return service.active(type, ids);
    }

    @Operation(summary = "Посмотреть продвижение своего объявления",
            description = "Владелец смотрит историю и доступность услуг.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/promotions/listings/{type}/{id}")
    public PromotionService.OwnerView mine(@PathVariable ListingType type, @PathVariable UUID id) {
        return service.mine(type, id);
    }

    @Operation(summary = "Создать заявку на продвижение",
            description = "Владелец передаёт `kind` и показанную в интерфейсе цену `expectedPrice`. Ответ 201.")
    @ApiResponse(responseCode = "201", description = "Созданная запись", useReturnTypeSchema = true)
    @PostMapping("/promotions/listings/{type}/{id}")
    @ResponseStatus(HttpStatus.CREATED)
    public PromotionResponse create(@PathVariable ListingType type, @PathVariable UUID id,
                                     @Valid @RequestBody CreateRequest body) {
        return service.create(type, id, body.kind(), body.expectedPrice());
    }

    @Operation(summary = "Оплатить и активировать продвижение",
            description = "Владелец передаёт requestId, method и outcome. Успешная оплата сразу активирует услугу на 24 часа. "
                    + "Идентичный повтор возвращает исходный результат без повторного списания и продления срока.")
    @ApiResponse(responseCode = "200", description = "Результат попытки оплаты", useReturnTypeSchema = true)
    @PostMapping({"/promotions/{id}/payments", "/promotions/{id}/demo-payment"})
    public PromotionPaymentResponse pay(@PathVariable UUID id, @Valid @RequestBody PromotionPaymentRequest body) {
        PromotionPaymentResponse result = service.pay(id, body);
        // The service has already committed the immutable failed attempt, without a debit.
        if (result.failureCode() != null) throw new kg.attractor.sapargo.exception.ApiException(HttpStatus.CONFLICT, result.failureCode());
        return result;
    }
    @Operation(summary = "Оплатить несколько услуг продвижения",
            description = "Владелец передаёт от одной до трёх заявок одного объявления с отдельными requestId. "
                    + "Списание и автоматическая активация нового набора выполняются в одной транзакции.")
    @ApiResponse(responseCode = "200", description = "Результаты попыток оплаты", useReturnTypeSchema = true)
    @PostMapping("/promotions/payments")
    public List<PromotionPaymentResponse> payBatch(@Valid @RequestBody PromotionBatchPaymentRequest body) {
        List<PromotionPaymentResponse> result = service.payBatch(body);
        if (result.stream().anyMatch(payment -> payment.failureCode() != null))
            throw new kg.attractor.sapargo.exception.ApiException(HttpStatus.CONFLICT, "promotion_insufficient_balance");
        return result;
    }

    @Operation(summary = "Посмотреть своё продвижение",
            description = "Владелец открывает запись продвижения независимо от страницы списка и состояния услуги.")
    @ApiResponse(responseCode = "200", description = "Запись продвижения", useReturnTypeSchema = true)
    @GetMapping("/promotions/{id}")
    public PromotionResponse detail(@PathVariable UUID id) { return service.detail(id, false); }
    @Operation(tags = "Администрирование · Продвижение", summary = "Посмотреть продвижение по ID",
            description = "Администратор открывает запись продвижения независимо от страницы списка и состояния услуги.")
    @ApiResponse(responseCode = "200", description = "Запись продвижения", useReturnTypeSchema = true)
    @GetMapping("/admin/promotions/{id}")
    public PromotionResponse adminDetail(@PathVariable UUID id) { return service.detail(id, true); }
    @Operation(summary = "Посмотреть оплаты своего продвижения",
            description = "Владелец смотрит успешные оплаты и неуспешные попытки с пагинацией от новых к старым.")
    @ApiResponse(responseCode = "200", description = "История оплаты", useReturnTypeSchema = true)
    @GetMapping("/promotions/{id}/payments")
    public PageResponse<PromotionPaymentResponse> payments(@PathVariable UUID id, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) { return service.paymentHistory(id, false, page, size); }
    @Operation(tags = "Администрирование · Продвижение", summary = "Посмотреть историю оплаты продвижения",
            description = "Администратор смотрит успешные оплаты и неуспешные попытки с пагинацией от новых к старым.")
    @ApiResponse(responseCode = "200", description = "История оплаты", useReturnTypeSchema = true)
    @GetMapping("/admin/promotions/{id}/payments")
    public PageResponse<PromotionPaymentResponse> adminPayments(@PathVariable UUID id, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) { return service.paymentHistory(id, true, page, size); }

    @Operation(tags = "Администрирование · Продвижение", summary = "Найти заявки на продвижение",
            description = "Администратор смотрит заявки и историю.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/admin/promotions")
    public PageResponse<PromotionResponse> queue(@RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size,
                                                @RequestParam(required = false) PromotionKind kind,
                                                @RequestParam(required = false) PromotionStatus status) {
        return service.queue(page, size, kind, status);
    }

    @Operation(tags = "Администрирование · Продвижение", summary = "Изменить тариф продвижения",
            description = "Администратор задаёт `price` в сомах. Новая цена действует для следующих заявок.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @PutMapping("/admin/promotions/tariffs/{kind}")
    public PromotionTariff price(@PathVariable PromotionKind kind, @Valid @RequestBody PriceRequest body) {
        return service.changePrice(kind, body.price());
    }

    @Operation(tags = "Администрирование · Продвижение", summary = "Отключить продвижение",
            description = "Администратор отключает услугу с обязательной причиной. История и исходные даты сохраняются.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @PostMapping("/admin/promotions/{id}/disable")
    public PromotionResponse disable(@PathVariable UUID id, @Valid @RequestBody DisableRequest body) { return service.disable(id, body.reason()); }

    public record DisableRequest(@NotBlank @Size(max = 1000) String reason) { }

    public record PriceRequest(@NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal price) { }
    public record CreateRequest(@NotNull PromotionKind kind, @NotNull @DecimalMin("0.01")
                                @Digits(integer = 8, fraction = 2) BigDecimal expectedPrice) { }
}
