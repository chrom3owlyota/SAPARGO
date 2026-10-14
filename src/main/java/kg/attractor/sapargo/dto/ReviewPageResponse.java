package kg.attractor.sapargo.dto;

import java.util.List;

public record ReviewPageResponse(List<ReviewResponse> items, int page, int size,
                                 long totalElements, RatingResponse rating) {
}
