package kg.attractor.sapargo.models.converters;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import kg.attractor.sapargo.models.enums.Language;

@Converter
public class LanguageConverter implements AttributeConverter<Language, String> {

    @Override
    public String convertToDatabaseColumn(Language language) {
        if (language == null) {
            return null;
        }

        return language.name().toLowerCase();
    }

    @Override
    public Language convertToEntityAttribute(String value) {
        if (value == null) {
            return null;
        }

        return Language.valueOf(value.toUpperCase());
    }
}