package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.dto.PlacesResponse;
import kg.attractor.sapargo.dto.RouteResponse;
import kg.attractor.sapargo.service.MapService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/maps")
public class MapController {

    private final MapService mapService;

    public MapController(MapService mapService) {
        this.mapService = mapService;
    }

    @GetMapping("/places")
    public PlacesResponse places(@RequestParam String q,
                                 @RequestParam(defaultValue = "ru") String language,
                                 @RequestParam(defaultValue = "false") boolean suggest) {
        return suggest ? mapService.suggestPlaces(q, language) : mapService.findPlaces(q, language);
    }

    @GetMapping("/route")
    public RouteResponse route(@RequestParam double fromLatitude,
                               @RequestParam double fromLongitude,
                               @RequestParam double toLatitude,
                               @RequestParam double toLongitude) {
        return mapService.findRoute(fromLatitude, fromLongitude, toLatitude, toLongitude);
    }
}
