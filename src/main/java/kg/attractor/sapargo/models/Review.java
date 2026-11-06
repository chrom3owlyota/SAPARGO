package kg.attractor.sapargo.models;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import java.time.OffsetDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "reviews")
public class Review {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", nullable = false, updatable = false)
    private User author;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipient_id", nullable = false, updatable = false)
    private User recipient;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "passenger_request_id", updatable = false)
    private PassengerRequest passengerRequest;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parcel_request_id", updatable = false)
    private ParcelRequest parcelRequest;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cargo_request_id", updatable = false)
    private CargoRequest cargoRequest;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "free_transport_request_id", updatable = false)
    private FreeTransportRequest freeTransportRequest;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parcel_order_id", updatable = false)
    private ParcelOrder parcelOrder;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ride_request_id", updatable = false)
    private RideRequest rideRequest;

    @Column(nullable = false, updatable = false)
    private short rating;

    @Column(length = 1000, updatable = false)
    private String text;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "hidden_at")
    private OffsetDateTime hiddenAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "hidden_by_id")
    private User hiddenBy;

    @Column(name = "hidden_reason", length = 1000)
    private String hiddenReason;
}
