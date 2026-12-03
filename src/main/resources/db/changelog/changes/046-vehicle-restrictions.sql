--liquibase formatted sql
--changeset sapargo:046-vehicle-restrictions
ALTER TABLE vehicles
    ADD COLUMN restricted_at timestamptz,
    ADD COLUMN restricted_by_id uuid REFERENCES users(id),
    ADD COLUMN restriction_reason varchar(1000),
    ADD CONSTRAINT ck_vehicles_restriction CHECK (
        (restricted_at IS NULL AND restricted_by_id IS NULL AND restriction_reason IS NULL)
        OR (restricted_at IS NOT NULL AND restricted_by_id IS NOT NULL AND length(btrim(restriction_reason)) > 0)
    );
CREATE INDEX idx_vehicles_license_plate ON vehicles (lower(license_plate));

--changeset sapargo:046-admin-actions-vehicles
ALTER TABLE admin_actions DROP CONSTRAINT ck_admin_actions_action;
ALTER TABLE admin_actions ADD CONSTRAINT ck_admin_actions_action CHECK (action IN ('RESTRICTION_APPLIED','RESTRICTION_LIFTED',
    'LISTING_REMOVED','ORDER_CANCELLED','CATALOG_ITEM_CREATED','CATALOG_ITEM_UPDATED','CATALOG_ITEM_DELETED',
    'REVIEW_HIDDEN','CHAT_VIEWED','COMPLAINT_REVIEWED','COMPLAINT_CLOSED','BALANCE_TOPPED_UP','BALANCE_ADJUSTED',
    'PROMOTION_TARIFF_CHANGED','PROMOTION_DISABLED','VEHICLE_RESTRICTED','VEHICLE_RESTRICTION_LIFTED'));
ALTER TABLE admin_actions DROP CONSTRAINT ck_admin_actions_target;
ALTER TABLE admin_actions ADD CONSTRAINT ck_admin_actions_target CHECK ((target_type = 'RESTRICTION' AND target_kind IS NULL)
    OR (target_type = 'LISTING' AND target_kind IN ('TRIP','CARGO','ANIMALS','PARCEL_ORDER','RIDE_REQUEST','FREE_TRANSPORT'))
    OR (target_type = 'ORDER' AND target_kind IN ('PASSENGER','PARCEL','CARGO','ANIMALS','PARCEL_ORDER','RIDE','FREE_TRANSPORT'))
    OR (target_type = 'CATALOG_ITEM' AND target_kind IN ('SERVICE_TYPE','SERVICE_CATEGORY','VEHICLE_TYPE','BODY_TYPE','PARCEL_CATEGORY','ANIMAL_TYPE'))
    OR (target_type = 'REVIEW' AND target_kind IS NULL) OR (target_type = 'COMPLAINT' AND target_kind = 'COMPLAINT')
    OR (target_type = 'BALANCE_OPERATION' AND target_kind IN ('TOP_UP','ADJUSTMENT','SERVICE_PAYMENT'))
    OR (target_type IN ('PROMOTION','PROMOTION_TARIFF') AND target_kind IN ('BOOST','HIGHLIGHT','URGENT'))
    OR (target_type = 'VEHICLE' AND target_kind IS NULL));
