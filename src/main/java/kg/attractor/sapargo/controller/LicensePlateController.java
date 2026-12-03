package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import kg.attractor.sapargo.config.LicensePlateProperties;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Справочники")
@RestController
public class LicensePlateController {
    private final LicensePlateProperties properties;

    public LicensePlateController(LicensePlateProperties properties) {
        this.properties = properties;
    }

    @Operation(summary = "Получить правила госномеров",
            description = "Публично. 200 коды регионов для номеров «01 123 ABC» и «01 123 AB» (regions) и буквы регионов для старого образца «B 1234 AB» (legacyRegions).")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/api/license-plates/rules")
    public RulesResponse rules() {
        return new RulesResponse(properties.regions(), properties.legacyRegions());
    }

    public record RulesResponse(List<String> regions, List<String> legacyRegions) {
    }
}
