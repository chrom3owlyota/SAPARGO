package kg.attractor.sapargo;

import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.repository.RoleRepository;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class LicensePlateIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired VehicleRepository vehicles;
    @Autowired JdbcTemplate jdbc;

    private final List<UUID> testUsers = new ArrayList<>();

    @AfterEach
    void cleanup() {
        for (UUID id : testUsers) {
            jdbc.update("delete from vehicles where owner_id = ?", id);
            jdbc.update("delete from balance_operations where driver_id = ?", id);
            jdbc.update("delete from driver_balances where driver_id = ?", id);
            jdbc.update("delete from user_roles where user_id = ?", id);
            jdbc.update("delete from users where id = ?", id);
        }
    }

    @Test
    void rulesArePublic() throws Exception {
        mvc.perform(get("/api/license-plates/rules"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.regions[0]").value("01"))
                .andExpect(jsonPath("$.legacyRegions[1]").value("B"));
    }

    @Test
    void storesSupportedFormatsNormalized() throws Exception {
        String standard = TestPlates.random();
        String spaced = standard.substring(0, 2) + " " + standard.substring(2, 5) + " "
                + standard.substring(5).toLowerCase();
        create(account(), spaced).andExpect(status().isCreated())
                .andExpect(jsonPath("$.licensePlate").value(standard));

        String legal = standard.substring(0, 7);
        create(account(), legal.substring(0, 2) + "-" + legal.substring(2, 5) + "-" + legal.substring(5))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.licensePlate").value(legal));

        String legacy = "B" + standard.substring(2, 5) + "7" + "АВ";
        User owner = account();
        create(owner, legacy).andExpect(status().isCreated());
        assertEquals("B" + standard.substring(2, 5) + "7AB", vehicle(owner).getLicensePlate());
    }

    @Test
    void rejectsInvalidPlatesSentDirectlyToApi() throws Exception {
        User owner = account();
        for (Map.Entry<String, String> invalid : Map.of(
                "12 123 ABC", "license_plate_region",
                "01 123 AB#", "license_plate_format",
                "01 12 ABC", "license_plate_format",
                "01 123 ABCD", "license_plate_format").entrySet()) {
            create(owner, invalid.getKey()).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("validation_failed"))
                    .andExpect(jsonPath("$.fieldErrors.licensePlate").value(invalid.getValue()));
        }
        assertTrue(vehicles.findByOwner_Id(owner.getId()).isEmpty());
    }

    @Test
    void rejectsDuplicateRegardlessOfCaseAndSpaces() throws Exception {
        String plate = TestPlates.random();
        create(account(), plate).andExpect(status().isCreated());
        User second = account();
        create(second, plate.substring(0, 2) + " " + plate.substring(2, 5) + " " + plate.substring(5).toLowerCase())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("license_plate_taken"))
                .andExpect(jsonPath("$.fieldErrors.licensePlate").value("license_plate_taken"));
        assertTrue(vehicles.findByOwner_Id(second.getId()).isEmpty());
    }

    @Test
    void editingValidatesNewPlateAndKeepsUnchangedOne() throws Exception {
        User owner = account();
        String first = TestPlates.random();
        create(owner, first).andExpect(status().isCreated());

        String next = TestPlates.random();
        update(owner, next.toLowerCase(), "Синий").andExpect(status().isOk())
                .andExpect(jsonPath("$.licensePlate").value(next));
        update(owner, "99 123 ABC", "Синий").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.licensePlate").value("license_plate_region"));
        assertEquals(next, vehicle(owner).getLicensePlate());

        User other = account();
        create(other, first).andExpect(status().isCreated());
        update(owner, first, "Синий").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("license_plate_taken"));
        update(owner, next, "Зелёный").andExpect(status().isOk())
                .andExpect(jsonPath("$.color").value("Зелёный"));
    }

    @Test
    void savingWithoutChangingLegacyPlateIsAllowed() throws Exception {
        User owner = account();
        create(owner, TestPlates.random()).andExpect(status().isCreated());
        String legacy = "LEGACY" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        jdbc.update("update vehicles set license_plate = ? where owner_id = ?", legacy, owner.getId());

        update(owner, legacy.toLowerCase(), "Синий").andExpect(status().isOk())
                .andExpect(jsonPath("$.licensePlate").value(legacy))
                .andExpect(jsonPath("$.color").value("Синий"));
        update(owner, legacy + "1", "Синий").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.licensePlate").value("license_plate_format"));
    }

    private ResultActions create(User owner, String plate) throws Exception {
        return mvc.perform(json(post("/api/account/vehicle"), body(plate, "Белый")).with(user(owner.getEmail())));
    }

    private ResultActions update(User owner, String plate, String color) throws Exception {
        return mvc.perform(json(put("/api/account/vehicle"), body(plate, color)).with(user(owner.getEmail())));
    }

    private Vehicle vehicle(User owner) {
        return vehicles.findByOwner_Id(owner.getId()).orElseThrow();
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body) {
        return request.with(csrf()).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body));
    }

    private Map<String, Object> body(String plate, String color) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", VehicleType.CAR.name());
        body.put("brand", "Toyota");
        body.put("model", "Camry");
        body.put("licensePlate", plate);
        body.put("color", color);
        body.put("passengerCapacity", 4);
        return body;
    }

    private User account() {
        User user = new User();
        user.setName("Plate test");
        user.setEmail("plate-" + UUID.randomUUID() + "@example.com");
        user.setPassword("unused-test-hash");
        user.setPhone("+996700123456");
        user.addRole(roles.findByRoleName(RoleName.CLIENT).orElseThrow());
        user = users.saveAndFlush(user);
        testUsers.add(user.getId());
        return user;
    }
}
