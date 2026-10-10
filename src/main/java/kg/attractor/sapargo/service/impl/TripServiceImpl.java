package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.LocationRequest;
import kg.attractor.sapargo.dto.TripCreateRequest;
import kg.attractor.sapargo.dto.TripSearchRequest;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.Trip;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.PassengerRequestStatus;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.models.enums.TripStatus;
import kg.attractor.sapargo.repository.PassengerRequestRepository;
import kg.attractor.sapargo.repository.TripRepository;
import kg.attractor.sapargo.service.TripService;
import kg.attractor.sapargo.service.UserService;
import kg.attractor.sapargo.service.VehicleService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;


@Service
public class TripServiceImpl implements TripService {

    private final TripRepository tripRepository;
    private final UserService userService;
    private final VehicleService vehicleService;
    private final PassengerRequestRepository passengerRequestRepository;


    @Transactional(readOnly = true)
    @Override
    public List<Trip> search(TripSearchRequest request) {
        LocalDate date = request.departureDate();

        var fromDate = date.atStartOfDay().atOffset(ZoneOffset.UTC);
        var toDate = date.plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC);

        List<Trip> trips = tripRepository.searchByRouteAndDate(
                TripStatus.PUBLISHED,
                fromDate,
                toDate,
                request.fromLocalityKey(),
                request.toLocalityKey()
        );

        return trips.stream()
                .filter(trip -> {
                    if (trip.getDepartureAt().isBefore(java.time.OffsetDateTime.now())) {
                        return false;
                    }

                    if (request.parcelsOnly()) {
                        return trip.isAllowsParcels();
                    }

                    long confirmed = passengerRequestRepository
                            .countByTrip_IdAndStatus(
                                    trip.getId(),
                                    PassengerRequestStatus.CONFIRMED
                            );

                    return trip.getOfferedSeats() - confirmed > 0;
                })
                .toList();
    }

    public TripServiceImpl(
            TripRepository tripRepository,
            UserService userService,
            VehicleService vehicleService,
            PassengerRequestRepository passengerRequestRepository
    ) {
        this.tripRepository = tripRepository;
        this.userService = userService;
        this.vehicleService = vehicleService;
        this.passengerRequestRepository = passengerRequestRepository;
    }

    @Override
    @Transactional
    public Trip create(TripCreateRequest request) {
        User driver = userService.getCurrentUser();

        boolean isDriver = driver.getRoles().stream()
                .anyMatch(role -> role.getRoleName() == RoleName.DRIVER);

        if (!isDriver) {
            throw new ApiException(HttpStatus.FORBIDDEN, "forbidden");
        }

        Vehicle vehicle = vehicleService.findByOwnerId(driver.getId());

        if (!vehicle.getId().equals(request.vehicleId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "forbidden");
        }

        if (request.offeredSeats() > vehicle.getPassengerCapacity()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "validation_failed"
            );
        }

        Trip trip = new Trip();
        trip.setDriver(driver);
        trip.setVehicle(vehicle);
        trip.setFrom(toLocation(request.from()));
        trip.setTo(toLocation(request.to()));
        trip.setDepartureAt(request.departureAt());
        trip.setOfferedSeats(request.offeredSeats());
        trip.setAllowsParcels(request.allowsParcels());
        trip.setAllowsBaggage(request.allowsBaggage());
        trip.setComment(request.comment());
        trip.setPricePerPassenger(request.pricePerPassenger());

        return tripRepository.save(trip);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Trip> findMyTrips() {
        User driver = userService.getCurrentUser();
        return tripRepository.findAllByDriver_IdOrderByDepartureAtAsc(
                driver.getId()
        );
    }

    private Location toLocation(LocationRequest request) {
        Location location = new Location();
        location.setLabel(request.label());
        location.setLatitude(request.latitude());
        location.setLongitude(request.longitude());
        location.setLocalityKey(request.localityKey());
        location.setLocalityName(request.localityName());
        return location;
    }

    @Transactional(readOnly = true)
    @Override
    public Trip findById(UUID id) {
        return tripRepository.findById(id)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND,
                        "trip_not_found"
                ));
    }
}