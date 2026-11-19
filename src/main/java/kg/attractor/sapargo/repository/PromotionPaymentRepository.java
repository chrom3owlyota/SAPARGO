package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.dto.*;
import org.springframework.jdbc.core.DataClassRowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class PromotionPaymentRepository {
    private static final String COLUMNS = "id, promotion_id, owner_id, request_id, method, outcome, amount, created_at, paid_at, starts_at, ends_at, balance_operation_id, balance_after, requested_outcome, failure_code, legacy";
    private static final DataClassRowMapper<PromotionPaymentResponse> ROW = new DataClassRowMapper<>(PromotionPaymentResponse.class);
    private final JdbcClient jdbc;
    public PromotionPaymentRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    // The same key is serialized even if it is retried against another promotion or payment method.
    public void lockRequest(UUID requestId) {
        jdbc.sql("select pg_advisory_xact_lock(hashtextextended(cast(? as text), 0))")
                .param(requestId).query(rs -> { });
    }
    public Optional<PromotionPaymentResponse> byRequest(UUID requestId) {
        return jdbc.sql("select " + COLUMNS + " from promotion_payments where request_id = ?")
                .param(requestId).query(ROW).optional();
    }
    public List<PromotionPaymentResponse> history(UUID promotionId, int size, long offset) {
        return jdbc.sql("select " + COLUMNS + " from promotion_payments where promotion_id = ? order by created_at desc, id desc limit ? offset ?")
                .params(promotionId, size, offset).query(ROW).list();
    }
    public long count(UUID promotionId) {
        return jdbc.sql("select count(*) from promotion_payments where promotion_id = ?").param(promotionId).query(Long.class).single();
    }
    public PromotionPaymentResponse insert(PromotionResponse promotion, UUID owner, PromotionPaymentRequest request,
                                           UUID operationId, BigDecimal balanceAfter) {
        return insert(promotion, owner, request, operationId, balanceAfter, null);
    }
    public PromotionPaymentResponse insufficient(PromotionResponse promotion, UUID owner, PromotionPaymentRequest request) {
        return insert(promotion, owner, request, null, null, "promotion_insufficient_balance");
    }
    private PromotionPaymentResponse insert(PromotionResponse promotion, UUID owner, PromotionPaymentRequest request,
                                            UUID operationId, BigDecimal balanceAfter, String failureCode) {
        boolean success = request.outcome() == kg.attractor.sapargo.models.enums.PromotionPaymentOutcome.SUCCESS && failureCode == null;
        return jdbc.sql("""
                insert into promotion_payments(promotion_id, owner_id, request_id, method, outcome, amount,
                    paid_at, starts_at, ends_at, balance_operation_id, balance_after, requested_outcome, failure_code)
                values (:promotion, :owner, :request, :method, :outcome, :amount, :paid, :start, :end, :operation, :balance, :requested, :failure)
                returning
                """ + COLUMNS)
                .param("promotion", promotion.id()).param("owner", owner).param("request", request.requestId())
                .param("method", request.method().name()).param("outcome", success ? "SUCCESS" : "FAILED").param("requested", request.outcome().name()).param("failure", failureCode)
                .param("amount", promotion.price()).param("paid", success ? promotion.demoPaidAt() : null)
                .param("start", success ? promotion.startsAt() : null).param("end", success ? promotion.endsAt() : null)
                .param("operation", operationId).param("balance", balanceAfter).query(ROW).single();
    }
}
