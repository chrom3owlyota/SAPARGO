package kg.attractor.sapargo.controller;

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
import kg.attractor.sapargo.repository.PromotionRepository.Effect;
import kg.attractor.sapargo.service.impl.PromotionService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class PromotionController {
    private final PromotionService service;

    public PromotionController(PromotionService service) {
        this.service = service;
    }

    @GetMapping("/promotions/tariffs")
    public List<PromotionTariff> tariffs() { return service.tariffs(); }

    @GetMapping("/promotions/active")
    public List<Effect> active(@RequestParam ListingType type, @RequestParam List<UUID> ids) {
        return service.active(type, ids);
    }

    @GetMapping("/promotions/listings/{type}/{id}")
    public PromotionService.OwnerView mine(@PathVariable ListingType type, @PathVariable UUID id) {
        return service.mine(type, id);
    }

    @PostMapping("/promotions/listings/{type}/{id}")
    @ResponseStatus(HttpStatus.CREATED)
    public PromotionResponse create(@PathVariable ListingType type, @PathVariable UUID id,
                                     @Valid @RequestBody CreateRequest body) {
        return service.create(type, id, body.kind(), body.expectedPrice());
    }

    @PostMapping({"/promotions/{id}/payments", "/promotions/{id}/demo-payment"})
    public PromotionPaymentResponse pay(@PathVariable UUID id, @Valid @RequestBody PromotionPaymentRequest body) {
        PromotionPaymentResponse result = service.pay(id, body);
        // The service has already committed the immutable failed attempt, without a debit.
        if (result.failureCode() != null) throw new kg.attractor.sapargo.exception.ApiException(HttpStatus.CONFLICT, result.failureCode());
        return result;
    }
    @PostMapping("/promotions/payments")
    public List<PromotionPaymentResponse> payBatch(@Valid @RequestBody PromotionBatchPaymentRequest body) {
        List<PromotionPaymentResponse> result = service.payBatch(body);
        if (result.stream().anyMatch(payment -> payment.failureCode() != null))
            throw new kg.attractor.sapargo.exception.ApiException(HttpStatus.CONFLICT, "promotion_insufficient_balance");
        return result;
    }

    @GetMapping("/promotions/{id}")
    public PromotionResponse detail(@PathVariable UUID id) { return service.detail(id, false); }
    @GetMapping("/admin/promotions/{id}")
    public PromotionResponse adminDetail(@PathVariable UUID id) { return service.detail(id, true); }
    @GetMapping("/promotions/{id}/payments")
    public PageResponse<PromotionPaymentResponse> payments(@PathVariable UUID id, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) { return service.paymentHistory(id, false, page, size); }
    @GetMapping("/admin/promotions/{id}/payments")
    public PageResponse<PromotionPaymentResponse> adminPayments(@PathVariable UUID id, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) { return service.paymentHistory(id, true, page, size); }

    @GetMapping("/admin/promotions")
    public PageResponse<PromotionResponse> queue(@RequestParam(required = false) PromotionKind kind,
                                                @RequestParam(required = false) String status,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        return service.queue(kind, status, page, size);
    }

    @PutMapping("/admin/promotions/tariffs/{kind}")
    public PromotionTariff price(@PathVariable PromotionKind kind, @Valid @RequestBody PriceRequest body) {
        return service.changePrice(kind, body.price());
    }

    @PostMapping("/admin/promotions/{id}/disable")
    public PromotionResponse disable(@PathVariable UUID id, @Valid @RequestBody DisableRequest body) { return service.disable(id, body.reason()); }

    public record DisableRequest(@NotBlank @Size(max = 1000) String reason) { }

    public record PriceRequest(@NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal price) { }
    public record CreateRequest(@NotNull PromotionKind kind, @NotNull @DecimalMin("0.01")
                                @Digits(integer = 8, fraction = 2) BigDecimal expectedPrice) { }
}
