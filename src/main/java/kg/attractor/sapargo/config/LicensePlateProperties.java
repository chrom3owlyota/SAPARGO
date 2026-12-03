package kg.attractor.sapargo.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties("sapargo.license-plates")
public record LicensePlateProperties(List<String> regions, List<String> legacyRegions) {
    public LicensePlateProperties {
        regions = regions == null ? List.of() : List.copyOf(regions);
        legacyRegions = legacyRegions == null ? List.of() : List.copyOf(legacyRegions);
    }
}
