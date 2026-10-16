package kg.attractor.sapargo.dto;

import java.util.List;

public record PopularDirectionsResponse(List<PopularDirectionResponse> items) {
    public PopularDirectionsResponse {
        items = List.copyOf(items);
    }
}
