package kg.attractor.sapargo.service.moderation;

import kg.attractor.sapargo.dto.OrderConditionsResponse;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.ParcelModerationRepository;
import kg.attractor.sapargo.service.impl.OfferMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.OffsetDateTime;
import java.util.*;
import static kg.attractor.sapargo.service.impl.OfferMapper.*;
import static kg.attractor.sapargo.service.moderation.ModerationMapper.*;

@Service
@Transactional(readOnly = true)
public class ParcelModerationService {
    private final ParcelModerationRepository orders;

    public ParcelModerationService(ParcelModerationRepository orders) {
        this.orders = orders;
    }

    public ModeratedOrder parcelOrder(UUID id, boolean lock) {
        ParcelOrder order = (lock ? orders.lockOrder(id) : orders.findOrder(id))
                .orElseThrow(OfferMapper::notFound);
        ParcelOffer offer = orders.findOffers(id, ParcelOfferStatus.ACCEPTED).stream()
                .findFirst().orElseThrow(OfferMapper::notFound);
        OrderConditionsResponse conditions = new OrderConditionsResponse(location(order.getFrom()),
                location(order.getTo()), null, toBishkek(offer.getPickupAt()), order.getDeliveryDate(),
                price(offer.getPrice()), null, null, order.getDescription(), offer.getComment(),
                toPublicVehicle(offer.getVehicle(), offer.getVehicleSnapshot()));
        Map<String, UUID> entities = new LinkedHashMap<>();
        entities.put("PARCEL_ORDER", id);
        entities.put("PARCEL_OFFER", offer.getId());
        return new ModeratedOrder(OrderType.PARCEL_ORDER, id, order.getPublicId(), order.getStatus().name(), order.getCreatedAt(),
                order.getUpdatedAt(), order.getSender(), offer.getVehicle().getOwner(), conditions, entities,
                order.getStatus() == ParcelOrderStatus.DRIVER_SELECTED,
                link(ListingType.PARCEL_ORDER, id),
                () -> order.setStatus(ParcelOrderStatus.CANCELLED));
    }

    @Transactional
    public ListingRemoval remove(UUID id, String reason, OffsetDateTime now) {
        ParcelOrder order = orders.lockOrder(id).orElseThrow(OfferMapper::notFound);
        if (order.getRemovedAt() != null) return ListingRemoval.unchanged(order.getSender());
        order.setRemovedAt(now);
        order.setRemovalReason(reason);
        List<Runnable> close = new ArrayList<>();
        for (ParcelOffer pending : orders.findOffers(id, ParcelOfferStatus.PENDING)) {
            close.add(() -> pending.setStatus(ParcelOfferStatus.NOT_SELECTED));
        }
        return new ListingRemoval(true, order.getSender(), order.getStatus().name(), close);
    }
}
