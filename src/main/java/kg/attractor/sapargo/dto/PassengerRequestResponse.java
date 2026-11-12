package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.PassengerRequestStatus;

import java.time.OffsetDateTime;
import java.util.UUID;

public record PassengerRequestResponse(
        UUID id, String publicId,
        UUID tripId,
        UserSummaryResponse passenger,
        PassengerRequestStatus status,
        String agreedPrice,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        boolean canReview,
        ReviewResponse myReview
) {}
