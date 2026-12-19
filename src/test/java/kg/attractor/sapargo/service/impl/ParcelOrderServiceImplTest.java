package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.LocationRequest;
import kg.attractor.sapargo.dto.ItemSize;
import kg.attractor.sapargo.dto.ParcelOrderCreateRequest;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.ParcelOrder;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.ParcelOrderStatus;
import kg.attractor.sapargo.repository.ParcelOrderRepository;
import kg.attractor.sapargo.service.CatalogService;
import kg.attractor.sapargo.service.RestrictionService;
import kg.attractor.sapargo.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ParcelOrderServiceImplTest {
    @Mock ParcelOrderRepository orders;
    @Mock UserService users;
    @Mock RestrictionService restrictions;
    @Mock CatalogService catalog;
    private ParcelOrderServiceImpl service;
    private User sender;

    @BeforeEach
    void setup() {
        service = new ParcelOrderServiceImpl(orders, users, restrictions, catalog);
        lenient().when(catalog.requireActive(any(), any(), any())).thenAnswer(call -> call.getArgument(1));
        sender = new User();
        sender.setId(UUID.randomUUID());
        sender.setName("Sender");
        sender.setPhone("+996700123456");
    }

    @Test
    void createUsesSessionOwnerAndNormalizesFields() {
        when(users.getCurrentUser()).thenReturn(sender);
        when(orders.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        var result = service.create(request(today()));
        assertEquals(sender.getId(), result.sender().id());
        assertEquals("Одежда", result.description());
        assertEquals("Бишкек", result.from().label());
        assertNull(result.dimensions());
        assertEquals(new BigDecimal("3.000"), result.weightKg());
        assertEquals(new BigDecimal("1.00"), result.budget());
        assertTrue(result.active());
        verify(orders).saveAndFlush(argThat(order -> order.getSender() == sender
                && order.getStatus() == ParcelOrderStatus.OPEN));
    }

    @Test
    void rejectsMissingPhoneAndYesterdayBeforeSaving() {
        when(users.getCurrentUser()).thenReturn(sender);
        sender.setPhone(" ");
        assertEquals("phone_required", assertThrows(ApiException.class,
                () -> service.create(request(today()))).getCode());
        sender.setPhone("+996700123456");
        var error = assertThrows(ApiException.class, () -> service.create(request(today().minusDays(1))));
        assertEquals("invalid", error.getFieldErrors().get("date"));
        verifyNoInteractions(orders);
    }

    @Test
    void preservesLegacyDimensionsUnlessExplicitlyChangedAndSupportsClearingOptionalSize() {
        when(users.getCurrentUser()).thenReturn(sender);
        when(orders.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        var saved = order(today().plusDays(1));
        saved.setDimensions("Нестандартная коробка, около полуметра");
        when(orders.findByIdForUpdate(saved.getId())).thenReturn(Optional.of(saved));
        var base=request(saved.getDeliveryDate());
        var unchanged = new ParcelOrderCreateRequest(base.from(),base.to(),base.category(),base.description(),base.weightKg(),"",
                base.date(),base.budget(),null,null,null,null,new ItemSize(null,null,null),false,null,false);
        service.update(saved.getId(),unchanged);
        assertEquals("Нестандартная коробка, около полуметра",saved.getDimensions());
        var changed = new ParcelOrderCreateRequest(base.from(),base.to(),base.category(),base.description(),base.weightKg(),null,
                base.date(),base.budget(),null,null,null,null,new ItemSize(new BigDecimal("40.5"),new BigDecimal("30"),new BigDecimal("20")),true,null,false);
        assertEquals(new BigDecimal("40.50"),service.update(saved.getId(),changed).size().lengthCm());
        assertEquals("40.5 × 30 × 20 см",saved.getDimensions());
        var clear = new ParcelOrderCreateRequest(base.from(),base.to(),base.category(),base.description(),base.weightKg(),null,
                base.date(),base.budget(),null,null,null,null,null,true,null,false);
        assertNull(service.update(saved.getId(),clear).size());assertNull(saved.getDimensions());
    }

    @Test
    void optionalTimeIsSavedReturnedAndCanBeClearedOnUpdate() {
        when(users.getCurrentUser()).thenReturn(sender);
        when(orders.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        var base = request(today().plusDays(1));
        var timed = new ParcelOrderCreateRequest(base.from(), base.to(), base.category(), base.description(),
                base.weightKg(), base.dimensions(), base.date(), base.budget(), null, null, null, LocalTime.of(12, 30));
        assertEquals(LocalTime.of(12, 30), service.create(timed).time());
        verify(orders).saveAndFlush(argThat(value -> LocalTime.of(12, 30).equals(value.getDeliveryTime())));

        ParcelOrder saved = order(base.date());
        saved.setDeliveryTime(timed.time());
        when(orders.findByIdForUpdate(saved.getId())).thenReturn(Optional.of(saved));
        assertNull(service.update(saved.getId(), base).time());
        assertNull(saved.getDeliveryTime());
    }

    @Test
    void rejectsElapsedTimeTodayButKeepsDateOnlyCompatibility() {
        when(users.getCurrentUser()).thenReturn(sender);
        var base = request(today());
        var elapsed = new ParcelOrderCreateRequest(base.from(), base.to(), base.category(), base.description(),
                base.weightKg(), base.dimensions(), base.date(), base.budget(), null, null, null, LocalTime.MIDNIGHT);
        var error = assertThrows(ApiException.class, () -> service.create(elapsed));
        assertEquals("must_be_future", error.getFieldErrors().get("time"));
        verifyNoInteractions(orders);
    }

    @Test
    void strangerCannotCancelEvenWhenAlreadyCancelled() {
        ParcelOrder order = order(today());
        order.setStatus(ParcelOrderStatus.CANCELLED);
        when(orders.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        User stranger = new User();
        stranger.setId(UUID.randomUUID());
        when(users.getCurrentUser()).thenReturn(stranger);
        assertEquals("forbidden", assertThrows(ApiException.class, () -> service.cancel(order.getId())).getCode());
        verify(orders, never()).flush();
    }

    @Test
    void ownerCancelsTodayAndRepeatedCancelDoesNotFlush() {
        ParcelOrder order = order(today());
        when(orders.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(users.getCurrentUser()).thenReturn(sender);
        var result = service.cancel(order.getId());
        assertFalse(result.active());
        assertEquals(ParcelOrderStatus.CANCELLED, result.status());
        assertEquals(result.updatedAt(), service.cancel(order.getId()).updatedAt());
        verify(orders, times(1)).flush();
    }

    @Test
    void expiredOpenIsReadOnlyButCancelledCanBeReadAgain() {
        ParcelOrder order = order(today().minusDays(1));
        when(orders.findById(order.getId())).thenReturn(Optional.of(order));
        when(orders.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(users.getCurrentUser()).thenReturn(sender);
        assertFalse(service.findById(order.getId()).active());
        assertEquals("publication_closed", assertThrows(ApiException.class, () -> service.cancel(order.getId())).getCode());
        order.setStatus(ParcelOrderStatus.CANCELLED);
        assertEquals(ParcelOrderStatus.CANCELLED, service.cancel(order.getId()).status());
        verify(orders, never()).flush();
    }

    @Test
    void searchUsesBishkekTodayAndStableDateSorting() {
        when(orders.search(eq(ParcelOrderStatus.OPEN), eq(today()), eq("kg:bishkek"), isNull(), isNull(), isNull(), isNull(), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));
        service.search(" kg:bishkek ", " ", null, 0, 20);
        verify(orders).search(eq(ParcelOrderStatus.OPEN), eq(today()), eq("kg:bishkek"), isNull(), isNull(), isNull(), isNull(),
                argThat(page -> page.getSort().getOrderFor("deliveryDate").isAscending()
                        && page.getSort().getOrderFor("id").isAscending()));
    }

    @Test
    void invalidFiltersAreRejectedBeforeSearch() {
        for (int size : List.of(0, 51)) {
            assertThrows(ApiException.class, () -> service.search(null, null, null, 0, size));
        }
        assertThrows(ApiException.class, () -> service.search(null, null, null, -1, 20));
        assertThrows(ApiException.class, () -> service.search("x".repeat(101), null, null, 0, 20));
        verifyNoInteractions(orders);
    }

    private ParcelOrder order(LocalDate date) {
        ParcelOrder order = new ParcelOrder();
        order.setId(UUID.randomUUID());
        order.setSender(sender);
        Location location = new Location();
        location.setLabel("Бишкек");
        location.setLatitude(new BigDecimal("42.8746"));
        location.setLongitude(new BigDecimal("74.5698"));
        location.setLocalityKey("kg:bishkek");
        location.setLocalityName("Бишкек");
        order.setFrom(location);
        order.setTo(location);
        order.setCategory("CLOTHES");
        order.setDescription("Одежда");
        order.setWeightKg(new BigDecimal("3.000"));
        order.setBudget(BigDecimal.ZERO);
        order.setDeliveryDate(date);
        order.setCreatedAt(OffsetDateTime.now(OfferMapper.BISHKEK));
        order.setUpdatedAt(order.getCreatedAt());
        return order;
    }

    private ParcelOrderCreateRequest request(LocalDate date) {
        var location = new LocationRequest(" Бишкек ", BigDecimal.ZERO, BigDecimal.ZERO,
                " kg:bishkek ", " Бишкек ");
        var destination = new LocationRequest(" Токмок ", BigDecimal.ONE, BigDecimal.ONE,
                " kg:tokmok ", " Токмок ");
        return new ParcelOrderCreateRequest(location, destination, "CLOTHES",
                " Одежда ", new BigDecimal("3"), " ", date, BigDecimal.ONE);
    }

    private static LocalDate today() {
        return LocalDate.now(OfferMapper.BISHKEK);
    }
}
