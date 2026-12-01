package kg.attractor.sapargo;

import kg.attractor.sapargo.models.enums.ContactMethod;
import kg.attractor.sapargo.dto.LocationRequest;
import kg.attractor.sapargo.dto.ParcelOfferCreateRequest;
import kg.attractor.sapargo.dto.ParcelOrderCreateRequest;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.BodyType;
import kg.attractor.sapargo.models.enums.ParcelOfferStatus;
import kg.attractor.sapargo.models.enums.ParcelOrderStatus;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.UserRepository;
import kg.attractor.sapargo.repository.VehicleRepository;
import kg.attractor.sapargo.service.ParcelOfferService;
import kg.attractor.sapargo.service.ParcelOrderService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class ParcelOfferIntegrationTest {
    @Autowired kg.attractor.sapargo.service.VehicleService vehicleService;
    @Autowired kg.attractor.sapargo.service.TransportStatisticsService statistics;
    @Autowired kg.attractor.sapargo.service.impl.MyActivityService activity;
    @Autowired ParcelOfferService offers;
    @Autowired ParcelOrderService orders;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired VehicleRepository vehicles;
    @Autowired JdbcTemplate jdbc;

    private final List<UUID> testUsers = new ArrayList<>();
    private final List<UUID> testOrderIds = new ArrayList<>();

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
        for (UUID id : testUsers) {
            jdbc.update("delete from parcel_offers where parcel_order_id in (select id from parcel_orders where sender_id = ?) or vehicle_id in (select id from vehicles where owner_id = ?)", id, id);
            jdbc.update("delete from parcel_orders where sender_id = ?", id);
            jdbc.update("delete from vehicles where owner_id = ?", id);
            jdbc.update("delete from user_roles where user_id = ?", id);
            jdbc.update("delete from balance_operations where driver_id = ?", id);
            jdbc.update("delete from driver_balances where driver_id = ?", id);
            jdbc.update("delete from users where id = ?", id);
        }
        for (UUID id : testOrderIds) {
            jdbc.update("delete from parcel_offers where parcel_order_id = ?", id);
            jdbc.update("delete from parcel_orders where id = ?", id);
        }
    }

    @Test
    void createsPrivateOfferAndRejectsSelfDuplicateAndClosedOrders() {
        User sender = createUser("+996700100001");
        User driver = createDriver("+996700100002");
        var order = createOrder(sender, today().plusDays(1));
        var offer = as(driver, () -> offers.create(order.id(), offerRequest(250)));

        assertEquals(order.id(), offer.parcelOrderId());
        assertEquals(driver.getId(), offer.driver().id());
        assertEquals(ParcelOfferStatus.PENDING, offer.status());
        assertEquals(new BigDecimal("250.00"), offer.price());
        assertNotNull(offer.pickupAt());
        assertEquals(1, as(sender, () -> offers.findByParcelOrder(order.id(), 0, 20)).totalElements());
        assertEquals(1, as(driver, () -> offers.findMine(null, 0, 20)).totalElements());
        expectCode("self_request", () -> as(sender, () -> offers.create(order.id(), offerRequest(100))));
        expectCode("duplicate_offer", () -> as(driver, () -> offers.create(order.id(), offerRequest(300))));

        User stranger = createUser("+996700100003");
        expectCode("forbidden", () -> as(stranger, () -> offers.findByParcelOrder(order.id(), 0, 20)));
        assertThrows(ApiException.class, () -> as(stranger, () -> offers.findById(offer.id())));

        as(sender, () -> orders.cancel(order.id()));
        expectCode("publication_closed", () -> as(createDriver("+996700100004"),
                () -> offers.create(order.id(), offerRequest(300))));
    }

    @Test
    void rejectsOffersWithoutPhoneOrVehicleAndForExpiredOrCompletedOrders() {
        User sender = createUser("+996700140001");
        User noVehicleDriver = createUser("+996700140002");
        var orderWithoutVehicle = createOrder(sender, today().plusDays(1));
        expectCode("vehicle_required", () -> as(noVehicleDriver,
                () -> offers.create(orderWithoutVehicle.id(), offerRequest(700))));

        User noPhoneDriver = createDriver("+996700140003");
        jdbc.update("update users set phone = null where id = ?", noPhoneDriver.getId());
        expectCode("phone_required", () -> as(noPhoneDriver,
                () -> offers.create(orderWithoutVehicle.id(), offerRequest(700))));

        User driver = createDriver("+996700140004");
        var expiredOrder = createOrder(sender, today().plusDays(1));
        jdbc.update("update parcel_orders set delivery_date = ? where id = ?", today().minusDays(1), expiredOrder.id());
        expectCode("publication_closed", () -> as(driver,
                () -> offers.create(expiredOrder.id(), offerRequest(700))));

        var activeOrder = createOrder(sender, today().plusDays(1));
        var selected = as(driver, () -> offers.create(activeOrder.id(), offerRequest(700)));
        as(sender, () -> offers.accept(selected.id()));
        Departures.parcelOrder(jdbc, activeOrder.id());
        as(driver, () -> offers.complete(activeOrder.id()));
        expectCode("publication_closed", () -> as(createDriver("+996700140005"),
                () -> offers.create(activeOrder.id(), offerRequest(750))));
    }

    @Test
    void selectionClosesOtherOffersAndReleasesContactsOnlyToParticipants() {
        User sender = createUser("+996700110001");
        User driver1 = createDriver("+996700110002");
        User driver2 = createDriver("+996700110003");
        var order = createOrder(sender, today().plusDays(1));
        var first = as(driver1, () -> offers.create(order.id(), offerRequest(400)));
        var second = as(driver2, () -> offers.create(order.id(), offerRequest(450)));
        expectCode("contacts_unavailable", () -> as(sender, () -> offers.getContacts(first.id())));
        expectCode("contacts_unavailable", () -> as(driver1, () -> offers.getContacts(first.id())));
        expectCode("forbidden", () -> as(driver1, () -> offers.accept(first.id())));

        var chosen = as(sender, () -> offers.accept(first.id()));
        assertEquals(ParcelOfferStatus.ACCEPTED, chosen.status());
        assertEquals(ParcelOfferStatus.NOT_SELECTED,
                as(driver2, () -> offers.findById(second.id())).status());
        assertEquals(ParcelOrderStatus.DRIVER_SELECTED, orders.findById(order.id()).status());

        assertEquals("+996700110001", as(sender, () -> offers.getContacts(first.id())).client().phone());
        assertEquals(ContactMethod.CALL, as(driver1, () -> offers.getContacts(first.id())).client().contactMethod());
        assertEquals("+996700110002", as(driver1, () -> offers.getContacts(first.id())).driver().phone());
        User stranger = createUser("+996700110004");
        expectCode("not_found", () -> as(stranger, () -> offers.getContacts(first.id())));
        expectCode("contacts_unavailable", () -> as(driver2, () -> offers.getContacts(second.id())));

        Vehicle car = vehicles.findByOwner_Id(driver1.getId()).orElseThrow();
        var change = new kg.attractor.sapargo.dto.VehicleRequest(car.getType(), "Changed", car.getModel(),
                car.getLicensePlate(), car.getColor(), car.getPassengerCapacity(), null, null, false);
        expectCode("vehicle_in_use", () -> vehicleService.update(driver1, change));
        Departures.parcelOrder(jdbc, order.id());
        expectCode("forbidden", () -> as(sender, () -> offers.complete(order.id())));
        as(driver1, () -> offers.complete(order.id()));
        assertEquals(1, statistics.completedBy(sender.getId()));
        assertEquals(1, statistics.completedBy(driver1.getId()));
        assertEquals(0, statistics.completedBy(driver2.getId()));
        var history = as(sender, () -> activity.find("client", "history", "orders", 0, 20)).items().get(0);
        assertEquals("parcelOrder", history.review().type());
        assertEquals(driver1.getId(), history.person().id());
        vehicleService.update(driver1, change);
        assertEquals(car.getBrand(), as(sender, () -> offers.findById(first.id())).vehicle().brand());
        String firstUpdatedAt = jdbc.queryForObject(
                "select updated_at::text from parcel_orders where id = ?", String.class, order.id());
        assertEquals(ParcelOrderStatus.COMPLETED, orders.findById(order.id()).status());
        assertEquals("+996700110002", as(sender, () -> offers.getContacts(first.id())).driver().phone());
        assertEquals("+996700110001", as(driver1, () -> offers.getContacts(first.id())).client().phone());
        expectCode("not_found", () -> as(stranger, () -> offers.getContacts(first.id())));
        as(driver1, () -> offers.complete(order.id()));
        String secondUpdatedAt = jdbc.queryForObject(
                "select updated_at::text from parcel_orders where id = ?", String.class, order.id());
        assertEquals(firstUpdatedAt, secondUpdatedAt, "повторное завершение не должно менять запись заказа");
    }

    @Test
    void driverCanWithdrawOnlyTheirOwnWaitingOffer() {
        User sender = createUser("+996700150001");
        User driver = createDriver("+996700150002");
        User otherDriver = createDriver("+996700150003");
        var order = createOrder(sender, today().plusDays(1));
        var offer = as(driver, () -> offers.create(order.id(), offerRequest(800)));

        expectCode("forbidden", () -> as(sender, () -> offers.withdraw(offer.id())));
        expectCode("not_found", () -> as(otherDriver, () -> offers.findById(offer.id())));
        var withdrawn = as(driver, () -> offers.withdraw(offer.id()));
        assertEquals(ParcelOfferStatus.WITHDRAWN, withdrawn.status());
        var repeated = as(driver, () -> offers.withdraw(offer.id()));
        assertEquals(ParcelOfferStatus.WITHDRAWN, repeated.status());
        var replacement = as(driver, () -> offers.create(order.id(), offerRequest(820)));
        assertEquals(ParcelOfferStatus.PENDING, replacement.status());
    }

    @Test
    void chosenDriverAndSenderCanCancelButOnlyChosenDriverCanFinish() {
        User sender = createUser("+996700120001");
        User driver = createDriver("+996700120002");
        User stranger = createDriver("+996700120003");
        var order = createOrder(sender, today().plusDays(1));
        var offer = as(driver, () -> offers.create(order.id(), offerRequest(500)));
        as(sender, () -> offers.accept(offer.id()));
        expectCode("forbidden", () -> as(stranger, () -> orders.cancel(order.id())));
        expectCode("forbidden", () -> as(stranger, () -> offers.complete(order.id())));
        var cancelled = as(driver, () -> orders.cancel(order.id()));
        assertEquals(ParcelOrderStatus.CANCELLED, cancelled.status());
        assertEquals(ParcelOfferStatus.ACCEPTED, as(driver, () -> offers.findById(offer.id())).status());
        expectCode("contacts_unavailable", () -> as(sender, () -> offers.getContacts(offer.id())));
        expectCode("contacts_unavailable", () -> as(driver, () -> offers.getContacts(offer.id())));
        String timestampAfterFirstCancel = jdbc.queryForObject(
                "select updated_at::text from parcel_orders where id = ?", String.class, order.id());
        var repeated = as(sender, () -> orders.cancel(order.id()));
        assertEquals(ParcelOrderStatus.CANCELLED, repeated.status());
        String timestampAfterRepeatedCancel = jdbc.queryForObject(
                "select updated_at::text from parcel_orders where id = ?", String.class, order.id());
        assertEquals(timestampAfterFirstCancel, timestampAfterRepeatedCancel,
                "повторная отмена не должна менять запись заказа");
        expectCode("invalid_state", () -> as(driver, () -> offers.complete(order.id())));

        var senderCancelsOrder = createOrder(sender, today().plusDays(1));
        var senderCancelOffer = as(driver, () -> offers.create(senderCancelsOrder.id(), offerRequest(550)));
        as(sender, () -> offers.accept(senderCancelOffer.id()));
        var senderCancelled = as(sender, () -> orders.cancel(senderCancelsOrder.id()));
        assertEquals(ParcelOrderStatus.CANCELLED, senderCancelled.status());
        expectCode("contacts_unavailable", () -> as(sender, () -> offers.getContacts(senderCancelOffer.id())));
        expectCode("contacts_unavailable", () -> as(driver, () -> offers.getContacts(senderCancelOffer.id())));
    }

    @Test
    void parallelAcceptanceSelectsExactlyOneDriver() throws Exception {
        User sender = createUser("+996700130001");
        User driver1 = createDriver("+996700130002");
        User driver2 = createDriver("+996700130003");
        var order = createOrder(sender, today().plusDays(1));
        var first = as(driver1, () -> offers.create(order.id(), offerRequest(600)));
        var second = as(driver2, () -> offers.create(order.id(), offerRequest(650)));

        var pool = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        // Выбор исполнителя выполняет автор заявки, а не водитель. Оба параллельных
        // запроса должны идти от одного отправителя, выбирающего разные предложения.
        Callable<Boolean> acceptFirst = () -> tryAccept(sender, first.id(), ready, start);
        Callable<Boolean> acceptSecond = () -> tryAccept(sender, second.id(), ready, start);
        try {
            var a = pool.submit(acceptFirst);
            var b = pool.submit(acceptSecond);
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            boolean firstWon = a.get(30, TimeUnit.SECONDS);
            boolean secondWon = b.get(30, TimeUnit.SECONDS);
            assertNotEquals(firstWon, secondWon, "ровно один запрос должен выбрать перевозчика");
        } finally {
            start.countDown();
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        }
        assertEquals(ParcelOrderStatus.DRIVER_SELECTED, orders.findById(order.id()).status());
        assertEquals(1, jdbc.queryForObject("select count(*) from parcel_offers where parcel_order_id = ? and status = 'ACCEPTED'", Integer.class, order.id()));
    }

    private boolean tryAccept(User sender, UUID offerId, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        assertTrue(start.await(10, TimeUnit.SECONDS));
        try {
            as(sender, () -> offers.accept(offerId));
            return true;
        } catch (ApiException exception) {
            assertEquals("parcel_driver_already_selected", exception.getCode(),
                    "проигравший параллельный запрос должен отклоняться из-за уже выбранного перевозчика");
            return false;
        }
    }

    private kg.attractor.sapargo.dto.ParcelOrderResponse createOrder(User sender, LocalDate date) {
        var locationFrom = new LocationRequest("Бишкек", new BigDecimal("42.8746"), new BigDecimal("74.5698"),
                "offer-test:" + UUID.randomUUID(), "Бишкек");
        var locationTo = new LocationRequest("Каракол", new BigDecimal("42.4907"), new BigDecimal("78.3936"),
                "offer-test-to:" + UUID.randomUUID(), "Каракол");
        var request = new ParcelOrderCreateRequest(locationFrom, locationTo, "CLOTHES",
                "Тестовая посылка", new BigDecimal("2.000"), "30x20x10", date, new BigDecimal("300.00"), ContactMethod.CALL, null);
        var result = as(sender, () -> orders.create(request));
        testOrderIds.add(result.id());
        return result;
    }

    private User createDriver(String phone) {
        User driver = createUser(phone);
        driver.addRole(roles.findByRoleName(RoleName.DRIVER).orElseThrow());
        users.saveAndFlush(driver);
        Vehicle vehicle = new Vehicle();
        vehicle.setOwner(driver);
        vehicle.setType(VehicleType.CAR);
        vehicle.setBrand("Toyota");
        vehicle.setModel("Camry");
        vehicle.setLicensePlate("T" + UUID.randomUUID().toString().replace("-", "").substring(0, 7));
        vehicle.setColor("WHITE");
        vehicle.setPassengerCapacity(4);
        vehicle.setLoadCapacityKg(new BigDecimal("300.000"));
        vehicle.setBodyType(BodyType.CLOSED);
        vehicles.saveAndFlush(vehicle);
        return driver;
    }

    private User createUser(String phone) {
        User user = new User();
        user.setName("Parcel test " + testUsers.size());
        user.setEmail("parcel-offer-" + UUID.randomUUID() + "@example.com");
        user.setPassword("unused-test-hash");
        user.setPhone(phone);
        user.addRole(roles.findByRoleName(RoleName.CLIENT).orElseThrow());
        user = users.saveAndFlush(user);
        testUsers.add(user.getId());
        return user;
    }

    private static ParcelOfferCreateRequest offerRequest(int price) {
        return new ParcelOfferCreateRequest(new BigDecimal(price + ".00"),
                OffsetDateTime.now(ZoneId.of("Asia/Bishkek")).plusHours(2), "Тестовые условия");
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneId.of("Asia/Bishkek"));
    }

    private static <T> T as(User user, Supplier<T> action) {
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user.getEmail(), null, List.of()));
        SecurityContextHolder.setContext(context);
        try {
            return action.get();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private static ApiException expectCode(String code, Supplier<?> action) {
        ApiException error = assertThrows(ApiException.class, action::get);
        assertEquals(code, error.getCode());
        return error;
    }
}
