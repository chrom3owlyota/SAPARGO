package kg.attractor.sapargo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import kg.attractor.sapargo.config.SecurityConfig;
import kg.attractor.sapargo.config.SecurityErrorWriter;
import kg.attractor.sapargo.controller.CsrfController;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.exception.ApiExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {CsrfController.class, FoundationWebTests.ProbeController.class})
@Import({SecurityConfig.class, SecurityErrorWriter.class, ApiExceptionHandler.class,
        FoundationWebTests.ProbeController.class})
class FoundationWebTests {
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;

    @Test
    void anonymousCanOpenStaticPage() throws Exception {
        mvc.perform(get("/index.html")).andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/html"));
    }

    @Test
    void protectedApiReturnsJsonInsteadOfRedirect() throws Exception {
        mvc.perform(get("/api/foundation-test"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("authentication_required"));
    }

    @Test
    void registrationAlsoRequiresCsrf() throws Exception {
        mvc.perform(post("/api/auth/register").contentType("application/json").content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("csrf_invalid"));
    }

    @Test
    @WithMockUser
    void returnedCsrfTokenWorksWithSameSession() throws Exception {
        var result = mvc.perform(get("/api/csrf")).andExpect(status().isOk()).andReturn();
        var token = mapper.readTree(result.getResponse().getContentAsString());
        var session = (MockHttpSession) result.getRequest().getSession(false);
        mvc.perform(post("/api/foundation-test").session(session)
                        .header(token.get("headerName").asText(), token.get("token").asText())
                        .contentType("application/json").content("{\"name\":\"test\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("test"));
    }

    @Test
    @WithMockUser
    void validationUsesStableFieldCodes() throws Exception {
        mvc.perform(post("/api/foundation-test").with(csrf())
                        .contentType("application/json").content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"))
                .andExpect(jsonPath("$.fieldErrors.name").value("required"));
    }

    @Test
    @WithMockUser
    void businessErrorsKeepTheirStatusAndCode() throws Exception {
        mvc.perform(get("/api/foundation-test"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("no_seats"));
    }

    @RestController
    static class ProbeController {
        @PostMapping("/api/foundation-test")
        public ProbeRequest echo(@Valid @RequestBody ProbeRequest request) { return request; }

        @GetMapping("/api/foundation-test")
        public void conflict() { throw new ApiException(HttpStatus.CONFLICT, "no_seats"); }
    }

    record ProbeRequest(@NotBlank String name) { }
}
