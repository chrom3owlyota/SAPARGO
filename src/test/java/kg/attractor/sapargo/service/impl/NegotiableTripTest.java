package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.ReviewStateResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.*;
import kg.attractor.sapargo.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NegotiableTripTest {
    @Test
    void eachReservationKeepsItsAgreedFareAndCommissionUsesItOnce() {
        User driver = user(RoleName.DRIVER);
        User passenger = user(RoleName.CLIENT);
        Trip trip = new Trip();
        trip.setId(UUID.randomUUID());
        trip.setDriver(driver);
        trip.setOfferedSeats(1);
        trip.setDepartureAt(OffsetDateTime.now().plusDays(1));
        trip.setVehicle(new Vehicle());
        trip.getVehicle().setType("CAR");
        trip.setFrom(new Location());
        trip.setTo(new Location());
        for (Location point : List.of(trip.getFrom(), trip.getTo())) {
            point.setLatitude(BigDecimal.valueOf(42));
            point.setLongitude(BigDecimal.valueOf(74));
        }

        var users = mock(UserService.class);
        var trips = mock(TripRepository.class);
        var tripService = mock(TripService.class);
        var seats = mock(PassengerRequestRepository.class);
        var reviews = mock(ReviewService.class);
        var reservations = new PassengerRequestServiceImpl(seats, tripService, users, reviews, mock(RestrictionService.class),
                null, null);
        when(tripService.lockEntity(trip.getId())).thenReturn(trip);
        when(trips.findByIdForUpdate(trip.getId())).thenReturn(Optional.of(trip));
        UUID id = UUID.randomUUID();
        when(seats.saveAndFlush(any())).thenAnswer(call -> {
            PassengerRequest seat = call.getArgument(0);
            seat.setId(id);
            return seat;
        });
        when(reviews.passengerStates(any(), any())).thenReturn(Map.of(id, new ReviewStateResponse(false, null, null)));
        when(users.getCurrentUser()).thenReturn(passenger);
        assertEquals(PassengerRequestStatus.PENDING, reservations.create(trip.getId()).status());
        var saved = org.mockito.ArgumentCaptor.forClass(PassengerRequest.class);
        verify(seats).saveAndFlush(saved.capture());
        PassengerRequest seat = saved.getValue();
        when(seats.findTripIdById(id)).thenReturn(Optional.of(trip.getId()));
        when(seats.findById(id)).thenReturn(Optional.of(seat));
        when(users.getCurrentUser()).thenReturn(driver);

        for (String invalid : new String[]{null, "0", "0.5", "1500.50", "20001"}) {
            ApiException failure = assertThrows(ApiException.class,
                    () -> reservations.confirm(id, invalid == null ? null : new BigDecimal(invalid)));
            assertEquals(400, failure.getStatus().value());
            assertTrue(failure.getFieldErrors().containsKey("agreedPrice"));
            assertEquals(PassengerRequestStatus.PENDING, seat.getStatus());
            assertNull(seat.getAgreedPrice());
        }
        var result = reservations.confirm(id, new BigDecimal("875"));
        assertEquals(PassengerRequestStatus.CONFIRMED, result.status());
        assertEquals("875.00", reservations.confirm(id, BigDecimal.ONE).agreedPrice());
        assertNull(trip.getPricePerPassenger());

        var settings = mock(CommissionSettingRepository.class);
        var rate = new CommissionSetting();
        rate.setEnabled(true);
        rate.setScope(CommissionScope.GENERAL);
        rate.setPercent(BigDecimal.TEN);
        when(settings.findByScopeAndVehicleTypeIsNullAndServiceTypeIsNull(CommissionScope.GENERAL))
                .thenReturn(Optional.of(rate));
        var operations = mock(BalanceOperationRepository.class);
        var jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(anyString(), eq(BigDecimal.class), eq(driver.getId()))).thenReturn(BigDecimal.ZERO);
        var balances = new DriverBalanceService(mock(DriverBalanceRepository.class), operations,
                new CommissionServiceImpl(settings, users, mock(CatalogItemRepository.class)), jdbc);
        var publications = new PublicationService(trips, mock(CargoRequestRepository.class), seats,
                mock(ParcelRequestRepository.class), mock(CargoOfferRepository.class), tripService,
                mock(CargoRequestService.class), users, balances, mock(CatalogService.class), null, null);
        when(seats.findByTrip_IdAndStatusIn(eq(trip.getId()), any())).thenReturn(List.of(seat));
        trip.setDepartureAt(OffsetDateTime.now().minusMinutes(1));
        publications.finishTrip(trip.getId(), true);
        publications.finishTrip(trip.getId(), true);
        verify(operations).saveAndFlush(argThat(operation -> id.equals(operation.getOrderId())
                && operation.getOrderType() == OrderType.PASSENGER
                && new BigDecimal("875.00").compareTo(operation.getOrderAmount()) == 0
                && new BigDecimal("-87.50").compareTo(operation.getAmount()) == 0));
    }

    private static User user(RoleName name) {
        Role role = new Role();
        role.setId(UUID.randomUUID());
        role.setRoleName(name);
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setPhone("+996700000001");
        user.addRole(role);
        return user;
    }
}
