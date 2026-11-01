package kg.attractor.sapargo.models;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import kg.attractor.sapargo.models.enums.BodyType;
import kg.attractor.sapargo.models.enums.VehicleType;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.UUID;

@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class VehicleSnapshot {
    @Column(name = "agreed_vehicle_id")
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "agreed_vehicle_type", length = 32)
    private VehicleType type;

    @Column(name = "agreed_vehicle_brand", length = 100)
    private String brand;

    @Column(name = "agreed_vehicle_model", length = 100)
    private String model;

    @Column(name = "agreed_vehicle_color", length = 100)
    private String color;

    @Column(name = "agreed_vehicle_license_plate", length = 30)
    private String licensePlate;

    @Column(name = "agreed_vehicle_passenger_capacity")
    private int passengerCapacity;

    @Column(name = "agreed_vehicle_load_capacity_kg", precision = 12, scale = 3)
    private BigDecimal loadCapacityKg;

    @Enumerated(EnumType.STRING)
    @Column(name = "agreed_vehicle_body_type", length = 32)
    private BodyType bodyType;

    @Column(name = "agreed_vehicle_supports_animals")
    private boolean supportsAnimalTransport;

    public static VehicleSnapshot from(Vehicle vehicle) {
        VehicleSnapshot snapshot = new VehicleSnapshot();
        snapshot.id = vehicle.getId();
        snapshot.type = vehicle.getType();
        snapshot.brand = vehicle.getBrand();
        snapshot.model = vehicle.getModel();
        snapshot.color = vehicle.getColor();
        snapshot.licensePlate = vehicle.getLicensePlate();
        snapshot.passengerCapacity = vehicle.getPassengerCapacity();
        snapshot.loadCapacityKg = vehicle.getLoadCapacityKg();
        snapshot.bodyType = vehicle.getBodyType();
        snapshot.supportsAnimalTransport = vehicle.isSupportsAnimalTransport();
        return snapshot;
    }
}
