package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.CargoRequestCreateRequest;
import kg.attractor.sapargo.dto.CargoRequestSearchRequest;
import kg.attractor.sapargo.dto.LocationRequest;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.CargoRequestStatus;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.CargoRequestRepository;
import kg.attractor.sapargo.service.CargoRequestService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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


    @Transactional(readOnly = true)
    @Override
    public List<CargoRequest> search(CargoRequestSearchRequest request) {
        ZoneId bishkekZone = ZoneId.of("Asia/Bishkek");

        LocalDate date = request.departureDate();

        OffsetDateTime fromDate = date
                .atStartOfDay(bishkekZone)
                .toOffsetDateTime();

        OffsetDateTime toDate = date
                .plusDays(1)
                .atStartOfDay(bishkekZone)
                .toOffsetDateTime();

        OffsetDateTime now = OffsetDateTime.now(bishkekZone);

        OffsetDateTime effectiveFromDate =
                fromDate.isBefore(now) ? now : fromDate;

        if (!effectiveFromDate.isBefore(toDate)) {
            return List.of();
        }

        return cargoRequestRepository.searchByRouteDateAndVehicleType(
                CargoRequestStatus.OPEN,
                effectiveFromDate,
                toDate,
                request.fromLocalityKey().trim(),
                request.toLocalityKey().trim(),
                request.vehicleType(),
                Pageable.unpaged()
        );
    }

    @Transactional(readOnly = true)
    @Override
    public List<CargoRequest> findMyRequests() {
        User client = userService.getCurrentUser();

        return cargoRequestRepository
                .findAllByClient_IdOrderByDepartureAtAsc(client.getId());
    }

    @Transactional(readOnly = true)
    @Override
    public CargoRequest findById(UUID id) {
        return cargoRequestRepository.findById(id)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND,
                        "cargo_request_not_found"
                ));
    }

}
