package kg.attractor.sapargo;

import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.Language;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class PublicIdConcurrencyTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired UserService users;

    @Test
    void concurrentPublicationsReceiveDistinctReservedIds() throws Exception {
        User driver = users.create("Public IDs", "public-id-" + UUID.randomUUID() + "@test.local",
                "unused", "+996700000118", Language.RU, RoleName.DRIVER);
        UUID vehicle = UUID.randomUUID();
        var ids = new ArrayList<UUID>();
        for (int i = 0; i < 24; i++) ids.add(UUID.randomUUID());
        var executor = Executors.newFixedThreadPool(6);
        var ready = new CountDownLatch(6);
        var start = new CountDownLatch(1);
        try {
            jdbc.update("""
                    insert into vehicles(id,owner_id,vehicle_type,brand,model,license_plate,color,passenger_capacity)
                    values (?,?,'PORTER','Hyundai','Porter','118TEST','White',2)
                    """, vehicle, driver.getId());
            List<Future<String>> results = new ArrayList<>();
            for (UUID id : ids) {
                results.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return jdbc.queryForObject("""
                            insert into free_transports(id,driver_id,vehicle_id,mode,area_label,area_latitude,
                                area_longitude,area_locality_key,area_locality_name,available_from,available_until,
                                price_unit,price,status)
                            values (?, ?, ?, 'AREA','Бишкек',42.8746,74.5698,'kg:bishkek','Бишкек',
                                now(),now()+interval '2 days','PER_TRIP',100,'OPEN')
                            returning public_id
                            """, String.class, id, driver.getId(), vehicle);
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            var publicIds = new HashSet<String>();
            for (var result : results) {
                String id = result.get(30, TimeUnit.SECONDS);
                assertTrue(id.matches("SGO[A-Z0-9]{8}"));
                assertTrue(publicIds.add(id));
            }
            assertEquals(ids.size(), publicIds.size());
            for (UUID id : ids) {
                assertEquals(jdbc.queryForObject("select public_id from free_transports where id=?", String.class, id),
                        jdbc.queryForObject("select public_id from public_ids where entity_table='free_transports' and entity_id=?", String.class, id));
            }
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
            for (UUID id : ids) {
                jdbc.update("delete from status_history where entity_type='FREE_TRANSPORT' and entity_id=?", id);
                jdbc.update("delete from free_transports where id=?", id);
            }
            jdbc.update("delete from vehicles where id=?", vehicle);
            jdbc.update("delete from driver_balances where driver_id=?", driver.getId());
            jdbc.update("delete from user_roles where user_id=?", driver.getId());
            jdbc.update("delete from users where id=?", driver.getId());
        }
    }
}
