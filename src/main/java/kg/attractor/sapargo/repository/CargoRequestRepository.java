package kg.attractor.sapargo.repository;

import jakarta.persistence.LockModeType;
import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.enums.CargoRequestStatus;
import kg.attractor.sapargo.models.enums.CargoRequestKind;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CargoRequestRepository extends JpaRepository<CargoRequest, UUID> {

    @EntityGraph(attributePaths = "client")
    List<CargoRequest> findAllByOrderByIdDesc();

    @EntityGraph(attributePaths = "client")
    @Query("""
        select c from CargoRequest c
        where c.status = :status and c.departureAt > :now
          and c.from.localityKey = coalesce(:fromKey, c.from.localityKey)
          and c.to.localityKey = coalesce(:toKey, c.to.localityKey)
          and (:filterDate = false or (c.departureAt >= :dateFrom and c.departureAt < :dateTo))
          and c.vehicleType = coalesce(:vehicleType, c.vehicleType)
          and c.requestType = :requestType
          and (:maxPrice is null or (c.budget is null or c.budget <= :maxPrice))
          and (coalesce(:serviceCategory, '') = '' or c.serviceCategory = :serviceCategory)
          and c.removedAt is null and not exists (select r.id from UserRestriction r where r.user = c.client
            and r.liftedAt is null and (r.endsAt is null or r.endsAt > current_timestamp))
        """)
    Page<CargoRequest> search(@Param("status") CargoRequestStatus status, @Param("now") OffsetDateTime now,
                              @Param("fromKey") String fromKey, @Param("toKey") String toKey,
                              @Param("filterDate") boolean filterDate, @Param("dateFrom") OffsetDateTime dateFrom,
                              @Param("dateTo") OffsetDateTime dateTo, @Param("vehicleType") String vehicleType,
                              @Param("requestType") CargoRequestKind requestType, @Param("maxPrice") BigDecimal maxPrice,
                              @Param("serviceCategory") String serviceCategory, Pageable pageable);

    default Page<CargoRequest> search(CargoRequestStatus status, OffsetDateTime now, String fromKey, String toKey,
            boolean filterDate, OffsetDateTime dateFrom, OffsetDateTime dateTo, String vehicleType,
            CargoRequestKind requestType, Pageable pageable) {
        return search(status, now, fromKey, toKey, filterDate, dateFrom, dateTo, vehicleType, requestType, null, null,
                pageable);
    }

    @EntityGraph(attributePaths = "client")
    @Query("""
        select c from CargoRequest c
        where c.status = :status and c.departureAt > :now
          and c.departureAt >= :dateFrom and c.departureAt < :dateTo
          and c.from.localityKey = :fromKey and c.to.localityKey = :toKey
          and c.vehicleType = :vehicleType and c.requestType = :requestType and c.client.id <> :driverId
          and c.removedAt is null and not exists (select r.id from UserRestriction r where r.user = c.client
            and r.liftedAt is null and (r.endsAt is null or r.endsAt > current_timestamp))
        order by c.departureAt asc, c.id asc
        """)
    List<CargoRequest> findTripMatches(@Param("status") CargoRequestStatus status, @Param("now") OffsetDateTime now,
                                       @Param("dateFrom") OffsetDateTime dateFrom, @Param("dateTo") OffsetDateTime dateTo,
                                       @Param("fromKey") String fromKey, @Param("toKey") String toKey,
                                       @Param("vehicleType") String vehicleType,
                                       @Param("requestType") CargoRequestKind requestType,
                                       @Param("driverId") UUID driverId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from CargoRequest t where t.id = :id")
    Optional<CargoRequest> findByIdForUpdate(@Param("id") UUID id);

    @EntityGraph(attributePaths = "client")
    Page<CargoRequest> findByClient_Id(UUID ownerId, Pageable pageable);

    @EntityGraph(attributePaths = "client")
    @Query(value = """
        select c from CargoRequest c
        where c.client.id = :clientId
          and (c.status = :selected or (c.status = :open and c.departureAt > :now))
        """, countQuery = """
        select count(c) from CargoRequest c
        where c.client.id = :clientId
          and (c.status = :selected or (c.status = :open and c.departureAt > :now))
        """)
    Page<CargoRequest> findActiveByClient(@Param("clientId") UUID clientId, @Param("open") CargoRequestStatus open,
                                          @Param("selected") CargoRequestStatus selected, @Param("now") OffsetDateTime now, Pageable pageable);

    @EntityGraph(attributePaths = "client")
    @Query(value = """
        select c from CargoRequest c
        where c.client.id = :clientId
          and not (c.status = :selected or (c.status = :open and c.departureAt > :now))
        """, countQuery = """
        select count(c) from CargoRequest c
        where c.client.id = :clientId
          and not (c.status = :selected or (c.status = :open and c.departureAt > :now))
        """)
    Page<CargoRequest> findHistoryByClient(@Param("clientId") UUID clientId, @Param("open") CargoRequestStatus open,
                                           @Param("selected") CargoRequestStatus selected, @Param("now") OffsetDateTime now, Pageable pageable);


    @EntityGraph(attributePaths = "client")
    @Query(value = "select c from CargoRequest c where c.client.id = :clientId and c.requestType = :requestType",
            countQuery = "select count(c) from CargoRequest c where c.client.id = :clientId and c.requestType = :requestType")
    Page<CargoRequest> findByClientAndRequestType(@Param("clientId") UUID clientId,
                                                  @Param("requestType") CargoRequestKind requestType, Pageable pageable);

    long countByClient_IdAndStatus(UUID clientId, CargoRequestStatus status);
}
