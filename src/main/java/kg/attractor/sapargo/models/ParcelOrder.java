package kg.attractor.sapargo.models;

import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.models.enums.ContactMethod;
import org.hibernate.annotations.Formula;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;
import kg.attractor.sapargo.models.enums.ParcelOrderStatus;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "parcel_orders")
public class ParcelOrder {
    @Enumerated(EnumType.STRING)
    @Column(name = "contact_method", length = 10)
    private ContactMethod contactMethod;

    @Column(name = "telegram_contact", length = 100)
    private String telegramContact;

    @Formula("listing_is_boosted('PARCEL_ORDER', id)")
    private boolean boosted;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Generated(event = EventType.INSERT)
    @Column(name = "public_id", nullable = false, insertable = false, updatable = false, length = 11)
    private String publicId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sender_id", nullable = false)
    private User sender;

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

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_type", length = 32)
    private VehicleType vehicleType;

    @Column(nullable = false, length = 30)
    private String category;

    @Column(nullable = false, length = 1000)
    private String description;

    @Column(name = "weight_kg", nullable = false, precision = 12, scale = 3)
    private BigDecimal weightKg;

    @Column(length = 200)
    private String dimensions;

    @Column(name = "delivery_date", nullable = false)
    private LocalDate deliveryDate;

    @Column(name = "delivery_time")
    private LocalTime deliveryTime;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal budget;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ParcelOrderStatus status = ParcelOrderStatus.OPEN;

    @Column(name = "removed_at")
    private OffsetDateTime removedAt;

    @Column(name = "removal_reason", length = 1000)
    private String removalReason;

    @Embedded
    private ItemDimensions size;

    @Embedded
    private DeliveryRecipient recipient;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
