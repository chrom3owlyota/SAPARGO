package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.PublicUserResponse;

import java.util.UUID;

public interface ProfileService {
    PublicUserResponse getPublicProfile(UUID userId);
}
