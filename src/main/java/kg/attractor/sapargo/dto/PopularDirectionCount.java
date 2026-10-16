package kg.attractor.sapargo.dto;

public record PopularDirectionCount(
        String fromLocalityKey,
        String fromLocalityName,
        String toLocalityKey,
        String toLocalityName,
        Long publicationCount
) {
}
