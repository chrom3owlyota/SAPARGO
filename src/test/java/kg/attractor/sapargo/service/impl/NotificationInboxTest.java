package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.NotificationCategory;
import kg.attractor.sapargo.models.enums.NotificationRole;
import kg.attractor.sapargo.models.enums.NotificationType;
import kg.attractor.sapargo.repository.NotificationRepository;
import kg.attractor.sapargo.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class NotificationInboxTest {
    private final UUID userId = UUID.randomUUID();
    private NotificationRepository repository;
    private NotificationServiceImpl service;
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-21T08:00:00Z"), ZoneOffset.UTC);

    @BeforeEach
    void setup() {
        repository = mock(NotificationRepository.class);
        UserService users = mock(UserService.class);
        User user = new User();
        user.setId(userId);
        when(users.getCurrentUser()).thenReturn(user);
        service = new NotificationServiceImpl(repository, users, clock);
    }

    @Test
    void summaryCountsEveryCategoryAndIncludesModerationInAll() {
        when(repository.countTypes(userId)).thenReturn(List.of(
                count(NotificationType.REQUEST_RECEIVED, 22), count(NotificationType.PRICE_OFFERED, 2),
                count(NotificationType.CARGO_OFFER_RECEIVED, 8), count(NotificationType.OFFER_ACCEPTED, 3),
                count(NotificationType.ORDER_COMPLETED, 12), count(NotificationType.ORDER_CANCELLED_BY_ADMIN, 1),
                count(NotificationType.ACCOUNT_RESTRICTED, 1)));
        when(repository.countByRecipient_IdAndReadAtIsNull(userId)).thenReturn(29L);
        var summary = service.summary();
        assertEquals(49L, summary.counts().get(NotificationCategory.ALL));
        assertEquals(24L, summary.counts().get(NotificationCategory.REQUESTS));
        assertEquals(11L, summary.counts().get(NotificationCategory.OFFERS));
        assertEquals(13L, summary.counts().get(NotificationCategory.TRANSPORT));
        assertEquals(29L, summary.unreadCount());
        verify(repository).countTypes(userId);
    }

    @Test
    void emptyInboxHasZeroCountersForEveryTab() {
        when(repository.countTypes(userId)).thenReturn(List.of());
        var summary = service.summary();
        assertEquals(4, summary.counts().size());
        assertTrue(summary.counts().values().stream().allMatch(value -> value == 0));
    }

    @Test
    void filterIsAppliedBeforePaginationAndAlwaysScopedToRecipient() {
        when(repository.findByRecipient_IdAndTypeIn(eq(userId), eq(NotificationCategory.OFFERS.getTypes()), any(Pageable.class)))
                .thenReturn(Page.empty());
        service.findMine(2, 10, NotificationCategory.OFFERS);
        var page = org.mockito.ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findByRecipient_IdAndTypeIn(eq(userId), eq(NotificationCategory.OFFERS.getTypes()), page.capture());
        assertEquals(2, page.getValue().getPageNumber());
        assertEquals(10, page.getValue().getPageSize());
        assertTrue(page.getValue().getSort().getOrderFor("createdAt").isDescending());
        verify(repository, never()).findByRecipient_Id(any(), any());
    }

    @Test
    void defaultCategoryUsesTheExistingUnfilteredInbox() {
        when(repository.findByRecipient_Id(eq(userId), any(Pageable.class))).thenReturn(Page.empty());
        service.findMine(0, 20);
        verify(repository).findByRecipient_Id(eq(userId), any(Pageable.class));
        verify(repository, never()).findByRecipient_IdAndTypeIn(any(), any(), any());
    }

    @Test
    void bulkReadUsesCurrentRecipientAndOneTimestampWithoutLoadingPages() {
        service.markAllRead(NotificationRole.DRIVER);
        verify(repository).markAllReadForRole(userId, NotificationRole.DRIVER, OffsetDateTime.now(clock));
        verifyNoMoreInteractions(repository);
    }

    private NotificationRepository.TypeCount count(NotificationType type, long total) {
        return new NotificationRepository.TypeCount() {
            public NotificationType getType() { return type; }
            public long getTotal() { return total; }
        };
    }
}
