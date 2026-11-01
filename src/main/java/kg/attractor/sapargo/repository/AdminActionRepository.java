package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.models.AdminAction;
import kg.attractor.sapargo.models.enums.AdminActionType;
import kg.attractor.sapargo.models.enums.AdminTargetType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AdminActionRepository extends JpaRepository<AdminAction, UUID>, JpaSpecificationExecutor<AdminAction> {
    @Override
    @EntityGraph(attributePaths = "admin")
    Page<AdminAction> findAll(Specification<AdminAction> specification, Pageable pageable);

    @EntityGraph(attributePaths = "admin")
    List<AdminAction> findByTargetTypeAndTargetKindAndTargetIdOrderByCreatedAtAscIdAsc(
            AdminTargetType targetType, String targetKind, UUID targetId);

    Optional<AdminAction> findFirstByActionAndTargetTypeAndTargetKindAndTargetId(
            AdminActionType action, AdminTargetType targetType, String targetKind, UUID targetId);
}
