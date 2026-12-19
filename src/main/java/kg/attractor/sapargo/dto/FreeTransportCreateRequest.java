package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.validation.PriceRules;
import kg.attractor.sapargo.validation.PricedRequest;

import kg.attractor.sapargo.models.enums.ContactMethod;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import kg.attractor.sapargo.models.enums.FreeTransportMode;
import kg.attractor.sapargo.models.enums.FreeTransportPriceUnit;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record FreeTransportCreateRequest(
        @NotNull FreeTransportMode mode,
        @Valid LocationRequest from,
        @Valid LocationRequest to,
        @Valid LocationRequest area,
        @NotNull @JsonFormat(without = JsonFormat.Feature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
        OffsetDateTime availableFrom,
        @NotNull @JsonFormat(without = JsonFormat.Feature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
        OffsetDateTime availableUntil,
        @Size(max = 1000) String conditions,
        @NotNull FreeTransportPriceUnit priceUnit,
        BigDecimal price,
        ContactMethod contactMethod,
        @Size(max = 100) String telegramContact,
        Boolean allowsPets
) implements PricedRequest {
    @Override
    public void checkPrices(PriceRules prices) {
        prices.check("price", price, priceUnit == FreeTransportPriceUnit.NEGOTIABLE, PriceRules.FREIGHT);
    }

    public FreeTransportCreateRequest(FreeTransportMode mode, LocationRequest from, LocationRequest to, LocationRequest area, OffsetDateTime availableFrom, OffsetDateTime availableUntil, String conditions, FreeTransportPriceUnit priceUnit, BigDecimal price, ContactMethod contactMethod, String telegramContact) {
        this(mode, from, to, area, availableFrom, availableUntil, conditions, priceUnit, price, contactMethod, telegramContact, null);
    }

    public FreeTransportCreateRequest(FreeTransportMode mode, LocationRequest from, LocationRequest to,
            LocationRequest area, OffsetDateTime availableFrom, OffsetDateTime availableUntil, String conditions,
            FreeTransportPriceUnit priceUnit, BigDecimal price) {
        this(mode, from, to, area, availableFrom, availableUntil, conditions, priceUnit, price, null, null);
    }
}
