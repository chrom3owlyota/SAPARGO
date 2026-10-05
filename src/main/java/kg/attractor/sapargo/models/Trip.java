package kg.attractor.sapargo.models;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "trips")
public class Trip {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "driver_id", nullable = false)
    private User driver;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vehicle_id", nullable = false)
    private Vehicle vehicle;

    @Column(name = "from_label", nullable = false, length = 255)
    private String fromLabel;

    @Column(name = "to_label", nullable = false, length = 255)
    private String toLabel;

    @Column(name = "departure_at", nullable = false, columnDefinition = "timestamp with time zone")
    private OffsetDateTime departureAt;

    @Column(name = "offered_seats", nullable = false)
    private int offeredSeats;

    @Column(name = "price_per_passenger", precision = 10, scale = 2)
    private BigDecimal pricePerPassenger;

    @Column(nullable = false, length = 20)
    private String status = "PUBLISHED";

    @OneToMany(mappedBy = "trip")
    private List<PassengerRequest> passengerRequests = new ArrayList<>();

    @OneToMany(mappedBy = "trip")
    private List<ParcelRequest> parcelRequests = new ArrayList<>();
}
