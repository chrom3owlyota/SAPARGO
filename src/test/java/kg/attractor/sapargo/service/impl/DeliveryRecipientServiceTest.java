package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.AnimalRecipientRequest;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.*;
import kg.attractor.sapargo.service.RestrictionService;
import kg.attractor.sapargo.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@ExtendWith(MockitoExtension.class)
class DeliveryRecipientServiceTest {
    @Mock CargoRequestRepository cargo;
    @Mock ParcelOrderRepository parcels;
    @Mock ParcelRequestRepository tripParcels;
    @Mock FreeTransportRequestRepository freeRequests;
    @Mock CargoOfferRepository cargoOffers;
    @Mock ParcelOfferRepository parcelOffers;
    @Mock TripRepository trips;
    @Mock FreeTransportRepository transports;
    @Mock UserService users;
    @Mock RestrictionService restrictions;
    DeliveryRecipientService service;
    User sender, driver, stranger, viewer;
    CargoRequest c; ParcelOrder p; ParcelRequest pr; FreeTransportRequest fr;
    UUID id = UUID.randomUUID();

    @BeforeEach
    void setup() {
        service = new DeliveryRecipientService(cargo,parcels,tripParcels,freeRequests,cargoOffers,parcelOffers,trips,transports,users,restrictions);
        sender=user("Sender"); driver=user("Driver"); stranger=user("Stranger"); viewer=sender;
        c=new CargoRequest(); c.setId(id); c.setClient(sender); c.setRequestType(CargoRequestKind.CARGO); c.setStatus(CargoRequestStatus.OPEN); c.setDepartureAt(OffsetDateTime.now().plusDays(3));
        p=new ParcelOrder(); p.setId(id); p.setSender(sender); p.setDeliveryDate(LocalDate.now(OfferMapper.BISHKEK).plusDays(3));
        var trip=new Trip(); trip.setId(UUID.randomUUID()); trip.setDriver(driver); trip.setStatus(TripStatus.PUBLISHED); trip.setDepartureAt(OffsetDateTime.now().plusDays(3));
        pr=new ParcelRequest(); pr.setId(id); pr.setSender(sender); pr.setTrip(trip);
        var transport=new FreeTransport(); transport.setId(UUID.randomUUID()); transport.setDriver(driver); transport.setStatus(FreeTransportStatus.OPEN); transport.setAvailableUntil(OffsetDateTime.now().plusDays(4));
        fr=new FreeTransportRequest(); fr.setId(id); fr.setClient(sender); fr.setFreeTransport(transport); fr.setDate(p.getDeliveryDate());
        lenient().when(users.getCurrentUser()).thenAnswer(call->viewer);
        lenient().when(cargo.findById(id)).thenReturn(Optional.of(c)); lenient().when(cargo.findByIdForUpdate(id)).thenReturn(Optional.of(c));
        lenient().when(parcels.findById(id)).thenReturn(Optional.of(p)); lenient().when(parcels.findByIdForUpdate(id)).thenReturn(Optional.of(p));
        lenient().when(tripParcels.findById(id)).thenReturn(Optional.of(pr)); lenient().when(tripParcels.findTripIdById(id)).thenReturn(Optional.of(trip.getId()));
        lenient().when(trips.findByIdForUpdate(trip.getId())).thenReturn(Optional.of(trip));
        lenient().when(freeRequests.findById(id)).thenReturn(Optional.of(fr)); lenient().when(freeRequests.findFreeTransportIdById(id)).thenReturn(Optional.of(transport.getId()));
        lenient().when(transports.findByIdForUpdate(transport.getId())).thenReturn(Optional.of(transport));
        lenient().when(cargoOffers.existsByCargoRequest_IdAndVehicle_Owner_IdAndStatusIn(eq(id),any(),any())).thenAnswer(call->driver.getId().equals(call.getArgument(1)));
        lenient().when(parcelOffers.existsByParcelOrder_IdAndVehicle_Owner_IdAndStatusIn(eq(id),any(),any())).thenAnswer(call->driver.getId().equals(call.getArgument(1)));
    }

    @ParameterizedTest @ValueSource(strings={"cargo-requests","parcel-orders","parcel-requests","free-transport-requests"})
    void onlySenderAndConfirmedDriverCanReadAndOnlyUnconfirmedSenderCanEdit(String kind) {
        service.update(kind,id,other());
        assertEquals("Лейла", service.get(kind,id).name()); assertTrue(service.get(kind,id).editable());
        viewer=driver; assertEquals("not_found",assertThrows(ApiException.class,()->service.get(kind,id)).getCode());
        confirm();
        assertEquals("+996755123456",service.get(kind,id).phone()); assertFalse(service.get(kind,id).editable());
        assertThrows(ApiException.class,()->service.update(kind,id,other()));
        viewer=stranger; assertEquals("not_found",assertThrows(ApiException.class,()->service.get(kind,id)).getCode());
        viewer=sender; assertEquals("recipient_edit_closed",assertThrows(ApiException.class,()->service.update(kind,id,other())).getCode());
    }

    @ParameterizedTest @ValueSource(strings={"cargo-requests","parcel-orders","parcel-requests","free-transport-requests"})
    void legacyUnspecifiedReceiverAndValidationRemainSafe(String kind) {
        assertNull(service.get(kind,id).type()); assertNull(service.get(kind,id).phone());
        var invalid = new AnimalRecipientRequest(AnimalRecipientType.OTHER," ","123","KG",null);
        assertEquals("required",assertThrows(ApiException.class,()->service.update(kind,id,invalid)).getFieldErrors().get("recipient.name"));
        var invalidPhone = new AnimalRecipientRequest(AnimalRecipientType.OTHER,"Лейла","123","KG",null);
        assertTrue(assertThrows(ApiException.class,()->service.update(kind,id,invalidPhone)).getFieldErrors().containsKey("recipient.phone"));
        service.update(kind,id,new AnimalRecipientRequest(AnimalRecipientType.SENDER,null,null,null,null));
        String phone=sender.getPhone(); sender.setPhone("+996700555666");
        assertEquals(phone,service.get(kind,id).phone(),"Sender contacts are snapshots");
    }

    // Allowed characters are covered by AccountRulesTest; here only the recipient codes and limits.
    @Test
    void usesSharedNameRuleWithRecipientCodes() {
        assertEquals("Айгүл Асанова", DeliveryRecipients.create(sender, named(" Айгүл Асанова ")).getName());
        assertEquals("invalid", recipientNameError("Айгүл2"));
        assertEquals("invalid", recipientNameError("Анна--Мария"));
        assertEquals("required", recipientNameError(""));
        assertEquals("required", recipientNameError(" \u00a0 "));
        assertEquals("А".repeat(100), DeliveryRecipients.create(sender, named("А".repeat(100))).getName());
        assertEquals("too_long", recipientNameError("А".repeat(101)));
    }

    private AnimalRecipientRequest named(String name) {
        return new AnimalRecipientRequest(AnimalRecipientType.OTHER, name, "755123456", "KG", null);
    }

    private String recipientNameError(String name) {
        return assertThrows(ApiException.class, () -> DeliveryRecipients.create(sender, named(name)))
                .getFieldErrors().get("recipient.name");
    }

    private void confirm() { c.setStatus(CargoRequestStatus.DRIVER_SELECTED);p.setStatus(ParcelOrderStatus.DRIVER_SELECTED);pr.setStatus(ParcelRequestStatus.CONFIRMED);fr.setStatus(FreeTransportRequestStatus.ACCEPTED); }
    private AnimalRecipientRequest other() { return new AnimalRecipientRequest(AnimalRecipientType.OTHER," Лейла ","+996755123456","KG"," Gate 3 "); }
    private User user(String name) { var value=new User();value.setId(UUID.randomUUID());value.setName(name);value.setPhone("+996700123456");return value; }
}
