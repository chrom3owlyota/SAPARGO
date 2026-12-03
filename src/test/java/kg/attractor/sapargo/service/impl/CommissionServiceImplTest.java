package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.CommissionSettingRequest;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.CommissionSetting;
import kg.attractor.sapargo.models.Role;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.CatalogItemRepository;
import kg.attractor.sapargo.repository.CommissionSettingRepository;
import kg.attractor.sapargo.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CommissionServiceImplTest {
    private CommissionSettingRepository repository;
    private UserService users;
    private CommissionServiceImpl commissions;

    @BeforeEach
    void setup() {
        repository = mock(CommissionSettingRepository.class);
        users = mock(UserService.class);
        commissions = new CommissionServiceImpl(repository, users, mock(CatalogItemRepository.class));
    }

    @Test
    void transportOverridesServiceAndGlobal() {
        when(repository.findByScopeAndVehicleType(CommissionScope.VEHICLE, "PORTER"))
                .thenReturn(Optional.of(rate(CommissionScope.VEHICLE, true, "5")));
        var result = commissions.calculate(OrderType.CARGO, "PORTER", new BigDecimal("1000"));
        assertEquals(new BigDecimal("5"), result.percent());
        assertEquals(new BigDecimal("50.00"), result.commission());
        assertEquals(CommissionScope.VEHICLE, result.appliedScope());
        verify(repository, never()).findByScopeAndServiceType(any(), any());
    }

    @Test
    void absentTransportFallsBackToService() {
        when(repository.findByScopeAndServiceType(CommissionScope.SERVICE, OrderType.CARGO))
                .thenReturn(Optional.of(rate(CommissionScope.SERVICE, true, "4")));
        var result = commissions.calculate(OrderType.CARGO, "TRUCK", new BigDecimal("1000"));
        assertEquals(new BigDecimal("40.00"), result.commission());
        assertEquals(CommissionScope.SERVICE, result.appliedScope());
    }

    @Test
    void absentSpecificSettingsUseGlobal() {
        when(repository.findByScopeAndVehicleTypeIsNullAndServiceTypeIsNull(CommissionScope.GENERAL))
                .thenReturn(Optional.of(rate(CommissionScope.GENERAL, true, "3")));
        var result = commissions.calculate(OrderType.CARGO, "TRUCK", new BigDecimal("1000"));
        assertEquals(new BigDecimal("30.00"), result.commission());
        assertEquals(CommissionScope.GENERAL, result.appliedScope());
    }

    @Test
    void explicitZeroPercentIsNotAbsence() {
        when(repository.findByScopeAndVehicleType(CommissionScope.VEHICLE, "PORTER"))
                .thenReturn(Optional.of(rate(CommissionScope.VEHICLE, true, "0")));
        var result = commissions.calculate(OrderType.CARGO, "PORTER", new BigDecimal("1000"));
        assertTrue(result.enabled());
        assertEquals(BigDecimal.ZERO, result.percent());
        assertEquals(new BigDecimal("0.00"), result.commission());
        verify(repository, never()).findByScopeAndServiceType(any(), any());
    }

    @Test
    void disabledSpecificCommissionDoesNotFallThrough() {
        when(repository.findByScopeAndVehicleType(CommissionScope.VEHICLE, "PORTER"))
                .thenReturn(Optional.of(rate(CommissionScope.VEHICLE, false, null)));
        var result = commissions.calculate(OrderType.CARGO, "PORTER", new BigDecimal("1000"));
        assertFalse(result.enabled());
        assertEquals(new BigDecimal("0.00"), result.commission());
        verify(repository, never()).findByScopeAndServiceType(any(), any());
    }

    @Test
    void absentEverythingMeansNoCommission() {
        var result = commissions.calculate(OrderType.CARGO, "TRUCK", new BigDecimal("1000"));
        assertNull(result.appliedScope());
        assertFalse(result.enabled());
        assertEquals(new BigDecimal("0.00"), result.commission());
    }

    @Test
    void upsertPersistsAdminAndChangesRateWithoutRestart() {
        User admin = new User();
        admin.setId(UUID.randomUUID());
        Role adminRole = new Role();
        adminRole.setRoleName(RoleName.ADMIN);
        admin.addRole(adminRole);
        when(users.getCurrentUser()).thenReturn(admin);
        when(repository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        var response = commissions.upsert(new CommissionSettingRequest(
                CommissionScope.GENERAL, null, null, true, new BigDecimal("3")));
        assertEquals(new BigDecimal("3.00"), response.percent());
        assertEquals(admin.getId(), response.updatedBy());
        assertNotNull(response.updatedAt());
        verify(repository).saveAndFlush(any());
    }

    @Test
    void nonAdminCannotModifyRate() {
        when(users.getCurrentUser()).thenReturn(new User());
        assertThrows(ApiException.class, () -> commissions.upsert(new CommissionSettingRequest(
                CommissionScope.GENERAL, null, null, true, new BigDecimal("2"))));
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void invalidCombinationsAndPercentAreRejected() {
        User admin = new User();
        Role role = new Role();
        role.setRoleName(RoleName.ADMIN);
        admin.addRole(role);
        when(users.getCurrentUser()).thenReturn(admin);
        assertThrows(ApiException.class, () -> commissions.upsert(new CommissionSettingRequest(
                CommissionScope.GENERAL, OrderType.CARGO, null, true, new BigDecimal("2"))));
        assertThrows(ApiException.class, () -> commissions.upsert(new CommissionSettingRequest(
                CommissionScope.SERVICE, OrderType.CARGO, null, true, new BigDecimal("101"))));
        assertThrows(ApiException.class, () -> commissions.upsert(new CommissionSettingRequest(
                CommissionScope.SERVICE, OrderType.CARGO, null, false, BigDecimal.ZERO)));
        verify(repository, never()).saveAndFlush(any());
    }

    private static CommissionSetting rate(CommissionScope scope, boolean enabled, String percent) {
        CommissionSetting setting = new CommissionSetting();
        setting.setScope(scope);
        setting.setEnabled(enabled);
        setting.setPercent(percent == null ? null : new BigDecimal(percent));
        return setting;
    }
}
