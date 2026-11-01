package kg.attractor.sapargo.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import org.springframework.stereotype.Repository;
import java.time.OffsetDateTime;
import java.util.*;

@Repository
public class FreeTransportModerationRepository {
    private final EntityManager entities;

    public FreeTransportModerationRepository(EntityManager entities) {
        this.entities = entities;
    }

    public Optional<FreeTransport> lockTransport(UUID id) {
        return Optional.ofNullable(entities.find(FreeTransport.class, id, LockModeType.PESSIMISTIC_WRITE));
    }

    public Optional<FreeTransportRequest> findRequest(UUID id) {
        return Optional.ofNullable(entities.find(FreeTransportRequest.class, id));
    }

    public Optional<UUID> findTransportId(UUID id) {
        return entities.createQuery("select r.freeTransport.id from FreeTransportRequest r where r.id = :id", UUID.class)
                .setParameter("id", id)
                .getResultStream().findFirst();
    }

    public void flush() {
        entities.flush();
    }

    public int closePending(UUID id, FreeTransportRequestStatus pending, FreeTransportRequestStatus closed, OffsetDateTime now) {
        return entities.createQuery("""
                update FreeTransportRequest r set r.status = :closed, r.updatedAt = :now
                where r.freeTransport.id = :id and r.status = :pending
                """).setParameter("id", id).setParameter("pending", pending).setParameter("closed", closed)
                .setParameter("now", now).executeUpdate();
    }
}
