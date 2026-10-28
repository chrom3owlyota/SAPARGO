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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "sapargo.assets.versioned=true")
@AutoConfigureMockMvc
class StaticAssetsIntegrationTest {
    @Autowired private MockMvc mvc;

    @Test
    void pagesUseVersionedFilesAndKeepNavigationUrls() throws Exception {
        String html = mvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("href=\"/?view=my\""));
        assertTrue(html.contains("rel=\"modulepreload\""));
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
        assertTrue(count > 15, "Styles and the module graph must use versioned URLs");
    }

    @Test
    void translationsAndFontsShareTheVersionAndOldVersionsAreNotServed() throws Exception {
        String html = mvc.perform(get("/profile.html")).andReturn().getResponse().getContentAsString();
        var version = Pattern.compile("/assets/[a-f0-9]{16}").matcher(html);
        assertTrue(version.find());
        String prefix = version.group();
        for (String path : new String[]{"/i18n/ru.json", "/i18n/kg.json", "/vendor/onest/onest-variable.woff2"}) {
            mvc.perform(get(prefix + path)).andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", containsString("immutable")));
        }
        mvc.perform(get("/assets/old-release/js/feed.js")).andExpect(status().isNotFound());
        mvc.perform(get("/js/feed.js")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-cache"));
    }

    @Test
    void apiAndProtectedPagesAreNotMadePublicOrCacheable() throws Exception {
        mvc.perform(get("/api/account")).andExpect(status().isUnauthorized())
                .andExpect(header().string("Cache-Control", containsString("no-store")));
        mvc.perform(get("/api/csrf")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")));
        mvc.perform(get("/assets/anything/admin.html")).andExpect(status().isUnauthorized());
    }
}
