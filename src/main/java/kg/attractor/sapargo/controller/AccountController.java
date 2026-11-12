package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.service.AccountService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/account")
public class AccountController {
    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping
    public AccountResponse getAccount() {
        return accountService.getCurrentAccount();
    }

    @PatchMapping("/phone")
    public AccountResponse updatePhone(@Valid @RequestBody PhoneUpdateRequest request) {
        return accountService.updatePhone(request);
    }

    @PatchMapping("/language")
    public AccountResponse updateLanguage(@Valid @RequestBody LanguageUpdateRequest request) {
        return accountService.updateLanguage(request);
    }

    @PatchMapping("/name")
    public AccountResponse updateName(@Valid @RequestBody NameUpdateRequest request) {
        return accountService.updateName(request);
    }

    @PutMapping("/vehicle")
    public VehicleResponse updateVehicle(@Valid @RequestBody VehicleRequest request) {
        return accountService.updateVehicle(request);
    }

    @GetMapping("/vehicle")
    public VehicleResponse getVehicle() {
        return accountService.getCurrentVehicle();
    }

    @PostMapping("/vehicle")
    @ApiResponse(responseCode = "201", description = "Автомобиль добавлен", useReturnTypeSchema = true)
    public ResponseEntity<VehicleResponse> addVehicle(
            @Valid @RequestBody VehicleRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(accountService.addVehicle(request, httpRequest, httpResponse));
    }
}
