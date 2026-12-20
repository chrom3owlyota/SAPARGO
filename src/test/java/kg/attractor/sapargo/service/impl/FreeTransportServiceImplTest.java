package kg.attractor.sapargo.service.impl;

import jakarta.persistence.EntityManager;
import kg.attractor.sapargo.dto.FreeTransportCreateRequest;
import kg.attractor.sapargo.dto.LocationRequest;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.FreeTransport;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.FreeTransportRepository;
import kg.attractor.sapargo.repository.FreeTransportRequestRepository;
import kg.attractor.sapargo.service.VehicleService;
import kg.attractor.sapargo.service.RestrictionService;
import kg.attractor.sapargo.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FreeTransportServiceImplTest {
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2030-01-03T12:00:00+06:00");
    @Mock FreeTransportRepository transports;
    @Mock VehicleService vehicles;
    @Mock UserService users;
    @Mock FreeTransportRequestRepository requests;
    @Mock RestrictionService restrictions;
    @Mock EntityManager entityManager;
    private FreeTransportServiceImpl service;
    private User driver;
    private Vehicle vehicle;

    @BeforeEach
    void setup() {
        service = new FreeTransportServiceImpl(transports, vehicles, users, requests, restrictions,
                Clock.fixed(NOW.toInstant(), ZoneOffset.UTC), null);
        ReflectionTestUtils.setField(service, "entityManager", entityManager);
        driver = new User();
        driver.setId(UUID.randomUUID());
        driver.setName("Driver");
        driver.setPhone("+996700123456");
        vehicle = new Vehicle();
        vehicle.setId(UUID.randomUUID());
        vehicle.setOwner(driver);
        vehicle.setType("PORTER");
        vehicle.setLicensePlate("PRIVATE");
    }

    @Test
    void createsRouteFromSessionAndNormalizesTextAndPrice() {
        authenticatedDriver();
        when(transports.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        var result = service.create(request(FreeTransportMode.ROUTE, point(), destination(), null,
                NOW.minusHours(1), NOW.plusHours(1), FreeTransportPriceUnit.PER_HOUR, new BigDecimal("100")));
        assertEquals(driver.getId(), result.driver().id());
        assertEquals(vehicle.getId(), result.vehicle().id());
        assertEquals("PORTER", result.vehicle().type());
        assertEquals("Бишкек", result.from().label());
        assertEquals("kg:bishkek", result.from().localityKey());
        assertNull(result.area());
        assertNull(result.conditions());
        assertEquals(new BigDecimal("100.00"), result.price());
        assertTrue(result.active());
        assertEquals(FreeTransportStatus.OPEN, result.status());
    }

    @Test
    void petsPolicyIsSavedAndLegacyUpdatesDoNotResetIt() {
        authenticatedDriver();
        when(transports.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        var base = valid();
        var pets = new FreeTransportCreateRequest(base.mode(),base.from(),base.to(),base.area(),base.availableFrom(),
                base.availableUntil(),base.conditions(),base.priceUnit(),base.price(),null,null,true);
        assertTrue(service.create(pets).allowsPets());
        var existing=transport(); existing.setAllowsPets(true);
        when(transports.findByIdForUpdate(existing.getId())).thenReturn(Optional.of(existing));
        assertTrue(service.update(existing.getId(),base).allowsPets());
        var noPets = new FreeTransportCreateRequest(base.mode(),base.from(),base.to(),base.area(),base.availableFrom(),
                base.availableUntil(),base.conditions(),base.priceUnit(),base.price(),null,null,false);
        assertFalse(service.update(existing.getId(),noPets).allowsPets());
    }

    @Test
    void negotiableAreaHasNoRouteOrPrice() {
        authenticatedDriver();
        when(transports.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        var result = service.create(request(FreeTransportMode.AREA, null, null, point(),
                NOW.plusDays(1), NOW.plusDays(2), FreeTransportPriceUnit.NEGOTIABLE, null));
        assertNull(result.from());
        assertNull(result.to());
        assertNull(result.price());
        assertNotNull(result.area());
        assertTrue(result.active());
    }

    @Test
    void lastAllowedDayIsAccepted() {
        authenticatedDriver();
        when(transports.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        var result = service.create(request(FreeTransportMode.AREA, null, null, point(),
                NOW.plusDays(1), NOW.plusMonths(6), FreeTransportPriceUnit.NEGOTIABLE, null));
        assertEquals(NOW.plusMonths(6).toInstant(), result.availableUntil().toInstant());
    }

    @Test
    void searchRejectsDateLaterThanSixMonths() {
        ApiException error = assertThrows(ApiException.class, () -> service.search(null, null, null, null,
                NOW.toLocalDate().plusMonths(6).plusDays(1), null, 0, 20));
        assertEquals("date_too_far", error.getFieldErrors().get("date"));
        verifyNoInteractions(transports);
    }

    @ParameterizedTest
    @EnumSource(value = FreeTransportPriceUnit.class, names = {"PER_TRIP", "PER_HOUR"})
    void fixedUnitsAcceptMinimumAndMaximumPrice(FreeTransportPriceUnit unit) {
        authenticatedDriver();
        when(transports.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        for (String price : new String[]{"1.00", "300000.00"}) {
            var result = service.create(request(FreeTransportMode.AREA, null, null, point(),
                    NOW, NOW.plusHours(1), unit, new BigDecimal(price)));
            assertEquals(new BigDecimal(price), result.price());
        }
    }

    @ParameterizedTest
    @MethodSource("invalidRequests")
    void rejectsConditionalFieldsWithoutSaving(FreeTransportCreateRequest request, String field, String code) {
        authenticatedDriver();
        ApiException error = assertThrows(ApiException.class, () -> service.create(request));
        assertEquals(400, error.getStatus().value());
        assertEquals("validation_failed", error.getCode());
        assertEquals(code, error.getFieldErrors().get(field));
        verifyNoInteractions(transports);
    }

    static Stream<Arguments> invalidRequests() {
        return Stream.of(
                invalid(FreeTransportMode.ROUTE, null, point(), null, NOW, NOW.plusHours(1), FreeTransportPriceUnit.PER_TRIP, BigDecimal.ONE, "from", "required"),
                invalid(FreeTransportMode.ROUTE, point(), null, null, NOW, NOW.plusHours(1), FreeTransportPriceUnit.PER_TRIP, BigDecimal.ONE, "to", "required"),
                invalid(FreeTransportMode.ROUTE, point(), destination(), point(), NOW, NOW.plusHours(1), FreeTransportPriceUnit.PER_TRIP, BigDecimal.ONE, "area", "invalid"),
                invalid(FreeTransportMode.AREA, null, null, null, NOW, NOW.plusHours(1), FreeTransportPriceUnit.PER_TRIP, BigDecimal.ONE, "area", "required"),
                invalid(FreeTransportMode.AREA, point(), null, point(), NOW, NOW.plusHours(1), FreeTransportPriceUnit.PER_TRIP, BigDecimal.ONE, "from", "invalid"),
                invalid(FreeTransportMode.AREA, null, point(), point(), NOW, NOW.plusHours(1), FreeTransportPriceUnit.PER_TRIP, BigDecimal.ONE, "to", "invalid"),
                invalid(FreeTransportMode.AREA, null, null, point(), NOW, NOW, FreeTransportPriceUnit.PER_TRIP, BigDecimal.ONE, "availableUntil", "invalid"),
                invalid(FreeTransportMode.AREA, null, null, point(), NOW.minusHours(1), NOW, FreeTransportPriceUnit.PER_TRIP, BigDecimal.ONE, "availableUntil", "must_be_future"),
                invalid(FreeTransportMode.AREA, null, null, point(), NOW.withOffsetSameInstant(ZoneOffset.UTC), NOW.plusHours(1), FreeTransportPriceUnit.PER_TRIP, BigDecimal.ONE, "availableFrom", "invalid"),
                invalid(FreeTransportMode.AREA, null, null, point(), NOW, NOW.plusHours(1).withOffsetSameInstant(ZoneOffset.UTC), FreeTransportPriceUnit.PER_TRIP, BigDecimal.ONE, "availableUntil", "invalid"),
                invalid(FreeTransportMode.AREA, null, null, point(), NOW, NOW.plusHours(1), FreeTransportPriceUnit.PER_TRIP, null, "price", "required"),
                invalid(FreeTransportMode.AREA, null, null, point(), NOW, NOW.plusHours(1), FreeTransportPriceUnit.PER_TRIP, new BigDecimal("-0.01"), "price", "out_of_range"),
                invalid(FreeTransportMode.AREA, null, null, point(), NOW, NOW.plusHours(1), FreeTransportPriceUnit.PER_TRIP, new BigDecimal("10000000000"), "price", "out_of_range"),
                invalid(FreeTransportMode.AREA, null, null, point(), NOW, NOW.plusHours(1), FreeTransportPriceUnit.PER_TRIP, new BigDecimal("0.001"), "price", "invalid_precision"),
                invalid(FreeTransportMode.AREA, null, null, point(), NOW, NOW.plusHours(1), FreeTransportPriceUnit.NEGOTIABLE, BigDecimal.ZERO, "price", "invalid"),
                invalid(FreeTransportMode.AREA, null, null, point(), NOW, NOW.plusMonths(6).plusDays(1), FreeTransportPriceUnit.NEGOTIABLE, null, "availableUntil", "date_too_far"),
                invalid(FreeTransportMode.AREA, null, null, point(), NOW.plusMonths(6).plusDays(1), NOW.plusMonths(6).plusDays(2), FreeTransportPriceUnit.NEGOTIABLE, null, "availableFrom", "date_too_far")
        );
    }

    private static Arguments invalid(FreeTransportMode mode, LocationRequest from, LocationRequest to,
                                     LocationRequest area, OffsetDateTime start, OffsetDateTime end, FreeTransportPriceUnit unit,
                                     BigDecimal price, String field, String code) {
        return Arguments.of(request(mode, from, to, area, start, end, unit, price), field, code);
    }

    @Test
    void missingVehicleAndPhoneAreSeparateConflicts() {
        when(users.getCurrentUser()).thenReturn(driver);
        when(vehicles.findUsableByOwnerIdForUpdate(driver.getId())).thenThrow(new ApiException(org.springframework.http.HttpStatus.CONFLICT, "vehicle_required"));
        assertEquals("vehicle_required", assertThrows(ApiException.class, () -> service.create(valid())).getCode());
        doReturn(vehicle).when(vehicles).findUsableByOwnerIdForUpdate(driver.getId());
        driver.setPhone(" ");
        assertEquals("phone_required", assertThrows(ApiException.class, () -> service.create(valid())).getCode());
        verifyNoInteractions(transports);
    }

    @ParameterizedTest
    @EnumSource(FreeTransportStatus.class)
    void strangerCannotWithdrawAnyStatus(FreeTransportStatus status) {
        FreeTransport transport = transport();
        transport.setStatus(status);
        User other = new User();
        other.setId(UUID.randomUUID());
        when(users.getCurrentUser()).thenReturn(other);
        when(transports.findByIdForUpdate(transport.getId())).thenReturn(Optional.of(transport));
        assertEquals("forbidden", assertThrows(ApiException.class, () -> service.withdraw(transport.getId())).getCode());
        verify(transports, never()).flush();
    }

    @Test
    void repeatedWithdrawalAfterExpiryDoesNotFlushOrChangeTimestamp() {
        FreeTransport transport = transport();
        when(users.getCurrentUser()).thenReturn(driver);
        when(transports.findByIdForUpdate(transport.getId())).thenReturn(Optional.of(transport));
        var first = service.withdraw(transport.getId());
        transport.setAvailableUntil(NOW.minusSeconds(1));
        var repeated = service.withdraw(transport.getId());
        assertEquals(FreeTransportStatus.WITHDRAWN, repeated.status());
        assertEquals(first.updatedAt(), repeated.updatedAt());
        assertFalse(repeated.active());
        verify(transports, times(1)).flush();
    }

    @Test
    void exactEndOfPeriodIsInactiveAndCannotBeWithdrawn() {
        FreeTransport transport = transport();
        transport.setAvailableUntil(NOW);
        when(transports.findById(transport.getId())).thenReturn(Optional.of(transport));
        when(transports.findByIdForUpdate(transport.getId())).thenReturn(Optional.of(transport));
        when(users.getCurrentUser()).thenReturn(driver);
        assertFalse(service.findById(transport.getId()).active());
        assertEquals("publication_closed", assertThrows(ApiException.class, () -> service.withdraw(transport.getId())).getCode());
        transport.setAvailableUntil(NOW.plusNanos(1));
        assertTrue(service.findById(transport.getId()).active());
        verify(transports, never()).flush();
    }

    @Test
    void rejectsMixedSearchModesAndBadPaginationBeforeQuery() {
        assertThrows(ApiException.class, () -> service.search(null, "from", null, "area", null, null, 0, 20));
        assertThrows(ApiException.class, () -> service.search(FreeTransportMode.ROUTE, null, null, "area", null, null, 0, 20));
        assertThrows(ApiException.class, () -> service.search(FreeTransportMode.AREA, null, "to", null, null, null, 0, 20));
        assertThrows(ApiException.class, () -> service.search(null, null, null, "x".repeat(101), null, null, 0, 20));
        assertThrows(ApiException.class, () -> service.search(null, null, null, null, null, null, -1, 20));
        assertThrows(ApiException.class, () -> service.search(null, null, null, null, null, null, 0, 51));
        assertEquals(0, service.search(null, null, null, null, NOW.toLocalDate().minusDays(1), null, 0, 20).totalElements());
        verifyNoInteractions(transports, users, vehicles);
    }

    private void authenticatedDriver() {
        when(users.getCurrentUser()).thenReturn(driver);
        doReturn(vehicle).when(vehicles).findUsableByOwnerIdForUpdate(driver.getId());
    }

    private FreeTransport transport() {
        FreeTransport transport = new FreeTransport();
        transport.setId(UUID.randomUUID());
        transport.setDriver(driver);
        transport.setVehicle(vehicle);
        transport.setMode(FreeTransportMode.AREA);
        transport.setAvailableFrom(NOW.minusHours(1));
        transport.setAvailableUntil(NOW.plusHours(1));
        transport.setPriceUnit(FreeTransportPriceUnit.NEGOTIABLE);
        transport.setCreatedAt(NOW.minusDays(1));
        transport.setUpdatedAt(NOW.minusDays(1));
        return transport;
    }

    private static FreeTransportCreateRequest valid() {
        return request(FreeTransportMode.AREA, null, null, point(), NOW, NOW.plusHours(1), FreeTransportPriceUnit.NEGOTIABLE, null);
    }

    private static FreeTransportCreateRequest request(FreeTransportMode mode, LocationRequest from,
                                                      LocationRequest to, LocationRequest area, OffsetDateTime start, OffsetDateTime end,
                                                      FreeTransportPriceUnit unit, BigDecimal price) {
        return new FreeTransportCreateRequest(mode, from, to, area, start, end, "  ", unit, price);
    }

    private static LocationRequest destination() {
        return new LocationRequest(" Токмок ", new BigDecimal("42.84"), new BigDecimal("75.29"), " kg:tokmok ", " Токмок ");
    }

    private static LocationRequest point() {
        return new LocationRequest(" Бишкек ", new BigDecimal("42.87"), new BigDecimal("74.59"), " kg:bishkek ", " Бишкек ");
    }
}
