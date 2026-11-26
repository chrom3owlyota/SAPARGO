package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.models.enums.ContactMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

public record ParcelOrderCreateRequest(
        @NotNull @Valid LocationRequest from,
        @NotNull @Valid LocationRequest to,
        @NotBlank @Size(max = 30) String category,
        @NotBlank @Size(max = 1000) String description,
        @NotNull @Digits(integer = 9, fraction = 3) @DecimalMin("0.001") BigDecimal weightKg,
        @Size(max = 200) String dimensions,
        @NotNull LocalDate date,
        @NotNull @Digits(integer = 10, fraction = 2) @DecimalMin("0.00") BigDecimal budget,
        ContactMethod contactMethod,
        @Size(max = 100) String telegramContact,
        VehicleType vehicleType,
        @JsonFormat(pattern = "HH:mm") LocalTime time,
        ItemSize size, Boolean sizeChanged, @jakarta.validation.Valid AnimalRecipientRequest recipient
) {
    public ParcelOrderCreateRequest(LocationRequest from, LocationRequest to, String category, String description, BigDecimal weightKg, String dimensions, LocalDate date, BigDecimal budget, ContactMethod contactMethod, String telegramContact, VehicleType vehicleType, LocalTime time) {
        this(from, to, category, description, weightKg, dimensions, date, budget, contactMethod, telegramContact, vehicleType, time, null, null, null);
    }

    public ParcelOrderCreateRequest(LocationRequest from, LocationRequest to, String category, String description,
            BigDecimal weightKg, String dimensions, LocalDate date, BigDecimal budget,
            ContactMethod contactMethod, String telegramContact, VehicleType vehicleType) {
        this(from, to, category, description, weightKg, dimensions, date, budget, contactMethod, telegramContact,
                vehicleType, null);
    }
    public ParcelOrderCreateRequest(LocationRequest from, LocationRequest to, String category, String description,
            BigDecimal weightKg, String dimensions, LocalDate date, BigDecimal budget,
            ContactMethod contactMethod, String telegramContact) {
        this(from, to, category, description, weightKg, dimensions, date, budget, contactMethod, telegramContact, null);
    }
    public ParcelOrderCreateRequest(LocationRequest from, LocationRequest to, String category, String description,
            BigDecimal weightKg, String dimensions, LocalDate date, BigDecimal budget) {
        this(from, to, category, description, weightKg, dimensions, date, budget, null, null);
    }
}
