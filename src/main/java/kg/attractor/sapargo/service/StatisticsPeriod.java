package kg.attractor.sapargo.service;

import java.time.*;
import kg.attractor.sapargo.exception.ApiException;
import org.springframework.http.HttpStatus;

public record StatisticsPeriod(OffsetDateTime from, OffsetDateTime to, boolean allTime) {
    public static StatisticsPeriod resolve(String period, LocalDate start, LocalDate end, Clock clock) {
        LocalDate today = LocalDate.now(clock.withZone(ZoneId.of("Asia/Bishkek")));
        LocalDate from;
        LocalDate to = today.plusDays(1);
        switch (period) {
            case "today" -> from = today;
            case "7d" -> from = today.minusDays(6);
            case "30d" -> from = today.minusDays(29);
            case "all" -> from = LocalDate.of(1970, 1, 1);
            case "custom" -> {
                if (start == null || end == null || end.isBefore(start) || end.isAfter(today)
                        || start.isBefore(LocalDate.of(1970, 1, 1))) throw invalid();
                from = start;
                to = end.plusDays(1);
            }
            default -> throw invalid();
        }
        ZoneId zone = ZoneId.of("Asia/Bishkek");
        return new StatisticsPeriod(from.atStartOfDay(zone).toOffsetDateTime(), to.atStartOfDay(zone).toOffsetDateTime(), period.equals("all"));
    }
    private static ApiException invalid() { return new ApiException(HttpStatus.BAD_REQUEST, "invalid_request"); }
}
