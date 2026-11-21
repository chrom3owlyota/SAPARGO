package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import kg.attractor.sapargo.dto.AccountRulesResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Авторизация")
@RestController
public class AccountRulesController {
    @GetMapping("/api/auth/rules")
    @Operation(summary = "Получить правила имени и нового пароля",
            description = "Публичный справочник ограничений для регистрации, профиля и восстановления. Длина пароля проверяется также в байтах UTF-8.")
    @ApiResponse(responseCode = "200", description = "Текущие ограничения длины имени и пароля", useReturnTypeSchema = true)
    public AccountRulesResponse rules() {
        return AccountRulesResponse.current();
    }
}
