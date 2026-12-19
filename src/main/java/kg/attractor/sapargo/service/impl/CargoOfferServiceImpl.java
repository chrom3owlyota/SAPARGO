package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.CargoOfferCreateRequest;
import kg.attractor.sapargo.dto.CargoOfferResponse;
import kg.attractor.sapargo.dto.MyScope;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.TransportContactsResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.CargoOffer;
import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.VehicleSnapshot;
import kg.attractor.sapargo.models.enums.CargoOfferStatus;
import kg.attractor.sapargo.models.enums.CargoRequestStatus;
import kg.attractor.sapargo.models.enums.CargoRequestKind;
import kg.attractor.sapargo.repository.CargoOfferRepository;
import kg.attractor.sapargo.service.CargoRequestService;
import kg.attractor.sapargo.service.VehicleService;
import kg.attractor.sapargo.service.CargoOfferService;
import kg.attractor.sapargo.service.NotificationService;
import kg.attractor.sapargo.service.RestrictionService;
import kg.attractor.sapargo.service.UserService;
import kg.attractor.sapargo.service.ReviewService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.UUID;
import java.util.List;
import java.util.Objects;

import static kg.attractor.sapargo.service.impl.OfferMapper.conflict;
import static kg.attractor.sapargo.service.impl.OfferMapper.forbidden;
import static kg.attractor.sapargo.service.impl.OfferMapper.hasPhone;
import static kg.attractor.sapargo.service.impl.OfferMapper.money;
import static kg.attractor.sapargo.service.impl.OfferMapper.notFound;
import static kg.attractor.sapargo.service.impl.OfferMapper.pageRequest;
import static kg.attractor.sapargo.service.impl.OfferMapper.toContacts;
import static kg.attractor.sapargo.service.impl.OfferMapper.toPage;
import static kg.attractor.sapargo.service.impl.OfferMapper.trimToNull;

@Service
public class CargoOfferServiceImpl implements CargoOfferService {
    private final CargoOfferRepository cargoOfferRepository;
    private final CargoRequestService cargoRequests;
    private final VehicleService vehicles;
    private final UserService userService;
    private final ReviewService reviewService;
    private final NotificationService notificationService;
    private final RestrictionService restrictionService;
    private final Clock clock;

    @Autowired
    public CargoOfferServiceImpl(CargoOfferRepository cargoOfferRepository,
                                 CargoRequestService cargoRequests,
                                 VehicleService vehicles,
                                 UserService userService, ReviewService reviewService,
                                 NotificationService notificationService,
                                 RestrictionService restrictionService) {
        this(cargoOfferRepository, cargoRequests, vehicles, userService, reviewService,
                notificationService, restrictionService, Clock.systemUTC());
    }

    CargoOfferServiceImpl(CargoOfferRepository cargoOfferRepository,
                          CargoRequestService cargoRequests,
                          VehicleService vehicles,
                          UserService userService, ReviewService reviewService,
                          NotificationService notificationService, RestrictionService restrictionService,
                          Clock clock) {
        this.cargoOfferRepository = cargoOfferRepository;
        this.cargoRequests = cargoRequests;
        this.vehicles = vehicles;
        this.userService = userService;
        this.reviewService = reviewService;
        this.notificationService = notificationService;
        this.restrictionService = restrictionService;
        this.clock = clock;
    }

    @Override
    @Transactional
    public CargoOfferResponse create(UUID cargoRequestId, CargoOfferCreateRequest request) {
        User driver = userService.getCurrentUser();
        restrictionService.requireCanAct(driver);
        CargoRequest cargo = cargoRequests.lockEntity(cargoRequestId);

        if (isAuthor(cargo, driver)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "self_request");
        }
        if (!hasPhone(driver)) {
            throw conflict("phone_required");
        }
        Vehicle vehicle = vehicles.findUsableByOwnerIdForUpdate(driver.getId());
        if (!acceptsOffers(cargo) || restrictionService.isRestricted(cargo.getClient().getId())) {
            throw conflict("publication_closed");
        }
        if (!Objects.equals(vehicle.getType(), cargo.getVehicleType())) {
            throw conflict("vehicle_type_mismatch");
        }
        if (cargo.getRequestType() == CargoRequestKind.ANIMALS && !vehicle.isSupportsAnimalTransport()) {
            throw conflict("vehicle_not_suitable_for_animals");
        }
        boolean hasActiveOffer = cargoOfferRepository.existsByCargoRequest_IdAndVehicle_Owner_IdAndStatusIn(
                cargoRequestId, driver.getId(), EnumSet.of(CargoOfferStatus.PENDING, CargoOfferStatus.ACCEPTED));
        if (hasActiveOffer) {
            throw conflict("duplicate_offer");
        }
        if (cargoOfferRepository.existsByCargoRequest_IdAndVehicle_Owner_IdAndStatusIn(
                cargoRequestId, driver.getId(), EnumSet.of(CargoOfferStatus.REJECTED))) {
            throw conflict("offer_rejected");
        }

        restrictionService.requireDriverAvailable(driver);
        CargoOffer offer = new CargoOffer();
        offer.setCargoRequest(cargo);
        offer.setVehicle(vehicle);
        offer.setVehicleSnapshot(VehicleSnapshot.from(vehicle));
        request.requireValidPrices();
        offer.setPrice(money(request.price()));
        offer.setComment(trimToNull(request.comment()));
        offer.setStatus(CargoOfferStatus.PENDING);
        CargoOffer saved = cargoOfferRepository.saveAndFlush(offer);
        notificationService.cargoOfferReceived(saved);
        return response(saved);
    }

    @Override
    @Transactional
    public PageResponse<CargoOfferResponse> findByCargoRequest(UUID cargoRequestId, int page, int size) {
        User user = userService.getCurrentUser();
        CargoRequest cargo = cargoRequests.findEntity(cargoRequestId);
        if (!isAuthor(cargo, user)) {
            throw forbidden();
        }
        Page<CargoOffer> result = cargoOfferRepository.findByCargoRequest_Id(cargoRequestId, pageRequest(page, size));
        var states = reviewService.offerStates(result.getContent(), user);
        return toPage(result, offer -> OfferMapper.toResponse(offer, states.get(offer.getId())));
    }

    @Override
    @Transactional
    public PageResponse<CargoOfferResponse> findMine(MyScope scope, int page, int size) {
        User user = userService.getCurrentUser();
        Pageable pageable = pageRequest(page, size);
        Page<CargoOffer> result;
        if (scope == null) {
            result = cargoOfferRepository.findByVehicle_Owner_Id(user.getId(), pageable);
        } else if (scope == MyScope.ACTIVE) {
            result = cargoOfferRepository.findActiveByOwner(user.getId(), CargoOfferStatus.PENDING,
                    CargoOfferStatus.ACCEPTED, CargoRequestStatus.DRIVER_SELECTED, pageable);
        } else {
            result = cargoOfferRepository.findHistoryByOwner(user.getId(), CargoOfferStatus.PENDING,
                    CargoOfferStatus.ACCEPTED, CargoRequestStatus.DRIVER_SELECTED, pageable);
        }
        var states = reviewService.offerStates(result.getContent(), user);
        return toPage(result, offer -> OfferMapper.toResponse(offer, states.get(offer.getId())));
    }

    @Override
    @Transactional
    public CargoOfferResponse findById(UUID id) {
        User user = userService.getCurrentUser();
        CargoOffer offer = loadForChange(id, user);
        if (!isParticipant(offer, user)) {
            throw notFound();
        }
        markNotSelectedIfExpired(offer);
        cargoOfferRepository.flush();
        return response(offer);
    }

    @Override
    @Transactional(noRollbackFor = ApiException.class)
    public CargoOfferResponse accept(UUID id) {
        User user = userService.getCurrentUser();
        CargoOffer offer = loadForChange(id, user);
        CargoRequest cargo = offer.getCargoRequest();
        if (!isAuthor(cargo, user)) {
            throw forbidden();
        }
        if (offer.getStatus() == CargoOfferStatus.ACCEPTED) {
            return response(offer);
        }
        restrictionService.requireCanAct(user);
        if (cargo.getStatus() == CargoRequestStatus.DRIVER_SELECTED) {
            throw conflict("driver_already_selected");
        }
        markNotSelectedIfExpired(offer);
        cargoOfferRepository.flush();
        if (!acceptsOffers(cargo)) {
            throw conflict("publication_closed");
        }
        if (offer.getStatus() != CargoOfferStatus.PENDING) {
            throw conflict("invalid_state");
        }
        restrictionService.requireAvailable(offer.getVehicle().getOwner());
        Vehicle currentVehicle = vehicles.findUsableByOwnerIdForUpdate(offer.getVehicle().getOwner().getId());
        if (!Objects.equals(currentVehicle.getType(), cargo.getVehicleType())) {
            throw conflict("vehicle_type_mismatch");
        }
        if (cargo.getRequestType() == CargoRequestKind.ANIMALS && !currentVehicle.isSupportsAnimalTransport()) {
            throw conflict("vehicle_not_suitable_for_animals");
        }

        restrictionService.requireDriverAvailable(currentVehicle.getOwner());
        offer.setVehicleSnapshot(VehicleSnapshot.from(currentVehicle));
        offer.setStatus(CargoOfferStatus.ACCEPTED);
        cargo.setStatus(CargoRequestStatus.DRIVER_SELECTED);
        List<CargoOffer> notSelected = new ArrayList<>();
        for (CargoOffer other : cargoOfferRepository.findByCargoRequest_IdAndStatus(cargo.getId(), CargoOfferStatus.PENDING)) {
            if (!other.getId().equals(offer.getId())) {
                other.setStatus(CargoOfferStatus.NOT_SELECTED);
                notSelected.add(other);
            }
        }
        cargoOfferRepository.flush();
        notificationService.cargoOfferAccepted(offer);
        notSelected.forEach(notificationService::cargoOfferNotSelected);
        return response(offer);
    }

    @Override
    @Transactional(noRollbackFor = ApiException.class)
    public CargoOfferResponse withdraw(UUID id) {
        User user = userService.getCurrentUser();
        CargoOffer offer = loadForChange(id, user);
        if (!isOfferDriver(offer, user)) {
            throw forbidden();
        }
        if (offer.getStatus() == CargoOfferStatus.WITHDRAWN) {
            return response(offer);
        }
        markNotSelectedIfExpired(offer);
        cargoOfferRepository.flush();
        if (offer.getStatus() != CargoOfferStatus.PENDING) {
            throw conflict("invalid_state");
        }
        offer.setStatus(CargoOfferStatus.WITHDRAWN);
        return response(cargoOfferRepository.saveAndFlush(offer));
    }

    @Override
    @Transactional(noRollbackFor = ApiException.class)
    public CargoOfferResponse reject(UUID id) {
        User user = userService.getCurrentUser();
        CargoOffer offer = loadForChange(id, user);
        CargoRequest cargo = offer.getCargoRequest();
        if (!isAuthor(cargo, user)) {
            throw forbidden();
        }
        if (offer.getStatus() == CargoOfferStatus.REJECTED) {
            return response(offer);
        }
        markNotSelectedIfExpired(offer);
        cargoOfferRepository.flush();
        if (offer.getStatus() != CargoOfferStatus.PENDING) {
            throw conflict("invalid_state");
        }
        if (!acceptsOffers(cargo)) {
            throw conflict("publication_closed");
        }
        offer.setStatus(CargoOfferStatus.REJECTED);
        cargoOfferRepository.flush();
        notificationService.send(offer.getVehicle().getOwner(), user,
                kg.attractor.sapargo.models.enums.NotificationType.OFFER_REJECTED,
                "CARGO_OFFER", offer.getId(),
                "/details.html?type=cargo&id=" + cargo.getId(), null);
        return response(offer);
    }

    @Override
    @Transactional(readOnly = true)
    public TransportContactsResponse getContacts(UUID id) {
        User user = userService.getCurrentUser();
        CargoOffer offer = cargoOfferRepository.findById(id).orElseThrow(OfferMapper::notFound);
        if (!isParticipant(offer, user)) {
            throw notFound();
        }
        CargoRequest cargo = offer.getCargoRequest();
        boolean selected = offer.getStatus() == CargoOfferStatus.ACCEPTED
                && (cargo.getStatus() == CargoRequestStatus.DRIVER_SELECTED
                || cargo.getStatus() == CargoRequestStatus.COMPLETED);
        if (!selected) {
            throw conflict("contacts_unavailable");
        }
        TransportContactsResponse contacts = toContacts(cargo.getClient(), offer.getVehicle().getOwner(),
                offer.getVehicle(), offer.getVehicleSnapshot())
                .withClientPreference(cargo.getContactMethod(), cargo.getTelegramContact());
        return cargo.getRequestType() == CargoRequestKind.ANIMALS
                ? new TransportContactsResponse(contacts.client(), contacts.driver(), contacts.licensePlate(),
                        AnimalRecipientService.view(cargo, false))
                : contacts;
    }

    private CargoOfferResponse response(CargoOffer offer) {
        var state = reviewService.offerStates(List.of(offer), userService.getCurrentUser()).get(offer.getId());
        return OfferMapper.toResponse(offer, state);
    }

    private CargoOffer loadForChange(UUID id, User user) {
        UUID cargoRequestId = cargoOfferRepository.findCargoRequestIdById(id).orElseThrow(OfferMapper::notFound);
        cargoRequests.lockEntity(cargoRequestId);
        CargoOffer offer = cargoOfferRepository.findById(id).orElseThrow(OfferMapper::notFound);
        if (!isParticipant(offer, user)) {
            throw notFound();
        }
        return offer;
    }

    private void markNotSelectedIfExpired(CargoOffer offer) {
        CargoRequest cargo = offer.getCargoRequest();
        boolean expired = cargo.getStatus() == CargoRequestStatus.OPEN && !isBeforeDeparture(cargo);
        if (offer.getStatus() == CargoOfferStatus.PENDING && expired) {
            offer.setStatus(CargoOfferStatus.NOT_SELECTED);
            notificationService.send(offer.getVehicle().getOwner(), null,
                    kg.attractor.sapargo.models.enums.NotificationType.OFFER_NOT_SELECTED,
                    "CARGO_OFFER", offer.getId(),
                    "/details.html?type=cargo&id=" + cargo.getId(), "expired");
        }
    }

    private boolean acceptsOffers(CargoRequest cargo) {
        return cargo.getStatus() == CargoRequestStatus.OPEN && isBeforeDeparture(cargo) && cargo.getRemovedAt() == null;
    }

    private boolean isBeforeDeparture(CargoRequest cargo) {
        return cargo.getDepartureAt().isAfter(OffsetDateTime.now(clock));
    }

    private static boolean isAuthor(CargoRequest cargo, User user) {
        return cargo.getClient().getId().equals(user.getId());
    }

    private static boolean isOfferDriver(CargoOffer offer, User user) {
        return offer.getVehicle().getOwner().getId().equals(user.getId());
    }

    private static boolean isParticipant(CargoOffer offer, User user) {
        return isOfferDriver(offer, user) || isAuthor(offer.getCargoRequest(), user);
    }
}
