package kg.attractor.sapargo.repository;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Repository
public class StatusHistoryRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public StatusHistoryRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void attachAdminAction(UUID actionId) {
        jdbc.queryForObject("select set_config('sapargo.admin_action', :id, true)",
                Map.of("id", actionId.toString()), String.class);
    }

    public List<Entry> find(Map<String, UUID> entities) {
        if (entities.isEmpty()) return List.of();
        List<String> conditions = new ArrayList<>();
        MapSqlParameterSource params = new MapSqlParameterSource();
        int index = 0;
        for (Map.Entry<String, UUID> entity : entities.entrySet()) {
            conditions.add("(h.entity_type = :type" + index + " and h.entity_id = :id" + index + ")");
            params.addValue("type" + index, entity.getKey());
            params.addValue("id" + index, entity.getValue());
            index++;
        }
        return jdbc.query("""
                select h.entity_type, h.entity_id, h.status, h.changed_at, h.admin_action_id, a.reason
                from status_history h
                left join admin_actions a on a.id = h.admin_action_id
                where %s
                order by h.changed_at, h.id
                """.formatted(String.join(" or ", conditions)), params, (rs, row) -> new Entry(
                rs.getString("entity_type"), rs.getObject("entity_id", UUID.class), rs.getString("status"),
                rs.getObject("changed_at", OffsetDateTime.class), rs.getObject("admin_action_id", UUID.class),
                rs.getString("reason")));
    }

    public record Entry(String entityType, UUID entityId, String status, OffsetDateTime changedAt,
                        UUID adminActionId, String reason) {
    }
}
