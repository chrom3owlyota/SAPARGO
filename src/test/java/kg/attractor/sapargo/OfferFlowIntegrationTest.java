package kg.attractor.sapargo;

import kg.attractor.sapargo.dto.CargoOfferCreateRequest;
import kg.attractor.sapargo.dto.CargoOfferResponse;
import kg.attractor.sapargo.dto.ParcelCreateRequest;
import kg.attractor.sapargo.dto.ParcelRequestResponse;
import kg.attractor.sapargo.dto.PriceRequest;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.Role;
import kg.attractor.sapargo.models.Trip;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.CargoOfferStatus;
import kg.attractor.sapargo.models.enums.CargoRequestStatus;
import kg.attractor.sapargo.models.enums.CargoRequestKind;
import kg.attractor.sapargo.models.enums.ParcelRequestStatus;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.models.enums.TripStatus;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.repository.CargoOfferRepository;
import kg.attractor.sapargo.repository.CargoRequestRepository;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.TripRepository;
import kg.attractor.sapargo.repository.UserRepository;
import kg.attractor.sapargo.repository.VehicleRepository;
import kg.attractor.sapargo.service.CargoOfferService;
import kg.attractor.sapargo.service.ParcelRequestService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class OfferFlowIntegrationTest {
    @Autowired private ParcelRequestService parcelRequestService;
    @Autowired private CargoOfferService cargoOfferService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private VehicleRepository vehicleRepository;
    @Autowired private TripRepository tripRepository;
    @Autowired private CargoRequestRepository cargoRequestRepository;
    @Autowired private CargoOfferRepository cargoOfferRepository;

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void offer1SenderAcceptsDriverPriceAndSeatsStayTheSame() {
        User driver = user("+996700000001");
        Vehicle car = vehicle(driver, VehicleType.CAR);
        Trip trip = trip(driver, car, OffsetDateTime.now().plusDays(1));
        User sender = user("+996700000002");

        ParcelRequestResponse created = as(sender, () ->
                parcelRequestService.create(trip.getId(), new ParcelCreateRequest("Коробка с одеждой, 3 кг")));
        assertEquals(ParcelRequestStatus.WAITING_PRICE, created.status());

        as(driver, () -> parcelRequestService.quote(created.id(), new PriceRequest(new BigDecimal("300"))));
        ParcelRequestResponse accepted = as(sender, () -> parcelRequestService.accept(created.id()));

        assertEquals(ParcelRequestStatus.CONFIRMED, accepted.status());
        assertEquals(new BigDecimal("300.00"), accepted.price());
        assertEquals(3, tripRepository.findById(trip.getId()).orElseThrow().getOfferedSeats());
        assertEquals(sender.getPhone(), as(driver, () -> parcelRequestService.getContacts(created.id())).client().phone());

        expectCode("invalid_state", () -> as(driver, () ->
                parcelRequestService.quote(created.id(), new PriceRequest(new BigDecimal("999")))));
        assertEquals(new BigDecimal("300.00"), as(sender, () -> parcelRequestService.findById(created.id())).price());
    }

    @Test
    void offer2RejectedPriceIsNotConfirmedForBothSides() {
        User driver = user("+996700000011");
        Trip trip = trip(driver, vehicle(driver, VehicleType.CAR), OffsetDateTime.now().plusDays(1));
        User sender = user("+996700000012");

        UUID parcelId = as(sender, () ->
                parcelRequestService.create(trip.getId(), new ParcelCreateRequest("Документы"))).id();
        as(driver, () -> parcelRequestService.quote(parcelId, new PriceRequest(new BigDecimal("500"))));
        as(sender, () -> parcelRequestService.reject(parcelId));

        assertEquals(ParcelRequestStatus.REJECTED, as(sender, () -> parcelRequestService.findById(parcelId)).status());
        assertEquals(ParcelRequestStatus.REJECTED, as(driver, () -> parcelRequestService.findById(parcelId)).status());
        expectCode("contacts_unavailable", () -> as(sender, () -> parcelRequestService.getContacts(parcelId)));
    }

    @Test
    void offer3AcceptedPriceIsKeptAboveClientBudget() {
        User client = user("+996700000021");
        CargoRequest cargo = cargo(client, VehicleType.PORTER, new BigDecimal("2000.00"));
        User driver = user("+996700000022");
        vehicle(driver, VehicleType.PORTER);

        UUID offerId = as(driver, () -> cargoOfferService.create(cargo.getId(),
                new CargoOfferCreateRequest(new BigDecimal("2300"), "Могу завтра утром"))).id();
        CargoOfferResponse accepted = as(client, () -> cargoOfferService.accept(offerId));

        assertEquals(CargoOfferStatus.ACCEPTED, accepted.status());
        assertEquals(new BigDecimal("2300.00"), accepted.price());
        CargoRequest saved = cargoRequestRepository.findById(cargo.getId()).orElseThrow();
        assertEquals(CargoRequestStatus.DRIVER_SELECTED, saved.getStatus());
        assertEquals(0, new BigDecimal("2000.00").compareTo(saved.getBudget()));
    }

    @Test
    void offer4OnlyOneOfTwoSimultaneousSelectionsWins() throws Exception {
        User client = user("+996700000031");
        CargoRequest cargo = cargo(client, VehicleType.GAZELLE, new BigDecimal("3000.00"));
        User firstDriver = user("+996700000032");
        User secondDriver = user("+996700000033");
        vehicle(firstDriver, VehicleType.GAZELLE);
        vehicle(secondDriver, VehicleType.GAZELLE);

        UUID firstOffer = as(firstDriver, () -> cargoOfferService.create(cargo.getId(),
                new CargoOfferCreateRequest(new BigDecimal("3000"), null))).id();
        UUID secondOffer = as(secondDriver, () -> cargoOfferService.create(cargo.getId(),
                new CargoOfferCreateRequest(new BigDecimal("2800"), null))).id();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<String> first = pool.submit(acceptAt(start, client, firstOffer));
            Future<String> second = pool.submit(acceptAt(start, client, secondOffer));
            start.countDown();

            List<String> results = new ArrayList<>(List.of(
                    first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS)));
            assertTrue(results.remove("accepted"), "one selection must succeed: " + results);
            assertEquals(List.of("driver_already_selected"), results);
        } finally {
            pool.shutdownNow();
        }

        List<CargoOfferStatus> statuses = List.of(
                cargoOfferRepository.findById(firstOffer).orElseThrow().getStatus(),
                cargoOfferRepository.findById(secondOffer).orElseThrow().getStatus());
        assertTrue(statuses.contains(CargoOfferStatus.ACCEPTED));
        assertTrue(statuses.contains(CargoOfferStatus.NOT_SELECTED));
    }

    @Test
    void offer5WithdrawnOfferCannotBeAccepted() {
        User client = user("+996700000041");
        CargoRequest cargo = cargo(client, VehicleType.TRUCK, new BigDecimal("10000.00"));
        User driver = user("+996700000042");
        vehicle(driver, VehicleType.TRUCK);

        UUID offerId = as(driver, () -> cargoOfferService.create(cargo.getId(),
                new CargoOfferCreateRequest(new BigDecimal("9000"), null))).id();
        as(driver, () -> cargoOfferService.withdraw(offerId));

        expectCode("invalid_state", () -> as(client, () -> cargoOfferService.accept(offerId)));
        assertEquals(CargoRequestStatus.OPEN, cargoRequestRepository.findById(cargo.getId()).orElseThrow().getStatus());
    }

    @Test
    void animalOfferRequiresSuitableVehicleAndIsRecheckedBeforeAcceptance() {
        User client = user("+996700000081");
        CargoRequest animals = cargo(client, VehicleType.TRUCK, new BigDecimal("8000.00"));
        animals.setRequestType(CargoRequestKind.ANIMALS);
        animals.setCargoType(null);
        animals.setWeightKg(null);
        animals.setDimensions(null);
        animals.setAnimalType("SHEEP");
        animals.setAnimalCount(12);
        cargoRequestRepository.saveAndFlush(animals);

        User driver = user("+996700000082");
        Vehicle vehicle = vehicle(driver, VehicleType.TRUCK);
        expectCode("vehicle_not_suitable_for_animals", () -> as(driver, () -> cargoOfferService.create(animals.getId(),
                new CargoOfferCreateRequest(new BigDecimal("7500"), null))));

        vehicle.setSupportsAnimalTransport(true);
        vehicleRepository.saveAndFlush(vehicle);
        UUID offerId = as(driver, () -> cargoOfferService.create(animals.getId(),
                new CargoOfferCreateRequest(new BigDecimal("7500"), null))).id();

        vehicle.setSupportsAnimalTransport(false);
        vehicleRepository.saveAndFlush(vehicle);
        expectCode("vehicle_not_suitable_for_animals", () -> as(client, () -> cargoOfferService.accept(offerId)));
        assertEquals(CargoOfferStatus.PENDING, cargoOfferRepository.findById(offerId).orElseThrow().getStatus());

        vehicle.setSupportsAnimalTransport(true);
        vehicleRepository.saveAndFlush(vehicle);
        assertEquals(CargoOfferStatus.ACCEPTED, as(client, () -> cargoOfferService.accept(offerId)).status());

        vehicle.setSupportsAnimalTransport(false);
        vehicleRepository.saveAndFlush(vehicle);
        assertEquals(CargoOfferStatus.ACCEPTED, as(client, () -> cargoOfferService.accept(offerId)).status());
        assertEquals(CargoRequestStatus.DRIVER_SELECTED,
                cargoRequestRepository.findById(animals.getId()).orElseThrow().getStatus());
    }

    @Test
    void offer6StrangersCannotChangePriceOrChooseDriver() {
        User driver = user("+996700000051");
        Trip trip = trip(driver, vehicle(driver, VehicleType.CAR), OffsetDateTime.now().plusDays(1));
        User sender = user("+996700000052");
        User stranger = user("+996700000053");
        UUID parcelId = as(sender, () ->
                parcelRequestService.create(trip.getId(), new ParcelCreateRequest("Сумка"))).id();
        as(driver, () -> parcelRequestService.quote(parcelId, new PriceRequest(new BigDecimal("200"))));

        expectCode("not_found", () -> as(stranger, () ->
                parcelRequestService.quote(parcelId, new PriceRequest(new BigDecimal("1")))));
        expectCode("forbidden", () -> as(sender, () ->
                parcelRequestService.quote(parcelId, new PriceRequest(new BigDecimal("1")))));
        expectCode("not_found", () -> as(stranger, () -> parcelRequestService.accept(parcelId)));
        assertEquals(new BigDecimal("200.00"), as(sender, () -> parcelRequestService.findById(parcelId)).price());

        User client = user("+996700000054");
        CargoRequest cargo = cargo(client, VehicleType.PORTER, new BigDecimal("1500.00"));
        User cargoDriver = user("+996700000055");
        vehicle(cargoDriver, VehicleType.PORTER);
        UUID offerId = as(cargoDriver, () -> cargoOfferService.create(cargo.getId(),
                new CargoOfferCreateRequest(new BigDecimal("1500"), null))).id();

        expectCode("not_found", () -> as(stranger, () -> cargoOfferService.accept(offerId)));
        expectCode("forbidden", () -> as(cargoDriver, () -> cargoOfferService.accept(offerId)));
        assertEquals(CargoOfferStatus.PENDING, cargoOfferRepository.findById(offerId).orElseThrow().getStatus());
    }

    @Test
    void ownPublicationAndWrongVehicleAreRejected() {
        User driver = user("+996700000061");
        Trip trip = trip(driver, vehicle(driver, VehicleType.PORTER), OffsetDateTime.now().plusDays(1));
        expectCode("self_request", () -> as(driver, () ->
                parcelRequestService.create(trip.getId(), new ParcelCreateRequest("Своя посылка"))));

        CargoRequest ownCargo = cargo(driver, VehicleType.PORTER, new BigDecimal("1000.00"));
        expectCode("self_request", () -> as(driver, () -> cargoOfferService.create(ownCargo.getId(),
                new CargoOfferCreateRequest(new BigDecimal("1000"), null))));

        User client = user("+996700000062");
        CargoRequest truckCargo = cargo(client, VehicleType.TRUCK, new BigDecimal("5000.00"));
        expectCode("vehicle_type_mismatch", () -> as(driver, () -> cargoOfferService.create(truckCargo.getId(),
                new CargoOfferCreateRequest(new BigDecimal("5000"), null))));

        User noPhone = user(null);
        expectCode("phone_required", () -> as(noPhone, () ->
                parcelRequestService.create(trip.getId(), new ParcelCreateRequest("Посылка"))));
    }

    @Test
    void expiredTripClosesWaitingParcelAndBlocksNewOnes() {
        User driver = user("+996700000071");
        Trip trip = trip(driver, vehicle(driver, VehicleType.CAR), OffsetDateTime.now().plusDays(1));
        User sender = user("+996700000072");
        UUID parcelId = as(sender, () ->
                parcelRequestService.create(trip.getId(), new ParcelCreateRequest("Пакет"))).id();

        Trip saved = tripRepository.findById(trip.getId()).orElseThrow();
        saved.setDepartureAt(OffsetDateTime.now().minusHours(1));
        tripRepository.saveAndFlush(saved);

        assertEquals(ParcelRequestStatus.CLOSED, as(sender, () -> parcelRequestService.findById(parcelId)).status());
        expectCode("publication_closed", () -> as(driver, () ->
                parcelRequestService.quote(parcelId, new PriceRequest(new BigDecimal("100")))));
        expectCode("publication_closed", () -> as(sender, () ->
                parcelRequestService.create(trip.getId(), new ParcelCreateRequest("Ещё пакет"))));
    }

    private Callable<String> acceptAt(CountDownLatch start, User client, UUID offerId) {
        return () -> {
            start.await();
            try {
                as(client, () -> cargoOfferService.accept(offerId));
                return "accepted";
            } catch (ApiException exception) {
                return exception.getCode();
            }
        };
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

    private User user(String phone) {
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
        owner.addRole(roleRepository.findByRoleName(RoleName.DRIVER).orElseThrow());
        userRepository.saveAndFlush(owner);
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