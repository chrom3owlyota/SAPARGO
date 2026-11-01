package kg.attractor.sapargo.repository;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.UUID;

@Repository
public class CompletedTransportRepository {
    private static final String COUNT = """
            select count(*) from (
                select 'trip:' || t.id as transport from trips t
                  where t.driver_id = :userId and t.status = 'COMPLETED'
                union
                select 'trip:' || t.id from passenger_requests p join trips t on t.id = p.trip_id
                  where p.passenger_id = :userId and p.status in ('CONFIRMED', 'COMPLETED') and t.status = 'COMPLETED'
                union
                select 'parcel-request:' || p.id from parcel_requests p join trips t on t.id = p.trip_id
                  where p.sender_id = :userId and p.status in ('CONFIRMED', 'COMPLETED') and t.status = 'COMPLETED'
                union
                select 'cargo:' || c.id from cargo_requests c
                  join cargo_offers o on o.cargo_request_id = c.id and o.status = 'ACCEPTED'
                  join vehicles v on v.id = o.vehicle_id
                  where c.status = 'COMPLETED' and (c.client_id = :userId or v.owner_id = :userId)
                union
                select 'parcel-order:' || p.id from parcel_orders p
                  join parcel_offers o on o.parcel_order_id = p.id and o.status = 'ACCEPTED'
                  join vehicles v on v.id = o.vehicle_id
                  where p.status = 'COMPLETED' and (p.sender_id = :userId or v.owner_id = :userId)
                union
                select 'ride:' || r.id from ride_requests r
                  join ride_offers o on o.ride_request_id = r.id and o.status = 'ACCEPTED'
                  where r.status = 'COMPLETED' and (r.passenger_id = :userId or o.driver_id = :userId)
                union
                select 'free-request:' || r.id from free_transport_requests r
                  join free_transports f on f.id = r.free_transport_id
                  where r.status = 'COMPLETED' and (r.client_id = :userId or f.driver_id = :userId)
            ) completed
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public CompletedTransportRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public long countForUser(UUID userId) {
        Long count = jdbc.queryForObject(COUNT, Map.of("userId", userId), Long.class);
        return count == null ? 0 : count;
    }
}
