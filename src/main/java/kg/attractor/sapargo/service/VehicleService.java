package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.VehicleRequest;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;

import java.util.UUID;
import java.util.Optional;

public interface VehicleService {
    Vehicle findByOwnerId(UUID ownerId);
    Optional<Vehicle> findOptionalByOwnerId(UUID ownerId);
    Vehicle findByOwnerIdForUpdate(UUID ownerId);

    Vehicle findUsableByOwnerIdForUpdate(UUID ownerId);
    boolean existsByOwnerId(UUID ownerId);
    Vehicle create(User owner, VehicleRequest request, String fieldPrefix);
    Vehicle update(User owner, VehicleRequest request);
}
