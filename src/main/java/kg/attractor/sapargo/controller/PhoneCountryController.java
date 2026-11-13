package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import kg.attractor.sapargo.models.enums.PhoneCountry;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

@RestController
public class PhoneCountryController {
    @Operation(summary = "Поддерживаемые страны и единые правила проверки телефона")
    @GetMapping("/api/phone-countries")
    public List<CountryResponse> countries() {
        return Arrays.stream(PhoneCountry.values()).map(country -> new CountryResponse(
                country.name(), country.nameRu(), country.nameKy(), country.callingCode(),
                country.nationalPattern(), country.nationalLengths(), country.example())).toList();
    }

    public record CountryResponse(String id, String nameRu, String nameKy, String callingCode,
                                  String nationalPattern, List<Integer> nationalLengths, String example) {}
}
