package kg.attractor.sapargo.repository;

import jakarta.persistence.EntityManager;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class ReviewTargetRepository {
    private final EntityManager entities;

    public ReviewTargetRepository(EntityManager entities) {
        this.entities = entities;
    }

    public Optional<Subject> find(ReviewType type, UUID id) {
        return Optional.ofNullable(switch (type) {
            case PASSENGER -> passenger(id);
            case PARCEL -> parcel(id);
            case CARGO -> cargo(id);
            case FREE_TRANSPORT -> freeTransport(id);
            case PARCEL_ORDER -> parcelOrder(id);
            case RIDE -> ride(id);
        });
    }

    private Subject passenger(UUID id) {
        PassengerRequest request = entities.find(PassengerRequest.class, id);
        return request == null ? null : new Subject(request.getPassenger(), request.getTrip().getDriver(),
                request.getStatus() == PassengerRequestStatus.COMPLETED, request, null, null, null, null, null);
    }

    private Subject parcel(UUID id) {
        ParcelRequest request = entities.find(ParcelRequest.class, id);
        return request == null ? null : new Subject(request.getSender(), request.getTrip().getDriver(),
                request.getStatus() == ParcelRequestStatus.COMPLETED, null, request, null, null, null, null);
    }

    private Subject cargo(UUID id) {
        CargoRequest request = entities.find(CargoRequest.class, id);
        if (request == null) return null;
        List<User> drivers = entities.createQuery("""
                select o.vehicle.owner from CargoOffer o where o.cargoRequest.id = :id and o.status = :status
                """, User.class).setParameter("id", id).setParameter("status", CargoOfferStatus.ACCEPTED).getResultList();
        return new Subject(request.getClient(), onlyDriver(drivers), request.getStatus() == CargoRequestStatus.COMPLETED,
                null, null, request, null, null, null);
    }

    private Subject parcelOrder(UUID id) {
        ParcelOrder order = entities.find(ParcelOrder.class, id);
        if (order == null) return null;
        List<User> drivers = entities.createQuery("""
                select o.vehicle.owner from ParcelOffer o where o.parcelOrder.id = :id and o.status = :status
                """, User.class).setParameter("id", id).setParameter("status", ParcelOfferStatus.ACCEPTED).getResultList();
        return new Subject(order.getSender(), onlyDriver(drivers), order.getStatus() == ParcelOrderStatus.COMPLETED,
                null, null, null, null, order, null);
    }

    private Subject ride(UUID id) {
        RideRequest request = entities.find(RideRequest.class, id);
        if (request == null) return null;
        List<User> drivers = entities.createQuery("""
                select o.driver from RideOffer o where o.rideRequest.id = :id and o.status = :status
                """, User.class).setParameter("id", id).setParameter("status", RideOfferStatus.ACCEPTED).getResultList();
        return new Subject(request.getPassenger(), onlyDriver(drivers), request.getStatus() == RideRequestStatus.COMPLETED,
                null, null, null, null, null, request);
    }

    private Subject freeTransport(UUID id) {
        FreeTransportRequest request = entities.find(FreeTransportRequest.class, id);
        return request == null ? null : new Subject(request.getClient(), request.getFreeTransport().getDriver(),
                request.getStatus() == FreeTransportRequestStatus.COMPLETED, null, null, null, request, null, null);
    }

    private static User onlyDriver(List<User> drivers) {
        return drivers.size() == 1 ? drivers.get(0) : null;
    }

    public record Subject(User client, User driver, boolean completed, PassengerRequest passenger,
                          ParcelRequest parcel, CargoRequest cargo, FreeTransportRequest freeTransportRequest,
                          ParcelOrder parcelOrder, RideRequest rideRequest) { }
}
