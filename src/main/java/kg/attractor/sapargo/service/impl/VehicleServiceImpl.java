package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.VehicleRequest;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.repository.VehicleRepository;
import kg.attractor.sapargo.service.VehicleService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class VehicleServiceImpl implements VehicleService {
    private final VehicleRepository vehicleRepository;

    public VehicleServiceImpl(VehicleRepository vehicleRepository) {
        this.vehicleRepository = vehicleRepository;
    }

    @Override
    public Vehicle findByOwnerId(UUID ownerId) {
        return vehicleRepository.findByOwner_Id(ownerId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "not_found"));
    }

    @Override
    public boolean existsByOwnerId(UUID ownerId) {
        return vehicleRepository.existsByOwner_Id(ownerId);
    }

    @Override
    public Vehicle create(User owner, VehicleRequest request) {
        if (existsByOwnerId(owner.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "vehicle_already_exists");
        }
        validateConditionalFields(request);

        Vehicle vehicle = new Vehicle();
        vehicle.setOwner(owner);
        vehicle.setType(request.type().name());
        vehicle.setBrand(request.brand().trim());
        vehicle.setModel(request.model().trim());
        vehicle.setLicensePlate(request.licensePlate().trim());
        vehicle.setColor(request.color().trim());
        vehicle.setPassengerCapacity(request.passengerCapacity());
        vehicle.setLoadCapacityKg(request.loadCapacityKg());
        vehicle.setBodyType(request.bodyType() == null ? null : request.bodyType().name());
        return vehicleRepository.save(vehicle);
    }

    private void validateConditionalFields(VehicleRequest request) {
        boolean cargo = request.type() == VehicleType.PORTER
                || request.type() == VehicleType.GAZELLE
                || request.type() == VehicleType.TRUCK;
        if (cargo && request.loadCapacityKg() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed",
                    java.util.Map.of("loadCapacityKg", "required"));
        }
        if (cargo && request.bodyType() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed",
                    java.util.Map.of("bodyType", "required"));
        }
        if (!cargo && (request.loadCapacityKg() != null || request.bodyType() != null)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed",
                    java.util.Map.of("loadCapacityKg", "invalid", "bodyType", "invalid"));
        }
    }
}
