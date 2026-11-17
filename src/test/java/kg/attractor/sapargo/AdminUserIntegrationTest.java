package kg.attractor.sapargo;

import kg.attractor.sapargo.config.AdminAccountInitializer;
import kg.attractor.sapargo.models.Role;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.BodyType;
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
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AdminUserIntegrationTest {
    private static final String PASSWORD = "admin-test-password";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired VehicleRepository vehicles;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired AdminAccountInitializer initializer;
    @Autowired JdbcTemplate jdbc;

    private final List<UUID> testUsers = new ArrayList<>();
    private final String marker = UUID.randomUUID().toString().substring(0, 8);

    @AfterEach
    void cleanup() {
        for (UUID id : testUsers) {
            jdbc.update("delete from vehicles where owner_id = ?", id);
            jdbc.update("delete from user_roles where user_id = ?", id);
            jdbc.update("delete from balance_operations where driver_id = ?", id);
            jdbc.update("delete from driver_balances where driver_id = ?", id);
            jdbc.update("delete from users where id = ?", id);
        }
        jdbc.update("delete from user_roles where user_id in (select id from users where email like ?)", "%" + marker + "%");
        jdbc.update("delete from users where email like ?", "%" + marker + "%");
    }

    @Test
    void roleFilterAndIdSearchApplyBeforePagination() throws Exception {
        User admin = account("Admin " + marker, null, RoleName.ADMIN);
        User driver = account("Участник " + marker, null, RoleName.DRIVER);
        account("Участник " + marker, null);
        mvc.perform(get("/api/admin/users").param("q", marker).param("role", "DRIVER")
                        .param("size", "1").with(user(admin.getEmail()).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(driver.getId().toString()));
        search(admin, driver.getId().toString())
                .andExpect(jsonPath("$.items[0].id").value(driver.getId().toString()));
    }

    @Test
    void searchFindsUsersByNameEmailAndPhoneDigits() throws Exception {
        User admin = account("Admin " + marker, "+996555000001", RoleName.ADMIN);
        User asan = account("Асан " + marker, "+996700123456");
        User bermet = account("Бермет " + marker, null);

        search(admin, "асан " + marker)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(asan.getId().toString()));
        search(admin, bermet.getEmail().toUpperCase())
                .andExpect(jsonPath("$.items[*].id", containsInAnyOrder(bermet.getId().toString())));
        search(admin, "700 12-34")
                .andExpect(jsonPath("$.items[*].id", hasItem(asan.getId().toString())))
                .andExpect(jsonPath("$.items[*].id", not(hasItem(bermet.getId().toString()))));
        search(admin, marker)
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.items[0].password").doesNotExist())
                .andExpect(content().string(not(containsString(PASSWORD))))
                .andExpect(content().string(not(containsString("$2a$"))));
        search(admin, "nobody-" + marker)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.items").isEmpty());
        search(admin, "%" + marker)
                .andExpect(jsonPath("$.totalElements").value(0));
        search(admin, "x".repeat(101))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
    }

    @Test
    void numbersInNamesAndEmailsDoNotMatchUnrelatedPhones() throws Exception {
        account("Водитель 12" + marker, null);
        account("Водитель 13" + marker, null);
        User admin = account("Admin " + marker, null, RoleName.ADMIN);
        User driver = account("Водитель 1 " + marker.replaceAll("[0-9]", "a"), null);
        driver.setEmail("driver1@" + marker.replaceAll("[0-9]", "a") + ".test");
        users.saveAndFlush(driver);
        User phoneClient = account("Другой клиент " + marker, "+996555000001");

        for (String query : List.of(driver.getEmail(), driver.getName())) {
            search(admin, query)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(1))
                    .andExpect(jsonPath("$.items[0].id").value(driver.getId().toString()));
        }
        search(admin, "missing1@example.test")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
        search(admin, "+996 (555) 000-001")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id", hasItem(phoneClient.getId().toString())))
                .andExpect(jsonPath("$.items[*].id", not(hasItem(driver.getId().toString()))));
        search(admin, "() - +")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void searchIsPagedNewestFirst() throws Exception {
        User admin = account("Admin " + marker, null, RoleName.ADMIN);
        User first = account("Page one " + marker, null);
        User second = account("Page two " + marker, null);
        jdbc.update("update users set created_at = ? where id = ?", OffsetDateTime.now().minusDays(2), first.getId());
        jdbc.update("update users set created_at = ? where id = ?", OffsetDateTime.now().minusDays(1), second.getId());

        page(admin, 0).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(admin.getId().toString()))
                .andExpect(jsonPath("$.totalElements").value(3));
        page(admin, 1).andExpect(jsonPath("$.items[0].id").value(second.getId().toString()));
        page(admin, 2).andExpect(jsonPath("$.items[0].id").value(first.getId().toString()));
        mvc.perform(get("/api/admin/users").param("size", "51").with(user(admin.getEmail()).roles("ADMIN")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void profileShowsVehicleOrNullAndDoesNotChangeData() throws Exception {
        User admin = account("Admin " + marker, null, RoleName.ADMIN);
        User driver = account("Driver " + marker, "+996700654321", RoleName.DRIVER);
        Vehicle vehicle = vehicle(driver);
        User client = account("Client " + marker, null);
        OffsetDateTime driverUpdated = users.findById(driver.getId()).orElseThrow().getUpdatedAt();
        OffsetDateTime vehicleUpdated = vehicles.findById(vehicle.getId()).orElseThrow().getUpdatedAt();

        mvc.perform(get("/api/admin/users/{id}", driver.getId()).with(user(admin.getEmail()).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(driver.getEmail()))
                .andExpect(jsonPath("$.phone").value("+996700654321"))
                .andExpect(jsonPath("$.language").value("ru"))
                .andExpect(jsonPath("$.roles", containsInAnyOrder("CLIENT", "DRIVER")))
                .andExpect(jsonPath("$.vehicle.type").value("PORTER"))
                .andExpect(jsonPath("$.vehicle.licensePlate").value(vehicle.getLicensePlate()))
                .andExpect(jsonPath("$.password").doesNotExist());
        mvc.perform(get("/api/admin/users/{id}", client.getId()).with(user(admin.getEmail()).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicle").isEmpty());
        mvc.perform(get("/api/admin/users").param("q", "driver " + marker).with(user(admin.getEmail()).roles("ADMIN")))
                .andExpect(jsonPath("$.items[0].hasVehicle").value(true));
        mvc.perform(get("/api/admin/users/{id}", UUID.randomUUID()).with(user(admin.getEmail()).roles("ADMIN")))
                .andExpect(status().isNotFound());

        assertEquals(driverUpdated.toInstant(), users.findById(driver.getId()).orElseThrow().getUpdatedAt().toInstant());
        assertEquals(vehicleUpdated.toInstant(), vehicles.findById(vehicle.getId()).orElseThrow().getUpdatedAt().toInstant());
    }

    @Test
    void initializerGrantsAdminOnceAndRoleWorksAfterRealLogin() throws Exception {
        User future = account("Future admin " + marker, null, RoleName.DRIVER);
        MockHttpSession before = login(future);
        mvc.perform(get("/api/admin/users").session(before)).andExpect(status().isForbidden());

        assertTrue(initializer.grantAdmin(" " + future.getEmail().toUpperCase() + " "));
        assertTrue(initializer.grantAdmin(future.getEmail()));
        assertFalse(initializer.grantAdmin("missing-" + marker + "@example.com"));
        assertFalse(initializer.grantAdmin(""));

        assertEquals(1, jdbc.queryForObject("""
                select count(*) from user_roles ur join roles r on r.id = ur.role_id
                where ur.user_id = ? and r.role_name = 'ADMIN'
                """, Integer.class, future.getId()));
        assertEquals(List.of("ADMIN", "CLIENT", "DRIVER"), jdbc.queryForList("""
                select r.role_name from user_roles ur join roles r on r.id = ur.role_id
                where ur.user_id = ? order by r.role_name
                """, String.class, future.getId()));

        MockHttpSession after = login(future);
        mvc.perform(get("/api/admin/users").param("q", marker).session(after))
                .andExpect(status().isOk());
        mvc.perform(get("/admin.html").session(after)).andExpect(status().isOk());
        mvc.perform(get("/api/account").session(after))
                .andExpect(jsonPath("$.roles", hasItem("ADMIN")));
    }

    @Test
    void registrationCannotRequestAdminRole() throws Exception {
        String email = "register-" + marker + "@example.com";
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", "Registered " + marker);
        body.put("email", email);
        body.put("password", PASSWORD);
        body.put("passwordConfirmation", PASSWORD);
        body.put("language", "ru");
        body.put("roles", List.of("ADMIN"));
        body.put("role", "ADMIN");
        mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(body)));

        List<String> assigned = jdbc.queryForList("""
                select r.role_name from user_roles ur join roles r on r.id = ur.role_id
                join users u on u.id = ur.user_id where lower(u.email) = lower(?)
                """, String.class, email);
        assertFalse(assigned.contains("ADMIN"));
    }

    @Test
    void regularUserCannotOpenAdminData() throws Exception {
        User client = account("Client " + marker, null);
        mvc.perform(get("/api/admin/users").with(user(client.getEmail()).roles("CLIENT")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/users/{id}", client.getId()).with(user(client.getEmail()).roles("CLIENT")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/admin.html").with(user(client.getEmail()).roles("CLIENT")))
                .andExpect(status().is3xxRedirection());
    }

    private ResultActions search(User admin, String query) throws Exception {
        return mvc.perform(get("/api/admin/users").param("q", query).with(user(admin.getEmail()).roles("ADMIN")));
    }

    private ResultActions page(User admin, int page) throws Exception {
        return mvc.perform(get("/api/admin/users").param("q", marker).param("page", String.valueOf(page))
                .param("size", "1").with(user(admin.getEmail()).roles("ADMIN")));
    }

    private MockHttpSession login(User account) throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("email", account.getEmail()).param("password", PASSWORD))
                .andExpect(status().isNoContent())
                .andReturn().getRequest().getSession(false);
    }

    private Vehicle vehicle(User owner) {
        Vehicle vehicle = new Vehicle();
        vehicle.setOwner(owner);
        vehicle.setType(VehicleType.PORTER);
        vehicle.setBrand("Hyundai");
        vehicle.setModel("Porter");
        vehicle.setColor("White");
        vehicle.setLicensePlate("A" + marker.toUpperCase());
        vehicle.setPassengerCapacity(2);
        vehicle.setLoadCapacityKg(new BigDecimal("1000.000"));
        vehicle.setBodyType(BodyType.OPEN);
        return vehicles.saveAndFlush(vehicle);
    }

    private User account(String name, String phone, RoleName... extraRoles) {
        User user = new User();
        user.setName(name);
        user.setEmail("admin-test-" + UUID.randomUUID() + "-" + marker + "@example.com");
        user.setPassword(passwordEncoder.encode(PASSWORD));
        user.setPhone(phone);
        user.addRole(roles.findByRoleName(RoleName.CLIENT).orElseThrow());
        for (RoleName roleName : extraRoles) {
            Role role = roles.findByRoleName(roleName).orElseThrow();
            user.addRole(role);
        }
        user = users.saveAndFlush(user);
        testUsers.add(user.getId());
        return user;
    }
}
