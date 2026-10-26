package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.dto.TripMatchesResponse;
import kg.attractor.sapargo.service.TripMatchService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class TripMatchController {
    private final TripMatchService matches;

    public TripMatchController(TripMatchService matches) {
        this.matches = matches;
    }

    @GetMapping("/api/trips/{id}/matches")
    public TripMatchesResponse findMatches(@PathVariable UUID id) {
        return matches.findMatches(id);
    }
}
