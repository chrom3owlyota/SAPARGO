package kg.attractor.sapargo.models;

import kg.attractor.sapargo.models.enums.ContactMethod;
import org.hibernate.annotations.Formula;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;
import kg.attractor.sapargo.models.enums.FreeTransportMode;
import kg.attractor.sapargo.models.enums.FreeTransportPriceUnit;
import kg.attractor.sapargo.models.enums.FreeTransportStatus;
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
@Table(name = "free_transports")
public class FreeTransport {
    @Enumerated(EnumType.STRING)
    @Column(name = "contact_method", length = 10)
    private ContactMethod contactMethod;

    @Column(name = "telegram_contact", length = 100)
    private String telegramContact;

    @Formula("listing_is_boosted('FREE_TRANSPORT', id)")
    private boolean boosted;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Generated(event = EventType.INSERT)
    @Column(name = "public_id", nullable = false, insertable = false, updatable = false, length = 11)
    private String publicId;

    @Embedded
    private VehicleSnapshot vehicleSnapshot;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "driver_id", nullable = false)
    private User driver;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vehicle_id", nullable = false)
    private Vehicle vehicle;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private FreeTransportMode mode;

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "label", column = @Column(name = "from_label", length = 255)),
            @AttributeOverride(name = "latitude", column = @Column(name = "from_latitude", precision = 10, scale = 7)),
            @AttributeOverride(name = "longitude", column = @Column(name = "from_longitude", precision = 10, scale = 7)),
            @AttributeOverride(name = "localityKey", column = @Column(name = "from_locality_key", length = 100)),
            @AttributeOverride(name = "localityName", column = @Column(name = "from_locality_name", length = 100))
    })
    private Location from;

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "label", column = @Column(name = "to_label", length = 255)),
            @AttributeOverride(name = "latitude", column = @Column(name = "to_latitude", precision = 10, scale = 7)),
            @AttributeOverride(name = "longitude", column = @Column(name = "to_longitude", precision = 10, scale = 7)),
            @AttributeOverride(name = "localityKey", column = @Column(name = "to_locality_key", length = 100)),
            @AttributeOverride(name = "localityName", column = @Column(name = "to_locality_name", length = 100))
    })
    private Location to;

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "label", column = @Column(name = "area_label", length = 255)),
            @AttributeOverride(name = "latitude", column = @Column(name = "area_latitude", precision = 10, scale = 7)),
            @AttributeOverride(name = "longitude", column = @Column(name = "area_longitude", precision = 10, scale = 7)),
            @AttributeOverride(name = "localityKey", column = @Column(name = "area_locality_key", length = 100)),
            @AttributeOverride(name = "localityName", column = @Column(name = "area_locality_name", length = 100))
    })
    private Location area;

    @Column(name = "available_from", nullable = false)
    private OffsetDateTime availableFrom;

    @Column(name = "available_until", nullable = false)
    private OffsetDateTime availableUntil;

    @Column(length = 1000)
    private String conditions;

    @Enumerated(EnumType.STRING)
    @Column(name = "price_unit", nullable = false, length = 20)
    private FreeTransportPriceUnit priceUnit;

    @Column(precision = 12, scale = 2)
    private BigDecimal price;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private FreeTransportStatus status = FreeTransportStatus.OPEN;

    @Column(name = "removed_at")
    private OffsetDateTime removedAt;

    @Column(name = "removal_reason", length = 1000)
    private String removalReason;

    @Column(name = "allows_pets", nullable = false)
    private boolean allowsPets;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
