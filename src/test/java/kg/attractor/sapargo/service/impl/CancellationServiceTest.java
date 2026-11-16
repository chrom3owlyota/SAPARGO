package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.models.CancellationReview;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.CancellationKind;
import kg.attractor.sapargo.models.enums.CancellationReviewStatus;
import kg.attractor.sapargo.models.enums.OrderType;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.CancellationReviewRepository;
import kg.attractor.sapargo.repository.CancellationStatsRepository;
import kg.attractor.sapargo.repository.OrderCancellationRepository;
import kg.attractor.sapargo.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CancellationServiceTest {
    private static final Instant NOW = Instant.parse("2026-11-16T10:00:00Z");

    @Mock
    private CancellationStatsRepository stats;

    @Mock
    private OrderCancellationRepository cancellations;

    @Mock
    private CancellationReviewRepository reviews;

    @Mock
    private UserService users;

    private CancellationService service;
    private User user;
    private OffsetDateTime now;
    private UUID orderId;

    @BeforeEach
    void setUp() {
        service = new CancellationService(stats, cancellations, reviews, users, new CancellationPolicy(30, 3, 30, 5),
                Clock.fixed(NOW, ZoneOffset.UTC));
        now = OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC);
        user = new User();
        user.setId(UUID.randomUUID());
        user.setName("Клиент");
        orderId = UUID.randomUUID();
    }

    @Test
    void opensReviewWhenThresholdIsReached() {
        recorded(RoleName.CLIENT);
        counts(RoleName.CLIENT, now.minusDays(30), 4, 3);
        when(reviews.save(any(CancellationReview.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.recordUser(OrderType.PASSENGER, orderId, user, RoleName.CLIENT, CancellationService.PARTICIPANT_CANCELLED);

        ArgumentCaptor<CancellationReview> captor = ArgumentCaptor.forClass(CancellationReview.class);
        verify(reviews).save(captor.capture());
        CancellationReview review = captor.getValue();
        assertEquals(user, review.getUser());
        assertEquals(RoleName.CLIENT, review.getRole());
        assertEquals(CancellationReviewStatus.OPEN, review.getStatus());
        assertEquals(now.minusDays(30), review.getPeriodFrom());
        assertEquals(now, review.getPeriodTo());
        assertEquals(4, review.getAgreedOrders());
        assertEquals(3, review.getCancelledOrders());
    }

    @Test
    void countsDriverCancellationsForDriverRole() {
        recorded(RoleName.DRIVER);
        counts(RoleName.DRIVER, now.minusDays(30), 2, 3);
        when(reviews.save(any(CancellationReview.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.recordUser(OrderType.CARGO, orderId, user, RoleName.DRIVER, CancellationService.PARTICIPANT_CANCELLED);

        verify(stats).insert(OrderType.CARGO, orderId, user.getId(), RoleName.DRIVER, CancellationKind.USER,
                CancellationService.PARTICIPANT_CANCELLED, now);
        verify(stats).agreedOrders(user.getId(), RoleName.DRIVER, now.minusDays(30), now);
        verify(reviews).save(any(CancellationReview.class));
    }

    @Test
    void repeatedCancellationOfSameOrderIsIgnored() {
        when(stats.insert(any(), any(), any(), any(), any(), any(), any())).thenReturn(false);

        service.recordUser(OrderType.PASSENGER, orderId, user, RoleName.CLIENT, CancellationService.PARTICIPANT_CANCELLED);

        verify(users).findByIdForUpdate(user.getId());
        verifyNoInteractions(reviews, cancellations);
    }

    @Test
    void doesNotOpenReviewBelowCountThreshold() {
        recorded(RoleName.CLIENT);
        counts(RoleName.CLIENT, now.minusDays(30), 2, 2);

        service.recordUser(OrderType.RIDE, orderId, user, RoleName.CLIENT, CancellationService.PARTICIPANT_CANCELLED);

        verify(reviews, never()).save(any());
    }

    @Test
    void doesNotOpenReviewWhenShareIsLow() {
        recorded(RoleName.DRIVER);
        counts(RoleName.DRIVER, now.minusDays(30), 20, 3);

        service.recordUser(OrderType.PARCEL, orderId, user, RoleName.DRIVER, CancellationService.PARTICIPANT_CANCELLED);

        verify(reviews, never()).save(any());
    }

    @Test
    void updatesOpenReviewInsteadOfCreatingAnother() {
        CancellationReview open = new CancellationReview();
        open.setUser(user);
        open.setRole(RoleName.CLIENT);
        open.setPeriodFrom(now.minusDays(10));
        open.setAgreedOrders(3);
        open.setCancelledOrders(3);
        when(stats.insert(any(), any(), any(), any(), any(), any(), any())).thenReturn(true);
        when(users.findByIdForUpdate(user.getId())).thenReturn(user);
        when(reviews.findFirstByUser_IdAndStatus(user.getId(), CancellationReviewStatus.OPEN)).thenReturn(Optional.of(open));
        when(stats.agreedOrders(user.getId(), RoleName.CLIENT, now.minusDays(10), now)).thenReturn(5L);
        when(cancellations.countCounted(user.getId(), RoleName.CLIENT, CancellationKind.USER, now.minusDays(10), now))
                .thenReturn(4L);

        service.recordUser(OrderType.PASSENGER, orderId, user, RoleName.CLIENT, CancellationService.PARTICIPANT_CANCELLED);

        assertEquals(5, open.getAgreedOrders());
        assertEquals(4, open.getCancelledOrders());
        assertEquals(now, open.getPeriodTo());
        verify(reviews, never()).save(any());
    }

    @Test
    void periodStartsAfterLastDecision() {
        CancellationReview closed = new CancellationReview();
        closed.setDecidedAt(now.minusDays(5));
        when(stats.insert(any(), any(), any(), any(), any(), any(), any())).thenReturn(true);
        when(users.findByIdForUpdate(user.getId())).thenReturn(user);
        when(reviews.findFirstByUser_IdAndStatus(user.getId(), CancellationReviewStatus.OPEN)).thenReturn(Optional.empty());
        when(reviews.findFirstByUser_IdAndStatusOrderByDecidedAtDesc(user.getId(), CancellationReviewStatus.CLOSED))
                .thenReturn(Optional.of(closed));
        when(stats.agreedOrders(user.getId(), RoleName.CLIENT, now.minusDays(5).plusNanos(1_000), now)).thenReturn(1L);
        when(cancellations.countCounted(user.getId(), RoleName.CLIENT, CancellationKind.USER, now.minusDays(5).plusNanos(1_000), now))
                .thenReturn(1L);

        service.recordUser(OrderType.PASSENGER, orderId, user, RoleName.CLIENT, CancellationService.PARTICIPANT_CANCELLED);

        verify(reviews, never()).save(any());
    }

    @Test
    void oldDecisionDoesNotShortenPeriod() {
        CancellationReview closed = new CancellationReview();
        closed.setDecidedAt(now.minusDays(90));
        when(reviews.findFirstByUser_IdAndStatusOrderByDecidedAtDesc(user.getId(), CancellationReviewStatus.CLOSED))
                .thenReturn(Optional.of(closed));

        assertEquals(now.minusDays(30), service.windowStart(user.getId(), now));
    }

    @Test
    void adminCancellationIsStoredSeparately() {
        User admin = new User();
        admin.setId(UUID.randomUUID());

        service.recordAdmin(OrderType.FREE_TRANSPORT, orderId, admin, "Участник заблокирован");

        verify(stats).insert(OrderType.FREE_TRANSPORT, orderId, admin.getId(), null, CancellationKind.ADMIN,
                "Участник заблокирован", now);
        verifyNoInteractions(users, reviews, cancellations);
    }

    @Test
    void ignoresCancellationWithoutParticipantRole() {
        service.recordUser(OrderType.PASSENGER, orderId, user, RoleName.ADMIN, CancellationService.PARTICIPANT_CANCELLED);
        service.recordUser(OrderType.PASSENGER, orderId, null, RoleName.CLIENT, CancellationService.PARTICIPANT_CANCELLED);

        verifyNoInteractions(stats, users, reviews, cancellations);
    }

    private void recorded(RoleName role) {
        when(stats.insert(any(), any(), any(), eq(role), eq(CancellationKind.USER), any(), any())).thenReturn(true);
        when(users.findByIdForUpdate(user.getId())).thenReturn(user);
        when(reviews.findFirstByUser_IdAndStatus(user.getId(), CancellationReviewStatus.OPEN)).thenReturn(Optional.empty());
        when(reviews.findFirstByUser_IdAndStatusOrderByDecidedAtDesc(user.getId(), CancellationReviewStatus.CLOSED))
                .thenReturn(Optional.empty());
    }

    private void counts(RoleName role, OffsetDateTime from, long agreed, long cancelled) {
        when(stats.agreedOrders(user.getId(), role, from, now)).thenReturn(agreed);
        when(cancellations.countCounted(user.getId(), role, CancellationKind.USER, from, now)).thenReturn(cancelled);
    }
}