--liquibase formatted sql
--changeset yan:024-complaints
--validCheckSum: 9:5dbee718b82043281fdb59b65fb621d9
create table complaints (
    id uuid primary key,
    order_type varchar(20) not null check (order_type in ('PASSENGER','PARCEL','CARGO','ANIMALS','PARCEL_ORDER','RIDE','FREE_TRANSPORT')),
    order_id uuid not null,
    author_id uuid not null references users(id),
    subject_id uuid not null references users(id),
    reason varchar(20) not null check (reason in ('NO_SHOW','AGREEMENT','PAYMENT','BEHAVIOR','OTHER')),
    description varchar(1000) not null check (length(trim(description)) > 0),
    status varchar(20) not null check (status in ('NEW','IN_REVIEW','CLOSED')),
    result varchar(20) check (result in ('UPHELD','REJECTED')),
    explanation varchar(1000),
    resolved_by_id uuid references users(id),
    resolved_at timestamptz,
    created_at timestamptz not null,
    check (author_id <> subject_id),
    check ((status = 'CLOSED' and result is not null and explanation is not null and length(trim(explanation)) > 0
                and resolved_by_id is not null and resolved_at is not null)
        or (status <> 'CLOSED' and result is null and explanation is null and resolved_by_id is null and resolved_at is null))
);
create unique index uq_complaints_open on complaints(author_id, order_type, order_id) where status <> 'CLOSED';
create index idx_complaints_author on complaints(author_id, created_at desc);
create index idx_complaints_queue on complaints(created_at desc, id desc);
alter table photos add column complaint_id uuid references complaints(id) on delete cascade;
create index idx_photos_complaint on photos(complaint_id) where complaint_id is not null;
alter table photos drop constraint ck_photos_single_owner;
alter table photos add constraint ck_photos_single_owner check
    (num_nonnulls(profile_owner_id, vehicle_id, cargo_request_id, parcel_order_id, parcel_request_id, complaint_id) = 1);
alter table admin_actions drop constraint ck_admin_actions_action;
alter table admin_actions add constraint ck_admin_actions_action check (action IN ('RESTRICTION_APPLIED', 'RESTRICTION_LIFTED', 'LISTING_REMOVED', 'ORDER_CANCELLED', 'COMPLAINT_REVIEWED', 'COMPLAINT_CLOSED', 'CHAT_VIEWED', 'CATALOG_ITEM_CREATED', 'CATALOG_ITEM_UPDATED', 'CATALOG_ITEM_DELETED', 'REVIEW_HIDDEN'));
alter table admin_actions drop constraint ck_admin_actions_target;
alter table admin_actions add constraint ck_admin_actions_target check (
    (target_type = 'COMPLAINT' AND target_kind = 'COMPLAINT')
    OR (target_type = 'REVIEW' AND target_kind IS NULL)
    OR (target_type = 'CATALOG_ITEM' AND target_kind IN ('SERVICE_TYPE','VEHICLE_TYPE','BODY_TYPE','PARCEL_CATEGORY','ANIMAL_TYPE'))
    OR (target_type = 'RESTRICTION' AND target_kind IS NULL)
    OR (target_type = 'LISTING' AND target_kind IN ('TRIP', 'CARGO', 'ANIMALS', 'PARCEL_ORDER', 'RIDE_REQUEST', 'FREE_TRANSPORT'))
    OR (target_type = 'ORDER' AND target_kind IN ('PASSENGER', 'PARCEL', 'CARGO', 'ANIMALS', 'PARCEL_ORDER', 'RIDE', 'FREE_TRANSPORT'))
  );
alter table notifications drop constraint ck_notifications_type;
alter table notifications add constraint ck_notifications_type check (
  (type IN ('CARGO_OFFER_RECEIVED', 'CARGO_OFFER_ACCEPTED', 'CARGO_OFFER_NOT_SELECTED')
    AND cargo_request_id IS NOT NULL AND cargo_offer_id IS NOT NULL AND admin_action_id IS NULL)
  OR (type IN ('ACCOUNT_RESTRICTED', 'ACCOUNT_RESTRICTION_LIFTED')
    AND admin_action_id IS NOT NULL AND restriction_id IS NOT NULL)
  OR (type IN ('LISTING_REMOVED', 'ORDER_CANCELLED_BY_ADMIN', 'COMPLAINT_RESOLVED', 'REVIEW_HIDDEN') AND admin_action_id IS NOT NULL AND link IS NOT NULL)
  OR (type IN ('REQUEST_RECEIVED','PRICE_OFFERED','REQUEST_ACCEPTED','REQUEST_REJECTED','OFFER_RECEIVED','OFFER_ACCEPTED','OFFER_NOT_SELECTED','ORDER_CANCELLED','ORDER_COMPLETED','REQUEST_CLOSED') AND link IS NOT NULL)
);
