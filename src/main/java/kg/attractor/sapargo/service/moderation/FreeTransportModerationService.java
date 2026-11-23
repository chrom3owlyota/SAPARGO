package kg.attractor.sapargo.service.moderation;

import kg.attractor.sapargo.dto.OrderConditionsResponse;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.FreeTransportModerationRepository;
import kg.attractor.sapargo.service.impl.OfferMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.OffsetDateTime;
import java.util.*;
import static kg.attractor.sapargo.service.impl.OfferMapper.*;
import static kg.attractor.sapargo.service.moderation.ModerationMapper.*;

@Service
@Transactional(readOnly = true)
public class FreeTransportModerationService {
    private final FreeTransportModerationRepository orders;

    public FreeTransportModerationService(FreeTransportModerationRepository orders) {
        this.orders = orders;
    }

    public ModeratedOrder freeTransport(UUID id, boolean lock) {
        if (lock) {
            UUID transportId = orders.findTransportId(id).orElseThrow(OfferMapper::notFound);
            orders.lockTransport(transportId).orElseThrow(OfferMapper::notFound);
        }
        FreeTransportRequest request = orders.findRequest(id).orElseThrow(OfferMapper::notFound);
        FreeTransport transport = request.getFreeTransport();
        OrderConditionsResponse conditions = new OrderConditionsResponse(location(transport.getFrom()),
                location(transport.getTo()), location(transport.getArea()), null, request.getDate(),
                price(request.getAgreedPrice() == null ? transport.getPrice() : request.getAgreedPrice()), transport.getPriceUnit().name(), null, request.getDescription(),
                request.getComment(), toPublicVehicle(transport.getVehicle(), transport.getVehicleSnapshot()));
        return new ModeratedOrder(OrderType.FREE_TRANSPORT, id, request.getPublicId(), request.getStatus().name(), request.getCreatedAt(),
                request.getUpdatedAt(), request.getClient(), transport.getDriver(), conditions,
                Map.of("FREE_TRANSPORT_REQUEST", id), request.getStatus() == FreeTransportRequestStatus.ACCEPTED,
                link(ListingType.FREE_TRANSPORT, transport.getId()),
                () -> {
                    request.setStatus(FreeTransportRequestStatus.CANCELLED);
                    transport.setStatus(FreeTransportStatus.WITHDRAWN);
                });
    }

    @Transactional
    public ListingRemoval remove(UUID id, String reason, OffsetDateTime now) {
        FreeTransport transport = orders.lockTransport(id).orElseThrow(OfferMapper::notFound);
        if (transport.getRemovedAt() != null) return ListingRemoval.unchanged(transport.getDriver());
        transport.setRemovedAt(now);
        transport.setRemovalReason(reason);
        List<Runnable> close = List.of(() -> {
            orders.flush();
            orders.closePending(id, FreeTransportRequestStatus.PENDING,
                    FreeTransportRequestStatus.CLOSED, now);
        });
        return new ListingRemoval(true, transport.getDriver(), transport.getStatus().name(), close);
    }
}
