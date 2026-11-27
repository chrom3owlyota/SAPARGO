package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.AnimalRecipientRequest;
import kg.attractor.sapargo.dto.AnimalRecipientResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.AnimalRecipientType;
import kg.attractor.sapargo.models.enums.CargoOfferStatus;
import kg.attractor.sapargo.models.enums.CargoRequestKind;
import kg.attractor.sapargo.models.enums.CargoRequestStatus;
import kg.attractor.sapargo.repository.CargoOfferRepository;
import kg.attractor.sapargo.repository.CargoRequestRepository;
import kg.attractor.sapargo.service.RestrictionService;
import kg.attractor.sapargo.service.UserService;
import kg.attractor.sapargo.validation.PhoneNumbers;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class AnimalRecipientService {
    private final CargoRequestRepository requests;
    private final CargoOfferRepository offers;
    private final UserService users;
    private final RestrictionService restrictions;

    public AnimalRecipientService(CargoRequestRepository requests, CargoOfferRepository offers,
                                  UserService users, RestrictionService restrictions) {
        this.requests = requests;
        this.offers = offers;
        this.users = users;
        this.restrictions = restrictions;
    }

    @Transactional(readOnly = true)
    public AnimalRecipientResponse get(UUID id) {
        User viewer = users.getCurrentUser();
        CargoRequest request = animal(requests.findById(id).orElseThrow(OfferMapper::notFound));
        boolean owner = request.getClient().getId().equals(viewer.getId());
        if (!owner && !selectedDriver(request, viewer)) throw OfferMapper.notFound();
        return view(request, owner && editable(request));
    }

    @Transactional
    public AnimalRecipientResponse update(UUID id, AnimalRecipientRequest recipient) {
        User owner = users.getCurrentUser();
        // Acceptance locks this same parent row, so editing and driver selection are serialized.
        CargoRequest request = animal(requests.findByIdForUpdate(id).orElseThrow(OfferMapper::notFound));
        if (!request.getClient().getId().equals(owner.getId())) throw OfferMapper.notFound();
        restrictions.requireCanAct(owner);
        if (!editable(request)) throw OfferMapper.conflict("recipient_edit_closed");
        if (recipient == null) throw invalid("recipient", "required");
        apply(request, recipient);
        requests.flush();
        return view(request, true);
    }

    /** Old API clients may omit the new field; newly created requests then use the sender. */
    public static void initialize(CargoRequest request, AnimalRecipientRequest recipient) {
        apply(request, recipient == null
                ? new AnimalRecipientRequest(AnimalRecipientType.SENDER, null, null, null, null)
                : recipient);
    }

    public static AnimalRecipientResponse view(CargoRequest request, boolean editable) {
        return new AnimalRecipientResponse(request.getRecipientType(), request.getRecipientName(),
                request.getRecipientPhone(), request.getHandoverComment(), editable);
    }

    public static void apply(CargoRequest request, AnimalRecipientRequest recipient) {
        var value = DeliveryRecipients.create(request.getClient(), recipient);
        request.setRecipientType(value.getType());
        request.setRecipientName(value.getName());
        request.setRecipientPhone(value.getPhone());
        request.setHandoverComment(value.getHandoverComment());
    }

    private boolean selectedDriver(CargoRequest request, User viewer) {
        return (request.getStatus() == CargoRequestStatus.DRIVER_SELECTED
                || request.getStatus() == CargoRequestStatus.COMPLETED)
                && offers.existsByCargoRequest_IdAndVehicle_Owner_IdAndStatusIn(
                        request.getId(), viewer.getId(), java.util.List.of(CargoOfferStatus.ACCEPTED));
    }

    static boolean editable(CargoRequest request) {
        return request.getStatus() == CargoRequestStatus.OPEN && request.getRemovedAt() == null
                && request.getDepartureAt().isAfter(OffsetDateTime.now());
    }

    private static CargoRequest animal(CargoRequest request) {
        if (request.getRequestType() != CargoRequestKind.ANIMALS) throw OfferMapper.notFound();
        return request;
    }

    private static ApiException invalid(String field, String error) {
        return new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of(field, error));
    }
}
