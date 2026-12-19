package kg.attractor.sapargo.service.impl;


import kg.attractor.sapargo.dto.FavoriteCreateRequest;
import kg.attractor.sapargo.dto.FavoriteResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.CargoRequestKind;
import kg.attractor.sapargo.models.enums.FavoriteListingType;
import kg.attractor.sapargo.repository.*;
import kg.attractor.sapargo.service.FavoriteService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

@Service
public class FavoriteServiceImpl implements FavoriteService {

    private static final ZoneId BISHKEK = ZoneId.of("Asia/Bishkek");

    private final FavoriteRepository favoriteRepository;
    private final UserService userService;
    private final TripRepository tripRepository;
    private final CargoRequestRepository cargoRequestRepository;
    private final ParcelOrderRepository parcelOrderRepository;
    private final ParcelRequestRepository parcelRequestRepository;
    private final RideRequestRepository rideRequestRepository;
    private final FreeTransportRepository freeTransportRepository;
    private final Clock clock;

    @Autowired
    public FavoriteServiceImpl(
            FavoriteRepository favoriteRepository,
            UserService userService,
            TripRepository tripRepository,
            CargoRequestRepository cargoRequestRepository,
            ParcelOrderRepository parcelOrderRepository,
            ParcelRequestRepository parcelRequestRepository,
            RideRequestRepository rideRequestRepository,
            FreeTransportRepository freeTransportRepository
    ) {
        this(favoriteRepository, userService, tripRepository, cargoRequestRepository,
                parcelOrderRepository, parcelRequestRepository, rideRequestRepository,
                freeTransportRepository, Clock.systemUTC());
    }

    FavoriteServiceImpl(
            FavoriteRepository favoriteRepository,
            UserService userService,
            TripRepository tripRepository,
            CargoRequestRepository cargoRequestRepository,
            ParcelOrderRepository parcelOrderRepository,
            ParcelRequestRepository parcelRequestRepository,
            RideRequestRepository rideRequestRepository,
            FreeTransportRepository freeTransportRepository,
            Clock clock
    ) {
        this.favoriteRepository = favoriteRepository;
        this.userService = userService;
        this.tripRepository = tripRepository;
        this.cargoRequestRepository = cargoRequestRepository;
        this.parcelOrderRepository = parcelOrderRepository;
        this.parcelRequestRepository = parcelRequestRepository;
        this.rideRequestRepository = rideRequestRepository;
        this.freeTransportRepository = freeTransportRepository;
        this.clock = clock;
    }

    @Transactional
    @Override
    public FavoriteResponse add(FavoriteCreateRequest request) {
        User user = userService.getCurrentUser();

        var existing = favoriteRepository
                .findByUserAndListingTypeAndListingId(
                        user, request.listingType(), request.listingId());

        if (existing.isPresent()) {
            return toResponse(existing.get());
        }

        ensureListingExists(request.listingType(), request.listingId());

        favoriteRepository.insertIfAbsent(
                UUID.randomUUID(),
                user.getId(),
                request.listingType().name(),
                request.listingId()
        );

        return favoriteRepository
                .findByUserAndListingTypeAndListingId(
                        user, request.listingType(), request.listingId())
                .map(this::toResponse)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        "favorite_save_failed"
                ));
    }

    @Transactional(readOnly = true)
    @Override
    public List<FavoriteResponse> getMine() {
        User user = userService.getCurrentUser();

        return favoriteRepository.findAllByUserOrderByCreatedAtDesc(user)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    @Override
    public void remove(UUID favoriteId) {
        User user = userService.getCurrentUser();

        Favorite favorite = favoriteRepository.findById(favoriteId)
                .filter(item -> item.getUser().getId().equals(user.getId()))
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "favorite_not_found"));

        favoriteRepository.delete(favorite);
    }

    private void ensureListingExists(
            FavoriteListingType type,
            UUID listingId
    ) {
        boolean exists = switch (type) {
            case TRIP -> tripRepository.existsById(listingId);
            case CARGO_REQUEST -> cargoRequestRepository.existsById(listingId);
            case PARCEL_ORDER -> parcelOrderRepository.existsById(listingId);
            case PARCEL_REQUEST -> parcelRequestRepository.existsById(listingId);
            case RIDE_REQUEST -> rideRequestRepository.existsById(listingId);
            case FREE_TRANSPORT -> freeTransportRepository.existsById(listingId);
        };

        if (!exists) {
            throw new ApiException(HttpStatus.NOT_FOUND, "listing_not_found");
        }
    }

    private FavoriteResponse toResponse(Favorite favorite) {
        UUID listingId = favorite.getListingId();
        OffsetDateTime now = OffsetDateTime.now(clock);
        LocalDate today = LocalDate.now(clock.withZone(BISHKEK));

        return switch (favorite.getListingType()) {
            case TRIP -> tripRepository.findById(listingId)
                    .filter(item -> item.getRemovedAt() == null)
                    .map(item -> response(
                            favorite, null, "Поездка", item.getStatus().name(),
                            item.getFrom(), item.getTo(),
                            item.getOfferedSeats() == 0 ? item.getParcelPrice() : item.getPricePerPassenger(), null,
                            state(item.getStatus().name(),
                                    passed(item.getDepartureAt(), now)),
                            item.getDepartureAt(), null, null, null,
                            item))
                    .orElseGet(() -> unavailable(favorite));

            case CARGO_REQUEST -> cargoRequestRepository.findById(listingId)
                    .filter(item -> item.getRemovedAt() == null)
                    .map(item -> response(
                            favorite, item.getRequestType(), cargoTitle(item.getRequestType()),
                            item.getStatus().name(),
                            item.getFrom(), item.getTo(), item.getBudget(), null,
                            state(item.getStatus().name(),
                                    passed(item.getDepartureAt(), now)),
                            item.getDepartureAt(), null, item.getWeightKg(), null, null))
                    .orElseGet(() -> unavailable(favorite));

            case PARCEL_ORDER -> parcelOrderRepository.findById(listingId)
                    .filter(item -> item.getRemovedAt() == null)
                    .map(item -> response(
                            favorite, null, "Посылка", item.getStatus().name(),
                            item.getFrom(), item.getTo(), item.getBudget(), null,
                            state(item.getStatus().name(),
                                    item.getDeliveryDate() != null
                                            && item.getDeliveryDate().isBefore(today)),
                            deliveryMoment(item),
                            item.getDeliveryTime() == null ? item.getDeliveryDate() : null,
                            item.getWeightKg(), null, null))
                    .orElseGet(() -> unavailable(favorite));

            case PARCEL_REQUEST -> parcelRequestRepository.findById(listingId)
                    .filter(item -> item.getTrip().getRemovedAt() == null)
                    .map(item -> response(
                            favorite, null, "Заявка на перевозку посылки",
                            item.getStatus().name(),
                            item.getTrip().getFrom(), item.getTrip().getTo(),
                            item.getPrice() != null ? item.getPrice() : item.getTrip().getParcelPrice(), null,
                            state(item.getStatus().name(),
                                    passed(item.getTrip().getDepartureAt(), now)),
                            item.getTrip().getDepartureAt(), null, null, null, null))
                    .orElseGet(() -> unavailable(favorite));

            case RIDE_REQUEST -> rideRequestRepository.findById(listingId)
                    .filter(item -> item.getRemovedAt() == null)
                    .map(item -> response(
                            favorite, null, "Заявка пассажира", item.getStatus().name(),
                            item.getFrom(), item.getTo(), item.getDesiredPrice(), null,
                            state(item.getStatus().name(),
                                    passed(item.getDepartureAt(), now)),
                            item.getDepartureAt(), null, null, item.getPassengers(), null))
                    .orElseGet(() -> unavailable(favorite));

            case FREE_TRANSPORT -> freeTransportRepository.findById(listingId)
                    .filter(item -> item.getRemovedAt() == null)
                    .map(item -> response(
                            favorite, null, "Свободный транспорт", item.getStatus().name(),
                            item.getFrom() != null ? item.getFrom() : item.getArea(),
                            item.getTo(), item.getPrice(),
                            item.getPriceUnit().name(),
                            state(item.getStatus().name(),
                                    passed(item.getAvailableUntil(), now)),
                            item.getAvailableFrom(), null, null, null, null))
                    .orElseGet(() -> unavailable(favorite));
        };
    }

    private static OffsetDateTime deliveryMoment(ParcelOrder order) {
        if (order.getDeliveryDate() == null || order.getDeliveryTime() == null) {
            return null;
        }
        return order.getDeliveryDate()
                .atTime(order.getDeliveryTime())
                .atZone(BISHKEK)
                .toOffsetDateTime();
    }

    static String state(String status, boolean datePassed) {
        if (status.equals("COMPLETED")) {
            return "COMPLETED";
        }

        if (status.equals("CANCELLED") || status.equals("WITHDRAWN")
                || status.equals("REJECTED") || status.equals("CLOSED")) {
            return "WITHDRAWN";
        }

        boolean waiting = status.equals("OPEN") || status.equals("PUBLISHED")
                || status.equals("WAITING_PRICE") || status.equals("PRICE_OFFERED");

        if (waiting && datePassed) {
            return "EXPIRED";
        }

        return "ACTIVE";
    }

    private static boolean passed(OffsetDateTime date, OffsetDateTime now) {
        return date != null && !date.isAfter(now);
    }

    static String cargoTitle(CargoRequestKind kind) {
        return kind == CargoRequestKind.ANIMALS ? "Перевозка животных" : "Перевозка груза";
    }

    private FavoriteResponse response(
            Favorite favorite,
            CargoRequestKind requestType,
            String title,
            String status,
            Location from,
            Location to,
            BigDecimal price,
            String priceUnit,
            String state,
            OffsetDateTime departureAt,
            LocalDate date,
            BigDecimal weightKg,
            Integer passengers,
            Trip trip
    ) {
        return new FavoriteResponse(
                favorite.getId(),
                favorite.getListingType(),
                favorite.getListingId(),
                requestType,
                OfferMapper.toBishkek(favorite.getCreatedAt()),
                true,
                title,
                status,
                locationName(from),
                locationName(to),
                price == null ? null : price.toPlainString(),
                priceUnit,
                state,
                OfferMapper.toBishkek(departureAt),
                date,
                weightKg,
                passengers,
                trip == null ? null : trip.getOfferedSeats(),
                trip != null && trip.getOfferedSeats() > 0 && trip.isAllowsParcels(),
                trip == null || trip.getParcelPrice() == null ? null : trip.getParcelPrice().toPlainString()
        );
    }

    private FavoriteResponse unavailable(Favorite favorite) {
        return FavoriteResponse.unavailable(
                favorite.getId(),
                favorite.getListingType(),
                favorite.getListingId(),
                OfferMapper.toBishkek(favorite.getCreatedAt())
        );
    }

    private String locationName(Location location) {
        if (location == null) {
            return null;
        }

        if (location.getLocalityName() != null
                && !location.getLocalityName().isBlank()) {
            return location.getLocalityName();
        }

        return location.getLabel();
    }
}