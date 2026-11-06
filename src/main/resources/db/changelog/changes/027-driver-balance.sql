--liquibase formatted sql
--changeset yan:027-driver-balance
CREATE TABLE driver_balances (
    driver_id UUID PRIMARY KEY REFERENCES users(id),
    amount NUMERIC(19,2) NOT NULL DEFAULT 0
);

INSERT INTO driver_balances(driver_id)
SELECT DISTINCT ur.user_id FROM user_roles ur JOIN roles r ON r.id = ur.role_id
WHERE r.role_name = 'DRIVER';

CREATE TABLE balance_operations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id UUID NOT NULL REFERENCES driver_balances(driver_id),
    type VARCHAR(20) NOT NULL CHECK (type IN ('TOP_UP', 'COMMISSION', 'ADJUSTMENT', 'REFUND')),
    amount NUMERIC(19,2) NOT NULL,
    balance_after NUMERIC(19,2) NOT NULL,
    reason VARCHAR(1000) NOT NULL CHECK (length(trim(reason)) > 0),
    order_type VARCHAR(20),
    order_id UUID,
    order_link VARCHAR(255),
    order_amount NUMERIC(19,2) CHECK (order_amount >= 0),
    commission_percent NUMERIC(5,2) CHECK (commission_percent BETWEEN 0 AND 100),
    commission_enabled BOOLEAN,
    commission_scope VARCHAR(20),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_balance_operation_order CHECK (
        (order_type IS NULL AND order_id IS NULL)
        OR (order_id IS NOT NULL AND order_type IN ('PASSENGER','PARCEL','CARGO','ANIMALS','PARCEL_ORDER','RIDE','FREE_TRANSPORT'))
    ),
    CONSTRAINT ck_balance_operation_commission CHECK (type <> 'COMMISSION' OR
        (amount <= 0 AND order_id IS NOT NULL AND order_type IS NOT NULL AND order_link IS NOT NULL
         AND commission_percent IS NOT NULL AND commission_enabled IS NOT NULL))
);

CREATE UNIQUE INDEX uq_balance_order_commission ON balance_operations(order_type, order_id)
WHERE type = 'COMMISSION';
CREATE INDEX ix_balance_operations_driver ON balance_operations(driver_id, created_at DESC, id DESC);
