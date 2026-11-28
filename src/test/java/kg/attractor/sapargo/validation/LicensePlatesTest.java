package kg.attractor.sapargo.validation;

import kg.attractor.sapargo.config.LicensePlateProperties;
import kg.attractor.sapargo.exception.ApiException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LicensePlatesTest {
    private final LicensePlates plates = new LicensePlates(new LicensePlateProperties(
            List.of("01", "02", "03", "04", "05", "06", "07", "08", "09", "10", "11"),
            List.of("A", "B", "C", "D", "E", "F", "H", "I", "N", "O", "S", "T", "Z")));

    @Test
    void acceptsStandardPlate() {
        assertEquals("01123ABC", plates.validate("01 123 ABC", "licensePlate"));
        assertEquals(LicensePlates.Format.STANDARD, LicensePlates.format("01123ABC"));
    }

    @Test
    void acceptsLegacyPlate() {
        assertEquals("B1234AB", plates.validate("B 1234 AB", "licensePlate"));
        assertEquals(LicensePlates.Format.LEGACY, LicensePlates.format("B1234AB"));
    }

    @Test
    void acceptsLegalEntityPlate() {
        assertEquals("01123AB", plates.validate("01 123 AB", "licensePlate"));
        assertEquals(LicensePlates.Format.LEGAL_ENTITY, LicensePlates.format("01123AB"));
    }

    @Test
    void normalizesCaseCyrillicSpacesAndSeparators() {
        assertEquals("01123ABC", plates.validate("01123abc", "licensePlate"));
        assertEquals("01123ABC", plates.validate("01-123-ABC", "licensePlate"));
        assertEquals("01123ABC", plates.validate(" 01.123 abc ", "licensePlate"));
        assertEquals("08777KEM", plates.validate("08 777 кем", "licensePlate"));
        assertEquals("O1234XT", plates.validate("О 1234 ХТ", "licensePlate"));
    }

    @Test
    void rejectsUnknownRegion() {
        assertError("12 123 ABC", "license_plate_region");
        assertError("00 123 ABC", "license_plate_region");
        assertError("Q 1234 AB", "license_plate_region");
    }

    @Test
    void rejectsInvalidCharacters() {
        assertError("01 123 AB#", "license_plate_format");
        assertError("01 123 ЖЖЖ", "license_plate_format");
        assertError("01_123_ABC", "license_plate_format");
    }

    @Test
    void rejectsWrongLength() {
        assertError("01 12 ABC", "license_plate_format");
        assertError("01 1234 ABC", "license_plate_format");
        assertError("01 123 ABCD", "license_plate_format");
        assertError("01 123 A", "license_plate_format");
        assertError("B 123 AB", "license_plate_format");
    }

    @Test
    void requiresValue() {
        assertError("  - ", "required");
        assertError(null, "required");
    }

    private void assertError(String value, String code) {
        ApiException exception = assertThrows(ApiException.class, () -> plates.validate(value, "licensePlate"));
        assertEquals("validation_failed", exception.getCode());
        assertEquals(Map.of("licensePlate", code), exception.getFieldErrors());
    }
}
