package kg.attractor.sapargo;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Sql("/db/reusable-demo-data.sql")
class NegotiableListingIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    @ParameterizedTest
    @ValueSource(strings = {"ride-requests", "parcel-orders", "cargo-requests", "animal-requests", "free-transports"})
    void publishesWithoutAmountAndFiltersAgainAfterChangingToFixed(String kind) throws Exception {
        String path = "/api/" + kind;
        boolean free = kind.equals("free-transports");
        String field = free ? "price" : kind.equals("ride-requests") ? "desiredPrice" : "budget";
        var author = user(free ? "driver1@demo.test" : "client1@demo.test");
        var start = OffsetDateTime.now(ZoneOffset.ofHours(6)).plusDays(2).truncatedTo(ChronoUnit.MINUTES);
        var body = new LinkedHashMap<String, Object>();
        body.put("from", point("Бишкек", "kg:bishkek", 74.57));
        body.put("to", point("Каракол", "kg:karakol", 78.39));
        body.put("contactMethod", "CALL");
        if (!free) body.put("priceNegotiable", true);
        if (!free && !kind.equals("parcel-orders")) body.put("departureAt", start.toString());
        switch (kind) {
            case "ride-requests" -> body.putAll(Map.of("passengers", 1, "baggage", false));
            case "parcel-orders" -> body.putAll(Map.of("category", "CLOTHES", "description", "Куртка",
                    "weightKg", 2, "date", start.toLocalDate().toString()));
            case "cargo-requests" -> body.putAll(Map.of("vehicleType", "PORTER", "cargoType", "Мебель",
                    "weightKg", 10, "dimensions", "100 × 50 × 60 см"));
            case "animal-requests" -> body.putAll(Map.of("vehicleType", "PORTER", "animalType", "COWS", "animalCount", 1));
            case "free-transports" -> body.putAll(Map.of("mode", "ROUTE", "priceUnit", "NEGOTIABLE",
                    "availableFrom", start.toString(), "availableUntil", start.plusHours(5).toString()));
        }
        String response = mvc.perform(post(path).with(author).with(csrf()).contentType("application/json")
                        .content(json.writeValueAsString(body)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$." + field).isEmpty())
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(response, "$.id");
        String query = path + "?fromLocalityKey=kg:bishkek&toLocalityKey=kg:karakol&maxPrice=1&size=50";
        mvc.perform(get(query)).andExpect(status().isOk()).andExpect(jsonPath("$.items[*].id", hasItem(id)));

        if (free) body.put("priceUnit", "PER_TRIP");
        else body.remove("priceNegotiable");
        for (String invalid : new String[]{null, "0", "0,5", "1500.50", "300001"}) {
            body.put(field, invalid);
            mvc.perform(put(path + "/" + id).with(author).with(csrf()).contentType("application/json")
                            .content(json.writeValueAsString(body)))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors." + field).exists());
        }
        body.put(field, 700);
        mvc.perform(put(path + "/" + id).with(author).with(csrf()).contentType("application/json")
                        .content(json.writeValueAsString(body)))
                .andExpect(status().isOk()).andExpect(jsonPath("$." + field).value("700.00"));
        mvc.perform(get(query)).andExpect(status().isOk()).andExpect(jsonPath("$.items[*].id", not(hasItem(id))));
    }

    private static Map<String, Object> point(String name, String key, double longitude) {
        return Map.of("localityName", name, "label", name, "localityKey", key,
                "latitude", 42.87, "longitude", longitude);
    }
}
