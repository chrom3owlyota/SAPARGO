package kg.attractor.sapargo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record FreeTransportRequestCreateRequest(
        @NotNull LocalDate date,
        @NotBlank String description,
        String comment,
        ItemSize size, @jakarta.validation.Valid AnimalRecipientRequest recipient
) {
    public FreeTransportRequestCreateRequest(LocalDate date, String description, String comment) {
        this(date, description, comment, null, null);
    }

}
