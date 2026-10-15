package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.dto.PublicUserResponse;
import kg.attractor.sapargo.service.ProfileService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/users")
public class UserController {
    private final ProfileService profileService;

    public UserController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping("/{id}")
    public PublicUserResponse getPublicProfile(@PathVariable UUID id) {
        return profileService.getPublicProfile(id);
    }
}
