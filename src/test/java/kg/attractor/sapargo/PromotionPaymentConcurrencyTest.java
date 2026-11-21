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
    private List<Map<String, Object>> batchItems(UUID... ids) {
        return Arrays.stream(ids).map(id -> Map.<String, Object>of("promotionId", id, "requestId", UUID.randomUUID())).toList();
    }
    private org.springframework.mock.web.MockHttpServletResponse batch(List<Map<String, Object>> items, String method, String outcome) throws Exception {
        return mvc.perform(post("/api/promotions/payments").with(user(owner.getEmail())).with(csrf()).contentType("application/json")
                .content(json.writeValueAsString(Map.of("items", items, "method", method, "outcome", outcome))))
                .andReturn().getResponse();
    }
    private BigDecimal total(UUID first, UUID second) {
        return jdbc.queryForObject("select sum(price) from listing_promotions where id in (?,?)", BigDecimal.class, first, second);
    }
    private int activePromotions() { return jdbc.queryForObject("select count(*) from promotion_history where owner_id=? and status='ACTIVE'", Integer.class, owner.getId()); }

    @Test void batchDirectPaymentActivatesEveryServiceWithoutChangingBalance() throws Exception {
        UUID first=create("BOOST"), second=create("HIGHLIGHT"); var items=batchItems(first,second);
        var original=batch(items,"DIRECT_DEMO","SUCCESS");
        assertEquals(200,original.getStatus()); assertEquals(2,json.readTree(original.getContentAsByteArray()).size());
        assertEquals(2,activePromotions());assertEquals(2,payments());assertEquals(0,operations());assertEquals(new BigDecimal("1000.00"),balance());
        var reversed=new ArrayList<>(items);Collections.reverse(reversed);
        var repeated=batch(reversed,"DIRECT_DEMO","SUCCESS");
        assertEquals(200,repeated.getStatus());
        assertEquals(json.readTree(original.getContentAsByteArray()),json.readTree(repeated.getContentAsByteArray()));
        assertEquals(2,payments());
        assertEquals(409,batch(items,"BALANCE","SUCCESS").getStatus());assertEquals(0,operations());
    }
    @Test void batchBalancePaymentChargesTheSavedTotalOnce() throws Exception {
        UUID first=create("BOOST"), second=create("HIGHLIGHT"); var items=batchItems(first,second); BigDecimal price=total(first,second);
        assertEquals(200,batch(items,"BALANCE","SUCCESS").getStatus());
        assertEquals(new BigDecimal("1000.00").subtract(price),balance());assertEquals(2,operations());assertEquals(2,payments());assertEquals(2,activePromotions());
        assertEquals(200,batch(items,"BALANCE","SUCCESS").getStatus());assertEquals(2,operations());
        assertEquals(2,jdbc.queryForObject("select count(*) from listing_promotions where owner_id=? and ends_at-starts_at=interval '24 hours'",Integer.class,owner.getId()));
    }
    @Test void batchInsufficientTotalDoesNotChargeEvenIfEachServiceIsAffordable() throws Exception {
        UUID first=create("BOOST"), second=create("HIGHLIGHT"); var items=batchItems(first,second);
        BigDecimal funds=jdbc.queryForObject("select max(price) from listing_promotions where owner_id=?",BigDecimal.class,owner.getId());
        jdbc.update("update driver_balances set amount=? where driver_id=?",funds,owner.getId());
        assertEquals(409,batch(items,"BALANCE","SUCCESS").getStatus());assertEquals(funds,balance());assertEquals(0,operations());assertEquals(0,activePromotions());
        assertEquals(2,payments());
        jdbc.update("update driver_balances set amount=1000 where driver_id=?",owner.getId());
        assertEquals(409,batch(items,"BALANCE","SUCCESS").getStatus());assertEquals(new BigDecimal("1000.00"),balance());assertEquals(2,payments());
        assertEquals(200,batch(batchItems(first,second),"BALANCE","SUCCESS").getStatus());assertEquals(2,operations());assertEquals(2,activePromotions());
    }
    @Test void batchDirectFailureLeavesEveryServiceUnpaid() throws Exception {
        var items=batchItems(create("BOOST"),create("HIGHLIGHT"));
        assertEquals(200,batch(items,"DIRECT_DEMO","FAILED").getStatus());assertEquals(2,payments());assertEquals(0,operations());assertEquals(0,activePromotions());
        assertEquals(409,batch(items,"DIRECT_DEMO","SUCCESS").getStatus());assertEquals(0,activePromotions());
    }
    @Test void identicalConcurrentBatchesHaveOnlyOneSetOfDebits() throws Exception {
        var items=batchItems(create("BOOST"),create("HIGHLIGHT"));
        assertEquals(List.of(200,200,200),parallel(List.of(() -> batch(items,"BALANCE","SUCCESS").getStatus(),() -> batch(items,"BALANCE","SUCCESS").getStatus(),() -> batch(items,"BALANCE","SUCCESS").getStatus())));
        assertEquals(2,operations());assertEquals(2,payments());assertEquals(2,activePromotions());
    }
    @Test void concurrentBatchesUsingDifferentMethodsCannotSplitTheServices() throws Exception {
        UUID first=create("BOOST"),second=create("HIGHLIGHT");
        var balanceItems=batchItems(first,second);var directItems=batchItems(first,second);
        var statuses=parallel(List.of(() -> batch(balanceItems,"BALANCE","SUCCESS").getStatus(),() -> batch(directItems,"DIRECT_DEMO","SUCCESS").getStatus()));
        assertEquals(1,statuses.stream().filter(status -> status==200).count());assertEquals(1,statuses.stream().filter(status -> status==409).count());
        assertEquals(2,payments());assertEquals(2,activePromotions());assertTrue(operations()==0 || operations()==2);
    }
    @Test void failureActivatingTheSecondServiceRollsBackTheWholeBatch() throws Exception {
        UUID first=create("BOOST"),second=create("HIGHLIGHT");var items=batchItems(first,second);
        UUID later=List.of(first,second).stream().max(Comparator.comparing(UUID::toString)).orElseThrow();
        String hook="batch_failure_"+UUID.randomUUID().toString().replace("-","");
        jdbc.execute("create function "+hook+"() returns trigger language plpgsql as $$ begin if new.id='"+later+"'::uuid and old.starts_at is null and new.starts_at is not null then raise exception 'Forced batch activation failure'; end if; return new; end $$");
        jdbc.execute("create trigger "+hook+" before update on listing_promotions for each row execute function "+hook+"()");
        try {
            assertEquals(500,batch(items,"BALANCE","SUCCESS").getStatus());
            assertEquals(new BigDecimal("1000.00"),balance());assertEquals(0,operations());assertEquals(0,payments());assertEquals(0,activePromotions());
        } finally {
            jdbc.execute("drop trigger if exists "+hook+" on listing_promotions");jdbc.execute("drop function if exists "+hook+"()");
        }
        assertEquals(200,batch(items,"BALANCE","SUCCESS").getStatus());assertEquals(2,operations());
    }
    @Test void batchRejectsDuplicatesMissingServicesAndUsersWithoutDriverRole() throws Exception {
        UUID first=create("BOOST"),second=create("HIGHLIGHT");
        assertEquals(400,batch(batchItems(first,first),"BALANCE","SUCCESS").getStatus());
        assertEquals(404,batch(batchItems(first,UUID.randomUUID()),"BALANCE","SUCCESS").getStatus());
        jdbc.update("delete from user_roles where user_id=? and role_id=(select id from roles where role_name='DRIVER')",owner.getId());
        assertEquals(403,batch(batchItems(first,second),"BALANCE","SUCCESS").getStatus());
        assertEquals(0,operations());assertEquals(0,payments());assertEquals(0,activePromotions());
        assertEquals(200,batch(batchItems(first,second),"DIRECT_DEMO","SUCCESS").getStatus());
    }

    private int operations(){return jdbc.queryForObject("select count(*) from balance_operations where driver_id=?",Integer.class,owner.getId());}
    private int payments(){return jdbc.queryForObject("select count(*) from promotion_payments where owner_id=?",Integer.class,owner.getId());}
    private BigDecimal balance(){return jdbc.queryForObject("select amount from driver_balances where driver_id=?",BigDecimal.class,owner.getId());}
}
