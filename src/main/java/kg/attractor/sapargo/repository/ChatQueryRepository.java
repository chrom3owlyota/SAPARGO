package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.models.enums.OrderType;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public class ChatQueryRepository {
    private static final String ORDERS = """
            select 'PASSENGER' as type, pr.id, pr.status, pr.updated_at,
                   pr.passenger_id as customer_id, cu.name as customer_name, t.driver_id, du.name as driver_name,
                   coalesce(t.from_locality_name, t.from_label) as from_name,
                   coalesce(t.to_locality_name, t.to_label) as to_name,
                   t.departure_at, cast(null as date) as travel_date
            from passenger_requests pr
            join trips t on t.id = pr.trip_id
            join users cu on cu.id = pr.passenger_id
            join users du on du.id = t.driver_id
            where pr.passenger_id = :userId or t.driver_id = :userId
            union all
            select 'PARCEL', p.id, p.status, p.updated_at, p.sender_id, cu.name, t.driver_id, du.name,
                   coalesce(t.from_locality_name, t.from_label), coalesce(t.to_locality_name, t.to_label),
                   t.departure_at, cast(null as date)
            from parcel_requests p
            join trips t on t.id = p.trip_id
            join users cu on cu.id = p.sender_id
            join users du on du.id = t.driver_id
            where p.sender_id = :userId or t.driver_id = :userId
            union all
            select case when c.request_type = 'ANIMALS' then 'ANIMALS' else 'CARGO' end, c.id, c.status,
                   c.updated_at, c.client_id, cu.name, v.owner_id, du.name,
                   coalesce(c.from_locality_name, c.from_label), coalesce(c.to_locality_name, c.to_label),
                   c.departure_at, cast(null as date)
            from cargo_requests c
            join cargo_offers o on o.cargo_request_id = c.id and o.status = 'ACCEPTED'
            join vehicles v on v.id = o.vehicle_id
            join users cu on cu.id = c.client_id
            join users du on du.id = v.owner_id
            where c.client_id = :userId or v.owner_id = :userId
            union all
            select 'PARCEL_ORDER', po.id, po.status, po.updated_at, po.sender_id, cu.name, v.owner_id, du.name,
                   po.from_locality_name, po.to_locality_name, o.pickup_at, po.delivery_date
            from parcel_orders po
            join parcel_offers o on o.parcel_order_id = po.id and o.status = 'ACCEPTED'
            join vehicles v on v.id = o.vehicle_id
            join users cu on cu.id = po.sender_id
            join users du on du.id = v.owner_id
            where po.sender_id = :userId or v.owner_id = :userId
            union all
            select 'RIDE', r.id, r.status, r.updated_at, r.passenger_id, cu.name, o.driver_id, du.name,
                   r.from_locality_name, r.to_locality_name, r.departure_at, cast(null as date)
            from ride_requests r
            join lateral (
                select ro.driver_id from ride_offers ro
                where ro.ride_request_id = r.id and ro.status in ('ACCEPTED', 'CANCELLED')
                order by case when ro.status = 'ACCEPTED' then 0 else 1 end, ro.updated_at desc, ro.id
                limit 1) o on true
            join users cu on cu.id = r.passenger_id
            join users du on du.id = o.driver_id
            where r.passenger_id = :userId or o.driver_id = :userId
            union all
            select 'FREE_TRANSPORT', fr.id, fr.status, fr.updated_at, fr.client_id, cu.name, f.driver_id, du.name,
                   coalesce(f.from_locality_name, f.area_locality_name), f.to_locality_name,
                   cast(null as timestamptz), fr.requested_date
            from free_transport_requests fr
            join free_transports f on f.id = fr.free_transport_id
            join users cu on cu.id = fr.client_id
            join users du on du.id = f.driver_id
            where fr.client_id = :userId or f.driver_id = :userId
            """;

    private static final String ACTIVE = """
            ((o.type in ('PASSENGER', 'PARCEL') and o.status = 'CONFIRMED')
              or (o.type in ('CARGO', 'ANIMALS', 'PARCEL_ORDER', 'RIDE') and o.status = 'DRIVER_SELECTED')
              or (o.type = 'FREE_TRANSPORT' and o.status = 'ACCEPTED'))
            """;

    private static final String DIALOGS = """
            from (%s) o
            left join chat_conversations c on c.order_type = o.type and c.order_id = o.id
            left join lateral (
                select m.id, m.body, m.sender_id, m.automatic, m.created_at from chat_messages m
                where m.conversation_id = c.id order by m.id desc limit 1) lm on true
            left join chat_read_states r on r.conversation_id = c.id and r.user_id = :userId
            left join lateral (
                select count(*) as unread from chat_messages m
                where m.conversation_id = c.id and m.sender_id <> :userId
                  and m.id > coalesce(r.last_read_message_id, 0)) u on true
            where %s or lm.id is not null
            """.formatted(ORDERS, ACTIVE);

    private static final RowMapper<DialogRow> DIALOG = (rs, index) -> new DialogRow(
            OrderType.valueOf(rs.getString("type")), rs.getObject("id", UUID.class), rs.getString("status"),
            rs.getBoolean("active"), rs.getObject("customer_id", UUID.class), rs.getString("customer_name"),
            rs.getObject("driver_id", UUID.class), rs.getString("driver_name"), rs.getString("from_name"),
            rs.getString("to_name"), rs.getObject("departure_at", OffsetDateTime.class),
            rs.getObject("travel_date", LocalDate.class), (Long) rs.getObject("last_id"), rs.getString("last_body"),
            rs.getObject("last_sender_id", UUID.class), rs.getBoolean("last_automatic"),
            rs.getObject("last_at", OffsetDateTime.class), rs.getLong("unread"),
            rs.getObject("last_activity_at", OffsetDateTime.class));

    private final NamedParameterJdbcTemplate jdbc;

    public ChatQueryRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<DialogRow> findDialogs(UUID userId, int limit, long offset) {
        String sql = "select o.type, o.id, o.status, " + ACTIVE + " as active, o.customer_id, o.customer_name,"
                + " o.driver_id, o.driver_name, o.from_name, o.to_name, o.departure_at, o.travel_date,"
                + " lm.id as last_id, lm.body as last_body, lm.sender_id as last_sender_id,"
                + " coalesce(lm.automatic, false) as last_automatic, lm.created_at as last_at,"
                + " coalesce(lm.created_at, o.updated_at) as last_activity_at, u.unread " + DIALOGS
                + " order by coalesce(lm.created_at, o.updated_at) desc, o.type, o.id limit :limit offset :offset";
        return jdbc.query(sql, new MapSqlParameterSource("userId", userId)
                .addValue("limit", limit).addValue("offset", offset), DIALOG);
    }

    public long countDialogs(UUID userId) {
        Long total = jdbc.queryForObject("select count(*) " + DIALOGS,
                new MapSqlParameterSource("userId", userId), Long.class);
        return total == null ? 0 : total;
    }

    public long totalUnread(UUID userId) {
        Long total = jdbc.queryForObject("""
                select count(*) from chat_messages m
                join chat_conversations c on c.id = m.conversation_id
                left join chat_read_states r on r.conversation_id = c.id and r.user_id = :userId
                where (c.customer_id = :userId or c.driver_id = :userId)
                  and m.sender_id <> :userId and m.id > coalesce(r.last_read_message_id, 0)
                """, new MapSqlParameterSource("userId", userId), Long.class);
        return total == null ? 0 : total;
    }

    public long unreadDialogs(UUID userId) {
        Long total = jdbc.queryForObject("""
                select count(distinct m.conversation_id) from chat_messages m
                join chat_conversations c on c.id = m.conversation_id
                left join chat_read_states r on r.conversation_id = c.id and r.user_id = :userId
                where (c.customer_id = :userId or c.driver_id = :userId)
                  and m.sender_id <> :userId and m.id > coalesce(r.last_read_message_id, 0)
                """, new MapSqlParameterSource("userId", userId), Long.class);
        return total == null ? 0 : total;
    }

    public long unread(UUID conversationId, UUID userId) {
        Long total = jdbc.queryForObject("""
                select count(*) from chat_messages m
                left join chat_read_states r on r.conversation_id = m.conversation_id and r.user_id = :userId
                where m.conversation_id = :conversationId and m.sender_id <> :userId
                  and m.id > coalesce(r.last_read_message_id, 0)
                """, new MapSqlParameterSource("userId", userId).addValue("conversationId", conversationId), Long.class);
        return total == null ? 0 : total;
    }

    public long lastRead(UUID conversationId, UUID userId) {
        Long value = jdbc.queryForObject("""
                select coalesce((select last_read_message_id from chat_read_states
                                 where conversation_id = :conversationId and user_id = :userId), 0)
                """, new MapSqlParameterSource("userId", userId).addValue("conversationId", conversationId), Long.class);
        return value == null ? 0 : value;
    }

    public void markRead(UUID conversationId, UUID userId, long messageId) {
        jdbc.update("""
                insert into chat_read_states (conversation_id, user_id, last_read_message_id, updated_at)
                values (:conversationId, :userId, :messageId, now())
                on conflict (conversation_id, user_id) do update
                set last_read_message_id = greatest(chat_read_states.last_read_message_id, excluded.last_read_message_id),
                    updated_at = now()
                """, new MapSqlParameterSource("userId", userId).addValue("conversationId", conversationId)
                .addValue("messageId", messageId));
    }

    public void ensureConversation(OrderType type, UUID orderId, UUID customerId, UUID driverId) {
        jdbc.update("""
                insert into chat_conversations (order_type, order_id, customer_id, driver_id)
                values (:type, :orderId, :customerId, :driverId)
                on conflict (order_type, order_id) do nothing
                """, new MapSqlParameterSource("type", type.name()).addValue("orderId", orderId)
                .addValue("customerId", customerId).addValue("driverId", driverId));
    }

    public boolean autoReply(UUID conversationId, UUID authorId) {
        return jdbc.update("""
                insert into chat_messages (conversation_id, sender_id, client_message_id, body, automatic)
                select :conversationId, a.user_id, gen_random_uuid(), btrim(a.body), true
                from chat_auto_replies a
                where a.user_id = :authorId and a.enabled
                  and not exists (select 1 from chat_messages m
                                  where m.conversation_id = :conversationId and m.sender_id = :authorId)
                on conflict (conversation_id, sender_id) where automatic do nothing
                """, new MapSqlParameterSource("conversationId", conversationId).addValue("authorId", authorId)) > 0;
    }

    public AutoReply findAutoReply(UUID userId) {
        return jdbc.query("select enabled, body from chat_auto_replies where user_id = :userId",
                        new MapSqlParameterSource("userId", userId),
                        (rs, index) -> new AutoReply(rs.getBoolean("enabled"), rs.getString("body")))
                .stream().findFirst().orElse(new AutoReply(false, ""));
    }

    public void saveAutoReply(UUID userId, boolean enabled, String text) {
        jdbc.update("""
                insert into chat_auto_replies (user_id, enabled, body, updated_at)
                values (:userId, :enabled, :body, now())
                on conflict (user_id) do update
                set enabled = excluded.enabled, body = excluded.body, updated_at = now()
                """, new MapSqlParameterSource("userId", userId).addValue("enabled", enabled).addValue("body", text));
    }

    public record AutoReply(boolean enabled, String text) {
    }

    public record DialogRow(OrderType type, UUID id, String status, boolean active, UUID customerId,
                            String customerName, UUID driverId, String driverName, String from, String to,
                            OffsetDateTime departureAt, LocalDate date, Long lastMessageId, String lastMessageText,
                            UUID lastMessageSenderId, boolean lastMessageAutomatic, OffsetDateTime lastMessageAt,
                            long unreadCount, OffsetDateTime lastActivityAt) {
    }
}