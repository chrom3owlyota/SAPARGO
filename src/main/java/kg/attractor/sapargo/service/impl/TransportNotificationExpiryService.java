package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.*;
import kg.attractor.sapargo.service.NotificationService;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

/** Reconciles expired pending requests independently of HTTP page visits. */
@Service
public class TransportNotificationExpiryService {
    private static final ZoneId BISHKEK = ZoneId.of("Asia/Bishkek");
    private static final int BATCH_SIZE = 100;
    private final PassengerRequestRepository passengers;
    private final ParcelRequestRepository parcels;
    private final CargoOfferRepository cargoOffers;
    private final RideOfferRepository rideOffers;
    private final ParcelOfferRepository parcelOffers;
    private final FreeTransportRequestRepository freeRequests;
    private final NotificationService notifications;

    public TransportNotificationExpiryService(PassengerRequestRepository passengers,
            ParcelRequestRepository parcels, CargoOfferRepository cargoOffers,
            RideOfferRepository rideOffers, ParcelOfferRepository parcelOffers,
            FreeTransportRequestRepository freeRequests, NotificationService notifications) {
        this.passengers = passengers;
        this.parcels = parcels;
        this.cargoOffers = cargoOffers;
        this.rideOffers = rideOffers;
        this.parcelOffers = parcelOffers;
        this.freeRequests = freeRequests;
        this.notifications = notifications;
    }

    @Scheduled(initialDelay = 60_000, fixedDelay = 60_000)
    @Transactional
    public void closeExpired() {
        OffsetDateTime now = OffsetDateTime.now();
        LocalDate today = now.atZoneSameInstant(BISHKEK).toLocalDate();
        var batch = PageRequest.of(0, BATCH_SIZE);
        for (PassengerRequest request : passengers.findPendingToClose(PassengerRequestStatus.PENDING,
                TripStatus.PUBLISHED, now, batch)) {
            if (passengers.closeIfPending(request.getId(), PassengerRequestStatus.PENDING,
                    PassengerRequestStatus.CLOSED, now) == 0) continue;
            notifications.send(request.getPassenger(), null, NotificationType.REQUEST_CLOSED,
                    "PASSENGER_REQUEST", request.getId(),
                    "/details.html?type=trip&id=" + request.getTrip().getId(),
                    reason(request.getTrip().getRemovedAt() != null,
                            request.getTrip().getDepartureAt().isAfter(now)));
        }
        for (ParcelRequest request : parcels.findPendingToClose(
                List.of(ParcelRequestStatus.WAITING_PRICE, ParcelRequestStatus.PRICE_OFFERED),
                TripStatus.PUBLISHED, now, batch)) {
            if (parcels.closeIfPending(request.getId(), List.of(ParcelRequestStatus.WAITING_PRICE, ParcelRequestStatus.PRICE_OFFERED),
                    ParcelRequestStatus.CLOSED, now) == 0) continue;
            notifications.send(request.getSender(), null, NotificationType.REQUEST_CLOSED,
                    "PARCEL_REQUEST", request.getId(),
                    "/details.html?type=trip&id=" + request.getTrip().getId(),
                    reason(request.getTrip().getRemovedAt() != null,
                            request.getTrip().getDepartureAt().isAfter(now)));
        }
        for (RideOffer offer : rideOffers.findPendingToClose(RideOfferStatus.PENDING,
                RideRequestStatus.OPEN, now, batch)) {
            if (rideOffers.closeIfPending(offer.getId(), RideOfferStatus.PENDING,
                    RideOfferStatus.NOT_SELECTED, now) == 0) continue;
            notifications.send(offer.getDriver(), null, NotificationType.OFFER_NOT_SELECTED,
                    "RIDE_OFFER", offer.getId(),
                    "/details.html?type=ride&id=" + offer.getRideRequest().getId(),
                    reason(offer.getRideRequest().getRemovedAt() != null,
                            offer.getRideRequest().getDepartureAt().isAfter(now)));
        }
        for (CargoOffer offer : cargoOffers.findPendingToClose(CargoOfferStatus.PENDING,
                CargoRequestStatus.OPEN, now, batch)) {
            if (cargoOffers.closeIfPending(offer.getId(), CargoOfferStatus.PENDING,
                    CargoOfferStatus.NOT_SELECTED, now) == 0) continue;
            notifications.send(offer.getVehicle().getOwner(), null, NotificationType.OFFER_NOT_SELECTED,
                    "CARGO_OFFER", offer.getId(),
                    "/details.html?type=cargo&id=" + offer.getCargoRequest().getId(),
                    reason(offer.getCargoRequest().getRemovedAt() != null,
                            offer.getCargoRequest().getDepartureAt().isAfter(now)));
        }
        for (ParcelOffer offer : parcelOffers.findPendingToClose(ParcelOfferStatus.PENDING,
                ParcelOrderStatus.OPEN, today, batch)) {
            if (parcelOffers.closeIfPending(offer.getId(), ParcelOfferStatus.PENDING,
                    ParcelOfferStatus.NOT_SELECTED, now) == 0) continue;
            notifications.send(offer.getVehicle().getOwner(), null, NotificationType.OFFER_NOT_SELECTED,
                    "PARCEL_OFFER", offer.getId(),
                    "/details.html?type=parcel&id=" + offer.getParcelOrder().getId(),
                    reason(offer.getParcelOrder().getRemovedAt() != null,
                            !offer.getParcelOrder().getDeliveryDate().isBefore(today)));
        }
        for (FreeTransportRequest request : freeRequests.findPendingToClose(FreeTransportRequestStatus.PENDING,
                FreeTransportStatus.OPEN, today, now, batch)) {
            if (freeRequests.closeIfPending(request.getId(), FreeTransportRequestStatus.PENDING,
                    FreeTransportRequestStatus.CLOSED, now) == 0) continue;
            notifications.send(request.getClient(), null, NotificationType.REQUEST_CLOSED,
                    "FREE_TRANSPORT_REQUEST", request.getId(),
                    "/details.html?type=free-transport&id=" + request.getFreeTransport().getId(),
                    reason(request.getFreeTransport().getRemovedAt() != null,
                            request.getDate().compareTo(today) >= 0
                                    && request.getFreeTransport().getAvailableUntil().isAfter(now)));
        }
    }

    private static String reason(boolean removed, boolean notExpired) {
        return removed ? "listing_withdrawn" : notExpired ? "publication_closed" : "expired";
    }
}
