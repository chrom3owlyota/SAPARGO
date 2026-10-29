package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.VehicleRequest;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.CargoOfferStatus;
import kg.attractor.sapargo.models.enums.CargoRequestStatus;
import kg.attractor.sapargo.models.enums.FreeTransportRequestStatus;
import kg.attractor.sapargo.models.enums.FreeTransportStatus;
import kg.attractor.sapargo.models.enums.TripStatus;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.repository.CargoOfferRepository;
import kg.attractor.sapargo.repository.FreeTransportRepository;
import kg.attractor.sapargo.repository.FreeTransportRequestRepository;
import kg.attractor.sapargo.repository.TripRepository;
import kg.attractor.sapargo.repository.VehicleRepository;
import kg.attractor.sapargo.service.VehicleService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

@Service
public class VehicleServiceImpl implements VehicleService {
    private final VehicleRepository vehicleRepository;
    private final TripRepository tripRepository;
    private final CargoOfferRepository cargoOfferRepository;
    private final FreeTransportRepository freeTransportRepository;
    private final FreeTransportRequestRepository freeTransportRequestRepository;

    public VehicleServiceImpl(VehicleRepository vehicleRepository, TripRepository tripRepository,
                              CargoOfferRepository cargoOfferRepository,
                              FreeTransportRepository freeTransportRepository,
                              FreeTransportRequestRepository freeTransportRequestRepository) {
        this.vehicleRepository = vehicleRepository;
        this.tripRepository = tripRepository;
        this.cargoOfferRepository = cargoOfferRepository;
        this.freeTransportRepository = freeTransportRepository;
        this.freeTransportRequestRepository = freeTransportRequestRepository;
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
    public Vehicle create(User owner, VehicleRequest request, String fieldPrefix) {
        if (existsByOwnerId(owner.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "vehicle_already_exists");
        }
        validateConditionalFields(request, fieldPrefix);

        Vehicle vehicle = new Vehicle();
        vehicle.setOwner(owner);
        apply(vehicle, request);
        return vehicleRepository.save(vehicle);
    }

    @Override
    @Transactional
    public Vehicle update(User owner, VehicleRequest request) {
        Vehicle vehicle = vehicleRepository.findByOwnerIdForUpdate(owner.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "vehicle_required"));
        if (isInUse(vehicle) && !sameExceptAnimalSupport(vehicle, request)) {
            throw new ApiException(HttpStatus.CONFLICT, "vehicle_in_use");
        }
        validateConditionalFields(request, "");
        apply(vehicle, request);
        return vehicleRepository.saveAndFlush(vehicle);
    }

    private boolean isInUse(Vehicle vehicle) {
        OffsetDateTime now = OffsetDateTime.now();
        return tripRepository.existsByVehicle_IdAndStatusAndDepartureAtAfter(vehicle.getId(), TripStatus.PUBLISHED, now)
                || cargoOfferRepository.isVehicleInUse(vehicle.getId(), now, CargoOfferStatus.PENDING,
                CargoOfferStatus.ACCEPTED, CargoRequestStatus.OPEN, CargoRequestStatus.DRIVER_SELECTED)
                || freeTransportRepository.existsByVehicle_IdAndStatusAndAvailableUntilAfter(
                vehicle.getId(), FreeTransportStatus.OPEN, now)
                || freeTransportRequestRepository.existsByFreeTransport_Vehicle_IdAndStatus(
                vehicle.getId(), FreeTransportRequestStatus.ACCEPTED);
    }

    private void apply(Vehicle vehicle, VehicleRequest request) {
        vehicle.setType(request.type());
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
        return vehicle.getType() == request.type()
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

    private void validateConditionalFields(VehicleRequest request, String fieldPrefix) {
        boolean cargo = request.type() == VehicleType.PORTER
                || request.type() == VehicleType.GAZELLE
                || request.type() == VehicleType.TRUCK;

        String loadCapacityField = fieldPrefix + "loadCapacityKg";
        String bodyTypeField = fieldPrefix + "bodyType";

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
