package kg.attractor.sapargo;

import kg.attractor.sapargo.repository.AdminStatisticsRepository;
import kg.attractor.sapargo.service.StatisticsPeriod;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Sql({"/db/reusable-demo-data.sql", "/db/mentor/free-transport-demo.sql", "/db/complaints-accepted-orders.sql"})
class AdminStatisticsIntegrationTest {
    @Autowired AdminStatisticsRepository statistics;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    private Map<String,Object> all() { return statistics.read(StatisticsPeriod.resolve("all",null,null,Clock.systemUTC())); }
    @SuppressWarnings("unchecked")
    private Map<String,Object> metrics(Map<String,Object> response) { return (Map<String,Object>)response.get("metrics"); }
    private long number(Map<String,Object> values,String key) { return ((Number)values.get(key)).longValue(); }
    private BigDecimal amount(Map<String,Object> values,String key) { return new BigDecimal(values.get(key).toString()); }

    @Test void allRequestsCountOnceIncludingUnselectedRequestsAndNoIncomeFromSettings() {
        var data=all(); var m=metrics(data);
        long expected=0;
        for (String table:List.of("passenger_requests","parcel_requests","cargo_requests","parcel_orders","ride_requests","free_transport_requests"))
            expected+=jdbc.queryForObject("select count(*) from "+table,Long.class);
        assertEquals(expected,number(m,"created"));
        assertEquals(0,amount(m,"commissions").signum());
        @SuppressWarnings("unchecked") var types=(List<Map<String,Object>>)data.get("types");
        assertEquals(expected,types.stream().mapToLong(row->((Number)row.get("count")).longValue()).sum());
    }

    @Test void completedOrdersUseSnapshotsAndRetriesNeverDuplicateMoney() throws Exception {
        jdbc.update("delete from user_restrictions");
        jdbc.update("delete from commission_settings");
        jdbc.update("insert into commission_settings(id,scope,enabled,percent,updated_by,updated_at) select gen_random_uuid(),'GENERAL',true,10,id,now() from users where email='client2@demo.test'");
        var before=metrics(all());
        Departures.reach(jdbc);
        for (String path:List.of("/api/trips/a5de4d25-3b67-5e98-868b-d72ea4cd3f69",
                "/api/cargo-requests/c57ec37d-ec0e-52c8-8b3f-3ecd75c35914",
                "/api/animal-requests/caa86e97-0d3d-5c7f-844e-2412fd6d6564",
                "/api/parcel-orders/dfcbc8cd-b77e-5306-840f-f758cc9166ab",
                "/api/ride-requests/836e5db0-0ebf-5703-b17e-42fdf951e533",
                "/api/free-transport-requests/6bd48276-4243-5a59-a01d-6ad63328a419")) {
            for(int n=0;n<2;n++) mvc.perform(post(path+"/complete").with(csrf()).with(user("driver2@demo.test")))
                    .andExpect(status().isOk());
        }
        var after=metrics(all());
        assertEquals(7,number(after,"completed")-number(before,"completed"));
        assertEquals(0,new BigDecimal("8300").compareTo(amount(after,"turnover").subtract(amount(before,"turnover"))));
        assertEquals(0,new BigDecimal("830").compareTo(amount(after,"commissions")));
        jdbc.update("update commission_settings set percent=90");
        jdbc.update("update free_transports set price=999999 where id='66be4358-982c-5e5f-bd50-ed09287438ac'");
        assertEquals(after,metrics(all()));
        mvc.perform(get("/api/admin/statistics").with(user("client2@demo.test").roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.metrics.commissions").value(830));
    }

    @Test void datesUseEventTimeAndBishkekExclusiveEnd() throws Exception {
        jdbc.update("delete from user_restrictions");
        String id="6bd48276-4243-5a59-a01d-6ad63328a419";
        UUID cancelled=UUID.fromString("d90b0520-1389-5bb6-8976-b9e165064c9c");
        Departures.reach(jdbc);
        mvc.perform(post("/api/free-transport-requests/"+id+"/complete")
                .with(csrf()).with(user("driver2@demo.test"))).andExpect(status().isOk());
        // Move only the two demo requests used by this test outside the measured days.
        // Other orders and their historical events must remain part of the baseline.
        jdbc.update("update free_transport_requests set created_at='2026-10-01T00:00:00Z', updated_at='2026-10-01T00:00:00Z' where id=?::uuid",id);
        jdbc.update("update status_history set changed_at='2026-10-01T00:00:00Z' where entity_type='FREE_TRANSPORT_REQUEST' and entity_id=?::uuid and status='COMPLETED'",id);
        // Preserve the generated snapshot and recreate this test fixture at its target time.
        // Production operations remain immutable; the trigger stays enabled throughout the test.
        var operation = jdbc.queryForMap("select * from balance_operations where order_type='FREE_TRANSPORT' and order_id=?::uuid and type='COMMISSION'", id);
        jdbc.update("delete from balance_operations where id=?", operation.get("id"));
        jdbc.update("update free_transport_requests set status='CANCELLED', updated_at='2026-10-01T00:00:00Z' where id=?",cancelled);
        jdbc.update("update status_history set changed_at='2026-10-01T00:00:00Z' where entity_type='FREE_TRANSPORT_REQUEST' and entity_id=? and status='CANCELLED'",cancelled);

        // Regression: the user's database already had 11 orders on November 2.
        for(int n=0;n<11;n++) jdbc.update("""
                insert into free_transport_requests(id,free_transport_id,client_id,requested_date,description,status,created_at,updated_at)
                values (?, '66be4358-982c-5e5f-bd50-ed09287438ac', 'e4cc9edc-35f6-5b88-98f0-9f16dde02131',
                        '2026-11-02', 'Existing historical request', 'REJECTED', '2026-11-01T18:00:00Z', '2026-11-01T18:00:00Z')
                """,UUID.randomUUID());
        Clock clock=Clock.fixed(Instant.parse("2026-11-07T00:00:00Z"),ZoneOffset.UTC);
        LocalDate first=LocalDate.of(2026,11,1), second=first.plusDays(1);
        var dayOne=StatisticsPeriod.resolve("custom",first,first,clock);
        var dayTwo=StatisticsPeriod.resolve("custom",second,second,clock);
        var beforeA=metrics(statistics.read(dayOne));
        var beforeB=metrics(statistics.read(dayTwo));
        assertTrue(number(beforeB,"created")>=11);

        jdbc.update("update free_transport_requests set created_at='2026-10-31T18:00:00Z', updated_at='2026-11-05T00:00:00Z' where id=?::uuid",id);
        jdbc.update("update status_history set changed_at='2026-11-01T18:00:00Z' where entity_type='FREE_TRANSPORT_REQUEST' and entity_id=?::uuid and status='COMPLETED'",id);
        jdbc.update("""
                insert into balance_operations(id,driver_id,type,amount,balance_after,reason,
                    order_type,order_id,order_link,order_amount,commission_percent,commission_enabled,commission_scope,created_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, '2026-11-01T17:59:59Z')
                """, operation.get("id"), operation.get("driver_id"), operation.get("type"),
                operation.get("amount"), operation.get("balance_after"), operation.get("reason"),
                operation.get("order_type"), operation.get("order_id"), operation.get("order_link"),
                operation.get("order_amount"), operation.get("commission_percent"),
                operation.get("commission_enabled"), operation.get("commission_scope"));
        jdbc.update("update free_transport_requests set updated_at='2026-11-05T00:00:00Z' where id=?",cancelled);
        jdbc.update("update status_history set changed_at='2026-11-01T17:59:59Z' where entity_type='FREE_TRANSPORT_REQUEST' and entity_id=? and status='CANCELLED'",cancelled);
        var a=metrics(statistics.read(dayOne));
        var b=metrics(statistics.read(dayTwo));
        assertEquals(number(beforeA,"cancelled")+1,number(a,"cancelled"));
        assertEquals(number(beforeB,"cancelled"),number(b,"cancelled"));
        assertEquals(number(beforeA,"created")+1,number(a,"created"));
        assertEquals(number(beforeA,"completed"),number(a,"completed"));
        assertEquals(number(beforeB,"created"),number(b,"created"));
        assertEquals(number(beforeB,"completed")+1,number(b,"completed"));
        assertEquals(0,amount(beforeA,"turnover").compareTo(amount(a,"turnover")));
        assertEquals(0,amount(beforeB,"commissions").compareTo(amount(b,"commissions")));
        BigDecimal total=jdbc.queryForObject("select order_amount from balance_operations where type='COMMISSION' and order_type='FREE_TRANSPORT' and order_id=?::uuid",BigDecimal.class,id);
        BigDecimal fee=jdbc.queryForObject("select -amount from balance_operations where type='COMMISSION' and order_type='FREE_TRANSPORT' and order_id=?::uuid",BigDecimal.class,id);
        assertEquals(0,total.compareTo(amount(b,"turnover").subtract(amount(beforeB,"turnover"))));
        assertEquals(0,fee.compareTo(amount(a,"commissions").subtract(amount(beforeA,"commissions"))));
        mvc.perform(get("/api/admin/statistics").param("period","custom")
                        .param("start","2026-11-01").param("end","2026-11-02")
                        .with(user("client2@demo.test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.daily[0].day").value("2026-11-01"))
                .andExpect(jsonPath("$.daily[1].day").value("2026-11-02"));
    }

    @Test void emptyPeriodHasZerosAndDailyCountsMatchTotals() {
        var empty=statistics.read(StatisticsPeriod.resolve("custom",LocalDate.of(1970,1,1),LocalDate.of(1970,1,1),Clock.systemUTC()));
        metrics(empty).values().forEach(value->assertEquals(0, new BigDecimal(value.toString()).signum()));
        assertEquals(List.of(),empty.get("daily")); assertEquals(List.of(),empty.get("types"));
        var data=all();
        @SuppressWarnings("unchecked") var daily=(List<Map<String,Object>>)data.get("daily");
        for (String key : metrics(data).keySet()) {
            String dailyKey = key.equals("commissions") ? "commission" : key;
            BigDecimal sum = daily.stream().map(row -> amount(row, dailyKey)).reduce(BigDecimal.ZERO, BigDecimal::add);
            assertEquals(0, amount(metrics(data), key).compareTo(sum), key);
        }
    }
}
