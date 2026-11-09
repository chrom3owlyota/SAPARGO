package kg.attractor.sapargo.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record AdminDriverBalanceRow(
        AdminBalanceDriverResponse driver,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
        boolean negative,
        OffsetDateTime lastChangedAt
) {
}
