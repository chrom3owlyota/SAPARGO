package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.models.enums.OrderType;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public class AdminOrderQueryRepository {
    private static final String ORDERS = """
            select 'PASSENGER' as type, pr.id, pr.public_id, pr.status, pr.created_at, pr.updated_at,
                   pr.passenger_id as customer_id, cu.name as customer_name, t.driver_id, du.name as driver_name,
                   coalesce(t.from_locality_name, t.from_label) as from_name,
                   coalesce(t.to_locality_name, t.to_label) as to_name,
                   t.departure_at, cast(null as date) as travel_date,
                   coalesce(pr.agreed_price, t.price_per_passenger) as price
            from passenger_requests pr
            join trips t on t.id = pr.trip_id
            join users cu on cu.id = pr.passenger_id
            join users du on du.id = t.driver_id
            union all
            select 'PARCEL', p.id, p.public_id, p.status, p.created_at, p.updated_at, p.sender_id, cu.name, t.driver_id, du.name,
                   coalesce(t.from_locality_name, t.from_label), coalesce(t.to_locality_name, t.to_label),
                   t.departure_at, cast(null as date), coalesce(p.price, t.parcel_price)
            from parcel_requests p
            join trips t on t.id = p.trip_id
            join users cu on cu.id = p.sender_id
            join users du on du.id = t.driver_id
            union all
            select case when c.request_type = 'ANIMALS' then 'ANIMALS' else 'CARGO' end, c.id, c.public_id, c.status,
                   c.created_at, c.updated_at, c.client_id, cu.name, v.owner_id, du.name,
                   coalesce(c.from_locality_name, c.from_label), coalesce(c.to_locality_name, c.to_label),
                   c.departure_at, cast(null as date), o.price
            from cargo_requests c
            join cargo_offers o on o.cargo_request_id = c.id and o.status = 'ACCEPTED'
            join vehicles v on v.id = o.vehicle_id
            join users cu on cu.id = c.client_id
            join users du on du.id = v.owner_id
            union all
            select 'PARCEL_ORDER', po.id, po.public_id, po.status, po.created_at, po.updated_at, po.sender_id, cu.name,
                   v.owner_id, du.name, po.from_locality_name, po.to_locality_name, o.pickup_at, po.delivery_date,
                   o.price
            from parcel_orders po
            join parcel_offers o on o.parcel_order_id = po.id and o.status = 'ACCEPTED'
            join vehicles v on v.id = o.vehicle_id
            join users cu on cu.id = po.sender_id
            join users du on du.id = v.owner_id
            union all
            select 'RIDE', r.id, r.public_id, r.status, r.created_at, r.updated_at, r.passenger_id, cu.name, o.driver_id, du.name,
                   r.from_locality_name, r.to_locality_name, r.departure_at, cast(null as date), o.price
            from ride_requests r
            join lateral (
                select ro.driver_id, ro.price from ride_offers ro
                where ro.ride_request_id = r.id and ro.status in ('ACCEPTED', 'CANCELLED')
                order by case when ro.status = 'ACCEPTED' then 0 else 1 end, ro.updated_at desc, ro.id
                limit 1) o on true
            join users cu on cu.id = r.passenger_id
            join users du on du.id = o.driver_id
            union all
            select 'FREE_TRANSPORT', fr.id, fr.public_id, fr.status, fr.created_at, fr.updated_at, fr.client_id, cu.name,
                   f.driver_id, du.name, coalesce(f.from_locality_name, f.area_locality_name), f.to_locality_name,
                   cast(null as timestamptz), fr.requested_date, coalesce(fr.agreed_price, f.price)
            from free_transport_requests fr
            join free_transports f on f.id = fr.free_transport_id
            join users cu on cu.id = fr.client_id
            join users du on du.id = f.driver_id
            """;

    private static final String FILTER = """
            where (cast(:publicId as varchar) is null or o.public_id = :publicId)
              and (cast(:type as varchar) is null or o.type = cast(:type as varchar))
              and (cast(:status as varchar) is null or o.status = cast(:status as varchar))
              and (cast(:participantId as uuid) is null
                or o.customer_id = cast(:participantId as uuid) or o.driver_id = cast(:participantId as uuid))
            """;

    private static final String COMPLAINABLE = """
            where (o.customer_id = :participant or o.driver_id = :participant)
              and (o.status in ('CONFIRMED', 'DRIVER_SELECTED', 'ACCEPTED', 'COMPLETED')
                or (o.status = 'CANCELLED' and (
                  o.type in ('CARGO', 'ANIMALS', 'PARCEL_ORDER', 'RIDE')
                  or exists (select 1 from status_history h where h.entity_id = o.id
                    and h.entity_type = case o.type when 'PASSENGER' then 'PASSENGER_REQUEST'
                      when 'PARCEL' then 'PARCEL_REQUEST' when 'FREE_TRANSPORT' then 'FREE_TRANSPORT_REQUEST' end
                    and h.status in ('CONFIRMED', 'ACCEPTED')))))
            """;

    private static final RowMapper<Row> ROW = (rs, index) -> new Row(OrderType.valueOf(rs.getString("type")),
            rs.getObject("id", UUID.class), rs.getString("public_id"), rs.getString("status"), rs.getObject("created_at", OffsetDateTime.class),
            rs.getObject("updated_at", OffsetDateTime.class), rs.getObject("customer_id", UUID.class),
            rs.getString("customer_name"), rs.getObject("driver_id", UUID.class), rs.getString("driver_name"),
            rs.getString("from_name"), rs.getString("to_name"), rs.getObject("departure_at", OffsetDateTime.class),
            rs.getObject("travel_date", LocalDate.class), rs.getBigDecimal("price"));

    private final NamedParameterJdbcTemplate jdbc;

    public AdminOrderQueryRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Row> find(OrderType type, String status, UUID participantId, String publicId, int limit, long offset) {
        MapSqlParameterSource params = params(type, status, participantId, publicId)
                .addValue("limit", limit).addValue("offset", offset);
        return jdbc.query("select * from (" + ORDERS + ") o " + FILTER
                + " order by o.created_at desc, o.id desc limit :limit offset :offset", params, ROW);
    }

    public long count(OrderType type, String status, UUID participantId, String publicId) {
        Long total = jdbc.queryForObject("select count(*) from (" + ORDERS + ") o " + FILTER,
                params(type, status, participantId, publicId), Long.class);
        return total == null ? 0 : total;
    }

    public List<Row> complaintOrders(UUID participant, int limit, long offset) {
        var params = new MapSqlParameterSource("participant", participant)
                .addValue("limit", limit).addValue("offset", offset);
        return jdbc.query("select * from (" + ORDERS + ") o " + COMPLAINABLE
                + " order by o.updated_at desc, o.type, o.id limit :limit offset :offset", params, ROW);
    }

    public long countComplaintOrders(UUID participant) {
        return jdbc.queryForObject("select count(*) from (" + ORDERS + ") o " + COMPLAINABLE,
                new MapSqlParameterSource("participant", participant), Long.class);
    }

    public java.util.Optional<Row> complaintOrder(UUID participant, OrderType type, UUID id) {
        var params = new MapSqlParameterSource("participant", participant)
                .addValue("type", type.name()).addValue("id", id);
        return jdbc.query("select * from (" + ORDERS + ") o " + COMPLAINABLE
                + " and o.type = :type and o.id = :id", params, ROW).stream().findFirst();
    }

    private static MapSqlParameterSource params(OrderType type, String status, UUID participantId, String publicId) {
        return new MapSqlParameterSource()
                .addValue("type", type == null ? null : type.name())
                .addValue("status", status)
                .addValue("participantId", participantId)
                .addValue("publicId", publicId);
    }

    public record Row(OrderType type, UUID id, String publicId, String status, OffsetDateTime createdAt, OffsetDateTime updatedAt,
                      UUID customerId, String customerName, UUID driverId, String driverName, String from, String to,
                      OffsetDateTime departureAt, LocalDate date, BigDecimal price) {
    }
}
