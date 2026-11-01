package kg.attractor.sapargo.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import org.springframework.stereotype.Repository;
import java.util.*;

@Repository
public class RideModerationRepository {
    private final EntityManager entities;

    public RideModerationRepository(EntityManager entities) {
        this.entities = entities;
    }

    public Optional<RideRequest> findRequest(UUID id) {
        return Optional.ofNullable(entities.find(RideRequest.class, id));
    }

    public Optional<RideRequest> lockRequest(UUID id) {
        return Optional.ofNullable(entities.find(RideRequest.class, id, LockModeType.PESSIMISTIC_WRITE));
    }

    public List<RideOffer> findOffers(UUID id, RideOfferStatus status) {
        return entities.createQuery("select o from RideOffer o where o.rideRequest.id = :id and o.status = :status", RideOffer.class)
                .setParameter("id", id)
                .setParameter("status", status)
                .getResultList();
    }
}
