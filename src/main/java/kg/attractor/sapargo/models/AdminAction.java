package kg.attractor.sapargo.models;

import jakarta.persistence.*;
import kg.attractor.sapargo.models.enums.AdminActionType;
import kg.attractor.sapargo.models.enums.AdminTargetType;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "admin_actions")
public class AdminAction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "admin_id", nullable = false)
    private User admin;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private AdminActionType action;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 30)
    private AdminTargetType targetType;

    @Column(name = "target_kind", length = 30)
    private String targetKind;

    @Column(name = "target_id", nullable = false)
    private UUID targetId;

    @Column(name = "user_id")
    private UUID userId;

    @Column(nullable = false, length = 1000)
    private String reason;

    @Column(nullable = false, columnDefinition = "text")
    private String changes;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
