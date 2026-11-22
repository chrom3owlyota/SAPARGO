package kg.attractor.sapargo.service.impl;


import kg.attractor.sapargo.dto.FavoriteCreateRequest;
import kg.attractor.sapargo.dto.FavoriteResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.FavoriteListingType;
import kg.attractor.sapargo.repository.*;
import kg.attractor.sapargo.service.FavoriteService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
public class FavoriteServiceImpl implements FavoriteService {

    private final FavoriteRepository favoriteRepository;
    private final UserService userService;
    private final TripRepository tripRepository;
    private final CargoRequestRepository cargoRequestRepository;
    private final ParcelOrderRepository parcelOrderRepository;
    private final ParcelRequestRepository parcelRequestRepository;
    private final RideRequestRepository rideRequestRepository;
    private final FreeTransportRepository freeTransportRepository;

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
        this.favoriteRepository = favoriteRepository;
        this.userService = userService;
        this.tripRepository = tripRepository;
        this.cargoRequestRepository = cargoRequestRepository;
        this.parcelOrderRepository = parcelOrderRepository;
        this.parcelRequestRepository = parcelRequestRepository;
        this.rideRequestRepository = rideRequestRepository;
        this.freeTransportRepository = freeTransportRepository;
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

        return switch (favorite.getListingType()) {
            case TRIP -> tripRepository.findById(listingId)
                    .map(item -> response(
                            favorite, "Поездка", item.getStatus().name(),
                            item.getFrom(), item.getTo(),
                            item.getPricePerPassenger()))
                    .orElseGet(() -> unavailable(favorite));

            case CARGO_REQUEST -> cargoRequestRepository.findById(listingId)
                    .map(item -> response(
                            favorite, "Грузовая заявка", item.getStatus().name(),
                            item.getFrom(), item.getTo(), item.getBudget()))
                    .orElseGet(() -> unavailable(favorite));

            case PARCEL_ORDER -> parcelOrderRepository.findById(listingId)
                    .map(item -> response(
                            favorite, "Посылка", item.getStatus().name(),
                            item.getFrom(), item.getTo(), item.getBudget()))
                    .orElseGet(() -> unavailable(favorite));

            case PARCEL_REQUEST -> parcelRequestRepository.findById(listingId)
                    .map(item -> response(
                            favorite, "Заявка на перевозку посылки",
                            item.getStatus().name(),
                            item.getTrip().getFrom(), item.getTrip().getTo(),
                            item.getPrice()))
                    .orElseGet(() -> unavailable(favorite));

            case RIDE_REQUEST -> rideRequestRepository.findById(listingId)
                    .map(item -> response(
                            favorite, "Заявка пассажира", item.getStatus().name(),
                            item.getFrom(), item.getTo(), item.getDesiredPrice()))
                    .orElseGet(() -> unavailable(favorite));

            case FREE_TRANSPORT -> freeTransportRepository.findById(listingId)
                    .map(item -> response(
                            favorite, "Свободный транспорт", item.getStatus().name(),
                            item.getFrom() != null ? item.getFrom() : item.getArea(),
                            item.getTo(), item.getPrice(),
                            item.getPriceUnit().name()))
                    .orElseGet(() -> unavailable(favorite));
        };

    }

    private FavoriteResponse response(
            Favorite favorite,
            String title,
            String status,
            Location from,
            Location to,
            BigDecimal price
    ) {
        return response(favorite, title, status, from, to, price, null);
    }

    private FavoriteResponse response(
            Favorite favorite,
            String title,
            String status,
            Location from,
            Location to,
            BigDecimal price,
            String priceUnit
    ) {
        return new FavoriteResponse(
                favorite.getId(),
                favorite.getListingType(),
                favorite.getListingId(),
                favorite.getCreatedAt(),
                true,
                title,
                status,
                locationName(from),
                locationName(to),
                price == null ? null : price.toPlainString(),
                priceUnit
        );
    }

    private FavoriteResponse unavailable(Favorite favorite) {
        return FavoriteResponse.unavailable(
                favorite.getId(),
                favorite.getListingType(),
                favorite.getListingId(),
                favorite.getCreatedAt()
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