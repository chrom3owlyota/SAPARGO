package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.config.SecurityConfig;
import kg.attractor.sapargo.config.SecurityErrorWriter;
import kg.attractor.sapargo.dto.NotificationResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.UnreadCountResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.exception.ApiExceptionHandler;
import kg.attractor.sapargo.models.enums.NotificationType;
import kg.attractor.sapargo.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NotificationController.class)
@Import({SecurityConfig.class, SecurityErrorWriter.class, ApiExceptionHandler.class})
class NotificationControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean NotificationService notifications;

    @Test
    void notificationsRequireAuthentication() throws Exception {
        mvc.perform(get("/api/notifications")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/notifications/unread-count")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/notifications/{id}/read", UUID.randomUUID()).with(csrf()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(notifications);
    }

    @Test
    @WithMockUser
    void markingReadRequiresCsrf() throws Exception {
        mvc.perform(post("/api/notifications/{id}/read", UUID.randomUUID()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("csrf_invalid"));
        verifyNoInteractions(notifications);
    }

    @Test
    @WithMockUser
    void listCountAndReadReturnContract() throws Exception {
        UUID id = UUID.randomUUID();
        UUID cargoId = UUID.randomUUID();
        NotificationResponse unread = response(id, cargoId, null);
        NotificationResponse read = response(id, cargoId, OffsetDateTime.of(2026, 10, 29, 19, 0, 0, 0, ZoneOffset.ofHours(6)));
        when(notifications.findMine(0, 20)).thenReturn(new PageResponse<>(List.of(unread), 0, 20, 1));
        when(notifications.unreadCount()).thenReturn(new UnreadCountResponse(1));
        when(notifications.markRead(id)).thenReturn(read);

        mvc.perform(get("/api/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].type").value("CARGO_OFFER_RECEIVED"))
                .andExpect(jsonPath("$.items[0].read").value(false))
                .andExpect(jsonPath("$.items[0].price").value("2800.00"))
                .andExpect(jsonPath("$.items[0].link").value("/details.html?type=cargo&id=" + cargoId))
                .andExpect(jsonPath("$.items[0].phone").doesNotExist());
        mvc.perform(get("/api/notifications/unread-count"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));
        mvc.perform(post("/api/notifications/{id}/read", id).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true))
                .andExpect(jsonPath("$.readAt").value("2026-10-29T19:00:00+06:00"));
    }

    @Test
    @WithMockUser
    void foreignOrInvalidNotificationIsRejected() throws Exception {
        UUID foreign = UUID.randomUUID();
        when(notifications.markRead(foreign)).thenThrow(new ApiException(HttpStatus.NOT_FOUND, "not_found"));
        mvc.perform(post("/api/notifications/{id}/read", foreign).with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("not_found"));
        mvc.perform(post("/api/notifications/{id}/read", "not-a-uuid").with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
    }

    private static NotificationResponse response(UUID id, UUID cargoId, OffsetDateTime readAt) {
        OffsetDateTime created = OffsetDateTime.of(2026, 10, 29, 18, 20, 0, 0, ZoneOffset.ofHours(6));
        return new NotificationResponse(id, NotificationType.CARGO_OFFER_RECEIVED, readAt != null, readAt, created,
                cargoId, UUID.randomUUID(), "Мебель", "Бишкек", "Токмок", new BigDecimal("2800.00"), "Водитель 2",
                null, null, null, null, null, "/details.html?type=cargo&id=" + cargoId);
    }
}
