package kg.attractor.sapargo.models;

import kg.attractor.sapargo.models.enums.ContactMethod;
import org.hibernate.annotations.Formula;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;
import kg.attractor.sapargo.models.enums.TripStatus;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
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
@Table(name = "trips")
public class Trip {
    @Enumerated(EnumType.STRING)
    @Column(name = "contact_method", length = 10)
    private ContactMethod contactMethod;

    @Column(name = "telegram_contact", length = 100)
    private String telegramContact;

    @Formula("listing_is_boosted('TRIP', id)")
    private boolean boosted;


    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Generated(event = EventType.INSERT)
    @Column(name = "public_id", nullable = false, insertable = false, updatable = false, length = 11)
    private String publicId;

    @Embedded
    private VehicleSnapshot vehicleSnapshot;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "driver_id", nullable = false)
    private User driver;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vehicle_id", nullable = false)
    private Vehicle vehicle;

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(
                    name = "label",
                    column = @Column(name = "from_label")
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
                    column = @Column(name = "to_label")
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

    @Column(name = "offered_seats", nullable = false)
    private int offeredSeats;

    @Column(name = "allows_parcels", nullable = false)
    private boolean allowsParcels;

    @Column(name = "allows_baggage", nullable = false)
    private boolean allowsBaggage;

    @Column(name = "allows_animals", nullable = false)
    private boolean allowsAnimals;

    @Column(name = "allows_pickup_at_address", nullable = false)
    private boolean allowsPickupAtAddress;

    @Column(name = "pickup_area", length = 200)
    private String pickupArea;

    @Column(name = "allows_small_cargo", nullable = false)
    private boolean allowsSmallCargo;

    @Column(length = 1000)
    private String comment;

    @Column(name = "parcel_price", precision = 12, scale = 2)
    private BigDecimal parcelPrice;

    @Column(name = "price_per_passenger", precision = 12, scale = 2)
    private BigDecimal pricePerPassenger;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TripStatus status = TripStatus.PUBLISHED;

    @Column(name = "removed_at")
    private OffsetDateTime removedAt;

    @Column(name = "removal_reason", length = 1000)
    private String removalReason;

    @OneToMany(mappedBy = "trip")
    private List<PassengerRequest> passengerRequests = new ArrayList<>();

    @OneToMany(mappedBy = "trip")
    private List<ParcelRequest> parcelRequests = new ArrayList<>();
}
