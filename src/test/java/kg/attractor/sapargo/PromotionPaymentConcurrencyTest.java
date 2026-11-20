package kg.attractor.sapargo;

import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.Language;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.service.UserService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Run only against a disposable PostgreSQL test database, as other integration tests do. */
@SpringBootTest
@AutoConfigureMockMvc
class PromotionPaymentConcurrencyTest {
    @Autowired MockMvc mvc; @Autowired JdbcTemplate jdbc; @Autowired UserService users;
    @Autowired ObjectMapper json; @Autowired TransactionTemplate transactions;
    private User owner; private UUID vehicle; private UUID trip;
    @BeforeEach void setup() {
        owner = users.create("Promotion race", "promotion-" + UUID.randomUUID() + "@test.local", "unused", "+996700000005", Language.RU, RoleName.DRIVER);
        vehicle = UUID.randomUUID(); trip = UUID.randomUUID();
        jdbc.update("insert into vehicles(id,owner_id,vehicle_type,brand,model,license_plate,color,passenger_capacity) values (?,?,'CAR','Test','Test',?,'White',4)", vehicle, owner.getId(), "P" + vehicle.toString().substring(0,8));
        jdbc.update("insert into trips(id,driver_id,vehicle_id,from_label,to_label,departure_at,offered_seats,price_per_passenger) values (?,?,?,'A','B',now()+interval '7 days',2,100)", trip, owner.getId(), vehicle);
        jdbc.update("update driver_balances set amount = 1000 where driver_id = ?", owner.getId());
    }
    @AfterEach void cleanup() {
        if (owner == null) return;
        jdbc.update("delete from promotion_payments where owner_id = ?", owner.getId());
        jdbc.update("delete from balance_operations where driver_id = ?", owner.getId());
        jdbc.update("delete from listing_promotions where owner_id = ?", owner.getId());
        jdbc.update("delete from trips where driver_id = ?", owner.getId()); jdbc.update("delete from vehicles where id = ?", vehicle);
        jdbc.update("delete from driver_balances where driver_id = ?", owner.getId());
        jdbc.update("delete from user_roles where user_id = ?", owner.getId()); jdbc.update("delete from users where id = ?", owner.getId());
    }
    private UUID create(String kind) throws Exception { return create(kind, trip); }
    private UUID create(String kind, UUID listing) throws Exception {
        String path = "/api/promotions/listings/TRIP/" + listing;
        BigDecimal price = jdbc.queryForObject("select price from promotion_tariffs where kind = ?", BigDecimal.class, kind);
        var response = mvc.perform(post(path).with(user(owner.getEmail())).with(csrf()).contentType("application/json")
                .content("{\"kind\":\"%s\",\"expectedPrice\":%s}".formatted(kind,price))).andReturn().getResponse();
        assertEquals(201,response.getStatus()); return UUID.fromString(json.readTree(response.getContentAsByteArray()).get("id").asText());
    }
    private int pay(UUID id, UUID request, String method) throws Exception {
        return mvc.perform(post("/api/promotions/"+id+"/payments").with(user(owner.getEmail())).with(csrf()).contentType("application/json")
                .content("{\"requestId\":\"%s\",\"method\":\"%s\",\"outcome\":\"SUCCESS\"}".formatted(request,method)))
                .andReturn().getResponse().getStatus();
    }
    private List<Integer> parallel(List<Callable<Integer>> tasks) throws Exception {
        var executor = Executors.newFixedThreadPool(tasks.size()); var start = new CountDownLatch(1);
        try {
            var futures = new ArrayList<Future<Integer>>();
            for (var task:tasks) futures.add(executor.submit(() -> { start.await(); return task.call(); }));
            start.countDown(); var statuses = new ArrayList<Integer>();
            for (var future:futures) statuses.add(future.get(30,TimeUnit.SECONDS)); return statuses;
        } finally { executor.shutdownNow(); }
    }
    @Test void identicalConcurrentRequestsDebitOnce() throws Exception {
        UUID id=create("BOOST"), key=UUID.randomUUID();
        assertEquals(List.of(200,200,200,200),parallel(List.of(() -> pay(id,key,"BALANCE"),() -> pay(id,key,"BALANCE"),() -> pay(id,key,"BALANCE"),() -> pay(id,key,"BALANCE"))));
        assertEquals(1,operations()); assertEquals(1,payments());
    }
    @Test void concurrentDifferentMethodsHaveExactlyOneWinner() throws Exception {
        UUID id=create("BOOST");
        var statuses=parallel(List.of(() -> pay(id,UUID.randomUUID(),"BALANCE"),() -> pay(id,UUID.randomUUID(),"DIRECT_DEMO")));
        assertEquals(1,statuses.stream().filter(s->s==200).count()); assertEquals(1,statuses.stream().filter(s->s==409).count());
        assertEquals(1,payments()); assertTrue(operations()<=1);
        BigDecimal charged=jdbc.queryForObject("select coalesce(sum(amount),0) from balance_operations where driver_id=?",BigDecimal.class,owner.getId());
        assertEquals(new BigDecimal("1000.00").add(charged).setScale(2),balance());
    }
    @Test void differentServicesCannotOverdrawOneBalance() throws Exception {
        UUID other = UUID.randomUUID();
        jdbc.update("insert into trips(id,driver_id,vehicle_id,from_label,to_label,departure_at,offered_seats,price_per_passenger) values (?,?,?,'C','D',now()+interval '7 days',2,100)", other, owner.getId(), vehicle);
        UUID first=create("BOOST"), second=create("HIGHLIGHT", other);
        BigDecimal funds=jdbc.queryForObject("select greatest((select price from promotion_tariffs where kind='BOOST'),(select price from promotion_tariffs where kind='HIGHLIGHT'))",BigDecimal.class);
        jdbc.update("update driver_balances set amount=? where driver_id=?",funds,owner.getId());
        var statuses=parallel(List.of(() -> pay(first,UUID.randomUUID(),"BALANCE"),() -> pay(second,UUID.randomUUID(),"BALANCE")));
        assertEquals(1,statuses.stream().filter(s->s==200).count());assertEquals(1,statuses.stream().filter(s->s==409).count());
        assertEquals(1,operations());assertTrue(balance().signum()>=0);
        assertEquals(1,jdbc.queryForObject("select count(*) from promotion_payments where owner_id=? and outcome='FAILED'",Integer.class,owner.getId()));
    }
    @Test void failedTransactionRollsBackDebitPaymentAndActivation() throws Exception {
        UUID id=create("BOOST");
        assertThrows(IllegalStateException.class,() -> transactions.executeWithoutResult(status -> {
            try { assertEquals(200,pay(id,UUID.randomUUID(),"BALANCE")); } catch (Exception exception) { throw new IllegalStateException(exception); }
            throw new IllegalStateException("Failure after activation");
        }));
        assertEquals(new BigDecimal("1000.00"),balance());assertEquals(0,operations());assertEquals(0,payments());
        assertNull(jdbc.queryForObject("select starts_at from listing_promotions where id=?",Object.class,id));
    }
    private int operations(){return jdbc.queryForObject("select count(*) from balance_operations where driver_id=?",Integer.class,owner.getId());}
    private int payments(){return jdbc.queryForObject("select count(*) from promotion_payments where owner_id=?",Integer.class,owner.getId());}
    private BigDecimal balance(){return jdbc.queryForObject("select amount from driver_balances where driver_id=?",BigDecimal.class,owner.getId());}
}
