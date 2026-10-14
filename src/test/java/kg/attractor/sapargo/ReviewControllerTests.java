package kg.attractor.sapargo;

import kg.attractor.sapargo.config.SecurityConfig;
import kg.attractor.sapargo.config.SecurityErrorWriter;
import kg.attractor.sapargo.controller.ReviewController;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.exception.ApiExceptionHandler;
import kg.attractor.sapargo.models.enums.ReviewType;
import kg.attractor.sapargo.service.ReviewService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ReviewController.class)
@Import({SecurityConfig.class, SecurityErrorWriter.class, ApiExceptionHandler.class})
class ReviewControllerTests {
    @Autowired private MockMvc mvc;
    @MockitoBean private ReviewService reviews;

    @ParameterizedTest
    @ValueSource(strings = {"passenger-requests", "parcel-requests", "cargo-requests"})
    void creationAndPrivateStateRequireLogin(String type) throws Exception {
        mvc.perform(post("/api/" + type + "/{id}/reviews", UUID.randomUUID()).with(csrf())
                .contentType("application/json").content("{\"rating\":5}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/" + type + "/{id}/review", UUID.randomUUID()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(reviews);
    }

    @Test
    @WithMockUser
    void creationRequiresCsrf() throws Exception {
        mvc.perform(post("/api/passenger-requests/{id}/reviews", UUID.randomUUID())
                .contentType("application/json").content("{\"rating\":5}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("csrf_invalid"));
        verifyNoInteractions(reviews);
    }

    @ParameterizedTest
    @WithMockUser
    @ValueSource(strings = {"0", "6", "-1", "4.5", "null", "1000000000000"})
    void invalidRatingHasFieldError(String rating) throws Exception {
        mvc.perform(post("/api/passenger-requests/{id}/reviews", UUID.randomUUID()).with(csrf())
                .contentType("application/json").content("{\"rating\":" + rating + "}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.rating").exists());
        verifyNoInteractions(reviews);
    }

    @Test
    @WithMockUser
    void tooLongTextHasFieldError() throws Exception {
        mvc.perform(post("/api/parcel-requests/{id}/reviews", UUID.randomUUID()).with(csrf())
                .contentType("application/json").content("{\"rating\":5,\"text\":\"" + "x".repeat(1001) + "\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.text").value("invalid_length"));
        verifyNoInteractions(reviews);
    }

    @ParameterizedTest
    @WithMockUser
    @ValueSource(strings = {"passenger-requests", "parcel-requests", "cargo-requests"})
    void acceptsOptionalTextAndReturnsCreated(String type) throws Exception {
        UUID id = UUID.randomUUID();
        when(reviews.create(any(), eq(id), any())).thenReturn(new ReviewResponse(UUID.randomUUID(),
                new UserSummaryResponse(UUID.randomUUID(), "Автор"), 5, null, OffsetDateTime.now()));
        mvc.perform(post("/api/" + type + "/{id}/reviews", id).with(csrf())
                .contentType("application/json").content("{\"rating\":5}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.rating").value(5));
        ReviewType expected = switch (type) {
            case "passenger-requests" -> ReviewType.PASSENGER;
            case "parcel-requests" -> ReviewType.PARCEL;
            default -> ReviewType.CARGO;
        };
        verify(reviews).create(eq(expected), eq(id), any());
    }

    @Test
    @WithMockUser
    void repeatedReviewReturns409() throws Exception {
        when(reviews.create(any(), any(), any())).thenThrow(new ApiException(HttpStatus.CONFLICT, "review_exists"));
        mvc.perform(post("/api/cargo-requests/{id}/reviews", UUID.randomUUID()).with(csrf())
                .contentType("application/json").content("{\"rating\":1}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("review_exists"));
    }

    @Test
    void ratingsAndReceivedReviewsArePublicWithoutPrivateContacts() throws Exception {
        UUID id = UUID.randomUUID();
        when(reviews.received(id, 0, 20)).thenReturn(new ReviewPageResponse(List.of(), 0, 20, 0, new RatingResponse(null, 0)));
        when(reviews.ratings(List.of(id))).thenReturn(List.of(new UserRatingResponse(id, new BigDecimal("4.5"), 2)));
        mvc.perform(get("/api/users/{id}/reviews", id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.rating.count").value(0)).andExpect(jsonPath("$.rating.average").isEmpty());
        mvc.perform(get("/api/reviews/ratings").param("userIds", id.toString())).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].average").value(4.5)).andExpect(jsonPath("$[0].phone").doesNotExist());
    }
}
