package kg.attractor.sapargo.service;
import org.junit.jupiter.api.Test;
import java.time.*;
import static org.junit.jupiter.api.Assertions.*;
class StatisticsPeriodTest {
    private final Clock clock=Clock.fixed(Instant.parse("2026-11-06T18:30:00Z"),ZoneOffset.UTC);
    @Test void bishkekDayAndInclusiveRollingWindows() {
        var today=StatisticsPeriod.resolve("today",null,null,clock);
        assertEquals(Instant.parse("2026-11-06T18:00:00Z"),today.from().toInstant());
        assertEquals(Instant.parse("2026-11-07T18:00:00Z"),today.to().toInstant());
        for (int n:new int[]{7,30}) {
            var p=StatisticsPeriod.resolve(n+"d",null,null,clock);
            assertEquals(Duration.ofDays(n),Duration.between(p.from(),p.to()));
        }
    }
    @Test void customIncludesEndAndRejectsInvalidRanges() {
        var d=LocalDate.of(2026,11,1);
        assertEquals(Duration.ofDays(1),Duration.between(StatisticsPeriod.resolve("custom",d,d,clock).from(),
                StatisticsPeriod.resolve("custom",d,d,clock).to()));
        assertThrows(RuntimeException.class,()->StatisticsPeriod.resolve("custom",null,d,clock));
        assertThrows(RuntimeException.class,()->StatisticsPeriod.resolve("custom",d,d.minusDays(1),clock));
        assertThrows(RuntimeException.class,()->StatisticsPeriod.resolve("custom",d,d.plusDays(10),clock));
        assertThrows(RuntimeException.class,()->StatisticsPeriod.resolve("unknown",null,null,clock));
    }
}
