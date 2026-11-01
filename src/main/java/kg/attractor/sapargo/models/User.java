package kg.attractor.sapargo.models;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import kg.attractor.sapargo.models.converters.LanguageConverter;
import kg.attractor.sapargo.models.enums.Language;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Version
    @Column(nullable = false)
    private long version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, unique = true, length = 254)
    private String email;

    @Column(name = "password", nullable = false)
    private String password;

    @Column(length = 20)
    private String phone;

    @Convert(converter = LanguageConverter.class)
    @Column(nullable = false, length = 2)
    private Language language = Language.RU;


    @Column(name = "session_version", nullable = false)
    private int sessionVersion;

    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<UserRole> roleAssignments = new ArrayList<>();

    public void addRole(Role role) {
        boolean alreadyAssigned = roleAssignments.stream()
                .anyMatch(assignment -> assignment.getRole().getId().equals(role.getId()));
        if (!alreadyAssigned) {
            roleAssignments.add(new UserRole(this, role));
        }
    }

    public List<Role> getRoles() {
        return roleAssignments.stream().map(UserRole::getRole).toList();
    }

    @OneToOne(mappedBy = "owner", fetch = FetchType.LAZY)
    private Vehicle vehicle;

    @OneToMany(mappedBy = "driver")
    private List<Trip> trips = new ArrayList<>();

    @OneToMany(mappedBy = "passenger")
    private List<PassengerRequest> passengerRequests = new ArrayList<>();

    @OneToMany(mappedBy = "sender")
    private List<ParcelRequest> parcelRequests = new ArrayList<>();

    @OneToMany(mappedBy = "sender")
    private List<ParcelOrder> parcelOrders = new ArrayList<>();

    @OneToMany(mappedBy = "client")
    private List<CargoRequest> cargoRequests = new ArrayList<>();

    @OneToMany(mappedBy = "author")
    private java.util.List<Review> writtenReviews = new java.util.ArrayList<>();

    @OneToMany(mappedBy = "recipient")
    private java.util.List<Review> receivedReviews = new java.util.ArrayList<>();
}
