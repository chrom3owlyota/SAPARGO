package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import kg.attractor.sapargo.dto.PopularDirectionsResponse;
import kg.attractor.sapargo.service.PopularDirectionsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Карты и направления")
@RestController
public class PopularDirectionsController {
    private final PopularDirectionsService popularDirections;

    public PopularDirectionsController(PopularDirectionsService popularDirections) {
        this.popularDirections = popularDirections;
    }

    @Operation(summary = "Получить популярные направления",
            description = "Все. role=client или driver, по умолчанию client. 200 PopularDirectionsResponse, до 8 направлений.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @GetMapping("/api/directions/popular")
    public PopularDirectionsResponse popular(@RequestParam(defaultValue = "client") String role) {
        return popularDirections.findPopularDirections(role);
    }
}
