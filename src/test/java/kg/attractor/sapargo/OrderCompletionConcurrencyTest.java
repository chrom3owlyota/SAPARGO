package kg.attractor.sapargo;

import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.Language;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.AdminStatisticsRepository;
import kg.attractor.sapargo.service.StatisticsPeriod;
import kg.attractor.sapargo.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class OrderCompletionConcurrencyTest {
    @Autowired UserService users;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired AdminStatisticsRepository statistics;

    private User driver;
    private User client;
    private final UUID vehicle = UUID.randomUUID();
    private final UUID setting = UUID.randomUUID();
    private final List<UUID> listings = new ArrayList<>();
    private final List<UUID> orders = new ArrayList<>();

    @BeforeEach
    void initialize() {
        driver = account(RoleName.DRIVER);
        client = account(RoleName.CLIENT);
        jdbc.update("""
                insert into vehicles(id,owner_id,vehicle_type,brand,model,license_plate,color,passenger_capacity)
                values (?,?,'PORTER','Hyundai','Porter','119TEST','White',2)
                """, vehicle, driver.getId());
        jdbc.update("""
                insert into commission_settings(id,scope,service_type,enabled,percent,updated_by,updated_at)
                values (?,'SERVICE','FREE_TRANSPORT',true,10,?,now())
                """, setting, driver.getId());
    }

    @AfterEach
    void cleanup() {
        for (UUID order : orders) {
            jdbc.update("delete from notifications where target_id=?", order);
            jdbc.update("delete from status_history where entity_type='FREE_TRANSPORT_REQUEST' and entity_id=?", order);
            jdbc.update("delete from free_transport_requests where id=?", order);
        }
        for (UUID listing : listings) {
            jdbc.update("delete from status_history where entity_type='FREE_TRANSPORT' and entity_id=?", listing);
            jdbc.update("delete from free_transports where id=?", listing);
        }
        jdbc.update("delete from vehicles where id=?", vehicle);
        jdbc.update("delete from commission_settings where id=?", setting);
        for (User account : new User[]{driver, client}) {
            if (account == null) continue;
            jdbc.update("delete from balance_operations where driver_id=?", account.getId());
            jdbc.update("delete from driver_balances where driver_id=?", account.getId());
            jdbc.update("delete from user_roles where user_id=?", account.getId());
            jdbc.update("delete from users where id=?", account.getId());
        }
    }

    @Test
    void twoCompletionRequestsChargeAndCountOneOrder() throws Exception {
        UUID order = acceptedOrder("100.05");
        var before = metrics();
        completeTogether(order, order);
        assertReconciled(before, 1, "100.05", "10.01");
    }

    @Test
    void differentOrdersKeepBothChargesWhenDriverGoesIntoDebt() throws Exception {
        UUID first = acceptedOrder("100.05");
        UUID second = acceptedOrder("250.10");
        var before = metrics();
        completeTogether(first, second);
        assertReconciled(before, 2, "350.15", "35.02");
    }

    private void completeTogether(UUID first, UUID second) throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try {
            var one = executor.submit(() -> { ready.countDown(); start.await(); complete(first); return true; });
            var two = executor.submit(() -> { ready.countDown(); start.await(); complete(second); return true; });
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            assertTrue(one.get(30, TimeUnit.SECONDS));
            assertTrue(two.get(30, TimeUnit.SECONDS));
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }
    }

    private void complete(UUID order) throws Exception {
        mvc.perform(post("/api/free-transport-requests/" + order + "/complete")
                .with(user(driver.getEmail())).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    private void assertReconciled(Map<String, Object> before, int count, String turnover, String commission) {
        assertEquals(count, jdbc.queryForObject("select count(*) from balance_operations where driver_id=? and type='COMMISSION'", Integer.class, driver.getId()));
        assertEquals(new BigDecimal(commission).negate(), jdbc.queryForObject("select amount from driver_balances where driver_id=?", BigDecimal.class, driver.getId()));
        assertEquals(new BigDecimal(commission).negate(), jdbc.queryForObject("select sum(amount) from balance_operations where driver_id=?", BigDecimal.class, driver.getId()));
        for (UUID order : orders) {
            assertEquals("COMPLETED", jdbc.queryForObject("select status from free_transport_requests where id=?", String.class, order));
            assertEquals(1, jdbc.queryForObject("select count(*) from status_history where entity_type='FREE_TRANSPORT_REQUEST' and entity_id=? and status='COMPLETED'", Integer.class, order));
            assertEquals(1, jdbc.queryForObject("select count(*) from notifications where target_id=? and type='ORDER_COMPLETED'", Integer.class, order));
        }
        var after = metrics();
        assertDelta(before, after, "completed", Integer.toString(count));
        assertDelta(before, after, "turnover", turnover);
        assertDelta(before, after, "commissions", commission);
    }

    private void assertDelta(Map<String, Object> before, Map<String, Object> after, String key, String expected) {
        BigDecimal delta = new BigDecimal(after.get(key).toString()).subtract(new BigDecimal(before.get(key).toString()));
        assertEquals(0, new BigDecimal(expected).compareTo(delta), key);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> metrics() {
        return (Map<String, Object>) statistics.read(StatisticsPeriod.resolve("all", null, null, Clock.systemUTC())).get("metrics");
    }

    private UUID acceptedOrder(String amount) {
        UUID listing = UUID.randomUUID();
        UUID order = UUID.randomUUID();
        listings.add(listing);
        orders.add(order);
        jdbc.update("""
                insert into free_transports(id,driver_id,vehicle_id,mode,area_label,area_latitude,area_longitude,
                    area_locality_key,area_locality_name,available_from,available_until,price_unit,price,status)
                values (?, ?, ?, 'AREA', 'Бишкек',42.8746,74.5698,'kg:bishkek','Бишкек',
                    now(),now()+interval '2 days','PER_TRIP',?,'BOOKED')
                """, listing, driver.getId(), vehicle, new BigDecimal(amount));
        jdbc.update("""
                insert into free_transport_requests(id,free_transport_id,client_id,requested_date,description,status)
                values (?,?,?,(now() at time zone 'Asia/Bishkek')::date,'Concurrent completion','ACCEPTED')
                """, order, listing, client.getId());
        return order;
    }

    private User account(RoleName role) {
        return users.create("Financial integration", "financial-" + UUID.randomUUID() + "@test.local",
                "unused", "+996700000119", Language.RU, role);
    }
}
