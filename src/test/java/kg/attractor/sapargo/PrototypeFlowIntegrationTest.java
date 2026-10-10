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

// Real PostgreSQL is required: the last-seat test uses two independent transactions.
@SpringBootTest
class PrototypeFlowIntegrationTest {
    @Autowired PublicationService publications;
    @Autowired PassengerRequestService passengers;
    @Autowired ParcelRequestService parcels;
    @Autowired CargoOfferService offers;
    @Autowired TripRepository trips;
    @Autowired PassengerRequestRepository passengerRepository;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired VehicleRepository vehicles;
    @Autowired JdbcTemplate jdbc;
    final List<UUID> testUsers = new ArrayList<>();
    final String routeKey = "test:" + UUID.randomUUID();

    @AfterEach void cleanup() {
        SecurityContextHolder.clearContext();
        // Delete only this test's fixtures, including committed concurrent transactions.
        for (UUID id : testUsers) {
            jdbc.update("delete from passenger_requests where passenger_id = ? or trip_id in (select id from trips where driver_id = ?)", id, id);
            jdbc.update("delete from parcel_requests where sender_id = ? or trip_id in (select id from trips where driver_id = ?)", id, id);
            jdbc.update("delete from cargo_offers where cargo_request_id in (select id from cargo_requests where client_id = ?) or vehicle_id in (select id from vehicles where owner_id = ?)", id, id);
            jdbc.update("delete from cargo_requests where client_id = ?", id);
            jdbc.update("delete from trips where driver_id = ?", id);
            jdbc.update("delete from vehicles where owner_id = ?", id);
            jdbc.update("delete from user_roles where user_id = ?", id);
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
        TripResponse trip = trip(driver, 1, false, future());
        UUID id = as(passenger, () -> passengers.create(trip.id())).id();
        expect("contacts_unavailable", () -> as(passenger, () -> passengers.getContacts(id)));
        var first = as(driver, () -> passengers.confirm(id));
        assertEquals("700.00", first.agreedPrice());
        assertEquals(first.id(), as(driver, () -> passengers.confirm(id)).id());
        assertEquals(driver.getPhone(), as(passenger, () -> passengers.getContacts(id)).driver().phone());
        expect("not_found", () -> as(stranger, () -> passengers.getContacts(id)));
        expect("not_found", () -> as(stranger, () -> passengers.cancel(id)));
        as(passenger, () -> passengers.cancel(id));
        as(passenger, () -> passengers.cancel(id));
        assertEquals(1, publications.getTrip(trip.id()).availableSeats());
        expect("contacts_unavailable", () -> as(passenger, () -> passengers.getContacts(id)));
        assertEquals(PassengerRequestStatus.PENDING, as(passenger, () -> passengers.create(trip.id())).status());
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
        as(driver, () -> publications.finishTrip(trip.id(), true));
        assertEquals(PassengerRequestStatus.COMPLETED, as(first, () -> passengers.findById(a)).status());
        assertEquals(PassengerRequestStatus.CLOSED, as(second, () -> passengers.findById(b)).status());
        assertEquals(ParcelRequestStatus.COMPLETED, as(first, () -> parcels.findById(parcel)).status());
        assertEquals(1, publications.getTrip(trip.id()).availableSeats());
        assertNotNull(as(first, () -> passengers.getContacts(a)).licensePlate());
        assertEquals(TripStatus.COMPLETED, as(driver, () -> publications.finishTrip(trip.id(), true)).status());
        expect("invalid_state", () -> as(driver, () -> publications.finishTrip(trip.id(), false)));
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
        assertEquals(PassengerRequestStatus.CLOSED, as(second, () -> passengers.findMine(0, 20)).items().get(0).status());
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
                future(), "Мебель", VehicleType.PORTER, new BigDecimal("100.000"), "1 x 1 x 1", new BigDecimal("2000"), null)));
        UUID chosen = as(driver, () -> offers.create(cargo.id(), new CargoOfferCreateRequest(new BigDecimal("2500"), null))).id();
        UUID rejected = as(other, () -> offers.create(cargo.id(), new CargoOfferCreateRequest(new BigDecimal("2000"), null))).id();
        as(client, () -> offers.accept(chosen));
        expect("forbidden", () -> as(client, () -> publications.finishCargo(cargo.id(), true)));
        expect("forbidden", () -> as(other, () -> publications.finishCargo(cargo.id(), true)));
        assertEquals(CargoRequestStatus.COMPLETED, as(driver, () -> publications.finishCargo(cargo.id(), true)).status());
        assertEquals(CargoOfferStatus.NOT_SELECTED, as(other, () -> offers.findById(rejected)).status());
        assertNotNull(as(client, () -> offers.getContacts(chosen)).driver().phone());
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
