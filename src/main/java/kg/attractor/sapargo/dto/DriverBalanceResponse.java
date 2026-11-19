package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@Schema(description = "Собственный баланс и возможность брать новые заказы",
        example = """
                {"amount": 500,"currency": "KGS","restricted": false}
                """)
public record DriverBalanceResponse(BigDecimal amount, String currency, boolean restricted) {
}
