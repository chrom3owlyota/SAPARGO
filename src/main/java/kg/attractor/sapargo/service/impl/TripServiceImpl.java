package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.validation.TelegramContacts;
import kg.attractor.sapargo.dto.LocationRequest;
import kg.attractor.sapargo.dto.TripCreateRequest;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.Trip;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.VehicleSnapshot;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.TripRepository;
import kg.attractor.sapargo.service.CatalogService;
import kg.attractor.sapargo.service.RestrictionService;
import kg.attractor.sapargo.service.TripService;
import kg.attractor.sapargo.service.UserService;
import kg.attractor.sapargo.service.VehicleService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TripServiceImpl implements TripService {

    private final TripRepository tripRepository;
    private final UserService userService;
    private final VehicleService vehicleService;
    private final RestrictionService restrictionService;
    private final CatalogService catalogService;

    public TripServiceImpl(
            TripRepository tripRepository,
            UserService userService,
            VehicleService vehicleService,
            RestrictionService restrictionService,
            CatalogService catalogService
    ) {
        this.tripRepository = tripRepository;
        this.userService = userService;
        this.vehicleService = vehicleService;
        this.restrictionService = restrictionService;
        this.catalogService = catalogService;
    }

    @Override
    @Transactional(readOnly = true)
    public Trip findEntity(java.util.UUID id) {
        return tripRepository.findById(id).orElseThrow(OfferMapper::notFound);
    }

    @Override
    @Transactional
    public Trip lockEntity(java.util.UUID id) {
        return tripRepository.findByIdForUpdate(id).orElseThrow(OfferMapper::notFound);
    }

    @Override
    @Transactional
    public Trip create(TripCreateRequest request) {
        User driver = userService.getCurrentUser();
        restrictionService.requireCanAct(driver);

        boolean isDriver = driver.getRoles().stream()
                .anyMatch(role -> role.getRoleName() == RoleName.DRIVER);

        if (!isDriver) {
            throw new ApiException(HttpStatus.FORBIDDEN, "forbidden");
        }

        if (!OfferMapper.hasPhone(driver)) throw OfferMapper.conflict("phone_required");
        PublicationService.validateDeparture(request.departureAt());
        Vehicle vehicle;
        try {
            vehicle = vehicleService.findUsableByOwnerIdForUpdate(driver.getId());
        } catch (ApiException exception) {
            if (exception.getStatus() == HttpStatus.NOT_FOUND) throw OfferMapper.conflict("vehicle_required");
            throw exception;
        }

        if (request.vehicleId() != null && !vehicle.getId().equals(request.vehicleId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "forbidden");
        }

        VehicleSnapshot snapshot = VehicleSnapshot.from(vehicle);
        Trip trip = new Trip();
        trip.setDriver(driver);
        trip.setVehicle(vehicle);
        trip.setVehicleSnapshot(snapshot);
        fill(trip, request, snapshot);

        restrictionService.requireDriverAvailable(driver);
        return tripRepository.save(trip);
    }

    @Override
    @Transactional
    public Trip update(Trip trip, TripCreateRequest request) {
        restrictionService.requireCanAct(trip.getDriver());
        PublicationService.validateDeparture(request.departureAt());
        VehicleSnapshot snapshot = trip.getVehicleSnapshot() == null
                ? VehicleSnapshot.from(trip.getVehicle()) : trip.getVehicleSnapshot();
        fill(trip, request, snapshot);
        return tripRepository.saveAndFlush(trip);
    }

    private void fill(Trip trip, TripCreateRequest request, VehicleSnapshot snapshot) {
        int seats = request.offeredSeats().intValueExact();
        TripSeats.validate(snapshot, catalogService.cargoVehicle(snapshot.getType()), seats, request.allowsParcels());

        boolean pickupAtAddress = Boolean.TRUE.equals(request.allowsPickupAtAddress());
        boolean smallCargo = Boolean.TRUE.equals(request.allowsSmallCargo());

        if (smallCargo && !request.allowsParcels()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", java.util.Map.of("allowsSmallCargo", "requires_parcels"));
        }

        if (seats > 0 && request.pricePerPassenger() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", java.util.Map.of("pricePerPassenger", "required"));
        }
        trip.setContactMethod(request.contactMethod());
        trip.setTelegramContact(TelegramContacts.forMethod(request.contactMethod(), request.telegramContact()));
        RoutePoints.requireDifferent(request.from(), request.to());
        trip.setFrom(toLocation(request.from()));
        trip.setTo(toLocation(request.to()));
        trip.setDepartureAt(request.departureAt());
        trip.setOfferedSeats(seats);
        trip.setAllowsParcels(request.allowsParcels());
        trip.setParcelPrice(request.allowsParcels() && request.parcelPrice() != null ? OfferMapper.money(request.parcelPrice()) : null);
        trip.setAllowsBaggage(request.allowsBaggage());
        trip.setAllowsPickupAtAddress(pickupAtAddress);
        trip.setPickupArea(pickupAtAddress ? OfferMapper.trimToNull(request.pickupArea()) : null);
        trip.setAllowsSmallCargo(smallCargo);
        trip.setAllowsAnimals(request.allowsAnimals());
        trip.setComment(OfferMapper.trimToNull(request.comment()));
        trip.setPricePerPassenger(seats == 0 ? null : OfferMapper.money(request.pricePerPassenger()));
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