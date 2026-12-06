package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.FavoriteCreateRequest;
import kg.attractor.sapargo.dto.FavoriteResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.Favorite;
import kg.attractor.sapargo.models.FreeTransport;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.ParcelOrder;
import kg.attractor.sapargo.models.RideRequest;
import kg.attractor.sapargo.models.Trip;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.CargoRequestKind;
import kg.attractor.sapargo.models.enums.CargoRequestStatus;
import kg.attractor.sapargo.models.enums.FavoriteListingType;
import kg.attractor.sapargo.models.enums.FreeTransportPriceUnit;
import kg.attractor.sapargo.models.enums.FreeTransportStatus;
import kg.attractor.sapargo.models.enums.TripStatus;
import kg.attractor.sapargo.repository.FavoriteRepository;
import kg.attractor.sapargo.repository.TripRepository;
import kg.attractor.sapargo.repository.CargoRequestRepository;
import kg.attractor.sapargo.repository.ParcelOrderRepository;
import kg.attractor.sapargo.repository.ParcelRequestRepository;
import kg.attractor.sapargo.repository.RideRequestRepository;
import kg.attractor.sapargo.repository.FreeTransportRepository;
import kg.attractor.sapargo.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class FavoriteServiceImplTest {

    private final FavoriteRepository favorites = mock(FavoriteRepository.class);
    private final UserService userService = mock(UserService.class);
    private final TripRepository trips = mock(TripRepository.class);
    private final CargoRequestRepository cargoRequests =
            mock(CargoRequestRepository.class);
    private final ParcelOrderRepository parcelOrders =
            mock(ParcelOrderRepository.class);
    private final ParcelRequestRepository parcelRequests =
            mock(ParcelRequestRepository.class);
    private final RideRequestRepository rideRequests =
            mock(RideRequestRepository.class);
    private final FreeTransportRepository freeTransports =
            mock(FreeTransportRepository.class);
    private final Clock clock = Clock.fixed(
            Instant.parse("2026-11-22T09:00:00Z"), ZoneOffset.UTC);
    private final OffsetDateTime now = OffsetDateTime.now(clock);

    private final FavoriteServiceImpl service = new FavoriteServiceImpl(
            favorites,
            userService,
            trips,
            cargoRequests,
            parcelOrders,
            parcelRequests,
            rideRequests,
            freeTransports,
            clock
    );

    private final UUID listingId = UUID.randomUUID();
    private final UUID favoriteId = UUID.randomUUID();

    private User owner;
    private User anotherUser;
    private Trip trip;

    @BeforeEach
    void prepare() {
        owner = user();
        anotherUser = user();

        trip = mock(Trip.class);
        when(trip.getStatus()).thenReturn(TripStatus.PUBLISHED);
        when(trips.existsById(listingId)).thenReturn(true);
        when(trips.findById(listingId)).thenReturn(Optional.of(trip));

        when(userService.getCurrentUser()).thenReturn(owner);
    }

    @Test
    void addsFavoriteForCurrentUser() {
        Favorite saved = favorite(owner, listingId);

        when(favorites.findByUserAndListingTypeAndListingId(
                owner, FavoriteListingType.TRIP, listingId
        )).thenReturn(Optional.empty(), Optional.of(saved));

        when(trips.existsById(listingId)).thenReturn(true);

        when(favorites.insertIfAbsent(
                any(UUID.class),
                eq(owner.getId()),
                eq(FavoriteListingType.TRIP.name()),
                eq(listingId)
        )).thenReturn(1);

        FavoriteResponse result = service.add(
                new FavoriteCreateRequest(
                        FavoriteListingType.TRIP, listingId
                )
        );

        assertEquals(FavoriteListingType.TRIP, result.listingType());
        assertEquals(listingId, result.listingId());
        assertTrue(result.available());
        assertEquals("Поездка", result.title());

        verify(favorites).insertIfAbsent(
                any(UUID.class),
                eq(owner.getId()),
                eq(FavoriteListingType.TRIP.name()),
                eq(listingId)
        );
    }

    @Test
    void repeatedAddReturnsExistingFavoriteWithoutSavingDuplicate() {
        Favorite existing = favorite(owner, listingId);

        when(favorites.findByUserAndListingTypeAndListingId(
                owner, FavoriteListingType.TRIP, listingId
        )).thenReturn(Optional.of(existing));

        FavoriteResponse result = service.add(
                new FavoriteCreateRequest(
                        FavoriteListingType.TRIP, listingId
                )
        );

        assertEquals(listingId, result.listingId());
        assertTrue(result.available());

        verify(favorites, never()).insertIfAbsent(
                any(UUID.class),
                eq(owner.getId()),
                eq(FavoriteListingType.TRIP.name()),
                eq(listingId)
        );
    }
    @Test
    void rejectsAddingMissingListing() {
        when(favorites.findByUserAndListingTypeAndListingId(
                owner, FavoriteListingType.TRIP, listingId
        )).thenReturn(Optional.empty());

        when(trips.existsById(listingId)).thenReturn(false);

        ApiException exception = assertThrows(
                ApiException.class,
                () -> service.add(new FavoriteCreateRequest(
                        FavoriteListingType.TRIP, listingId
                ))
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatus());
        assertEquals("listing_not_found", exception.getCode());

        verify(favorites, never()).insertIfAbsent(
                any(UUID.class),
                eq(owner.getId()),
                eq(FavoriteListingType.TRIP.name()),
                eq(listingId)
        );
    }


    @Test
    void returnsOnlyFavoritesFromRepositoryForCurrentUser() {
        when(favorites.findAllByUserOrderByCreatedAtDesc(owner))
                .thenReturn(List.of());

        List<FavoriteResponse> result = service.getMine();

        assertTrue(result.isEmpty());
        verify(favorites).findAllByUserOrderByCreatedAtDesc(owner);
    }

    @Test
    void removesOwnFavorite() {
        Favorite existing = favorite(owner, listingId);

        when(favorites.findById(favoriteId))
                .thenReturn(Optional.of(existing));

        service.remove(favoriteId);

        verify(favorites).delete(existing);
    }

    @Test
    void cannotRemoveAnotherUsersFavorite() {
        Favorite чужоеИзбранное = favorite(anotherUser, listingId);

        when(favorites.findById(favoriteId))
                .thenReturn(Optional.of(чужоеИзбранное));

        ApiException exception = assertThrows(
                ApiException.class,
                () -> service.remove(favoriteId)
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatus());
        assertEquals("favorite_not_found", exception.getCode());

        verify(favorites, never()).delete(any(Favorite.class));
    }

    @Test
    void missingFavoriteIsNotFoundWhenRemoving() {
        when(favorites.findById(favoriteId))
                .thenReturn(Optional.empty());

        ApiException exception = assertThrows(
                ApiException.class,
                () -> service.remove(favoriteId)
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatus());
        assertEquals("favorite_not_found", exception.getCode());
    }

    private static User user() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setName("Test user");
        return user;
    }

    private Favorite favorite(User user, UUID id) {
        Favorite favorite = mock(Favorite.class);

        when(favorite.getId()).thenReturn(favoriteId);
        when(favorite.getUser()).thenReturn(user);
        when(favorite.getListingType())
                .thenReturn(FavoriteListingType.TRIP);
        when(favorite.getListingId()).thenReturn(id);

        return favorite;
    }


    @Test
    void returnsUnavailableWhenListingWasDeleted() {
        Favorite existing = favorite(owner, listingId);

        when(favorites.findAllByUserOrderByCreatedAtDesc(owner))
                .thenReturn(List.of(existing));
        when(trips.findById(listingId))
                .thenReturn(Optional.empty());

        List<FavoriteResponse> result = service.getMine();

        assertEquals(1, result.size());
        assertFalse(result.get(0).available());
        assertEquals("Объявление недоступно", result.get(0).title());
        assertEquals("UNAVAILABLE", result.get(0).status());
        assertEquals("DELETED", result.get(0).state());
    }

    @Test
    void keepsCompletedListingWithCurrentStatus() {
        Favorite existing = favorite(owner, listingId);

        Trip completedTrip = new Trip();
        completedTrip.setId(listingId);
        completedTrip.setStatus(TripStatus.COMPLETED);

        when(favorites.findAllByUserOrderByCreatedAtDesc(owner))
                .thenReturn(List.of(existing));
        when(trips.findById(listingId))
                .thenReturn(Optional.of(completedTrip));

        List<FavoriteResponse> result = service.getMine();

        assertEquals(1, result.size());
        assertTrue(result.get(0).available());
        assertEquals("COMPLETED", result.get(0).status());
        assertEquals("COMPLETED", result.get(0).state());
    }

    @Test
    void returnsHourlyPriceUnitForFreeTransport() {
        FavoriteResponse result = freeTransportFavorite(
                FreeTransportPriceUnit.PER_HOUR, new BigDecimal("800"));

        assertEquals("800", result.price());
        assertEquals("PER_HOUR", result.priceUnit());
    }

    @Test
    void returnsTripPriceUnitForFreeTransport() {
        FavoriteResponse result = freeTransportFavorite(
                FreeTransportPriceUnit.PER_TRIP, new BigDecimal("800"));

        assertEquals("800", result.price());
        assertEquals("PER_TRIP", result.priceUnit());
    }

    @Test
    void returnsNegotiablePriceWithoutZero() {
        FavoriteResponse result = freeTransportFavorite(
                FreeTransportPriceUnit.NEGOTIABLE, null);

        assertNull(result.price());
        assertEquals("NEGOTIABLE", result.priceUnit());
    }

    @Test
    void otherListingsHaveNoPriceUnit() {
        Favorite existing = favorite(owner, listingId);

        when(favorites.findAllByUserOrderByCreatedAtDesc(owner))
                .thenReturn(List.of(existing));

        List<FavoriteResponse> result = service.getMine();

        assertNull(result.get(0).priceUnit());
    }

    private FavoriteResponse freeTransportFavorite(
            FreeTransportPriceUnit unit,
            BigDecimal price
    ) {
        Favorite existing = mock(Favorite.class);
        when(existing.getId()).thenReturn(favoriteId);
        when(existing.getUser()).thenReturn(owner);
        when(existing.getListingType())
                .thenReturn(FavoriteListingType.FREE_TRANSPORT);
        when(existing.getListingId()).thenReturn(listingId);

        FreeTransport transport = new FreeTransport();
        transport.setId(listingId);
        transport.setArea(new Location());
        transport.setPriceUnit(unit);
        transport.setPrice(price);
        transport.setAvailableUntil(now.plusDays(1));

        return freeTransportFavorite(existing, transport);
    }

    private FavoriteResponse freeTransportFavorite(
            FreeTransportStatus status,
            OffsetDateTime availableUntil,
            OffsetDateTime removedAt
    ) {
        Favorite existing = mock(Favorite.class);
        when(existing.getId()).thenReturn(favoriteId);
        when(existing.getUser()).thenReturn(owner);
        when(existing.getListingType())
                .thenReturn(FavoriteListingType.FREE_TRANSPORT);
        when(existing.getListingId()).thenReturn(listingId);

        FreeTransport transport = new FreeTransport();
        transport.setId(listingId);
        transport.setArea(new Location());
        transport.setPriceUnit(FreeTransportPriceUnit.PER_HOUR);
        transport.setPrice(new BigDecimal("800"));
        transport.setStatus(status);
        transport.setAvailableUntil(availableUntil);
        transport.setRemovedAt(removedAt);

        return freeTransportFavorite(existing, transport);
    }

    private FavoriteResponse freeTransportFavorite(
            Favorite existing,
            FreeTransport transport
    ) {
        when(favorites.findAllByUserOrderByCreatedAtDesc(owner))
                .thenReturn(List.of(existing));
        when(freeTransports.findById(listingId))
                .thenReturn(Optional.of(transport));

        List<FavoriteResponse> result = service.getMine();

        assertEquals(1, result.size());
        return result.get(0);
    }

    @Test
    void openFreeTransportIsActive() {
        FavoriteResponse result = freeTransportFavorite(
                FreeTransportStatus.OPEN, now.plusDays(1), null);

        assertTrue(result.available());
        assertEquals("ACTIVE", result.state());
    }

    @Test
    void withdrawnFreeTransportIsWithdrawn() {
        FavoriteResponse result = freeTransportFavorite(
                FreeTransportStatus.WITHDRAWN, now.plusDays(1), null);

        assertTrue(result.available());
        assertEquals("WITHDRAWN", result.state());
    }

    @Test
    void finishedPeriodIsExpired() {
        FavoriteResponse result = freeTransportFavorite(
                FreeTransportStatus.OPEN, now.minusHours(1), null);

        assertTrue(result.available());
        assertEquals("EXPIRED", result.state());
    }

    @Test
    void completedFreeTransportIsCompleted() {
        FavoriteResponse result = freeTransportFavorite(
                FreeTransportStatus.COMPLETED, now.minusHours(1), null);

        assertEquals("COMPLETED", result.state());
    }

    @Test
    void removedByModeratorIsDeleted() {
        FavoriteResponse result = freeTransportFavorite(
                FreeTransportStatus.OPEN, now.plusDays(1), now.minusHours(1));

        assertFalse(result.available());
        assertEquals("DELETED", result.state());
    }

    @Test
    void stateDependsOnStatusAndDate() {
        assertEquals("ACTIVE", FavoriteServiceImpl.state("PUBLISHED", false));
        assertEquals("EXPIRED", FavoriteServiceImpl.state("PUBLISHED", true));
        assertEquals("ACTIVE", FavoriteServiceImpl.state("DRIVER_SELECTED", true));
        assertEquals("WITHDRAWN", FavoriteServiceImpl.state("CANCELLED", false));
        assertEquals("WITHDRAWN", FavoriteServiceImpl.state("CLOSED", false));
        assertEquals("COMPLETED", FavoriteServiceImpl.state("COMPLETED", true));
    }

    @Test
    void cargoFavoriteHasCargoKind() {
        FavoriteResponse result = cargoFavorite(CargoRequestKind.CARGO);

        assertEquals(CargoRequestKind.CARGO, result.requestType());
        assertEquals("Перевозка груза", result.title());
        assertEquals("Бишкек", result.from());
        assertEquals("Ош", result.to());
        assertEquals("5000", result.price());
        assertEquals("ACTIVE", result.state());
    }

    @Test
    void animalFavoriteHasAnimalKind() {
        FavoriteResponse result = cargoFavorite(CargoRequestKind.ANIMALS);

        assertEquals(CargoRequestKind.ANIMALS, result.requestType());
        assertEquals("Перевозка животных", result.title());
        assertEquals("Бишкек", result.from());
        assertEquals("Ош", result.to());
    }

    @Test
    void otherListingsHaveNoRequestType() {
        Favorite existing = favorite(owner, listingId);

        when(favorites.findAllByUserOrderByCreatedAtDesc(owner))
                .thenReturn(List.of(existing));

        assertNull(service.getMine().get(0).requestType());
    }

    @Test
    void deletedCargoFavoriteHasNoRequestType() {
        Favorite existing = cargoFavoriteEntry();

        when(favorites.findAllByUserOrderByCreatedAtDesc(owner))
                .thenReturn(List.of(existing));
        when(cargoRequests.findById(listingId)).thenReturn(Optional.empty());

        FavoriteResponse result = service.getMine().get(0);

        assertFalse(result.available());
        assertNull(result.requestType());
    }

    private Favorite cargoFavoriteEntry() {
        Favorite existing = mock(Favorite.class);
        when(existing.getId()).thenReturn(favoriteId);
        when(existing.getUser()).thenReturn(owner);
        when(existing.getListingType())
                .thenReturn(FavoriteListingType.CARGO_REQUEST);
        when(existing.getListingId()).thenReturn(listingId);
        return existing;
    }

    private FavoriteResponse cargoFavorite(CargoRequestKind kind) {
        Favorite existing = cargoFavoriteEntry();

        CargoRequest request = new CargoRequest();
        request.setId(listingId);
        request.setRequestType(kind);
        request.setStatus(CargoRequestStatus.OPEN);
        request.setFrom(place("Бишкек"));
        request.setTo(place("Ош"));
        request.setBudget(new BigDecimal("5000"));
        request.setDepartureAt(now.plusDays(1));

        when(favorites.findAllByUserOrderByCreatedAtDesc(owner))
                .thenReturn(List.of(existing));
        when(cargoRequests.findById(listingId))
                .thenReturn(Optional.of(request));

        List<FavoriteResponse> result = service.getMine();

        assertEquals(1, result.size());
        assertTrue(result.get(0).available());
        return result.get(0);
    }

    private static Location place(String name) {
        Location location = new Location();
        location.setLabel(name);
        location.setLocalityName(name);
        return location;
    }

    @Test
    void rideRequestShowsDepartureAndPassengers() {
        Favorite existing = favoriteOf(FavoriteListingType.RIDE_REQUEST);
        RideRequest ride = new RideRequest();
        ride.setId(listingId);
        ride.setFrom(place("Бишкек"));
        ride.setTo(place("Кант"));
        ride.setDesiredPrice(new BigDecimal("600"));
        ride.setDepartureAt(now.plusDays(2));
        ride.setPassengers(2);
        when(existing.getCreatedAt()).thenReturn(now);
        when(favorites.findAllByUserOrderByCreatedAtDesc(owner)).thenReturn(List.of(existing));
        when(rideRequests.findById(listingId)).thenReturn(Optional.of(ride));

        FavoriteResponse result = service.getMine().get(0);

        assertEquals(OffsetDateTime.parse("2026-11-24T15:00:00+06:00"), result.departureAt());
        assertEquals(ZoneOffset.ofHours(6), result.departureAt().getOffset());
        assertEquals(OffsetDateTime.parse("2026-11-22T15:00:00+06:00"), result.addedAt());
        assertEquals(ZoneOffset.ofHours(6), result.addedAt().getOffset());
        assertEquals(Integer.valueOf(2), result.passengers());
        assertNull(result.weightKg());
        assertNull(result.offeredSeats());
    }

    @Test
    void cargoRequestShowsWeight() {
        Favorite existing = cargoFavoriteEntry();
        CargoRequest request = new CargoRequest();
        request.setId(listingId);
        request.setRequestType(CargoRequestKind.CARGO);
        request.setStatus(CargoRequestStatus.OPEN);
        request.setDepartureAt(now.plusDays(1));
        request.setWeightKg(new BigDecimal("1000.000"));
        when(favorites.findAllByUserOrderByCreatedAtDesc(owner)).thenReturn(List.of(existing));
        when(cargoRequests.findById(listingId)).thenReturn(Optional.of(request));

        FavoriteResponse result = service.getMine().get(0);

        assertEquals(OffsetDateTime.parse("2026-11-23T15:00:00+06:00"), result.departureAt());
        assertEquals(ZoneOffset.ofHours(6), result.departureAt().getOffset());
        assertEquals(new BigDecimal("1000.000"), result.weightKg());
        assertNull(result.passengers());
    }

    @Test
    void parcelOrderWithoutTimeShowsOnlyDate() {
        FavoriteResponse result = parcelOrderFavorite(LocalDate.of(2026, 11, 27), null);

        assertNull(result.departureAt());
        assertEquals(LocalDate.of(2026, 11, 27), result.date());
        assertEquals(new BigDecimal("5"), result.weightKg());
    }

    @Test
    void parcelOrderWithTimeShowsBishkekMoment() {
        FavoriteResponse result = parcelOrderFavorite(LocalDate.of(2026, 11, 27), LocalTime.of(9, 0));

        assertEquals(OffsetDateTime.parse("2026-11-27T09:00:00+06:00"), result.departureAt());
        assertNull(result.date());
    }

    @Test
    void unavailableFavoriteHasNoDetails() {
        Favorite existing = favorite(owner, listingId);
        when(existing.getCreatedAt()).thenReturn(now);
        when(favorites.findAllByUserOrderByCreatedAtDesc(owner)).thenReturn(List.of(existing));
        when(trips.findById(listingId)).thenReturn(Optional.empty());

        FavoriteResponse result = service.getMine().get(0);

        assertEquals(OffsetDateTime.parse("2026-11-22T15:00:00+06:00"), result.addedAt());
        assertEquals(ZoneOffset.ofHours(6), result.addedAt().getOffset());
        assertNull(result.departureAt());
        assertNull(result.date());
        assertNull(result.weightKg());
        assertNull(result.passengers());
        assertNull(result.offeredSeats());
    }

    private FavoriteResponse parcelOrderFavorite(LocalDate date, LocalTime time) {
        Favorite existing = favoriteOf(FavoriteListingType.PARCEL_ORDER);
        ParcelOrder order = new ParcelOrder();
        order.setId(listingId);
        order.setFrom(place("Бишкек"));
        order.setTo(place("Ош"));
        order.setDeliveryDate(date);
        order.setDeliveryTime(time);
        order.setWeightKg(new BigDecimal("5"));
        when(favorites.findAllByUserOrderByCreatedAtDesc(owner)).thenReturn(List.of(existing));
        when(parcelOrders.findById(listingId)).thenReturn(Optional.of(order));
        return service.getMine().get(0);
    }

    private Favorite favoriteOf(FavoriteListingType type) {
        Favorite favorite = mock(Favorite.class);
        when(favorite.getId()).thenReturn(favoriteId);
        when(favorite.getUser()).thenReturn(owner);
        when(favorite.getListingType()).thenReturn(type);
        when(favorite.getListingId()).thenReturn(listingId);
        return favorite;
    }
}