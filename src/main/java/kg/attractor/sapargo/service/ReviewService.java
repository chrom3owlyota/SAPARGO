package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.ReviewType;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface ReviewService {
    ReviewResponse create(ReviewType type, UUID id, ReviewCreateRequest request);
    ReviewStateResponse state(ReviewType type, UUID id);
    Map<UUID, ReviewStateResponse> passengerStates(List<PassengerRequest> requests, User viewer);
    Map<UUID, ReviewStateResponse> parcelStates(List<ParcelRequest> requests, User viewer);
    Map<UUID, ReviewStateResponse> offerStates(List<CargoOffer> offers, User viewer);
    ReviewPageResponse received(UUID userId, int page, int size);
    List<UserRatingResponse> ratings(List<UUID> userIds);
}
