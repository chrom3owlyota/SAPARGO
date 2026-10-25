package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.CargoRequestCreateRequest;
import kg.attractor.sapargo.dto.LocationRequest;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.CargoRequestRepository;
import kg.attractor.sapargo.service.CargoRequestService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
public class CargoRequestServiceImpl implements CargoRequestService {

    private final CargoRequestRepository cargoRequestRepository;
    private final UserService userService;

    public CargoRequestServiceImpl(
            CargoRequestRepository cargoRequestRepository,
            UserService userService
    ) {
        this.cargoRequestRepository = cargoRequestRepository;
        this.userService = userService;
    }

    @Override
    @Transactional
    public CargoRequest create(CargoRequestCreateRequest request) {
        User client = userService.getCurrentUser();

        boolean isClient = client.getRoles().stream()
                .anyMatch(role -> role.getRoleName() == RoleName.CLIENT);

        if (!isClient) {
            throw new ApiException(HttpStatus.FORBIDDEN, "forbidden");
        }

        if (client.getPhone() == null || client.getPhone().isBlank()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "phone_required"
            );
        }

        PublicationService.validateDeparture(request.departureAt());
        if (request.vehicleType() == kg.attractor.sapargo.models.enums.VehicleType.CAR
                || request.vehicleType() == kg.attractor.sapargo.models.enums.VehicleType.MINIVAN) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of("vehicleType", "invalid"));
        }
        CargoRequest cargoRequest = new CargoRequest();
        cargoRequest.setClient(client);
        cargoRequest.setFrom(toLocation(request.from()));
        cargoRequest.setTo(toLocation(request.to()));
        cargoRequest.setDepartureAt(request.departureAt());
        cargoRequest.setCargoType(request.cargoType().trim());
        cargoRequest.setVehicleType(request.vehicleType());
        cargoRequest.setWeightKg(request.weightKg().setScale(3));
        cargoRequest.setDimensions(request.dimensions().trim());
        cargoRequest.setBudget(OfferMapper.money(request.budget()));
        cargoRequest.setComment(OfferMapper.trimToNull(request.comment()));
        cargoRequest.setLoaders(request.loaders() == null ? 0 : request.loaders());

        return cargoRequestRepository.save(cargoRequest);
    }

    private Location toLocation(LocationRequest request) {
        Location location = new Location();
        location.setLabel(request.label().trim());
        location.setLatitude(request.latitude());
        location.setLongitude(request.longitude());
        location.setLocalityKey(request.localityKey().trim());
        location.setLocalityName(request.localityName().trim());
        return location;
    }

}
