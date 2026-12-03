package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.VehicleRequest;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.CatalogKind;
import kg.attractor.sapargo.models.enums.VehicleColor;
import kg.attractor.sapargo.repository.VehicleRepository;
import kg.attractor.sapargo.service.CatalogService;
import kg.attractor.sapargo.service.VehicleService;
import jakarta.persistence.EntityManager;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.Optional;

@Service
public class VehicleServiceImpl implements VehicleService {
    private final VehicleRepository vehicleRepository;
    private final EntityManager entityManager;
    private final CatalogService catalogService;

    public VehicleServiceImpl(VehicleRepository vehicleRepository, EntityManager entityManager,
                              CatalogService catalogService) {
        this.vehicleRepository = vehicleRepository;
        this.entityManager = entityManager;
        this.catalogService = catalogService;
    }

    @Override
    public Vehicle findByOwnerId(UUID ownerId) {
        return findOptionalByOwnerId(ownerId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "not_found"));
    }

    @Override
    public Optional<Vehicle> findOptionalByOwnerId(UUID ownerId) {
        return vehicleRepository.findByOwner_Id(ownerId);
    }

    @Override
    public Vehicle findByOwnerIdForUpdate(UUID ownerId) {
        Vehicle vehicle = vehicleRepository.findByOwnerIdForUpdate(ownerId)
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "vehicle_required"));
        entityManager.refresh(vehicle);
        return vehicle;
    }

    @Override
    public Vehicle findUsableByOwnerIdForUpdate(UUID ownerId) {
        Vehicle vehicle = findByOwnerIdForUpdate(ownerId);
        if (vehicle.isRestricted()) throw new ApiException(HttpStatus.CONFLICT, "vehicle_restricted");
        return vehicle;
    }

    @Override
    public boolean existsByOwnerId(UUID ownerId) {
        return vehicleRepository.existsByOwner_Id(ownerId);
    }

    @Override
    public Vehicle create(User owner, VehicleRequest request, String fieldPrefix) {
        if (existsByOwnerId(owner.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "vehicle_already_exists");
        }
        validateConditionalFields(request, fieldPrefix, null);

        Vehicle vehicle = new Vehicle();
        vehicle.setOwner(owner);
        apply(vehicle, request);
        return vehicleRepository.save(vehicle);
    }

    @Override
    @Transactional
    public Vehicle update(User owner, VehicleRequest request) {
        Vehicle vehicle = findByOwnerIdForUpdate(owner.getId());
        if (isInUse(vehicle) && !sameExceptAnimalSupport(vehicle, request)) {
            throw new ApiException(HttpStatus.CONFLICT, "vehicle_in_use");
        }
        validateConditionalFields(request, "", vehicle.getType());
        apply(vehicle, request);
        return vehicleRepository.saveAndFlush(vehicle);
    }

    private boolean isInUse(Vehicle vehicle) {
        return vehicleRepository.isInUse(vehicle.getId());
    }

    private void apply(Vehicle vehicle, VehicleRequest request) {
        vehicle.setType(request.type().trim());
        vehicle.setBrand(request.brand().trim());
        vehicle.setModel(request.model().trim());
        vehicle.setLicensePlate(request.licensePlate().trim());
        vehicle.setColor(request.color().trim());
        vehicle.setPassengerCapacity(request.passengerCapacity());
        vehicle.setLoadCapacityKg(request.loadCapacityKg());
        vehicle.setBodyType(request.bodyType());
        vehicle.setSupportsAnimalTransport(request.supportsAnimalTransport());
    }

    private boolean sameExceptAnimalSupport(Vehicle vehicle, VehicleRequest request) {
        return Objects.equals(vehicle.getType(), request.type().trim())
                && vehicle.getBrand().equals(request.brand().trim())
                && vehicle.getModel().equals(request.model().trim())
                && vehicle.getLicensePlate().equals(request.licensePlate().trim())
                && vehicle.getColor().equals(request.color().trim())
                && vehicle.getPassengerCapacity() == request.passengerCapacity()
                && sameDecimal(vehicle.getLoadCapacityKg(), request.loadCapacityKg())
                && vehicle.getBodyType() == request.bodyType();
    }

    private boolean sameDecimal(java.math.BigDecimal first, java.math.BigDecimal second) {
        if (first == null || second == null) return first == second;
        return first.compareTo(second) == 0;
    }

    private void validateConditionalFields(VehicleRequest request, String fieldPrefix, String currentType) {
        String type = request.type().trim();
        if (!type.equals(currentType)) catalogService.requireActive(CatalogKind.VEHICLE_TYPE, type, fieldPrefix + "type");
        boolean cargo = catalogService.cargoVehicle(type);

        String loadCapacityField = fieldPrefix + "loadCapacityKg";
        String bodyTypeField = fieldPrefix + "bodyType";

        if (!VehicleColor.isKnown(request.color().trim())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed",
                    Map.of(fieldPrefix + "color", "invalid_color"));
        }

        if (cargo && request.loadCapacityKg() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed",
                    Map.of(loadCapacityField, "required"));
        }
        if (cargo && request.bodyType() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed",
                    Map.of(bodyTypeField, "required"));
        }
        if (!cargo && (request.loadCapacityKg() != null || request.bodyType() != null)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed",
                    Map.of(loadCapacityField, "invalid", bodyTypeField, "invalid"));
        }
    }
}
