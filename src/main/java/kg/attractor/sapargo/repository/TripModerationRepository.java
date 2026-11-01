package kg.attractor.sapargo.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import org.springframework.stereotype.Repository;
import java.util.*;

@Repository
public class TripModerationRepository {
    private final EntityManager entities;

    public TripModerationRepository(EntityManager entities) {
        this.entities = entities;
    }

    public Optional<Trip> lockTrip(UUID id) {
        return Optional.ofNullable(entities.find(Trip.class, id, LockModeType.PESSIMISTIC_WRITE));
    }

    public Optional<PassengerRequest> findPassenger(UUID id) {
        return Optional.ofNullable(entities.find(PassengerRequest.class, id));
    }

    public Optional<UUID> findPassengerTripId(UUID id) {
        return entities.createQuery("select r.trip.id from PassengerRequest r where r.id = :id", UUID.class)
                .setParameter("id", id)
                .getResultStream().findFirst();
    }

    public List<PassengerRequest> findPassengers(UUID id, List<PassengerRequestStatus> statuses) {
        return entities.createQuery("select r from PassengerRequest r where r.trip.id = :id and r.status in :statuses", PassengerRequest.class)
                .setParameter("id", id)
                .setParameter("statuses", statuses)
                .getResultList();
    }

    public Optional<ParcelRequest> findParcel(UUID id) {
        return Optional.ofNullable(entities.find(ParcelRequest.class, id));
    }

    public Optional<UUID> findParcelTripId(UUID id) {
        return entities.createQuery("select r.trip.id from ParcelRequest r where r.id = :id", UUID.class)
                .setParameter("id", id)
                .getResultStream().findFirst();
    }

    public List<ParcelRequest> findParcels(UUID id, List<ParcelRequestStatus> statuses) {
        return entities.createQuery("select r from ParcelRequest r where r.trip.id = :id and r.status in :statuses", ParcelRequest.class)
                .setParameter("id", id)
                .setParameter("statuses", statuses)
                .getResultList();
    }
}
