package kg.attractor.sapargo.service;

import kg.attractor.sapargo.exception.ApiException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.*;

class DateLimitTest {
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-04T13:00:00+06:00");

    @Test
    void lastDayIsSixCalendarMonthsAhead() {
        assertEquals(LocalDate.of(2027, 6, 4), DateLimit.lastDay(NOW));
    }

    @Test
    void missingDayMovesToEndOfMonth() {
        assertEquals(LocalDate.of(2027, 4, 30), DateLimit.lastDay(OffsetDateTime.parse("2026-10-31T10:00:00+06:00")));
        assertEquals(LocalDate.of(2027, 2, 28), DateLimit.lastDay(OffsetDateTime.parse("2026-08-31T10:00:00+06:00")));
    }

    @Test
    void todayIsTakenInKyrgyzstanTime() {
        OffsetDateTime lateEveningUtc = OffsetDateTime.parse("2026-10-31T19:00:00Z");
        assertEquals(LocalDate.of(2027, 5, 1), DateLimit.lastDay(lateEveningUtc));
    }

    @Test
    void lastDayIsAllowedAndNextDayIsNot() {
        assertFalse(DateLimit.tooFar(LocalDate.of(2027, 6, 4), NOW));
        assertTrue(DateLimit.tooFar(LocalDate.of(2027, 6, 5), NOW));
        assertFalse(DateLimit.tooFar(OffsetDateTime.parse("2027-06-04T23:59:00+06:00"), NOW));
        assertTrue(DateLimit.tooFar(OffsetDateTime.parse("2027-06-04T18:00:00Z"), NOW));
        assertFalse(DateLimit.tooFar((LocalDate) null, NOW));
    }

    @Test
    void checkReportsFieldError() {
        ApiException error = assertThrows(ApiException.class,
                () -> DateLimit.check("departureAt", OffsetDateTime.parse("2027-06-05T10:00:00+06:00"), NOW));
        assertEquals(400, error.getStatus().value());
        assertEquals("validation_failed", error.getCode());
        assertEquals("date_too_far", error.getFieldErrors().get("departureAt"));
        assertDoesNotThrow(() -> DateLimit.check("date", LocalDate.of(2027, 6, 4), NOW));
    }
}