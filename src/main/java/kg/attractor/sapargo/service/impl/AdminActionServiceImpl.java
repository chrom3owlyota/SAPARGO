package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.AdminActionResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.models.AdminAction;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.AdminActionType;
import kg.attractor.sapargo.models.enums.AdminTargetType;
import kg.attractor.sapargo.repository.AdminActionRepository;
import kg.attractor.sapargo.repository.UserRepository;
import kg.attractor.sapargo.service.AdminActionService;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
    private final UserRepository users;

    public AdminActionServiceImpl(AdminActionRepository actions, ObjectMapper mapper, UserRepository users) {
        this.actions = actions;
        this.mapper = mapper;
        this.users = users;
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
        Page<AdminAction> found = actions.findAll(filter, pageRequest(page, size));
        Map<UUID, User> owners = owners(found.getContent());
        return toPage(found, entry -> toResponse(entry, owners.get(entry.getUserId())));
    }

    @Override
    public List<AdminActionResponse> forTarget(AdminTargetType targetType, String targetKind, UUID targetId) {
        List<AdminAction> found = actions.findByTargetTypeAndTargetKindAndTargetIdOrderByCreatedAtAscIdAsc(
                targetType, targetKind, targetId);
        Map<UUID, User> owners = owners(found);
        return found.stream().map(entry -> toResponse(entry, owners.get(entry.getUserId()))).toList();
    }

    @Override
    public AdminActionResponse toResponse(AdminAction action) {
        User owner = action.getUserId() == null ? null : users.findById(action.getUserId()).orElse(null);
        return toResponse(action, owner);
    }

    private AdminActionResponse toResponse(AdminAction action, User owner) {
        return new AdminActionResponse(action.getId(), toSummary(action.getAdmin()), action.getAction(),
                action.getTargetType(), action.getTargetKind(), action.getTargetId(), action.getUserId(),
                owner == null ? null : toSummary(owner), action.getReason(), mapper.readTree(action.getChanges()),
                toBishkek(action.getCreatedAt()));
    }

    private Map<UUID, User> owners(List<AdminAction> list) {
        List<UUID> ids = list.stream().map(AdminAction::getUserId).filter(Objects::nonNull).distinct().toList();
        Map<UUID, User> result = new HashMap<>();
        for (User user : users.findAllById(ids)) {
            result.put(user.getId(), user);
        }
        return result;
    }
}