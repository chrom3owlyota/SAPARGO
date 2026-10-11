package kg.attractor.sapargo.dto;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
public record SeatsUpdateRequest(@NotNull @Min(0) Integer offeredSeats) {}
