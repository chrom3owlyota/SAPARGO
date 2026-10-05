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
@Table(name = "cargo_requests")
public class CargoRequest {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "client_id", nullable = false)
    private User client;

    @Column(name = "from_label", nullable = false, length = 255)
    private String fromLabel;

    @Column(name = "to_label", nullable = false, length = 255)
    private String toLabel;

    @Column(name = "departure_at", nullable = false, columnDefinition = "timestamp with time zone")
    private OffsetDateTime departureAt;

    @Column(name = "cargo_type", nullable = false, length = 200)
    private String cargoType;

    @Column(name = "weight_kg", nullable = false, precision = 10, scale = 2)
    private BigDecimal weightKg;

    @Column(nullable = false, length = 1000)
    private String dimensions;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal budget;

    @Column(length = 1000)
    private String comment;

    @Column(nullable = false, length = 20)
    private String status = "OPEN";

    @OneToMany(mappedBy = "cargoRequest")
    private List<CargoOffer> offers = new ArrayList<>();
}
