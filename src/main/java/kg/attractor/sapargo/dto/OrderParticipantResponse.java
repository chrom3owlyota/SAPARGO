package kg.attractor.sapargo.dto;

import java.util.List;
import java.util.UUID;

public record OrderParticipantResponse(
        String role,
        UUID id,
        String name,
        String email,
        String phone,
        List<AdminRestrictionResponse> activeRestrictions
) {
}
