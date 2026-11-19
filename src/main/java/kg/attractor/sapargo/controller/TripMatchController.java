package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import kg.attractor.sapargo.dto.TripMatchesResponse;
import kg.attractor.sapargo.service.TripMatchService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Поездки")
@RestController
public class TripMatchController {
    private final TripMatchService matches;

    public TripMatchController(TripMatchService matches) {
        this.matches = matches;
    }

    @Operation(summary = "Подобрать подходящие заявки для поездки",
            description = "Только водитель этой поездки. 200 TripMatchesResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "Требуется вход (authentication_required)")
    @ApiResponse(responseCode = "403", description = "Доступ запрещён (forbidden)")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (publication_closed)")
    @GetMapping("/api/trips/{id}/matches")
    public TripMatchesResponse findMatches(@PathVariable UUID id) {
        return matches.findMatches(id);
    }
}
