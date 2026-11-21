package kg.attractor.sapargo;

import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.*;
import kg.attractor.sapargo.service.*;
import kg.attractor.sapargo.service.impl.PromotionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PromotionPaymentServiceTest {
    private final PromotionRepository promotions = mock(PromotionRepository.class);
    private final PromotionPaymentRepository payments = mock(PromotionPaymentRepository.class);
    private final ListingAvailabilityService listings = mock(ListingAvailabilityService.class);
    private final UserService users = mock(UserService.class);
    private final DriverBalanceService balances = mock(DriverBalanceService.class);
    private final AdminActionService actions = mock(AdminActionService.class);
    private final PromotionService service = new PromotionService(promotions, payments, listings, users, balances, actions);
    private final UUID id = UUID.randomUUID(), ownerId = UUID.randomUUID(), listingId = UUID.randomUUID(), key = UUID.randomUUID();
    private final User owner = mock(User.class);
    private final AdminListingQueryRepository.Row row = mock(AdminListingQueryRepository.Row.class);
    private final OffsetDateTime now = OffsetDateTime.parse("2026-11-19T12:00:00+06:00");
    private PromotionResponse pending;
    @BeforeEach void setup() {
        pending = promotion(false); when(users.getCurrentUser()).thenReturn(owner); when(owner.getId()).thenReturn(ownerId);
        when(promotions.find(id)).thenReturn(Optional.of(pending));
        when(listings.get(ListingType.TRIP, listingId, true)).thenReturn(row); when(listings.available(row)).thenReturn(true);
        when(payments.byRequest(key)).thenReturn(Optional.empty()); when(balances.canPayPromotion(owner, pending.price())).thenReturn(true); when(promotions.activateSystem(id)).thenReturn(true);
    }
    private PromotionResponse promotion(boolean paid) {
        return new PromotionResponse(id, ListingType.TRIP, listingId, "Owner", PromotionKind.BOOST, new BigDecimal("100.00"),
                paid ? "ACTIVE" : "AWAITING_PAYMENT", now, paid ? now : null, paid ? now : null, paid ? now.plusHours(24) : null,
                null, null, null, ownerId, paid ? "SYSTEM" : null, null, null, null, null, null);
    }
    private PromotionPaymentRequest request(PromotionPaymentMethod method, PromotionPaymentOutcome outcome) {
        return new PromotionPaymentRequest(key, method, outcome);
    }
    private PromotionPaymentResponse saved(PromotionPaymentMethod method, PromotionPaymentOutcome outcome) {
        return new PromotionPaymentResponse(UUID.randomUUID(), id, ownerId, key, method, outcome, pending.price(), now,
                outcome == PromotionPaymentOutcome.SUCCESS ? now : null, now, now.plusHours(24), null, null, outcome, null, false);
    }
    @Test void directPaymentActivatesWithoutCallingBalanceService() {
        PromotionResponse active = promotion(true);
        when(promotions.find(id)).thenReturn(Optional.of(pending), Optional.of(pending), Optional.of(active));
        var request = request(PromotionPaymentMethod.DIRECT_DEMO, PromotionPaymentOutcome.SUCCESS);
        var saved = saved(request.method(), request.outcome());
        when(payments.insert(active, ownerId, request, null, null)).thenReturn(saved);
        assertSame(saved, service.pay(id, request));
        verify(promotions).activateSystem(id); verifyNoInteractions(balances);
    }
    @Test void balanceUsesSharedServiceAndSavesItsOperation() {
        PromotionResponse active = promotion(true);
        when(promotions.find(id)).thenReturn(Optional.of(pending), Optional.of(pending), Optional.of(active));
        BalanceOperation operation = new BalanceOperation(); operation.setId(UUID.randomUUID()); operation.setBalanceAfter(new BigDecimal("900.00"));
        when(balances.payPromotion(owner, pending, key)).thenReturn(operation);
        var request = request(PromotionPaymentMethod.BALANCE, PromotionPaymentOutcome.SUCCESS);
        service.pay(id, request);
        var order = inOrder(payments, listings, promotions, balances);
        order.verify(payments).lockRequest(key); order.verify(payments).byRequest(key);
        order.verify(promotions).find(id); order.verify(listings).get(ListingType.TRIP, listingId, true);
        order.verify(promotions).lock(id); order.verify(promotions).find(id);
        order.verify(balances).payPromotion(owner, pending, key); order.verify(promotions).activateSystem(id);
        verify(payments).insert(active, ownerId, request, operation.getId(), operation.getBalanceAfter());
    }
    @Test void lostResponseRetryReturnsImmutableResultBeforeAvailabilityChecks() {
        var saved = saved(PromotionPaymentMethod.BALANCE, PromotionPaymentOutcome.SUCCESS);
        when(payments.byRequest(key)).thenReturn(Optional.of(saved));
        assertSame(saved, service.pay(id, request(saved.method(), saved.outcome())));
        verifyNoInteractions(listings, promotions, balances);
    }
    @Test void changedMethodConflicts() { assertChanged(saved(PromotionPaymentMethod.DIRECT_DEMO, PromotionPaymentOutcome.SUCCESS), id, request(PromotionPaymentMethod.BALANCE, PromotionPaymentOutcome.SUCCESS)); }
    @Test void changedOutcomeConflicts() { assertChanged(saved(PromotionPaymentMethod.DIRECT_DEMO, PromotionPaymentOutcome.SUCCESS), id, request(PromotionPaymentMethod.DIRECT_DEMO, PromotionPaymentOutcome.FAILED)); }
    @Test void changedPromotionConflicts() { assertChanged(saved(PromotionPaymentMethod.DIRECT_DEMO, PromotionPaymentOutcome.SUCCESS), UUID.randomUUID(), request(PromotionPaymentMethod.DIRECT_DEMO, PromotionPaymentOutcome.SUCCESS)); }
    @Test void changedOwnerConflicts() {
        when(owner.getId()).thenReturn(UUID.randomUUID());
        assertChanged(saved(PromotionPaymentMethod.DIRECT_DEMO, PromotionPaymentOutcome.SUCCESS), id, request(PromotionPaymentMethod.DIRECT_DEMO, PromotionPaymentOutcome.SUCCESS));
    }
    private void assertChanged(PromotionPaymentResponse saved, UUID id, PromotionPaymentRequest request) {
        when(payments.byRequest(key)).thenReturn(Optional.of(saved));
        assertEquals("request_id_reused", assertThrows(ApiException.class, () -> service.pay(id, request)).getMessage());
        verifyNoInteractions(balances); verify(promotions, never()).activateSystem(any());
    }
    @Test void failedDemoAttemptDoesNotActivateOrDebit() {
        var request = request(PromotionPaymentMethod.DIRECT_DEMO, PromotionPaymentOutcome.FAILED);
        service.pay(id, request); verify(payments).insert(pending, ownerId, request, null, null);
        verify(promotions, never()).activateSystem(any()); verifyNoInteractions(balances);
    }
    @Test void insufficientFundsRecordsFailureWithoutDebitOrActivation() {
        when(balances.canPayPromotion(owner, pending.price())).thenReturn(false);
        var request = request(PromotionPaymentMethod.BALANCE, PromotionPaymentOutcome.SUCCESS);
        service.pay(id, request);
        verify(payments).insufficient(pending, ownerId, request);
        verify(balances, never()).payPromotion(any(), any(), any());
        verify(promotions, never()).activateSystem(any()); verify(payments, never()).insert(any(), any(), any(), any(), any());
    }
    @Test void activationFailureIsPropagatedToTransactionBoundary() {
        when(promotions.activateSystem(id)).thenReturn(false);
        assertThrows(ApiException.class, () -> service.pay(id, request(PromotionPaymentMethod.BALANCE, PromotionPaymentOutcome.SUCCESS)));
        verify(payments, never()).insert(any(), any(), any(), any(), any());
    }
    @Test void unavailableListingCannotBePaid() {
        when(listings.available(row)).thenReturn(false);
        assertThrows(ApiException.class, () -> service.pay(id, request(PromotionPaymentMethod.DIRECT_DEMO, PromotionPaymentOutcome.SUCCESS)));
        verifyNoInteractions(balances); verify(promotions, never()).activateSystem(any());
    }
    @Test void differentSuccessfulRequestCannotPayAgain() {
        when(promotions.find(id)).thenReturn(Optional.of(promotion(true)));
        assertThrows(ApiException.class, () -> service.pay(id, request(PromotionPaymentMethod.BALANCE, PromotionPaymentOutcome.SUCCESS)));
        verifyNoInteractions(balances); verify(promotions, never()).activateSystem(any());
    }
    @Test void otherOwnerCannotPay() {
        when(owner.getId()).thenReturn(UUID.randomUUID());
        assertThrows(ApiException.class, () -> service.pay(id, request(PromotionPaymentMethod.DIRECT_DEMO, PromotionPaymentOutcome.SUCCESS)));
        verifyNoInteractions(listings, balances);
    }
    @Test void failedSimulationCannotBeUsedForBalancePayments() {
        assertThrows(ApiException.class, () -> service.pay(id, request(PromotionPaymentMethod.BALANCE, PromotionPaymentOutcome.FAILED)));
        verifyNoInteractions(listings, promotions, balances);
    }
    @Test void failedBalanceAttemptReplaysTheOriginalFailureAfterFundsChange() {
        var failed = new PromotionPaymentResponse(UUID.randomUUID(), id, ownerId, key, PromotionPaymentMethod.BALANCE,
                PromotionPaymentOutcome.FAILED, pending.price(), now, null, null, null, null, null,
                PromotionPaymentOutcome.SUCCESS, "promotion_insufficient_balance", false);
        when(payments.byRequest(key)).thenReturn(Optional.of(failed));
        assertSame(failed, service.pay(id, request(PromotionPaymentMethod.BALANCE, PromotionPaymentOutcome.SUCCESS)));
        verifyNoInteractions(listings, promotions); verify(balances, never()).payPromotion(any(), any(), any());
    }

    @Test void changedBalanceOutcomeIsAConflictForAnExistingKey() {
        when(payments.byRequest(key)).thenReturn(Optional.of(saved(PromotionPaymentMethod.BALANCE, PromotionPaymentOutcome.SUCCESS)));
        assertEquals("request_id_reused", assertThrows(ApiException.class, () -> service.pay(id,
                request(PromotionPaymentMethod.BALANCE, PromotionPaymentOutcome.FAILED))).getCode());
        verifyNoInteractions(listings, promotions); verify(balances, never()).payPromotion(any(), any(), any());
    }

}
