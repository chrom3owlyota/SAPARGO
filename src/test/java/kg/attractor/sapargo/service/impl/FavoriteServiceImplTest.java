package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.FavoriteCreateRequest;
import kg.attractor.sapargo.dto.FavoriteResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.Favorite;
import kg.attractor.sapargo.models.FreeTransport;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.Trip;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.FavoriteListingType;
import kg.attractor.sapargo.models.enums.FreeTransportPriceUnit;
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

    private final FavoriteServiceImpl service = new FavoriteServiceImpl(
            favorites,
            userService,
            trips,
            cargoRequests,
            parcelOrders,
            parcelRequests,
            rideRequests,
            freeTransports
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

        when(favorites.findAllByUserOrderByCreatedAtDesc(owner))
                .thenReturn(List.of(existing));
        when(freeTransports.findById(listingId))
                .thenReturn(Optional.of(transport));

        List<FavoriteResponse> result = service.getMine();

        assertEquals(1, result.size());
        assertTrue(result.get(0).available());
        return result.get(0);
    }

}