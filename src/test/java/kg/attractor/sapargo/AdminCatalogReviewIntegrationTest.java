package kg.attractor.sapargo;

import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.Review;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.CargoRequestRepository;
import kg.attractor.sapargo.repository.ReviewRepository;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AdminCatalogReviewIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired CargoRequestRepository cargoRequests;
    @Autowired ReviewRepository reviews;
    @Autowired JdbcTemplate jdbc;

    private final List<UUID> testUsers = new ArrayList<>();
    private final String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();

    @AfterEach
    void cleanup() {
        for (UUID id : testUsers) {
            jdbc.update("delete from notifications where recipient_id = ?", id);
            jdbc.update("delete from reviews where author_id = ? or recipient_id = ?", id, id);
            jdbc.update("delete from parcel_orders where sender_id = ?", id);
            jdbc.update("delete from cargo_requests where client_id = ?", id);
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
    void onlyAdministratorReachesCatalogAndReviewAdministration() throws Exception {
        User client = account("Клиент", RoleName.CLIENT);
        UUID any = UUID.randomUUID();
        List<MockHttpServletRequestBuilder> requests = List.of(
                get("/api/admin/catalog"),
                post("/api/admin/catalog").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(item("PARCEL_CATEGORY", "X" + suffix)),
                patch("/api/admin/catalog/{id}", any).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"),
                delete("/api/admin/catalog/{id}", any).with(csrf()),
                get("/api/admin/reviews"),
                get("/api/admin/reviews/{id}", any),
                post("/api/admin/reviews/{id}/hide", any).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Спам\"}"));
        for (MockHttpServletRequestBuilder request : requests) {
            mvc.perform(request).andExpect(status().isUnauthorized());
            mvc.perform(request.with(as(client))).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("forbidden"));
        }
        assertEquals(0L, jdbc.queryForObject("select count(*) from catalog_items where code like ?", Long.class,
                "%" + suffix));

        mvc.perform(get("/api/catalog").param("kind", "PARCEL_CATEGORY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code", hasItem("DOCUMENTS")))
                .andExpect(jsonPath("$[0].nameRu").exists())
                .andExpect(jsonPath("$[0].nameKy").exists());
        mvc.perform(get("/api/catalog")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/catalog").param("kind", "UNKNOWN")).andExpect(status().isBadRequest());
    }

    @Test
    void administratorManagesEditableCategoriesWithoutBreakingRecords() throws Exception {
        User admin = account("Админ", RoleName.ADMIN);
        User sender = account("Отправитель", RoleName.CLIENT);
        String code = "GLASS_" + suffix;

        mvc.perform(get("/api/admin/catalog").with(as(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.kind == 'VEHICLE_TYPE' && @.code == 'PORTER')].editable").value(true))
                .andExpect(jsonPath("$[?(@.kind == 'SERVICE_TYPE' && @.code == 'TRIP')].editable").value(false))
                .andExpect(jsonPath("$[?(@.kind == 'SERVICE_TYPE' && @.code == 'TRIP')].system").value(true))
                .andExpect(jsonPath("$[?(@.kind == 'PARCEL_CATEGORY' && @.code == 'BOX')].deletable").value(false));
        create(admin, item("SERVICE_TYPE", "BUS" + suffix)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("catalog_read_only"));
        create(admin, item("VEHICLE_TYPE", "BUS" + suffix)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.appliesTo").value("invalid"));
        create(admin, item("PARCEL_CATEGORY", "1bad")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.code").value("invalid"));
        create(admin, "{\"kind\":\"PARCEL_CATEGORY\",\"code\":\"" + code + "\",\"nameRu\":\" \",\"nameKy\":\"Айнек\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.nameRu").value("required"));

        String id = id(create(admin, item("PARCEL_CATEGORY", " " + code.toLowerCase() + " "))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.system").value(false))
                .andExpect(jsonPath("$.deletable").value(true))
                .andExpect(jsonPath("$.updatedBy.id").value(admin.getId().toString())));
        create(admin, item("PARCEL_CATEGORY", code)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("catalog_code_taken"));
        mvc.perform(get("/api/catalog").param("kind", "PARCEL_CATEGORY"))
                .andExpect(jsonPath("$[*].code", hasItem(code)));

        createParcel(sender, code).andExpect(status().isCreated()).andExpect(jsonPath("$.category").value(code));
        createParcel(sender, "MISSING_" + suffix).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.category").value("invalid"));
        remove(admin, id).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("catalog_item_in_use"));

        update(admin, id, "{\"nameRu\":\"Стекло\",\"active\":false,\"sortOrder\":5}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nameRu").value("Стекло"))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.usageCount").value(1))
                .andExpect(jsonPath("$.deletable").value(false));
        update(admin, id, "{\"nameRu\":\"Стекло\",\"active\":false}").andExpect(status().isOk());
        update(admin, id, "{\"nameKy\":\"\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.nameKy").value("required"));
        mvc.perform(get("/api/catalog").param("kind", "PARCEL_CATEGORY"))
                .andExpect(jsonPath("$[*].code", not(hasItem(code))));
        mvc.perform(get("/api/catalog").param("kind", "PARCEL_CATEGORY").param("includeInactive", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code == '" + code + "')].nameRu").value("Стекло"))
                .andExpect(jsonPath("$[0].updatedBy").doesNotExist());
        createParcel(sender, code).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.category").value("invalid"));
        mvc.perform(get("/api/my/parcel-orders").with(as(sender)))
                .andExpect(jsonPath("$.items[0].category").value(code));

        String trip = jdbc.queryForObject("select id from catalog_items where kind = 'SERVICE_TYPE' and code = 'TRIP'",
                String.class);
        update(admin, trip, "{\"nameRu\":\"Рейс\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("catalog_read_only"));
        String documents = jdbc.queryForObject(
                "select id from catalog_items where kind = 'PARCEL_CATEGORY' and code = 'DOCUMENTS'", String.class);
        remove(admin, documents).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("catalog_item_system"));

        String unused = id(create(admin, item("ANIMAL_TYPE", "YAKS_" + suffix)).andExpect(status().isCreated()));
        remove(admin, unused).andExpect(status().isNoContent());
        remove(admin, unused).andExpect(status().isNotFound());

        mvc.perform(get("/api/admin/actions").with(as(admin)).param("targetType", "CATALOG_ITEM").param("targetId", id))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[0].action").value("CATALOG_ITEM_UPDATED"))
                .andExpect(jsonPath("$.items[0].targetKind").value("PARCEL_CATEGORY"))
                .andExpect(jsonPath("$.items[0].changes.active.from").value(true))
                .andExpect(jsonPath("$.items[0].changes.active.to").value(false))
                .andExpect(jsonPath("$.items[0].changes.nameRu.to").value("Стекло"))
                .andExpect(jsonPath("$.items[1].action").value("CATALOG_ITEM_CREATED"));
        mvc.perform(get("/api/admin/actions").with(as(admin)).param("targetId", unused))
                .andExpect(jsonPath("$.items[0].action").value("CATALOG_ITEM_DELETED"))
                .andExpect(jsonPath("$.items[0].changes.code").value("YAKS_" + suffix));
    }

    @Test
    void administratorHidesReviewWithReasonWithoutChangingIt() throws Exception {
        User admin = account("Админ", RoleName.ADMIN);
        User author = account("Автор", RoleName.CLIENT);
        User recipient = account("Водитель", RoleName.CLIENT);
        Review good = review(author, recipient, 5, "Отличная поездка");
        Review rude = review(author, recipient, 1, "Грубый текст");

        mvc.perform(get("/api/users/{id}/reviews", recipient.getId()))
                .andExpect(jsonPath("$.items.length()").value(2));
        mvc.perform(get("/api/admin/reviews").with(as(admin))
                        .param("recipientId", recipient.getId().toString()).param("rating", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(rude.getId().toString()))
                .andExpect(jsonPath("$.items[0].status").value("PUBLISHED"))
                .andExpect(jsonPath("$.items[0].author.email").value(author.getEmail()))
                .andExpect(jsonPath("$.items[0].orderType").value("CARGO"));
        mvc.perform(get("/api/admin/reviews").with(as(admin)).param("rating", "6"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/reviews").with(as(admin)).param("status", "DELETED"))
                .andExpect(status().isBadRequest());

        hide(admin, rude.getId(), " ").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.reason").value("required"));
        hide(admin, UUID.randomUUID(), "Оскорбление").andExpect(status().isNotFound());
        String hiddenAt = mapper.readTree(hide(admin, rude.getId(), " Оскорбление ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.review.status").value("HIDDEN"))
                .andExpect(jsonPath("$.review.hiddenReason").value("Оскорбление"))
                .andExpect(jsonPath("$.review.hiddenBy.id").value(admin.getId().toString()))
                .andExpect(jsonPath("$.review.text").value("Грубый текст"))
                .andExpect(jsonPath("$.review.rating").value(1))
                .andExpect(jsonPath("$.adminActions.length()").value(1))
                .andExpect(jsonPath("$.adminActions[0].action").value("REVIEW_HIDDEN"))
                .andReturn().getResponse().getContentAsString()).get("review").get("hiddenAt").asText();
        hide(admin, rude.getId(), "Повтор").andExpect(status().isOk())
                .andExpect(jsonPath("$.review.hiddenAt").value(hiddenAt))
                .andExpect(jsonPath("$.review.hiddenReason").value("Оскорбление"))
                .andExpect(jsonPath("$.adminActions.length()").value(1));

        assertEquals("Грубый текст", jdbc.queryForObject("select text from reviews where id = ?", String.class, rude.getId()));
        assertEquals(1, jdbc.queryForObject("select rating from reviews where id = ?", Integer.class, rude.getId()));
        assertEquals(1L, jdbc.queryForObject("select count(*) from notifications where recipient_id = ? and type = 'REVIEW_HIDDEN'",
                Long.class, author.getId()));
        mvc.perform(get("/api/notifications").with(as(author)))
                .andExpect(jsonPath("$.items[0].type").value("REVIEW_HIDDEN"))
                .andExpect(jsonPath("$.items[0].reason").value("Оскорбление"))
                .andExpect(jsonPath("$.items[0].targetType").value("REVIEW"))
                .andExpect(jsonPath("$.items[0].link").value("/user.html?id=" + recipient.getId()));

        mvc.perform(get("/api/users/{id}/reviews", recipient.getId()))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.rating.count").value(1))
                .andExpect(jsonPath("$.items[0].id").value(good.getId().toString()));
        mvc.perform(get("/api/reviews/ratings").param("userIds", recipient.getId().toString()))
                .andExpect(jsonPath("$[0].count").value(1))
                .andExpect(jsonPath("$[0].average").value(5.0));
        mvc.perform(get("/api/admin/reviews").with(as(admin))
                        .param("authorId", author.getId().toString()).param("status", "HIDDEN"))
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/admin/reviews/{id}", rude.getId()).with(as(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.review.status").value("HIDDEN"))
                .andExpect(jsonPath("$.review.orderId").exists());
        mvc.perform(get("/api/admin/actions").with(as(admin)).param("action", "REVIEW_HIDDEN")
                        .param("userId", author.getId().toString()))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].changes.status.to").value("HIDDEN"))
                .andExpect(jsonPath("$.items[0].reason").value("Оскорбление"));
    }

    private ResultActions create(User admin, String body) throws Exception {
        return mvc.perform(post("/api/admin/catalog").with(csrf()).with(as(admin))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions update(User admin, String id, String body) throws Exception {
        return mvc.perform(patch("/api/admin/catalog/{id}", id).with(csrf()).with(as(admin))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions remove(User admin, String id) throws Exception {
        return mvc.perform(delete("/api/admin/catalog/{id}", id).with(csrf()).with(as(admin)));
    }

    private ResultActions hide(User admin, UUID id, String reason) throws Exception {
        return mvc.perform(post("/api/admin/reviews/{id}/hide", id).with(csrf()).with(as(admin))
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"" + reason + "\"}"));
    }

    private ResultActions createParcel(User sender, String category) throws Exception {
        LocalDate date = LocalDate.now(ZoneId.of("Asia/Bishkek")).plusDays(2);
        return mvc.perform(post("/api/parcel-orders").with(csrf()).with(as(sender))
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"from":{"label":"Бишкек","latitude":42.87,"longitude":74.59,"localityKey":"catalog-test:%1$s:from","localityName":"Бишкек"},
                         "to":{"label":"Ош","latitude":40.51,"longitude":72.8,"localityKey":"catalog-test:%1$s:to","localityName":"Ош"},
                         "category":"%2$s","description":"Стеклянная ваза","weightKg":"2","dimensions":null,
                         "date":"%3$s","budget":"300"}
                        """.formatted(suffix, category, date)));
    }

    private static String item(String kind, String code) {
        return "{\"kind\":\"" + kind + "\",\"code\":\"" + code + "\",\"nameRu\":\"Стекло и посуда\",\"nameKy\":\"Айнек\"}";
    }

    private String id(ResultActions result) throws Exception {
        return mapper.readTree(result.andReturn().getResponse().getContentAsString()).get("id").asText();
    }

    private static RequestPostProcessor as(User user) {
        boolean admin = user.getRoles().stream().anyMatch(role -> role.getRoleName() == RoleName.ADMIN);
        return admin ? user(user.getEmail()).roles("ADMIN") : user(user.getEmail());
    }

    private Review review(User author, User recipient, int rating, String text) {
        CargoRequest cargo = new CargoRequest();
        cargo.setClient(author);
        cargo.setFrom(location("from"));
        cargo.setTo(location("to"));
        cargo.setDepartureAt(OffsetDateTime.now(ZoneOffset.ofHours(6)).plusDays(2));
        cargo.setCargoType("Мебель");
        cargo.setVehicleType("PORTER");
        cargo.setWeightKg(new BigDecimal("150.000"));
        cargo.setDimensions("Диван");
        cargo.setBudget(new BigDecimal("2500.00"));
        cargoRequests.saveAndFlush(cargo);
        Review review = new Review();
        review.setAuthor(author);
        review.setRecipient(recipient);
        review.setCargoRequest(cargo);
        review.setRating((short) rating);
        review.setText(text);
        return reviews.saveAndFlush(review);
    }

    private User account(String name, RoleName extraRole) {
        User user = new User();
        user.setName(name);
        user.setEmail("catalog-" + UUID.randomUUID() + "@example.com");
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
        location.setLabel(side);
        location.setLatitude(new BigDecimal("42.8700000"));
        location.setLongitude(new BigDecimal("74.5900000"));
        location.setLocalityKey("catalog-test:" + suffix + ":" + side);
        location.setLocalityName(side);
        return location;
    }
}
