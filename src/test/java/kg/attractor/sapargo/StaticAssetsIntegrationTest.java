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
        boolean react = html.contains("id=\"root\"");
        if (!react) assertTrue(html.contains("href=\"/?view=my\""));
        if (!react) assertTrue(html.contains("rel=\"modulepreload\""));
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
        assertTrue(count >= (react ? 2 : 16), "Styles and scripts must use versioned URLs");
    }

    @Test
    void translationsAndFontsShareTheVersionAndOldVersionsAreNotServed() throws Exception {
        String html = mvc.perform(get("/profile.html")).andReturn().getResponse().getContentAsString();
        if (html.contains("id=\"root\"")) {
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
            return;
        }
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
