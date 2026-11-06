package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.models.Notification;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.NotificationType;
import kg.attractor.sapargo.repository.NotificationRepository;
import kg.attractor.sapargo.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TransportNotificationServiceTest {
    private NotificationRepository repository;
    private NotificationServiceImpl service;

    @BeforeEach
    void setup() {
        repository = mock(NotificationRepository.class);
        service = new NotificationServiceImpl(repository, mock(UserService.class));
    }

    @Test
    void selfActionNeverCreatesNotification() {
        User actor = user();
        service.send(actor, actor, NotificationType.REQUEST_RECEIVED,
                "PASSENGER_REQUEST", UUID.randomUUID(), "/details.html?type=trip&id=x", null);
        verifyNoInteractions(repository);
    }

    @Test
    void eventHasStableKeySafeLinkAndReason() {
        User recipient = user();
        User actor = user();
        UUID id = UUID.randomUUID();
        service.send(recipient, actor, NotificationType.REQUEST_CLOSED,
                "FREE_TRANSPORT_REQUEST", id, "/details.html?type=free-transport&id=" + id,
                "expired");
        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(repository).save(captor.capture());
        Notification notification = captor.getValue();
        assertEquals(recipient.getId(), notification.getRecipient().getId());
        assertEquals(NotificationType.REQUEST_CLOSED, notification.getType());
        assertEquals("expired", notification.getReasonCode());
        assertEquals(id, notification.getTargetId());
        assertTrue(notification.getEventKey().contains(id.toString()));
    }

    @Test
    void repeatedEventIsIgnored() {
        User recipient = user();
        UUID id = UUID.randomUUID();
        when(repository.existsByEventKey(any())).thenReturn(true);
        service.send(recipient, null, NotificationType.REQUEST_CLOSED,
                "PASSENGER_REQUEST", id, "/details.html?type=trip&id=" + id, "expired");
        verify(repository, never()).save(any());
    }

    private static User user() {
        User user = new User();
        user.setId(UUID.randomUUID());
        return user;
    }
}
