package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import kg.attractor.sapargo.dto.AccountRulesResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AccountRulesController {
    @GetMapping("/api/auth/rules")
    @Operation(summary = "Правила имени и нового пароля для всех форм аккаунта")
    public AccountRulesResponse rules() {
        return AccountRulesResponse.current();
    }
}
