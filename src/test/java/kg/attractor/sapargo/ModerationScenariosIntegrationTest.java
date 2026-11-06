package kg.attractor.sapargo;

import kg.attractor.sapargo.models.FreeTransport;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.ParcelOrder;
import kg.attractor.sapargo.models.RideRequest;
import kg.attractor.sapargo.models.Trip;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.ContactMethod;
import kg.attractor.sapargo.models.enums.FreeTransportMode;
import kg.attractor.sapargo.models.enums.FreeTransportPriceUnit;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.repository.FreeTransportRepository;
import kg.attractor.sapargo.repository.ParcelOrderRepository;
import kg.attractor.sapargo.repository.RideRequestRepository;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.TripRepository;
import kg.attractor.sapargo.repository.UserRepository;
import kg.attractor.sapargo.repository.VehicleRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ModerationScenariosIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired VehicleRepository vehicles;
    @Autowired TripRepository trips;
    @Autowired RideRequestRepository rideRequests;
    @Autowired ParcelOrderRepository parcelOrders;
    @Autowired FreeTransportRepository freeTransports;
    @Autowired JdbcTemplate jdbc;

    private final List<UUID> testUsers = new ArrayList<>();
    private final String routeKey = "moderation-scenario:" + UUID.randomUUID();
    private final OffsetDateTime departure = OffsetDateTime.now(ZoneOffset.ofHours(6)).plusDays(2).withNano(0);

    @AfterEach
    void cleanup() {
        for (UUID id : testUsers) {
            jdbc.update("delete from notifications where recipient_id = ?", id);
            jdbc.update("delete from admin_actions where admin_id = ?", id);
            jdbc.update("delete from user_restrictions where user_id = ? or created_by_id = ? or lifted_by_id = ?", id, id, id);
        }
        for (UUID id : testUsers) {
            jdbc.update("delete from passenger_requests where passenger_id = ?", id);
            jdbc.update("delete from parcel_requests where sender_id = ?", id);
            jdbc.update("delete from ride_offers where driver_id = ?", id);
            jdbc.update("delete from parcel_offers where vehicle_id in (select id from vehicles where owner_id = ?)", id);
            jdbc.update("delete from free_transport_requests where client_id = ?", id);
        }
        for (UUID id : testUsers) {
            jdbc.update("delete from ride_requests where passenger_id = ?", id);
            jdbc.update("delete from parcel_orders where sender_id = ?", id);
            jdbc.update("delete from free_transports where driver_id = ?", id);
            jdbc.update("delete from trips where driver_id = ?", id);
            jdbc.update("delete from vehicles where owner_id = ?", id);
            jdbc.update("delete from user_roles where user_id = ?", id);
            jdbc.update("delete from balance_operations where driver_id = ?", id);
            jdbc.update("delete from driver_balances where driver_id = ?", id);
            jdbc.update("delete from users where id = ?", id);
        }
    }

    @Test
    void passengerAndParcelRequestsRespectRestrictions() throws Exception {
        User admin = admin();
        User driver = driver("Водитель", VehicleType.CAR);
        User passenger = account("Пассажир", RoleName.CLIENT);
        User sender = account("Отправитель", RoleName.CLIENT);
        Trip trip = trip(driver);
        String pendingPassenger = id(mvc.perform(post("/api/trips/{id}/passenger-requests", trip.getId())
                .with(csrf()).with(as(passenger))).andExpect(status().isCreated()));
        String parcel = id(mvc.perform(post("/api/trips/{id}/parcel-requests", trip.getId()).with(csrf()).with(as(sender))
                .contentType(MediaType.APPLICATION_JSON).content("{\"description\":\"Коробка\"}"))
                .andExpect(status().isCreated()));
        mvc.perform(post("/api/parcel-requests/{id}/quote", parcel).with(csrf()).with(as(driver))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"price\":\"300\"}"))
                .andExpect(status().isOk());

        restrict(admin, passenger, "ACTIONS");
        mvc.perform(post("/api/passenger-requests/{id}/confirm", pendingPassenger).with(csrf()).with(as(driver)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("counterparty_unavailable"));
        mvc.perform(post("/api/trips/{id}/passenger-requests", trip(driver).getId()).with(csrf()).with(as(passenger)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("account_restricted"));
        mvc.perform(post("/api/passenger-requests/{id}/cancel", pendingPassenger).with(csrf()).with(as(passenger)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));

        restrict(admin, driver, "ACTIONS");
        mvc.perform(post("/api/parcel-requests/{id}/accept", parcel).with(csrf()).with(as(sender)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("counterparty_unavailable"));
        mvc.perform(post("/api/trips/{id}/parcel-requests", trip.getId()).with(csrf()).with(as(sender))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"description\":\"Ещё коробка\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("publication_closed"));
        searchTrips().andExpect(jsonPath("$.items[*].id", not(hasItem(trip.getId().toString()))));
        mvc.perform(get("/api/trips/{id}", trip.getId())).andExpect(status().isOk());
    }

    @Test
    void adminCancelsConfirmedPassengerOrderOfBlockedDriver() throws Exception {
        User admin = admin();
        User driver = driver("Водитель", VehicleType.CAR);
        User passenger = account("Пассажир", RoleName.CLIENT);
        Trip trip = trip(driver);
        String request = id(mvc.perform(post("/api/trips/{id}/passenger-requests", trip.getId())
                .with(csrf()).with(as(passenger))).andExpect(status().isCreated()));
        mvc.perform(post("/api/passenger-requests/{id}/confirm", request).with(csrf()).with(as(driver)))
                .andExpect(status().isOk());
        restrict(admin, driver, "LOGIN");

        mvc.perform(post("/api/admin/orders/PASSENGER/{id}/cancel", request).with(csrf()).with(as(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Водитель заблокирован\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.conditions.price").value("700.00"))
                .andExpect(jsonPath("$.link").value("/details.html?type=trip&id=" + trip.getId()));
        mvc.perform(get("/api/passenger-requests/{id}", request).with(as(passenger)))
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        mvc.perform(get("/api/orders/PASSENGER/{id}/history", request).with(as(passenger)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.history[0].status").value("PENDING"))
                .andExpect(jsonPath("$.history[0].byAdmin").value(false))
                .andExpect(jsonPath("$.history[1].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.history[2].status").value("CANCELLED"))
                .andExpect(jsonPath("$.history[2].byAdmin").value(true))
                .andExpect(jsonPath("$.history[2].reason").value("Водитель заблокирован"));
        mvc.perform(get("/api/notifications").with(as(passenger)))
                .andExpect(jsonPath("$.items[0].type").value("ORDER_CANCELLED_BY_ADMIN"))
                .andExpect(jsonPath("$.items[0].targetType").value("PASSENGER"))
                .andExpect(jsonPath("$.items[0].targetId").value(request));
    }

    @Test
    void rideParcelOrderAndFreeTransportRespectRestrictions() throws Exception {
        User admin = admin();
        User passenger = account("Пассажир", RoleName.CLIENT);
        User driver = driver("Водитель", VehicleType.MINIVAN);
        User porter = driver("Грузовой", VehicleType.PORTER);
        RideRequest ride = ride(passenger);
        String rideOffer = id(mvc.perform(post("/api/ride-requests/{id}/offers", ride.getId()).with(csrf()).with(as(driver))
                .contentType(MediaType.APPLICATION_JSON).content("{\"price\":\"700\",\"comment\":null}"))
                .andExpect(status().isCreated()));
        ParcelOrder order = parcelOrder(passenger);
        String parcelOffer = id(mvc.perform(post("/api/parcel-orders/{id}/offers", order.getId()).with(csrf()).with(as(driver))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"price\":\"300\",\"pickupAt\":\"" + departure + "\",\"comment\":null}"))
                .andExpect(status().isCreated()));
        FreeTransport transport = freeTransport(porter);

        restrict(admin, driver, "ACTIONS");
        mvc.perform(post("/api/ride-offers/{id}/accept", rideOffer).with(csrf()).with(as(passenger)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("counterparty_unavailable"));
        mvc.perform(post("/api/parcel-offers/{id}/accept", parcelOffer).with(csrf()).with(as(passenger)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("counterparty_unavailable"));
        mvc.perform(post("/api/ride-requests/{id}/offers", ride(passenger).getId()).with(csrf()).with(as(driver))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"price\":\"700\",\"comment\":null}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("account_restricted"));

        restrict(admin, porter, "ACTIONS");
        mvc.perform(get("/api/free-transports").param("fromLocalityKey", routeKey + ":from"))
                .andExpect(jsonPath("$.items[*].id", not(hasItem(transport.getId().toString()))));
        mvc.perform(get("/api/users/{id}/free-transports", porter.getId()))
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(post("/api/free-transports/{id}/requests", transport.getId()).with(csrf()).with(as(passenger))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"" + departure.toLocalDate() + "\",\"description\":\"Мебель\",\"comment\":null}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("publication_closed"));

        mvc.perform(post("/api/admin/listings/RIDE_REQUEST/{id}/remove", ride.getId()).with(csrf()).with(as(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Дубль\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.removed").value(true));
        mvc.perform(get("/api/ride-offers/{id}", rideOffer).with(as(passenger)))
                .andExpect(jsonPath("$.status").value("NOT_SELECTED"));
        mvc.perform(get("/api/ride-requests/{id}", ride.getId())).andExpect(jsonPath("$.active").value(false));
        mvc.perform(get("/api/ride-requests").param("fromLocalityKey", routeKey + ":from").param("size", "50"))
                .andExpect(jsonPath("$.items[*].id", not(hasItem(ride.getId().toString()))));
        assertEquals(1L, jdbc.queryForObject("select count(*) from admin_actions where target_id = ?", Long.class, ride.getId()));
    }

    private void restrict(User admin, User target, String type) throws Exception {
        mvc.perform(post("/api/admin/users/{id}/restrictions", target.getId()).with(csrf()).with(as(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"" + type + "\",\"reason\":\"Проверка\",\"permanent\":true}"))
                .andExpect(status().isCreated());
    }

    private ResultActions searchTrips() throws Exception {
        return mvc.perform(get("/api/trips").param("fromLocalityKey", routeKey + ":from")
                .param("toLocalityKey", routeKey + ":to").param("size", "50")).andExpect(status().isOk());
    }

    private String id(ResultActions result) throws Exception {
        return mapper.readTree(result.andReturn().getResponse().getContentAsString()).get("id").asText();
    }

    private static RequestPostProcessor as(User user) {
        boolean admin = user.getRoles().stream().anyMatch(role -> role.getRoleName() == RoleName.ADMIN);
        return admin ? user(user.getEmail()).roles("ADMIN") : user(user.getEmail());
    }

    private Trip trip(User driver) {
        Trip trip = new Trip();
        trip.setDriver(driver);
        trip.setVehicle(vehicles.findByOwner_Id(driver.getId()).orElseThrow());
        trip.setFrom(location("from"));
        trip.setTo(location("to"));
        trip.setDepartureAt(departure);
        trip.setOfferedSeats(3);
        trip.setAllowsParcels(true);
        trip.setPricePerPassenger(new BigDecimal("700.00"));
        return trips.saveAndFlush(trip);
    }

    private RideRequest ride(User passenger) {
        RideRequest ride = new RideRequest();
        ride.setPassenger(passenger);
        ride.setFrom(location("from"));
        ride.setTo(location("to"));
        ride.setDepartureAt(departure);
        ride.setPassengers(1);
        ride.setBaggage(false);
        ride.setContactMethod(ContactMethod.CALL);
        return rideRequests.saveAndFlush(ride);
    }

    private ParcelOrder parcelOrder(User sender) {
        ParcelOrder order = new ParcelOrder();
        order.setSender(sender);
        order.setFrom(location("from"));
        order.setTo(location("to"));
        order.setCategory("BOX");
        order.setDescription("Коробка");
        order.setWeightKg(new BigDecimal("2.000"));
        order.setDeliveryDate(LocalDate.now(ZoneId.of("Asia/Bishkek")).plusDays(3));
        order.setBudget(new BigDecimal("300.00"));
        return parcelOrders.saveAndFlush(order);
    }

    private FreeTransport freeTransport(User driver) {
        FreeTransport transport = new FreeTransport();
        transport.setDriver(driver);
        transport.setVehicle(vehicles.findByOwner_Id(driver.getId()).orElseThrow());
        transport.setMode(FreeTransportMode.ROUTE);
        transport.setFrom(location("from"));
        transport.setTo(location("to"));
        transport.setAvailableFrom(departure.minusDays(1));
        transport.setAvailableUntil(departure.plusDays(1));
        transport.setPriceUnit(FreeTransportPriceUnit.NEGOTIABLE);
        return freeTransports.saveAndFlush(transport);
    }

    private User admin() {
        return account("Админ", RoleName.ADMIN);
    }

    private User driver(String name, VehicleType type) {
        User user = account(name, RoleName.DRIVER);
        Vehicle vehicle = new Vehicle();
        vehicle.setOwner(user);
        vehicle.setType(type);
        vehicle.setBrand("Toyota");
        vehicle.setModel("Hiace");
        vehicle.setColor("White");
        vehicle.setLicensePlate("S" + UUID.randomUUID().toString().substring(0, 8));
        vehicle.setPassengerCapacity(4);
        if (type == VehicleType.PORTER) {
            vehicle.setLoadCapacityKg(new BigDecimal("1000.000"));
            vehicle.setBodyType(kg.attractor.sapargo.models.enums.BodyType.OPEN);
        }
        vehicles.saveAndFlush(vehicle);
        return user;
    }

    private User account(String name, RoleName extraRole) {
        User user = new User();
        user.setName(name);
        user.setEmail("moderation-scenario-" + UUID.randomUUID() + "@example.com");
        user.setPassword("unused-test-hash");
        user.setPhone("+996700123456");
        user.addRole(roles.findByRoleName(RoleName.CLIENT).orElseThrow());
        if (extraRole != RoleName.CLIENT) user.addRole(roles.findByRoleName(extraRole).orElseThrow());
        user = users.saveAndFlush(user);
        testUsers.add(user.getId());
        return user;
    }

    private Location location(String side) {
        Location location = new Location();
        location.setLabel(side.equals("from") ? "Бишкек" : "Нарын");
        location.setLatitude(new BigDecimal("42.8700000"));
        location.setLongitude(new BigDecimal("74.5900000"));
        location.setLocalityKey(routeKey + ":" + side);
        location.setLocalityName(location.getLabel());
        return location;
    }
}
