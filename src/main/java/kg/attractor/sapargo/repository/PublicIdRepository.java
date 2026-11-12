package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.models.enums.OrderType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Locale;
import java.util.UUID;

@Repository
public class PublicIdRepository {
    private final JdbcTemplate jdbc;

    public PublicIdRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public String forOrder(OrderType type, UUID id) {
        String table = switch (type) {
            case PASSENGER -> "passenger_requests";
            case PARCEL -> "parcel_requests";
            case CARGO, ANIMALS -> "cargo_requests";
            case PARCEL_ORDER -> "parcel_orders";
            case RIDE -> "ride_requests";
            case FREE_TRANSPORT -> "free_transport_requests";
        };
        return jdbc.queryForObject("select public_id from public_ids where entity_table=? and entity_id=?",
                String.class, table, id);
    }

    public static String normalize(String value) {
        if (value == null || value.isBlank()) return null;
        String result = value.strip().toUpperCase(Locale.ROOT);
        return result.startsWith("#") ? result.substring(1) : result;
    }
}
