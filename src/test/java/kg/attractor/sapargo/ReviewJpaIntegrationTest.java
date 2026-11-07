package kg.attractor.sapargo;

import kg.attractor.sapargo.dto.ReviewCreateRequest;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.*;
import kg.attractor.sapargo.service.ReviewService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ReviewJpaIntegrationTest {
    @Autowired private MockMvc mvc;
    @Autowired private ReviewService reviewService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private VehicleRepository vehicleRepository;
    @Autowired private TripRepository tripRepository;
    @Autowired private CargoRequestRepository cargoRequestRepository;
    @Autowired private CargoOfferRepository cargoOfferRepository;
    @Autowired private PassengerRequestRepository passengerRequestRepository;
    @Autowired private ParcelRequestRepository parcelRequestRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private FreeTransportRepository freeTransportRepository;
    @Autowired private FreeTransportRequestRepository freeTransportRequestRepository;
    @Autowired private ParcelOrderRepository parcelOrderRepository;
    @Autowired private ParcelOfferRepository parcelOfferRepository;
    @Autowired private RideRequestRepository rideRequestRepository;
    @Autowired private RideOfferRepository rideOfferRepository;

    @ParameterizedTest
    @EnumSource(ReviewType.class)
    void bothDirectionsPersistAndDuplicateDoesNotChangeRating(ReviewType type) {
        User client = createUser("+996700222111");
        User driver = createUser("+996700222112");
        UUID target = target(type, client, driver);
        as(client, () -> reviewService.create(type, target, rating(5)));
        as(driver, () -> reviewService.create(type, target, rating(4)));
        assertEquals(new BigDecimal("5.0"), reviewService.received(driver.getId(), 0, 20).rating().average());
        assertEquals(new BigDecimal("4.0"), reviewService.received(client.getId(), 0, 20).rating().average());
        expectCode("review_exists", () -> as(client, () -> reviewService.create(type, target, rating(1))));
        assertEquals(1, reviewService.received(driver.getId(), 0, 20).totalElements());
        var state = as(client, () -> reviewService.state(type, target));
        assertFalse(state.canReview());
        assertEquals(5, state.myReview().rating());
        assertEquals(2, jdbc.queryForObject("select count(*) from reviews where author_id in (?, ?)",
                Integer.class, client.getId(), driver.getId()));
    }

    @ParameterizedTest(name = "sameCreatedAt={0}")
    @ValueSource(booleans = {false, true})
    void twoPassengersInOneTripHaveIndependentReviewsAndCorrectAverage(boolean sameCreatedAt) throws Exception {
        User driver = createUser("+996700222121");
        User first = createUser("+996700222122");
        User second = createUser("+996700222123");
        Trip trip = trip(driver, vehicle(driver, VehicleType.CAR), OffsetDateTime.now().minusDays(1));
        trip.setStatus(TripStatus.COMPLETED);
        tripRepository.saveAndFlush(trip);
        UUID firstId = passenger(first, trip).getId();
        UUID secondId = passenger(second, trip).getId();
        var firstReview = as(first, () -> reviewService.create(ReviewType.PASSENGER, firstId, rating(5)));
        var secondReview = as(second, () -> reviewService.create(ReviewType.PASSENGER, secondId, rating(4)));
        UUID highId = UUID.fromString("20000000-" + UUID.randomUUID().toString().substring(9));
        UUID lowId = UUID.fromString("10000000-" + UUID.randomUUID().toString().substring(9));
        OffsetDateTime newer = OffsetDateTime.now().withNano(0);
        OffsetDateTime older = sameCreatedAt ? newer : newer.minusSeconds(1);
        assertEquals(1, jdbc.update("update reviews set id = ?, created_at = ? where id = ?",
                highId, older, firstReview.id()));
        assertEquals(1, jdbc.update("update reviews set id = ?, created_at = ? where id = ?",
                lowId, newer, secondReview.id()));
        var firstPage = reviewService.received(driver.getId(), 0, 1);
        var secondPage = reviewService.received(driver.getId(), 1, 1);
        assertEquals(2, firstPage.totalElements());
        assertEquals(new BigDecimal("4.5"), firstPage.rating().average());
        assertEquals(sameCreatedAt ? first.getId() : second.getId(), firstPage.items().get(0).author().id());
        assertEquals(sameCreatedAt ? second.getId() : first.getId(), secondPage.items().get(0).author().id());
        assertEquals(sameCreatedAt ? highId : lowId, firstPage.items().get(0).id());
        assertEquals(sameCreatedAt ? lowId : highId, secondPage.items().get(0).id());
        mvc.perform(get("/api/users/" + driver.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rating").value(4.5))
                .andExpect(jsonPath("$.reviewsCount").value(2))
                .andExpect(jsonPath("$.email").doesNotExist())
                .andExpect(jsonPath("$.phone").doesNotExist())
                .andExpect(jsonPath("$.vehicle.licensePlate").doesNotExist());
        mvc.perform(get("/api/users/" + driver.getId() + "/reviews").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rating.average").value(4.5))
                .andExpect(jsonPath("$.rating.count").value(2))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value((sameCreatedAt ? highId : lowId).toString()));
        mvc.perform(get("/api/users/" + driver.getId() + "/reviews").param("size", "1").param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value((sameCreatedAt ? lowId : highId).toString()));
        expectCode("forbidden", () -> as(second, () -> reviewService.create(ReviewType.PASSENGER, firstId, rating(1))));
    }

    @ParameterizedTest
    @EnumSource(ReviewType.class)
    void simultaneousPostsSaveOnlyOneReview(ReviewType type) throws Exception {
        User client = createUser("+996700222131");
        User driver = createUser("+996700222132");
        UUID target = target(type, client, driver);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Callable<String> create = () -> {
            ready.countDown();
            assertTrue(start.await(10, TimeUnit.SECONDS));
            try {
                as(client, () -> reviewService.create(type, target, rating(5)));
                return "created";
            } catch (ApiException exception) {
                return exception.getCode();
            }
        };
        try {
            Future<String> first = pool.submit(create);
            Future<String> second = pool.submit(create);
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            List<String> results = new ArrayList<>(List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS)));
            assertTrue(results.remove("created"));
            assertEquals(List.of("review_exists"), results);
        } finally {
            pool.shutdownNow();
        }
        assertEquals(1, reviewService.received(driver.getId(), 0, 20).totalElements());
    }

    @Test
    void databaseEnforcesUniqueAuthorTargetAndChecksWithoutService() {
        User client = createUser("+996700222141");
        User driver = createUser("+996700222142");
        UUID target = target(ReviewType.PASSENGER, client, driver);
        as(client, () -> reviewService.create(ReviewType.PASSENGER, target, rating(5)));
        String insert = "insert into reviews(author_id, recipient_id, passenger_request_id, rating) values (?, ?, ?, ?)";
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbc.update(insert, client.getId(), driver.getId(), target, 3));
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbc.update(insert, driver.getId(), driver.getId(), target, 3));
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbc.update(insert, driver.getId(), client.getId(), target, 6));
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbc.update(insert, driver.getId(), client.getId(), null, 3));
    }

    @ParameterizedTest
    @EnumSource(value = ReviewType.class, names = {"PASSENGER", "PARCEL", "CARGO"})
    void detailsAndListsReturnReviewStateForEachParticipant(ReviewType type) throws Exception {
        User client = createUser("+996700222151");
        User driver = createUser("+996700222152");
        UUID targetId = target(type, client, driver);
        String resource;
        UUID responseId;
        String clientList;
        String driverList;
        if (type == ReviewType.CARGO) {
            resource = "cargo-requests";
            responseId = cargoOfferRepository.findByCargoRequest_IdAndStatus(targetId, CargoOfferStatus.ACCEPTED).get(0).getId();
            clientList = "/api/cargo-requests/" + targetId + "/offers";
            driverList = "/api/my/cargo-offers";
        } else {
            resource = type == ReviewType.PASSENGER ? "passenger-requests" : "parcel-requests";
            responseId = targetId;
            UUID tripId = type == ReviewType.PASSENGER
                    ? passengerRequestRepository.findTripIdById(targetId).orElseThrow()
                    : parcelRequestRepository.findById(targetId).orElseThrow().getTrip().getId();
            clientList = "/api/my/" + resource;
            driverList = "/api/trips/" + tripId + "/" + resource;
        }
        String details = "/api/" + (type == ReviewType.CARGO ? "cargo-offers" : resource) + "/" + responseId;
        String create = "/api/" + resource + "/" + targetId + "/reviews";
        mvc.perform(get(details).with(user(client.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.canReview").value(true))
                .andExpect(jsonPath("$.myReview").isEmpty());
        mvc.perform(post(create).with(user(client.getEmail())).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"rating\":5,\"text\":\"Хорошо\"}"))
                .andExpect(status().isCreated());
        mvc.perform(get(details).with(user(client.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.canReview").value(false))
                .andExpect(jsonPath("$.myReview.author.id").value(client.getId().toString()));
        mvc.perform(get(clientList).param("scope", "history").with(user(client.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].canReview").value(false))
                .andExpect(jsonPath("$.items[0].myReview.rating").value(5));
        mvc.perform(get(driverList).param("scope", "history").with(user(driver.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].canReview").value(true))
                .andExpect(jsonPath("$.items[0].myReview").isEmpty());
        mvc.perform(post(create).with(user(driver.getEmail())).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"rating\":4}"))
                .andExpect(status().isCreated());
        mvc.perform(get(driverList).param("scope", "history").with(user(driver.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].canReview").value(false))
                .andExpect(jsonPath("$.items[0].myReview.author.id").value(driver.getId().toString()));
        String myList = type == ReviewType.CARGO ? driverList : clientList;
        User viewer = type == ReviewType.CARGO ? driver : client;
        mvc.perform(get(myList).param("scope", "active").with(user(viewer.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/users/" + driver.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rating").value(5.0))
                .andExpect(jsonPath("$.reviewsCount").value(1));
        mvc.perform(get("/api/users/" + client.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rating").value(4.0))
                .andExpect(jsonPath("$.reviewsCount").value(1));
        mvc.perform(get(details).with(user(createUser("+996700222153").getEmail())))
                .andExpect(status().isNotFound());
        mvc.perform(get(details)).andExpect(status().isUnauthorized());
    }

    private UUID target(ReviewType type, User client, User driver) {
        Vehicle vehicle = vehicle(driver,
                type == ReviewType.CARGO ? VehicleType.PORTER : VehicleType.CAR);

        if (type == ReviewType.CARGO) {
            CargoRequest request = cargo(client, VehicleType.PORTER, BigDecimal.valueOf(1000));
            request.setStatus(CargoRequestStatus.COMPLETED);
            cargoRequestRepository.saveAndFlush(request);

            CargoOffer offer = new CargoOffer();
            offer.setCargoRequest(request);
            offer.setVehicle(vehicle);
            offer.setPrice(BigDecimal.valueOf(1000));
            offer.setStatus(CargoOfferStatus.ACCEPTED);
            cargoOfferRepository.saveAndFlush(offer);

            return request.getId();
        }

        if (type == ReviewType.PASSENGER || type == ReviewType.PARCEL) {
            Trip trip = trip(driver, vehicle, OffsetDateTime.now().minusDays(1));
            trip.setStatus(TripStatus.COMPLETED);
            tripRepository.saveAndFlush(trip);

            if (type == ReviewType.PASSENGER) {
                return passenger(client, trip).getId();
            }

            ParcelRequest parcel = new ParcelRequest();
            parcel.setSender(client);
            parcel.setTrip(trip);
            parcel.setDescription("Посылка");
            parcel.setPrice(BigDecimal.valueOf(300));
            parcel.setStatus(ParcelRequestStatus.COMPLETED);

            return parcelRequestRepository.saveAndFlush(parcel).getId();
        }

        if (type == ReviewType.FREE_TRANSPORT) {
            FreeTransport transport = new FreeTransport();
            transport.setDriver(driver);
            transport.setVehicle(vehicle);
            transport.setMode(FreeTransportMode.AREA);
            transport.setArea(location("Бишкек", "kg:bishkek", "42.8746", "74.5698"));
            transport.setAvailableFrom(OffsetDateTime.now().minusDays(1));
            transport.setAvailableUntil(OffsetDateTime.now().plusDays(1));
            transport.setPriceUnit(FreeTransportPriceUnit.NEGOTIABLE);
            transport.setStatus(FreeTransportStatus.COMPLETED);
            transport = freeTransportRepository.saveAndFlush(transport);

            FreeTransportRequest request = new FreeTransportRequest();
            request.setFreeTransport(transport);
            request.setClient(client);
            request.setDate(java.time.LocalDate.now());
            request.setDescription("Перевозка мебели");
            request.setStatus(FreeTransportRequestStatus.COMPLETED);

            return freeTransportRequestRepository.saveAndFlush(request).getId();
        }

        if (type == ReviewType.PARCEL_ORDER) {
            ParcelOrder order = new ParcelOrder();
            order.setSender(client);
            order.setFrom(location("Бишкек", "kg:bishkek", "42.8746", "74.5698"));
            order.setTo(location("Нарын", "kg:naryn", "41.4287", "75.9911"));
            order.setCategory("BOX");
            order.setDescription("Посылка");
            order.setWeightKg(new BigDecimal("2.000"));
            order.setDeliveryDate(java.time.LocalDate.now());
            order.setBudget(BigDecimal.valueOf(300));
            order.setStatus(ParcelOrderStatus.COMPLETED);
            order = parcelOrderRepository.saveAndFlush(order);

            ParcelOffer offer = new ParcelOffer();
            offer.setParcelOrder(order);
            offer.setVehicle(vehicle);
            offer.setPrice(BigDecimal.valueOf(300));
            offer.setPickupAt(OffsetDateTime.now().minusDays(1));
            offer.setStatus(ParcelOfferStatus.ACCEPTED);
            parcelOfferRepository.saveAndFlush(offer);

            return order.getId();
        }

        if (type == ReviewType.RIDE) {
            RideRequest request = new RideRequest();
            request.setPassenger(client);
            request.setFrom(location("Бишкек", "kg:bishkek", "42.8746", "74.5698"));
            request.setTo(location("Нарын", "kg:naryn", "41.4287", "75.9911"));
            request.setDepartureAt(OffsetDateTime.now().minusDays(1));
            request.setPassengers(1);
            request.setBaggage(false);
            request.setContactMethod(ContactMethod.CALL);
            request.setStatus(RideRequestStatus.COMPLETED);
            request = rideRequestRepository.saveAndFlush(request);

            RideOffer offer = new RideOffer();
            offer.setRideRequest(request);
            offer.setDriver(driver);
            offer.setPrice(BigDecimal.valueOf(300));
            offer.setStatus(RideOfferStatus.ACCEPTED);
            rideOfferRepository.saveAndFlush(offer);

            return request.getId();
        }

        throw new IllegalArgumentException("Unsupported review type: " + type);
    }
    private PassengerRequest passenger(User client, Trip trip) {
        PassengerRequest request = new PassengerRequest();
        request.setPassenger(client);
        request.setTrip(trip);
        request.setAgreedPrice(BigDecimal.valueOf(700));
        request.setStatus(PassengerRequestStatus.COMPLETED);
        return passengerRequestRepository.saveAndFlush(request);
    }

    private static ReviewCreateRequest rating(int value) {
        return new ReviewCreateRequest(BigDecimal.valueOf(value), "Поездка прошла хорошо");
    }

    private static <T> T as(User user, Supplier<T> action) {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user.getEmail(), null, List.of()));
        SecurityContextHolder.setContext(context);
        try {
            return action.get();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private static void expectCode(String code, Executable action) {
        ApiException exception = assertThrows(ApiException.class, action);
        assertEquals(code, exception.getCode());
    }

    private User createUser(String phone) {
        Role role = roleRepository.findByRoleName(RoleName.CLIENT).orElseThrow();
        User user = new User();
        user.setName("Offer Test");
        user.setEmail("offer-" + UUID.randomUUID() + "@example.com");
        user.setPassword("test-password-hash");
        user.setPhone(phone);
        user.addRole(role);
        return userRepository.saveAndFlush(user);
    }

    private Vehicle vehicle(User owner, VehicleType type) {
        Vehicle vehicle = new Vehicle();
        vehicle.setOwner(owner);
        vehicle.setType(type);
        vehicle.setBrand("Test");
        vehicle.setModel("Model");
        vehicle.setColor("White");
        vehicle.setLicensePlate("T" + UUID.randomUUID().toString().substring(0, 8));
        vehicle.setPassengerCapacity(type == VehicleType.CAR ? 4 : 2);
        if (type != VehicleType.CAR && type != VehicleType.MINIVAN) {
            vehicle.setLoadCapacityKg(new BigDecimal("1500.000"));
        }
        return vehicleRepository.saveAndFlush(vehicle);
    }

    private Trip trip(User driver, Vehicle vehicle, OffsetDateTime departureAt) {
        Trip trip = new Trip();
        trip.setDriver(driver);
        trip.setVehicle(vehicle);
        trip.setFrom(location("Бишкек", "kg:bishkek", "42.8746", "74.5698"));
        trip.setTo(location("Нарын", "kg:naryn", "41.4287", "75.9911"));
        trip.setDepartureAt(departureAt);
        trip.setOfferedSeats(3);
        trip.setPricePerPassenger(new BigDecimal("700.00"));
        trip.setAllowsParcels(true);
        trip.setStatus(TripStatus.PUBLISHED);
        return tripRepository.saveAndFlush(trip);
    }

    private CargoRequest cargo(User client, VehicleType vehicleType, BigDecimal budget) {
        CargoRequest cargo = new CargoRequest();
        cargo.setClient(client);
        cargo.setFrom(location("Асанбай, Бишкек", "kg:bishkek", "42.8195", "74.6230"));
        cargo.setTo(location("7 микрорайон, Бишкек", "kg:bishkek", "42.8390", "74.5800"));
        cargo.setDepartureAt(OffsetDateTime.now().plusDays(1));
        cargo.setCargoType("Мебель");
        cargo.setVehicleType(vehicleType);
        cargo.setWeightKg(new BigDecimal("300.000"));
        cargo.setDimensions("Диван 200 × 90 × 80 см");
        cargo.setBudget(budget);
        cargo.setStatus(CargoRequestStatus.OPEN);
        return cargoRequestRepository.saveAndFlush(cargo);
    }

    private static Location location(String label, String localityKey, String latitude, String longitude) {
        Location location = new Location();
        location.setLabel(label);
        location.setLocalityKey(localityKey);
        location.setLocalityName(label.contains(",") ? label.substring(label.lastIndexOf(',') + 2) : label);
        location.setLatitude(new BigDecimal(latitude));
        location.setLongitude(new BigDecimal(longitude));
        return location;
    }
}
