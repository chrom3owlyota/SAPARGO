package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.AdminActionResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.models.AdminAction;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.AdminActionType;
import kg.attractor.sapargo.models.enums.AdminTargetType;
import kg.attractor.sapargo.repository.AdminActionRepository;
import kg.attractor.sapargo.service.AdminActionService;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static kg.attractor.sapargo.service.impl.OfferMapper.pageRequest;
import static kg.attractor.sapargo.service.impl.OfferMapper.toBishkek;
import static kg.attractor.sapargo.service.impl.OfferMapper.toPage;
import static kg.attractor.sapargo.service.impl.OfferMapper.toSummary;

@Service
@Transactional(readOnly = true)
public class AdminActionServiceImpl implements AdminActionService {
    private final AdminActionRepository actions;
    private final ObjectMapper mapper;

    public AdminActionServiceImpl(AdminActionRepository actions, ObjectMapper mapper) {
        this.actions = actions;
        this.mapper = mapper;
    }

    @Override
    public java.util.Optional<AdminAction> findOrderCancellation(kg.attractor.sapargo.models.enums.OrderType type, UUID id) {
        return actions.findFirstByActionAndTargetTypeAndTargetKindAndTargetId(AdminActionType.ORDER_CANCELLED,
                AdminTargetType.ORDER, type.name(), id);
    }

    @Override
    @Transactional
    public AdminAction record(User admin, AdminActionType action, AdminTargetType targetType, String targetKind,
                              UUID targetId, UUID userId, String reason, Map<String, ?> changes) {
        AdminAction entry = new AdminAction();
        entry.setAdmin(admin);
        entry.setAction(action);
        entry.setTargetType(targetType);
        entry.setTargetKind(targetKind);
        entry.setTargetId(targetId);
        entry.setUserId(userId);
        entry.setReason(reason);
        entry.setChanges(mapper.writeValueAsString(changes));
        return actions.saveAndFlush(entry);
    }

    @Override
    public PageResponse<AdminActionResponse> search(UUID adminId, AdminActionType action, AdminTargetType targetType,
                                                    String targetKind, UUID targetId, UUID userId, int page, int size) {
        Specification<AdminAction> filter = Specification.unrestricted();
        if (adminId != null) filter = filter.and((root, query, cb) -> cb.equal(root.get("admin").get("id"), adminId));
        if (action != null) filter = filter.and((root, query, cb) -> cb.equal(root.get("action"), action));
        if (targetType != null) filter = filter.and((root, query, cb) -> cb.equal(root.get("targetType"), targetType));
        if (targetKind != null) filter = filter.and((root, query, cb) -> cb.equal(root.get("targetKind"), targetKind));
        if (targetId != null) filter = filter.and((root, query, cb) -> cb.equal(root.get("targetId"), targetId));
        if (userId != null) filter = filter.and((root, query, cb) -> cb.equal(root.get("userId"), userId));
        return toPage(actions.findAll(filter, pageRequest(page, size)), this::toResponse);
    }

    @Override
    public List<AdminActionResponse> forTarget(AdminTargetType targetType, String targetKind, UUID targetId) {
        return actions.findByTargetTypeAndTargetKindAndTargetIdOrderByCreatedAtAscIdAsc(targetType, targetKind, targetId)
                .stream().map(this::toResponse).toList();
    }

    @Override
    public AdminActionResponse toResponse(AdminAction action) {
        return new AdminActionResponse(action.getId(), toSummary(action.getAdmin()), action.getAction(),
                action.getTargetType(), action.getTargetKind(), action.getTargetId(), action.getUserId(),
                action.getReason(), mapper.readTree(action.getChanges()), toBishkek(action.getCreatedAt()));
    }
}
