package kg.attractor.sapargo.service.impl;

import com.sun.net.httpserver.HttpServer;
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
        assertTrue(query.contains("limit=10"));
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