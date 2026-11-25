package kg.attractor.sapargo.models;

import jakarta.persistence.*;
import kg.attractor.sapargo.models.enums.NotificationRole;
import lombok.Getter;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.Subselect;

import java.time.OffsetDateTime;
import java.util.UUID;

@Getter
@Entity
@Immutable
@Subselect("select id, inbox_role, request_kind, public_id, route_from, route_to, action_until from notification_inbox")
public class NotificationContext {
    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    private NotificationRole inboxRole;

    private String requestKind;
    private String publicId;
    private String routeFrom;
    private String routeTo;
    private OffsetDateTime actionUntil;
}
