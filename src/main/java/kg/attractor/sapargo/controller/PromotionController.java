package kg.attractor.sapargo.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.PromotionResponse;
import kg.attractor.sapargo.dto.PromotionTariff;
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

    @PostMapping("/promotions/{id}/demo-payment")
    public PromotionResponse pay(@PathVariable UUID id) { return service.pay(id); }

    @GetMapping("/admin/promotions")
    public PageResponse<PromotionResponse> queue(@RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size,
                                                @RequestParam(required = false) PromotionKind kind,
                                                @RequestParam(required = false) PromotionStatus status) {
        return service.queue(page, size, kind, status);
    }

    @PutMapping("/admin/promotions/tariffs/{kind}")
    public PromotionTariff price(@PathVariable PromotionKind kind, @Valid @RequestBody PriceRequest body) {
        return service.changePrice(kind, body.price());
    }

    @PostMapping("/admin/promotions/{id}/activate")
    public PromotionResponse activate(@PathVariable UUID id) { return service.activate(id); }

    @PostMapping("/admin/promotions/{id}/disable")
    public PromotionResponse disable(@PathVariable UUID id) { return service.disable(id); }

    public record PriceRequest(@NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal price) { }
    public record CreateRequest(@NotNull PromotionKind kind, @NotNull @DecimalMin("0.01")
                                @Digits(integer = 8, fraction = 2) BigDecimal expectedPrice) { }
}
