package kg.attractor.sapargo;

import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

final class Departures {
    private static final String PAST = "now() - interval '1 minute'";
    private static final String TODAY = "(now() at time zone 'Asia/Bishkek')::date";

    private Departures() { }

    static void reach(JdbcTemplate jdbc) {
        jdbc.update("update trips set departure_at = " + PAST + " where departure_at > now()");
        jdbc.update("update cargo_requests set departure_at = " + PAST
                + " where status = 'DRIVER_SELECTED' and departure_at > now()");
        jdbc.update("update ride_requests set departure_at = " + PAST
                + " where status = 'DRIVER_SELECTED' and departure_at > now()");
        jdbc.update("update parcel_offers set pickup_at = " + PAST + " where status = 'ACCEPTED' and pickup_at > now()");
        jdbc.update("update free_transports f set available_from = " + PAST
                + " where available_from > now() and available_until > now() and exists (select 1 from free_transport_requests r"
                + " where r.free_transport_id = f.id and r.status = 'ACCEPTED')");
        jdbc.update("update free_transport_requests set requested_date = " + TODAY
                + " where status = 'ACCEPTED' and requested_date > " + TODAY);
    }

    static void trip(JdbcTemplate jdbc, Object id) {
        jdbc.update("update trips set departure_at = " + PAST + " where id = ?", uuid(id));
    }

    static void cargo(JdbcTemplate jdbc, Object id) {
        jdbc.update("update cargo_requests set departure_at = " + PAST + " where id = ?", uuid(id));
    }

    static void ride(JdbcTemplate jdbc, Object id) {
        jdbc.update("update ride_requests set departure_at = " + PAST + " where id = ?", uuid(id));
    }

    static void parcelOrder(JdbcTemplate jdbc, Object id) {
        jdbc.update("update parcel_offers set pickup_at = " + PAST + " where parcel_order_id = ? and status = 'ACCEPTED'",
                uuid(id));
    }

    static void freeTransportRequest(JdbcTemplate jdbc, Object id) {
        jdbc.update("update free_transports f set available_from = " + PAST
                + " from free_transport_requests r where r.free_transport_id = f.id and r.id = ? and f.available_from > now()",
                uuid(id));
        jdbc.update("update free_transport_requests set requested_date = " + TODAY
                + " where id = ? and requested_date > " + TODAY, uuid(id));
    }

    private static UUID uuid(Object id) {
        return id instanceof UUID value ? value : UUID.fromString(id.toString());
    }
}
