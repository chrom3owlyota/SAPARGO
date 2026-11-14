package kg.attractor.sapargo.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public record AnimalRecipientUpdateRequest(@NotNull @Valid AnimalRecipientRequest recipient) {}
