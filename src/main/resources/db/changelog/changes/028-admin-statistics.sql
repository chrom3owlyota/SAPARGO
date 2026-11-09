--liquibase formatted sql
--changeset yaguzov:028-admin-statistics
-- Statistics use the original status transition, not a later edit timestamp.
CREATE INDEX ix_status_history_statistics ON status_history(entity_type, entity_id, status, changed_at)
WHERE status IN ('COMPLETED', 'CANCELLED');
CREATE INDEX ix_commission_statistics ON balance_operations(created_at)
WHERE type = 'COMMISSION';
