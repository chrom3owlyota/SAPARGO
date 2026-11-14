package kg.attractor.sapargo.validation;

import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.enums.PhoneCountry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.*;

class PhoneNumbersTest {
    @ParameterizedTest
    @EnumSource(PhoneCountry.class)
    void validatesNationalInternationalFormattedAndInvalidNumbers(PhoneCountry country) {
        String full = country.callingCode() + country.example();
        assertEquals(full, PhoneNumbers.normalize(country.name(), country.example(), false));
        assertEquals(full, PhoneNumbers.normalize(country.name(), full, false));
        assertEquals(full, PhoneNumbers.normalize(country.name(), "00" + full.substring(1), false));
        assertEquals(full, PhoneNumbers.normalize(null, full, false));
        assertEquals(full, PhoneNumbers.normalize(country.name(), country.callingCode() + " (" + country.example() + ")", false));
        for (String invalid : new String[]{"0", "0".repeat(country.example().length()), country.example() + "1", full + "x", full + "#123", "++" + full, "1".repeat(65)}) {
            assertThrows(ApiException.class, () -> PhoneNumbers.normalize(country.name(), invalid, false), invalid);
        }
    }

    @Test
    void rejectsMismatchedUnknownAndMissingCountries() {
        assertThrows(ApiException.class, () -> PhoneNumbers.normalize("UZ", "+996700123456", false));
        assertThrows(ApiException.class, () -> PhoneNumbers.normalize("RU", "+77710009998", false));
        assertThrows(ApiException.class, () -> PhoneNumbers.normalize("KZ", "+79123456789", false));
        assertThrows(ApiException.class, () -> PhoneNumbers.normalize("US", "+12025550123", false));
        assertThrows(ApiException.class, () -> PhoneNumbers.normalize("kg", "700123456", false));
        assertThrows(ApiException.class, () -> PhoneNumbers.normalize(null, "700123456", false));
        assertThrows(ApiException.class, () -> PhoneNumbers.normalize(null, "+12025550123", false));
        assertThrows(ApiException.class, () -> PhoneNumbers.normalize(null, "+78001234567", false));
        assertEquals("+992001234567", PhoneNumbers.normalize("TJ", "001234567", false));
        assertNull(PhoneNumbers.normalize(null, null, true));
        assertThrows(ApiException.class, () -> PhoneNumbers.normalize("US", null, true));
        assertThrows(ApiException.class, () -> PhoneNumbers.normalize("KG", null, false));
    }
}
