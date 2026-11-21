package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

@Schema(description = "Сообщение участника заказа",
        example = """
                {"clientMessageId": "0b8f8f2e-5d0c-4b8b-9f3a-2a1d6c7e9f10","text": "Подъезжаю к месту встречи."}
                """)
public record ChatMessageSendRequest(
        @NotNull UUID clientMessageId,
        @NotNull @Size(max = 2000) String text
) {
}