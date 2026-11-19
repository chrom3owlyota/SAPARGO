package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import kg.attractor.sapargo.models.enums.PhoneCountry;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

@Tag(name = "Справочники")
@RestController
public class PhoneCountryController {
    @Operation(summary = "Получить страны и правила ввода телефонов",
            description = "Публично. 200 массив стран и правил: id, nameRu, nameKy, callingCode, nationalPattern, nationalLengths, example.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/api/phone-countries")
    public List<CountryResponse> countries() {
        return Arrays.stream(PhoneCountry.values()).map(CountryResponse::from).toList();
    }

    public record CountryResponse(String id, String nameRu, String nameKy, String callingCode,
                                  String nationalPattern, List<Integer> nationalLengths, String example) {
        public static CountryResponse from(PhoneCountry country) {
            return new CountryResponse(country.name(), country.nameRu(), country.nameKy(), country.callingCode(),
                    country.nationalPattern(), country.nationalLengths(), country.example());
        }
    }
}
