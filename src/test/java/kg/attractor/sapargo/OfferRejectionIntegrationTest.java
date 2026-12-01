package kg.attractor.sapargo;

import kg.attractor.sapargo.dto.LocationRequest;
import kg.attractor.sapargo.dto.ParcelOrderCreateRequest;
import kg.attractor.sapargo.dto.RideRequestCreateRequest;
import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.BodyType;
import kg.attractor.sapargo.models.enums.ContactMethod;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.repository.CargoRequestRepository;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.UserRepository;
import kg.attractor.sapargo.repository.VehicleRepository;
import kg.attractor.sapargo.service.ParcelOrderService;
import kg.attractor.sapargo.service.RideRequestService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class OfferRejectionIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired VehicleRepository vehicles;
    @Autowired CargoRequestRepository cargoRequests;
    @Autowired RideRequestService rideRequests;
    @Autowired ParcelOrderService parcelOrders;
    @Autowired JdbcTemplate jdbc;

    private final List<UUID> testUsers = new ArrayList<>();
    private final String routeKey = "reject-test:" + UUID.randomUUID();

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
        for (UUID id : testUsers) {
            jdbc.update("delete from cargo_offers where cargo_request_id in (select id from cargo_requests where client_id = ?)", id);
            jdbc.update("delete from cargo_requests where client_id = ?", id);
            jdbc.update("delete from ride_offers where ride_request_id in (select id from ride_requests where passenger_id = ?)", id);
            jdbc.update("delete from ride_requests where passenger_id = ?", id);
            jdbc.update("delete from parcel_offers where parcel_order_id in (select id from parcel_orders where sender_id = ?)", id);
            jdbc.update("delete from parcel_orders where sender_id = ?", id);
        }
        for (UUID id : testUsers) {
            jdbc.update("delete from vehicles where owner_id = ?", id);
            jdbc.update("delete from user_roles where user_id = ?", id);
            jdbc.update("delete from balance_operations where driver_id = ?", id);
            jdbc.update("delete from driver_balances where driver_id = ?", id);
            jdbc.update("delete from users where id = ?", id);
        }
    }

    @Test
    void cargoClientRejectsOneOfferAndChoosesAnother() throws Exception {
        User client = account(false);
        CargoRequest cargo = cargo(client);
        User first = driver(VehicleType.PORTER);
        User second = driver(VehicleType.PORTER);
        String firstOffer = id(offer(first, "/api/cargo-requests/{id}/offers", cargo.getId(), cargoBody("2800")));
        String secondOffer = id(offer(second, "/api/cargo-requests/{id}/offers", cargo.getId(), cargoBody("3000")));
        var actions = get("/api/notifications/actions").with(user(client.getEmail()))
                .param("role", "CLIENT").param("category", "OFFERS");
        mvc.perform(actions).andExpect(jsonPath("$.length()").value(2));

        reject(second, "cargo", firstOffer).andExpect(status().isNotFound());
        reject(first, "cargo", firstOffer).andExpect(status().isForbidden());
        reject(client, "cargo", firstOffer).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        reject(client, "cargo", firstOffer).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        accept(client, "cargo", firstOffer).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("invalid_state"));

        mvc.perform(get("/api/cargo-requests/{id}", cargo.getId()).with(user(client.getEmail())))
                .andExpect(jsonPath("$.status").value("OPEN"));
        mvc.perform(get("/api/cargo-requests/{id}/offers", cargo.getId()).with(user(client.getEmail())))
                .andExpect(jsonPath("$.items[?(@.id == '" + firstOffer + "')].status").value("REJECTED"))
                .andExpect(jsonPath("$.items[?(@.id == '" + secondOffer + "')].status").value("PENDING"));
        mvc.perform(actions).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].cargoOfferId").value(secondOffer));
        mvc.perform(get("/api/notifications").with(user(client.getEmail())).param("role", "CLIENT"))
                .andExpect(jsonPath("$.items[*].cargoOfferId", containsInAnyOrder(firstOffer, secondOffer)));

        mvc.perform(get("/api/cargo-offers/{id}", firstOffer).with(user(first.getEmail())))
                .andExpect(jsonPath("$.status").value("REJECTED"));
        mvc.perform(get("/api/notifications").with(user(first.getEmail())).param("role", "DRIVER"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].type").value("OFFER_REJECTED"))
                .andExpect(jsonPath("$.items[0].targetId").value(firstOffer))
                .andExpect(jsonPath("$.items[0].requestKind").value("CARGO"))
                .andExpect(jsonPath("$.items[0].link").value("/details.html?type=cargo&id=" + cargo.getId()));
        mvc.perform(get("/api/notifications/summary").with(user(first.getEmail())).param("role", "DRIVER"))
                .andExpect(jsonPath("$.counts.OFFERS").value(1));
        offer(first, "/api/cargo-requests/{id}/offers", cargo.getId(), cargoBody("2500"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("offer_rejected"));

        accept(client, "cargo", secondOffer).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));
        reject(client, "cargo", secondOffer).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("invalid_state"));
        assertEquals(0L, jdbc.queryForObject("select count(*) from order_cancellations where order_id = ?",
                Long.class, cargo.getId()));
    }

    @Test
    void rejectingTheOnlyRideOfferKeepsRequestOpenForNewOffers() throws Exception {
        User passenger = account(false);
        UUID ride = as(passenger, () -> rideRequests.create(rideRequest())).id();
        User first = driver(VehicleType.CAR);
        User second = driver(VehicleType.CAR);
        String body = "{\"price\":\"700\",\"comment\":\"Еду утром\"}";
        String rejected = id(offer(first, "/api/ride-requests/{id}/offers", ride, body));

        reject(first, "ride", rejected).andExpect(status().isForbidden());
        reject(passenger, "ride", rejected).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        mvc.perform(get("/api/ride-requests/{id}", ride).with(user(passenger.getEmail())))
                .andExpect(jsonPath("$.status").value("OPEN"));
        mvc.perform(get("/api/notifications/actions").with(user(passenger.getEmail())).param("role", "CLIENT"))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/my/ride-offers").with(user(first.getEmail())).param("scope", "history"))
                .andExpect(jsonPath("$.items[0].id").value(rejected))
                .andExpect(jsonPath("$.items[0].status").value("REJECTED"));
        mvc.perform(get("/api/notifications").with(user(first.getEmail())).param("role", "DRIVER"))
                .andExpect(jsonPath("$.items[0].type").value("OFFER_REJECTED"))
                .andExpect(jsonPath("$.items[0].requestKind").value("RIDE"));
        offer(first, "/api/ride-requests/{id}/offers", ride, body)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("offer_rejected"));

        String next = id(offer(second, "/api/ride-requests/{id}/offers", ride, body));
        mvc.perform(get("/api/notifications/actions").with(user(passenger.getEmail())).param("role", "CLIENT"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].targetId").value(next));
        accept(passenger, "ride", next).andExpect(status().isOk());
        mvc.perform(get("/api/ride-requests/{id}", ride).with(user(passenger.getEmail())))
                .andExpect(jsonPath("$.status").value("DRIVER_SELECTED"));
    }

    @Test
    void parcelSenderRejectsOfferAndOnlySenderCanDoIt() throws Exception {
        User sender = account(false);
        UUID order = as(sender, () -> parcelOrders.create(parcelOrder())).id();
        User first = driver(VehicleType.CAR);
        User second = driver(VehicleType.CAR);
        String firstOffer = id(offer(first, "/api/parcel-orders/{id}/offers", order, parcelBody("400")));
        String secondOffer = id(offer(second, "/api/parcel-orders/{id}/offers", order, parcelBody("450")));

        reject(first, "parcel", firstOffer).andExpect(status().isForbidden());
        reject(second, "parcel", firstOffer).andExpect(status().isForbidden());
        reject(sender, "parcel", firstOffer).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        accept(sender, "parcel", firstOffer).andExpect(status().isConflict());
        mvc.perform(get("/api/parcel-orders/{id}", order).with(user(sender.getEmail())))
                .andExpect(jsonPath("$.status").value("OPEN"));
        mvc.perform(get("/api/notifications").with(user(first.getEmail())).param("role", "DRIVER"))
                .andExpect(jsonPath("$.items[0].type").value("OFFER_REJECTED"))
                .andExpect(jsonPath("$.items[0].requestKind").value("PARCEL_ORDER"));

        accept(sender, "parcel", secondOffer).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));
        mvc.perform(get("/api/parcel-offers/{id}", firstOffer).with(user(first.getEmail())))
                .andExpect(jsonPath("$.status").value("REJECTED"));
    }

    private ResultActions offer(User driver, String path, UUID parent, String body) throws Exception {
        return mvc.perform(post(path, parent).with(csrf()).with(user(driver.getEmail()))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions reject(User actor, String type, String offerId) throws Exception {
        return mvc.perform(post("/api/" + type + "-offers/{id}/reject", offerId).with(csrf()).with(user(actor.getEmail())));
    }

    private ResultActions accept(User actor, String type, String offerId) throws Exception {
        return mvc.perform(post("/api/" + type + "-offers/{id}/accept", offerId).with(csrf()).with(user(actor.getEmail())));
    }

    private String id(ResultActions result) throws Exception {
        result.andExpect(status().isCreated());
        return mapper.readTree(result.andReturn().getResponse().getContentAsString()).get("id").asText();
    }

    private static String cargoBody(String price) {
        return "{\"price\":\"" + price + "\",\"comment\":\"Могу завтра\"}";
    }

    private static String parcelBody(String price) {
        return "{\"price\":\"" + price + "\",\"pickupAt\":\""
                + OffsetDateTime.now(ZoneId.of("Asia/Bishkek")).plusHours(2).withNano(0) + "\"}";
    }

    private RideRequestCreateRequest rideRequest() {
        return new RideRequestCreateRequest(place("Бишкек"), place("Нарын"),
                OffsetDateTime.now(ZoneOffset.ofHours(6)).plusDays(2).withNano(0), 2, true,
                new BigDecimal("700.00"), "Тест отклонения", ContactMethod.CALL, null);
    }

    private ParcelOrderCreateRequest parcelOrder() {
        return new ParcelOrderCreateRequest(place("Бишкек"), place("Каракол"), "CLOTHES", "Тестовая посылка",
                new BigDecimal("2.000"), "30x20x10", LocalDate.now(ZoneId.of("Asia/Bishkek")).plusDays(1),
                new BigDecimal("300.00"), ContactMethod.CALL, null);
    }

    private LocationRequest place(String name) {
        return new LocationRequest(name, new BigDecimal("42.8700"), new BigDecimal("74.5900"),
                routeKey + ":" + name, name);
    }

    private CargoRequest cargo(User client) {
        CargoRequest request = new CargoRequest();
        request.setClient(client);
        request.setFrom(location("Бишкек"));
        request.setTo(location("Токмок"));
        request.setDepartureAt(OffsetDateTime.now(ZoneOffset.ofHours(6)).plusDays(2));
        request.setCargoType("Мебель");
        request.setVehicleType(VehicleType.PORTER);
        request.setWeightKg(new BigDecimal("150.000"));
        request.setDimensions("Диван");
        request.setBudget(new BigDecimal("2500.00"));
        return cargoRequests.saveAndFlush(request);
    }

    private Location location(String name) {
        Location location = new Location();
        location.setLabel(name);
        location.setLatitude(new BigDecimal("42.8700000"));
        location.setLongitude(new BigDecimal("74.5900000"));
        location.setLocalityKey(routeKey + ":" + name);
        location.setLocalityName(name);
        return location;
    }

    private User driver(VehicleType type) {
        User user = account(true);
        Vehicle vehicle = new Vehicle();
        vehicle.setOwner(user);
        vehicle.setType(type);
        vehicle.setBrand("Hyundai");
        vehicle.setModel("Porter");
        vehicle.setColor("White");
        vehicle.setLicensePlate("R" + UUID.randomUUID().toString().replace("-", "").substring(0, 8));
        vehicle.setPassengerCapacity(4);
        vehicle.setLoadCapacityKg(new BigDecimal("1000.000"));
        vehicle.setBodyType(BodyType.CLOSED);
        vehicles.saveAndFlush(vehicle);
        return user;
    }

    private User account(boolean driver) {
        User user = new User();
        user.setName("Reject test " + testUsers.size());
        user.setEmail("reject-" + UUID.randomUUID() + "@example.com");
        user.setPassword("unused-test-hash");
        user.setPhone("+996700123456");
        user.addRole(roles.findByRoleName(RoleName.CLIENT).orElseThrow());
        if (driver) user.addRole(roles.findByRoleName(RoleName.DRIVER).orElseThrow());
        user = users.saveAndFlush(user);
        testUsers.add(user.getId());
        return user;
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
}
