package kg.attractor.sapargo.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record ChatMessageSendRequest(
        @NotNull UUID clientMessageId,
        @NotNull @Size(max = 2000) String text
) {
}