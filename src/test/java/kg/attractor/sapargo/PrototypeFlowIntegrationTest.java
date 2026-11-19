package kg.attractor.sapargo;

import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.*;
import kg.attractor.sapargo.service.*;
import kg.attractor.sapargo.service.impl.PublicationService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class PrototypeFlowIntegrationTest {
    @Autowired PublicationService publications;
    @Autowired PassengerRequestService passengers;
    @Autowired ParcelRequestService parcels;
    @Autowired CargoOfferService offers;
    @Autowired CancellationReviewRepository cancellationReviews;
    @Autowired OrderCancellationRepository orderCancellations;
    @Autowired TripRepository trips;
    @Autowired PassengerRequestRepository passengerRepository;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired VehicleRepository vehicles;
    @Autowired JdbcTemplate jdbc;
    @Autowired jakarta.persistence.EntityManagerFactory entityManagerFactory;
    final List<UUID> testUsers = new ArrayList<>();
    final String routeKey = "test:" + UUID.randomUUID();

    @AfterEach void cleanup() {
        SecurityContextHolder.clearContext();
        for (UUID id : testUsers) {
            jdbc.update("delete from passenger_requests where passenger_id = ? or trip_id in (select id from trips where driver_id = ?)", id, id);
            jdbc.update("delete from parcel_requests where sender_id = ? or trip_id in (select id from trips where driver_id = ?)", id, id);
            jdbc.update("delete from cargo_offers where cargo_request_id in (select id from cargo_requests where client_id = ?) or vehicle_id in (select id from vehicles where owner_id = ?)", id, id);
            jdbc.update("delete from cargo_requests where client_id = ?", id);
            jdbc.update("delete from trips where driver_id = ?", id);
            jdbc.update("delete from vehicles where owner_id = ?", id);
            jdbc.update("delete from user_roles where user_id = ?", id);
            jdbc.update("delete from balance_operations where driver_id = ?", id);
            jdbc.update("delete from driver_balances where driver_id = ?", id);
            jdbc.update("delete from users where id = ?", id);
        }
    }

    @Test void onlyOneConcurrentConfirmationTakesLastSeat() throws Exception {
        User driver = user(true), first = user(false), second = user(false);
        TripResponse trip = trip(driver, 1, false, future());
        UUID a = as(first, () -> passengers.create(trip.id())).id();
        UUID b = as(second, () -> passengers.create(trip.id())).id();
        assertEquals(1, publications.getTrip(trip.id()).availableSeats());
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<String> fa = executor.submit(() -> confirmAfter(start, driver, a));
            Future<String> fb = executor.submit(() -> confirmAfter(start, driver, b));
            start.countDown();
            List<String> results = new ArrayList<>(List.of(fa.get(20, TimeUnit.SECONDS), fb.get(20, TimeUnit.SECONDS)));
            assertTrue(results.remove("confirmed"));
            assertEquals(List.of("no_seats"), results);
        } finally { executor.shutdownNow(); }
        assertEquals(1, passengerRepository.countByTrip_IdAndStatus(trip.id(), PassengerRequestStatus.CONFIRMED));
        assertEquals(0, publications.getTrip(trip.id()).availableSeats());
        assertEquals(0, publications.searchTrips(routeKey, null, null, "passenger", 0, 20).totalElements());
    }

    @Test void confirmationIsIdempotentAndCancellationRestoresSeatAndHidesContacts() {
        User driver = user(true), passenger = user(false), stranger = user(false);
        TripResponse trip = as(driver, () -> publications.createTrip(new TripCreateRequest(null,
                location("A"), location("B"), future(), BigDecimal.ONE, false, false, null, new BigDecimal("700"),
                false, null, false, false, ContactMethod.TELEGRAM, "t.me/trip_driver")));
        assertEquals(ContactMethod.TELEGRAM, publications.getTrip(trip.id()).contactMethod());
        UUID id = as(passenger, () -> passengers.create(trip.id())).id();
        expect("contacts_unavailable", () -> as(passenger, () -> passengers.getContacts(id)));
        var first = as(driver, () -> passengers.confirm(id));
        assertEquals("700.00", first.agreedPrice());
        assertEquals(first.id(), as(driver, () -> passengers.confirm(id)).id());
        var contact = as(passenger, () -> passengers.getContacts(id)).driver();
        assertEquals(driver.getPhone(), contact.phone());
        assertEquals(ContactMethod.TELEGRAM, contact.contactMethod());
        assertEquals("@trip_driver", contact.telegramContact());
        expect("not_found", () -> as(stranger, () -> passengers.getContacts(id)));
        expect("not_found", () -> as(stranger, () -> passengers.cancel(id)));
        as(passenger, () -> passengers.cancel(id));
        as(passenger, () -> passengers.cancel(id));
        assertEquals(1, publications.getTrip(trip.id()).availableSeats());
        expect("contacts_unavailable", () -> as(passenger, () -> passengers.getContacts(id)));
        assertEquals(PassengerRequestStatus.PENDING, as(passenger, () -> passengers.create(trip.id())).status());
    }

    @Test void thirdDistinctCancellationImmediatelyOpensOneReviewForTheInitiatingRole() {
        User driver = user(true), passenger = user(false);
        UUID tripId = trip(driver, 1, false, future()).id();
        UUID reviewId = null;
        for (int count = 1; count <= 4; count++) {
            UUID requestId = as(passenger, () -> passengers.create(tripId)).id();
            as(driver, () -> passengers.confirm(requestId));
            if (count == 1) {
                // This order was agreed before the rolling window and cancelled inside it.
                jdbc.update("update status_history set changed_at = now() - interval '31 days' " +
                        "where entity_type = 'PASSENGER_REQUEST' and entity_id = ? and status = 'CONFIRMED'", requestId);
            }
            as(passenger, () -> passengers.cancel(requestId));
            as(passenger, () -> passengers.cancel(requestId));
            var open = cancellationReviews.findFirstByUser_IdAndStatus(passenger.getId(), CancellationReviewStatus.OPEN);
            if (count < 3) {
                assertTrue(open.isEmpty());
            } else {
                CancellationReview review = open.orElseThrow();
                assertEquals(RoleName.CLIENT, review.getRole());
                assertEquals(count, review.getAgreedOrders());
                assertEquals(count, review.getCancelledOrders());
                if (count == 3) reviewId = review.getId();
                else assertEquals(reviewId, review.getId());
                var cancellations = orderCancellations.findInPeriod(passenger.getId(), RoleName.CLIENT,
                        CancellationKind.USER, review.getPeriodFrom(), review.getPeriodTo());
                assertEquals(count, cancellations.size());
                assertEquals(requestId, cancellations.get(0).getOrderId());
            }
        }
        assertTrue(cancellationReviews.findFirstByUser_IdAndStatus(driver.getId(), CancellationReviewStatus.OPEN).isEmpty());
    }

    @Test void completedTripClosesWaitingRequestsAndPreservesConfirmedHistory() {
        User driver = user(true), first = user(false), second = user(false);
        TripResponse trip = trip(driver, 2, true, future());
        UUID a = as(first, () -> passengers.create(trip.id())).id();
        UUID b = as(second, () -> passengers.create(trip.id())).id();
        UUID parcel = as(first, () -> parcels.create(trip.id(), new ParcelCreateRequest("Документы"))).id();
        as(driver, () -> passengers.confirm(a));
        as(driver, () -> parcels.quote(parcel, new PriceRequest(new BigDecimal("100"))));
        as(first, () -> parcels.accept(parcel));
        Departures.trip(jdbc, trip.id());
        as(driver, () -> publications.finishTrip(trip.id(), true));
        assertEquals(PassengerRequestStatus.COMPLETED, as(first, () -> passengers.findById(a)).status());
        assertEquals(PassengerRequestStatus.CLOSED, as(second, () -> passengers.findById(b)).status());
        assertEquals(ParcelRequestStatus.COMPLETED, as(first, () -> parcels.findById(parcel)).status());
        assertEquals(1, publications.getTrip(trip.id()).availableSeats());
        assertNotNull(as(first, () -> passengers.getContacts(a)).licensePlate());
        Departures.trip(jdbc, trip.id());
        assertEquals(TripStatus.COMPLETED, as(driver, () -> publications.finishTrip(trip.id(), true)).status());
        expect("invalid_state", () -> as(driver, () -> publications.finishTrip(trip.id(), false)));
    }

    @Test void editingSeatsUsesThePublishedVehicleAndKeepsLegacyBookings() {
        User driver = user(true);
        Vehicle vehicle = vehicles.findByOwner_Id(driver.getId()).orElseThrow();
        TripResponse carTrip = trip(driver, 2, true, future());
        vehicle.setType(VehicleType.TRUCK);
        vehicles.saveAndFlush(vehicle);
        TripResponse truckTrip = trip(driver, 1, true, future());
        assertEquals(3, as(driver, () -> publications.changeSeats(carTrip.id(), 3)).offeredSeats());

        vehicle.setType(VehicleType.CAR);
        vehicles.saveAndFlush(vehicle);
        jdbc.update("update trips set offered_seats = 3 where id = ?", truckTrip.id());
        assertEquals(3, publications.getTrip(truckTrip.id()).offeredSeats());
        ApiException error = assertThrows(ApiException.class,
                () -> as(driver, () -> publications.changeSeats(truckTrip.id(), 2)));
        assertEquals("cargo_one_passenger", error.getFieldErrors().get("offeredSeats"));

        User first = user(false), second = user(false);
        for (User passenger : List.of(first, second)) {
            UUID request = as(passenger, () -> passengers.create(truckTrip.id())).id();
            as(driver, () -> passengers.confirm(request));
        }
        expect("seats_below_confirmed", () -> as(driver, () -> publications.changeSeats(truckTrip.id(), 1)));
        assertEquals(1, publications.getTrip(truckTrip.id()).availableSeats());
    }

    @Test void cancellationPropagatesAndSeatsCannotDropBelowConfirmedCount() {
        User driver = user(true), passenger = user(false);
        TripResponse trip = trip(driver, 1, true, future());
        UUID id = as(passenger, () -> passengers.create(trip.id())).id();
        as(driver, () -> passengers.confirm(id));
        expect("seats_below_confirmed", () -> as(driver, () -> publications.changeSeats(trip.id(), 0)));
        UUID parcel = as(passenger, () -> parcels.create(trip.id(), new ParcelCreateRequest("Сумка"))).id();
        as(driver, () -> publications.finishTrip(trip.id(), false));
        assertEquals(PassengerRequestStatus.CANCELLED, as(passenger, () -> passengers.findById(id)).status());
        assertEquals(ParcelRequestStatus.CANCELLED, as(passenger, () -> parcels.findById(parcel)).status());
        expect("publication_closed", () -> as(passenger, () -> passengers.create(trip.id())));
    }

    @Test void departureClosesOnlyPendingPassengers() {
        User driver = user(true), first = user(false), second = user(false);
        TripResponse trip = trip(driver, 2, false, future());
        UUID a = as(first, () -> passengers.create(trip.id())).id();
        UUID b = as(second, () -> passengers.create(trip.id())).id();
        as(driver, () -> passengers.confirm(a));
        Trip saved = trips.findById(trip.id()).orElseThrow();
        saved.setDepartureAt(future().minusDays(3));
        trips.saveAndFlush(saved);
        assertEquals(PassengerRequestStatus.CLOSED, as(second, () -> passengers.findMine(null, 0, 20)).items().get(0).status());
        assertEquals(PassengerRequestStatus.CONFIRMED, as(first, () -> passengers.findById(a)).status());
        expect("publication_closed", () -> as(driver, () -> passengers.confirm(b)));
    }

    @Test void parcelOnlyTripAndBishkekDaySearchFollowPublicContract() {
        User driver = user(true);
        LocalDate date = LocalDate.now(ZoneOffset.ofHours(6)).plusDays(3);
        TripResponse before = trip(driver, 1, false, date.atStartOfDay().atOffset(ZoneOffset.ofHours(6)).minusMinutes(1));
        TripResponse selected = trip(driver, 0, true, date.atStartOfDay().atOffset(ZoneOffset.ofHours(6)).plusMinutes(1));
        assertNull(selected.pricePerPassenger());
        assertEquals(0, publications.searchTrips(routeKey, null, date, "passenger", 0, 20).totalElements());
        var result = publications.searchTrips(routeKey, null, date, "parcel", 0, 20);
        assertEquals(1, result.totalElements());
        assertEquals(selected.id(), result.items().get(0).id());
        assertEquals(1, publications.searchTrips(routeKey, null, null, "passenger", 0, 1).totalElements());
        assertEquals(before.id(), publications.searchTrips(routeKey, null, null, "passenger", 0, 1).items().get(0).id());
    }

    @Test void onlySelectedCargoDriverCanCompleteAndOthersBecomeNotSelected() {
        User client = user(false), driver = user(true), other = user(true);
        for (User owner : List.of(driver, other)) {
            Vehicle vehicle = vehicles.findByOwner_Id(owner.getId()).orElseThrow();
            vehicle.setType(VehicleType.PORTER);
            vehicle.setLoadCapacityKg(new BigDecimal("1000.000"));
            vehicles.saveAndFlush(vehicle);
        }
        var cargo = as(client, () -> publications.createCargo(new CargoRequestCreateRequest(location("A"), location("B"),
                future(), "Мебель", VehicleType.PORTER, new BigDecimal("100.000"), "1 x 1 x 1", new BigDecimal("2000"), null, null, ContactMethod.WHATSAPP, null)));
        UUID chosen = as(driver, () -> offers.create(cargo.id(), new CargoOfferCreateRequest(new BigDecimal("2500"), null))).id();
        UUID rejected = as(other, () -> offers.create(cargo.id(), new CargoOfferCreateRequest(new BigDecimal("2000"), null))).id();
        as(client, () -> offers.accept(chosen));
        Departures.cargo(jdbc, cargo.id());
        expect("forbidden", () -> as(client, () -> publications.finishCargo(cargo.id(), true)));
        expect("forbidden", () -> as(other, () -> publications.finishCargo(cargo.id(), true)));
        assertEquals(CargoRequestStatus.COMPLETED, as(driver, () -> publications.finishCargo(cargo.id(), true)).status());
        assertEquals(CargoOfferStatus.NOT_SELECTED, as(other, () -> offers.findById(rejected)).status());
        assertNotNull(as(client, () -> offers.getContacts(chosen)).driver().phone());
        assertEquals(ContactMethod.WHATSAPP, as(driver, () -> offers.getContacts(chosen)).client().contactMethod());
    }

    @Test void tripSearchFiltersBeforePagingAndCountsOnlyConfirmedSeats() {
        User driver = user(true), passenger = user(false), waiting = user(false);
        OffsetDateTime departure = future();
        TripResponse full = trip(driver, 1, true, departure);
        UUID request = as(passenger, () -> passengers.create(full.id())).id();
        as(driver, () -> passengers.confirm(request));
        TripResponse first = trip(driver, 2, false, departure.plusHours(1));
        UUID confirmed = as(passenger, () -> passengers.create(first.id())).id();
        as(driver, () -> passengers.confirm(confirmed));
        as(waiting, () -> passengers.create(first.id()));
        TripResponse second = trip(driver, 2, false, departure.plusHours(2));
        TripResponse cancelled = trip(driver, 2, false, departure.plusHours(3));
        as(driver, () -> publications.finishTrip(cancelled.id(), false));
        TripResponse expired = trip(driver, 2, false, departure.plusHours(4));
        jdbc.update("update trips set departure_at = ? where id = ?", departure.minusDays(2), expired.id());
        var page = publications.searchTrips(" " + routeKey + " ", routeKey, null, "passenger", 0, 1);
        assertEquals(2, page.totalElements());
        assertEquals(first.id(), page.items().get(0).id());
        assertEquals(1, page.items().get(0).availableSeats());
        assertEquals(second.id(), publications.searchTrips(routeKey, routeKey, null, "passenger", 1, 1).items().get(0).id());
        assertEquals(0, publications.searchTrips(routeKey, "other", null, "passenger", 0, 20).totalElements());
        assertEquals(full.id(), publications.searchTrips(routeKey, routeKey, null, "parcel", 0, 20).items().get(0).id());
    }

    @Test void equalDepartureTimesHaveStablePages() {
        User driver = user(true);
        OffsetDateTime departure = future();
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < 3; i++) ids.add(trip(driver, 1, false, departure).id());
        ids.sort(Comparator.comparing(UUID::toString));
        for (int page = 0; page < 3; page++) {
            var result = publications.searchTrips(routeKey, null, null, "passenger", page, 1);
            assertEquals(3, result.totalElements());
            assertEquals(ids.get(page), result.items().get(0).id());
        }
        assertTrue(publications.searchTrips(routeKey, null, null, "passenger", 3, 1).items().isEmpty());
    }

    @Test void cargoSearchCombinesDateRouteAndVehicleFilters() {
        User client = user(false);
        LocalDate date = LocalDate.now(ZoneOffset.ofHours(6)).plusDays(3);
        OffsetDateTime start = date.atStartOfDay().atOffset(ZoneOffset.ofHours(6));
        CargoRequestResponse first = cargo(client, VehicleType.PORTER, start);
        CargoRequestResponse second = cargo(client, VehicleType.PORTER, start.plusHours(23));
        cargo(client, VehicleType.PORTER, start.minusMinutes(1));
        cargo(client, VehicleType.PORTER, start.plusDays(1));
        cargo(client, VehicleType.TRUCK, start.plusHours(1));
        CargoRequestResponse closed = cargo(client, VehicleType.PORTER, start.plusHours(2));
        as(client, () -> publications.finishCargo(closed.id(), false));
        var result = publications.searchCargo(routeKey, routeKey, date, VehicleType.PORTER, 0, 1);
        assertEquals(2, result.totalElements());
        assertEquals(first.id(), result.items().get(0).id());
        assertEquals(second.id(), publications.searchCargo(routeKey, routeKey, date, VehicleType.PORTER, 1, 1).items().get(0).id());
        assertEquals(3, publications.searchCargo(routeKey, null, date, null, 0, 20).totalElements());
        assertEquals(5, publications.searchCargo(routeKey, " ", null, null, 0, 20).totalElements());
        assertEquals(0, publications.searchCargo(routeKey, "other", date, null, 0, 20).totalElements());
        assertEquals(0, publications.searchCargo(routeKey, null, date.minusDays(5), null, 0, 20).totalElements());
    }

    @Test void ownPublicationsExcludeOtherOwnersAndPreserveHistorySeatCounts() {
        User driver = user(true), other = user(true), passenger = user(false);
        TripResponse completed = trip(driver, 2, false, future());
        UUID request = as(passenger, () -> passengers.create(completed.id())).id();
        as(driver, () -> passengers.confirm(request));
        Departures.trip(jdbc, completed.id());
        as(driver, () -> publications.finishTrip(completed.id(), true));
        trip(other, 3, false, future());
        var history = as(driver, () -> publications.myTrips(null, 0, 20));
        assertEquals(1, history.totalElements());
        assertEquals(completed.id(), history.items().get(0).id());
        assertEquals(1, history.items().get(0).availableSeats());
        assertEquals(TripStatus.COMPLETED, history.items().get(0).status());
        CargoRequestResponse own = cargo(driver, VehicleType.PORTER, future());
        cargo(other, VehicleType.TRUCK, future());
        var ownCargo = as(driver, () -> publications.myCargo(null, 0, 20));
        assertEquals(1, ownCargo.totalElements());
        assertEquals(own.id(), ownCargo.items().get(0).id());
    }

    @Test void tripListDoesNotRunASeatCountQueryForEachCard() {
        User driver = user(true);
        for (int i = 0; i < 6; i++) trip(driver, 2, false, future().plusHours(i));
        var statistics = entityManagerFactory.unwrap(org.hibernate.SessionFactory.class).getStatistics();
        boolean wasEnabled = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
        try {
            statistics.clear();
            assertEquals(2, publications.searchTrips(routeKey, null, null, "passenger", 0, 2).items().size());
            long smallPageQueries = statistics.getQueryExecutionCount();
            statistics.clear();
            assertEquals(5, publications.searchTrips(routeKey, null, null, "passenger", 0, 5).items().size());
            assertEquals(smallPageQueries, statistics.getQueryExecutionCount());
            statistics.clear();
            assertEquals(2, as(driver, () -> publications.myTrips(null, 0, 2)).items().size());
            long smallHistoryQueries = statistics.getQueryExecutionCount();
            statistics.clear();
            assertEquals(5, as(driver, () -> publications.myTrips(null, 0, 5)).items().size());
            assertEquals(smallHistoryQueries, statistics.getQueryExecutionCount());
        } finally {
            statistics.setStatisticsEnabled(wasEnabled);
        }
    }

    @Test void searchRejectsUnknownModeAndInvalidPages() {
        expect("validation_failed", () -> publications.searchTrips(null, null, null, "other", 0, 20));
        expect("invalid_request", () -> publications.searchTrips(null, null, null, "passenger", -1, 20));
        expect("invalid_request", () -> publications.searchCargo(null, null, null, null, 0, 0));
    }

    private CargoRequestResponse cargo(User client, VehicleType type, OffsetDateTime departure) {
        return as(client, () -> publications.createCargo(new CargoRequestCreateRequest(location("A"), location("B"),
                departure, "Мебель", type, new BigDecimal("100.000"), "1 x 1 x 1", new BigDecimal("2000"), null)));
    }

    private String confirmAfter(CountDownLatch start, User driver, UUID id) throws InterruptedException {
        start.await();
        try { as(driver, () -> passengers.confirm(id)); return "confirmed"; }
        catch (ApiException exception) { return exception.getCode(); }
    }
    private static void expect(String code, Supplier<?> action) {
        assertEquals(code, assertThrows(ApiException.class, action::get).getCode());
    }
    private static <T> T as(User user, Supplier<T> action) {
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user.getEmail(), null, List.of()));
        SecurityContextHolder.setContext(context);
        try { return action.get(); } finally { SecurityContextHolder.clearContext(); }
    }
    private User user(boolean driver) {
        User user = new User();
        user.setName("Prototype test"); user.setEmail("prototype-" + UUID.randomUUID() + "@example.com");
        user.setPassword("unused-test-hash"); user.setPhone("+996700123456");
        user.addRole(roles.findByRoleName(RoleName.CLIENT).orElseThrow());
        if (driver) user.addRole(roles.findByRoleName(RoleName.DRIVER).orElseThrow());
        user = users.saveAndFlush(user); testUsers.add(user.getId());
        if (driver) {
            Vehicle vehicle = new Vehicle(); vehicle.setOwner(user); vehicle.setType(VehicleType.CAR);
            vehicle.setBrand("Test"); vehicle.setModel("Car"); vehicle.setColor("White");
            vehicle.setLicensePlate("P" + UUID.randomUUID().toString().substring(0, 8)); vehicle.setPassengerCapacity(4);
            vehicles.saveAndFlush(vehicle);
        }
        return user;
    }
    private TripResponse trip(User driver, int seats, boolean parcels, OffsetDateTime departure) {
        return as(driver, () -> publications.createTrip(new TripCreateRequest(null, location("A"), location("B"),
                departure, seats, parcels, false, null, seats == 0 ? null : new BigDecimal("700"))));
    }
    private LocationRequest location(String label) {
        return new LocationRequest(label, new BigDecimal("42.87"), new BigDecimal("74.59"), routeKey, "Бишкек");
    }
    private static OffsetDateTime future() { return OffsetDateTime.now(ZoneOffset.ofHours(6)).plusDays(1); }
}
