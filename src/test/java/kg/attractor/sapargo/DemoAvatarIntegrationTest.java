package kg.attractor.sapargo;

import kg.attractor.sapargo.config.DemoAvatarInitializer;
import kg.attractor.sapargo.storage.PhotoStorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Sql("/db/reusable-demo-data.sql")
class DemoAvatarIntegrationTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired DataSource dataSource;
    @Autowired MockMvc mvc;
    @Autowired PhotoStorageService storage;
    @TempDir Path directory;

    @BeforeEach
    void prepareAvatars() throws Exception {
        seed();
        new DemoAvatarInitializer(jdbc, storage).run(null);
    }

    private void seed() {
        new ResourceDatabasePopulator(new ClassPathResource("db/mentor/demo-avatars.sql")).execute(dataSource);
    }

    @Test
    void upgradeAssignsDistinctMainAvatarsAndPreservesUploadedPhotos() throws Exception {
        jdbc.update("delete from photos where profile_owner_id is not null");
        UUID admin = UUID.randomUUID();
        UUID extra = UUID.randomUUID();
        jdbc.update("insert into users(id,name,email,password,language) values (?,'Admin','admin@demo.test','test','ru')", admin);
        jdbc.update("insert into users(id,name,email,password,language) values (?,'Test','avatar@example.test','test','ru')", extra);
        seed();
        int count = jdbc.queryForObject("select count(*) from photos where profile_owner_id is not null", Integer.class);
        seed();
        assertEquals(count, jdbc.queryForObject("select count(*) from photos where profile_owner_id is not null", Integer.class));
        var storage = new PhotoStorageService(directory.toString());
        var initializer = new DemoAvatarInitializer(jdbc, storage);
        initializer.run(null);
        var hashes = new HashSet<Integer>();
        var photos = jdbc.queryForList("select u.email, p.storage_key, p.size_bytes from photos p join users u on u.id=p.profile_owner_id");
        for (var photo : photos) {
            Path file = storage.pathFor((String) photo.get("storage_key"));
            assertEquals(((Number) photo.get("size_bytes")).longValue(), Files.size(file));
            var image = ImageIO.read(file.toFile());
            assertEquals(512, image.getWidth());
            assertEquals(512, image.getHeight());
            if (((String) photo.get("email")).endsWith("@demo.test")) {
                hashes.add(java.util.Arrays.hashCode(Files.readAllBytes(file)));
            }
        }
        assertEquals(5, hashes.size());

        String replacement = UUID.randomUUID() + ".jpg";
        jdbc.update("update photos set storage_key=?,size_bytes=123 where profile_owner_id=?", replacement, extra);
        seed();
        initializer.run(null);
        assertEquals(replacement, jdbc.queryForObject("select storage_key from photos where profile_owner_id=?", String.class, extra));
        assertEquals(123L, jdbc.queryForObject("select size_bytes from photos where profile_owner_id=?", Long.class, extra));
        assertFalse(Files.exists(storage.pathFor(replacement)));
    }

    @Test
    void restartRestoresMissingSeedFilesButDoesNotResurrectDeletedAvatars() throws Exception {
        var storage = new PhotoStorageService(directory.toString());
        var initializer = new DemoAvatarInitializer(jdbc, storage);
        initializer.run(null);
        var photo = jdbc.queryForMap("select id,storage_key from photos where profile_owner_id='ce644917-2810-58dc-bb37-c5d765d2b13d'");
        Path file = storage.pathFor((String) photo.get("storage_key"));
        byte[] original = Files.readAllBytes(file);
        Files.delete(file);
        initializer.run(null);
        assertArrayEquals(original, Files.readAllBytes(file));
        jdbc.update("delete from photos where id=?", photo.get("id"));
        Files.delete(file);
        initializer.run(null);
        assertFalse(Files.exists(file));
        assertEquals(0, jdbc.queryForObject("select count(*) from photos where id=?", Integer.class, photo.get("id")));
    }

    @Test
    void seededProfileImageIsAvailableThroughExistingPhotoEndpoint() throws Exception {
        UUID id = jdbc.queryForObject("select id from photos where profile_owner_id='ce644917-2810-58dc-bb37-c5d765d2b13d'", UUID.class);
        mvc.perform(get("/api/photos/" + id + "/content"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg"))
                .andExpect(content().bytes(new ClassPathResource("demo/avatars/driver1.jpg").getContentAsByteArray()));
    }
}
