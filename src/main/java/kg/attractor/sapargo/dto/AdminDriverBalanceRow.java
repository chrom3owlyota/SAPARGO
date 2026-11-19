package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record AdminDriverBalanceRow(
        AdminBalanceDriverResponse driver,
        @Schema(type = "string") @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
        boolean negative,
        OffsetDateTime lastChangedAt
) {
}
