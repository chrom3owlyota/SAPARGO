package kg.attractor.sapargo.dto;

public record PopularDirectionResponse(
        DirectionPointResponse from,
        DirectionPointResponse to,
        long publicationCount
) {
}
