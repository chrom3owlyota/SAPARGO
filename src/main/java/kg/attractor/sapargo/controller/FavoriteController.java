package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.FavoriteCreateRequest;
import kg.attractor.sapargo.dto.FavoriteResponse;
import kg.attractor.sapargo.service.FavoriteService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Tag(name = "Избранное")
@RestController
@RequestMapping("/api/favorites")
public class FavoriteController {

    private final FavoriteService favoriteService;

    public FavoriteController(FavoriteService favoriteService) {
        this.favoriteService = favoriteService;
    }

    @Operation(summary = "Добавить объявление в избранное",
            description = "JSON с обязательными `listingType` и `listingId` (UUID объявления). 200 FavoriteResponse. Повтор возвращает ту же запись.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed)")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (listing_not_found)")
    @PostMapping
    @ResponseStatus(HttpStatus.OK)
    public FavoriteResponse add(
            @Valid @RequestBody FavoriteCreateRequest request
    ) {
        return favoriteService.add(request);
    }

    @Operation(summary = "Посмотреть своё избранное",
            description = "Без параметров. 200 массив своих FavoriteResponse, новые первыми.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "Требуется вход (authentication_required)")
    @GetMapping
    public List<FavoriteResponse> getMine() {
        return favoriteService.getMine();
    }

    @Operation(summary = "Убрать объявление из избранного",
            description = "UUID записи избранного. 204 без тела.")
    @ApiResponse(responseCode = "204", description = "Операция выполнена, тело ответа отсутствует")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (favorite_not_found)")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable UUID id) {
        favoriteService.remove(id);
    }
}