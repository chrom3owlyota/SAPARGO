package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import kg.attractor.sapargo.dto.PlacesResponse;
import kg.attractor.sapargo.dto.RouteResponse;
import kg.attractor.sapargo.service.MapService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Карты и направления")
@RestController
@RequestMapping("/api/maps")
public class MapController {

    private final MapService mapService;

    public MapController(MapService mapService) {
        this.mapService = mapService;
    }

    @Operation(summary = "Найти населённый пункт",
            description = "Все. `q`: 2-200 символов, `language`: ru/ky/en (по умолчанию ru). 200 `{\"items\":[PlaceResponse]}`, максимум 10: LocationResponse плюс name, type (CITY, VILLAGE, AIRPORT, STATION, BUS_STATION, DISTRICT, PLACE) и area. пустой список, если нет совпадений.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @ApiResponse(responseCode = "429", description = "Слишком много запросов (map_rate_limited)")
    @ApiResponse(responseCode = "503", description = "Внешний сервис временно недоступен (map_unavailable)")
    @GetMapping("/places")
    public PlacesResponse places(@RequestParam String q,
                                 @RequestParam(defaultValue = "ru") String language,
                                 @RequestParam(defaultValue = "false") boolean suggest) {
        return suggest ? mapService.suggestPlaces(q, language) : mapService.findPlaces(q, language);
    }

    @Operation(summary = "Построить маршрут по координатам",
            description = "Все. `fromLatitude`, `fromLongitude`, `toLatitude`, `toLongitude`: координаты. 200 `{\"geometry\":{\"type\":\"LineString\",\"coordinates\":[[74.5698,42.8746],[75.9911,41.4287]]},\"distanceMeters\":310000,\"durationSeconds\":18000}`.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "422", description = "Запрос нельзя выполнить (route_not_found)")
    @ApiResponse(responseCode = "429", description = "Слишком много запросов (map_rate_limited)")
    @ApiResponse(responseCode = "503", description = "Внешний сервис временно недоступен (map_unavailable)")
    @GetMapping("/route")
    public RouteResponse route(@RequestParam double fromLatitude,
                               @RequestParam double fromLongitude,
                               @RequestParam double toLatitude,
                               @RequestParam double toLongitude) {
        return mapService.findRoute(fromLatitude, fromLongitude, toLatitude, toLongitude);
    }
}
