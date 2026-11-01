package kg.attractor.sapargo.repository;

import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public class MyActivityRepository {
    private static final String FILTER = """
            where a.active = :active
              and ((:publications = true and a.publication = true)
                or (:publications = false and a.has_order = true))
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final String activity;
    private final RowMapper<Row> rowMapper;

    public MyActivityRepository(NamedParameterJdbcTemplate jdbc, ObjectMapper mapper) throws IOException {
        this.jdbc = jdbc;
        this.activity = new ClassPathResource("db/queries/my-activity.sql").getContentAsString(StandardCharsets.UTF_8);
        this.rowMapper = (rs, index) -> new Row(rs.getString("kind"), rs.getObject("id", UUID.class),
                mapper.readTree(rs.getString("parent")), json(mapper, rs.getString("entry")),
                json(mapper, rs.getString("vehicle")), json(mapper, rs.getString("person")),
                rs.getBoolean("active"), rs.getInt("pending_count"), rs.getInt("confirmed_count"),
                rs.getBoolean("has_order"), rs.getInt("priority"), rs.getBoolean("publication"));
    }

    public List<Row> find(Filter filter, int size, long offset) {
        return jdbc.query("select * from (" + activity + ") a " + FILTER
                        + " order by case when a.active then a.priority else 3 end, a.created_at desc, a.kind, a.id desc"
                        + " limit :size offset :offset",
                params(filter).addValue("size", size).addValue("offset", offset), rowMapper);
    }

    public long count(Filter filter) {
        Long count = jdbc.queryForObject("select count(*) from (" + activity + ") a " + FILTER,
                params(filter), Long.class);
        return count == null ? 0 : count;
    }

    private static MapSqlParameterSource params(Filter filter) {
        return new MapSqlParameterSource("userId", filter.userId()).addValue("role", filter.role())
                .addValue("active", filter.active()).addValue("publications", filter.publications())
                .addValue("now", filter.now()).addValue("today", filter.today());
    }

    private static JsonNode json(ObjectMapper mapper, String value) {
        return value == null ? mapper.nullNode() : mapper.readTree(value);
    }

    public record Filter(UUID userId, String role, boolean active, boolean publications,
                         OffsetDateTime now, LocalDate today) { }

    public record Row(String kind, UUID id, JsonNode parent, JsonNode entry, JsonNode vehicle, JsonNode person,
                      boolean active, int pending, int confirmed, boolean hasOrder, int priority, boolean publication) { }
}
