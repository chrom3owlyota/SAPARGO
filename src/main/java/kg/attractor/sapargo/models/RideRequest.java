package kg.attractor.sapargo.models;

import kg.attractor.sapargo.models.enums.VehicleType;
import org.hibernate.annotations.Formula;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;
import kg.attractor.sapargo.models.enums.ContactMethod;
import kg.attractor.sapargo.models.enums.RideRequestStatus;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "ride_requests")
public class RideRequest {
    @Formula("listing_is_boosted('RIDE_REQUEST', id)")
    private boolean boosted;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Generated(event = EventType.INSERT)
    @Column(name = "public_id", nullable = false, insertable = false, updatable = false, length = 11)
    private String publicId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "passenger_id", nullable = false)
    private User passenger;

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "label", column = @Column(name = "from_label", nullable = false)),
            @AttributeOverride(name = "latitude", column = @Column(name = "from_latitude", nullable = false, precision = 10, scale = 7)),
            @AttributeOverride(name = "longitude", column = @Column(name = "from_longitude", nullable = false, precision = 10, scale = 7)),
            @AttributeOverride(name = "localityKey", column = @Column(name = "from_locality_key", nullable = false, length = 100)),
            @AttributeOverride(name = "localityName", column = @Column(name = "from_locality_name", nullable = false, length = 100))
    })
    private Location from;

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "label", column = @Column(name = "to_label", nullable = false)),
            @AttributeOverride(name = "latitude", column = @Column(name = "to_latitude", nullable = false, precision = 10, scale = 7)),
            @AttributeOverride(name = "longitude", column = @Column(name = "to_longitude", nullable = false, precision = 10, scale = 7)),
            @AttributeOverride(name = "localityKey", column = @Column(name = "to_locality_key", nullable = false, length = 100)),
            @AttributeOverride(name = "localityName", column = @Column(name = "to_locality_name", nullable = false, length = 100))
    })
    private Location to;

    @Column(name = "departure_at", nullable = false)
    private OffsetDateTime departureAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_type", length = 32)
    private VehicleType vehicleType;

    @Column(nullable = false)
    private int passengers;

    @Column(nullable = false)
    private boolean baggage;

    @Column(name = "desired_price", precision = 12, scale = 2)
    private BigDecimal desiredPrice;

    @Column(length = 1000)
    private String comment;

    @Enumerated(EnumType.STRING)
    @Column(name = "contact_method", nullable = false, length = 20)
    private ContactMethod contactMethod;

    @Column(name = "telegram_contact", length = 33)
    private String telegramContact;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private RideRequestStatus status = RideRequestStatus.OPEN;

    @Column(name = "removed_at")
    private OffsetDateTime removedAt;

    @Column(name = "removal_reason", length = 1000)
    private String removalReason;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
