package kg.attractor.sapargo;

import kg.attractor.sapargo.config.SecurityConfig;
import kg.attractor.sapargo.config.SecurityErrorWriter;
import kg.attractor.sapargo.controller.MapController;
import kg.attractor.sapargo.dto.PlaceResponse;
import kg.attractor.sapargo.dto.PlaceType;
import kg.attractor.sapargo.dto.PlacesResponse;
import kg.attractor.sapargo.dto.RouteResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.exception.ApiExceptionHandler;
import kg.attractor.sapargo.service.MapService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = MapController.class)
@Import({SecurityConfig.class, SecurityErrorWriter.class, ApiExceptionHandler.class})
class MapControllerTests {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private MapService mapService;

    @Test
    void placesAreAvailableWithoutLogin() throws Exception {
        PlaceResponse naryn = new PlaceResponse("Нарын", 41.4287, 75.9911, "kg:naryn", "Нарын",
                "Нарын", PlaceType.CITY, "");
        when(mapService.findPlaces("Нарын", "ru")).thenReturn(new PlacesResponse(List.of(naryn)));

        mvc.perform(get("/api/maps/places").param("q", "Нарын"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].label").value("Нарын"))
                .andExpect(jsonPath("$.items[0].latitude").value(41.4287))
                .andExpect(jsonPath("$.items[0].localityKey").value("kg:naryn"))
                .andExpect(jsonPath("$.items[0].localityName").value("Нарын"))
                .andExpect(jsonPath("$.items[0].name").value("Нарын"))
                .andExpect(jsonPath("$.items[0].type").value("CITY"));
    }

    @Test
    void suggestionsAreAvailableWithoutLogin() throws Exception {
        PlaceResponse place = new PlaceResponse("Бишкек", 42.8746, 74.5698, "kg:bishkek", "Бишкек",
                "Бишкек", PlaceType.CITY, "");
        when(mapService.suggestPlaces("Биш", "ky")).thenReturn(new PlacesResponse(List.of(place)));
        mvc.perform(get("/api/maps/places").param("q", "Биш").param("language", "ky").param("suggest", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].localityKey").value("kg:bishkek"));
    }

    @Test
    void placesWithoutQueryReturn400() throws Exception {
        mvc.perform(get("/api/maps/places"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
    }

    @Test
    void routeReturnsGeoJsonLine() throws Exception {
        RouteResponse route = new RouteResponse(
                new RouteResponse.Geometry("LineString",
                        List.of(List.of(74.5698, 42.8746), List.of(75.0, 42.5), List.of(75.9911, 41.4287))),
                310000, 18000);
        when(mapService.findRoute(anyDouble(), anyDouble(), anyDouble(), anyDouble())).thenReturn(route);

        mvc.perform(get("/api/maps/route")
                        .param("fromLatitude", "42.8746").param("fromLongitude", "74.5698")
                        .param("toLatitude", "41.4287").param("toLongitude", "75.9911"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.geometry.type").value("LineString"))
                .andExpect(jsonPath("$.geometry.coordinates.length()").value(3))
                .andExpect(jsonPath("$.distanceMeters").value(310000))
                .andExpect(jsonPath("$.durationSeconds").value(18000));
    }

    @Test
    void routeWithWrongNumberReturns400() throws Exception {
        mvc.perform(get("/api/maps/route")
                        .param("fromLatitude", "abc").param("fromLongitude", "74.5698")
                        .param("toLatitude", "41.4287").param("toLongitude", "75.9911"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
    }

    @Test
    void providerErrorsKeepStableCodes() throws Exception {
        when(mapService.findRoute(anyDouble(), anyDouble(), anyDouble(), anyDouble()))
                .thenThrow(new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "map_unavailable"));

        mvc.perform(get("/api/maps/route")
                        .param("fromLatitude", "42.8746").param("fromLongitude", "74.5698")
                        .param("toLatitude", "41.4287").param("toLongitude", "75.9911"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("map_unavailable"));
    }
}