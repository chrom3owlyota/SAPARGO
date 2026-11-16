package kg.attractor.sapargo.dto;

import java.util.UUID;

public record CancellationUserResponse(UUID id, String name, String email, String phone) {
}