package kg.attractor.sapargo;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;
import javax.sql.DataSource;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@Transactional
@Sql("/db/reusable-demo-data.sql")
class DemoDataIntegrationTest {
    @Autowired DataSource dataSource;
    @Autowired JdbcTemplate jdbc;

    @Test
    void reloadingDemoDataReusesUsersAndOtherExistingRecords() {
        jdbc.update("update users set name='Existing user stays unchanged', phone='+996123456789' where id='ce644917-2810-58dc-bb37-c5d765d2b13d'");
        jdbc.update("update cargo_requests set status='CANCELLED' where id='c57ec37d-ec0e-52c8-8b3f-3ecd75c35914'");
        Map<String,Long> before=counts();
        var script=new ResourceDatabasePopulator(new ClassPathResource("db/reusable-demo-data.sql"));
        script.execute(dataSource);
        script.execute(dataSource);
        assertEquals(before,counts());
        assertEquals("Existing user stays unchanged",jdbc.queryForObject("select name from users where id='ce644917-2810-58dc-bb37-c5d765d2b13d'",String.class));
        assertEquals("+996123456789",jdbc.queryForObject("select phone from users where id='ce644917-2810-58dc-bb37-c5d765d2b13d'",String.class));
        assertEquals("CANCELLED",jdbc.queryForObject("select status from cargo_requests where id='c57ec37d-ec0e-52c8-8b3f-3ecd75c35914'",String.class));
    }

    @Test
    void demoVehiclesGetColorCodes() {
        new ResourceDatabasePopulator(new ClassPathResource("db/mentor/demo-vehicle-colors.sql")).execute(dataSource);
        assertEquals("WHITE",jdbc.queryForObject("select color from vehicles where id='c30c5640-2a82-55f1-88ca-dd6d7daf3fab'",String.class));
        assertEquals("BLUE",jdbc.queryForObject("select color from vehicles where id='bd780f3f-a575-5cb7-b393-cf1e1a0810db'",String.class));
    }

    private Map<String,Long> counts() {
        Map<String,Long> values=new LinkedHashMap<>();
        for(String table:List.of("users","user_roles","vehicles","trips","cargo_requests","parcel_orders","ride_requests","passenger_requests","parcel_requests","cargo_offers"))
            values.put(table,jdbc.queryForObject("select count(*) from "+table,Long.class));
        return values;
    }
}