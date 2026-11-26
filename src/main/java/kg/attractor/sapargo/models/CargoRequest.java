package kg.attractor.sapargo.models;

import kg.attractor.sapargo.models.enums.ContactMethod;
import org.hibernate.annotations.Formula;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;
import kg.attractor.sapargo.models.enums.CargoRequestStatus;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.models.enums.CargoRequestKind;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.OffsetDateTime;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "cargo_requests")
public class CargoRequest {
    @Enumerated(EnumType.STRING)
    @Column(name = "contact_method", length = 10)
    private ContactMethod contactMethod;

    @Column(name = "telegram_contact", length = 100)
    private String telegramContact;

    @Formula("listing_is_boosted(request_type, id)")
    private boolean boosted;


    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Generated(event = EventType.INSERT)
    @Column(name = "public_id", nullable = false, insertable = false, updatable = false, length = 11)
    private String publicId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "client_id", nullable = false)
    private User client;

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(
                    name = "label",
                    column = @Column(name = "from_label", nullable = false)
            ),
            @AttributeOverride(
                    name = "latitude",
                    column = @Column(name = "from_latitude")
            ),
            @AttributeOverride(
                    name = "longitude",
                    column = @Column(name = "from_longitude")
            ),
            @AttributeOverride(
                    name = "localityKey",
                    column = @Column(name = "from_locality_key")
            ),
            @AttributeOverride(
                    name = "localityName",
                    column = @Column(name = "from_locality_name")
            )
    })
    private Location from;

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(
                    name = "label",
                    column = @Column(name = "to_label", nullable = false)
            ),
            @AttributeOverride(
                    name = "latitude",
                    column = @Column(name = "to_latitude")
            ),
            @AttributeOverride(
                    name = "longitude",
                    column = @Column(name = "to_longitude")
            ),
            @AttributeOverride(
                    name = "localityKey",
                    column = @Column(name = "to_locality_key")
            ),
            @AttributeOverride(
                    name = "localityName",
                    column = @Column(name = "to_locality_name")
            )
    })
    private Location to;

    @Column(name = "departure_at", nullable = false, columnDefinition = "timestamp with time zone")
    private OffsetDateTime departureAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "request_type", nullable = false, length = 20)
    private CargoRequestKind requestType = CargoRequestKind.CARGO;

    @Enumerated(EnumType.STRING)
    @Column(name = "recipient_type", length = 16)
    private kg.attractor.sapargo.models.enums.AnimalRecipientType recipientType;

    @Column(name = "recipient_name", length = 100)
    private String recipientName;

    @Column(name = "recipient_phone", length = 20)
    private String recipientPhone;

    @Column(name = "handover_comment", length = 1000)
    private String handoverComment;

    @Column(name = "cargo_type", length = 200)
    private String cargoType;

    @Column(name = "animal_type", length = 30)
    private String animalType;

    @Column(name = "animal_count")
    private Integer animalCount;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_type", nullable = false, length = 30)
    private VehicleType vehicleType;

    @Column(name = "weight_kg", precision = 12, scale = 3)
    private BigDecimal weightKg;

    @Column(length = 1000)
    private String dimensions;

    @Column(name = "length_m", precision = 6, scale = 4)
    private BigDecimal lengthM;

    @Column(name = "width_m", precision = 6, scale = 4)
    private BigDecimal widthM;

    @Column(name = "height_m", precision = 6, scale = 4)
    private BigDecimal heightM;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal budget;

    @Column(length = 1000)
    private String comment;

    @Column(nullable = false)
    private int loaders;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private CargoRequestStatus status = CargoRequestStatus.OPEN;

    @Column(name = "removed_at")
    private OffsetDateTime removedAt;

    @Column(name = "removal_reason", length = 1000)
    private String removalReason;

    @OneToMany(mappedBy = "cargoRequest")
    private List<CargoOffer> offers = new ArrayList<>();

    @OneToMany(mappedBy = "cargoRequest")
    private List<Review> reviews = new ArrayList<>();
}