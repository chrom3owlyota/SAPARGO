package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.exception.ApiException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MapServiceImplTests {

    // Адреса-заглушки: в этих тестах до внешних сервисов дело не доходит
    private final MapServiceImpl service =
            new MapServiceImpl("http://localhost:1", "http://localhost:1", "SAPARGO-test");

    @Test
    void asanbayAnd7thMicrodistrictHaveSameBishkekKey() {
        // Асанбай и 7 микрорайон — разные точки, но один населённый пункт
        assertEquals("kg:bishkek", MapServiceImpl.findNearestLocality(42.8195, 74.6230).key());
        assertEquals("kg:bishkek", MapServiceImpl.findNearestLocality(42.8390, 74.5800).key());
    }

    @Test
    void intercityPointsGetTheirOwnKeys() {
        assertEquals("kg:naryn", MapServiceImpl.findNearestLocality(41.4287, 75.9911).key());
        assertEquals("kg:cholpon-ata", MapServiceImpl.findNearestLocality(42.6496, 77.0821).key());
    }

    @Test
    void localityNameDependsOnLanguageButKeyDoesNot() {
        var uzgen = MapServiceImpl.findNearestLocality(40.7699, 73.3007);
        assertEquals("kg:uzgen", uzgen.key());
        assertEquals("Узген", uzgen.name("ru"));
        assertEquals("Өзгөн", uzgen.name("ky"));
    }

    @Test
    void pointFarFromKnownLocalitiesHasNoKey() {
        assertNull(MapServiceImpl.findNearestLocality(41.9, 74.0));
    }

    @Test
    void labelIsShortWithoutPostcodeAndCountry() {
        var place = new MapServiceImpl.NominatimPlace("Асанбай",
                "Асанбай, Октябрьский район, Бишкек, 720000, Кыргызстан",
                "42.8195", "74.6230", "suburb", "node", 1L);
        assertEquals("Асанбай, Октябрьский район, Бишкек", MapServiceImpl.shortLabel(place));
    }

    @Test
    void tooShortQueryIsRejected() {
        ApiException error = assertThrows(ApiException.class, () -> service.findPlaces(" a ", "ru"));
        assertEquals("invalid_request", error.getCode());
    }

    @Test
    void unknownLanguageIsRejected() {
        ApiException error = assertThrows(ApiException.class, () -> service.findPlaces("Нарын", "kg"));
        assertEquals("invalid_request", error.getCode());
    }

    @Test
    void wrongCoordinatesAreRejected() {
        ApiException error = assertThrows(ApiException.class,
                () -> service.findRoute(100, 74.5, 41.4, 75.9));
        assertEquals("invalid_request", error.getCode());
    }
}