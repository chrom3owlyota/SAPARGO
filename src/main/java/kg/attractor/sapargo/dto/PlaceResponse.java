package kg.attractor.sapargo.dto;

public record PlaceResponse(String label, double latitude, double longitude,
                            String localityKey, String localityName,
                            String name, PlaceType type, String area) {
}
