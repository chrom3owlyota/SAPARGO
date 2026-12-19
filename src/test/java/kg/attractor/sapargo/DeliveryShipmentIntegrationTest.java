package kg.attractor.sapargo;

import jakarta.persistence.EntityManager;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DeliveryShipmentIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired VehicleRepository vehicles;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager entities;
    private User sender, driver, stranger;
    private final OffsetDateTime departure = OffsetDateTime.now(ZoneOffset.ofHours(6))
            .plusDays(2).withHour(12).withMinute(0).withSecond(0).withNano(0);
    private static final String NAME = "Private shipment receiver";
    private static final String PHONE = "+996755123456";

    @BeforeEach
    void prepare() {
        sender = account(false);
        driver = account(true);
        stranger = account(true);
    }

    @ParameterizedTest
    @ValueSource(strings = {"cargo-requests", "parcel-orders", "parcel-requests", "free-transport-requests"})
    void roundTripsSizeAndProtectsReceiverAcrossConfirmation(String kind) throws Exception {
        Scenario scenario = scenario(kind);
        for (Map<String, String> invalid : java.util.List.of(
                Map.of("lengthCm", "40"),
                Map.of("lengthCm", "0", "widthCm", "30", "heightCm", "20"),
                Map.of("lengthCm", "-1", "widthCm", "30", "heightCm", "20"),
                Map.of("lengthCm", "40.001", "widthCm", "30", "heightCm", "20"))) {
            scenario.body().put("size", invalid);
            mvc.perform(post(scenario.path()).with(user(sender.getEmail())).with(csrf())
                            .contentType("application/json").content(json.writeValueAsString(scenario.body())))
                    .andExpect(status().isBadRequest());
        }
        scenario.body().put("size", Map.of("lengthCm", "40.50", "widthCm", "30", "heightCm", "20"));
        scenario.body().put("recipient", receiver());
        String created = create(scenario.path(), sender, scenario.body());
        assertPrivate(created);
        String id = json.readTree(created).get("id").asText();
        String recipientPath = "/api/" + kind + "/" + id + "/recipient";
        entities.flush();
        entities.clear();
        String table = kind.replace('-', '_');
        String dimensionColumn = kind.equals("cargo-requests") ? "length_m" : "length_cm";
        BigDecimal expected = new BigDecimal(kind.equals("cargo-requests") ? "0.4050" : "40.50");
        assertEquals(0, expected.compareTo(jdbc.queryForObject(
                "select " + dimensionColumn + " from " + table + " where id=?", BigDecimal.class, UUID.fromString(id))));
        mvc.perform(get(recipientPath).with(user(sender.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.type").value("OTHER"))
                .andExpect(jsonPath("$.name").value(NAME)).andExpect(jsonPath("$.phone").value(PHONE))
                .andExpect(jsonPath("$.editable").value(true)).andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(get(recipientPath).with(user(driver.getEmail()))).andExpect(status().isNotFound());
        mvc.perform(get(recipientPath).with(user(stranger.getEmail()))).andExpect(status().isNotFound());
        mvc.perform(patch(recipientPath).with(user(sender.getEmail())).with(csrf())
                        .contentType("application/json").content(json.writeValueAsString(Map.of("recipient", receiver()))))
                .andExpect(status().isOk());
        confirm(kind, id);
        entities.flush();
        entities.clear();
        mvc.perform(get(recipientPath).with(user(driver.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.phone").value(PHONE))
                .andExpect(jsonPath("$.editable").value(false));
        mvc.perform(get(recipientPath).with(user(stranger.getEmail()))).andExpect(status().isNotFound());
        mvc.perform(patch(recipientPath).with(user(sender.getEmail())).with(csrf())
                        .contentType("application/json").content("{\"recipient\":{\"type\":\"SENDER\"}}"))
                .andExpect(status().isConflict());
    }

    @Test
    void cargoCentimetresKeepPrecisionAndOldMetresSurviveUnrelatedEdit() throws Exception {
        Scenario scenario = scenario("cargo-requests");
        scenario.body().putAll(Map.of("lengthM", "2.5", "widthM", "1.2", "heightM", "0.8"));
        String id = json.readTree(create(scenario.path(), sender, scenario.body())).get("id").asText();
        String path = "/api/cargo-requests/" + id;
        scenario.body().remove("lengthM");
        scenario.body().remove("widthM");
        scenario.body().remove("heightM");
        scenario.body().put("comment", "Changed comment only");
        update(path, scenario.body());
        mvc.perform(get(path)).andExpect(jsonPath("$.lengthM").value("2.5000"))
                .andExpect(jsonPath("$.widthM").value("1.2000"))
                .andExpect(jsonPath("$.heightM").value("0.8000"));
        scenario.body().put("size", Map.of("lengthCm", "250.55", "widthCm", "120", "heightCm", "80"));
        scenario.body().put("sizeChanged", true);
        update(path, scenario.body());
        mvc.perform(get(path)).andExpect(jsonPath("$.lengthM").value("2.5055"))
                .andExpect(jsonPath("$.dimensions").value("250.55 × 120 × 80 см"));
    }

    @Test
    void parcelLegacyTextIsRetainedUntilExplicitReplacementOrClear() throws Exception {
        Scenario scenario = scenario("parcel-orders");
        scenario.body().put("dimensions", "Folded item, original size description");
        String id = json.readTree(create(scenario.path(), sender, scenario.body())).get("id").asText();
        String path = "/api/parcel-orders/" + id;
        scenario.body().put("dimensions", "");
        scenario.body().put("size", Map.of());
        update(path, scenario.body());
        mvc.perform(get(path)).andExpect(jsonPath("$.dimensions").value("Folded item, original size description"));
        scenario.body().put("size", Map.of("lengthCm", "40", "widthCm", "30", "heightCm", "20"));
        scenario.body().put("sizeChanged", true);
        update(path, scenario.body());
        mvc.perform(get(path)).andExpect(jsonPath("$.size.lengthCm").value("40.00"));
        scenario.body().remove("size");
        update(path, scenario.body());
        mvc.perform(get(path)).andExpect(jsonPath("$.size").isEmpty()).andExpect(jsonPath("$.dimensions").isEmpty());
    }

    @Test
    void parcelDescriptionAndHandoverCommentAcceptOneThousandCharacters() throws Exception {
        String description = "я".repeat(1000);
        String comment = "к".repeat(1000);
        Scenario scenario = scenario("parcel-orders");
        scenario.body().put("description", description);
        scenario.body().put("recipient", Map.of("type", "SENDER", "handoverComment", comment));
        String id = json.readTree(create(scenario.path(), sender, scenario.body())).get("id").asText();
        String path = "/api/parcel-orders/" + id;
        mvc.perform(get(path)).andExpect(jsonPath("$.description").value(description));
        mvc.perform(get(path + "/recipient").with(user(sender.getEmail())))
                .andExpect(jsonPath("$.handoverComment").value(comment));

        scenario.body().put("description", "я".repeat(1001));
        expectInvalid(post(scenario.path()), scenario.body(), "description");
        expectInvalid(put(path), scenario.body(), "description");

        scenario.body().put("description", description);
        Map<String, Object> longComment = Map.of("type", "SENDER", "handoverComment", "к".repeat(1001));
        scenario.body().put("recipient", longComment);
        expectInvalid(post(scenario.path()), scenario.body(), "recipient.handoverComment");
        expectInvalid(put(path), scenario.body(), "recipient.handoverComment");
        expectInvalid(patch(path + "/recipient"), Map.of("recipient", longComment), "recipient.handoverComment");
        mvc.perform(get(path + "/recipient").with(user(sender.getEmail())))
                .andExpect(jsonPath("$.handoverComment").value(comment));

        scenario.body().put("recipient", Map.of("type", "SENDER", "handoverComment", ""));
        update(path, scenario.body());
        mvc.perform(get(path)).andExpect(jsonPath("$.description").value(description));
        mvc.perform(get(path + "/recipient").with(user(sender.getEmail())))
                .andExpect(jsonPath("$.handoverComment").isEmpty());
    }

    private Scenario scenario(String kind) throws Exception {
        Map<String, Object> point = Map.of("label", "Test", "latitude", 42.87, "longitude", 74.59,
                "localityKey", "shipment:" + UUID.randomUUID(), "localityName", "Бишкек");
        Map<String, Object> destination = new HashMap<>(point);
        destination.put("longitude", 74.69);
        Map<String, Object> body = new HashMap<>(Map.of("from", point, "to", destination,
                "departureAt", departure.toString(), "contactMethod", "CALL"));
        switch (kind) {
            case "cargo-requests" -> body.putAll(Map.of("cargoType", "Boxes", "vehicleType", "PORTER", "weightKg", 10, "budget", 1000));
            case "parcel-orders" -> body.putAll(Map.of("category", "BOX", "description", "Books", "weightKg", 10,
                    "date", departure.toLocalDate().toString(), "budget", 1000));
            case "parcel-requests" -> {
                body.putAll(Map.of("offeredSeats", 0, "allowsParcels", true, "parcelPriceNegotiable", true, "allowsBaggage", false, "allowsSmallCargo", true));
                String parent = json.readTree(create("/api/trips", driver, body)).get("id").asText();
                return new Scenario("/api/trips/" + parent + "/parcel-requests", new HashMap<>(Map.of("description", "Books")));
            }
            case "free-transport-requests" -> {
                body.putAll(Map.of("mode", "ROUTE", "availableFrom", departure.minusDays(1).toString(),
                        "availableUntil", departure.plusDays(1).toString(), "priceUnit", "PER_TRIP", "price", 1000, "allowsPets", true));
                String created = create("/api/free-transports", driver, body);
                String parent = json.readTree(created).get("id").asText();
                mvc.perform(get("/api/free-transports/" + parent)).andExpect(jsonPath("$.allowsPets").value(true));
                return new Scenario("/api/free-transports/" + parent + "/requests", new HashMap<>(Map.of(
                        "date", departure.toLocalDate().toString(), "description", "Books")));
            }
        }
        return new Scenario("/api/" + kind, body);
    }

    private void confirm(String kind, String id) throws Exception {
        switch (kind) {
            case "cargo-requests", "parcel-orders" -> {
                Map<String, Object> offer = Map.of("price", 900, "pickupAt", departure.toString());
                String offered = create("/api/" + kind + "/" + id + "/offers", driver, offer);
                String offerKind = kind.equals("cargo-requests") ? "cargo-offers" : "parcel-offers";
                String offerId = json.readTree(offered).get("id").asText();
                mvc.perform(post("/api/" + offerKind + "/" + offerId + "/accept")
                        .with(user(sender.getEmail())).with(csrf())).andExpect(status().isOk());
            }
            case "parcel-requests" -> {
                mvc.perform(post("/api/parcel-requests/" + id + "/quote").with(user(driver.getEmail())).with(csrf())
                        .contentType("application/json").content("{\"price\":900}")).andExpect(status().isOk());
                mvc.perform(post("/api/parcel-requests/" + id + "/accept").with(user(sender.getEmail())).with(csrf()))
                        .andExpect(status().isOk());
            }
            case "free-transport-requests" -> mvc.perform(post("/api/free-transport-requests/" + id + "/accept")
                    .with(user(driver.getEmail())).with(csrf())).andExpect(status().isOk());
        }
    }

    private String create(String path, User viewer, Map<String, Object> body) throws Exception {
        return mvc.perform(post(path).with(user(viewer.getEmail())).with(csrf())
                        .contentType("application/json").content(json.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    private void update(String path, Map<String, Object> body) throws Exception {
        mvc.perform(put(path).with(user(sender.getEmail())).with(csrf())
                        .contentType("application/json").content(json.writeValueAsString(body)))
                .andExpect(status().isOk());
        entities.flush();
        entities.clear();
    }

    private void expectInvalid(MockHttpServletRequestBuilder request, Object body, String field) throws Exception {
        mvc.perform(request.with(user(sender.getEmail())).with(csrf())
                        .contentType("application/json").content(json.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['" + field + "']").exists());
    }

    private Map<String, Object> receiver() {
        return Map.of("type", "OTHER", "name", NAME, "phone", "755123456", "phoneCountry", "KG");
    }

    private void assertPrivate(String body) {
        assertFalse(body.contains(NAME));
        assertFalse(body.contains(PHONE));
        assertFalse(body.contains("recipient"));
    }

    private User account(boolean isDriver) {
        User value = new User();
        value.setName(isDriver ? "Driver" : "Sender");
        value.setEmail("shipment-" + UUID.randomUUID() + "@test.local");
        value.setPassword("unused");
        value.setPhone("+996700123456");
        value.addRole(roles.findByRoleName(RoleName.CLIENT).orElseThrow());
        if (isDriver) value.addRole(roles.findByRoleName(RoleName.DRIVER).orElseThrow());
        value = users.saveAndFlush(value);
        if (isDriver) {
            Vehicle vehicle = new Vehicle();
            vehicle.setOwner(value); vehicle.setType("PORTER"); vehicle.setBrand("Test");
            vehicle.setModel("Test"); vehicle.setColor("White"); vehicle.setPassengerCapacity(2);
            vehicle.setLicensePlate("S" + UUID.randomUUID().toString().substring(0, 8));
            vehicle.setLoadCapacityKg(new BigDecimal("1000")); vehicle.setBodyType(BodyType.CLOSED);
            vehicles.saveAndFlush(vehicle);
        }
        return value;
    }

    private record Scenario(String path, Map<String, Object> body) {}
}