package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.models.enums.CatalogKind;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.HashMap;
import java.util.Map;

@Repository
public class CatalogUsageRepository {
    private static final Map<CatalogKind, String> USAGE = Map.of(
            CatalogKind.SERVICE_TYPE, """
                    select 'TRIP' as code, count(*) as used from trips
                    union all select case when request_type = 'ANIMALS' then 'ANIMALS' else 'CARGO' end, count(*)
                      from cargo_requests group by request_type
                    union all select 'PARCEL_ORDER', count(*) from parcel_orders
                    union all select 'RIDE_REQUEST', count(*) from ride_requests
                    union all select 'FREE_TRANSPORT', count(*) from free_transports
                    """,
            CatalogKind.SERVICE_CATEGORY, """
                    select code, sum(used) as used from (
                      select service_category as code, count(*) as used from cargo_requests
                        where service_category is not null group by service_category
                      union all select service_category, count(*) from commission_settings
                        where service_category is not null group by service_category
                    ) usage group by code
                    """,
            CatalogKind.VEHICLE_TYPE, """
                    select code, sum(used) as used from (
                      select vehicle_type as code, count(*) as used from vehicles group by vehicle_type
                      union all select vehicle_type, count(*) from cargo_requests group by vehicle_type
                      union all select vehicle_type, count(*) from ride_requests
                        where vehicle_type is not null group by vehicle_type
                      union all select vehicle_type, count(*) from parcel_orders
                        where vehicle_type is not null group by vehicle_type
                      union all select vehicle_type, count(*) from commission_settings
                        where vehicle_type is not null group by vehicle_type
                    ) usage group by code
                    """,
            CatalogKind.BODY_TYPE, "select body_type as code, count(*) as used from vehicles where body_type is not null group by body_type",
            CatalogKind.PARCEL_CATEGORY, "select category as code, count(*) as used from parcel_orders group by category",
            CatalogKind.ANIMAL_TYPE, "select animal_type as code, count(*) as used from cargo_requests where animal_type is not null group by animal_type");

    private final NamedParameterJdbcTemplate jdbc;

    public CatalogUsageRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<String, Long> usage(CatalogKind kind) {
        Map<String, Long> result = new HashMap<>();
        jdbc.query(USAGE.get(kind), new MapSqlParameterSource(),
                rs -> { result.merge(rs.getString("code"), rs.getLong("used"), Long::sum); });
        return result;
    }
}
