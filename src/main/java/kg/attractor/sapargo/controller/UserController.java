package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import kg.attractor.sapargo.dto.PublicUserResponse;
import kg.attractor.sapargo.service.ProfileService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Пользователи")
@RestController
@RequestMapping("/api/users")
public class UserController {
    private final ProfileService profileService;

    public UserController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @Operation(summary = "Посмотреть публичный профиль",
            description = "Все. ID пользователя. 200 PublicUserResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @GetMapping("/{id}")
    public PublicUserResponse getPublicProfile(@PathVariable UUID id) {
        return profileService.getPublicProfile(id);
    }
}
