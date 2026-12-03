package kg.attractor.sapargo.models;

import jakarta.persistence.*;
import kg.attractor.sapargo.models.enums.BodyType;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import kg.attractor.sapargo.validation.LicensePlates;

import java.time.OffsetDateTime;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "vehicles")
public class Vehicle {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @OneToOne(optional = false)
    @JoinColumn(name = "owner_id", nullable = false, unique = true)
    private User owner;

    @Column(name = "vehicle_type", nullable = false, length = 30)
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

    @Column(name = "load_capacity_kg", precision = 12, scale = 3)
    private BigDecimal loadCapacityKg;

    @Enumerated(EnumType.STRING)
    @Column(name = "body_type", length = 20)
    private BodyType bodyType;

    @Column(name = "supports_animal_transport", nullable = false)
    private boolean supportsAnimalTransport;

    @OneToMany(mappedBy = "vehicle")
    private List<Trip> trips = new ArrayList<>();

    @OneToMany(mappedBy = "vehicle")
    private List<CargoOffer> cargoOffers = new ArrayList<>();

    @Column(name = "restricted_at")
    private OffsetDateTime restrictedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "restricted_by_id")
    private User restrictedBy;

    @Column(name = "restriction_reason", length = 1000)
    private String restrictionReason;

    public boolean isRestricted() {
        return restrictedAt != null;
    }

    @PrePersist
    @PreUpdate
    void normalizeLicensePlate() {
        licensePlate = LicensePlates.normalize(licensePlate);
    }
}
