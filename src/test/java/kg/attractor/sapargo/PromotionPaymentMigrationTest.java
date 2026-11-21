package kg.attractor.sapargo;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

/** Exercises the new migration on a separate pre-migration schema inside a rolled-back transaction. */
@SpringBootTest
@Transactional
class PromotionPaymentMigrationTest {
    @Autowired JdbcTemplate jdbc;
    private final UUID owner=UUID.randomUUID(), admin=UUID.randomUUID(), trip=UUID.randomUUID(), oldTrip=UUID.randomUUID();
    private void script(String file) throws Exception {
        jdbc.execute(new ClassPathResource("db/changelog/changes/"+file).getContentAsString(StandardCharsets.UTF_8));
    }
    private void baseline() throws Exception {
        String schema="promotion_migration_"+UUID.randomUUID().toString().replace("-","");
        jdbc.execute("create schema "+schema); jdbc.execute("set local search_path to "+schema+", public");
        jdbc.execute("""
                create table users(id uuid primary key, name text);
                create table roles(id uuid primary key, role_name text);
                create table user_roles(user_id uuid, role_id uuid);
                create table user_restrictions(user_id uuid, lifted_at timestamptz, ends_at timestamptz);
                create table trips(id uuid primary key, driver_id uuid, departure_at timestamptz, status text, removed_at timestamptz);
                create table cargo_requests(id uuid primary key, client_id uuid, request_type text, departure_at timestamptz, status text, removed_at timestamptz);
                create table parcel_orders(id uuid primary key, sender_id uuid, delivery_date date, status text, removed_at timestamptz);
                create table ride_requests(id uuid primary key, passenger_id uuid, departure_at timestamptz, status text, removed_at timestamptz);
                create table free_transports(id uuid primary key, driver_id uuid, available_until timestamptz, status text, removed_at timestamptz);
                create table admin_actions(id uuid primary key, action text, target_type text, target_kind text,
                    constraint ck_admin_actions_action check (true), constraint ck_admin_actions_target check (true));
                """);
        jdbc.update("insert into users values (?,'Owner'),(?,'Admin')",owner,admin);
        jdbc.update("insert into trips values (?,?,now()+interval '7 days','PUBLISHED',null),(?,?,now()-interval '1 day','PUBLISHED',null)",trip,owner,oldTrip,owner);
        script("025-promotions.sql");script("027-driver-balance.sql");script("028-admin-driver-balances.sql");
    }
    private UUID legacy(UUID listing, boolean active, boolean paid) {
        UUID id=UUID.randomUUID();
        jdbc.update("insert into listing_promotions(id,listing_type,listing_id,owner_id,kind,price,demo_paid_at,starts_at,ends_at,activated_by) values (?,'TRIP',?,?,'BOOST',50,?,?,?,?)",id,listing,owner,
                paid?OffsetDateTime.now().minusHours(3):null,active?OffsetDateTime.now().minusHours(2):null,
                active?OffsetDateTime.now().plusHours(22):null,active?admin:null);return id;
    }
    @Test void migratesPendingPaymentsWithoutDebitsOrChangingActivePeriods() throws Exception {
        baseline(); UUID waiting=legacy(trip,false,true), unavailable=legacy(oldTrip,false,true), active=legacy(trip,true,true), unpaid=legacy(trip,false,false);
        OffsetDateTime original=jdbc.queryForObject("select ends_at from listing_promotions where id=?",OffsetDateTime.class,active);
        script("034-automatic-promotion-payments.sql");script("035-promotion-trigger-variable-names.sql");
        assertEquals("ACTIVE",status(waiting));assertEquals("SYSTEM",jdbc.queryForObject("select activation_source from listing_promotions where id=?",String.class,waiting));
        assertEquals("DISABLED",status(unavailable));assertEquals("LEGACY_UNAVAILABLE",jdbc.queryForObject("select termination_reason from listing_promotions where id=?",String.class,unavailable));
        assertEquals(original,jdbc.queryForObject("select ends_at from listing_promotions where id=?",OffsetDateTime.class,active));
        assertEquals("AWAITING_PAYMENT",status(unpaid));
        assertEquals(3,jdbc.queryForObject("select count(*) from promotion_payments where legacy",Integer.class));
        assertEquals(0,jdbc.queryForObject("select count(*) from balance_operations",Integer.class));
        assertEquals(0,jdbc.queryForObject("select count(*) from driver_balances",Integer.class));
        assertEquals(24,jdbc.queryForObject("select extract(epoch from ends_at-starts_at)/3600 from listing_promotions where id=?",Integer.class,waiting));
    }
    @Test void recordsExactExpiryAndNeverReactivatesOnReopening() throws Exception {
        baseline(); UUID id=legacy(trip,true,true);script("034-automatic-promotion-payments.sql");script("035-promotion-trigger-variable-names.sql");
        jdbc.update("update trips set status='CANCELLED' where id=?",trip);
        jdbc.update("update trips set status='PUBLISHED' where id=?",trip);
        assertEquals("DISABLED",status(id));
        assertEquals("LISTING_CLOSED",jdbc.queryForObject("select termination_reason from listing_promotions where id=?",String.class,id));
        UUID expiring=UUID.randomUUID();
        jdbc.update("insert into listing_promotions(id,listing_type,listing_id,owner_id,kind,price,demo_paid_at,starts_at,ends_at,activation_source) values (?,'TRIP',?,?,'BOOST',50,now()-interval '25 hours',now()-interval '25 hours',now()-interval '1 hour','SYSTEM')",expiring,trip,owner);
        jdbc.execute("select expire_promotions()");
        assertEquals("EXPIRED",status(expiring));
        assertEquals(Boolean.TRUE,jdbc.queryForObject("select terminated_at=ends_at from listing_promotions where id=?",Boolean.class,expiring));
    }
    @Test void closureTriggersCoverEveryListingKind() throws Exception {
        baseline();script("034-automatic-promotion-payments.sql");script("035-promotion-trigger-variable-names.sql");
        for(String kind:new String[]{"TRIP","CARGO","ANIMALS","PARCEL_ORDER","RIDE_REQUEST","FREE_TRANSPORT"}) {
            UUID listing=UUID.randomUUID(), promotion=UUID.randomUUID();String table;
            switch(kind) {
                case "TRIP" -> { table="trips"; jdbc.update("insert into trips values (?,?,now()+interval '7 days','PUBLISHED',null)",listing,owner); }
                case "CARGO","ANIMALS" -> {table="cargo_requests";jdbc.update("insert into cargo_requests values (?,?,?,now()+interval '7 days','OPEN',null)",listing,owner,kind);}
                case "PARCEL_ORDER" -> {table="parcel_orders";jdbc.update("insert into parcel_orders values (?,?,current_date+7,'OPEN',null)",listing,owner);}
                case "RIDE_REQUEST" -> {table="ride_requests";jdbc.update("insert into ride_requests values (?,?,now()+interval '7 days','OPEN',null)",listing,owner);}
                default -> {table="free_transports";jdbc.update("insert into free_transports values (?,?,now()+interval '7 days','OPEN',null)",listing,owner);}
            }
            jdbc.update("insert into listing_promotions(id,listing_type,listing_id,owner_id,kind,price,demo_paid_at,starts_at,ends_at,activation_source) values (?,?,?,?,'URGENT',50,now(),now(),now()+interval '24 hours','SYSTEM')",promotion,kind,listing,owner);
            jdbc.update("update "+table+" set status='CANCELLED' where id=?",listing);
            assertEquals("DISABLED",status(promotion),kind);
        }
    }
    @Test void updatesUnpromotedListingWithoutAmbiguousVariableBinding() throws Exception {
        baseline();script("034-automatic-promotion-payments.sql");script("035-promotion-trigger-variable-names.sql");
        assertEquals(1,jdbc.update("update trips set status='CANCELLED' where id=?",trip));
        assertEquals(0,jdbc.queryForObject("select count(*) from listing_promotions",Integer.class));
    }
    private String status(UUID id){return jdbc.queryForObject("select status from promotion_history where id=?",String.class,id);}
}
