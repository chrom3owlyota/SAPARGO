package kg.attractor.sapargo;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.util.regex.Pattern;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class StaticAssetsIntegrationTest {
    @Autowired private MockMvc mvc;

    @Test
    void pagesServeReactWithUncachedHtmlAndImmutableAssets() throws Exception {
        String html = mvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("id=\"root\""));
        assertFalse(html.contains("src=\"/js/"));
        assertFalse(html.contains("href=\"/css/"));

        var files = Pattern.compile("(?:src|href)=\"(/assets/[^\"]+)\"").matcher(html);
        int count = 0;
        while (files.find()) {
            mvc.perform(get(files.group(1)))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", containsString("immutable")))
                    .andExpect(header().string("Cache-Control", not(containsString("no-store"))));
            count++;
        }
        assertTrue(count >= 2, "React scripts and styles must use versioned URLs");

        for (String path : new String[]{"/index.html", "/profile.html", "/login.html", "/register.html",
                "/create.html", "/details.html", "/auth.html", "/reset-password.html", "/balance.html", "/messages.html"}) {
            mvc.perform(get(path)).andExpect(status().isOk())
                    .andExpect(content().string(html))
                    .andExpect(header().string("Cache-Control", containsString("no-store")));
        }
    }

    @Test
    void localFontsAreCachedAndMissingAssetsAreNotReplacedByHtml() throws Exception {
        String html = mvc.perform(get("/profile.html")).andReturn().getResponse().getContentAsString();
        var styles = Pattern.compile("href=\"([^\"]+\\.css)\"").matcher(html);
        assertTrue(styles.find());
        String css = mvc.perform(get(styles.group(1))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var fonts = Pattern.compile("/assets/react/js/[^)\"' ]+\\.woff2").matcher(css);
        int count = 0;
        while (fonts.find()) {
            mvc.perform(get(fonts.group())).andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", containsString("immutable")));
            count++;
        }
        assertTrue(count >= 2, "Both local font families must be bundled");
        mvc.perform(get("/assets/react/js/missing-release.js")).andExpect(status().isNotFound());
    }

    @Test
    void apiAndProtectedPagesAreNotMadePublicOrCacheable() throws Exception {
        mvc.perform(get("/api/account")).andExpect(status().isUnauthorized())
                .andExpect(header().string("Cache-Control", containsString("no-store")));
        mvc.perform(get("/api/csrf")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")));
        mvc.perform(get("/admin.html")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/auth.html?mode=login&next=%2Fadmin.html"));
        mvc.perform(get("/assets/anything/admin.html")).andExpect(status().isUnauthorized());
        mvc.perform(get("/js/feed.js")).andExpect(status().isUnauthorized());
    }

    @Test
    void unknownPublicPageServesSiteWithNotFoundStatus() throws Exception {
        String html = mvc.perform(get("/index.html")).andReturn().getResponse().getContentAsString();
        mvc.perform(get("/missing-page.html")).andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith("text/html"))
                .andExpect(content().string(html))
                .andExpect(header().string("Cache-Control", containsString("no-store")));
        mvc.perform(get("/missing-page.html").with(user("client@example.com"))).andExpect(status().isNotFound())
                .andExpect(content().string(html));
        mvc.perform(get("/api/missing-endpoint")).andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.code").value("authentication_required"));
        mvc.perform(get("/api/trips/00000000-0000-4000-8000-000000000000")).andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.code").value("not_found"));
        mvc.perform(get("/assets/react/js/missing-page.html")).andExpect(status().isNotFound())
                .andExpect(content().string(not(html)));
    }
}
