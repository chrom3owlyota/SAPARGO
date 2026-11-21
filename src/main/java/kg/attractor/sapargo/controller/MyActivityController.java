package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import kg.attractor.sapargo.dto.MyActivityResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.service.impl.MyActivityService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Моя активность")
@RestController
public class MyActivityController {
    private final MyActivityService activity;

    public MyActivityController(MyActivityService activity) {
        this.activity = activity;
    }

    @Operation(summary = "Получить записи своего раздела активности",
            description = "Для текущего аккаунта. Выберите роль client или driver, раздел orders или publications и период активности active или history.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @GetMapping("/api/my/activity")
    public PageResponse<MyActivityResponse> find(@RequestParam(defaultValue = "client") String role,
                                                @RequestParam(defaultValue = "active") String scope,
                                                @RequestParam(defaultValue = "orders") String section,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        return activity.find(role, scope, section, page, size);
    }
}
