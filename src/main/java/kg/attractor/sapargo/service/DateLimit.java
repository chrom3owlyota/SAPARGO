package kg.attractor.sapargo.service;

import kg.attractor.sapargo.exception.ApiException;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Map;

public final class DateLimit {
    public static final String TOO_FAR = "date_too_far";
    private static final ZoneId BISHKEK = ZoneId.of("Asia/Bishkek");
    private static final int MONTHS = 6;

    private DateLimit() {
    }

    public static LocalDate lastDay(OffsetDateTime now) {
        return now.atZoneSameInstant(BISHKEK).toLocalDate().plusMonths(MONTHS);
    }

    public static boolean tooFar(LocalDate date, OffsetDateTime now) {
        return date != null && date.isAfter(lastDay(now));
    }

    public static boolean tooFar(OffsetDateTime value, OffsetDateTime now) {
        return value != null && tooFar(value.atZoneSameInstant(BISHKEK).toLocalDate(), now);
    }

    public static void check(String field, LocalDate date, OffsetDateTime now) {
        if (tooFar(date, now)) throw error(field);
    }

    public static void check(String field, OffsetDateTime value, OffsetDateTime now) {
        if (tooFar(value, now)) throw error(field);
    }

    public static void check(String field, LocalDate date) {
        check(field, date, OffsetDateTime.now());
    }

    public static void check(String field, OffsetDateTime value) {
        check(field, value, OffsetDateTime.now());
    }

    private static ApiException error(String field) {
        return new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of(field, TOO_FAR));
    }
}