package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.models.enums.ListingType;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Collection;
import java.util.UUID;

@Repository
public class AdminListingQueryRepository {
    private static final String LISTINGS = """
            select 'TRIP' as type, t.id, t.public_id, t.driver_id as author_id, u.name as author_name, t.status,
                   coalesce(t.from_locality_name, t.from_label) as from_name,
                   coalesce(t.to_locality_name, t.to_label) as to_name,
                   t.departure_at, cast(null as date) as travel_date, t.created_at, t.removed_at, t.removal_reason,
                   (t.status = 'PUBLISHED' and t.departure_at > :now) as active,
                   case when t.offered_seats = 0 then t.parcel_price else t.price_per_passenger end as price,
                   (t.offered_seats > 0 and t.allows_parcels) as has_parcel, t.parcel_price
            from trips t join users u on u.id = t.driver_id
            union all
            select case when c.request_type = 'ANIMALS' then 'ANIMALS' else 'CARGO' end, c.id, c.public_id, c.client_id, u.name,
                   c.status, coalesce(c.from_locality_name, c.from_label), coalesce(c.to_locality_name, c.to_label),
                   c.departure_at, cast(null as date), c.created_at, c.removed_at, c.removal_reason,
                   (c.status = 'OPEN' and c.departure_at > :now), c.budget, false, null
            from cargo_requests c join users u on u.id = c.client_id
            union all
            select 'PARCEL_ORDER', p.id, p.public_id, p.sender_id, u.name, p.status, p.from_locality_name, p.to_locality_name,
                   cast(null as timestamptz), p.delivery_date, p.created_at, p.removed_at, p.removal_reason,
                   (p.status = 'OPEN' and p.delivery_date >= :today), p.budget, false, null
            from parcel_orders p join users u on u.id = p.sender_id
            union all
            select 'RIDE_REQUEST', r.id, r.public_id, r.passenger_id, u.name, r.status, r.from_locality_name, r.to_locality_name,
                   r.departure_at, cast(null as date), r.created_at, r.removed_at, r.removal_reason,
                   (r.status = 'OPEN' and r.departure_at > :now), r.desired_price, false, null
            from ride_requests r join users u on u.id = r.passenger_id
            union all
            select 'FREE_TRANSPORT', f.id, f.public_id, f.driver_id, u.name, f.status,
                   coalesce(f.from_locality_name, f.from_label, f.area_locality_name, f.area_label),
                   coalesce(f.to_locality_name, f.to_label),
                   f.available_from, cast(null as date), f.created_at, f.removed_at, f.removal_reason,
                   (f.status = 'OPEN' and f.available_until > :now), f.price, false, null
            from free_transports f join users u on u.id = f.driver_id
            """;

    private static final String FILTER = """
            where (cast(:publicId as varchar) is null or l.public_id = :publicId)
              and (cast(:type as varchar) is null or l.type = cast(:type as varchar))
              and (cast(:id as uuid) is null or l.id = cast(:id as uuid))
              and (cast(:authorId as uuid) is null or l.author_id = cast(:authorId as uuid))
              and (cast(:status as varchar) is null or l.status = cast(:status as varchar))
              and (cast(:removed as boolean) is null or (l.removed_at is not null) = cast(:removed as boolean))
              and (cast(:text as varchar) is null
                or lower(l.author_name collate "und-x-icu") like cast(:text as varchar) escape '!'
                or lower(l.from_name collate "und-x-icu") like cast(:text as varchar) escape '!'
                or lower(l.to_name collate "und-x-icu") like cast(:text as varchar) escape '!')
            """;

    private static final RowMapper<Row> ROW = (rs, index) -> new Row(ListingType.valueOf(rs.getString("type")),
            rs.getObject("id", UUID.class), rs.getString("public_id"), rs.getObject("author_id", UUID.class), rs.getString("author_name"),
            rs.getString("status"), rs.getString("from_name"), rs.getString("to_name"),
            rs.getObject("departure_at", OffsetDateTime.class), rs.getObject("travel_date", LocalDate.class),
            rs.getObject("created_at", OffsetDateTime.class), rs.getObject("removed_at", OffsetDateTime.class),
            rs.getString("removal_reason"), rs.getBoolean("active"), rs.getString("price"),
            rs.getBoolean("has_parcel"), rs.getString("parcel_price"));

    private final NamedParameterJdbcTemplate jdbc;

    public AdminListingQueryRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void lockListing(ListingType type, UUID id) {
        String table = switch (type) {
            case TRIP -> "trips";
            case CARGO, ANIMALS -> "cargo_requests";
            case PARCEL_ORDER -> "parcel_orders";
            case RIDE_REQUEST -> "ride_requests";
            case FREE_TRANSPORT -> "free_transports";
        };
        jdbc.queryForList("select id from " + table + " where id = :id for update",
                new MapSqlParameterSource("id", id), UUID.class);
    }

    public List<Row> byIds(ListingType type, Collection<UUID> ids, OffsetDateTime now, LocalDate today) {
        var params = new MapSqlParameterSource("type", type.name()).addValue("ids", ids)
                .addValue("now", now).addValue("today", today);
        return jdbc.query("select * from (" + LISTINGS + ") l where l.type = :type and l.id in (:ids)", params, ROW);
    }

    public List<Row> find(Filter filter, OffsetDateTime now, LocalDate today, int limit, long offset) {
        MapSqlParameterSource params = params(filter, now, today).addValue("limit", limit).addValue("offset", offset);
        return jdbc.query("select * from (" + LISTINGS + ") l " + FILTER
                + " order by l.created_at desc, l.id desc limit :limit offset :offset", params, ROW);
    }

    public long count(Filter filter, OffsetDateTime now, LocalDate today) {
        Long total = jdbc.queryForObject("select count(*) from (" + LISTINGS + ") l " + FILTER,
                params(filter, now, today), Long.class);
        return total == null ? 0 : total;
    }

    private static MapSqlParameterSource params(Filter filter, OffsetDateTime now, LocalDate today) {
        return new MapSqlParameterSource()
                .addValue("now", now)
                .addValue("today", today)
                .addValue("type", filter.type() == null ? null : filter.type().name())
                .addValue("id", filter.id())
                .addValue("authorId", filter.authorId())
                .addValue("status", filter.status())
                .addValue("removed", filter.removed())
                .addValue("text", filter.text())
                .addValue("publicId", filter.publicId());
    }

    public record Filter(ListingType type, UUID id, UUID authorId, String status, Boolean removed, String text, String publicId) {
    }

    public record Row(ListingType type, UUID id, String publicId, UUID authorId, String authorName, String status, String from,
                      String to, OffsetDateTime departureAt, LocalDate date, OffsetDateTime createdAt,
                      OffsetDateTime removedAt, String removalReason, boolean active, String price,
                      boolean hasSeparateParcelPrice, String parcelPrice) {
    }
}
