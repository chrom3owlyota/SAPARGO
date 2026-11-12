package kg.attractor.sapargo.service.moderation;

import kg.attractor.sapargo.dto.OrderConditionsResponse;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.RideModerationRepository;
import kg.attractor.sapargo.service.impl.OfferMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.OffsetDateTime;
import java.util.*;
import static kg.attractor.sapargo.service.impl.OfferMapper.*;
import static kg.attractor.sapargo.service.moderation.ModerationMapper.*;

@Service
@Transactional(readOnly = true)
public class RideModerationService {
    private final RideModerationRepository orders;
    private final kg.attractor.sapargo.service.VehicleService vehicles;

    public RideModerationService(RideModerationRepository orders, kg.attractor.sapargo.service.VehicleService vehicles) {
        this.orders = orders;
        this.vehicles = vehicles;
    }

    public ModeratedOrder ride(UUID id, boolean lock) {
        RideRequest ride = (lock ? orders.lockRequest(id) : orders.findRequest(id))
                .orElseThrow(OfferMapper::notFound);
        RideOffer offer = orders.findOffers(id, RideOfferStatus.ACCEPTED).stream().findFirst()
                .or(() -> orders.findOffers(id, RideOfferStatus.CANCELLED).stream().findFirst())
                .orElseThrow(OfferMapper::notFound);
        OrderConditionsResponse conditions = new OrderConditionsResponse(location(ride.getFrom()), location(ride.getTo()),
                null, toBishkek(ride.getDepartureAt()), null, price(offer.getPrice()), null, ride.getPassengers(),
                null, ride.getComment(), offer.getVehicleSnapshot() != null ? toPublicVehicle(offer.getVehicleSnapshot())
                        : vehicles.findOptionalByOwnerId(offer.getDriver().getId()).map(OfferMapper::toPublicVehicle).orElse(null));
        Map<String, UUID> entities = new LinkedHashMap<>();
        entities.put("RIDE_REQUEST", id);
        entities.put("RIDE_OFFER", offer.getId());
        return new ModeratedOrder(OrderType.RIDE, id, ride.getPublicId(), ride.getStatus().name(), ride.getCreatedAt(), ride.getUpdatedAt(),
                ride.getPassenger(), offer.getDriver(), conditions, entities,
                ride.getStatus() == RideRequestStatus.DRIVER_SELECTED,
                link(ListingType.RIDE_REQUEST, id),
                () -> {
                    offer.setStatus(RideOfferStatus.CANCELLED);
                    ride.setStatus(RideRequestStatus.CANCELLED);
                });
    }

    @Transactional
    public ListingRemoval remove(UUID id, String reason, OffsetDateTime now) {
        RideRequest ride = orders.lockRequest(id).orElseThrow(OfferMapper::notFound);
        if (ride.getRemovedAt() != null) return ListingRemoval.unchanged(ride.getPassenger());
        ride.setRemovedAt(now);
        ride.setRemovalReason(reason);
        List<Runnable> close = new ArrayList<>();
        for (RideOffer pending : orders.findOffers(id, RideOfferStatus.PENDING)) {
            close.add(() -> pending.setStatus(RideOfferStatus.NOT_SELECTED));
        }
        return new ListingRemoval(true, ride.getPassenger(), ride.getStatus().name(), close);
    }
}
