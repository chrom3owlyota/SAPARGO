package kg.attractor.sapargo;

import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.UserRepository;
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

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ServiceVehicleCatalogIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired JdbcTemplate jdbc;

    private final List<UUID> testUsers = new ArrayList<>();
    private final String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();

    @AfterEach
    void cleanup() {
        for (UUID id : testUsers) {
            jdbc.update("delete from cargo_requests where client_id = ?", id);
            jdbc.update("delete from vehicles where owner_id = ?", id);
        }
        jdbc.update("delete from catalog_items where code like ?", "%" + suffix);
        for (UUID id : testUsers) {
            jdbc.update("update catalog_items set updated_by_id = null where updated_by_id = ?", id);
            jdbc.update("delete from admin_actions where admin_id = ?", id);
            jdbc.update("delete from user_roles where user_id = ?", id);
            jdbc.update("delete from balance_operations where driver_id = ?", id);
            jdbc.update("delete from driver_balances where driver_id = ?", id);
            jdbc.update("delete from users where id = ?", id);
        }
    }

    @Test
    void builtInValuesFromSpecificationAreAvailable() throws Exception {
        mvc.perform(get("/api/catalog").param("kind", "VEHICLE_TYPE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code", hasItem("TAXI")))
                .andExpect(jsonPath("$[*].code", hasItem("MINIBUS")))
                .andExpect(jsonPath("$[*].code", hasItem("BUS")))
                .andExpect(jsonPath("$[*].code", hasItem("VAN")))
                .andExpect(jsonPath("$[*].code", hasItem("SEMI_TRUCK")))
                .andExpect(jsonPath("$[*].code", hasItem("TOW_TRUCK")))
                .andExpect(jsonPath("$[*].code", hasItem("SPECIAL_EQUIPMENT")))
                .andExpect(jsonPath("$[*].code", hasItem("OTHER")))
                .andExpect(jsonPath("$[?(@.code == 'TAXI')].appliesTo[0]").value("PASSENGER"))
                .andExpect(jsonPath("$[?(@.code == 'SEMI_TRUCK')].appliesTo[0]").value("CARGO"))
                .andExpect(jsonPath("$[?(@.code == 'CAR')].maxPassengers").value(3))
                .andExpect(jsonPath("$[?(@.code == 'MINIVAN')].maxPassengers").value(6))
                .andExpect(jsonPath("$[?(@.code == 'TAXI')].maxPassengers").value(8))
                .andExpect(jsonPath("$[?(@.code == 'SEMI_TRUCK')].maxPassengers", contains(nullValue())));
        mvc.perform(get("/api/catalog").param("kind", "SERVICE_CATEGORY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code", hasItem("MOVING")))
                .andExpect(jsonPath("$[*].code", hasItem("COMMERCIAL_CARGO")))
                .andExpect(jsonPath("$[?(@.code == 'MOVING')].nameRu").value("Переезд"))
                .andExpect(jsonPath("$[?(@.code == 'MOVING')].nameKy").value("Көчүү"));
    }

    @Test
    void newCategoryWorksInPublicationsSearchAndAfterDisabling() throws Exception {
        User admin = account(RoleName.ADMIN);
        User client = account(RoleName.CLIENT);
        String type = "CRANE_" + suffix;
        String category = "FURNITURE_" + suffix;

        String typeId = id(create(admin, """
                {"kind":"VEHICLE_TYPE","code":"%s","nameRu":"Кран","nameKy":"Кран","sortOrder":95,"appliesTo":["CARGO"]}
                """.formatted(type)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.appliesTo", contains("CARGO"))));
        String categoryId = id(create(admin, """
                {"kind":"SERVICE_CATEGORY","code":"%s","nameRu":"Мебель","nameKy":"Эмерек","appliesTo":["CARGO","ANIMALS"]}
                """.formatted(category)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.appliesTo", contains("CARGO", "ANIMALS"))));
        create(admin, """
                {"kind":"VEHICLE_TYPE","code":"BOAT_%s","nameRu":"Лодка","nameKy":"Кайык","appliesTo":["ANIMALS"]}
                """.formatted(suffix)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.appliesTo").value("invalid"));

        mvc.perform(get("/api/catalog").param("kind", "VEHICLE_TYPE"))
                .andExpect(jsonPath("$[*].code", hasItem(type)));

        createCargo(client, "CAR", null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.vehicleType").value("invalid"));
        createCargo(client, type, "MISSING_" + suffix).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.serviceCategory").value("invalid"));
        String cargoId = id(createCargo(client, type, category).andExpect(status().isCreated())
                .andExpect(jsonPath("$.vehicleType").value(type))
                .andExpect(jsonPath("$.serviceCategory").value(category)));

        mvc.perform(get("/api/cargo-requests").param("fromLocalityKey", route("from"))
                        .param("vehicleType", type).param("serviceCategory", category))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id", hasItem(cargoId)));
        mvc.perform(get("/api/cargo-requests").param("fromLocalityKey", route("from"))
                        .param("serviceCategory", "MOVING"))
                .andExpect(jsonPath("$.items[*].id", not(hasItem(cargoId))));

        update(admin, typeId, "{\"appliesTo\":[\"PASSENGER\"]}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("catalog_applicability_locked"));
        update(admin, typeId, "{\"nameRu\":\"Автокран\",\"active\":false}").andExpect(status().isOk());
        update(admin, categoryId, "{\"active\":false}").andExpect(status().isOk());

        mvc.perform(get("/api/catalog").param("kind", "VEHICLE_TYPE"))
                .andExpect(jsonPath("$[*].code", not(hasItem(type))));
        mvc.perform(get("/api/catalog").param("kind", "VEHICLE_TYPE").param("includeInactive", "true"))
                .andExpect(jsonPath("$[?(@.code == '%s')].nameRu".formatted(type)).value("Автокран"))
                .andExpect(jsonPath("$[?(@.code == '%s')].active".formatted(type)).value(false));
        createCargo(client, type, null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.vehicleType").value("invalid"));
        createCargo(client, "PORTER", category).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.serviceCategory").value("invalid"));
        mvc.perform(get("/api/cargo-requests/{id}", cargoId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicleType").value(type))
                .andExpect(jsonPath("$.serviceCategory").value(category));
    }

    @Test
    void passengerVehicleTypeKeepsItsPassengerLimit() throws Exception {
        User admin = account(RoleName.ADMIN);
        String type = "SEDAN_" + suffix;
        create(admin, """
                {"kind":"VEHICLE_TYPE","code":"%s","nameRu":"Седан","nameKy":"Седан","appliesTo":["PASSENGER"],"maxPassengers":9}
                """.formatted(type)).andExpect(status().isBadRequest());
        String id = id(create(admin, """
                {"kind":"VEHICLE_TYPE","code":"%s","nameRu":"Седан","nameKy":"Седан","appliesTo":["PASSENGER"],"maxPassengers":4}
                """.formatted(type)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.maxPassengers").value(4)));
        update(admin, id, """
                {"maxPassengers":5}
                """).andExpect(status().isOk()).andExpect(jsonPath("$.maxPassengers").value(5));
        update(admin, id, """
                {"appliesTo":["CARGO"]}
                """).andExpect(status().isOk()).andExpect(jsonPath("$.maxPassengers").value(nullValue()));
        update(admin, id, """
                {"appliesTo":["PASSENGER"]}
                """).andExpect(status().isOk()).andExpect(jsonPath("$.maxPassengers").value(8));
    }

    @Test
    void vehicleUsesCatalogTypeAndItsApplicability() throws Exception {
        User admin = account(RoleName.ADMIN);
        User driver = account(RoleName.CLIENT);
        String type = "VAN_" + suffix;
        create(admin, """
                {"kind":"VEHICLE_TYPE","code":"%s","nameRu":"Микроавтобус","nameKy":"Микроавтобус","appliesTo":["PASSENGER"]}
                """.formatted(type)).andExpect(status().isCreated());

        addVehicle(driver, "UNKNOWN_" + suffix, null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.type").value("invalid"));
        addVehicle(driver, "SEMI_TRUCK", null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.loadCapacityKg").value("required"));
        addVehicle(driver, type, null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value(type));
    }

    private ResultActions createCargo(User client, String vehicleType, String serviceCategory) throws Exception {
        OffsetDateTime departure = OffsetDateTime.now(ZoneOffset.ofHours(6)).plusDays(2).truncatedTo(ChronoUnit.MINUTES);
        return mvc.perform(post("/api/cargo-requests").with(csrf()).with(as(client))
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"from":{"label":"Бишкек","latitude":42.87,"longitude":74.59,"localityKey":"%1$s","localityName":"Бишкек"},
                         "to":{"label":"Токмок","latitude":42.84,"longitude":75.29,"localityKey":"%2$s","localityName":"Токмок"},
                         "departureAt":"%3$s","vehicleType":"%4$s","cargoType":"Мебель","weightKg":"100",
                         "dimensions":"Шкаф","budget":"2500","comment":null,"serviceCategory":%5$s}
                        """.formatted(route("from"), route("to"), departure, vehicleType,
                        serviceCategory == null ? "null" : "\"" + serviceCategory + "\"")));
    }

    private ResultActions addVehicle(User owner, String type, String loadCapacity) throws Exception {
        return mvc.perform(post("/api/account/vehicle").with(csrf()).with(as(owner))
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"type":"%s","brand":"Mercedes","model":"Sprinter","licensePlate":"%s",
                         "color":"WHITE","passengerCapacity":12,"loadCapacityKg":%s,"bodyType":null}
                        """.formatted(type, TestPlates.random(), loadCapacity)));
    }

    private ResultActions create(User admin, String body) throws Exception {
        return mvc.perform(post("/api/admin/catalog").with(csrf()).with(as(admin))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions update(User admin, String id, String body) throws Exception {
        return mvc.perform(patch("/api/admin/catalog/{id}", id).with(csrf()).with(as(admin))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private String id(ResultActions result) throws Exception {
        return mapper.readTree(result.andReturn().getResponse().getContentAsString()).get("id").asText();
    }

    private String route(String side) {
        return "catalog-route:" + suffix + ":" + side;
    }

    private static RequestPostProcessor as(User user) {
        boolean admin = user.getRoles().stream().anyMatch(role -> role.getRoleName() == RoleName.ADMIN);
        return admin ? user(user.getEmail()).roles("ADMIN") : user(user.getEmail());
    }

    private User account(RoleName extraRole) {
        User user = new User();
        user.setName("Catalog " + extraRole);
        user.setEmail("service-vehicle-" + UUID.randomUUID() + "@example.com");
        user.setPassword("unused-test-hash");
        user.setPhone("+996700123456");
        user.addRole(roles.findByRoleName(RoleName.CLIENT).orElseThrow());
        if (extraRole != RoleName.CLIENT) user.addRole(roles.findByRoleName(extraRole).orElseThrow());
        user = users.saveAndFlush(user);
        testUsers.add(user.getId());
        return user;
    }
}
