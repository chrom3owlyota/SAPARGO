package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.validation.TelegramContacts;
import kg.attractor.sapargo.dto.CargoRequestCreateRequest;
import kg.attractor.sapargo.dto.AnimalRequestCreateRequest;
import kg.attractor.sapargo.dto.LocationRequest;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.models.enums.CargoRequestKind;
import kg.attractor.sapargo.models.enums.ContactMethod;
import kg.attractor.sapargo.models.enums.CatalogKind;
import kg.attractor.sapargo.models.enums.CatalogUsage;
import kg.attractor.sapargo.repository.CargoRequestRepository;
import kg.attractor.sapargo.service.CargoRequestService;
import kg.attractor.sapargo.service.CatalogService;
import kg.attractor.sapargo.service.RestrictionService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
public class CargoRequestServiceImpl implements CargoRequestService {

    private final CargoRequestRepository cargoRequestRepository;
    private final UserService userService;
    private final RestrictionService restrictionService;
    private final CatalogService catalogService;

    public CargoRequestServiceImpl(
            CargoRequestRepository cargoRequestRepository,
            UserService userService,
            RestrictionService restrictionService,
            CatalogService catalogService
    ) {
        this.cargoRequestRepository = cargoRequestRepository;
        this.userService = userService;
        this.restrictionService = restrictionService;
        this.catalogService = catalogService;
    }

    @Override
    @Transactional(readOnly = true)
    public CargoRequest findEntity(java.util.UUID id) {
        return cargoRequestRepository.findById(id).orElseThrow(OfferMapper::notFound);
    }

    @Override
    @Transactional
    public CargoRequest lockEntity(java.util.UUID id) {
        return cargoRequestRepository.findByIdForUpdate(id).orElseThrow(OfferMapper::notFound);
    }

    @Override
    @Transactional
    public CargoRequest create(CargoRequestCreateRequest request) {
        User client = userService.getCurrentUser();
        restrictionService.requireCanAct(client);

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
        CargoRequest cargoRequest = new CargoRequest();
        cargoRequest.setClient(client);
        fill(cargoRequest, request);

        cargoRequest.setRequestType(CargoRequestKind.CARGO);
        AnimalRecipientService.initialize(cargoRequest, request.recipient());
        return cargoRequestRepository.save(cargoRequest);
    }

    @Override
    @Transactional
    public CargoRequest createAnimals(AnimalRequestCreateRequest request) {
        User client = userService.getCurrentUser();
        restrictionService.requireCanAct(client);
        boolean isClient = client.getRoles().stream()
                .anyMatch(role -> role.getRoleName() == RoleName.CLIENT);
        if (!isClient) {
            throw new ApiException(HttpStatus.FORBIDDEN, "forbidden");
        }
        if (client.getPhone() == null || client.getPhone().isBlank()) {
            throw new ApiException(HttpStatus.CONFLICT, "phone_required");
        }
        PublicationService.validateDeparture(request.departureAt());
        CargoRequest animalRequest = new CargoRequest();
        animalRequest.setClient(client);
        animalRequest.setRequestType(CargoRequestKind.ANIMALS);
        fill(animalRequest, request);
        AnimalRecipientService.initialize(animalRequest, request.recipient());
        return cargoRequestRepository.save(animalRequest);
    }

    @Override
    @Transactional
    public void updateAnimalCount(java.util.UUID id, int count) {
        CargoRequest request = lockEntity(id);
        User owner = userService.getCurrentUser();
        if (request.getRequestType() != CargoRequestKind.ANIMALS || !request.getClient().getId().equals(owner.getId()))
            throw OfferMapper.notFound();
        restrictionService.requireCanAct(owner);
        if (!AnimalRecipientService.editable(request)) throw OfferMapper.conflict("publication_closed");
        request.setAnimalCount(count);
    }

    @Override
    @Transactional(readOnly = true)
    public String getTelegramContact(java.util.UUID id, CargoRequestKind kind) {
        CargoRequest request = findEntity(id);
        User owner = userService.getCurrentUser();
        if (request.getRequestType() != kind || !request.getClient().getId().equals(owner.getId())
                || request.getContactMethod() != ContactMethod.TELEGRAM) {
            throw OfferMapper.notFound();
        }
        return request.getTelegramContact();
    }

    @Override
    @Transactional
    public CargoRequest update(CargoRequest cargoRequest, CargoRequestCreateRequest request) {
        restrictionService.requireCanAct(cargoRequest.getClient());
        PublicationService.validateDeparture(request.departureAt());
        fill(cargoRequest, request);
        return cargoRequestRepository.saveAndFlush(cargoRequest);
    }

    @Override
    @Transactional
    public CargoRequest updateAnimals(CargoRequest animalRequest, AnimalRequestCreateRequest request) {
        restrictionService.requireCanAct(animalRequest.getClient());
        PublicationService.validateDeparture(request.departureAt());
        fill(animalRequest, request);
        if (request.recipient() != null) AnimalRecipientService.apply(animalRequest, request.recipient());
        return cargoRequestRepository.saveAndFlush(animalRequest);
    }

    private void fill(CargoRequest cargoRequest, CargoRequestCreateRequest request) {
        String vehicleType = catalogValue(CatalogKind.VEHICLE_TYPE, cargoRequest.getVehicleType(),
                request.vehicleType(), CatalogUsage.CARGO, "vehicleType");
        String serviceCategory = optionalCatalogValue(CatalogKind.SERVICE_CATEGORY,
                cargoRequest.getServiceCategory(), request.serviceCategory(), CatalogUsage.CARGO);
        boolean changeSize = ItemSizes.hasValues(request.size()) || Boolean.TRUE.equals(request.sizeChanged());
        var newSize = changeSize ? ItemSizes.read(request.size()) : null;
        if (changeSize) {
            Map<String, String> errors = new java.util.LinkedHashMap<>();
            if (newSize == null) {
                for (String field : java.util.List.of("lengthCm", "widthCm", "heightCm")) errors.put("size." + field, "required");
            } else {
                java.math.BigDecimal[] values = {newSize.getLengthCm(), newSize.getWidthCm(), newSize.getHeightCm()};
                String[] fields = {"lengthCm", "widthCm", "heightCm"};
                for (int i=0; i<values.length; i++)
                    if (values[i].compareTo(java.math.BigDecimal.ONE) < 0 || values[i].compareTo(new java.math.BigDecimal("3000")) > 0)
                        errors.put("size." + fields[i], "out_of_range");
            }
            if (!errors.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", errors);
        } else if (cargoRequest.getId() == null || request.lengthM() != null || request.widthM() != null || request.heightM() != null) {
            Map<String, String> sizeErrors = CargoSize.errors(request.lengthM(), request.widthM(), request.heightM(), request.dimensions());
            if (!sizeErrors.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", sizeErrors);
        }
        cargoRequest.setContactMethod(request.contactMethod());
        cargoRequest.setTelegramContact(TelegramContacts.forMethod(request.contactMethod(),
                request.telegramContact() == null ? cargoRequest.getTelegramContact() : request.telegramContact()));
        RoutePoints.requireDifferent(request.from(), request.to());
        cargoRequest.setFrom(toLocation(request.from()));
        cargoRequest.setTo(toLocation(request.to()));
        cargoRequest.setDepartureAt(request.departureAt());
        cargoRequest.setCargoType(request.cargoType().trim());
        cargoRequest.setVehicleType(vehicleType);
        cargoRequest.setServiceCategory(serviceCategory);
        cargoRequest.setWeightKg(request.weightKg().setScale(3));
        if (changeSize) {
            cargoRequest.setLengthM(newSize.getLengthCm().movePointLeft(2).setScale(4));
            cargoRequest.setWidthM(newSize.getWidthCm().movePointLeft(2).setScale(4));
            cargoRequest.setHeightM(newSize.getHeightCm().movePointLeft(2).setScale(4));
            cargoRequest.setDimensions(ItemSizes.label(newSize));
        } else if (CargoSize.given(request.lengthM(), request.widthM(), request.heightM())) {
            cargoRequest.setLengthM(CargoSize.scale(request.lengthM()));
            cargoRequest.setWidthM(CargoSize.scale(request.widthM()));
            cargoRequest.setHeightM(CargoSize.scale(request.heightM()));
            cargoRequest.setDimensions(CargoSize.label(request.lengthM(), request.widthM(), request.heightM()));
        } else if (cargoRequest.getId() == null || cargoRequest.getLengthM() == null) {
            String text = OfferMapper.trimToNull(request.dimensions());
            if (text != null || cargoRequest.getId() == null) cargoRequest.setDimensions(text);
        }
        if (request.recipient() != null) AnimalRecipientService.apply(cargoRequest, request.recipient());
        request.requireValidPrices();
        cargoRequest.setBudget(OfferMapper.optionalMoney(request.budget()));
        cargoRequest.setComment(OfferMapper.trimToNull(request.comment()));
        cargoRequest.setLoaders(request.loaders() == null ? 0 : request.loaders());
    }

    private void fill(CargoRequest animalRequest, AnimalRequestCreateRequest request) {
        String vehicleType = catalogValue(CatalogKind.VEHICLE_TYPE, animalRequest.getVehicleType(),
                request.vehicleType(), CatalogUsage.ANIMALS, "vehicleType");
        String serviceCategory = optionalCatalogValue(CatalogKind.SERVICE_CATEGORY,
                animalRequest.getServiceCategory(), request.serviceCategory(), CatalogUsage.ANIMALS);
        animalRequest.setContactMethod(request.contactMethod());
        animalRequest.setTelegramContact(TelegramContacts.forMethod(request.contactMethod(),
                request.telegramContact() == null ? animalRequest.getTelegramContact() : request.telegramContact()));
        RoutePoints.requireDifferent(request.from(), request.to());
        animalRequest.setFrom(toLocation(request.from()));
        animalRequest.setTo(toLocation(request.to()));
        animalRequest.setDepartureAt(request.departureAt());
        animalRequest.setCargoType(null);
        animalRequest.setAnimalType(catalogService.requireActive(CatalogKind.ANIMAL_TYPE, request.animalType(), "animalType"));
        animalRequest.setAnimalCount(request.animalCount().intValueExact());
        animalRequest.setVehicleType(vehicleType);
        animalRequest.setServiceCategory(serviceCategory);
        animalRequest.setWeightKg(null);
        animalRequest.setDimensions(null);
        request.requireValidPrices();
        animalRequest.setBudget(OfferMapper.optionalMoney(request.budget()));
        animalRequest.setComment(OfferMapper.trimToNull(request.comment()));
        animalRequest.setLoaders(0);
    }

    private String catalogValue(CatalogKind kind, String current, String requested, String usage, String field) {
        String value = requested == null ? null : requested.trim();
        if (value != null && value.equals(current)) return value;
        return catalogService.requireApplicable(kind, value, usage, field);
    }

    private String optionalCatalogValue(CatalogKind kind, String current, String requested, String usage) {
        if (requested == null || requested.isBlank()) return null;
        return catalogValue(kind, current, requested, usage, "serviceCategory");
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
