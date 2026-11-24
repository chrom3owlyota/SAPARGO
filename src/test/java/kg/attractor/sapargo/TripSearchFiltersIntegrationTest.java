package kg.attractor.sapargo;

import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.PassengerRequest;
import kg.attractor.sapargo.models.Role;
import kg.attractor.sapargo.models.Trip;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.Language;
import kg.attractor.sapargo.models.enums.PassengerRequestStatus;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.models.enums.TripStatus;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.repository.PassengerRequestRepository;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.TripRepository;
import kg.attractor.sapargo.repository.UserRepository;
import kg.attractor.sapargo.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@Transactional
class TripSearchFiltersIntegrationTest {
    private static final ZoneId BISHKEK = ZoneId.of("Asia/Bishkek");
    private static final String FROM_KEY = "search-filter-test:bishkek";
    private static final String TO_KEY = "search-filter-test:naryn";

    @Autowired private TripRepository tripRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PassengerRequestRepository passengerRequestRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private VehicleRepository vehicleRepository;

    private LocalDate departureDate;
    private Trip carTrip;
    private Trip minivanTrip;

    @BeforeEach
    void setUp() {
        departureDate = LocalDate.now(BISHKEK).plusDays(2);
        Role driverRole = roleRepository.findByRoleName(RoleName.DRIVER).orElseThrow();
        carTrip = createTrip(VehicleType.CAR, 4, "700.00", driverRole);
        minivanTrip = createTrip(VehicleType.MINIVAN, 6, "500.00", driverRole);
        passengerRequestRepository.saveAndFlush(confirmedPassenger(carTrip));
        tripRepository.flush();
    }

    @Test
    void searchWithoutNewFiltersKeepsBothMatchingTrips() {
        assertEquals(Set.of(carTrip.getId(), minivanTrip.getId()), ids(search(null, null, null, false)));
    }

    @Test
    void minSeatsFindsTripsWithEnoughCurrentlyAvailableSeats() {
        assertEquals(Set.of(minivanTrip.getId()), ids(search(4, null, null, false)));
    }

    @Test
    void maxPriceFindsTripsAtOrBelowPriceLimit() {
        assertEquals(Set.of(minivanTrip.getId()), ids(search(null, new BigDecimal("600.00"), null, false)));
    }

    @Test
    void vehicleTypeFiltersTheTripVehicle() {
        assertEquals(Set.of(carTrip.getId()), ids(search(null, null, VehicleType.CAR, false)));
    }

    @Test
    void combinedFiltersAreAppliedTogether() {
        assertEquals(Set.of(minivanTrip.getId()), ids(search(4, new BigDecimal("600.00"), VehicleType.MINIVAN, false)));
        assertEquals(Set.of(), ids(search(4, new BigDecimal("400.00"), null, false)));
        assertEquals(Set.of(), ids(search(4, new BigDecimal("600.00"), VehicleType.CAR, false)));
    }

    @Test
    void vehicleTypeAlsoWorksForParcelMode() {
        assertEquals(Set.of(minivanTrip.getId()), ids(search(null, null, VehicleType.MINIVAN, true)));
    }

    @Test
    void animalTransportSettingCanBeFilteredAndCombinedWithOtherFilters() {
        carTrip.setAllowsAnimals(true);
        minivanTrip.setAllowsAnimals(false);
        tripRepository.saveAndFlush(carTrip);
        tripRepository.saveAndFlush(minivanTrip);

        assertEquals(Set.of(carTrip.getId()), ids(search(null, null, null, false, true)));
        assertEquals(Set.of(minivanTrip.getId()), ids(search(null, null, null, false, false)));
        assertEquals(Set.of(carTrip.getId()), ids(search(2, new BigDecimal("800.00"), VehicleType.CAR, false, true)));
        assertEquals(Set.of(), ids(search(2, new BigDecimal("800.00"), VehicleType.MINIVAN, false, true)));
    }

    @Test
    void parcelPriceFilterUsesThePublishedParcelPriceRatherThanAPassengerFare() {
        carTrip.setParcelPrice(new BigDecimal("300.00"));
        minivanTrip.setParcelPrice(new BigDecimal("900.00"));
        tripRepository.saveAndFlush(carTrip);
        tripRepository.saveAndFlush(minivanTrip);
        assertEquals(Set.of(carTrip.getId()), ids(search(null, new BigDecimal("400.00"), null, true)));
        assertEquals(Set.of(), ids(search(null, new BigDecimal("400.00"), null, false)));
    }

    @Test
    void negotiatedParcelPricesAreVisibleWithoutALimitAndExcludedWhenAPriceLimitIsSet() {
        carTrip.setParcelPrice(null);
        minivanTrip.setParcelPrice(null);
        tripRepository.saveAndFlush(carTrip);
        tripRepository.saveAndFlush(minivanTrip);
        assertEquals(Set.of(carTrip.getId(), minivanTrip.getId()), ids(search(null, null, null, true)));
        assertEquals(Set.of(), ids(search(null, new BigDecimal("1000.00"), null, true)));
    }

    private PassengerRequest confirmedPassenger(Trip trip) {
        User passenger = new User();
        passenger.setName("Search Test Passenger");
        passenger.setEmail("search-passenger-" + UUID.randomUUID() + "@example.com");
        passenger.setPassword("test-password");
        passenger.setLanguage(Language.RU);
        passenger = userRepository.saveAndFlush(passenger);

        PassengerRequest request = new PassengerRequest();
        request.setTrip(trip);
        request.setPassenger(passenger);
        request.setStatus(PassengerRequestStatus.CONFIRMED);
        request.setAgreedPrice(new BigDecimal("700.00"));
        return request;
    }

    private Trip createTrip(VehicleType type, int offeredSeats, String price, Role driverRole) {
        User driver = new User();
        driver.setName("Search Test Driver");
        driver.setEmail("search-filter-" + UUID.randomUUID() + "@example.com");
        driver.setPassword("test-password");
        driver.setLanguage(Language.RU);
        driver.addRole(driverRole);
        driver = userRepository.saveAndFlush(driver);

        Vehicle vehicle = new Vehicle();
        vehicle.setOwner(driver);
        vehicle.setType(type);
        vehicle.setBrand("Test");
        vehicle.setModel(type.name());
        vehicle.setLicensePlate("TEST-" + UUID.randomUUID().toString().substring(0, 8));
        vehicle.setColor("White");
        vehicle.setPassengerCapacity(type == VehicleType.CAR ? 4 : 8);
        vehicle = vehicleRepository.saveAndFlush(vehicle);

        Trip trip = new Trip();
        trip.setDriver(driver);
        trip.setVehicle(vehicle);
        trip.setFrom(location("Бишкек", FROM_KEY));
        trip.setTo(location("Нарын", TO_KEY));
        trip.setDepartureAt(OffsetDateTime.of(departureDate, LocalTime.of(14, 0), ZoneOffset.ofHours(6)));
        trip.setOfferedSeats(offeredSeats);
        trip.setAllowsParcels(true);
        trip.setAllowsBaggage(true);
        trip.setPricePerPassenger(new BigDecimal(price));
        trip.setStatus(TripStatus.PUBLISHED);
        return tripRepository.saveAndFlush(trip);
    }

    private static Location location(String label, String key) {
        Location location = new Location();
        location.setLabel(label);
        location.setLocalityName(label);
        location.setLocalityKey(key);
        location.setLatitude(new BigDecimal("42.87"));
        location.setLongitude(new BigDecimal("74.59"));
        return location;
    }

    private Page<Trip> search(Integer minSeats, BigDecimal maxPrice, VehicleType vehicleType, boolean parcelsOnly) {
        return search(minSeats, maxPrice, vehicleType, parcelsOnly, null);
    }

    private Page<Trip> search(Integer minSeats, BigDecimal maxPrice, VehicleType vehicleType, boolean parcelsOnly,
                              Boolean allowsAnimals) {
        OffsetDateTime start = departureDate.atStartOfDay(BISHKEK).toOffsetDateTime();
        return tripRepository.search(
                TripStatus.PUBLISHED,
                OffsetDateTime.now(BISHKEK),
                FROM_KEY,
                TO_KEY,
                true,
                start,
                start.plusDays(1),
                parcelsOnly,
                PassengerRequestStatus.CONFIRMED,
                minSeats,
                maxPrice,
                vehicleType,
                allowsAnimals,
                PageRequest.of(0, 20)
        );
    }

    private static Set<UUID> ids(Page<Trip> trips) {
        return trips.getContent().stream().map(Trip::getId).collect(Collectors.toSet());
    }
}
