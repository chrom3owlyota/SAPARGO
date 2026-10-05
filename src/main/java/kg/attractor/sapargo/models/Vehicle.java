package kg.attractor.sapargo.models;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "vehicles")
public class Vehicle {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @OneToOne(optional = false)
    @JoinColumn(name = "owner_id", nullable = false, unique = true)
    private User owner;

    @Column(name = "vehicle_type", nullable = false, length = 20)
    private String type;

    @Column(nullable = false, length = 100)
    private String brand;

    @Column(nullable = false, length = 100)
    private String model;

    @Column(name = "license_plate", nullable = false, length = 20)
    private String licensePlate;

    @Column(nullable = false, length = 100)
    private String color;

    @Column(name = "passenger_capacity", nullable = false)
    private int passengerCapacity;

    @Column(name = "load_capacity_kg", precision = 10, scale = 2)
    private BigDecimal loadCapacityKg;

    @Column(name = "body_type", length = 20)
    private String bodyType;

    @OneToMany(mappedBy = "vehicle")
    private List<Trip> trips = new ArrayList<>();

    @OneToMany(mappedBy = "vehicle")
    private List<CargoOffer> cargoOffers = new ArrayList<>();
}
