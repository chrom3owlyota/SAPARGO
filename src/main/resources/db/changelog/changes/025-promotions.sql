--liquibase formatted sql
--changeset yan:025-listing-promotions
create table promotion_tariffs (
    kind varchar(12) primary key check (kind in ('BOOST', 'HIGHLIGHT', 'URGENT')),
    price numeric(10,2) not null check (price > 0)
);
insert into promotion_tariffs (kind, price) values ('BOOST', 50), ('HIGHLIGHT', 50), ('URGENT', 50);

create table listing_promotions (
    id uuid primary key default gen_random_uuid(),
    listing_type varchar(20) not null check (listing_type in ('TRIP','CARGO','ANIMALS','PARCEL_ORDER','RIDE_REQUEST','FREE_TRANSPORT')),
    listing_id uuid not null,
    owner_id uuid not null references users(id),
    kind varchar(12) not null references promotion_tariffs(kind),
    price numeric(10,2) not null check (price > 0),
    created_at timestamptz not null default current_timestamp,
    demo_paid_at timestamptz,
    activated_by uuid references users(id),
    starts_at timestamptz,
    ends_at timestamptz,
    disabled_by uuid references users(id),
    disabled_at timestamptz,
    check ((starts_at is null and ends_at is null and activated_by is null)
        or (starts_at is not null and ends_at is not null and ends_at > starts_at and activated_by is not null and demo_paid_at is not null)),
    check ((disabled_by is null) = (disabled_at is null))
);
create index idx_promotion_listing on listing_promotions(listing_type, listing_id, kind);
create index idx_promotion_queue on listing_promotions(created_at desc, id desc);
create view promotion_history as
    select p.*, case when disabled_at is not null then 'DISABLED'
        when ends_at <= current_timestamp then 'EXPIRED'
        when starts_at is not null then 'ACTIVE'
        when demo_paid_at is not null then 'AWAITING_ACTIVATION'
        else 'AWAITING_PAYMENT' end as status
    from listing_promotions p;

create function listing_is_boosted(text, uuid) returns boolean language sql stable as
'select exists (select 1 from promotion_history where listing_type = $1 and listing_id = $2 and kind = ''BOOST'' and status = ''ACTIVE'')';
