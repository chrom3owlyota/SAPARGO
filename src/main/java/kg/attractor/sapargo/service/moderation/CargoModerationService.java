package kg.attractor.sapargo.service.moderation;

import kg.attractor.sapargo.dto.OrderConditionsResponse;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.CargoModerationRepository;
import kg.attractor.sapargo.service.impl.OfferMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.OffsetDateTime;
import java.util.*;
import static kg.attractor.sapargo.service.impl.OfferMapper.*;
import static kg.attractor.sapargo.service.moderation.ModerationMapper.*;

@Service
@Transactional(readOnly = true)
public class CargoModerationService {
    private final CargoModerationRepository orders;

    public CargoModerationService(CargoModerationRepository orders) {
        this.orders = orders;
    }

    public ModeratedOrder cargo(OrderType type, UUID id, boolean lock) {
        CargoRequest request = (lock ? orders.lockRequest(id) : orders.findRequest(id))
                .orElseThrow(OfferMapper::notFound);
        CargoRequestKind kind = type == OrderType.ANIMALS ? CargoRequestKind.ANIMALS : CargoRequestKind.CARGO;
        if (request.getRequestType() != kind) throw OfferMapper.notFound();
        CargoOffer offer = orders.findOffers(id, CargoOfferStatus.ACCEPTED).stream()
                .findFirst().orElseThrow(OfferMapper::notFound);
        String description = kind == CargoRequestKind.ANIMALS
                ? request.getAnimalType() + ", " + request.getAnimalCount()
                : request.getCargoType();
        OrderConditionsResponse conditions = new OrderConditionsResponse(location(request.getFrom()),
                location(request.getTo()), null, toBishkek(request.getDepartureAt()), null, price(offer.getPrice()),
                null, null, description, request.getComment(), toPublicVehicle(offer.getVehicle(), offer.getVehicleSnapshot()));
        Map<String, UUID> entities = new LinkedHashMap<>();
        entities.put("CARGO_REQUEST", id);
        entities.put("CARGO_OFFER", offer.getId());
        return new ModeratedOrder(type, id, request.getPublicId(), request.getStatus().name(), request.getCreatedAt(), request.getUpdatedAt(),
                request.getClient(), offer.getVehicle().getOwner(), conditions, entities,
                request.getStatus() == CargoRequestStatus.DRIVER_SELECTED,
                link(type == OrderType.ANIMALS ? ListingType.ANIMALS : ListingType.CARGO, id),
                () -> request.setStatus(CargoRequestStatus.CANCELLED));
    }

    @Transactional
    public ListingRemoval remove(ListingType type, UUID id, String reason, OffsetDateTime now) {
        CargoRequest request = orders.lockRequest(id).orElseThrow(OfferMapper::notFound);
        CargoRequestKind kind = type == ListingType.ANIMALS ? CargoRequestKind.ANIMALS : CargoRequestKind.CARGO;
        if (request.getRequestType() != kind) throw OfferMapper.notFound();
        if (request.getRemovedAt() != null) return ListingRemoval.unchanged(request.getClient());
        request.setRemovedAt(now);
        request.setRemovalReason(reason);
        List<Runnable> close = new ArrayList<>();
        for (CargoOffer pending : orders.findOffers(id, CargoOfferStatus.PENDING)) {
            close.add(() -> pending.setStatus(CargoOfferStatus.NOT_SELECTED));
        }
        return new ListingRemoval(true, request.getClient(), request.getStatus().name(), close);
    }
}
