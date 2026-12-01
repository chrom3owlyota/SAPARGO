package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.exception.ApiException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MapServiceImplTests {

    private final MapServiceImpl service =
            new MapServiceImpl("http://localhost:1", "http://localhost:1", "http://localhost:1", "SAPARGO-test");

    @Test
    void asanbayAnd7thMicrodistrictHaveSameBishkekKey() {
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
                "42.8195", "74.6230", "suburb", "node", 1L, "place");
        assertEquals("Асанбай, Октябрьский район, Бишкек", MapServiceImpl.shortLabel(place));
    }

    @Test
    void roadIsNotOfferedAsPlace() {
        var road = new MapServiceImpl.NominatimPlace("Бишкек — Ош", "Бишкек — Ош, Кара-Балта",
                "42.8142", "73.8481", "trunk", "way", 10L, "highway");
        assertNull(MapServiceImpl.toLocation(road, "ru"));
    }

    @Test
    void addressLabelNamesItsLocality() {
        var cafe = new MapServiceImpl.NominatimPlace("Арзу", "Арзу, проспект Чуй",
                "42.8142", "73.8481", "cafe", "node", 11L, "amenity");
        var location = MapServiceImpl.toLocation(cafe, "ru");
        assertEquals("kg:kara-balta", location.localityKey());
        assertEquals("Кара-Балта", location.localityName());
        assertEquals("Арзу, проспект Чуй, Кара-Балта", location.label());
    }

    @Test
    void villageNearCityKeepsItsOwnName() {
        var village = new MapServiceImpl.NominatimPlace("Ак-Суу",
                "Ак-Суу, Ак-Суйский район, Иссык-Кульская область, Кыргызстан",
                "42.5300", "78.4300", "village", "node", 12L, "place");
        var location = MapServiceImpl.toLocation(village, "ru");
        assertEquals("osm:node:12", location.localityKey());
        assertEquals("Ак-Суу", location.localityName());
        assertEquals("Ак-Суу, Ак-Суйский район, Иссык-Кульская область", location.label());
    }

    @Test
    void sameNamedVillagesAreDistinguishable() {
        var first = MapServiceImpl.toLocation(new MapServiceImpl.NominatimPlace("Ак-Суу",
                "Ак-Суу, Ак-Суйский район, Иссык-Кульская область, Кыргызстан",
                "42.5300", "78.4300", "village", "node", 12L, "place"), "ru");
        var second = MapServiceImpl.toLocation(new MapServiceImpl.NominatimPlace("Ак-Суу",
                "Ак-Суу, Таласский район, Таласская область, Кыргызстан",
                "42.4000", "72.0000", "village", "node", 13L, "place"), "ru");
        assertNotEquals(first.localityKey(), second.localityKey());
        assertNotEquals(first.label(), second.label());
    }

    @Test
    void cityKeepsSharedKeyInBothLanguages() {
        var ru = MapServiceImpl.toLocation(new MapServiceImpl.NominatimPlace("Узген", "Узген, Ошская область",
                "40.7699", "73.3007", "town", "relation", 14L, "boundary"), "ru");
        var ky = MapServiceImpl.toLocation(new MapServiceImpl.NominatimPlace("Өзгөн", "Өзгөн, Ош облусу",
                "40.7699", "73.3007", "town", "relation", 14L, "boundary"), "ky");
        assertEquals("kg:uzgen", ru.localityKey());
        assertEquals("kg:uzgen", ky.localityKey());
        assertEquals("Узген, Ошская область", ru.label());
    }

    @Test
    void englishCityNameKeepsSharedKey() {
        var en = MapServiceImpl.toLocation(new MapServiceImpl.NominatimPlace("Bishkek", "Bishkek, Kyrgyzstan",
                "42.8746", "74.5698", "city", "relation", 17L, "boundary"), "en");
        assertEquals("kg:bishkek", en.localityKey());
        assertEquals("Bishkek", en.localityName());
        assertEquals("Bishkek", en.label());
    }

    @Test
    void tooShortQueryIsRejected() {
        ApiException error = assertThrows(ApiException.class, () -> service.findPlaces(" a ", "ru"));
        assertEquals("invalid_request", error.getCode());
    }

    @Test
    void unknownLanguageIsRejected() {
        ApiException error = assertThrows(ApiException.class, () -> service.findPlaces("Нарын", "kg"));
        assertThrows(ApiException.class, () -> service.findPlaces("Нарын", "de"));
        assertEquals("invalid_request", error.getCode());
    }

    @Test
    void wrongCoordinatesAreRejected() {
        ApiException error = assertThrows(ApiException.class,
                () -> service.findRoute(100, 74.5, 41.4, 75.9));
        assertEquals("invalid_request", error.getCode());
    }
}