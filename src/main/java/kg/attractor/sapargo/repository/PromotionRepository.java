package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.dto.PromotionResponse;
import kg.attractor.sapargo.dto.PromotionTariff;
import kg.attractor.sapargo.models.enums.ListingType;
import kg.attractor.sapargo.models.enums.PromotionKind;
import kg.attractor.sapargo.models.enums.PromotionStatus;
import org.springframework.jdbc.core.DataClassRowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class PromotionRepository {
    private static final String DETAILS = """
            select p.id, p.listing_type, p.listing_id, owner.name as owner_name, p.kind, p.price, p.status,
                   p.created_at, p.demo_paid_at, p.starts_at, p.ends_at, a.name as activated_by,
                   p.disabled_at, d.name as disabled_by
            from promotion_history p join users owner on owner.id = p.owner_id
            left join users a on a.id = p.activated_by left join users d on d.id = p.disabled_by
            """;
    private static final DataClassRowMapper<PromotionResponse> ROW = new DataClassRowMapper<>(PromotionResponse.class);
    private final JdbcClient jdbc;

    public PromotionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<PromotionTariff> tariffs() {
        return jdbc.sql("select kind, price from promotion_tariffs order by kind").query(PromotionTariff.class).list();
    }

    public BigDecimal price(PromotionKind kind) {
        return jdbc.sql("select price from promotion_tariffs where kind = ?").param(kind.name()).query(BigDecimal.class).single();
    }

    public void changePrice(PromotionKind kind, BigDecimal price) {
        jdbc.sql("update promotion_tariffs set price = ? where kind = ?").params(price, kind.name()).update();
    }

    public Optional<PromotionResponse> find(UUID id) {
        return jdbc.sql(DETAILS + " where p.id = ?").param(id).query(ROW).optional();
    }

    public List<PromotionResponse> forListing(ListingType type, UUID id) {
        return jdbc.sql(DETAILS + " where p.listing_type = ? and p.listing_id = ? order by p.created_at desc, p.id desc")
                .params(type.name(), id).query(ROW).list();
    }

    private JdbcClient.StatementSpec filtered(String select, String suffix, PromotionKind kind, PromotionStatus status) {
        return jdbc.sql(select + """
                 where p.kind = coalesce(:kind, p.kind) and p.status = coalesce(:status, p.status)
                """ + suffix)
                .param("kind", kind == null ? null : kind.name(), java.sql.Types.VARCHAR)
                .param("status", status == null ? null : status.name(), java.sql.Types.VARCHAR);
    }

    public List<PromotionResponse> queue(PromotionKind kind, PromotionStatus status, int size, long offset) {
        return filtered(DETAILS, " order by p.created_at desc, p.id desc limit :size offset :offset", kind, status)
                .param("size", size).param("offset", offset).query(ROW).list();
    }

    public long count(PromotionKind kind, PromotionStatus status) {
        return filtered("select count(*) from promotion_history p ", "", kind, status).query(Long.class).single();
    }

    public List<Effect> active(ListingType type, Collection<UUID> ids) {
        if (ids.isEmpty()) return List.of();
        return jdbc.sql("""
                select listing_id, kind, ends_at from promotion_history
                where listing_type = :type and listing_id in (:ids) and status = 'ACTIVE' order by kind
                """).param("type", type.name()).param("ids", ids).query(Effect.class).list();
    }

    public boolean inUse(ListingType type, UUID id, PromotionKind kind) {
        return jdbc.sql("""
                select exists(select 1 from promotion_history where listing_type = ? and listing_id = ? and kind = ?
                and status in ('ACTIVE','AWAITING_PAYMENT','AWAITING_ACTIVATION'))
                """).params(type.name(), id, kind.name()).query(Boolean.class).single();
    }

    public UUID create(ListingType type, UUID listingId, UUID ownerId, PromotionKind kind, BigDecimal price) {
        return jdbc.sql("""
                insert into listing_promotions(listing_type, listing_id, owner_id, kind, price)
                values (?, ?, ?, ?, ?) returning id
                """).params(type.name(), listingId, ownerId, kind.name(), price).query(UUID.class).single();
    }

    public void markPaid(UUID id) {
        jdbc.sql("update listing_promotions set demo_paid_at = current_timestamp where id = ?").param(id).update();
    }

    public void activate(UUID id, UUID admin) {
        jdbc.sql("""
                update listing_promotions set activated_by = ?, starts_at = current_timestamp,
                ends_at = current_timestamp + interval '24 hours' where id = ?
                """).params(admin, id).update();
    }

    public void disable(UUID id, UUID admin) {
        jdbc.sql("update listing_promotions set disabled_by = ?, disabled_at = current_timestamp where id = ?")
                .params(admin, id).update();
    }

    public void disableForListing(ListingType type, UUID id, UUID admin) {
        jdbc.sql("""
                update listing_promotions set disabled_by = ?, disabled_at = current_timestamp
                where listing_type = ? and listing_id = ? and disabled_at is null and (ends_at is null or ends_at > current_timestamp)
                """).params(admin, type.name(), id).update();
    }

    public record Effect(UUID listingId, PromotionKind kind, OffsetDateTime endsAt) { }
}
