package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.AdminReviewDetailsResponse;
import kg.attractor.sapargo.dto.AdminReviewResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.ReasonRequest;
import kg.attractor.sapargo.models.enums.ReviewStatus;

import java.util.UUID;

public interface AdminReviewService {
    PageResponse<AdminReviewResponse> search(UUID authorId, UUID recipientId, Integer rating, ReviewStatus status,
                                             int page, int size);

    AdminReviewDetailsResponse findById(UUID id);

    AdminReviewDetailsResponse hide(UUID id, ReasonRequest request);
}
