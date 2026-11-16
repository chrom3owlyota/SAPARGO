package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.AdminRestrictionResponse;
import kg.attractor.sapargo.dto.AdminUserRestrictionsResponse;
import kg.attractor.sapargo.dto.CancellationDecisionRequest;
import kg.attractor.sapargo.dto.CancellationResponse;
import kg.attractor.sapargo.dto.CancellationReviewResponse;
import kg.attractor.sapargo.dto.ReasonRequest;
import kg.attractor.sapargo.dto.RestrictionCreateRequest;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.CancellationReview;
import kg.attractor.sapargo.models.OrderCancellation;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.CancellationDecision;
import kg.attractor.sapargo.models.enums.CancellationKind;
import kg.attractor.sapargo.models.enums.CancellationReviewStatus;
import kg.attractor.sapargo.models.enums.OrderType;
import kg.attractor.sapargo.models.enums.RestrictionStatus;
import kg.attractor.sapargo.models.enums.RestrictionType;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.CancellationReviewRepository;
import kg.attractor.sapargo.repository.OrderCancellationRepository;
import kg.attractor.sapargo.service.AdminRestrictionService;
import kg.attractor.sapargo.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminCancellationReviewServiceTest {
    private static final OffsetDateTime NOW = OffsetDateTime.of(2026, 11, 16, 10, 0, 0, 0, ZoneOffset.UTC);

    @Mock
    private CancellationReviewRepository reviews;

    @Mock
    private OrderCancellationRepository cancellations;

    @Mock
    private CancellationService cancellationService;

    @Mock
    private AdminRestrictionService restrictions;

    @Mock
    private UserService users;

    private AdminCancellationReviewService service;
    private User admin;
    private User user;
    private CancellationReview review;

    @BeforeEach
    void setUp() {
        service = new AdminCancellationReviewService(reviews, cancellations, cancellationService, restrictions, users);
        admin = person("Админ");
        user = person("Водитель");
        review = new CancellationReview();
        review.setId(UUID.randomUUID());
        review.setUser(user);
        review.setRole(RoleName.DRIVER);
        review.setStatus(CancellationReviewStatus.OPEN);
        review.setPeriodFrom(NOW.minusDays(30));
        review.setPeriodTo(NOW.minusHours(1));
        review.setAgreedOrders(5);
        review.setCancelledOrders(3);
    }

    @Test
    void closesReviewWithoutRestriction() {
        prepareDecision();

        CancellationReviewResponse result = service.decide(review.getId(),
                new CancellationDecisionRequest(CancellationDecision.NO_ACTION, "  Уважительная причина  ", false, null));

        assertEquals(CancellationReviewStatus.CLOSED, review.getStatus());
        assertEquals(CancellationDecision.NO_ACTION, review.getDecision());
        assertEquals("Уважительная причина", review.getDecisionReason());
        assertEquals(admin, review.getDecidedBy());
        assertEquals(NOW, review.getDecidedAt());
        assertNull(review.getRestrictionId());
        assertEquals(CancellationReviewStatus.CLOSED, result.review().status());
        verify(cancellationService).refresh(review, NOW);
        verify(restrictions, never()).restrict(any(), any());
        verify(reviews).saveAndFlush(review);
    }

    @Test
    void restrictsActionsThroughModeration() {
        prepareDecision();
        OffsetDateTime until = NOW.plusDays(7).withOffsetSameInstant(ZoneOffset.ofHours(6));
        UUID restrictionId = UUID.randomUUID();
        when(restrictions.restrict(eq(user.getId()), any())).thenReturn(restriction(restrictionId, RestrictionType.ACTIONS));

        service.decide(review.getId(),
                new CancellationDecisionRequest(CancellationDecision.RESTRICT, "Частые отмены", false, until));

        ArgumentCaptor<RestrictionCreateRequest> captor = ArgumentCaptor.forClass(RestrictionCreateRequest.class);
        verify(restrictions).restrict(eq(user.getId()), captor.capture());
        assertEquals(RestrictionType.ACTIONS, captor.getValue().type());
        assertEquals("Частые отмены", captor.getValue().reason());
        assertFalse(captor.getValue().permanent());
        assertEquals(until, captor.getValue().endsAt());
        assertEquals(restrictionId, review.getRestrictionId());
        assertEquals(CancellationDecision.RESTRICT, review.getDecision());
    }

    @Test
    void blocksAccountThroughLoginRestriction() {
        prepareDecision();
        UUID restrictionId = UUID.randomUUID();
        when(restrictions.restrict(eq(user.getId()), any())).thenReturn(restriction(restrictionId, RestrictionType.LOGIN));

        service.decide(review.getId(),
                new CancellationDecisionRequest(CancellationDecision.BLOCK, "Систематические отмены", true, null));

        ArgumentCaptor<RestrictionCreateRequest> captor = ArgumentCaptor.forClass(RestrictionCreateRequest.class);
        verify(restrictions).restrict(eq(user.getId()), captor.capture());
        assertEquals(RestrictionType.LOGIN, captor.getValue().type());
        assertTrue(captor.getValue().permanent());
        assertEquals(restrictionId, review.getRestrictionId());
    }

    @Test
    void closedReviewCannotBeDecidedAgain() {
        review.setStatus(CancellationReviewStatus.CLOSED);
        when(users.getCurrentUser()).thenReturn(admin);
        when(reviews.findUserId(review.getId())).thenReturn(Optional.of(user.getId()));
        when(reviews.findByIdForUpdate(review.getId())).thenReturn(Optional.of(review));

        ApiException exception = assertThrows(ApiException.class, () -> service.decide(review.getId(),
                new CancellationDecisionRequest(CancellationDecision.NO_ACTION, "Повтор", false, null)));

        assertEquals(HttpStatus.CONFLICT, exception.getStatus());
        assertEquals("review_closed", exception.getCode());
        verify(reviews, never()).saveAndFlush(any());
        verifyNoInteractions(restrictions);
    }

    @Test
    void failedRestrictionKeepsReviewOpen() {
        when(users.getCurrentUser()).thenReturn(admin);
        when(reviews.findUserId(review.getId())).thenReturn(Optional.of(user.getId()));
        when(reviews.findByIdForUpdate(review.getId())).thenReturn(Optional.of(review));
        when(cancellationService.now()).thenReturn(NOW);
        when(restrictions.restrict(eq(user.getId()), any()))
                .thenThrow(new ApiException(HttpStatus.CONFLICT, "restriction_already_active"));

        assertThrows(ApiException.class, () -> service.decide(review.getId(),
                new CancellationDecisionRequest(CancellationDecision.RESTRICT, "Отмены", true, null)));

        assertEquals(CancellationReviewStatus.OPEN, review.getStatus());
        verify(reviews, never()).saveAndFlush(any());
    }

    @Test
    void excusedCancellationIsMarkedAndReviewRefreshed() {
        OrderCancellation cancellation = new OrderCancellation();
        cancellation.setId(UUID.randomUUID());
        cancellation.setOrderType(OrderType.PASSENGER);
        cancellation.setOrderId(UUID.randomUUID());
        cancellation.setInitiator(user);
        cancellation.setInitiatorRole(RoleName.DRIVER);
        cancellation.setKind(CancellationKind.USER);
        cancellation.setCancelledAt(NOW.minusDays(1));
        when(users.getCurrentUser()).thenReturn(admin);
        when(cancellations.findByIdForUpdate(cancellation.getId())).thenReturn(Optional.of(cancellation));
        when(cancellationService.now()).thenReturn(NOW);
        when(reviews.findFirstByUser_IdAndStatus(user.getId(), CancellationReviewStatus.OPEN)).thenReturn(Optional.of(review));

        CancellationResponse result = service.excuse(cancellation.getId(), new ReasonRequest(" Поломка машины "));

        assertTrue(result.excused());
        assertEquals("Поломка машины", cancellation.getExcusedReason());
        assertEquals(admin, cancellation.getExcusedBy());
        verify(cancellations).saveAndFlush(cancellation);
        verify(cancellationService).refresh(review, NOW);
    }

    @Test
    void adminCancellationCannotBeExcused() {
        OrderCancellation cancellation = new OrderCancellation();
        cancellation.setId(UUID.randomUUID());
        cancellation.setKind(CancellationKind.ADMIN);
        when(users.getCurrentUser()).thenReturn(admin);
        when(cancellations.findByIdForUpdate(cancellation.getId())).thenReturn(Optional.of(cancellation));

        ApiException exception = assertThrows(ApiException.class,
                () -> service.excuse(cancellation.getId(), new ReasonRequest("Причина")));

        assertEquals("invalid_state", exception.getCode());
        verify(cancellations, never()).saveAndFlush(any());
    }

    private void prepareDecision() {
        when(users.getCurrentUser()).thenReturn(admin);
        when(reviews.findUserId(review.getId())).thenReturn(Optional.of(user.getId()));
        when(reviews.findByIdForUpdate(review.getId())).thenReturn(Optional.of(review));
        when(cancellationService.now()).thenReturn(NOW);
        when(restrictions.forUser(user.getId())).thenReturn(new AdminUserRestrictionsResponse(List.of(), List.of()));
    }

    private AdminRestrictionResponse restriction(UUID id, RestrictionType type) {
        return new AdminRestrictionResponse(id, user.getId(), type, RestrictionStatus.ACTIVE, "Причина", false, null,
                NOW, null, null, null, null);
    }

    private static User person(String name) {
        User value = new User();
        value.setId(UUID.randomUUID());
        value.setName(name);
        value.setEmail(name + "@example.kg");
        return value;
    }
}