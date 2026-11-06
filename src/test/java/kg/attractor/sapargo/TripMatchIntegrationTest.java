package kg.attractor.sapargo;

import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.ParcelOrder;
import kg.attractor.sapargo.models.PassengerRequest;
import kg.attractor.sapargo.models.RideRequest;
import kg.attractor.sapargo.models.Trip;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.CargoRequestStatus;
import kg.attractor.sapargo.models.enums.ContactMethod;
import kg.attractor.sapargo.models.enums.ParcelOrderStatus;
import kg.attractor.sapargo.models.enums.PassengerRequestStatus;
import kg.attractor.sapargo.models.enums.RideRequestStatus;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.models.enums.TripStatus;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.repository.CargoRequestRepository;
import kg.attractor.sapargo.repository.ParcelOrderRepository;
import kg.attractor.sapargo.repository.PassengerRequestRepository;
import kg.attractor.sapargo.repository.RideRequestRepository;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.TripRepository;
import kg.attractor.sapargo.repository.UserRepository;
import kg.attractor.sapargo.repository.VehicleRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class TripMatchIntegrationTest {
    private static final ZoneId BISHKEK = ZoneId.of("Asia/Bishkek");

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired VehicleRepository vehicles;
    @Autowired TripRepository trips;
    @Autowired PassengerRequestRepository passengerRequests;
    @Autowired RideRequestRepository rideRequests;
    @Autowired ParcelOrderRepository parcelOrders;
    @Autowired CargoRequestRepository cargoRequests;
    @Autowired JdbcTemplate jdbc;

    private final List<UUID> testUsers = new ArrayList<>();
    private final String fromKey = "match-from:" + UUID.randomUUID();
    private final String toKey = "match-to:" + UUID.randomUUID();
    private final LocalDate tripDay = LocalDate.now(BISHKEK).plusDays(3);

    private User driver;
    private Vehicle porter;
    private User client;

    @BeforeEach
    void setUp() {
        driver = account("Driver");
        porter = vehicle(driver, VehicleType.PORTER, 3);
        client = account("Client");
    }

    @AfterEach
    void cleanup() {
        for (UUID id : testUsers) {
            jdbc.update("delete from passenger_requests where passenger_id = ?", id);
            jdbc.update("delete from ride_requests where passenger_id = ?", id);
            jdbc.update("delete from parcel_orders where sender_id = ?", id);
            jdbc.update("delete from cargo_requests where client_id = ?", id);
        }
        for (UUID id : testUsers) {
            jdbc.update("delete from passenger_requests where trip_id in (select id from trips where driver_id = ?)", id);
            jdbc.update("delete from trips where driver_id = ?", id);
            jdbc.update("delete from vehicles where owner_id = ?", id);
        }
        for (UUID id : testUsers) {
            jdbc.update("delete from user_roles where user_id = ?", id);
            jdbc.update("delete from balance_operations where driver_id = ?", id);
            jdbc.update("delete from driver_balances where driver_id = ?", id);
            jdbc.update("delete from users where id = ?", id);
        }
    }

    @Test
    void matchesFollowRouteDateWindowAndOpenStatusNearestFirst() throws Exception {
        Trip trip = trip(3, true);
        String dayBefore = ride(client, at(tripDay.minusDays(1), 18), 2, fromKey, toKey).getId().toString();
        String sameDay = ride(client, at(tripDay, 9), 1, fromKey, toKey).getId().toString();
        String dayAfter = ride(client, at(tripDay.plusDays(1), 23), 1, fromKey, toKey).getId().toString();
        String tooLate = ride(client, at(tripDay.plusDays(2), 0), 1, fromKey, toKey).getId().toString();
        String otherRoute = ride(client, at(tripDay, 10), 1, fromKey, "match-other:" + UUID.randomUUID()).getId().toString();
        RideRequest cancelled = ride(client, at(tripDay, 11), 1, fromKey, toKey);
        cancelled.setStatus(RideRequestStatus.CANCELLED);
        rideRequests.saveAndFlush(cancelled);
        String own = ride(driver, at(tripDay, 12), 1, fromKey, toKey).getId().toString();

        String parcelInWindow = parcel(client, tripDay.plusDays(1)).getId().toString();
        String parcelOutside = parcel(client, tripDay.plusDays(2)).getId().toString();
        ParcelOrder parcelCancelled = parcel(client, tripDay);
        parcelCancelled.setStatus(ParcelOrderStatus.CANCELLED);
        parcelOrders.saveAndFlush(parcelCancelled);
        String ownParcel = parcel(driver, tripDay).getId().toString();

        String cargoMatching = cargo(client, at(tripDay, 15), VehicleType.PORTER).getId().toString();
        String cargoOtherType = cargo(client, at(tripDay, 15), VehicleType.GAZELLE).getId().toString();
        CargoRequest cargoTaken = cargo(client, at(tripDay, 16), VehicleType.PORTER);
        cargoTaken.setStatus(CargoRequestStatus.DRIVER_SELECTED);
        cargoRequests.saveAndFlush(cargoTaken);

        matches(driver, trip)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tripId").value(trip.getId().toString()))
                .andExpect(jsonPath("$.dateFrom").value(tripDay.minusDays(1).toString()))
                .andExpect(jsonPath("$.dateTo").value(tripDay.plusDays(1).toString()))
                .andExpect(jsonPath("$.availableSeats").value(3))
                .andExpect(jsonPath("$.rideRequests[*].id", contains(dayBefore, sameDay, dayAfter)))
                .andExpect(jsonPath("$.rideRequests[*].id", not(hasItem(tooLate))))
                .andExpect(jsonPath("$.rideRequests[*].id", not(hasItem(otherRoute))))
                .andExpect(jsonPath("$.rideRequests[*].id", not(hasItem(cancelled.getId().toString()))))
                .andExpect(jsonPath("$.rideRequests[*].id", not(hasItem(own))))
                .andExpect(jsonPath("$.rideRequests[0].passenger.phone").doesNotExist())
                .andExpect(jsonPath("$.parcelOrders[*].id", contains(parcelInWindow)))
                .andExpect(jsonPath("$.parcelOrders[*].id", not(hasItem(parcelOutside))))
                .andExpect(jsonPath("$.parcelOrders[*].id", not(hasItem(ownParcel))))
                .andExpect(jsonPath("$.cargoRequests[*].id", contains(cargoMatching)))
                .andExpect(jsonPath("$.cargoRequests[*].id", not(hasItem(cargoOtherType))))
                .andExpect(jsonPath("$.cargoRequests[*].id", not(hasItem(cargoTaken.getId().toString()))));
    }

    @Test
    void passengerRequestsMustFitFreeSeats() throws Exception {
        Trip trip = trip(3, true);
        confirmedPassenger(trip);
        String fits = ride(client, at(tripDay, 9), 2, fromKey, toKey).getId().toString();
        String tooMany = ride(client, at(tripDay, 10), 3, fromKey, toKey).getId().toString();

        matches(driver, trip)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableSeats").value(2))
                .andExpect(jsonPath("$.rideRequests[*].id", contains(fits)))
                .andExpect(jsonPath("$.rideRequests[*].id", not(hasItem(tooMany))));
    }

    @Test
    void fullTripGetsNoPassengersAndTripWithoutParcelsGetsNoParcels() throws Exception {
        Trip trip = trip(1, false);
        confirmedPassenger(trip);
        ride(client, at(tripDay, 9), 1, fromKey, toKey);
        parcel(client, tripDay);
        String cargoMatching = cargo(client, at(tripDay, 15), VehicleType.PORTER).getId().toString();

        matches(driver, trip)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableSeats").value(0))
                .andExpect(jsonPath("$.rideRequests", hasSize(0)))
                .andExpect(jsonPath("$.parcelOrders", hasSize(0)))
                .andExpect(jsonPath("$.cargoRequests[*].id", contains(cargoMatching)));
    }

    @Test
    void cargoNeedsSameVehicleType() throws Exception {
        User carDriver = account("Car driver");
        vehicle(carDriver, VehicleType.CAR, 4);
        Trip trip = trip(carDriver, 3, true, at(tripDay, 12));
        cargo(client, at(tripDay, 15), VehicleType.PORTER);

        matches(carDriver, trip)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cargoRequests", hasSize(0)));
    }

    @Test
    void onlyAuthorOfPublishedFutureTripGetsMatches() throws Exception {
        Trip trip = trip(3, true);

        mvc.perform(get("/api/trips/{id}/matches", trip.getId()))
                .andExpect(status().isUnauthorized());
        matches(client, trip)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));
        mvc.perform(get("/api/trips/{id}/matches", UUID.randomUUID()).with(user(driver.getEmail())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("not_found"));

        trip.setStatus(TripStatus.COMPLETED);
        trips.saveAndFlush(trip);
        matches(driver, trip)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("publication_closed"));

        Trip departed = trip(3, true);
        jdbc.update("update trips set departure_at = ? where id = ?",
                OffsetDateTime.now().minusHours(1), departed.getId());
        matches(driver, departed)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("publication_closed"));
    }

    private ResultActions matches(User user, Trip trip) throws Exception {
        return mvc.perform(get("/api/trips/{id}/matches", trip.getId()).with(user(user.getEmail())));
    }

    private Trip trip(int seats, boolean parcels) {
        return trip(driver, seats, parcels, at(tripDay, 12));
    }

    private Trip trip(User owner, int seats, boolean parcels, OffsetDateTime departure) {
        Trip trip = new Trip();
        trip.setDriver(owner);
        trip.setVehicle(vehicles.findByOwner_Id(owner.getId()).orElseThrow());
        trip.setFrom(location("Бишкек", fromKey));
        trip.setTo(location("Нарын", toKey));
        trip.setDepartureAt(departure);
        trip.setOfferedSeats(seats);
        trip.setAllowsParcels(parcels);
        trip.setPricePerPassenger(new BigDecimal("700.00"));
        return trips.saveAndFlush(trip);
    }

    private void confirmedPassenger(Trip trip) {
        PassengerRequest request = new PassengerRequest();
        request.setTrip(trip);
        request.setPassenger(account("Confirmed"));
        request.setStatus(PassengerRequestStatus.CONFIRMED);
        passengerRequests.saveAndFlush(request);
    }

    private RideRequest ride(User passenger, OffsetDateTime departure, int count, String from, String to) {
        RideRequest ride = new RideRequest();
        ride.setPassenger(passenger);
        ride.setFrom(location("Бишкек", from));
        ride.setTo(location("Нарын", to));
        ride.setDepartureAt(departure);
        ride.setPassengers(count);
        ride.setBaggage(false);
        ride.setContactMethod(ContactMethod.CALL);
        return rideRequests.saveAndFlush(ride);
    }

    private ParcelOrder parcel(User sender, LocalDate date) {
        ParcelOrder order = new ParcelOrder();
        order.setSender(sender);
        order.setFrom(location("Бишкек", fromKey));
        order.setTo(location("Нарын", toKey));
        order.setCategory("BOX");
        order.setDescription("Коробка");
        order.setWeightKg(new BigDecimal("2.000"));
        order.setDeliveryDate(date);
        order.setBudget(new BigDecimal("300.00"));
        return parcelOrders.saveAndFlush(order);
    }

    private CargoRequest cargo(User owner, OffsetDateTime departure, VehicleType type) {
        CargoRequest request = new CargoRequest();
        request.setClient(owner);
        request.setFrom(location("Бишкек", fromKey));
        request.setTo(location("Нарын", toKey));
        request.setDepartureAt(departure);
        request.setCargoType("Мебель");
        request.setVehicleType(type);
        request.setWeightKg(new BigDecimal("150.000"));
        request.setDimensions("Диван");
        request.setBudget(new BigDecimal("2000.00"));
        return cargoRequests.saveAndFlush(request);
    }

    private Vehicle vehicle(User owner, VehicleType type, int capacity) {
        Vehicle vehicle = new Vehicle();
        vehicle.setOwner(owner);
        vehicle.setType(type);
        vehicle.setBrand("Hyundai");
        vehicle.setModel("Porter");
        vehicle.setColor("White");
        vehicle.setLicensePlate("M" + UUID.randomUUID().toString().substring(0, 8));
        vehicle.setPassengerCapacity(capacity);
        return vehicles.saveAndFlush(vehicle);
    }

    private User account(String name) {
        User user = new User();
        user.setName(name);
        user.setEmail("match-" + UUID.randomUUID() + "@example.com");
        user.setPassword("unused-test-hash");
        user.setPhone("+996700123456");
        user.addRole(roles.findByRoleName(RoleName.CLIENT).orElseThrow());
        user.addRole(roles.findByRoleName(RoleName.DRIVER).orElseThrow());
        user = users.saveAndFlush(user);
        testUsers.add(user.getId());
        return user;
    }

    private static Location location(String name, String key) {
        Location location = new Location();
        location.setLabel(name);
        location.setLatitude(new BigDecimal("42.8700000"));
        location.setLongitude(new BigDecimal("74.5900000"));
        location.setLocalityKey(key);
        location.setLocalityName(name);
        return location;
    }

    private static OffsetDateTime at(LocalDate day, int hour) {
        return day.atTime(LocalTime.of(hour, 0)).atZone(BISHKEK).toOffsetDateTime();
    }
}
