--liquibase formatted sql
--changeset yan:026-integrated-moderation
ALTER TABLE admin_actions DROP CONSTRAINT ck_admin_actions_action;
ALTER TABLE admin_actions ADD CONSTRAINT ck_admin_actions_action CHECK (action IN ('RESTRICTION_APPLIED', 'RESTRICTION_LIFTED', 'LISTING_REMOVED', 'ORDER_CANCELLED', 'CATALOG_ITEM_CREATED', 'CATALOG_ITEM_UPDATED', 'CATALOG_ITEM_DELETED', 'REVIEW_HIDDEN', 'CHAT_VIEWED', 'COMPLAINT_REVIEWED', 'COMPLAINT_CLOSED'));
ALTER TABLE admin_actions DROP CONSTRAINT ck_admin_actions_target;
ALTER TABLE admin_actions ADD CONSTRAINT ck_admin_actions_target CHECK ((target_type = 'RESTRICTION' AND target_kind IS NULL)
    OR (target_type = 'LISTING' AND target_kind IN ('TRIP','CARGO','ANIMALS','PARCEL_ORDER','RIDE_REQUEST','FREE_TRANSPORT'))
    OR (target_type = 'ORDER' AND target_kind IN ('PASSENGER','PARCEL','CARGO','ANIMALS','PARCEL_ORDER','RIDE','FREE_TRANSPORT'))
    OR (target_type = 'CATALOG_ITEM' AND target_kind IN ('SERVICE_TYPE','VEHICLE_TYPE','BODY_TYPE','PARCEL_CATEGORY','ANIMAL_TYPE'))
    OR (target_type = 'REVIEW' AND target_kind IS NULL)
    OR (target_type = 'COMPLAINT' AND target_kind = 'COMPLAINT'));
ALTER TABLE notifications DROP CONSTRAINT ck_notifications_type;
ALTER TABLE notifications ADD CONSTRAINT ck_notifications_type CHECK (
  (type IN ('CARGO_OFFER_RECEIVED','CARGO_OFFER_ACCEPTED','CARGO_OFFER_NOT_SELECTED')
    AND cargo_request_id IS NOT NULL AND cargo_offer_id IS NOT NULL AND admin_action_id IS NULL)
  OR (type IN ('ACCOUNT_RESTRICTED','ACCOUNT_RESTRICTION_LIFTED')
    AND admin_action_id IS NOT NULL AND restriction_id IS NOT NULL)
  OR (type IN ('LISTING_REMOVED','ORDER_CANCELLED_BY_ADMIN','REVIEW_HIDDEN','COMPLAINT_RESOLVED')
    AND admin_action_id IS NOT NULL AND link IS NOT NULL)
  OR (type IN ('REQUEST_RECEIVED','PRICE_OFFERED','REQUEST_ACCEPTED','REQUEST_REJECTED',
               'OFFER_RECEIVED','OFFER_ACCEPTED','OFFER_NOT_SELECTED',
               'ORDER_CANCELLED','ORDER_COMPLETED','REQUEST_CLOSED')
    AND target_type IS NOT NULL AND target_id IS NOT NULL AND link IS NOT NULL
    AND event_key IS NOT NULL)
);
