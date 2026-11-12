package kg.attractor.sapargo;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.Set;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Sql({"/db/reusable-demo-data.sql", "/db/mentor/free-transport-demo.sql"})
class ComplaintIntegrationTest {
    private static final String CLIENT = "client1@demo.test";
    private static final String DRIVER = "driver2@demo.test";
    private static final String ADMIN = "client2@demo.test";
    private static final String ACCEPTED = "6bd48276-4243-5a59-a01d-6ad63328a419";
    private static final String PASSENGER = "9a53207c-100e-5684-9643-d84ca34114fb";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager entities;

    private String request(String type, String id) {
        return """
                {"orderType":"%s","orderId":"%s","reason":"PAYMENT","description":"Цена не совпала"}
                """.formatted(type, id);
    }

    private ResultActions submit(String email, String type, String id) throws Exception {
        return mvc.perform(post("/api/complaints").with(user(email)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(request(type, id)));
    }

    private String id(ResultActions response) throws Exception {
        return mapper.readTree(response.andReturn().getResponse().getContentAsByteArray()).get("id").asText();
    }

    @Test
    void onlyParticipantsMaySubmitAndEachHasOneOpenComplaint() throws Exception {
        String id = id(submit(CLIENT, "FREE_TRANSPORT", ACCEPTED).andExpect(status().isCreated()));
        submit(CLIENT, "FREE_TRANSPORT", ACCEPTED).andExpect(status().isConflict());
        submit(DRIVER, "FREE_TRANSPORT", ACCEPTED).andExpect(status().isCreated());
        submit(ADMIN, "FREE_TRANSPORT", ACCEPTED).andExpect(status().isNotFound());
        mvc.perform(get("/api/complaints").with(user(CLIENT))).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/complaints/{id}", id).with(user(DRIVER))).andExpect(status().isNotFound());
        mvc.perform(get("/api/admin/complaints").with(user(CLIENT))).andExpect(status().isForbidden());
    }

    @Test
    @Sql({"/db/reusable-demo-data.sql", "/db/mentor/free-transport-demo.sql", "/db/complaints-accepted-orders.sql"})
    void acceptsEachOrderTypeEvenWhenNewOrdersAreRestricted() throws Exception {
        var eligible = mvc.perform(get("/api/complaints/orders").with(user(DRIVER)))
                .andExpect(status().isOk()).andReturn().getResponse();
        Set<String> seen = new HashSet<>();
        for (var order : mapper.readTree(eligible.getContentAsByteArray()).get("items")) {
            String type = order.get("type").asText();
            if (seen.add(type)) {
                submit(DRIVER, type, order.get("id").asText()).andExpect(status().isCreated());
            }
        }
        assertEquals(Set.of("PASSENGER", "PARCEL", "CARGO", "ANIMALS", "PARCEL_ORDER", "RIDE", "FREE_TRANSPORT"), seen);
    }

    @Test
    void jsonAndMultipartComplaintsReportTheSameFieldErrors() throws Exception {
        String invalid = """
                {"orderType":"FREE_TRANSPORT","orderId":"%s","description":"   "}
                """.formatted(ACCEPTED);
        var part = new MockMultipartFile("complaint", "complaint.json", "application/json",
                invalid.getBytes(StandardCharsets.UTF_8));
        int before = jdbc.queryForObject("select count(*) from complaints", Integer.class);
        for (var request : List.of(
                post("/api/complaints").contentType(MediaType.APPLICATION_JSON).content(invalid),
                multipart("/api/complaints").file(part))) {
            mvc.perform(request.with(user(CLIENT)).with(csrf()))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.code").value("validation_failed"))
                    .andExpect(jsonPath("$.fieldErrors.description").value("required"))
                    .andExpect(jsonPath("$.fieldErrors.reason").value("required"));
        }
        entities.flush();
        assertEquals(before, jdbc.queryForObject("select count(*) from complaints", Integer.class));
    }

    @Test
    void participantCannotPutTheirOwnComplaintUnderReview() throws Exception {
        String complaintId = id(submit(CLIENT, "FREE_TRANSPORT", ACCEPTED).andExpect(status().isCreated()));
        String review = "/api/admin/complaints/{id}/review";
        mvc.perform(post(review, complaintId).with(csrf()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("authentication_required"));
        mvc.perform(post(review, complaintId).with(user(CLIENT)).with(csrf()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));
        mvc.perform(post(review, complaintId).with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("csrf_invalid"));
        mvc.perform(get("/api/complaints/{id}", complaintId).with(user(CLIENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NEW"));
    }

    @Test
    void cancellationRequiresEvidenceOfAnAgreement() throws Exception {
        UUID order = UUID.fromString(PASSENGER);
        jdbc.update("update passenger_requests set status = 'CANCELLED' where id = ?", order);
        submit(CLIENT, "PASSENGER", PASSENGER).andExpect(status().isNotFound());
        jdbc.update("update passenger_requests set status = 'CONFIRMED' where id = ?", order);
        jdbc.update("update passenger_requests set status = 'CANCELLED' where id = ?", order);
        submit(CLIENT, "PASSENGER", PASSENGER).andExpect(status().isCreated());
    }

    @Test
    void closingTwiceKeepsOneDecisionAndNotification() throws Exception {
        String id = id(submit(CLIENT, "FREE_TRANSPORT", ACCEPTED).andExpect(status().isCreated()));
        String close = "/api/admin/complaints/" + id + "/close";
        mvc.perform(post(close).with(user(ADMIN).roles("ADMIN")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("""
                {"result":"UPHELD","explanation":"   "}
                """)).andExpect(status().isBadRequest());
        String decision = """
                {"result":"UPHELD","explanation":"Стоимость проверена"}
                """;
        for (int i = 0; i < 2; i++) {
            mvc.perform(post(close).with(user(ADMIN).roles("ADMIN")).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content(decision))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CLOSED"));
        }
        entities.flush();
        assertEquals(1, jdbc.queryForObject("select count(*) from admin_actions where target_id = ? and action = 'COMPLAINT_CLOSED'",
                Integer.class, UUID.fromString(id)));
        assertEquals(1, jdbc.queryForObject("select count(*) from notifications where type = 'COMPLAINT_RESOLVED' and link = ?",
                Integer.class, "/complaints.html?id=" + id));
        mvc.perform(get("/api/complaints/{id}", id).with(user(CLIENT))).andExpect(jsonPath("$.result").value("UPHELD"));
        submit(CLIENT, "FREE_TRANSPORT", ACCEPTED).andExpect(status().isCreated());
    }

    @Test
    void evidenceCannotBeReadByTheOtherParticipantOrAGuest() throws Exception {
        var info = new MockMultipartFile("complaint", "complaint.json", "application/json",
                request("FREE_TRANSPORT", ACCEPTED).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", bytes);
        var photo = new MockMultipartFile("files", "proof.png", "image/png", bytes.toByteArray());
        String id = id(mvc.perform(multipart("/api/complaints").file(info).file(photo).with(user(CLIENT)).with(csrf()))
                .andExpect(status().isCreated()));
        String list = "/api/photos?ownerType=COMPLAINT&ownerId=" + id;
        var result = mvc.perform(get(list).with(user(CLIENT))).andExpect(status().isOk()).andReturn();
        String url = mapper.readTree(result.getResponse().getContentAsByteArray()).get(0).get("url").asText();
        mvc.perform(get(url)).andExpect(status().isNotFound());
        mvc.perform(get(list).with(user(DRIVER))).andExpect(status().isNotFound());
        mvc.perform(get(url).with(user(DRIVER))).andExpect(status().isNotFound());
        mvc.perform(get(url).with(user(CLIENT))).andExpect(status().isOk());
        mvc.perform(post("/api/admin/complaints/{id}/review", id).with(user(ADMIN).roles("ADMIN")).with(csrf()))
                .andExpect(status().isOk());
        mvc.perform(multipart(list).file(photo).with(user(CLIENT)).with(csrf())).andExpect(status().isConflict());
    }
}
