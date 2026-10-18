package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.dto.PopularDirectionsResponse;
import kg.attractor.sapargo.service.PopularDirectionsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PopularDirectionsController {
    private final PopularDirectionsService popularDirections;

    public PopularDirectionsController(PopularDirectionsService popularDirections) {
        this.popularDirections = popularDirections;
    }

    @GetMapping("/api/directions/popular")
    public PopularDirectionsResponse popular() {
        return popularDirections.findPopularDirections();
    }
}
