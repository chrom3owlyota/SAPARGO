package kg.attractor.sapargo.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import org.springframework.stereotype.Repository;
import java.util.*;

@Repository
public class CargoModerationRepository {
    private final EntityManager entities;

    public CargoModerationRepository(EntityManager entities) {
        this.entities = entities;
    }

    public Optional<CargoRequest> findRequest(UUID id) {
        return Optional.ofNullable(entities.find(CargoRequest.class, id));
    }

    public Optional<CargoRequest> lockRequest(UUID id) {
        return Optional.ofNullable(entities.find(CargoRequest.class, id, LockModeType.PESSIMISTIC_WRITE));
    }

    public List<CargoOffer> findOffers(UUID id, CargoOfferStatus status) {
        return entities.createQuery("select o from CargoOffer o where o.cargoRequest.id = :id and o.status = :status", CargoOffer.class)
                .setParameter("id", id)
                .setParameter("status", status)
                .getResultList();
    }
}
