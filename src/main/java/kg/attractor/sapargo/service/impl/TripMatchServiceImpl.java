package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.CargoRequestResponse;
import kg.attractor.sapargo.dto.LocationResponse;
import kg.attractor.sapargo.dto.ParcelOrderResponse;
import kg.attractor.sapargo.dto.RideRequestResponse;
import kg.attractor.sapargo.dto.TripMatchesResponse;
import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.ParcelOrder;
import kg.attractor.sapargo.models.RideRequest;
import kg.attractor.sapargo.models.Trip;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.CargoRequestStatus;
import kg.attractor.sapargo.models.enums.CargoRequestKind;
import kg.attractor.sapargo.models.enums.ParcelOrderStatus;
import kg.attractor.sapargo.models.enums.PassengerRequestStatus;
import kg.attractor.sapargo.models.enums.RideRequestStatus;
import kg.attractor.sapargo.models.enums.TripStatus;
import kg.attractor.sapargo.repository.CargoRequestRepository;
import kg.attractor.sapargo.repository.ParcelOrderRepository;
import kg.attractor.sapargo.repository.PassengerRequestRepository;
import kg.attractor.sapargo.repository.RideRequestRepository;
import kg.attractor.sapargo.repository.TripRepository;
import kg.attractor.sapargo.service.TripMatchService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static kg.attractor.sapargo.service.impl.OfferMapper.BISHKEK;
import static kg.attractor.sapargo.service.impl.OfferMapper.conflict;
import static kg.attractor.sapargo.service.impl.OfferMapper.forbidden;
import static kg.attractor.sapargo.service.impl.OfferMapper.money;
import static kg.attractor.sapargo.service.impl.OfferMapper.optionalMoney;
import static kg.attractor.sapargo.service.impl.OfferMapper.toBishkek;
import static kg.attractor.sapargo.service.impl.OfferMapper.toSummary;

@Service
@Transactional(readOnly = true)
public class TripMatchServiceImpl implements TripMatchService {
    static final int MATCH_LIMIT = 20;
    static final int WINDOW_DAYS = 1;

    private final TripRepository trips;
    private final PassengerRequestRepository passengerRequests;
    private final RideRequestRepository rideRequests;
    private final ParcelOrderRepository parcelOrders;
    private final CargoRequestRepository cargoRequests;
    private final UserService users;
    private final Clock clock;

    @Autowired
    public TripMatchServiceImpl(TripRepository trips, PassengerRequestRepository passengerRequests,
                                RideRequestRepository rideRequests, ParcelOrderRepository parcelOrders,
                                CargoRequestRepository cargoRequests, UserService users) {
        this(trips, passengerRequests, rideRequests, parcelOrders, cargoRequests, users, Clock.systemUTC());
    }

    TripMatchServiceImpl(TripRepository trips, PassengerRequestRepository passengerRequests,
                         RideRequestRepository rideRequests, ParcelOrderRepository parcelOrders,
                         CargoRequestRepository cargoRequests, UserService users, Clock clock) {
        this.trips = trips;
        this.passengerRequests = passengerRequests;
        this.rideRequests = rideRequests;
        this.parcelOrders = parcelOrders;
        this.cargoRequests = cargoRequests;
        this.users = users;
        this.clock = clock;
    }

    @Override
    public TripMatchesResponse findMatches(UUID tripId) {
        Trip trip = trips.findById(tripId).orElseThrow(OfferMapper::notFound);
        User driver = users.getCurrentUser();
        if (!trip.getDriver().getId().equals(driver.getId())) throw forbidden();
        OffsetDateTime now = OffsetDateTime.now(clock);
        if (trip.getStatus() != TripStatus.PUBLISHED || !trip.getDepartureAt().isAfter(now)) {
            throw conflict("publication_closed");
        }

        LocalDate tripDate = trip.getDepartureAt().atZoneSameInstant(BISHKEK).toLocalDate();
        LocalDate dateFrom = tripDate.minusDays(WINDOW_DAYS);
        LocalDate dateTo = tripDate.plusDays(WINDOW_DAYS);
        OffsetDateTime rangeStart = dateFrom.atStartOfDay(BISHKEK).toOffsetDateTime();
        OffsetDateTime rangeEnd = dateTo.plusDays(1).atStartOfDay(BISHKEK).toOffsetDateTime();
        String fromKey = trip.getFrom().getLocalityKey();
        String toKey = trip.getTo().getLocalityKey();
        Pageable limit = PageRequest.of(0, MATCH_LIMIT);

        long reserved = passengerRequests.countByTrip_IdAndStatusIn(trip.getId(),
                List.of(PassengerRequestStatus.CONFIRMED, PassengerRequestStatus.COMPLETED));
        int availableSeats = Math.max(0, trip.getOfferedSeats() - (int) reserved);

        List<RideRequestResponse> rides = availableSeats == 0 ? List.of()
                : rideRequests.findTripMatches(RideRequestStatus.OPEN, now, rangeStart, rangeEnd,
                        fromKey, toKey, driver.getId(), availableSeats, limit)
                .stream().map(this::rideResponse).toList();

        LocalDate today = LocalDate.now(clock.withZone(BISHKEK));
        List<ParcelOrderResponse> parcels = !trip.isAllowsParcels() ? List.of()
                : parcelOrders.findTripMatches(ParcelOrderStatus.OPEN, today, dateFrom, dateTo,
                        fromKey, toKey, driver.getId(), limit)
                .stream().map(TripMatchServiceImpl::parcelResponse).toList();

        List<CargoRequestResponse> cargo = cargoRequests.findTripMatches(CargoRequestStatus.OPEN, now,
                        rangeStart, rangeEnd, fromKey, toKey, trip.getVehicle().getType(), CargoRequestKind.CARGO, driver.getId(), limit)
                .stream().map(TripMatchServiceImpl::cargoResponse).toList();

        return new TripMatchesResponse(trip.getId(), dateFrom, dateTo, availableSeats, rides, parcels, cargo);
    }

    private RideRequestResponse rideResponse(RideRequest ride) {
        return new RideRequestResponse(ride.getId(), ride.getPublicId(), toSummary(ride.getPassenger()), location(ride.getFrom()),
                location(ride.getTo()), toBishkek(ride.getDepartureAt()), ride.getPassengers(), ride.isBaggage(),
                ride.getDesiredPrice() == null ? null : money(ride.getDesiredPrice()), ride.getComment(),
                ride.getContactMethod(), ride.getStatus(), true,
                toBishkek(ride.getCreatedAt()), toBishkek(ride.getUpdatedAt()), ride.getVehicleType());
    }

    private static ParcelOrderResponse parcelResponse(ParcelOrder order) {
        return new ParcelOrderResponse(order.getId(), order.getPublicId(), toSummary(order.getSender()),
                location(order.getFrom()), location(order.getTo()), order.getCategory(),
                order.getDescription(), order.getWeightKg().setScale(3), order.getDimensions(),
                order.getDeliveryDate(), optionalMoney(order.getBudget()), order.getStatus(), true,
                toBishkek(order.getCreatedAt()), toBishkek(order.getUpdatedAt()), order.getContactMethod(), order.getVehicleType(),
                order.getDeliveryTime(), ItemSizes.view(order.getSize()));
    }

    private static CargoRequestResponse cargoResponse(CargoRequest request) {
        return new CargoRequestResponse(request.getId(), request.getPublicId(), toSummary(request.getClient()),
                location(request.getFrom()), location(request.getTo()), toBishkek(request.getDepartureAt()),
                request.getVehicleType(), request.getCargoType(),
                request.getWeightKg() == null ? null : request.getWeightKg().setScale(3),
                request.getDimensions(), optionalMoney(request.getBudget()), request.getComment(), request.getLoaders(),
                request.getStatus(), true, toBishkek(request.getCreatedAt()), toBishkek(request.getUpdatedAt()),
                request.getRequestType(), request.getAnimalType(), request.getAnimalCount(), request.getContactMethod(),
                request.getLengthM(), request.getWidthM(), request.getHeightM(), request.getServiceCategory());
    }

    private static LocationResponse location(Location value) {
        return new LocationResponse(value.getLabel(), value.getLatitude(), value.getLongitude(),
                value.getLocalityKey(), value.getLocalityName());
    }
}
