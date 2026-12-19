package kg.attractor.sapargo;

import jakarta.persistence.EntityManager;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AnimalRecipientIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired VehicleRepository vehicles;
    @Autowired CargoRequestRepository requests;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager entities;
    private User sender, driver, other;
    private final String key = "recipient:" + UUID.randomUUID();
    private static final String NAME = "Private recipient name";
    private static final String PHONE = "+996755123456";
    private static final String COMMENT = "Private handover instructions";

    @BeforeEach
    void prepare() {
        sender = account(false);
        driver = account(true);
        other = account(true);
    }

    @Test
    void storesOtherRecipientAndKeepsEveryPublicRepresentationPrivate() throws Exception {
        UUID id = create(otherRecipient());
        CargoRequest stored = requests.findById(id).orElseThrow();
        assertEquals(AnimalRecipientType.OTHER, stored.getRecipientType());
        assertEquals(NAME, stored.getRecipientName());
        assertEquals(PHONE, stored.getRecipientPhone());
        assertEquals(COMMENT, stored.getHandoverComment());
        mvc.perform(get(path(id)).with(user(sender.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value(NAME))
                .andExpect(jsonPath("$.phone").value(PHONE)).andExpect(jsonPath("$.editable").value(true));
        for (String url : List.of("/api/animal-requests/" + id, "/api/cargo-requests/" + id,
                "/api/animal-requests?fromLocalityKey=" + key,
                "/api/cargo-requests?fromLocalityKey=" + key)) {
            String body = mvc.perform(get(url)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertPrivate(body);
            String signedIn = mvc.perform(get(url).with(user(other.getEmail())))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertPrivate(signedIn);
        }
        assertPrivate(mvc.perform(get("/api/my/animal-requests").with(user(sender.getEmail())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    @Test
    void selectedDriverGetsRecipientButPendingAndOtherDriversDoNot() throws Exception {
        var input = body(otherRecipient());
        input.put("contactMethod", "TELEGRAM");
        input.put("telegramContact", "https://t.me/demo_sender");
        String created = mvc.perform(post("/api/animal-requests").with(user(sender.getEmail())).with(csrf())
                        .contentType("application/json").content(json.writeValueAsString(input)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.contactMethod").value("TELEGRAM"))
                .andExpect(jsonPath("$.telegramContact").doesNotExist()).andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(json.readTree(created).get("id").asText());
        String publicView = mvc.perform(get("/api/animal-requests/" + id)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertFalse(publicView.contains("demo_sender"));
        UUID selected = offer(id, driver);
        UUID rejected = offer(id, other);
        mvc.perform(get(path(id)).with(user(driver.getEmail()))).andExpect(status().isNotFound());
        mvc.perform(get("/api/cargo-offers/" + selected + "/contacts").with(user(driver.getEmail())))
                .andExpect(status().isConflict());
        accept(selected);
        mvc.perform(get(path(id)).with(user(driver.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value(NAME))
                .andExpect(jsonPath("$.editable").value(false));
        mvc.perform(get(path(id)).with(user(other.getEmail()))).andExpect(status().isNotFound());
        for (User viewer : List.of(sender, driver)) {
            mvc.perform(get("/api/cargo-offers/" + selected + "/contacts").with(user(viewer.getEmail())))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.client.id").value(sender.getId().toString()))
                    .andExpect(jsonPath("$.client.telegramContact").value("@demo_sender"))
                    .andExpect(jsonPath("$.client.contactMethod").value("TELEGRAM"))
                    .andExpect(jsonPath("$.recipient.phone").value(PHONE))
                    .andExpect(jsonPath("$.recipient.handoverComment").value(COMMENT));
        }
        mvc.perform(get("/api/cargo-offers/" + rejected + "/contacts").with(user(other.getEmail())))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/cargo-offers/" + selected + "/contacts").with(user(other.getEmail())))
                .andExpect(status().isNotFound());
    }

    @Test
    void permitsOwnerEditsBeforeSelectionAndFreezesThemAfterwards() throws Exception {
        UUID id = create(null);
        UUID selected = offer(id, driver);
        patchRecipient(id, sender, otherRecipient(), 200);
        assertEquals(PHONE, requests.findById(id).orElseThrow().getRecipientPhone());
        accept(selected);
        patchRecipient(id, sender, Map.of("type", "SENDER"), 409);
        mvc.perform(get(path(id)).with(user(sender.getEmail())))
                .andExpect(jsonPath("$.type").value("OTHER")).andExpect(jsonPath("$.editable").value(false));
        assertEquals(PHONE, requests.findById(id).orElseThrow().getRecipientPhone());
        String body = json.writeValueAsString(Map.of("recipient", Map.of("type", "SENDER")));
        mvc.perform(patch(path(id)).with(user(sender.getEmail())).with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("recipient_edit_closed"));
    }

    @Test
    void validatesBothCreateAndUpdateWithoutChangingStoredData() throws Exception {
        UUID id = create(otherRecipient());
        List<Map<String, Object>> invalid = List.of(
                Map.of("type", "OTHER", "name", " ", "phone", "755123456", "phoneCountry", "KG"),
                Map.of("type", "OTHER", "name", NAME, "phone", "75512345", "phoneCountry", "KG"),
                Map.of("type", "OTHER", "name", NAME, "phone", "+998912345678", "phoneCountry", "KG"),
                Map.of("type", "OTHER", "name", NAME, "phone", "755123456", "phoneCountry", "US"),
                Map.of("type", "OTHER", "name", NAME, "phone", "755123456"),
                Map.of("type", "OTHER", "name", "x".repeat(101), "phone", PHONE, "phoneCountry", "KG"),
                Map.of("type", "SENDER", "handoverComment", "x".repeat(1001)),
                Map.of("type", "UNKNOWN"), Map.of());
        for (Map<String, Object> value : invalid) {
            long before = requests.count();
            mvc.perform(post("/api/animal-requests").with(user(sender.getEmail())).with(csrf())
                            .contentType("application/json").content(json.writeValueAsString(body(value))))
                    .andExpect(status().isBadRequest());
            assertEquals(before, requests.count());
            patchRecipient(id, sender, value, 400);
            assertEquals(NAME, requests.findById(id).orElseThrow().getRecipientName());
            assertEquals(PHONE, requests.findById(id).orElseThrow().getRecipientPhone());
        }
        mvc.perform(patch(path(id)).with(user(sender.getEmail())).with(csrf())
                        .contentType("application/json").content("{\"recipient\":null}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void enforcesAuthenticationCsrfOwnershipAndAnimalRequestType() throws Exception {
        UUID id = create(otherRecipient());
        mvc.perform(get(path(id))).andExpect(status().isUnauthorized());
        mvc.perform(get(path(id)).with(user(other.getEmail()))).andExpect(status().isNotFound());
        mvc.perform(get(path(id)).with(user(other.getEmail()).roles("ADMIN"))).andExpect(status().isNotFound());
        String payload = json.writeValueAsString(Map.of("recipient", Map.of("type", "SENDER")));
        mvc.perform(patch(path(id)).with(csrf()).contentType("application/json").content(payload))
                .andExpect(status().isUnauthorized());
        mvc.perform(patch(path(id)).with(user(sender.getEmail())).contentType("application/json").content(payload))
                .andExpect(status().isForbidden());
        patchRecipient(id, other, Map.of("type", "SENDER"), 404);
        jdbc.update("update cargo_requests set request_type='CARGO', animal_type=null, animal_count=null, "
                + "cargo_type='Boxes', weight_kg=1, dimensions='1x1', recipient_type=null, recipient_name=null, "
                + "recipient_phone=null, handover_comment=null where id=?", id);
        entities.clear();
        mvc.perform(get(path(id)).with(user(sender.getEmail()))).andExpect(status().isNotFound());
        patchRecipient(id, sender, Map.of("type", "SENDER"), 404);
    }

    @Test
    void oldRequestsRemainUnspecifiedAndCanBeFilledBeforeSelection() throws Exception {
        UUID id = create(null);
        jdbc.update("update cargo_requests set recipient_type=null, recipient_name=null, recipient_phone=null, handover_comment=null where id=?", id);
        entities.clear();
        mvc.perform(get("/api/animal-requests/" + id)).andExpect(status().isOk());
        mvc.perform(get(path(id)).with(user(sender.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.type").isEmpty())
                .andExpect(jsonPath("$.name").isEmpty()).andExpect(jsonPath("$.editable").value(true));
        patchRecipient(id, sender, otherRecipient(), 200);
        assertEquals(PHONE, requests.findById(id).orElseThrow().getRecipientPhone());
    }

    @Test
    void oldBookedRequestsDoNotInventRecipientAndStayLocked() throws Exception {
        UUID id = create(null);
        jdbc.update("update cargo_requests set recipient_type=null, recipient_name=null, recipient_phone=null, handover_comment=null where id=?", id);
        entities.clear();
        UUID selected = offer(id, driver);
        accept(selected);
        mvc.perform(get("/api/cargo-offers/" + selected + "/contacts").with(user(driver.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.recipient.type").isEmpty())
                .andExpect(jsonPath("$.recipient.phone").isEmpty());
        patchRecipient(id, sender, otherRecipient(), 409);
    }

    @Test
    void senderChoiceUsesSnapshotAndDiscardsOtherPersonFields() throws Exception {
        UUID id = create(Map.of("type", "SENDER", "name", "Spoofed", "phone", "+12025550123", "handoverComment", " Bring a carrier "));
        mvc.perform(get(path(id)).with(user(sender.getEmail())))
                .andExpect(jsonPath("$.name").value(sender.getName()))
                .andExpect(jsonPath("$.phone").value(sender.getPhone()))
                .andExpect(jsonPath("$.handoverComment").value("Bring a carrier"));
        UUID selected = offer(id, driver);
        accept(selected);
        jdbc.update("update users set name='Changed profile', phone='+996700999999' where id=?", sender.getId());
        entities.clear();
        mvc.perform(get(path(id)).with(user(driver.getEmail())))
                .andExpect(jsonPath("$.name").value("Sender snapshot"))
                .andExpect(jsonPath("$.phone").value("+996700123456"));
    }

    @Test
    void changingOtherToSenderReplacesOldContacts() throws Exception {
        UUID id = create(otherRecipient());
        patchRecipient(id, sender, Map.of("type", "SENDER"), 200);
        CargoRequest stored = requests.findById(id).orElseThrow();
        assertEquals(AnimalRecipientType.SENDER, stored.getRecipientType());
        assertEquals(sender.getName(), stored.getRecipientName());
        assertEquals(sender.getPhone(), stored.getRecipientPhone());
        assertNull(stored.getHandoverComment());
    }

    @Test
    void cancelledAndExpiredRequestsCannotBeEditedAndCancellationRevokesDriverAccess() throws Exception {
        UUID id = create(otherRecipient());
        UUID selected = offer(id, driver);
        accept(selected);
        mvc.perform(post("/api/animal-requests/" + id + "/cancel").with(user(sender.getEmail())).with(csrf()))
                .andExpect(status().isOk());
        patchRecipient(id, sender, Map.of("type", "SENDER"), 409);
        mvc.perform(get(path(id)).with(user(driver.getEmail()))).andExpect(status().isNotFound());
        mvc.perform(get("/api/cargo-offers/" + selected + "/contacts").with(user(driver.getEmail())))
                .andExpect(status().isConflict());
        UUID expired = create(null);
        jdbc.update("update cargo_requests set departure_at=now()-interval '1 hour' where id=?", expired);
        entities.clear();
        patchRecipient(expired, sender, otherRecipient(), 409);
    }

    @Test
    void completedOrderRetainsContactsButDoesNotAllowEditing() throws Exception {
        UUID id = create(otherRecipient());
        UUID selected = offer(id, driver);
        accept(selected);
        Departures.reach(jdbc);
        entities.clear();
        mvc.perform(post("/api/animal-requests/" + id + "/complete").with(user(driver.getEmail())).with(csrf()))
                .andExpect(status().isOk());
        mvc.perform(get(path(id)).with(user(driver.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.phone").value(PHONE))
                .andExpect(jsonPath("$.editable").value(false));
        patchRecipient(id, sender, Map.of("type", "SENDER"), 409);
    }

    private UUID create(Map<String, Object> recipient) throws Exception {
        String text = mvc.perform(post("/api/animal-requests").with(user(sender.getEmail())).with(csrf())
                        .contentType("application/json").content(json.writeValueAsString(body(recipient))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        assertPrivate(text);
        return UUID.fromString(json.readTree(text).get("id").asText());
    }

    private static Map<String, Object> destination(Map<String, Object> point) {
        Map<String, Object> destination = new HashMap<>(point);
        destination.put("longitude", 74.69);
        return destination;
    }

    private Map<String, Object> body(Map<String, Object> recipient) {
        Map<String, Object> point = Map.of("label", "Test", "latitude", 42.87, "longitude", 74.59, "localityKey", key, "localityName", "Бишкек");
        Map<String, Object> body = new HashMap<>(Map.of("from", point, "to", destination(point), "departureAt", OffsetDateTime.now(ZoneOffset.ofHours(6)).plusDays(2).toString(),
                "animalType", "SHEEP", "animalCount", 1, "vehicleType", "PORTER", "budget", 1000));
        if (recipient != null) body.put("recipient", recipient);
        return body;
    }

    @Test
    void animalCountUsesSameRangeOnCreationAndOwnerEdit() throws Exception {
        UUID id = create(null);
        String path = "/api/animal-requests/" + id + "/count";
        for (Number count : List.of(1, 10_000, 0, -1, 1.5, 10_001, 2147483648L)) {
            boolean valid = count.equals(1) || count.equals(10_000);
            var payload = body(null);
            payload.put("animalCount", count);
            mvc.perform(post("/api/animal-requests").with(user(sender.getEmail())).with(csrf())
                            .contentType("application/json").content(json.writeValueAsString(payload)))
                    .andExpect(status().is(valid ? 201 : 400));
            mvc.perform(patch(path).with(user(sender.getEmail())).with(csrf())
                            .contentType("application/json").content(json.writeValueAsString(Map.of("animalCount", count))))
                    .andExpect(status().is(valid ? 204 : 400));
        }
        mvc.perform(get("/api/animal-requests/" + id)).andExpect(jsonPath("$.animalCount").value(10_000));
        mvc.perform(patch(path).with(user(other.getEmail())).with(csrf()).contentType("application/json")
                .content("{\"animalCount\":2}")).andExpect(status().isNotFound());
        accept(offer(id, driver));
        mvc.perform(patch(path).with(user(sender.getEmail())).with(csrf()).contentType("application/json")
                .content("{\"animalCount\":2}")).andExpect(status().isConflict());
    }

    @Test
    void rideTelegramIsScopedToThePublicationAndItsParticipants() throws Exception {
        var payload = body(null);
        for (String key : List.of("animalType", "animalCount", "vehicleType", "budget")) payload.remove(key);
        payload.putAll(Map.of("passengers", 1, "priceNegotiable", true, "baggage", false, "contactMethod", "TELEGRAM",
                "telegramContact", "https://t.me/first_contact"));
        String phone = sender.getPhone();
        String created = mvc.perform(post("/api/ride-requests").with(user(sender.getEmail())).with(csrf())
                        .contentType("application/json").content(json.writeValueAsString(payload)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id = json.readTree(created).get("id").asText();
        String path = "/api/ride-requests/" + id;
        String contactPath = path + "/telegram-contact";
        mvc.perform(get(contactPath).with(user(sender.getEmail()))).andExpect(jsonPath("$.telegramContact").value("@first_contact"));
        mvc.perform(get(contactPath).with(user(other.getEmail()))).andExpect(status().isNotFound());
        mvc.perform(patch(contactPath).with(user(other.getEmail())).with(csrf()).contentType("application/json")
                .content("{\"telegramContact\":\"@another_user\"}")).andExpect(status().isNotFound());
        for (String invalid : List.of("bad name", "https://example.org/other", "t.me/a/b", "")) {
            mvc.perform(patch(contactPath).with(user(sender.getEmail())).with(csrf()).contentType("application/json")
                    .content(json.writeValueAsString(Map.of("telegramContact", invalid)))).andExpect(status().isBadRequest());
        }
        mvc.perform(patch(contactPath).with(user(sender.getEmail())).with(csrf()).contentType("application/json")
                        .content("{\"telegramContact\":\"t.me/new_contact\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.telegramContact").value("@new_contact"));
        entities.flush();
        entities.clear();
        mvc.perform(get(contactPath).with(user(sender.getEmail()))).andExpect(jsonPath("$.telegramContact").value("@new_contact"));
        mvc.perform(get(path)).andExpect(jsonPath("$.telegramContact").doesNotExist());
        assertEquals(phone, users.findById(sender.getId()).orElseThrow().getPhone());
    }

    @Test
    void animalTelegramIsReturnedToOwnerAndKeptWhenEditOmitsIt() throws Exception {
        var payload = body(null);
        payload.putAll(Map.of("contactMethod", "TELEGRAM", "telegramContact", "t.me/first_contact"));
        String created = mvc.perform(post("/api/animal-requests").with(user(sender.getEmail())).with(csrf())
                        .contentType("application/json").content(json.writeValueAsString(payload)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id = json.readTree(created).get("id").asText();
        String path = "/api/animal-requests/" + id;
        String contactPath = path + "/telegram-contact";
        mvc.perform(get(contactPath).with(user(sender.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.telegramContact").value("@first_contact"));
        mvc.perform(get(contactPath).with(user(other.getEmail()))).andExpect(status().isNotFound());
        mvc.perform(get("/api/cargo-requests/" + id + "/telegram-contact").with(user(sender.getEmail())))
                .andExpect(status().isNotFound());

        payload.remove("telegramContact");
        payload.put("budget", 1500);
        mvc.perform(put(path).with(user(sender.getEmail())).with(csrf()).contentType("application/json")
                .content(json.writeValueAsString(payload))).andExpect(status().isOk());
        entities.flush();
        entities.clear();
        mvc.perform(get(contactPath).with(user(sender.getEmail())))
                .andExpect(jsonPath("$.telegramContact").value("@first_contact"));

        payload.put("telegramContact", "@second_contact");
        mvc.perform(put(path).with(user(sender.getEmail())).with(csrf()).contentType("application/json")
                .content(json.writeValueAsString(payload))).andExpect(status().isOk());
        mvc.perform(get(contactPath).with(user(sender.getEmail())))
                .andExpect(jsonPath("$.telegramContact").value("@second_contact"));

        payload.put("contactMethod", "CALL");
        payload.remove("telegramContact");
        mvc.perform(put(path).with(user(sender.getEmail())).with(csrf()).contentType("application/json")
                .content(json.writeValueAsString(payload))).andExpect(status().isOk());
        mvc.perform(get(contactPath).with(user(sender.getEmail()))).andExpect(status().isNotFound());
    }

    @Test
    void animalRequestsAcceptOnlyVehicleTypesForAnimals() throws Exception {
        for (String suitable : List.of("CAR", "MINIVAN", "PORTER", "GAZELLE", "TRUCK", "VAN", "SEMI_TRUCK")) {
            mvc.perform(get("/api/catalog").param("kind", "VEHICLE_TYPE"))
                    .andExpect(jsonPath("$[?(@.code == '" + suitable + "')].appliesTo[*]", hasItem("ANIMALS")));
        }
        for (String unsuitable : List.of("TOW_TRUCK", "SPECIAL_EQUIPMENT", "BUS", "OTHER")) {
            mvc.perform(get("/api/catalog").param("kind", "VEHICLE_TYPE"))
                    .andExpect(jsonPath("$[?(@.code == '" + unsuitable + "')].appliesTo[*]", not(hasItem("ANIMALS"))));
            var payload = body(null);
            payload.put("vehicleType", unsuitable);
            mvc.perform(post("/api/animal-requests").with(user(sender.getEmail())).with(csrf())
                            .contentType("application/json").content(json.writeValueAsString(payload)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors.vehicleType").value("invalid"));
        }
        var byCar = body(null);
        byCar.put("vehicleType", "CAR");
        mvc.perform(post("/api/animal-requests").with(user(sender.getEmail())).with(csrf())
                        .contentType("application/json").content(json.writeValueAsString(byCar)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vehicleType").value("CAR"));

        UUID id = create(null);
        String path = "/api/animal-requests/" + id;
        var payload = body(null);
        payload.put("vehicleType", "TOW_TRUCK");
        mvc.perform(put(path).with(user(sender.getEmail())).with(csrf()).contentType("application/json")
                .content(json.writeValueAsString(payload))).andExpect(status().isBadRequest());

        entities.flush();
        entities.clear();
        jdbc.update("update cargo_requests set vehicle_type = 'TOW_TRUCK' where id = ?", id);
        payload.put("budget", 1200);
        mvc.perform(put(path).with(user(sender.getEmail())).with(csrf()).contentType("application/json")
                        .content(json.writeValueAsString(payload)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.vehicleType").value("TOW_TRUCK"));
    }

    @Test
    void rideTelegramIsKeptWhenEditOmitsIt() throws Exception {
        var payload = body(null);
        for (String key : List.of("animalType", "animalCount", "vehicleType", "budget")) payload.remove(key);
        payload.putAll(Map.of("passengers", 1, "priceNegotiable", true, "baggage", false, "contactMethod", "TELEGRAM",
                "telegramContact", "@ride_contact"));
        String created = mvc.perform(post("/api/ride-requests").with(user(sender.getEmail())).with(csrf())
                        .contentType("application/json").content(json.writeValueAsString(payload)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String path = "/api/ride-requests/" + json.readTree(created).get("id").asText();
        payload.remove("telegramContact");
        payload.put("comment", "Другой комментарий");
        mvc.perform(put(path).with(user(sender.getEmail())).with(csrf()).contentType("application/json")
                .content(json.writeValueAsString(payload))).andExpect(status().isOk());
        entities.flush();
        entities.clear();
        mvc.perform(get(path + "/telegram-contact").with(user(sender.getEmail())))
                .andExpect(jsonPath("$.telegramContact").value("@ride_contact"));
    }

    private Map<String, Object> otherRecipient() {
        return Map.of("type", "OTHER", "name", " " + NAME + " ", "phone", "755 123-456", "phoneCountry", "KG", "handoverComment", " " + COMMENT + " ");
    }

    private void patchRecipient(UUID id, User viewer, Map<String, Object> value, int status) throws Exception {
        mvc.perform(patch(path(id)).with(user(viewer.getEmail())).with(csrf()).contentType("application/json")
                        .content(json.writeValueAsString(Map.of("recipient", value))))
                .andExpect(status().is(status));
    }

    private UUID offer(UUID id, User viewer) throws Exception {
        String text = mvc.perform(post("/api/cargo-requests/" + id + "/offers").with(user(viewer.getEmail())).with(csrf())
                        .contentType("application/json").content("{\"price\":900}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(json.readTree(text).get("id").asText());
    }

    private void accept(UUID id) throws Exception {
        mvc.perform(post("/api/cargo-offers/" + id + "/accept").with(user(sender.getEmail())).with(csrf()))
                .andExpect(status().isOk());
    }

    private String path(UUID id) { return "/api/animal-requests/" + id + "/recipient"; }

    private void assertPrivate(String payload) {
        assertFalse(payload.contains(NAME));
        assertFalse(payload.contains(PHONE));
        assertFalse(payload.contains(COMMENT));
        assertFalse(payload.contains("handoverComment"));
        assertFalse(payload.contains("recipientPhone"));
    }

    private User account(boolean driverRole) {
        User value = new User();
        value.setName(driverRole ? "Driver" : "Sender snapshot");
        value.setEmail("recipient-" + UUID.randomUUID() + "@test.local");
        value.setPassword("unused");
        value.setPhone("+996700123456");
        value.addRole(roles.findByRoleName(RoleName.CLIENT).orElseThrow());
        if (driverRole) value.addRole(roles.findByRoleName(RoleName.DRIVER).orElseThrow());
        value = users.saveAndFlush(value);
        if (driverRole) {
            Vehicle vehicle = new Vehicle();
            vehicle.setOwner(value); vehicle.setType("PORTER"); vehicle.setBrand("Test");
            vehicle.setModel("Test"); vehicle.setColor("White"); vehicle.setPassengerCapacity(2);
            vehicle.setLicensePlate("R" + UUID.randomUUID().toString().substring(0, 8));
            vehicle.setLoadCapacityKg(new BigDecimal("1000")); vehicle.setBodyType(BodyType.CLOSED);
            vehicle.setSupportsAnimalTransport(true); vehicles.saveAndFlush(vehicle);
        }
        return value;
    }
}
