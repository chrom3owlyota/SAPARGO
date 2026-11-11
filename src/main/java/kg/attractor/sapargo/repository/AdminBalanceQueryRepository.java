package kg.attractor.sapargo.repository;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public class AdminBalanceQueryRepository {
    private static final String DRIVERS = """
            select u.id, u.name, u.email, u.phone, coalesce(b.amount, 0) as amount,
                   (select max(o.created_at) from balance_operations o where o.driver_id = u.id) as last_changed_at
            from users u
            left join driver_balances b on b.driver_id = u.id
            where exists (select 1 from user_roles ur join roles r on r.id = ur.role_id
                          where ur.user_id = u.id and r.role_name = 'DRIVER')
            """;

    private static final String FILTER = """
            where (cast(:text as varchar) is null
                or d.id = cast(:id as uuid)
                or lower(d.name collate "und-x-icu") like cast(:text as varchar) escape '!'
                or lower(d.email collate "und-x-icu") like cast(:text as varchar) escape '!'
                or (cast(:phone as varchar) <> '' and d.phone like cast(:phone as varchar) escape '!'))
              and (cast(:sign as varchar) is null
                or (cast(:sign as varchar) = 'POSITIVE' and d.amount > 0)
                or (cast(:sign as varchar) = 'ZERO' and d.amount = 0)
                or (cast(:sign as varchar) = 'NEGATIVE' and d.amount < 0))
            """;

    private static final RowMapper<Row> ROW = (rs, index) -> new Row(rs.getObject("id", UUID.class),
            rs.getString("name"), rs.getString("email"), rs.getString("phone"), rs.getBigDecimal("amount"),
            rs.getObject("last_changed_at", OffsetDateTime.class));

    private final NamedParameterJdbcTemplate jdbc;

    public AdminBalanceQueryRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Row> find(Filter filter, boolean descending, int limit, long offset) {
        String direction = descending ? "desc" : "asc";
        return jdbc.query("select * from (" + DRIVERS + ") d " + FILTER + " order by d.amount " + direction
                        + ", d.name, d.id limit :limit offset :offset",
                params(filter).addValue("limit", limit).addValue("offset", offset), ROW);
    }

    public long count(Filter filter) {
        Long total = jdbc.queryForObject("select count(*) from (" + DRIVERS + ") d " + FILTER, params(filter), Long.class);
        return total == null ? 0 : total;
    }

    public long negativeCount() {
        Long total = jdbc.queryForObject("select count(*) from (" + DRIVERS + ") d where d.amount < 0",
                new MapSqlParameterSource(), Long.class);
        return total == null ? 0 : total;
    }

    private static MapSqlParameterSource params(Filter filter) {
        return new MapSqlParameterSource()
                .addValue("text", filter.text())
                .addValue("id", filter.id())
                .addValue("phone", filter.phone())
                .addValue("sign", filter.sign());
    }

    public record Filter(String text, UUID id, String phone, String sign) {
    }

    public record Row(UUID id, String name, String email, String phone, BigDecimal amount,
                      OffsetDateTime lastChangedAt) {
    }
}
