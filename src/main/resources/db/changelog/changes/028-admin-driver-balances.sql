--liquibase formatted sql
--changeset dastan:028-admin-driver-balances splitStatements:false
ALTER TABLE balance_operations
    ADD COLUMN created_by_id UUID REFERENCES users(id),
    ADD COLUMN request_id UUID,
    ADD COLUMN corrects_operation_id UUID REFERENCES balance_operations(id),
    ADD CONSTRAINT ck_balance_operation_top_up CHECK (type <> 'TOP_UP' OR amount > 0),
    ADD CONSTRAINT ck_balance_operation_adjustment CHECK (type <> 'ADJUSTMENT' OR amount <> 0),
    ADD CONSTRAINT ck_balance_operation_admin CHECK (
        (created_by_id IS NULL AND request_id IS NULL)
        OR (created_by_id IS NOT NULL AND request_id IS NOT NULL AND type IN ('TOP_UP', 'ADJUSTMENT'))
    ),
    ADD CONSTRAINT ck_balance_operation_correction CHECK (corrects_operation_id IS NULL OR type = 'ADJUSTMENT');

CREATE UNIQUE INDEX uq_balance_operations_request ON balance_operations(request_id) WHERE request_id IS NOT NULL;
CREATE INDEX ix_balance_operations_driver_type ON balance_operations(driver_id, type, created_at DESC);

CREATE FUNCTION forbid_balance_operation_update() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'balance operations are immutable';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_balance_operations_immutable BEFORE UPDATE ON balance_operations
    FOR EACH ROW EXECUTE FUNCTION forbid_balance_operation_update();

ALTER TABLE admin_actions DROP CONSTRAINT ck_admin_actions_action;
ALTER TABLE admin_actions ADD CONSTRAINT ck_admin_actions_action CHECK (action IN ('RESTRICTION_APPLIED', 'RESTRICTION_LIFTED',
    'LISTING_REMOVED', 'ORDER_CANCELLED', 'CATALOG_ITEM_CREATED', 'CATALOG_ITEM_UPDATED', 'CATALOG_ITEM_DELETED',
    'REVIEW_HIDDEN', 'CHAT_VIEWED', 'COMPLAINT_REVIEWED', 'COMPLAINT_CLOSED', 'BALANCE_TOPPED_UP', 'BALANCE_ADJUSTED'));
ALTER TABLE admin_actions DROP CONSTRAINT ck_admin_actions_target;
ALTER TABLE admin_actions ADD CONSTRAINT ck_admin_actions_target CHECK ((target_type = 'RESTRICTION' AND target_kind IS NULL)
    OR (target_type = 'LISTING' AND target_kind IN ('TRIP','CARGO','ANIMALS','PARCEL_ORDER','RIDE_REQUEST','FREE_TRANSPORT'))
    OR (target_type = 'ORDER' AND target_kind IN ('PASSENGER','PARCEL','CARGO','ANIMALS','PARCEL_ORDER','RIDE','FREE_TRANSPORT'))
    OR (target_type = 'CATALOG_ITEM' AND target_kind IN ('SERVICE_TYPE','VEHICLE_TYPE','BODY_TYPE','PARCEL_CATEGORY','ANIMAL_TYPE'))
    OR (target_type = 'REVIEW' AND target_kind IS NULL)
    OR (target_type = 'COMPLAINT' AND target_kind = 'COMPLAINT')
    OR (target_type = 'BALANCE_OPERATION' AND target_kind IN ('TOP_UP','ADJUSTMENT')));
