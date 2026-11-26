package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.AnimalRecipientRequest;
import kg.attractor.sapargo.dto.AnimalRecipientResponse;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.*;
import kg.attractor.sapargo.service.RestrictionService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** Recipient contacts are deliberately separate from all public listing/request DTOs. */
@Service
public class DeliveryRecipientService {
    private final CargoRequestRepository cargo;
    private final ParcelOrderRepository parcels;
    private final ParcelRequestRepository tripParcels;
    private final FreeTransportRequestRepository freeRequests;
    private final CargoOfferRepository cargoOffers;
    private final ParcelOfferRepository parcelOffers;
    private final TripRepository trips;
    private final FreeTransportRepository transports;
    private final UserService users;
    private final RestrictionService restrictions;

    public DeliveryRecipientService(CargoRequestRepository cargo, ParcelOrderRepository parcels,
            ParcelRequestRepository tripParcels, FreeTransportRequestRepository freeRequests,
            CargoOfferRepository cargoOffers, ParcelOfferRepository parcelOffers, TripRepository trips,
            FreeTransportRepository transports, UserService users, RestrictionService restrictions) {
        this.cargo=cargo; this.parcels=parcels; this.tripParcels=tripParcels; this.freeRequests=freeRequests;
        this.cargoOffers=cargoOffers; this.parcelOffers=parcelOffers; this.trips=trips; this.transports=transports;
        this.users=users; this.restrictions=restrictions;
    }

    @Transactional(readOnly = true)
    public AnimalRecipientResponse get(String kind, UUID id) {
        User viewer = users.getCurrentUser();
        Access access = load(kind, id, viewer, false);
        boolean owner = access.owner().getId().equals(viewer.getId());
        if (!owner && !access.selectedDriver()) throw OfferMapper.notFound();
        return DeliveryRecipients.view(access.value(), owner && access.editable());
    }

    @Transactional
    public AnimalRecipientResponse update(String kind, UUID id, AnimalRecipientRequest input) {
        User viewer = users.getCurrentUser();
        Access access = load(kind, id, viewer, true);
        if (!access.owner().getId().equals(viewer.getId())) throw OfferMapper.notFound();
        restrictions.requireCanAct(viewer);
        if (!access.editable()) throw OfferMapper.conflict("recipient_edit_closed");
        if (input == null) throw new kg.attractor.sapargo.exception.ApiException(
                org.springframework.http.HttpStatus.BAD_REQUEST, "validation_failed", java.util.Map.of("recipient", "required"));
        var value = DeliveryRecipients.create(access.owner(), input);
        access.set().accept(value);
        access.flush().run();
        return DeliveryRecipients.view(value, true);
    }

    private Access load(String kind, UUID id, User viewer, boolean lock) {
        var now = OffsetDateTime.now();
        var today = LocalDate.now(OfferMapper.BISHKEK);
        return switch (kind) {
            case "cargo-requests" -> {
                var item = (lock ? cargo.findByIdForUpdate(id) : cargo.findById(id)).orElseThrow(OfferMapper::notFound);
                if (item.getRequestType() != CargoRequestKind.CARGO) throw OfferMapper.notFound();
                DeliveryRecipient value = null;
                if (item.getRecipientType() != null) {
                    value = new DeliveryRecipient(); value.setType(item.getRecipientType());
                    value.setName(item.getRecipientName()); value.setPhone(item.getRecipientPhone());
                    value.setHandoverComment(item.getHandoverComment());
                }
                boolean driver = (item.getStatus() == CargoRequestStatus.DRIVER_SELECTED || item.getStatus() == CargoRequestStatus.COMPLETED)
                        && cargoOffers.existsByCargoRequest_IdAndVehicle_Owner_IdAndStatusIn(id, viewer.getId(), List.of(CargoOfferStatus.ACCEPTED));
                yield new Access(item.getClient(), value, AnimalRecipientService.editable(item), driver,
                        next -> { item.setRecipientType(next.getType()); item.setRecipientName(next.getName());
                            item.setRecipientPhone(next.getPhone()); item.setHandoverComment(next.getHandoverComment()); }, cargo::flush);
            }
            case "parcel-orders" -> {
                var item = (lock ? parcels.findByIdForUpdate(id) : parcels.findById(id)).orElseThrow(OfferMapper::notFound);
                boolean driver = (item.getStatus() == ParcelOrderStatus.DRIVER_SELECTED || item.getStatus() == ParcelOrderStatus.COMPLETED)
                        && parcelOffers.existsByParcelOrder_IdAndVehicle_Owner_IdAndStatusIn(id, viewer.getId(), List.of(ParcelOfferStatus.ACCEPTED));
                boolean editable = item.getStatus() == ParcelOrderStatus.OPEN && item.getRemovedAt() == null
                        && !item.getDeliveryDate().isBefore(today);
                yield new Access(item.getSender(), item.getRecipient(), editable, driver, item::setRecipient, parcels::flush);
            }
            case "parcel-requests" -> {
                if (lock) {
                    UUID parent = tripParcels.findTripIdById(id).orElseThrow(OfferMapper::notFound);
                    trips.findByIdForUpdate(parent).orElseThrow(OfferMapper::notFound);
                }
                var item = tripParcels.findById(id).orElseThrow(OfferMapper::notFound);
                Trip trip = item.getTrip();
                boolean driver = trip.getDriver().getId().equals(viewer.getId())
                        && (item.getStatus() == ParcelRequestStatus.CONFIRMED || item.getStatus() == ParcelRequestStatus.COMPLETED);
                boolean editable = (item.getStatus() == ParcelRequestStatus.WAITING_PRICE || item.getStatus() == ParcelRequestStatus.PRICE_OFFERED)
                        && trip.getStatus() == TripStatus.PUBLISHED && trip.getRemovedAt() == null && trip.getDepartureAt().isAfter(now);
                yield new Access(item.getSender(), item.getRecipient(), editable, driver, item::setRecipient, tripParcels::flush);
            }
            case "free-transport-requests" -> {
                if (lock) {
                    UUID parent = freeRequests.findFreeTransportIdById(id).orElseThrow(OfferMapper::notFound);
                    transports.findByIdForUpdate(parent).orElseThrow(OfferMapper::notFound);
                }
                var item = freeRequests.findById(id).orElseThrow(OfferMapper::notFound);
                FreeTransport transport = item.getFreeTransport();
                boolean driver = transport.getDriver().getId().equals(viewer.getId())
                        && (item.getStatus() == FreeTransportRequestStatus.ACCEPTED || item.getStatus() == FreeTransportRequestStatus.COMPLETED);
                boolean editable = item.getStatus() == FreeTransportRequestStatus.PENDING && !item.getDate().isBefore(today)
                        && transport.getStatus() == FreeTransportStatus.OPEN && transport.getRemovedAt() == null && transport.getAvailableUntil().isAfter(now);
                yield new Access(item.getClient(), item.getRecipient(), editable, driver, item::setRecipient, freeRequests::flush);
            }
            default -> throw OfferMapper.notFound();
        };
    }

    private record Access(User owner, DeliveryRecipient value, boolean editable, boolean selectedDriver,
                          Consumer<DeliveryRecipient> set, Runnable flush) {}
}
