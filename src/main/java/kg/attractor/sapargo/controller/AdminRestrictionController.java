package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.AdminRestrictionResponse;
import kg.attractor.sapargo.dto.AdminUserRestrictionsResponse;
import kg.attractor.sapargo.dto.ReasonRequest;
import kg.attractor.sapargo.dto.RestrictionCreateRequest;
import kg.attractor.sapargo.service.AdminRestrictionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class AdminRestrictionController {
    private final AdminRestrictionService restrictions;

    public AdminRestrictionController(AdminRestrictionService restrictions) {
        this.restrictions = restrictions;
    }

    @GetMapping("/api/admin/users/{id}/restrictions")
    public AdminUserRestrictionsResponse forUser(@PathVariable UUID id) {
        return restrictions.forUser(id);
    }

    @PostMapping("/api/admin/users/{id}/restrictions")
    @ApiResponse(responseCode = "201", description = "Ограничение создано", useReturnTypeSchema = true)
    public ResponseEntity<AdminRestrictionResponse> restrict(@PathVariable UUID id,
                                                             @Valid @RequestBody RestrictionCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(restrictions.restrict(id, request));
    }

    @PostMapping("/api/admin/restrictions/{id}/lift")
    public AdminRestrictionResponse lift(@PathVariable UUID id, @Valid @RequestBody ReasonRequest request) {
        return restrictions.lift(id, request);
    }
}
