package kg.attractor.sapargo;

import kg.attractor.sapargo.dto.DriverBalanceTopUpRequest;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.BalanceOperation;
import kg.attractor.sapargo.models.Role;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.BalanceOperationType;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.BalanceOperationRepository;
import kg.attractor.sapargo.repository.DriverBalanceRepository;
import kg.attractor.sapargo.service.CommissionService;
import kg.attractor.sapargo.service.DriverBalanceService;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DriverBalanceTopUpServiceTest {
    private final DriverBalanceRepository balances = mock(DriverBalanceRepository.class);
    private final BalanceOperationRepository operations = mock(BalanceOperationRepository.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final CommissionService commissions = mock(CommissionService.class);
    private final DriverBalanceService service = new DriverBalanceService(balances, operations, commissions, jdbc);
    private final User driver = user(RoleName.DRIVER);
    private final UUID request = UUID.randomUUID();

    @Test
    void creditsExactAmountAndKeepsAnOperationLinkedToItsOwner() {
        lock("-100.00");
        when(operations.findByRequestId(request)).thenReturn(Optional.empty());
        when(operations.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        var result = service.topUp(driver, new DriverBalanceTopUpRequest(new BigDecimal("500.25"), request));
        assertEquals(new BigDecimal("400.25"), result.balanceAfter());
        assertEquals(new BigDecimal("500.25"), result.amount());
        assertEquals(BalanceOperationType.TOP_UP, result.type());
        assertEquals("DEMO_CARD_TOP_UP", result.reason());
        assertEquals(request, result.requestId());
        verify(jdbc).update("update driver_balances set amount = ? where driver_id = ?",
                new BigDecimal("400.25"), driver.getId());
        var saved = org.mockito.ArgumentCaptor.forClass(BalanceOperation.class);
        verify(operations).saveAndFlush(saved.capture());
        assertEquals(driver.getId(), saved.getValue().getDriverId());
        assertEquals(driver, saved.getValue().getCreatedBy());
        verifyNoInteractions(commissions);
    }

    @Test
    void repeatsTheOriginalResultWithoutChangingTheBalance() {
        lock("525.00");
        BalanceOperation saved = previous();
        when(operations.findByRequestId(request)).thenReturn(Optional.of(saved));
        var result = service.topUp(driver, new DriverBalanceTopUpRequest(new BigDecimal("500.00"), request));
        assertEquals(saved.getId(), result.id());
        assertEquals(new BigDecimal("500.00"), result.balanceAfter());
        verify(jdbc, never()).update(anyString(), any(), any());
        verify(operations, never()).saveAndFlush(any());
    }

    @Test
    void rejectsAChangedAmountBeforeWriting() {
        lock("500.00");
        when(operations.findByRequestId(request)).thenReturn(Optional.of(previous()));
        conflict(new BigDecimal("501"));
        verify(jdbc, never()).update(anyString(), any(), any());
        verify(operations, never()).saveAndFlush(any());
    }

    @Test
    void cannotReplayAnotherOwnerOrAdministrativeOperation() {
        lock("500.00");
        for (int kind = 0; kind < 5; kind++) {
            BalanceOperation saved = previous();
            switch (kind) {
                case 0 -> saved.setDriverId(UUID.randomUUID());
                case 1 -> saved.setType(BalanceOperationType.ADJUSTMENT);
                case 2 -> saved.setReason("Office cash receipt");
                case 3 -> saved.setCreatedBy(null);
                case 4 -> saved.setCreatedBy(user(RoleName.ADMIN));
            }
            when(operations.findByRequestId(request)).thenReturn(Optional.of(saved));
            conflict(new BigDecimal("500"));
        }
        verify(jdbc, never()).update(anyString(), any(), any());
        verify(operations, never()).saveAndFlush(any());
    }

    @Test
    void clientsCannotInitializeOrCreditADriverBalance() {
        assertEquals("forbidden", assertThrows(ApiException.class, () -> service.topUp(user(RoleName.CLIENT),
                new DriverBalanceTopUpRequest(new BigDecimal("500"), request))).getCode());
        verifyNoInteractions(balances, operations, jdbc, commissions);
    }

    @Test
    void translatesAConcurrentKeyCollisionIntoAConflict() {
        lock("0.00");
        when(operations.findByRequestId(request)).thenReturn(Optional.empty());
        when(operations.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("duplicate request"));
        conflict(new BigDecimal("500"));
    }

    private void conflict(BigDecimal amount) {
        assertEquals("request_id_reused", assertThrows(ApiException.class, () -> service.topUp(driver,
                new DriverBalanceTopUpRequest(amount, request))).getCode());
    }

    private void lock(String amount) {
        when(jdbc.queryForObject("select amount from driver_balances where driver_id = ? for update",
                BigDecimal.class, driver.getId())).thenReturn(new BigDecimal(amount));
    }

    private BalanceOperation previous() {
        BalanceOperation saved = new BalanceOperation();
        saved.setId(UUID.randomUUID()); saved.setDriverId(driver.getId());
        saved.setType(BalanceOperationType.TOP_UP); saved.setAmount(new BigDecimal("500.00"));
        saved.setBalanceAfter(new BigDecimal("500.00")); saved.setReason("DEMO_CARD_TOP_UP");
        saved.setCreatedBy(driver); saved.setRequestId(request);
        return saved;
    }

    private static User user(RoleName name) {
        User user = new User(); user.setId(UUID.randomUUID());
        Role role = new Role(); role.setId(UUID.randomUUID()); role.setRoleName(name); user.addRole(role);
        return user;
    }
}
