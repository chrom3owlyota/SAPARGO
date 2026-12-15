package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.PlaceResponse;
import kg.attractor.sapargo.dto.PlaceType;
import kg.attractor.sapargo.exception.ApiException;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
                "42.8195", "74.6230", "suburb", "node", 1L, "place", null);
        assertEquals("Асанбай, Октябрьский район, Бишкек", MapServiceImpl.shortLabel(place));
    }

    @Test
    void roadIsNotOfferedAsPlace() {
        var road = new MapServiceImpl.NominatimPlace("Бишкек — Ош", "Бишкек — Ош, Кара-Балта",
                "42.8142", "73.8481", "trunk", "way", 10L, "highway", null);
        assertNull(MapServiceImpl.toLocation(road, "ru"));
    }

    @Test
    void addressLabelNamesItsLocality() {
        var cafe = new MapServiceImpl.NominatimPlace("Арзу", "Арзу, проспект Чуй",
                "42.8142", "73.8481", "cafe", "node", 11L, "amenity", null);
        var location = MapServiceImpl.toLocation(cafe, "ru");
        assertEquals("kg:kara-balta", location.localityKey());
        assertEquals("Кара-Балта", location.localityName());
        assertEquals("Арзу, проспект Чуй, Кара-Балта", location.label());
    }

    @Test
    void villageNearCityKeepsItsOwnName() {
        var village = new MapServiceImpl.NominatimPlace("Ак-Суу",
                "Ак-Суу, Ак-Суйский район, Иссык-Кульская область, Кыргызстан",
                "42.5300", "78.4300", "village", "node", 12L, "place", null);
        var location = MapServiceImpl.toLocation(village, "ru");
        assertEquals("osm:node:12", location.localityKey());
        assertEquals("Ак-Суу", location.localityName());
        assertEquals("Ак-Суу, Ак-Суйский район, Иссык-Кульская область", location.label());
    }

    @Test
    void sameNamedVillagesAreDistinguishable() {
        var first = MapServiceImpl.toLocation(new MapServiceImpl.NominatimPlace("Ак-Суу",
                "Ак-Суу, Ак-Суйский район, Иссык-Кульская область, Кыргызстан",
                "42.5300", "78.4300", "village", "node", 12L, "place", null), "ru");
        var second = MapServiceImpl.toLocation(new MapServiceImpl.NominatimPlace("Ак-Суу",
                "Ак-Суу, Таласский район, Таласская область, Кыргызстан",
                "42.4000", "72.0000", "village", "node", 13L, "place", null), "ru");
        assertNotEquals(first.localityKey(), second.localityKey());
        assertNotEquals(first.label(), second.label());
    }

    @Test
    void cityKeepsSharedKeyInBothLanguages() {
        var ru = MapServiceImpl.toLocation(new MapServiceImpl.NominatimPlace("Узген", "Узген, Ошская область",
                "40.7699", "73.3007", "town", "relation", 14L, "boundary", null), "ru");
        var ky = MapServiceImpl.toLocation(new MapServiceImpl.NominatimPlace("Өзгөн", "Өзгөн, Ош облусу",
                "40.7699", "73.3007", "town", "relation", 14L, "boundary", null), "ky");
        assertEquals("kg:uzgen", ru.localityKey());
        assertEquals("kg:uzgen", ky.localityKey());
        assertEquals("Узген, Ошская область", ru.label());
    }

    @Test
    void nominatimTypesAreRecognized() {
        assertEquals(PlaceType.AIRPORT, MapServiceImpl.placeType("aeroway", "aerodrome", "aeroway"));
        assertEquals(PlaceType.STATION, MapServiceImpl.placeType("railway", "station", "railway"));
        assertEquals(PlaceType.BUS_STATION, MapServiceImpl.placeType("amenity", "bus_station", "amenity"));
        assertEquals(PlaceType.CITY, MapServiceImpl.placeType("boundary", "administrative", "city"));
        assertEquals(PlaceType.VILLAGE, MapServiceImpl.placeType("place", "hamlet", "hamlet"));
        assertEquals(PlaceType.DISTRICT, MapServiceImpl.placeType("place", "suburb", "suburb"));
        assertEquals(PlaceType.PLACE, MapServiceImpl.placeType("amenity", "cafe", "amenity"));
    }

    @Test
    void manualSearchKeepsAirportOutsideCatalog() {
        var airport = MapServiceImpl.toLocation(new MapServiceImpl.NominatimPlace("Манас",
                "Манас, Сокулукский район, Чуйская область, Кыргызстан",
                "43.0582", "74.4636", "aeroway", "way", 15L, "aeroway", "aerodrome"), "ru");
        assertEquals(PlaceType.AIRPORT, airport.type());
        assertEquals("osm:way:15", airport.localityKey());
        assertEquals("Манас", airport.localityName());
        assertEquals("Сокулукский район, Чуйская область", airport.area());
    }

    @Test
    void airportNameWithCommaIsNotRepeated() {
        var terminal = MapServiceImpl.toLocation(new MapServiceImpl.NominatimPlace(
                "Международный аэропорт «Манас», главный терминал",
                "Международный аэропорт «Манас», главный терминал, Манас көчөсү, Сокулук району, Кыргызстан",
                "43.0542", "74.4694", "aeroway", "way", 16L, "aeroway", "terminal"), "ru");
        assertEquals("Международный аэропорт «Манас», главный терминал, Манас көчөсү", terminal.label());
        assertEquals("Манас көчөсү", terminal.area());
        assertEquals(PlaceType.STATION, MapServiceImpl.placeType("building", "train_station", "building"));
    }

    @Test
    void englishCityNameKeepsSharedKey() {
        var en = MapServiceImpl.toLocation(new MapServiceImpl.NominatimPlace("Bishkek", "Bishkek, Kyrgyzstan",
                "42.8746", "74.5698", "city", "relation", 17L, "boundary", null), "en");
        assertEquals("kg:bishkek", en.localityKey());
        assertEquals("Bishkek", en.localityName());
        assertEquals("Bishkek", en.label());
    }

    @Test
    void borderControlFarFromCitiesIsKept() {
        var crossing = MapServiceImpl.toLocation(new MapServiceImpl.NominatimPlace("Ак-Жол",
                "Ак-Жол, Панфиловский район, Чуйская область, Кыргызстан",
                "42.9000", "73.4500", "border_control", "way", 221862472L, "barrier", "border_control"), "ru");
        assertEquals(PlaceType.BORDER_CROSSING, crossing.type());
        assertEquals("osm:way:221862472", crossing.localityKey());
        assertEquals("Ак-Жол", crossing.localityName());
        assertEquals(PlaceType.BORDER_CROSSING, MapServiceImpl.placeType("barrier", "border_control", "barrier"));
    }

    @Test
    void checkpointIsFoundByItsName() {
        var torugart = MapServiceImpl.toLocation(new MapServiceImpl.NominatimPlace("КПП Торугарт",
                "КПП Торугарт, Ат-Башинский район, Нарынская область, Кыргызстан",
                "40.5600", "75.4000", "building", "way", 20L, "building", "yes"), "ru");
        assertEquals(PlaceType.BORDER_CROSSING, torugart.type());
        assertEquals("osm:way:20", torugart.localityKey());
        var cafe = MapServiceImpl.toLocation(new MapServiceImpl.NominatimPlace("Кафе Торугарт",
                "Кафе Торугарт, Ат-Башинский район", "40.5600", "75.4000", "cafe", "node", 21L,
                "amenity", "cafe"), "ru");
        assertNull(cafe);
    }

    @Test
    void crossingIsNotPushedOutByVillages() {
        List<PlaceResponse> found = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            found.add(MapServiceImpl.toLocation(new MapServiceImpl.NominatimPlace("Ак-Жол",
                    "Ак-Жол, Район " + i + ", Кыргызстан", String.valueOf(41.0 + i * 0.1), "74.0000",
                    "village", "node", 100L + i, "place", "village"), "ru"));
        }
        found.add(MapServiceImpl.toLocation(new MapServiceImpl.NominatimPlace("Ак-Жол",
                "Ак-Жол, Панфиловский район, Кыргызстан", "42.9000", "73.4500", "border_control",
                "way", 221862472L, "barrier", "border_control"), "ru"));
        List<PlaceResponse> items = MapServiceImpl.select(found);
        assertEquals(10, items.size());
        assertEquals(PlaceType.BORDER_CROSSING, items.get(0).type());
    }

    @Test
    void amenityBorderControlIsCrossing() {
        var crossing = MapServiceImpl.toLocation(new MapServiceImpl.NominatimPlace("КПП Ак-Жол",
                "КПП Ак-Жол, Панфиловский район, Чуйская область", "42.9000", "73.4500", "border_control",
                "way", 221862472L, "amenity", "border_control"), "ru");
        assertEquals(PlaceType.BORDER_CROSSING, crossing.type());
        assertEquals("osm:way:221862472", crossing.localityKey());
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

    @Test
    void concurrentNominatimRequestsGetSlotsOneSecondApart() throws Exception {
        int count = 8;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(count);
        try {
            List<Future<Long>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                futures.add(executor.submit(() -> {
                    start.await();
                    return service.reserveNominatimRequest();
                }));
            }
            start.countDown();
            List<Long> slots = new ArrayList<>();
            for (Future<Long> future : futures) {
                slots.add(future.get());
            }
            Collections.sort(slots);
            long pause = Duration.ofSeconds(1).toNanos();
            for (int i = 1; i < slots.size(); i++) {
                assertTrue(slots.get(i) - slots.get(i - 1) >= pause);
            }
        } finally {
            executor.shutdownNow();
        }
    }
}
