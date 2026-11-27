package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.repository.MyActivityRepository.Row;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MyActivityMapperTest {
    @Test
    void parcelActivityKeepsOptionalLocalTimeInBishkek() {
        var dated = MyActivityMapper.response(parcel("null"));
        assertEquals(LocalDate.of(2030, 1, 2), dated.date());
        assertNull(dated.departureAt());

        var timed = MyActivityMapper.response(parcel("\"12:30:00\""));
        assertEquals(dated.date(), timed.date());
        assertEquals(OffsetDateTime.parse("2030-01-02T12:30:00+06:00"), timed.departureAt());
    }

    private Row parcel(String time) {
        var json = new ObjectMapper();
        UUID id = UUID.randomUUID();
        var parent = json.readTree("""
                {"id":"%s","status":"OPEN","delivery_date":"2030-01-02",
                 "delivery_time":%s,"description":"Documents","budget":"300"}
                """.formatted(id, time));
        return new Row("parcel-publication", id, parent, json.nullNode(), json.nullNode(), json.nullNode(),
                true, 0, 0, false, 2, true);
    }
}
