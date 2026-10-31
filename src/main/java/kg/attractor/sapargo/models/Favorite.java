
package kg.attractor.sapargo.models;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import kg.attractor.sapargo.models.enums.FavoriteListingType;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(
        name = "favorites",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_favorites_user_listing",
                columnNames = {"user_id", "listing_type", "listing_id"}
        )
)
public class Favorite {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_favorites_user")
    )
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "listing_type", nullable = false, length = 40)
    private FavoriteListingType listingType;

    @Column(name = "listing_id", nullable = false)
    private UUID listingId;

    @Column(
            name = "created_at",
            nullable = false,
            insertable = false,
            updatable = false
    )
    private OffsetDateTime createdAt;

    protected Favorite() {
    }

    public Favorite(User user, FavoriteListingType listingType, UUID listingId) {
        this.user = user;
        this.listingType = listingType;
        this.listingId = listingId;
    }

    public UUID getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public FavoriteListingType getListingType() {
        return listingType;
    }

    public UUID getListingId() {
        return listingId;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
