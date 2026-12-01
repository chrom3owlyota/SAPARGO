package kg.attractor.sapargo.service.impl;

import com.sun.net.httpserver.HttpServer;
import kg.attractor.sapargo.dto.PlaceType;
import kg.attractor.sapargo.exception.ApiException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class PlaceSuggestionsTest {
    private HttpServer server;
    private MapServiceImpl service;
    private final AtomicInteger calls = new AtomicInteger();
    private final AtomicInteger manualCalls = new AtomicInteger();
    private String query;
    private String language;
    private int status = 200;
    private String response = """
            {"features":[
              {"geometry":{"type":"Point","coordinates":[74.603,42.876]},
               "properties":{"name":"Площадь Ала-Тоо","city":"Бишкек","countrycode":"KG","osm_type":"W","osm_id":42}},
              {"geometry":{"type":"Point","coordinates":[76.9,43.2]},
               "properties":{"name":"Алматы","countrycode":"KZ","osm_value":"city","osm_type":"R","osm_id":43}},
              {"geometry":{"type":"Point","coordinates":[75.0,100.0]},
               "properties":{"countrycode":"KG"}},
              {"geometry":{"type":"LineString","coordinates":[74.603,42.876]},"properties":{"countrycode":"KG"}}
            ]}
            """;

    @BeforeEach
    void startProvider() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/", exchange -> {
            calls.incrementAndGet();
            query = exchange.getRequestURI().getRawQuery();
            language = exchange.getRequestHeaders().getFirst("Accept-Language");
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (var body = exchange.getResponseBody()) { body.write(bytes); }
        });
        server.createContext("/search", exchange -> {
            manualCalls.incrementAndGet();
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, 2);
            try (var body = exchange.getResponseBody()) { body.write("[]".getBytes(StandardCharsets.UTF_8)); }
        });
        server.start();
        String url = "http://127.0.0.1:" + server.getAddress().getPort();
        service = new MapServiceImpl(url, url, url, "SAPARGO-test");
    }

    @AfterEach
    void stopProvider() { server.stop(0); }

    @Test
    void suggestionsUsePhotonAndKeepExistingLocalityKeys() {
        var result = service.suggestPlaces("Ала-Тоо", "ru");
        assertEquals(1, result.items().size());
        var place = result.items().get(0);
        assertEquals("Площадь Ала-Тоо, Бишкек", place.label());
        assertEquals("kg:bishkek", place.localityKey());
        assertEquals(42.876, place.latitude());
        assertTrue(query.contains("countrycode=KG"));
        assertTrue(query.contains("limit=40"));
        assertEquals("ru", language);
        assertEquals(0, manualCalls.get());
    }

    @Test
    void cachedQueryDoesNotCallProviderAgain() {
        var first = service.suggestPlaces(" Бишкек ", "ru");
        assertEquals(first, service.suggestPlaces("бишкек", "ru"));
        assertEquals(1, calls.get());
    }

    @Test
    void settlementOutsideCatalogKeepsTheSameOsmKeyAsManualSearch() {
        response = """
                {"features":[{"geometry":{"type":"Point","coordinates":[74.0,41.9]},
                 "properties":{"name":"Кыштак","countrycode":"KG","osm_value":"village","osm_type":"N","osm_id":123}}]}
                """;
        var place = service.suggestPlaces("Кыштак", "ky").items().get(0);
        assertEquals("osm:node:123", place.localityKey());
        assertEquals("Кыштак", place.localityName());
        assertEquals("ky", language);
    }

    @Test
    void roadsAreSkippedAndVillagesShowDistrictAndRegion() {
        response = """
                {"features":[
                  {"geometry":{"type":"Point","coordinates":[73.8481,42.8142]},
                   "properties":{"name":"Бишкек — Ош","countrycode":"KG","osm_key":"highway","osm_value":"trunk","osm_type":"W","osm_id":7}},
                  {"geometry":{"type":"Point","coordinates":[78.43,42.53]},
                   "properties":{"name":"Ак-Суу","county":"Ак-Суйский район","state":"Иссык-Кульская область","countrycode":"KG","osm_key":"place","osm_value":"village","osm_type":"N","osm_id":8}}
                ]}
                """;
        var items = service.suggestPlaces("Ак-Суу", "ru").items();
        assertEquals(1, items.size());
        assertEquals("Ак-Суу, Ак-Суйский район, Иссык-Кульская область", items.get(0).label());
        assertEquals("osm:node:8", items.get(0).localityKey());
        assertEquals("Ак-Суу", items.get(0).localityName());
    }

    @Test
    void manasAirportIsNotPushedOutBySameNamedPlaces() {
        StringBuilder features = new StringBuilder();
        for (int i = 0; i < 12; i++) {
            features.append("""
                    {"geometry":{"type":"Point","coordinates":[74.48,42.44]},
                     "properties":{"name":"Манас","countrycode":"KG","osm_key":"natural","osm_value":"peak","osm_type":"N","osm_id":%d}},
                    """.formatted(100 + i));
        }
        response = """
                {"features":[%s
                  {"geometry":{"type":"Point","coordinates":[72.5271,42.4859]},
                   "properties":{"name":"Манас","county":"Таласский район","state":"Таласская область","countrycode":"KG","osm_key":"place","osm_value":"village","osm_type":"N","osm_id":200}},
                  {"geometry":{"type":"Point","coordinates":[74.4636,43.0582]},
                   "properties":{"name":"Международный аэропорт Манас","county":"Сокулукский район","state":"Чуйская область","countrycode":"KG","osm_key":"aeroway","osm_value":"aerodrome","osm_type":"W","osm_id":300}}
                ]}
                """.formatted(features);
        var items = service.suggestPlaces("Манас", "ru").items();
        assertEquals(PlaceType.VILLAGE, items.get(0).type());
        var airport = items.get(1);
        assertEquals(PlaceType.AIRPORT, airport.type());
        assertEquals("Международный аэропорт Манас", airport.name());
        assertEquals("osm:way:300", airport.localityKey());
        assertEquals("Международный аэропорт Манас", airport.localityName());
        assertEquals(43.0582, airport.latitude());
        assertEquals("Сокулукский район, Чуйская область", airport.area());
    }

    @Test
    void cityAndStationWithTheSameNameHaveDifferentTypes() {
        response = """
                {"features":[
                  {"geometry":{"type":"Point","coordinates":[74.6037,42.8761]},
                   "properties":{"name":"Бишкек","countrycode":"KG","osm_key":"place","osm_value":"city","osm_type":"R","osm_id":1}},
                  {"geometry":{"type":"Point","coordinates":[74.6057,42.8638]},
                   "properties":{"name":"Бишкек 2","city":"Бишкек","countrycode":"KG","osm_key":"railway","osm_value":"station","osm_type":"N","osm_id":2}},
                  {"geometry":{"type":"Point","coordinates":[74.6298,42.8874]},
                   "properties":{"name":"Восточный автовокзал","city":"Бишкек","countrycode":"KG","osm_key":"amenity","osm_value":"bus_station","osm_type":"N","osm_id":3}},
                  {"geometry":{"type":"Point","coordinates":[74.6273,42.8899]},
                   "properties":{"name":"Рельсы","city":"Бишкек","countrycode":"KG","osm_key":"railway","osm_value":"rail","osm_type":"W","osm_id":4}}
                ]}
                """;
        var items = service.suggestPlaces("Бишкек", "ru").items();
        assertEquals(3, items.size());
        assertEquals(PlaceType.CITY, items.get(0).type());
        assertEquals("", items.get(0).area());
        assertEquals(PlaceType.STATION, items.get(1).type());
        assertEquals("Бишкек 2", items.get(1).name());
        assertEquals("kg:bishkek", items.get(1).localityKey());
        assertEquals("Бишкек", items.get(1).area());
        assertEquals(PlaceType.BUS_STATION, items.get(2).type());
    }

    @Test
    void stationOutsideCatalogKeepsItsOwnKeyAndDuplicatesAreMerged() {
        response = """
                {"features":[
                  {"geometry":{"type":"Point","coordinates":[74.8501,42.8888]},
                   "properties":{"name":"Кант","countrycode":"KG","osm_key":"place","osm_value":"town","osm_type":"N","osm_id":1}},
                  {"geometry":{"type":"Point","coordinates":[74.8546,42.8918]},
                   "properties":{"name":"Кант","countrycode":"KG","osm_key":"place","osm_value":"town","osm_type":"R","osm_id":2}},
                  {"geometry":{"type":"Point","coordinates":[71.4497,42.7394]},
                   "properties":{"name":"Манас","county":"Манасский район","countrycode":"KG","osm_key":"place","osm_value":"village","osm_type":"W","osm_id":5}},
                  {"geometry":{"type":"Point","coordinates":[71.4487,42.7418]},
                   "properties":{"name":"Манас","county":"Манасский район","countrycode":"KG","osm_key":"place","osm_value":"village","osm_type":"N","osm_id":6}},
                  {"geometry":{"type":"Point","coordinates":[74.1242,42.8178]},
                   "properties":{"name":"Беловодская","city":"Беловодское","countrycode":"KG","osm_key":"railway","osm_value":"halt","osm_type":"N","osm_id":3}}
                ]}
                """;
        var items = service.suggestPlaces("Кант", "ru").items();
        assertEquals(3, items.size());
        assertEquals("kg:kant", items.get(0).localityKey());
        assertEquals("osm:way:5", items.get(1).localityKey());
        assertEquals(PlaceType.STATION, items.get(2).type());
        assertEquals("osm:node:3", items.get(2).localityKey());
        assertEquals("Беловодская", items.get(2).localityName());
    }

    @Test
    void invalidQueriesDoNotReachProvider() {
        assertThrows(ApiException.class, () -> service.suggestPlaces("а", "ru"));
        assertThrows(ApiException.class, () -> service.suggestPlaces("а".repeat(201), "ru"));
        assertThrows(ApiException.class, () -> service.suggestPlaces("Бишкек", "kg"));
        assertEquals(0, calls.get());
    }

    @Test
    void providerFailureDoesNotTriggerAutomaticNominatimSearch() {
        status = 503;
        var error = assertThrows(ApiException.class, () -> service.suggestPlaces("Бишкек", "ru"));
        assertEquals("map_unavailable", error.getCode());
        assertEquals(0, manualCalls.get());
    }

    @Test
    void providerRateLimitIsPreserved() {
        status = 429;
        var error = assertThrows(ApiException.class, () -> service.suggestPlaces("Бишкек", "ru"));
        assertEquals("map_rate_limited", error.getCode());
        assertEquals(0, manualCalls.get());
    }

    @Test
    void manualSearchRemainsAvailable() {
        assertTrue(service.findPlaces("Бишкек", "ru").items().isEmpty());
        assertEquals(1, manualCalls.get());
        assertEquals(0, calls.get());
    }
}