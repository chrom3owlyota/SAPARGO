package kg.attractor.sapargo.service.moderation;

import kg.attractor.sapargo.dto.OrderConditionsResponse;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.TripModerationRepository;
import kg.attractor.sapargo.service.impl.OfferMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.*;
import static kg.attractor.sapargo.service.impl.OfferMapper.*;
import static kg.attractor.sapargo.service.moderation.ModerationMapper.*;

@Service
@Transactional(readOnly = true)
public class TripModerationService {
    private final TripModerationRepository orders;

    public TripModerationService(TripModerationRepository orders) {
        this.orders = orders;
    }

    public ModeratedOrder passenger(UUID id, boolean lock) {
        if (lock) {
            UUID tripId = orders.findPassengerTripId(id).orElseThrow(OfferMapper::notFound);
            orders.lockTrip(tripId).orElseThrow(OfferMapper::notFound);
        }
        PassengerRequest request = orders.findPassenger(id).orElseThrow(OfferMapper::notFound);
        Trip trip = request.getTrip();
        BigDecimal price = request.getAgreedPrice() != null ? request.getAgreedPrice() : trip.getPricePerPassenger();
        OrderConditionsResponse conditions = new OrderConditionsResponse(location(trip.getFrom()), location(trip.getTo()),
                null, toBishkek(trip.getDepartureAt()), null, price(price), null, 1, null, trip.getComment(),
                toPublicVehicle(trip.getVehicle(), trip.getVehicleSnapshot()));
        return new ModeratedOrder(OrderType.PASSENGER, id, request.getPublicId(), request.getStatus().name(), request.getCreatedAt(),
                request.getUpdatedAt(), request.getPassenger(), trip.getDriver(), conditions,
                Map.of("PASSENGER_REQUEST", id), request.getStatus() == PassengerRequestStatus.CONFIRMED,
                link(ListingType.TRIP, trip.getId()),
                () -> request.setStatus(PassengerRequestStatus.CANCELLED));
    }

    public ModeratedOrder parcel(UUID id, boolean lock) {
        if (lock) {
            UUID tripId = orders.findParcelTripId(id).orElseThrow(OfferMapper::notFound);
            orders.lockTrip(tripId).orElseThrow(OfferMapper::notFound);
        }
        ParcelRequest request = orders.findParcel(id).orElseThrow(OfferMapper::notFound);
        Trip trip = request.getTrip();
        OrderConditionsResponse conditions = new OrderConditionsResponse(location(trip.getFrom()), location(trip.getTo()),
                null, toBishkek(trip.getDepartureAt()), null,
                price(request.getPrice() == null ? trip.getParcelPrice() : request.getPrice()), null, null,
                request.getDescription(), trip.getComment(), toPublicVehicle(trip.getVehicle(), trip.getVehicleSnapshot()));
        return new ModeratedOrder(OrderType.PARCEL, id, request.getPublicId(), request.getStatus().name(), request.getCreatedAt(),
                request.getUpdatedAt(), request.getSender(), trip.getDriver(), conditions,
                Map.of("PARCEL_REQUEST", id), request.getStatus() == ParcelRequestStatus.CONFIRMED,
                link(ListingType.TRIP, trip.getId()),
                () -> request.setStatus(ParcelRequestStatus.CANCELLED));
    }

    @Transactional
    public ListingRemoval remove(UUID id, String reason, OffsetDateTime now) {
        Trip trip = orders.lockTrip(id).orElseThrow(OfferMapper::notFound);
        if (trip.getRemovedAt() != null) return ListingRemoval.unchanged(trip.getDriver());
        trip.setRemovedAt(now);
        trip.setRemovalReason(reason);
        List<Runnable> close = new ArrayList<>();
        for (PassengerRequest pending : orders.findPassengers(id,
                List.of(PassengerRequestStatus.PENDING))) {
            close.add(() -> pending.setStatus(PassengerRequestStatus.CLOSED));
        }
        for (ParcelRequest pending : orders.findParcels(id,
                List.of(ParcelRequestStatus.WAITING_PRICE, ParcelRequestStatus.PRICE_OFFERED))) {
            close.add(() -> pending.setStatus(ParcelRequestStatus.CLOSED));
        }
        return new ListingRemoval(true, trip.getDriver(), trip.getStatus().name(), close);
    }
}
