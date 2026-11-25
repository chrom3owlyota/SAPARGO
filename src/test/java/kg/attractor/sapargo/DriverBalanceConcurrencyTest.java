package kg.attractor.sapargo;

import kg.attractor.sapargo.dto.DriverBalanceTopUpRequest;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.service.DriverBalanceService;
import kg.attractor.sapargo.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class DriverBalanceConcurrencyTest {
    @Autowired DriverBalanceService balances;
    @Autowired UserService users;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate transactions;
    private User driver;
    private UUID setting;

    @BeforeEach
    void setup() {
        driver = users.create("Balance concurrency", "balance-race-" + UUID.randomUUID() + "@test.local",
                "unused", "+996700000002", Language.RU, RoleName.DRIVER);
        setting = UUID.randomUUID();
        jdbc.update("insert into commission_settings(id,scope,service_type,enabled,percent,updated_by,updated_at) values (?, 'SERVICE','FREE_TRANSPORT',true,10,?,now())",
                setting, driver.getId());
    }

    @AfterEach
    void cleanup() {
        if (driver == null) return;
        jdbc.update("delete from balance_operations where driver_id = ?", driver.getId());
        jdbc.update("delete from driver_balances where driver_id = ?", driver.getId());
        jdbc.update("delete from commission_settings where id = ?", setting);
        jdbc.update("delete from user_roles where user_id = ?", driver.getId());
        jdbc.update("delete from users where id = ?", driver.getId());
    }

    @Test
    void concurrentRetriesCreateOneCharge() throws Exception {
        UUID order = UUID.randomUUID();
        parallel(order, order);
        assertEquals(new BigDecimal("-10.00"), balances.current(driver).amount());
        assertEquals(1, balances.history(driver, 0, 10).totalElements());
    }

    @Test
    void concurrentOrdersDoNotLoseBalanceUpdates() throws Exception {
        parallel(UUID.randomUUID(), UUID.randomUUID());
        assertEquals(new BigDecimal("-20.00"), balances.current(driver).amount());
        assertEquals(2, balances.history(driver, 0, 10).totalElements());
    }

    @Test
    void failureRollsBackBalanceAndOperationTogether() {
        UUID order = UUID.randomUUID();
        assertThrows(IllegalStateException.class, () -> transactions.executeWithoutResult(status -> {
            charge(order);
            throw new IllegalStateException("Failure after charge");
        }));
        assertEquals(new BigDecimal("0.00"), balances.current(driver).amount());
        assertEquals(0, balances.history(driver, 0, 10).totalElements());
        charge(order);
        assertEquals(new BigDecimal("-10.00"), balances.current(driver).amount());
    }

    private void parallel(UUID first, UUID second) throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            var one = executor.submit(() -> { start.await(); charge(first); return true; });
            var two = executor.submit(() -> { start.await(); charge(second); return true; });
            start.countDown();
            assertTrue(one.get(30, TimeUnit.SECONDS));
            assertTrue(two.get(30, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void concurrentTopUpRetriesCreditOnce() throws Exception {
        UUID request = UUID.randomUUID();
        parallelTopUps(request, request);
        assertEquals(new BigDecimal("500.00"), balances.current(driver).amount());
        assertEquals(1, balances.history(driver, 0, 10).totalElements());
    }

    @Test
    void concurrentDifferentTopUpsDoNotLoseCredits() throws Exception {
        parallelTopUps(UUID.randomUUID(), UUID.randomUUID());
        assertEquals(new BigDecimal("1000.00"), balances.current(driver).amount());
        assertEquals(2, balances.history(driver, 0, 10).totalElements());
    }

    @Test
    void failureRollsBackTopUpAndOperationTogether() {
        var request = new DriverBalanceTopUpRequest(new BigDecimal("500"), UUID.randomUUID());
        assertThrows(IllegalStateException.class, () -> transactions.executeWithoutResult(status -> {
            balances.topUp(driver, request);
            throw new IllegalStateException("Failure after credit");
        }));
        assertEquals(new BigDecimal("0.00"), balances.current(driver).amount());
        assertEquals(0, balances.history(driver, 0, 10).totalElements());
        balances.topUp(driver, request);
        assertEquals(new BigDecimal("500.00"), balances.current(driver).amount());
    }

    private void parallelTopUps(UUID first, UUID second) throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            var one = executor.submit(() -> { start.await(); return balances.topUp(driver,
                    new DriverBalanceTopUpRequest(new BigDecimal("500"), first)); });
            var two = executor.submit(() -> { start.await(); return balances.topUp(driver,
                    new DriverBalanceTopUpRequest(new BigDecimal("500"), second)); });
            start.countDown();
            assertNotNull(one.get(30, TimeUnit.SECONDS));
            assertNotNull(two.get(30, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
    }

    private void charge(UUID order) {
        balances.charge(driver, OrderType.FREE_TRANSPORT, order, null, new BigDecimal("100.00"),
                "/details.html?type=free-transport&id=" + order);
    }
}
