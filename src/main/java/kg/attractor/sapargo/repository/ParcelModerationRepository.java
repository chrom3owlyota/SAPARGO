package kg.attractor.sapargo.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import org.springframework.stereotype.Repository;
import java.util.*;

@Repository
public class ParcelModerationRepository {
    private final EntityManager entities;

    public ParcelModerationRepository(EntityManager entities) {
        this.entities = entities;
    }

    public Optional<ParcelOrder> findOrder(UUID id) {
        return Optional.ofNullable(entities.find(ParcelOrder.class, id));
    }

    public Optional<ParcelOrder> lockOrder(UUID id) {
        return Optional.ofNullable(entities.find(ParcelOrder.class, id, LockModeType.PESSIMISTIC_WRITE));
    }

    public List<ParcelOffer> findOffers(UUID id, ParcelOfferStatus status) {
        return entities.createQuery("select o from ParcelOffer o where o.parcelOrder.id = :id and o.status = :status", ParcelOffer.class)
                .setParameter("id", id)
                .setParameter("status", status)
                .getResultList();
    }
}
