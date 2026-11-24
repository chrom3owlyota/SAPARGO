package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.models.enums.CancellationKind;
import kg.attractor.sapargo.models.enums.OrderType;
import kg.attractor.sapargo.models.enums.RoleName;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.UUID;

@Repository
public class CancellationStatsRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public CancellationStatsRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean insert(OrderType type, UUID orderId, UUID initiatorId, RoleName role, CancellationKind kind,
                          String reason, OffsetDateTime cancelledAt) {
        return jdbc.update("""
                insert into order_cancellations
                    (order_type, order_id, initiator_id, initiator_role, kind, reason, cancelled_at)
                values (:type, :orderId, :initiatorId, :role, :kind, :reason, :cancelledAt)
                on conflict (order_type, order_id, initiator_id) do nothing
                """, new MapSqlParameterSource()
                .addValue("type", type.name())
                .addValue("orderId", orderId)
                .addValue("initiatorId", initiatorId)
                .addValue("role", role == null ? null : role.name())
                .addValue("kind", kind.name())
                .addValue("reason", reason)
                .addValue("cancelledAt", cancelledAt)) > 0;
    }

    public long agreedOrders(UUID userId, RoleName role, OffsetDateTime from, OffsetDateTime to) {
        String participant = role == RoleName.DRIVER ? "driver_id" : "client_id";
        Long count = jdbc.queryForObject("""
                select count(*) from agreed_orders a
                where a.%s = :userId and (
                    a.agreed_at between :from and :to or exists (
                        select 1 from order_cancellations c
                        where c.order_type = a.order_type and c.order_id = a.order_id
                          and c.initiator_id = :userId and c.initiator_role = :role and c.kind = 'USER'
                          and c.cancelled_at between :from and :to
                    )
                )
                """.formatted(participant), new MapSqlParameterSource()
                .addValue("userId", userId)
                .addValue("role", role.name())
                .addValue("from", from)
                .addValue("to", to), Long.class);
        return count == null ? 0 : count;
    }
}