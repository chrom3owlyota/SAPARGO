package kg.attractor.sapargo;

import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.Language;
import kg.attractor.sapargo.models.enums.RoleName;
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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest
@AutoConfigureMockMvc
class AdminDriverBalanceConcurrencyTest {
    @Autowired MockMvc mvc;
    @Autowired UserService users;
    @Autowired JdbcTemplate jdbc;
    private User driver;
    private User admin;

    @BeforeEach
    void setup() {
        driver = users.create("Balance admin race", "balance-admin-race-" + UUID.randomUUID() + "@test.local",
                "unused", "+996700000003", Language.RU, RoleName.DRIVER);
        admin = users.create("Balance admin", "balance-admin-" + UUID.randomUUID() + "@test.local",
                "unused", "+996700000004", Language.RU, RoleName.CLIENT);
        jdbc.update("insert into user_roles(user_id, role_id) select ?, id from roles where role_name = 'ADMIN'", admin.getId());
        jdbc.update("insert into driver_balances(driver_id, amount) values (?, 0) on conflict do nothing", driver.getId());
    }

    @AfterEach
    void cleanup() {
        jdbc.update("delete from admin_actions where admin_id = ?", admin.getId());
        jdbc.update("delete from balance_operations where driver_id = ?", driver.getId());
        jdbc.update("delete from driver_balances where driver_id = ?", driver.getId());
        for (User user : List.of(driver, admin)) {
            jdbc.update("delete from user_roles where user_id = ?", user.getId());
            jdbc.update("delete from users where id = ?", user.getId());
        }
    }

    @Test
    void parallelRetriesOfOneTopUpCreateOneOperation() throws Exception {
        UUID request = UUID.randomUUID();
        List<Integer> statuses = parallel(4, () -> topUp(request, "100"));
        assertEquals(1, statuses.stream().filter(status -> status == 201).count());
        assertEquals(3, statuses.stream().filter(status -> status == 200).count());
        assertEquals(new BigDecimal("100.00"), balance());
        assertEquals(1, operations());
    }

    @Test
    void parallelRetriesWithChangedDataCreateOneOperation() throws Exception {
        UUID request = UUID.randomUUID();
        var attempt = new AtomicInteger();
        List<Integer> statuses = parallel(4, () -> topUp(request, "100", "Квитанция " + attempt.incrementAndGet()));
        assertEquals(1, statuses.stream().filter(status -> status == 201).count());
        assertEquals(3, statuses.stream().filter(status -> status == 409).count());
        assertEquals(new BigDecimal("100.00"), balance());
        assertEquals(1, operations());
        assertEquals(1, jdbc.queryForObject("select count(*) from admin_actions where admin_id = ?",
                Integer.class, admin.getId()));
    }

    @Test
    void parallelDifferentOperationsDoNotLoseUpdates() throws Exception {
        List<Integer> statuses = parallel(4, () -> topUp(UUID.randomUUID(), "25"));
        assertEquals(List.of(201, 201, 201, 201), statuses);
        assertEquals(new BigDecimal("100.00"), balance());
        assertEquals(4, operations());
        assertEquals(4, jdbc.queryForObject("select count(*) from admin_actions where admin_id = ?",
                Integer.class, admin.getId()));
    }

    private int topUp(UUID request, String amount) throws Exception {
        return topUp(request, amount, "Наличные");
    }

    private int topUp(UUID request, String amount, String reason) throws Exception {
        return mvc.perform(post("/api/admin/balances/" + driver.getId() + "/top-ups")
                        .with(user(admin.getEmail()).roles("ADMIN")).with(csrf())
                        .contentType("application/json")
                        .content("{\"amount\":\"" + amount + "\",\"reason\":\"" + reason + "\",\"requestId\":\"" + request + "\"}"))
                .andReturn().getResponse().getStatus();
    }

    private List<Integer> parallel(int count, Callable<Integer> task) throws Exception {
        var executor = Executors.newFixedThreadPool(count);
        var start = new CountDownLatch(1);
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                futures.add(executor.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            List<Integer> result = new ArrayList<>();
            for (Future<Integer> future : futures) result.add(future.get(30, TimeUnit.SECONDS));
            return result;
        } finally {
            executor.shutdownNow();
        }
    }

    private BigDecimal balance() {
        return jdbc.queryForObject("select amount from driver_balances where driver_id = ?", BigDecimal.class,
                driver.getId());
    }

    private int operations() {
        return jdbc.queryForObject("select count(*) from balance_operations where driver_id = ?", Integer.class,
                driver.getId());
    }
}
