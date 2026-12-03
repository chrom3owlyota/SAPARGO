package kg.attractor.sapargo.repository;

import jakarta.persistence.EntityManager;
import kg.attractor.sapargo.dto.PopularDirectionCount;
import kg.attractor.sapargo.models.enums.PassengerRequestStatus;
import kg.attractor.sapargo.models.enums.RideRequestStatus;
import kg.attractor.sapargo.models.enums.TripStatus;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;

@Repository
public class PopularDirectionsRepository {
    private static final String TRIPS = """
            select new kg.attractor.sapargo.dto.PopularDirectionCount(
                t.from.localityKey, max(coalesce(t.from.localityName, t.from.label)),
                t.to.localityKey, max(coalesce(t.to.localityName, t.to.label)), count(t))
            from Trip t
            where t.status = :status and t.departureAt > :now and t.removedAt is null
              and t.vehicle.restrictedAt is null
              and t.offeredSeats > (select count(p) from PassengerRequest p
                  where p.trip = t and p.status = :confirmed)
              and t.from.localityKey is not null and trim(t.from.localityKey) <> ''
              and t.to.localityKey is not null and trim(t.to.localityKey) <> ''
              and not exists (select r.id from UserRestriction r where r.user = t.driver
                  and r.liftedAt is null and (r.endsAt is null or r.endsAt > current_timestamp))
            group by t.from.localityKey, t.to.localityKey
            order by count(t) desc, t.from.localityKey, t.to.localityKey
            """;
    private static final String RIDES = """
            select new kg.attractor.sapargo.dto.PopularDirectionCount(
                r.from.localityKey, max(coalesce(r.from.localityName, r.from.label)),
                r.to.localityKey, max(coalesce(r.to.localityName, r.to.label)), count(r))
            from RideRequest r
            where r.status = :status and r.departureAt > :now and r.removedAt is null
              and r.from.localityKey is not null and trim(r.from.localityKey) <> ''
              and r.to.localityKey is not null and trim(r.to.localityKey) <> ''
              and not exists (select x.id from UserRestriction x where x.user = r.passenger
                  and x.liftedAt is null and (x.endsAt is null or x.endsAt > current_timestamp))
            group by r.from.localityKey, r.to.localityKey
            order by count(r) desc, r.from.localityKey, r.to.localityKey
            """;

    private final EntityManager entityManager;

    public PopularDirectionsRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public List<PopularDirectionCount> find(String role, OffsetDateTime now, int limit) {
        boolean driver = role.equals("driver");
        var query = entityManager.createQuery(driver ? RIDES : TRIPS, PopularDirectionCount.class)
                .setParameter("status", driver ? RideRequestStatus.OPEN : TripStatus.PUBLISHED)
                .setParameter("now", now)
                .setMaxResults(limit);
        if (!driver) query.setParameter("confirmed", PassengerRequestStatus.CONFIRMED);
        return query.getResultList();
    }
}
