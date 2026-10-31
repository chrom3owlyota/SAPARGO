package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.*;
import kg.attractor.sapargo.service.UserService;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.postgresql.util.PSQLException;
import org.postgresql.util.PSQLState;
import org.postgresql.util.ServerErrorMessage;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ReviewServiceImplTest {
    private final ReviewRepository reviews = mock(ReviewRepository.class);
    private final PassengerRequestRepository passengers = mock(PassengerRequestRepository.class);
    private final ParcelRequestRepository parcels = mock(ParcelRequestRepository.class);
    private final CargoRequestRepository cargo = mock(CargoRequestRepository.class);
    private final CargoOfferRepository offers = mock(CargoOfferRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final UserService current = mock(UserService.class);
    private final FreeTransportRequestRepository freeTransportRequests =
            mock(FreeTransportRequestRepository.class);
    private final ParcelOrderRepository parcelOrders =
            mock(ParcelOrderRepository.class);
    private final ParcelOfferRepository parcelOffers =
            mock(ParcelOfferRepository.class);
    private final RideRequestRepository rideRequests =
            mock(RideRequestRepository.class);
    private final RideOfferRepository rideOffers =
            mock(RideOfferRepository.class);

    private final ReviewServiceImpl service = new ReviewServiceImpl(
            reviews,
            passengers,
            parcels,
            cargo,
            offers,
            freeTransportRequests,
            parcelOrders,
            parcelOffers,
            rideRequests,
            rideOffers,
            users,
            current
    );

    private final User client = user();
    private final User driver = user();
    private final UUID id = UUID.randomUUID();
    private final PassengerRequest passenger = new PassengerRequest();
    private final ParcelRequest parcel = new ParcelRequest();
    private final CargoRequest shipment = new CargoRequest();
    private final CargoOffer offer = new CargoOffer();
    private final FreeTransportRequest freeTransportRequest = new FreeTransportRequest();
    private final ParcelOrder parcelOrder = new ParcelOrder();
    private final RideRequest rideRequest = new RideRequest();
    private final ParcelOffer parcelOffer = new ParcelOffer();
    private final RideOffer rideOffer = new RideOffer();
    private final ReviewCreateRequest input = new ReviewCreateRequest(BigDecimal.valueOf(5), "  Хорошая поездка  ");

    @BeforeEach
    void prepare() {
        Trip trip = new Trip();
        trip.setDriver(driver);
        passenger.setId(id);
        passenger.setPassenger(client);
        passenger.setTrip(trip);
        passenger.setStatus(PassengerRequestStatus.COMPLETED);
        parcel.setId(id);
        parcel.setSender(client);
        parcel.setTrip(trip);
        parcel.setStatus(ParcelRequestStatus.COMPLETED);
        shipment.setId(id);
        shipment.setClient(client);
        shipment.setStatus(CargoRequestStatus.COMPLETED);
        Vehicle vehicle = new Vehicle();
        vehicle.setOwner(driver);
        offer.setId(UUID.randomUUID());
        offer.setCargoRequest(shipment);
        offer.setStatus(CargoOfferStatus.ACCEPTED);
        offer.setVehicle(vehicle);
        FreeTransport freeTransport = new FreeTransport();
        freeTransport.setDriver(driver);

        freeTransportRequest.setId(id);
        freeTransportRequest.setClient(client);
        freeTransportRequest.setFreeTransport(freeTransport);
        freeTransportRequest.setStatus(FreeTransportRequestStatus.COMPLETED);

        parcelOrder.setId(id);
        parcelOrder.setSender(client);
        parcelOrder.setStatus(ParcelOrderStatus.COMPLETED);

        rideRequest.setId(id);
        rideRequest.setPassenger(client);
        rideRequest.setStatus(RideRequestStatus.COMPLETED);
        parcelOffer.setId(UUID.randomUUID());
        parcelOffer.setParcelOrder(parcelOrder);
        parcelOffer.setVehicle(vehicle);
        parcelOffer.setStatus(ParcelOfferStatus.ACCEPTED);

        rideOffer.setId(UUID.randomUUID());
        rideOffer.setRideRequest(rideRequest);
        rideOffer.setDriver(driver);
        rideOffer.setStatus(RideOfferStatus.ACCEPTED);
        when(passengers.findById(id)).thenReturn(Optional.of(passenger));
        when(parcels.findById(id)).thenReturn(Optional.of(parcel));
        when(cargo.findById(id)).thenReturn(Optional.of(shipment));
        when(freeTransportRequests.findById(id))
                .thenReturn(Optional.of(freeTransportRequest));

        when(parcelOrders.findById(id))
                .thenReturn(Optional.of(parcelOrder));

        when(parcelOffers.findByParcelOrder_IdAndStatus(id, ParcelOfferStatus.ACCEPTED))
                .thenReturn(List.of(parcelOffer));

        when(rideRequests.findById(id))
                .thenReturn(Optional.of(rideRequest));

        when(rideOffers.findByRideRequestIdAndStatus(id, RideOfferStatus.ACCEPTED))
                .thenReturn(List.of(rideOffer));
        when(offers.findByCargoRequest_IdAndStatus(id, CargoOfferStatus.ACCEPTED)).thenReturn(List.of(offer));
        when(current.getCurrentUser()).thenReturn(client);
        when(reviews.saveAndFlush(any())).thenAnswer(call -> {
            Review review = call.getArgument(0);
            review.setId(UUID.randomUUID());
            review.setCreatedAt(OffsetDateTime.now());
            return review;
        });
    }

    @ParameterizedTest
    @EnumSource(ReviewType.class)
    void bothParticipantsCanReviewOnlyTheirCounterpart(ReviewType type) {
        assertTrue(service.state(type, id).canReview());
        assertTrue(batchState(type, client).canReview());
        assertEquals(driver.getId(), batchState(type, client).recipient().id());
        assertEquals(driver.getId(), service.state(type, id).recipient().id());
        assertEquals("Хорошая поездка", service.create(type, id, input).text());
        verify(reviews).saveAndFlush(argThat(r -> r.getAuthor() == client && r.getRecipient() == driver && r.getRating() == 5));
        when(current.getCurrentUser()).thenReturn(driver);
        assertTrue(batchState(type, driver).canReview());
        assertEquals(client.getId(), batchState(type, driver).recipient().id());
        assertEquals(client.getId(), service.state(type, id).recipient().id());
        service.create(type, id, input);
        verify(reviews).saveAndFlush(argThat(r -> r.getAuthor() == driver && r.getRecipient() == client));
    }

    @ParameterizedTest
    @EnumSource(ReviewType.class)
    void outsiderCannotReadPrivateStateOrCreateReview(ReviewType type) {
        User outsider = user();
        when(current.getCurrentUser()).thenReturn(outsider);
        assertCode("forbidden", () -> batchState(type, outsider));
        assertCode("forbidden", () -> service.state(type, id));
        assertCode("forbidden", () -> service.create(type, id, input));
        verify(reviews, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @EnumSource(value = PassengerRequestStatus.class, names = "COMPLETED", mode = EnumSource.Mode.EXCLUDE)
    void passengerRequiresCompletedRequest(PassengerRequestStatus status) {
        passenger.setStatus(status);
        assertFalse(batchState(ReviewType.PASSENGER, client).canReview());
        assertFalse(service.state(ReviewType.PASSENGER, id).canReview());
        assertCode("invalid_state", () -> service.create(ReviewType.PASSENGER, id, input));
        verify(reviews, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @EnumSource(value = ParcelRequestStatus.class, names = "COMPLETED", mode = EnumSource.Mode.EXCLUDE)
    void parcelRequiresCompletedRequest(ParcelRequestStatus status) {
        parcel.setStatus(status);
        assertFalse(batchState(ReviewType.PARCEL, client).canReview());
        assertCode("invalid_state", () -> service.create(ReviewType.PARCEL, id, input));
        verify(reviews, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @EnumSource(value = CargoRequestStatus.class, names = "COMPLETED", mode = EnumSource.Mode.EXCLUDE)
    void cargoRequiresCompletedRequest(CargoRequestStatus status) {
        shipment.setStatus(status);
        assertFalse(batchState(ReviewType.CARGO, client).canReview());
        assertCode("invalid_state", () -> service.create(ReviewType.CARGO, id, input));
        verify(reviews, never()).saveAndFlush(any());
    }


    @ParameterizedTest
    @EnumSource(
            value = FreeTransportRequestStatus.class,
            names = "COMPLETED",
            mode = EnumSource.Mode.EXCLUDE
    )
    void freeTransportRequiresCompletedRequest(FreeTransportRequestStatus status) {
        freeTransportRequest.setStatus(status);

        assertFalse(service.state(ReviewType.FREE_TRANSPORT, id).canReview());
        assertCode("invalid_state",
                () -> service.create(ReviewType.FREE_TRANSPORT, id, input));
        verify(reviews, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @EnumSource(
            value = ParcelOrderStatus.class,
            names = "COMPLETED",
            mode = EnumSource.Mode.EXCLUDE
    )
    void parcelOrderRequiresCompletedOrder(ParcelOrderStatus status) {
        parcelOrder.setStatus(status);

        assertFalse(service.state(ReviewType.PARCEL_ORDER, id).canReview());
        assertCode("invalid_state",
                () -> service.create(ReviewType.PARCEL_ORDER, id, input));
        verify(reviews, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @EnumSource(
            value = RideRequestStatus.class,
            names = "COMPLETED",
            mode = EnumSource.Mode.EXCLUDE
    )
    void rideRequiresCompletedRequest(RideRequestStatus status) {
        rideRequest.setStatus(status);

        assertFalse(service.state(ReviewType.RIDE, id).canReview());
        assertCode("invalid_state",
                () -> service.create(ReviewType.RIDE, id, input));
        verify(reviews, never()).saveAndFlush(any());
    }

    @Test
    void parcelOrderWithoutAcceptedDriverCannotBeReviewed() {
        when(parcelOffers.findByParcelOrder_IdAndStatus(
                id, ParcelOfferStatus.ACCEPTED
        )).thenReturn(List.of());

        assertFalse(service.state(ReviewType.PARCEL_ORDER, id).canReview());
        assertCode("invalid_state",
                () -> service.create(ReviewType.PARCEL_ORDER, id, input));
        verify(reviews, never()).saveAndFlush(any());
    }

    @Test
    void rideWithoutAcceptedDriverCannotBeReviewed() {
        when(rideOffers.findByRideRequestIdAndStatus(
                id, RideOfferStatus.ACCEPTED
        )).thenReturn(List.of());

        assertFalse(service.state(ReviewType.RIDE, id).canReview());
        assertCode("invalid_state",
                () -> service.create(ReviewType.RIDE, id, input));
        verify(reviews, never()).saveAndFlush(any());
    }


    @Test
    void cargoWithoutSelectedDriverCannotBeReviewed() {
        when(offers.findByCargoRequest_IdAndStatus(id, CargoOfferStatus.ACCEPTED)).thenReturn(List.of());
        assertFalse(service.state(ReviewType.CARGO, id).canReview());
        assertCode("invalid_state", () -> service.create(ReviewType.CARGO, id, input));
        when(current.getCurrentUser()).thenReturn(driver);
        assertCode("forbidden", () -> service.create(ReviewType.CARGO, id, input));
    }

    @Test
    void selfReviewIsForbiddenEvenForInconsistentHistoricalData() {
        passenger.getTrip().setDriver(client);
        assertFalse(batchState(ReviewType.PASSENGER, client).canReview());
        assertFalse(service.state(ReviewType.PASSENGER, id).canReview());
        assertCode("self_review", () -> service.create(ReviewType.PASSENGER, id, input));
    }

    @ParameterizedTest
    @EnumSource(ReviewType.class)
    void existingReviewReplacesPermissionAndCannotBeCreatedAgain(ReviewType type) {
        Review existing = review(client);
        switch (type) {
            case PASSENGER -> when(reviews.findByAuthor_IdAndPassengerRequest_Id(client.getId(), id)).thenReturn(Optional.of(existing));
            case PARCEL -> when(reviews.findByAuthor_IdAndParcelRequest_Id(client.getId(), id)).thenReturn(Optional.of(existing));
            case CARGO -> when(reviews.findByAuthor_IdAndCargoRequest_Id(client.getId(), id)).thenReturn(Optional.of(existing));
            case FREE_TRANSPORT ->
                    when(reviews.findByAuthor_IdAndFreeTransportRequest_Id(
                            client.getId(), id)).thenReturn(Optional.of(existing));
            case PARCEL_ORDER ->
                    when(reviews.findByAuthor_IdAndParcelOrder_Id(
                            client.getId(), id)).thenReturn(Optional.of(existing));
            case RIDE ->
                    when(reviews.findByAuthor_IdAndRideRequest_Id(
                            client.getId(), id)).thenReturn(Optional.of(existing));
        }
        assertFalse(service.state(type, id).canReview());
        assertEquals(existing.getId(), service.state(type, id).myReview().id());
        assertCode("review_exists", () -> service.create(type, id, input));
        verify(reviews, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @CsvSource({
            "PASSENGER,uq_reviews_passenger",
            "PARCEL,uq_reviews_parcel",
            "CARGO,uq_reviews_cargo",
            "FREE_TRANSPORT,uq_reviews_free_transport",
            "PARCEL_ORDER,uq_reviews_parcel_order",
            "RIDE,uq_reviews_ride"
    })
    void databaseDuplicateBecomesConflict(ReviewType type, String constraint) {
        doThrow(new DataIntegrityViolationException(
                "duplicate",
                new ConstraintViolationException(
                        "duplicate", new SQLException(), constraint
                )
        )).when(reviews).saveAndFlush(any());

        assertCode("review_exists", () -> service.create(type, id, input));
    }

    @ParameterizedTest
    @CsvSource({
            "PASSENGER,uq_reviews_passenger",
            "PARCEL,uq_reviews_parcel",
            "CARGO,uq_reviews_cargo",
            "FREE_TRANSPORT,uq_reviews_free_transport",
            "PARCEL_ORDER,uq_reviews_parcel_order",
            "RIDE,uq_reviews_ride"
    })
    void postgresDuplicateWithoutHibernateConstraintBecomesConflict(ReviewType type, String constraint) {
        var failure = postgresFailure("23505", constraint);
        doThrow(failure).when(reviews).saveAndFlush(any());
        ApiException exception = assertThrows(ApiException.class, () -> service.create(type, id, input));
        assertEquals(HttpStatus.CONFLICT, exception.getStatus());
        assertEquals("review_exists", exception.getCode());
    }

    @ParameterizedTest
    @CsvSource({"23505,reviews_pkey", "23503,reviews_author_id_fkey", "23514,uq_reviews_passenger", "23505,"})
    void otherPostgresFailuresAreNotReportedAsDuplicate(String sqlState, String constraint) {
        var failure = postgresFailure(sqlState, constraint);
        doThrow(failure).when(reviews).saveAndFlush(any());
        assertSame(failure, assertThrows(DataIntegrityViolationException.class,
                () -> service.create(ReviewType.PASSENGER, id, input)));
    }

    @Test
    void postgresFailureWithoutServerDetailsIsNotReportedAsDuplicate() {
        var postgres = new PSQLException("duplicate", PSQLState.UNIQUE_VIOLATION);
        var failure = new DataIntegrityViolationException("duplicate",
                new ConstraintViolationException("duplicate", postgres, (String) null));
        doThrow(failure).when(reviews).saveAndFlush(any());
        assertSame(failure, assertThrows(DataIntegrityViolationException.class,
                () -> service.create(ReviewType.PASSENGER, id, input)));
    }

    private static DataIntegrityViolationException postgresFailure(String sqlState, String constraint) {
        ServerErrorMessage error = mock(ServerErrorMessage.class);
        when(error.getSQLState()).thenReturn(sqlState);
        when(error.getConstraint()).thenReturn(constraint);
        PSQLException postgres = new PSQLException(error);
        return new DataIntegrityViolationException("database failure",
                new ConstraintViolationException("database failure", postgres, (String) null));
    }

    @Test
    void unrelatedDatabaseFailureIsNotReportedAsDuplicate() {
        var failure = new DataIntegrityViolationException("unknown",
                new ConstraintViolationException("unknown", new SQLException(), (String) null));
        doThrow(failure).when(reviews).saveAndFlush(any());
        assertSame(failure, assertThrows(DataIntegrityViolationException.class,
                () -> service.create(ReviewType.PASSENGER, id, input)));
    }

    @Test
    void emptyTextIsOptional() {
        assertNull(service.create(ReviewType.PASSENGER, id,
                new ReviewCreateRequest(BigDecimal.ONE, "  ")).text());
    }

    @ParameterizedTest
    @CsvSource({"9,2,4.5", "14,3,4.7", "8,3,2.7", "1,1,1.0", "5,1,5.0"})
    void averagesUseAllRatingsAndOneDecimal(long points, long count, String expected) {
        when(users.countByIdIn(any())).thenReturn(1L);
        var totals = mock(ReviewRepository.RatingTotals.class);
        when(totals.getUserId()).thenReturn(driver.getId());
        when(totals.getPoints()).thenReturn(points);
        when(totals.getAmount()).thenReturn(count);
        when(reviews.ratings(any())).thenReturn(List.of(totals));
        var rating = service.ratings(List.of(driver.getId())).get(0);
        assertEquals(new BigDecimal(expected), rating.average());
        assertEquals(count, rating.count());
    }

    @Test
    void batchHasNoZeroRatingAndQueriesDistinctUsersTogether() {
        when(users.countByIdIn(any())).thenReturn(2L);
        var totals = mock(ReviewRepository.RatingTotals.class);
        when(totals.getUserId()).thenReturn(driver.getId());
        when(totals.getPoints()).thenReturn(9L);
        when(totals.getAmount()).thenReturn(2L);
        when(reviews.ratings(any())).thenReturn(List.of(totals));
        var result = service.ratings(List.of(driver.getId(), client.getId(), driver.getId()));
        assertEquals(2, result.size());
        assertEquals(new BigDecimal("4.5"), result.get(0).average());
        assertNull(result.get(1).average());
        assertEquals(0, result.get(1).count());
        verify(reviews).ratings(List.of(driver.getId(), client.getId()));
    }

    @Test
    void pageHasStableNewestFirstOrderAndTotalRating() {
        when(users.existsById(driver.getId())).thenReturn(true);
        when(reviews.findReceived(eq(driver.getId()), any())).thenAnswer(call -> {
            Pageable page = call.getArgument(1);
            assertEquals(1, page.getPageNumber());
            assertTrue(page.getSort().getOrderFor("createdAt").isDescending());
            assertTrue(page.getSort().getOrderFor("id").isDescending());
            return new PageImpl<>(List.of(mock(ReviewRepository.ReviewDetails.class)), page, 2);
        });
        var result = service.received(driver.getId(), 1, 1);
        assertEquals(2, result.totalElements());
        assertEquals(1, result.items().size());
        assertCode("invalid_request", () -> service.received(driver.getId(), -1, 20));
    }

    @Test
    void unknownUsersAndInvalidBatchAreRejected() {
        assertCode("not_found", () -> service.received(driver.getId(), 0, 20));
        assertCode("invalid_request", () -> service.ratings(List.of()));
        assertCode("invalid_request", () -> service.ratings(Collections.nCopies(51, id)));
        assertCode("invalid_request", () -> service.ratings(Arrays.asList(id, null)));
        assertCode("not_found", () -> service.ratings(List.of(id)));
    }

    @ParameterizedTest
    @EnumSource(ReviewType.class)
    void existingReviewsInListsBelongOnlyToTheViewer(ReviewType type) {
        Review own = review(client);
        switch (type) {
            case PASSENGER -> {
                own.setPassengerRequest(passenger);
                when(reviews.findByAuthor_IdAndPassengerRequest_IdIn(eq(client.getId()), any())).thenReturn(List.of(own));
            }
            case PARCEL -> {
                own.setParcelRequest(parcel);
                when(reviews.findByAuthor_IdAndParcelRequest_IdIn(eq(client.getId()), any())).thenReturn(List.of(own));
            }
            case CARGO -> {
                own.setCargoRequest(shipment);
                when(reviews.findByAuthor_IdAndCargoRequest_IdIn(eq(client.getId()), any())).thenReturn(List.of(own));
            }
            case FREE_TRANSPORT -> {
                own.setFreeTransportRequest(freeTransportRequest);
                when(reviews.findByAuthor_IdAndFreeTransportRequest_Id(
                        client.getId(), id)).thenReturn(Optional.of(own));
            }
            case PARCEL_ORDER -> {
                own.setParcelOrder(parcelOrder);
                when(reviews.findByAuthor_IdAndParcelOrder_Id(
                        client.getId(), id)).thenReturn(Optional.of(own));
            }
            case RIDE -> {
                own.setRideRequest(rideRequest);
                when(reviews.findByAuthor_IdAndRideRequest_Id(
                        client.getId(), id)).thenReturn(Optional.of(own));
            }
        }
        var clientState = batchState(type, client);
        assertFalse(clientState.canReview());
        assertEquals(own.getId(), clientState.myReview().id());
        var driverState = batchState(type, driver);
        assertTrue(driverState.canReview());
        assertNull(driverState.myReview());
    }

    @Test
    void driverCanReviewEachPassengerSeparatelyWithoutQueryingEveryRequest() {
        PassengerRequest second = new PassengerRequest();
        second.setId(UUID.randomUUID());
        second.setTrip(passenger.getTrip());
        second.setPassenger(user());
        second.setStatus(PassengerRequestStatus.COMPLETED);
        Review own = review(driver);
        own.setPassengerRequest(passenger);
        when(reviews.findByAuthor_IdAndPassengerRequest_IdIn(eq(driver.getId()), any())).thenReturn(List.of(own));
        var states = service.passengerStates(List.of(passenger, second), driver);
        assertFalse(states.get(id).canReview());
        assertEquals(own.getId(), states.get(id).myReview().id());
        assertTrue(states.get(second.getId()).canReview());
        assertNull(states.get(second.getId()).myReview());
        assertEquals(second.getPassenger().getId(), states.get(second.getId()).recipient().id());
        verify(reviews).findByAuthor_IdAndPassengerRequest_IdIn(driver.getId(), List.of(id, second.getId()));
        verifyNoMoreInteractions(reviews);
    }

    @ParameterizedTest
    @EnumSource(value = CargoOfferStatus.class, names = "ACCEPTED", mode = EnumSource.Mode.EXCLUDE)
    void otherCargoOffersDoNotReceiveTheSelectedDriversReview(CargoOfferStatus status) {
        User otherDriver = user();
        Vehicle otherVehicle = new Vehicle();
        otherVehicle.setOwner(otherDriver);
        CargoOffer otherOffer = new CargoOffer();
        otherOffer.setId(UUID.randomUUID());
        otherOffer.setVehicle(otherVehicle);
        otherOffer.setCargoRequest(shipment);
        otherOffer.setStatus(status);
        Review own = review(client);
        own.setCargoRequest(shipment);
        when(reviews.findByAuthor_IdAndCargoRequest_IdIn(eq(client.getId()), any())).thenReturn(List.of(own));
        var states = service.offerStates(List.of(offer, otherOffer), client);
        assertEquals(own.getId(), states.get(offer.getId()).myReview().id());
        assertFalse(states.get(otherOffer.getId()).canReview());
        assertNull(states.get(otherOffer.getId()).myReview());
        var otherState = service.offerStates(List.of(otherOffer), otherDriver).get(otherOffer.getId());
        assertFalse(otherState.canReview());
        assertNull(otherState.myReview());
        verify(reviews).findByAuthor_IdAndCargoRequest_IdIn(client.getId(), List.of(id));
        verifyNoMoreInteractions(reviews);
    }

    @Test
    void emptyListsDoNotLoadReviews() {
        assertTrue(service.passengerStates(List.of(), client).isEmpty());
        assertTrue(service.parcelStates(List.of(), client).isEmpty());
        assertTrue(service.offerStates(List.of(), client).isEmpty());
        verifyNoInteractions(reviews);
    }

    private ReviewStateResponse batchState(ReviewType type, User viewer) {
        return switch (type) {
            case PASSENGER ->
                    service.passengerStates(List.of(passenger), viewer).get(id);
            case PARCEL ->
                    service.parcelStates(List.of(parcel), viewer).get(id);
            case CARGO ->
                    service.offerStates(List.of(offer), viewer).get(offer.getId());
            case FREE_TRANSPORT, PARCEL_ORDER, RIDE -> {
                when(current.getCurrentUser()).thenReturn(viewer);
                yield service.state(type, id);
            }
        };
    }

    private static Review review(User author) {
        Review review = new Review();
        review.setId(UUID.randomUUID());
        review.setAuthor(author);
        review.setRating((short) 5);
        review.setCreatedAt(OffsetDateTime.now());
        return review;
    }

    private static User user() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setName("Участник");
        return user;
    }

    private static void assertCode(String code, org.junit.jupiter.api.function.Executable action) {
        assertEquals(code, assertThrows(ApiException.class, action).getCode());
    }
}
