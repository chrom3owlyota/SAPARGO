package kg.attractor.sapargo.service.impl;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import kg.attractor.sapargo.dto.PlaceResponse;
import kg.attractor.sapargo.dto.PlaceType;
import kg.attractor.sapargo.dto.PlacesResponse;
import kg.attractor.sapargo.dto.RouteResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.service.MapService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class MapServiceImpl implements MapService {

    private static final Logger log = LoggerFactory.getLogger(MapServiceImpl.class);

    private static final int MAX_RESULTS = 10;

    private static final int PROVIDER_RESULTS = 40;

    private static final int CACHE_SIZE = 500;

    private static final long NOMINATIM_PAUSE_MILLIS = 1000;
    private static final long PHOTON_PAUSE_NANOS = Duration.ofMillis(250).toNanos();

    private static final Set<String> CITY_TYPES = Set.of("city", "town");

    private static final Set<String> VILLAGE_TYPES = Set.of("village", "hamlet");

    private static final Set<String> DISTRICT_TYPES = Set.of("suburb", "neighbourhood", "quarter", "city_district");

    private static final Set<String> AIRPORT_TYPES = Set.of("aerodrome", "airport", "terminal");

    private static final Set<String> STATION_TYPES = Set.of("station", "halt");

    private static final Set<PlaceType> HUB_TYPES = Set.of(PlaceType.AIRPORT, PlaceType.STATION, PlaceType.BUS_STATION,
            PlaceType.BORDER_CROSSING);

    private static final Set<String> CHECKPOINT_WORDS = Set.of("кпп", "checkpoint");

    private static final Set<String> SKIPPED_CATEGORIES = Set.of("highway", "railway", "waterway");

    record Locality(String key, String nameRu, String nameKy,
                    double latitude, double longitude, double radiusKm) {

        String name(String language) {
            if ("en".equals(language)) return nameEn();
            return "ky".equals(language) ? nameKy : nameRu;
        }

        String nameEn() {
            return ENGLISH_NAMES.getOrDefault(key, nameRu);
        }

        boolean named(String name) {
            String value = normalize(name);
            return value.equals(normalize(nameRu)) || value.equals(normalize(nameKy))
                    || value.equals(normalize(nameEn()));
        }
    }

    static final Map<String, String> ENGLISH_NAMES = Map.ofEntries(
            Map.entry("kg:bishkek", "Bishkek"),
            Map.entry("kg:osh", "Osh"),
            Map.entry("kg:naryn", "Naryn"),
            Map.entry("kg:cholpon-ata", "Cholpon-Ata"),
            Map.entry("kg:bosteri", "Bosteri"),
            Map.entry("kg:karakol", "Karakol"),
            Map.entry("kg:balykchy", "Balykchy"),
            Map.entry("kg:talas", "Talas"),
            Map.entry("kg:jalal-abad", "Jalal-Abad"),
            Map.entry("kg:batken", "Batken"),
            Map.entry("kg:tokmok", "Tokmok"),
            Map.entry("kg:kant", "Kant"),
            Map.entry("kg:kara-balta", "Kara-Balta"),
            Map.entry("kg:sokuluk", "Sokuluk"),
            Map.entry("kg:kemin", "Kemin"),
            Map.entry("kg:uzgen", "Uzgen"),
            Map.entry("kg:kochkor", "Kochkor"),
            Map.entry("kg:at-bashy", "At-Bashy"),
            Map.entry("kg:toktogul", "Toktogul"),
            Map.entry("kg:kyzyl-kiya", "Kyzyl-Kiya"),
            Map.entry("kg:tash-kumyr", "Tash-Kumyr"),
            Map.entry("kg:mailuu-suu", "Mailuu-Suu"),
            Map.entry("kg:bokonbaevo", "Bokonbaevo"),
            Map.entry("kg:tamchy", "Tamchy")
    );

    static final List<Locality> LOCALITIES = List.of(
            new Locality("kg:bishkek", "Бишкек", "Бишкек", 42.8746, 74.5698, 15),
            new Locality("kg:osh", "Ош", "Ош", 40.5283, 72.7985, 10),
            new Locality("kg:naryn", "Нарын", "Нарын", 41.4287, 75.9911, 8),
            new Locality("kg:cholpon-ata", "Чолпон-Ата", "Чолпон-Ата", 42.6496, 77.0821, 6),
            new Locality("kg:bosteri", "Бостери", "Бостери", 42.6490, 77.1800, 4),
            new Locality("kg:karakol", "Каракол", "Каракол", 42.4907, 78.3936, 8),
            new Locality("kg:balykchy", "Балыкчы", "Балыкчы", 42.4603, 76.1871, 7),
            new Locality("kg:talas", "Талас", "Талас", 42.5228, 72.2427, 6),
            new Locality("kg:jalal-abad", "Джалал-Абад", "Жалал-Абад", 40.9333, 73.0017, 8),
            new Locality("kg:batken", "Баткен", "Баткен", 40.0625, 70.8194, 6),
            new Locality("kg:tokmok", "Токмок", "Токмок", 42.8421, 75.3015, 6),
            new Locality("kg:kant", "Кант", "Кант", 42.8911, 74.8508, 5),
            new Locality("kg:kara-balta", "Кара-Балта", "Кара-Балта", 42.8142, 73.8481, 6),
            new Locality("kg:sokuluk", "Сокулук", "Сокулук", 42.8603, 74.3017, 5),
            new Locality("kg:kemin", "Кемин", "Кемин", 42.7860, 75.6920, 4),
            new Locality("kg:uzgen", "Узген", "Өзгөн", 40.7699, 73.3007, 5),
            new Locality("kg:kochkor", "Кочкор", "Кочкор", 42.2150, 75.7550, 5),
            new Locality("kg:at-bashy", "Ат-Баши", "Ат-Башы", 41.1700, 75.8000, 5),
            new Locality("kg:toktogul", "Токтогул", "Токтогул", 41.8726, 72.9407, 5),
            new Locality("kg:kyzyl-kiya", "Кызыл-Кия", "Кызыл-Кыя", 40.2569, 72.1281, 5),
            new Locality("kg:tash-kumyr", "Таш-Кумыр", "Таш-Көмүр", 41.3480, 72.2170, 5),
            new Locality("kg:mailuu-suu", "Майлуу-Суу", "Майлуу-Суу", 41.2650, 72.4490, 5),
            new Locality("kg:bokonbaevo", "Боконбаево", "Боконбаев", 42.1167, 76.9917, 4),
            new Locality("kg:tamchy", "Тамчы", "Тамчы", 42.5605, 76.6440, 4)
    );

    @JsonIgnoreProperties(ignoreUnknown = true)
    record NominatimPlace(String name, String display_name, String lat, String lon,
                          String addresstype, String osm_type, Long osm_id, String category, String type) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PhotonResponse(List<PhotonFeature> features) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PhotonFeature(PhotonGeometry geometry, PhotonProperties properties) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PhotonGeometry(String type, List<Double> coordinates) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PhotonProperties(String name, String street, String housenumber, String city,
                            String district, String county, String state, String countrycode,
                            String osm_key, String osm_value, String osm_type, Long osm_id) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record OsrmResponse(String code, List<OsrmRoute> routes) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record OsrmRoute(OsrmGeometry geometry, double distance, double duration) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record OsrmGeometry(String type, List<List<Double>> coordinates) {
    }

    private final RestClient nominatim;
    private final RestClient photon;
    private final RestClient osrm;
    private final Map<String, PlacesResponse> placesCache = createCache();
    private final Map<String, PlacesResponse> suggestionsCache = createCache();
    private final Map<String, RouteResponse> routeCache = createCache();
    private long lastNominatimCallMillis = 0;
    private long nextPhotonCallNanos = System.nanoTime();

    public MapServiceImpl(@Value("${sapargo.maps.nominatim-url}") String nominatimUrl,
                          @Value("${sapargo.maps.photon-url}") String photonUrl,
                          @Value("${sapargo.maps.osrm-url}") String osrmUrl,
                          @Value("${sapargo.maps.user-agent}") String userAgent) {
        this.nominatim = createClient(nominatimUrl, userAgent);
        this.photon = createClient(photonUrl, userAgent);
        this.osrm = createClient(osrmUrl, userAgent);
    }

    @Override
    public PlacesResponse findPlaces(String query, String language) {
        String text = validateQuery(query, language);

        String cacheKey = language + "|" + text.toLowerCase(Locale.ROOT);
        PlacesResponse cached = placesCache.get(cacheKey);
        if (cached != null) {
            return cached;
        }

        NominatimPlace[] found = searchInNominatim(searchText(text), language);

        List<PlaceResponse> items = new ArrayList<>();
        for (NominatimPlace place : found) {
            items.add(toLocation(place, language));
        }

        PlacesResponse response = new PlacesResponse(select(items));
        placesCache.put(cacheKey, response);
        return response;
    }

    private static String validateQuery(String query, String language) {
        String text = query == null ? "" : query.trim();
        if (text.length() < 2 || text.length() > 200) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        if (!"ru".equals(language) && !"ky".equals(language) && !"en".equals(language)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        }

        return text;
    }

    @Override
    public PlacesResponse suggestPlaces(String query, String language) {
        String text = validateQuery(query, language);
        String cacheKey = language + "|" + text.toLowerCase(Locale.ROOT);
        PlacesResponse cached = suggestionsCache.get(cacheKey);
        if (cached != null) {
            return cached;
        }

        reservePhotonRequest();
        PhotonResponse found;
        try {
            found = photon.get()
                    .uri(builder -> builder.path("/api/").queryParam("q", "{q}")
                            .queryParam("countrycode", "KG").queryParam("limit", PROVIDER_RESULTS)
                            .build(searchText(text)))
                    .header(HttpHeaders.ACCEPT_LANGUAGE, language)
                    .retrieve().body(PhotonResponse.class);
        } catch (HttpClientErrorException.TooManyRequests e) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "map_rate_limited");
        } catch (RestClientException e) {
            log.warn("Photon недоступен: {}", e.getMessage());
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "map_unavailable");
        }
        if (found == null || found.features() == null) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "map_unavailable");
        }
        List<PlaceResponse> items = new ArrayList<>();
        for (PhotonFeature feature : found.features()) {
            items.add(toLocation(feature, language));
        }

        PlacesResponse response = new PlacesResponse(select(items));
        suggestionsCache.put(cacheKey, response);
        return response;
    }

    private synchronized void reservePhotonRequest() {
        long now = System.nanoTime();
        if (now < nextPhotonCallNanos) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "map_rate_limited");
        }
        nextPhotonCallNanos = now + PHOTON_PAUSE_NANOS;
    }

    static List<PlaceResponse> select(List<PlaceResponse> found) {
        List<PlaceResponse> crossings = new ArrayList<>();
        List<PlaceResponse> main = new ArrayList<>();
        List<PlaceResponse> other = new ArrayList<>();
        for (PlaceResponse place : found) {
            if (place == null || repeats(crossings, place) || repeats(main, place) || repeats(other, place)) continue;
            boolean settlement = place.type() == PlaceType.CITY || place.type() == PlaceType.VILLAGE;
            if (place.type() == PlaceType.BORDER_CROSSING) crossings.add(place);
            else (settlement || HUB_TYPES.contains(place.type()) ? main : other).add(place);
        }
        crossings.addAll(main);
        crossings.addAll(other);
        return List.copyOf(crossings.subList(0, Math.min(MAX_RESULTS, crossings.size())));
    }

    static String searchText(String text) {
        List<String> words = new ArrayList<>();
        for (String word : text.trim().split("\\s+")) {
            if (!CHECKPOINT_WORDS.contains(word.toLowerCase(Locale.ROOT))) words.add(word);
        }
        String result = String.join(" ", words);
        return result.length() < 2 ? text.trim() : result;
    }

    static boolean checkpointName(String name) {
        if (name == null) return false;
        for (String word : name.toLowerCase(Locale.ROOT).split("[\\s,.«»\"()]+")) {
            if (CHECKPOINT_WORDS.contains(word)) return true;
        }
        return false;
    }

    private static boolean repeats(List<PlaceResponse> items, PlaceResponse place) {
        return items.stream().anyMatch(item -> item.type() == place.type()
                && normalize(item.name()).equals(normalize(place.name()))
                && (item.localityKey().equals(place.localityKey()) || item.area().equals(place.area())));
    }

    static PlaceType placeType(String category, String value, String addresstype) {
        String kind = value == null ? "" : value;
        String address = addresstype == null ? "" : addresstype;
        if ("aeroway".equals(category) && AIRPORT_TYPES.contains(kind)) return PlaceType.AIRPORT;
        if ("railway".equals(category) && STATION_TYPES.contains(kind)
                || "building".equals(category) && "train_station".equals(kind)) return PlaceType.STATION;
        if ("amenity".equals(category) && "bus_station".equals(kind)) return PlaceType.BUS_STATION;
        if ("barrier".equals(category) && "border_control".equals(kind)) return PlaceType.BORDER_CROSSING;
        if (CITY_TYPES.contains(address) || "place".equals(category) && CITY_TYPES.contains(kind)) {
            return PlaceType.CITY;
        }
        if (VILLAGE_TYPES.contains(address) || "place".equals(category) && VILLAGE_TYPES.contains(kind)) {
            return PlaceType.VILLAGE;
        }
        if (DISTRICT_TYPES.contains(address) || "place".equals(category) && DISTRICT_TYPES.contains(kind)) {
            return PlaceType.DISTRICT;
        }
        return PlaceType.PLACE;
    }

    private PlaceResponse toLocation(PhotonFeature feature, String language) {
        if (feature == null || feature.geometry() == null || feature.properties() == null) return null;
        PhotonGeometry geometry = feature.geometry();
        PhotonProperties place = feature.properties();
        if (!"Point".equals(geometry.type()) || geometry.coordinates() == null
                || geometry.coordinates().size() < 2 || !"KG".equalsIgnoreCase(place.countrycode())) return null;
        Double longitude = geometry.coordinates().get(0);
        Double latitude = geometry.coordinates().get(1);
        if (longitude == null || latitude == null || !isLongitude(longitude) || !isLatitude(latitude)) return null;
        String osmType = switch (place.osm_type() == null ? "" : place.osm_type()) {
            case "N" -> "node";
            case "W" -> "way";
            case "R" -> "relation";
            default -> null;
        };
        List<String> parts = new ArrayList<>();
        String street = place.street() == null ? "" : place.street();
        if (place.housenumber() != null && !street.isBlank()) street += " " + place.housenumber();
        for (String part : new String[]{place.name(), street, place.city(), place.district(),
                place.county(), place.state()}) {
            if (part != null && !part.isBlank() && !parts.contains(part)) parts.add(part);
        }
        return toLocation(new NominatimPlace(place.name(), String.join(", ", parts),
                latitude.toString(), longitude.toString(), place.osm_value(), osmType, place.osm_id(),
                place.osm_key(), place.osm_value()), language);
    }

    private NominatimPlace[] searchInNominatim(String text, String language) {
        waitForNominatim();
        try {
            NominatimPlace[] result = nominatim.get()
                    .uri(builder -> builder.path("/search")
                            .queryParam("q", "{q}")
                            .queryParam("format", "jsonv2")
                            .queryParam("countrycodes", "kg")
                            .queryParam("limit", PROVIDER_RESULTS)
                            .queryParam("accept-language", language)
                            .build(text))
                    .retrieve()
                    .body(NominatimPlace[].class);
            return result == null ? new NominatimPlace[0] : result;
        } catch (HttpClientErrorException.TooManyRequests e) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "map_rate_limited");
        } catch (RestClientException e) {
            log.warn("Nominatim недоступен: {}", e.getMessage());
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "map_unavailable");
        }
    }

    static PlaceResponse toLocation(NominatimPlace place, String language) {
        double latitude;
        double longitude;
        try {
            latitude = Double.parseDouble(place.lat());
            longitude = Double.parseDouble(place.lon());
        } catch (NumberFormatException | NullPointerException e) {
            return null;
        }
        if (!isLatitude(latitude) || !isLongitude(longitude)) return null;
        PlaceType type = placeType(place.category(), place.type(), place.addresstype());
        if (type == PlaceType.PLACE && checkpointName(place.name())) type = PlaceType.BORDER_CROSSING;
        boolean hub = HUB_TYPES.contains(type);
        if (!hub && place.category() != null && SKIPPED_CATEGORIES.contains(place.category())) return null;

        boolean settlement = type == PlaceType.CITY || type == PlaceType.VILLAGE;
        String localityKey;
        String localityName;
        Locality locality = findNearestLocality(latitude, longitude);
        if (locality != null && settlement && !locality.named(place.name())) {
            locality = null;
        }
        if (locality != null) {
            localityKey = locality.key();
            localityName = locality.name(language);
        } else if ((settlement || hub) && place.osm_type() != null && place.osm_id() != null
                && place.name() != null && !place.name().isBlank()) {
            localityKey = "osm:" + place.osm_type() + ":" + place.osm_id();
            localityName = place.name();
        } else {
            return null;
        }

        String label = cut(label(place, localityName), 255);
        String name = place.name() != null && !place.name().isBlank() ? place.name().trim() : label.split(",")[0];
        String rest = label.startsWith(name) ? label.substring(name.length()) : label;
        List<String> parts = new ArrayList<>();
        for (String part : rest.split(",")) {
            String clean = part.trim();
            if (!clean.isEmpty() && !normalize(clean).equals(normalize(name)) && !parts.contains(clean)) {
                parts.add(clean);
            }
        }
        return new PlaceResponse(label, latitude, longitude, localityKey, cut(localityName, 100),
                name, type, String.join(", ", parts));
    }

    static String label(NominatimPlace place, String localityName) {
        String label = shortLabel(place);
        if (label.isBlank()) return localityName;
        String joined = "," + label.replaceAll(",\\s*", ",") + ",";
        if (joined.contains("," + localityName.trim().replaceAll(",\\s*", ",") + ",")) return label;
        for (String part : label.split(",")) {
            if (normalize(part).equals(normalize(localityName))) return label;
        }
        return label + ", " + localityName;
    }

    static String normalize(String text) {
        return text == null ? "" : text.trim().toLowerCase(Locale.ROOT).replace('ё', 'е')
                .replaceAll("[\\s\\-‐–—]+", " ");
    }

    static String shortLabel(NominatimPlace place) {
        String full = place.display_name() == null ? "" : place.display_name();
        List<String> parts = new ArrayList<>();
        for (String part : full.split(",")) {
            String clean = part.trim();
            boolean isPostcode = clean.matches("\\d+");
            boolean isCountry = clean.equalsIgnoreCase("Кыргызстан")
                    || clean.equalsIgnoreCase("Киргизия")
                    || clean.equalsIgnoreCase("Kyrgyzstan");
            if (!clean.isEmpty() && !isPostcode && !isCountry && parts.size() < 3) {
                parts.add(clean);
            }
        }
        return String.join(", ", parts);
    }

    static Locality findNearestLocality(double latitude, double longitude) {
        Locality best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Locality locality : LOCALITIES) {
            double distance = distanceKm(latitude, longitude, locality.latitude(), locality.longitude());
            if (distance <= locality.radiusKm() && distance < bestDistance) {
                best = locality;
                bestDistance = distance;
            }
        }
        return best;
    }

    static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        double earthRadiusKm = 6371;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * earthRadiusKm * Math.asin(Math.sqrt(a));
    }

    private synchronized void waitForNominatim() {
        long wait = lastNominatimCallMillis + NOMINATIM_PAUSE_MILLIS - System.currentTimeMillis();
        if (wait > 0) {
            try {
                Thread.sleep(wait);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "map_unavailable");
            }
        }
        lastNominatimCallMillis = System.currentTimeMillis();
    }

    @Override
    public RouteResponse findRoute(double fromLatitude, double fromLongitude,
                                   double toLatitude, double toLongitude) {
        if (!isLatitude(fromLatitude) || !isLongitude(fromLongitude)
                || !isLatitude(toLatitude) || !isLongitude(toLongitude)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        }

        String coordinates = String.format(Locale.ROOT, "%.6f,%.6f;%.6f,%.6f",
                fromLongitude, fromLatitude, toLongitude, toLatitude);

        RouteResponse cached = routeCache.get(coordinates);
        if (cached != null) {
            return cached;
        }

        OsrmResponse answer;
        try {
            answer = osrm.get()
                    .uri(builder -> builder.path("/route/v1/driving/" + coordinates)
                            .queryParam("overview", "full")
                            .queryParam("geometries", "geojson")
                            .build())
                    .retrieve()
                    .body(OsrmResponse.class);
        } catch (HttpClientErrorException.TooManyRequests e) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "map_rate_limited");
        } catch (HttpClientErrorException e) {
            throw routeNotFound();
        } catch (RestClientException e) {
            log.warn("OSRM недоступен: {}", e.getMessage());
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "map_unavailable");
        }

        if (answer == null || !"Ok".equals(answer.code())
                || answer.routes() == null || answer.routes().isEmpty()) {
            throw routeNotFound();
        }
        OsrmRoute route = answer.routes().get(0);
        if (route.geometry() == null || route.geometry().coordinates() == null
                || route.geometry().coordinates().size() < 2) {
            throw routeNotFound();
        }

        RouteResponse response = new RouteResponse(
                new RouteResponse.Geometry("LineString", route.geometry().coordinates()),
                Math.round(route.distance()),
                Math.round(route.duration()));
        routeCache.put(coordinates, response);
        return response;
    }

    private static ApiException routeNotFound() {
        return new ApiException(HttpStatus.valueOf(422), "route_not_found");
    }

    private static boolean isLatitude(double value) {
        return Double.isFinite(value) && value >= -90 && value <= 90;
    }

    private static boolean isLongitude(double value) {
        return Double.isFinite(value) && value >= -180 && value <= 180;
    }

    private static RestClient createClient(String baseUrl, String userAgent) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(10));
        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .defaultHeader(HttpHeaders.USER_AGENT, userAgent)
                .build();
    }

    private static <T> Map<String, T> createCache() {
        return Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, T> eldest) {
                return size() > CACHE_SIZE;
            }
        });
    }

    private static String cut(String text, int maxLength) {
        return text.length() <= maxLength ? text : text.substring(0, maxLength);
    }
}