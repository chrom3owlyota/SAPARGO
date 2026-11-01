package kg.attractor.sapargo.service;

import jakarta.persistence.EntityManager;
import kg.attractor.sapargo.dto.StatusHistoryResponse;
import kg.attractor.sapargo.repository.StatusHistoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import static kg.attractor.sapargo.service.impl.OfferMapper.toBishkek;

@Service
@Transactional(readOnly = true)
public class StatusHistoryService {
    private final StatusHistoryRepository history;
    private final EntityManager entities;

    public StatusHistoryService(StatusHistoryRepository history, EntityManager entities) {
        this.history = history;
        this.entities = entities;
    }

    @Transactional
    public void attachAdminAction(UUID actionId) {
        history.attachAdminAction(actionId);
    }

    @Transactional
    public void flush() {
        entities.flush();
    }

    public List<StatusHistoryResponse> find(Map<String, UUID> targets) {
        return history.find(targets).stream().map(entry -> new StatusHistoryResponse(entry.entityType(),
                entry.entityId(), entry.status(), toBishkek(entry.changedAt()), entry.adminActionId() != null,
                entry.adminActionId() == null ? null : entry.reason())).toList();
    }
}
