package kg.attractor.sapargo.dto;

public record LocationResponse(
        String label,
        double latitude,
        double longitude,
        String localityKey,
        String localityName
) {
}