
package kg.attractor.sapargo;

import kg.attractor.sapargo.dto.LocationRequest;
import kg.attractor.sapargo.dto.RideOfferCreateRequest;
import kg.attractor.sapargo.dto.RideOfferResponse;
import kg.attractor.sapargo.dto.RideRequestCreateRequest;
import kg.attractor.sapargo.dto.RideRequestResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.RideOffer;
import kg.attractor.sapargo.models.RideRequest;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.ContactMethod;
import kg.attractor.sapargo.models.enums.RideOfferStatus;
import kg.attractor.sapargo.models.enums.RideRequestStatus;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.repository.RideOfferRepository;
import kg.attractor.sapargo.repository.RideRequestRepository;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.UserRepository;
import kg.attractor.sapargo.repository.VehicleRepository;
import kg.attractor.sapargo.service.RideOfferService;
import kg.attractor.sapargo.service.RideRequestService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import kg.attractor.sapargo.dto.MyScope;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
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

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class RideOfferIntegrationTest {

    @Autowired
    private RideOfferService rideOfferService;

    @Autowired
    private RideRequestService rideRequestService;

    @Autowired
    private RideOfferRepository rideOffers;

    @Autowired
    private RideRequestRepository rideRequests;

    @Autowired
    private UserRepository users;

    @Autowired
    private RoleRepository roles;

    @Autowired
    private VehicleRepository vehicles;

    @Autowired
    private JdbcTemplate jdbc;

    private final List<UUID> testUsers = new ArrayList<>();

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
        for (UUID id : testUsers) {
            jdbc.update("delete from ride_offers where driver_id = ?", id);
        }

        for (UUID id : testUsers) {
            jdbc.update("""
                    delete from ride_offers
                    where ride_request_id in (
                        select id from ride_requests where passenger_id = ?
                    )
                    """, id);
        }

        for (UUID id : testUsers) {
            jdbc.update("delete from ride_requests where passenger_id = ?", id);
        }

        for (UUID id : testUsers) {
            jdbc.update("delete from vehicles where owner_id = ?", id);
            jdbc.update("delete from user_roles where user_id = ?", id);
            jdbc.update("delete from balance_operations where driver_id = ?", id);
            jdbc.update("delete from driver_balances where driver_id = ?", id);
            jdbc.update("delete from users where id = ?", id);
        }

        testUsers.clear();
    }

    @Test
    void selectingOfferAcceptsOneAndRejectsOtherOffers() {
        User passenger = account("+996700100001");
        User firstDriver = account("+996700100002");
        User secondDriver = account("+996700100003");

        vehicle(firstDriver);
        vehicle(secondDriver);

        UUID requestId = createRequest(passenger);

        UUID firstOfferId = createOffer(firstDriver, requestId, "500.00");
        UUID secondOfferId = createOffer(secondDriver, requestId, "600.00");

        RideOfferResponse accepted = as(
                passenger,
                () -> rideOfferService.accept(firstOfferId)
        );

        assertEquals(RideOfferStatus.ACCEPTED, accepted.status());

        RideOffer firstOffer = rideOffers.findById(firstOfferId).orElseThrow();
        RideOffer secondOffer = rideOffers.findById(secondOfferId).orElseThrow();
        RideRequest request = rideRequests.findById(requestId).orElseThrow();

        assertEquals(RideOfferStatus.ACCEPTED, firstOffer.getStatus());
        assertEquals(RideOfferStatus.NOT_SELECTED, secondOffer.getStatus());
        assertEquals(RideRequestStatus.DRIVER_SELECTED, request.getStatus());

        as(passenger, () -> rideOfferService.accept(firstOfferId));

        assertEquals(
                RideRequestStatus.DRIVER_SELECTED,
                rideRequests.findById(requestId).orElseThrow().getStatus()
        );
    }

    @Test
    void onlyPassengerCanViewOffersForRideRequest() {
        User passenger = account("+996700100161");
        User driver = account("+996700100162");
        User outsider = account("+996700100163");
        vehicle(driver);

        UUID requestId = createRequest(passenger);
        createOffer(driver, requestId, "500.00");

        var offers = as(
                passenger,
                () -> rideOfferService.findByRideRequest(requestId, 0, 20)
        );

        assertEquals(1, offers.totalElements());

        ApiException error = assertThrows(
                ApiException.class,
                () -> as(
                        outsider,
                        () -> rideOfferService.findByRideRequest(requestId, 0, 20)
                )
        );

        assertEquals("forbidden", error.getCode());
    }

    @Test
    void contactsAreUnavailableBeforeSelectionAndForbiddenToOutsiders() {
        User passenger = account("+996700100011");
        User driver = account("+996700100012");
        User outsider = account("+996700100013");

        vehicle(driver);
        UUID requestId = createRequest(passenger);
        UUID offerId = createOffer(driver, requestId, "450.00");

        ApiException beforeSelection = assertThrows(
                ApiException.class,
                () -> as(passenger, () -> rideOfferService.getContacts(requestId))
        );
        assertEquals("contacts_unavailable", beforeSelection.getCode());

        as(passenger, () -> rideOfferService.accept(offerId));

        ApiException outsiderError = assertThrows(
                ApiException.class,
                () -> as(outsider, () -> rideOfferService.getContacts(requestId))
        );
        assertEquals("forbidden", outsiderError.getCode());

        assertDoesNotThrow(
                () -> as(driver, () -> rideOfferService.getContacts(requestId))
        );
        assertDoesNotThrow(
                () -> as(passenger, () -> rideOfferService.getContacts(requestId))
        );

        Departures.ride(jdbc, requestId);
        as(driver, () -> rideRequestService.complete(requestId));
        assertDoesNotThrow(
                () -> as(driver, () -> rideOfferService.getContacts(requestId))
        );
        assertDoesNotThrow(
                () -> as(passenger, () -> rideOfferService.getContacts(requestId))
        );
    }

    @Test
    void expiredRideOfferMovesFromActiveToHistory() {
        User passenger = account("+996700100181");
        User driver = account("+996700100182");
        vehicle(driver);

        UUID requestId = createRequest(passenger);
        UUID offerId = createOffer(driver, requestId, "500.00");

        RideRequest request = rideRequests.findById(requestId).orElseThrow();
        request.setDepartureAt(OffsetDateTime.now(ZoneOffset.ofHours(6)).minusHours(1));
        rideRequests.saveAndFlush(request);

        var active = as(
                driver,
                () -> rideOfferService.findMine(MyScope.ACTIVE, 0, 20)
        );

        var history = as(
                driver,
                () -> rideOfferService.findMine(MyScope.HISTORY, 0, 20)
        );

        assertTrue(
                active.items().stream().noneMatch(offer -> offer.id().equals(offerId)),
                "Предложение с прошедшим временем отправления не должно быть активным"
        );

        assertTrue(
                history.items().stream().anyMatch(offer -> offer.id().equals(offerId)),
                "Предложение с прошедшим временем отправления должно отображаться в истории"
        );
    }

    @Test
    void driverCannotMakeDuplicateActiveOffer() {
        User passenger = account("+996700100021");
        User driver = account("+996700100022");

        vehicle(driver);
        UUID requestId = createRequest(passenger);

        createOffer(driver, requestId, "500.00");

        ApiException error = assertThrows(
                ApiException.class,
                () -> createOffer(driver, requestId, "550.00")
        );

        assertEquals("duplicate_offer", error.getCode());
    }

    @Test
    void driverMustHavePhoneToCreateOffer() {
        User passenger = account("+996700100029");
        User driverWithoutPhone = account(null);
        vehicle(driverWithoutPhone);
        UUID requestId = createRequest(passenger);

        ApiException error = assertThrows(
                ApiException.class,
                () -> createOffer(driverWithoutPhone, requestId, "500.00")
        );

        assertEquals("phone_required", error.getCode());
        assertEquals(0, rideOffers.findByRideRequestId(
                requestId,
                org.springframework.data.domain.PageRequest.of(0, 20)
        ).getTotalElements());
    }

    @Test
    void driverMustHaveVehicleToCreateOffer() {
        User passenger = account("+996700100039");
        User driverWithoutVehicle = account("+996700100038");
        UUID requestId = createRequest(passenger);

        ApiException error = assertThrows(
                ApiException.class,
                () -> createOffer(driverWithoutVehicle, requestId, "500.00")
        );

        assertEquals("vehicle_required", error.getCode());
        assertEquals(0, rideOffers.findByRideRequestId(
                requestId,
                org.springframework.data.domain.PageRequest.of(0, 20)
        ).getTotalElements());
    }

    @Test
    void newOffersAreRejectedAfterPassengerSelectsDriver() {
        User passenger = account("+996700100049");
        User selectedDriver = account("+996700100048");
        User otherDriver = account("+996700100047");
        vehicle(selectedDriver);
        vehicle(otherDriver);

        UUID requestId = createRequest(passenger);
        UUID selectedOfferId = createOffer(selectedDriver, requestId, "500.00");
        as(passenger, () -> rideOfferService.accept(selectedOfferId));

        ApiException error = assertThrows(
                ApiException.class,
                () -> createOffer(otherDriver, requestId, "600.00")
        );

        assertEquals("publication_closed", error.getCode());
        assertEquals(1, rideOffers.findByRideRequestId(
                requestId,
                org.springframework.data.domain.PageRequest.of(0, 20)
        ).getTotalElements());
    }



    @Test
    void selectedDriverCancellingReturnsActualRideToSearch() {
        User passenger = account("+996700100061");
        User driver = account("+996700100062");
        vehicle(driver);

        UUID requestId = createRequest(passenger);
        UUID offerId = createOffer(driver, requestId, "500.00");
        as(passenger, () -> rideOfferService.accept(offerId));

        assertEquals(
                RideOfferStatus.ACCEPTED,
                rideOffers.findById(offerId).orElseThrow().getStatus()
        );

        as(driver, () -> rideRequestService.cancel(requestId));

        RideRequest request = rideRequests.findById(requestId).orElseThrow();
        RideOffer offer = rideOffers.findById(offerId).orElseThrow();

        assertEquals(RideRequestStatus.OPEN, request.getStatus());
        assertEquals(RideOfferStatus.CANCELLED, offer.getStatus());
        assertTrue(as(passenger, () -> rideRequestService.findById(requestId)).active());
        assertEquals("returned_to_search", jdbc.queryForObject(
                "select reason_code from notifications where recipient_id = ? and type = 'ORDER_CANCELLED'",
                String.class, passenger.getId()));
    }


    @Test
    void passengerCancellingRideCancelsAcceptedOffer() {
        User passenger = account("+996700100071");
        User driver = account("+996700100072");
        vehicle(driver);

        UUID requestId = createRequest(passenger);
        UUID offerId = createOffer(driver, requestId, "500.00");

        as(passenger, () -> rideOfferService.accept(offerId));

        as(passenger, () -> rideRequestService.cancel(requestId));

        RideRequest request = rideRequests.findById(requestId).orElseThrow();
        RideOffer offer = rideOffers.findById(offerId).orElseThrow();

        assertEquals(RideRequestStatus.CANCELLED, request.getStatus());
        assertEquals(RideOfferStatus.CANCELLED, offer.getStatus());
    }


    @Test
    void repeatedSelectedDriverCancellationIsIdempotentAndOtherDriversRemainForbidden() {
        User passenger = account("+996700100113");
        User selectedDriver = account("+996700100114");
        User otherDriver = account("+996700100115");
        vehicle(selectedDriver);
        vehicle(otherDriver);

        UUID requestId = createRequest(passenger);
        UUID selectedOfferId = createOffer(selectedDriver, requestId, "500.00");
        UUID otherOfferId = createOffer(otherDriver, requestId, "600.00");
        as(passenger, () -> rideOfferService.accept(selectedOfferId));
        as(selectedDriver, () -> rideRequestService.cancel(requestId));

        RideRequest requestBefore = rideRequests.findById(requestId).orElseThrow();
        RideOffer selectedOfferBefore = rideOffers.findById(selectedOfferId).orElseThrow();
        var requestUpdatedAt = requestBefore.getUpdatedAt();
        var offerUpdatedAt = selectedOfferBefore.getUpdatedAt();

        RideRequestResponse repeated = as(
                selectedDriver,
                () -> rideRequestService.cancel(requestId)
        );

        assertEquals(RideRequestStatus.OPEN, repeated.status());
        assertEquals(requestUpdatedAt,
                rideRequests.findById(requestId).orElseThrow().getUpdatedAt());
        assertEquals(RideOfferStatus.CANCELLED,
                rideOffers.findById(selectedOfferId).orElseThrow().getStatus());
        assertEquals(offerUpdatedAt,
                rideOffers.findById(selectedOfferId).orElseThrow().getUpdatedAt());
        assertEquals(RideOfferStatus.NOT_SELECTED,
                rideOffers.findById(otherOfferId).orElseThrow().getStatus());

        ApiException error = assertThrows(
                ApiException.class,
                () -> as(otherDriver, () -> rideRequestService.cancel(requestId))
        );
        assertEquals("forbidden", error.getCode());
    }

    @Test
    void cancellingOpenRequestClosesPendingOffersAsNotSelected() {
        User passenger = account("+996700100116");
        User firstDriver = account("+996700100117");
        User secondDriver = account("+996700100118");
        vehicle(firstDriver);
        vehicle(secondDriver);

        UUID requestId = createRequest(passenger);
        UUID firstOfferId = createOffer(firstDriver, requestId, "500.00");
        UUID secondOfferId = createOffer(secondDriver, requestId, "600.00");

        as(passenger, () -> rideRequestService.cancel(requestId));

        assertEquals(RideRequestStatus.CANCELLED,
                rideRequests.findById(requestId).orElseThrow().getStatus());
        assertEquals(RideOfferStatus.NOT_SELECTED,
                rideOffers.findById(firstOfferId).orElseThrow().getStatus());
        assertEquals(RideOfferStatus.NOT_SELECTED,
                rideOffers.findById(secondOfferId).orElseThrow().getStatus());
    }

    @Test
    void repeatedPassengerCancellationDoesNotChangeRideOrAcceptedOffer() {
        User passenger = account("+996700100111");
        User driver = account("+996700100112");
        vehicle(driver);

        UUID requestId = createRequest(passenger);
        UUID offerId = createOffer(driver, requestId, "500.00");
        as(passenger, () -> rideOfferService.accept(offerId));

        as(passenger, () -> rideRequestService.cancel(requestId));

        var requestBefore = rideRequests.findById(requestId).orElseThrow();
        var offerBefore = rideOffers.findById(offerId).orElseThrow();

        var requestUpdatedAt = requestBefore.getUpdatedAt();
        var offerUpdatedAt = offerBefore.getUpdatedAt();

        as(passenger, () -> rideRequestService.cancel(requestId));

        var requestAfter = rideRequests.findById(requestId).orElseThrow();
        var offerAfter = rideOffers.findById(offerId).orElseThrow();

        assertEquals(RideRequestStatus.CANCELLED, requestAfter.getStatus());
        assertEquals(RideOfferStatus.CANCELLED, offerAfter.getStatus());
        assertEquals(requestUpdatedAt, requestAfter.getUpdatedAt());
        assertEquals(offerUpdatedAt, offerAfter.getUpdatedAt());
    }




    @Test
    void passengerCannotOfferOnOwnRequest() {
        User passenger = account("+996700100031");
        UUID requestId = createRequest(passenger);

        ApiException error = assertThrows(
                ApiException.class,
                () -> createOffer(passenger, requestId, "500.00")
        );

        assertEquals("self_request", error.getCode());
    }

    @Test
    void simultaneousSelectionAllowsOnlyOneDriver() throws Exception {
        User passenger = account("+996700100041");
        User firstDriver = account("+996700100042");
        User secondDriver = account("+996700100043");

        vehicle(firstDriver);
        vehicle(secondDriver);

        UUID requestId = createRequest(passenger);
        UUID firstOfferId = createOffer(firstDriver, requestId, "500.00");
        UUID secondOfferId = createOffer(secondDriver, requestId, "600.00");

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<String> first = executor.submit(
                    acceptAt(start, passenger, firstOfferId)
            );
            Future<String> second = executor.submit(
                    acceptAt(start, passenger, secondOfferId)
            );

            start.countDown();

            List<String> results = List.of(
                    first.get(15, TimeUnit.SECONDS),
                    second.get(15, TimeUnit.SECONDS)
            );

            assertEquals(
                    1,
                    results.stream().filter("accepted"::equals).count(),
                    "Ровно одно предложение должно быть принято"
            );

            assertEquals(
                    1,
                    results.stream()
                            .filter("driver_already_selected"::equals)
                            .count(),
                    "Второй выбор должен завершиться конфликтом"
            );

            RideRequest request = rideRequests.findById(requestId).orElseThrow();
            assertEquals(RideRequestStatus.DRIVER_SELECTED, request.getStatus());

            long acceptedCount = rideOffers.findByRideRequestId(
                            requestId,
                            org.springframework.data.domain.PageRequest.of(0, 100)
                    ).getContent()
                    .stream()
                    .filter(offer -> offer.getStatus() == RideOfferStatus.ACCEPTED)
                    .count();

            assertEquals(1, acceptedCount);
        } finally {
            executor.shutdownNow();
        }
    }

    @Autowired private kg.attractor.sapargo.service.VehicleService vehicleService;
    @Autowired private kg.attractor.sapargo.service.TransportStatisticsService statistics;

    @Test
    void insufficientCapacityIsRejectedWhenOfferingAndWhenAccepting() {
        User passenger = account("+996700100001");
        User driver = account("+996700100002");
        vehicle(driver);
        UUID requestId = createRequest(passenger);
        jdbc.update("update vehicles set passenger_capacity = 1 where owner_id = ?", driver.getId());
        assertEquals("vehicle_capacity_insufficient", assertThrows(ApiException.class,
                () -> createOffer(driver, requestId, "500.00")).getCode());
        jdbc.update("update vehicles set passenger_capacity = 2 where owner_id = ?", driver.getId());
        UUID offerId = createOffer(driver, requestId, "500.00");
        jdbc.update("update vehicles set passenger_capacity = 1 where owner_id = ?", driver.getId());
        assertEquals("vehicle_capacity_insufficient", assertThrows(ApiException.class,
                () -> as(passenger, () -> rideOfferService.accept(offerId))).getCode());
        assertEquals(RideRequestStatus.OPEN, rideRequests.findById(requestId).orElseThrow().getStatus());
    }

    @Test
    void agreedVehicleCannotChangeAndHistoryKeepsItsOriginalDetails() {
        User passenger = account("+996700100001");
        User driver = account("+996700100002");
        vehicle(driver);
        UUID requestId = createRequest(passenger);
        UUID offerId = createOffer(driver, requestId, "500.00");
        as(passenger, () -> rideOfferService.accept(offerId));
        Vehicle car = vehicles.findByOwner_Id(driver.getId()).orElseThrow();
        var change = new kg.attractor.sapargo.dto.VehicleRequest(VehicleType.CAR, "Changed", car.getModel(),
                car.getLicensePlate(), car.getColor(), 1, null, null, false);
        assertEquals("vehicle_in_use", assertThrows(ApiException.class,
                () -> vehicleService.update(driver, change)).getCode());
        Departures.ride(jdbc, requestId);
        as(driver, () -> rideRequestService.complete(requestId));
        vehicleService.update(driver, change);
        RideOfferResponse history = as(passenger, () -> rideOfferService.findById(offerId));
        assertEquals("Test", history.vehicle().brand());
        assertEquals(4, history.vehicle().passengerCapacity());
        assertEquals(1, statistics.completedBy(driver.getId()));
        assertEquals(1, statistics.completedBy(passenger.getId()));
    }

    @Test
    void staleAccountCannotOverwriteANewPasswordOrSessionVersion() {
        User stale = account("+996700100001");
        User current = users.findById(stale.getId()).orElseThrow();
        current.setPassword("new-password-hash");
        current.setSessionVersion(current.getSessionVersion() + 1);
        users.saveAndFlush(current);
        stale.setName("Old profile edit");
        assertThrows(org.springframework.dao.OptimisticLockingFailureException.class,
                () -> users.saveAndFlush(stale));
        User saved = users.findById(stale.getId()).orElseThrow();
        assertEquals("new-password-hash", saved.getPassword());
        assertEquals(1, saved.getSessionVersion());
    }

    @Autowired private kg.attractor.sapargo.service.impl.MyActivityService activity;

    @Test
    void activityPagesArePrivateAndKeepAcceptedRideInHistory() {
        User passenger = account("+996700100001");
        User driver = account("+996700100002");
        User outsider = account("+996700100003");
        vehicle(driver);
        UUID requestId = createRequest(passenger);
        UUID offerId = createOffer(driver, requestId, "500.00");
        createRequest(passenger);
        createRequest(passenger);
        var first = as(passenger, () -> activity.find("client", "active", "publications", 0, 2));
        var second = as(passenger, () -> activity.find("client", "active", "publications", 1, 2));
        assertEquals(3, first.totalElements());
        assertEquals(2, first.items().size());
        assertEquals(1, second.items().size());
        assertTrue(first.items().stream().noneMatch(row -> row.id().equals(second.items().get(0).id())));
        assertEquals("attention", first.items().get(0).group());
        assertEquals(requestId, first.items().get(0).targetId());
        assertEquals(1, as(passenger, () -> activity.find("client", "active", "orders", 0, 20)).totalElements());
        assertEquals(0, as(outsider, () -> activity.find("client", "active", "publications", 0, 20)).totalElements());
        assertEquals(1, as(driver, () -> activity.find("driver", "active", "orders", 0, 20)).totalElements());
        as(passenger, () -> rideOfferService.accept(offerId));
        var agreed = as(passenger, () -> activity.find("client", "active", "orders", 0, 20)).items().get(0);
        assertEquals("agreed", agreed.group());
        assertEquals(driver.getId(), agreed.person().id());
        assertEquals("Test", agreed.vehicle().brand());
        Departures.ride(jdbc, requestId);
        as(driver, () -> rideRequestService.complete(requestId));
        var history = as(driver, () -> activity.find("driver", "history", "orders", 0, 20)).items().get(0);
        assertEquals("COMPLETED", history.status());
        assertEquals("ride", history.review().type());
        assertEquals(passenger.getId(), history.review().recipient().id());
        assertEquals(0, as(driver, () -> activity.find("driver", "active", "orders", 0, 20)).totalElements());
    }

    private Callable<String> acceptAt(
            CountDownLatch start,
            User passenger,
            UUID offerId
    ) {
        return () -> {
            start.await();

            try {
                as(passenger, () -> rideOfferService.accept(offerId));
                return "accepted";
            } catch (ApiException ex) {
                return ex.getCode();
            }
        };
    }

    @Test
    void onlySelectedDriverCanReadPublishedTelegramAfterAcceptance() {
        User passenger = account("+996700100061");
        User driver = account("+996700100062");
        User other = account("+996700100063");
        vehicle(driver);
        UUID id = createRequest(passenger, ContactMethod.TELEGRAM, "@parcel_owner");
        UUID offer = createOffer(driver, id, "500.00");
        assertThrows(ApiException.class, () -> as(driver, () -> rideOfferService.getContacts(id)));
        as(passenger, () -> rideOfferService.accept(offer));
        assertEquals("@parcel_owner", as(driver, () -> rideOfferService.getContacts(id)).client().telegramContact());
        assertNull(as(passenger, () -> rideOfferService.getContacts(id)).driver().telegramContact());
        assertThrows(ApiException.class, () -> as(other, () -> rideOfferService.getContacts(id)));
        assertThrows(ApiException.class, () -> as(passenger, () -> rideRequestService.updateTelegramContact(id, "@post_edit")));
    }

    private UUID createRequest(User passenger) {
        return createRequest(passenger, ContactMethod.WHATSAPP, null);
    }

    private UUID createRequest(User passenger, ContactMethod method, String telegram) {
        RideRequestCreateRequest request = new RideRequestCreateRequest(
                new LocationRequest(
                        "Бишкек",
                        new BigDecimal("42.8700"),
                        new BigDecimal("74.5900"),
                        "bishkek-" + UUID.randomUUID(),
                        "Бишкек"
                ),
                new LocationRequest(
                        "Нарын",
                        new BigDecimal("41.4287"),
                        new BigDecimal("75.9911"),
                        "naryn-" + UUID.randomUUID(),
                        "Нарын"
                ),
                OffsetDateTime.now(ZoneOffset.ofHours(6))
                        .plusDays(2)
                        .withNano(0),
                2,
                true,
                new BigDecimal("700.00"),
                "Интеграционный тест",
                method, telegram
        );

        RideRequestResponse response = as(
                passenger,
                () -> rideRequestService.create(request)
        );

        return response.id();
    }

    private UUID createOffer(User driver, UUID requestId, String price) {
        RideOfferResponse response = as(
                driver,
                () -> rideOfferService.create(
                        requestId,
                        new RideOfferCreateRequest(
                                new BigDecimal(price),
                                "Тестовое предложение"
                        )
                )
        );

        return response.id();
    }

    private void vehicle(User owner) {
        owner.addRole(roles.findByRoleName(RoleName.DRIVER).orElseThrow());
        users.saveAndFlush(owner);
        Vehicle vehicle = new Vehicle();
        vehicle.setOwner(owner);
        vehicle.setType(VehicleType.CAR);
        vehicle.setBrand("Test");
        vehicle.setModel("Model");
        vehicle.setColor("White");
        vehicle.setLicensePlate("T" + UUID.randomUUID()
                .toString().replace("-", "").substring(0, 8));
        vehicle.setPassengerCapacity(4);

        vehicles.saveAndFlush(vehicle);
    }

    private User account(String phone) {
        User user = new User();
        user.setName("Ride offer test");
        user.setEmail("ride-offer-" + UUID.randomUUID() + "@example.com");
        user.setPassword("unused-test-hash");
        user.setPhone(phone);
        user.addRole(roles.findByRoleName(RoleName.CLIENT).orElseThrow());

        user = users.saveAndFlush(user);
        testUsers.add(user.getId());

        return user;
    }

    private <T> T as(User user, Supplier<T> action) {
        SecurityContext previous = SecurityContextHolder.getContext();
        SecurityContext context = SecurityContextHolder.createEmptyContext();

        context.setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                        user.getEmail(),
                        null,
                        List.of()
                )
        );

        SecurityContextHolder.setContext(context);

        try {
            return action.get();
        } finally {
            SecurityContextHolder.setContext(previous);
        }
    }



    @Test
    void driverCanWithdrawPendingOffer() {
        User passenger = account("+996700100121");
        User driver = account("+996700100122");
        vehicle(driver);

        UUID requestId = createRequest(passenger);
        UUID offerId = createOffer(driver, requestId, "500.00");

        RideOfferResponse withdrawn = as(
                driver,
                () -> rideOfferService.withdraw(offerId)
        );

        assertEquals(RideOfferStatus.WITHDRAWN, withdrawn.status());
        assertEquals(
                RideOfferStatus.WITHDRAWN,
                rideOffers.findById(offerId).orElseThrow().getStatus()
        );
    }

    @Test
    void repeatedWithdrawalDoesNotChangeOfferStatus() {
        User passenger = account("+996700100131");
        User driver = account("+996700100132");
        vehicle(driver);

        UUID requestId = createRequest(passenger);
        UUID offerId = createOffer(driver, requestId, "500.00");

        as(driver, () -> rideOfferService.withdraw(offerId));
        var offerBefore = rideOffers.findById(offerId).orElseThrow();
        var updatedAtBefore = offerBefore.getUpdatedAt();

        RideOfferResponse repeated = as(
                driver,
                () -> rideOfferService.withdraw(offerId)
        );

        var offerAfter = rideOffers.findById(offerId).orElseThrow();

        assertEquals(RideOfferStatus.WITHDRAWN, repeated.status());
        assertEquals(RideOfferStatus.WITHDRAWN, offerAfter.getStatus());
        assertEquals(updatedAtBefore, offerAfter.getUpdatedAt());
    }

    @Test
    void driverCannotWithdrawAnotherDriversOffer() {
        User passenger = account("+996700100141");
        User driver = account("+996700100142");
        User outsiderDriver = account("+996700100143");
        vehicle(driver);
        vehicle(outsiderDriver);

        UUID requestId = createRequest(passenger);
        UUID offerId = createOffer(driver, requestId, "500.00");

        ApiException error = assertThrows(
                ApiException.class,
                () -> as(
                        outsiderDriver,
                        () -> rideOfferService.withdraw(offerId)
                )
        );

        assertEquals("forbidden", error.getCode());
        assertEquals(
                RideOfferStatus.PENDING,
                rideOffers.findById(offerId).orElseThrow().getStatus()
        );
    }

    @Test
    void acceptedOfferCannotBeWithdrawn() {
        User passenger = account("+996700100151");
        User driver = account("+996700100152");
        vehicle(driver);

        UUID requestId = createRequest(passenger);
        UUID offerId = createOffer(driver, requestId, "500.00");
        as(passenger, () -> rideOfferService.accept(offerId));

        ApiException error = assertThrows(
                ApiException.class,
                () -> as(driver, () -> rideOfferService.withdraw(offerId))
        );

        assertEquals("invalid_state", error.getCode());
        assertEquals(
                RideOfferStatus.ACCEPTED,
                rideOffers.findById(offerId).orElseThrow().getStatus()
        );
    }

    @Test
    void selectedDriverCanCompleteRideAndRepeatedCompletionIsIdempotent() {
        User passenger = account("+996700100081");
        User driver = account("+996700100082");
        vehicle(driver);

        UUID requestId = createRequest(passenger);
        UUID offerId = createOffer(driver, requestId, "500.00");
        as(passenger, () -> rideOfferService.accept(offerId));
        Departures.ride(jdbc, requestId);

        RideRequestResponse completed = as(
                driver,
                () -> rideRequestService.complete(requestId)
        );

        assertEquals(RideRequestStatus.COMPLETED, completed.status());
        assertEquals(
                RideRequestStatus.COMPLETED,
                rideRequests.findById(requestId).orElseThrow().getStatus()
        );

        RideRequestResponse repeated = as(
                driver,
                () -> rideRequestService.complete(requestId)
        );

        assertEquals(RideRequestStatus.COMPLETED, repeated.status());
        assertEquals(
                RideRequestStatus.COMPLETED,
                rideRequests.findById(requestId).orElseThrow().getStatus()
        );
    }

    @Test
    void outsiderCannotCompleteRide() {
        User passenger = account("+996700100091");
        User driver = account("+996700100092");
        User outsider = account("+996700100093");
        vehicle(driver);

        UUID requestId = createRequest(passenger);
        UUID offerId = createOffer(driver, requestId, "500.00");
        as(passenger, () -> rideOfferService.accept(offerId));

        ApiException error = assertThrows(
                ApiException.class,
                () -> as(outsider, () -> rideRequestService.complete(requestId))
        );

        assertEquals("forbidden", error.getCode());
        assertEquals(
                RideRequestStatus.DRIVER_SELECTED,
                rideRequests.findById(requestId).orElseThrow().getStatus()
        );
    }

    @Test
    void passengerCannotCompleteRide() {
        User passenger = account("+996700100101");
        User driver = account("+996700100102");
        vehicle(driver);

        UUID requestId = createRequest(passenger);
        UUID offerId = createOffer(driver, requestId, "500.00");
        as(passenger, () -> rideOfferService.accept(offerId));

        ApiException error = assertThrows(
                ApiException.class,
                () -> as(passenger, () -> rideRequestService.complete(requestId))
        );

        assertEquals("forbidden", error.getCode());
        assertEquals(
                RideRequestStatus.DRIVER_SELECTED,
                rideRequests.findById(requestId).orElseThrow().getStatus()
        );
    }
}
