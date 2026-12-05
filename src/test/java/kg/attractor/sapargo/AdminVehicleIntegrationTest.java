package kg.attractor.sapargo;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Sql("/db/reusable-demo-data.sql")
class AdminVehicleIntegrationTest {
    private static final String ADMIN = "client2@demo.test";
    private static final String DRIVER = "driver1@demo.test";
    private static final String CLIENT = "client1@demo.test";
    private static final String VEHICLE = "c30c5640-2a82-55f1-88ca-dd6d7daf3fab";
    private static final String DRIVER_ID = "ce644917-2810-58dc-bb37-c5d765d2b13d";
    private static final String TRIP = "ef6630bb-4f67-5f32-a1e5-3a76a5f0ebcc";
    private static final String BISHKEK = """
            {"label":"Бишкек","latitude":42.8746,"longitude":74.5698,"localityKey":"kg:bishkek","localityName":"Бишкек"}""";
    private static final String TOKMOK = """
            {"label":"Токмок","latitude":42.8421,"longitude":75.3015,"localityKey":"kg:tokmok","localityName":"Токмок"}""";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @PersistenceContext EntityManager entities;

    @BeforeEach
    void admin() {
        jdbc.update("delete from user_restrictions");
        jdbc.update("update vehicles set restricted_at = null, restricted_by_id = null, restriction_reason = null");
        jdbc.update("insert into user_roles(user_id,role_id) select u.id,r.id from users u cross join roles r "
                + "where u.email=? and r.role_name='ADMIN' on conflict do nothing", ADMIN);
        jdbc.update("update trips set status = 'PUBLISHED', removed_at = null where id = ?::uuid", TRIP);
    }

    @Test
    void administratorFindsVehicleByPlateAndOpensOwner() throws Exception {
        mvc.perform(get("/api/admin/vehicles").param("q", "01 777 sga").with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(VEHICLE))
                .andExpect(jsonPath("$.items[0].licensePlate").value("01777SGA"))
                .andExpect(jsonPath("$.items[0].owner.id").value(DRIVER_ID))
                .andExpect(jsonPath("$.items[0].restricted").value(false));
        mvc.perform(get("/api/admin/vehicles").param("q", "Водитель 1").param("type", "CAR")
                        .param("status", "ACTIVE").with(user(ADMIN).roles("ADMIN")))
                .andExpect(jsonPath("$.items[*].id", hasItem(VEHICLE)));
        mvc.perform(get("/api/admin/vehicles").param("status", "RESTRICTED").with(user(ADMIN).roles("ADMIN")))
                .andExpect(jsonPath("$.items[*].id", not(hasItem(VEHICLE))));
        mvc.perform(get("/api/admin/vehicles").param("status", "OTHER").with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/vehicles/{id}", VEHICLE).with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.brand").value("Toyota"))
                .andExpect(jsonPath("$.owner.email").value(DRIVER));
        mvc.perform(get("/api/admin/users/{id}", DRIVER_ID).with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/admin/vehicles").with(user(CLIENT))).andExpect(status().isForbidden());
    }

    @Test
    void driverSeesVehicleRestrictionInAccountAndNotifications() throws Exception {
        jdbc.update("delete from notifications where recipient_id = ?::uuid", DRIVER_ID);
        mvc.perform(get("/api/account").with(user(DRIVER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicleRestriction").doesNotExist());

        restrict("Документы на проверке").andExpect(status().isOk());
        entities.flush();
        entities.clear();
        mvc.perform(get("/api/account").with(user(DRIVER)))
                .andExpect(jsonPath("$.vehicleRestriction.reason").value("Документы на проверке"))
                .andExpect(jsonPath("$.vehicleRestriction.restrictedAt").exists());
        mvc.perform(get("/api/notifications").param("role", "DRIVER").with(user(DRIVER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].type").value("VEHICLE_RESTRICTED"))
                .andExpect(jsonPath("$.items[0].reason").value("Документы на проверке"))
                .andExpect(jsonPath("$.items[0].link").value("/profile.html#vehicle"));
        mvc.perform(get("/api/notifications").param("role", "CLIENT").with(user(DRIVER)))
                .andExpect(jsonPath("$.items[*].type", not(hasItem("VEHICLE_RESTRICTED"))));
        mvc.perform(get("/api/trips/{id}", TRIP))
                .andExpect(jsonPath("$.vehicle.restrictionReason").doesNotExist());

        mvc.perform(post("/api/admin/vehicles/{id}/restriction/lift", VEHICLE).with(user(ADMIN).roles("ADMIN"))
                        .with(csrf()).contentType("application/json").content("{\"reason\":\"Документы проверены\"}"))
                .andExpect(status().isOk());
        entities.flush();
        entities.clear();
        mvc.perform(get("/api/account").with(user(DRIVER)))
                .andExpect(jsonPath("$.vehicleRestriction").doesNotExist());
        mvc.perform(get("/api/notifications").param("role", "DRIVER").with(user(DRIVER)))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[0].type").value("VEHICLE_RESTRICTION_LIFTED"))
                .andExpect(jsonPath("$.items[0].reason").value("Документы проверены"));
    }

    @Test
    void restrictedVehicleCannotBeUsedAndBothActionsAreLogged() throws Exception {
        restrict(" ").andExpect(status().isBadRequest());
        restrict("Документы на проверке").andExpect(status().isOk())
                .andExpect(jsonPath("$.restricted").value(true))
                .andExpect(jsonPath("$.restrictionReason").value("Документы на проверке"))
                .andExpect(jsonPath("$.restrictedBy.name").exists());
        restrict("Повтор").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("vehicle_restriction_active"));

        createTrip().andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("vehicle_restricted"));
        createFreeTransport().andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("vehicle_restricted"));
        tripSearch().andExpect(jsonPath("$.items[*].id", not(hasItem(TRIP))));
        mvc.perform(get("/api/trips/{id}", TRIP)).andExpect(status().isOk())
                .andExpect(jsonPath("$.acceptingRequests").value(false));
        mvc.perform(post("/api/trips/{id}/passenger-requests", TRIP).with(user(CLIENT)).with(csrf()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("publication_closed"));

        mvc.perform(post("/api/admin/vehicles/{id}/restriction/lift", VEHICLE).with(user(ADMIN).roles("ADMIN"))
                        .with(csrf()).contentType("application/json").content("{\"reason\":\"Документы проверены\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.restricted").value(false));
        mvc.perform(post("/api/admin/vehicles/{id}/restriction/lift", VEHICLE).with(user(ADMIN).roles("ADMIN"))
                        .with(csrf()).contentType("application/json").content("{\"reason\":\"Повтор\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("vehicle_restriction_not_active"));

        tripSearch().andExpect(jsonPath("$.items[*].id", hasItem(TRIP)));
        createTrip().andExpect(status().isCreated());
        mvc.perform(get("/api/admin/actions").param("targetType", "VEHICLE").param("targetId", VEHICLE)
                        .with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[*].action", hasItem("VEHICLE_RESTRICTED")))
                .andExpect(jsonPath("$.items[*].action", hasItem("VEHICLE_RESTRICTION_LIFTED")))
                .andExpect(jsonPath("$.items[*].reason", hasItem("Документы на проверке")));
    }

    private ResultActions restrict(String reason) throws Exception {
        return mvc.perform(post("/api/admin/vehicles/{id}/restriction", VEHICLE).with(user(ADMIN).roles("ADMIN"))
                .with(csrf()).contentType("application/json").content("{\"reason\":\"" + reason + "\"}"));
    }

    private ResultActions tripSearch() throws Exception {
        return mvc.perform(get("/api/trips").param("fromLocalityKey", "kg:bishkek")
                .param("toLocalityKey", "kg:cholpon-ata").param("size", "50")).andExpect(status().isOk());
    }

    private ResultActions createTrip() throws Exception {
        return mvc.perform(post("/api/trips").with(user(DRIVER)).with(csrf()).contentType("application/json")
                .content("""
                        {"from":%s,"to":%s,"departureAt":"%s","offeredSeats":1,"pricePerPassenger":700,
                         "allowsParcels":false,"allowsBaggage":true,"contactMethod":"CALL"}"""
                        .formatted(BISHKEK, TOKMOK, departure(3))));
    }

    private ResultActions createFreeTransport() throws Exception {
        return mvc.perform(post("/api/free-transports").with(user(DRIVER)).with(csrf())
                .contentType("application/json").content("""
                        {"mode":"ROUTE","from":%s,"to":%s,"availableFrom":"%s","availableUntil":"%s",
                         "priceUnit":"PER_TRIP","price":3000,"contactMethod":"CALL"}"""
                        .formatted(BISHKEK, TOKMOK, departure(3), departure(5))));
    }

    private static String departure(int days) {
        return OffsetDateTime.now(ZoneOffset.ofHours(6)).plusDays(days).truncatedTo(ChronoUnit.MINUTES).toString();
    }
}
