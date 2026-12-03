package kg.attractor.sapargo.repository;

import jakarta.persistence.LockModeType;
import kg.attractor.sapargo.models.CatalogItem;
import kg.attractor.sapargo.models.enums.CatalogKind;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CatalogItemRepository extends JpaRepository<CatalogItem, UUID> {
    @EntityGraph(attributePaths = "updatedBy")
    List<CatalogItem> findAllByOrderByKindAscSortOrderAscCodeAsc();

    @EntityGraph(attributePaths = "updatedBy")
    List<CatalogItem> findByKindOrderBySortOrderAscCodeAsc(CatalogKind kind);

    List<CatalogItem> findByKindAndActiveTrueOrderBySortOrderAscCodeAsc(CatalogKind kind);

    boolean existsByKindAndCodeAndActiveTrue(CatalogKind kind, String code);

    boolean existsByKindAndCode(CatalogKind kind, String code);

    Optional<CatalogItem> findByKindAndCode(CatalogKind kind, String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CatalogItem c where c.id = :id")
    Optional<CatalogItem> findByIdForUpdate(@Param("id") UUID id);
}
