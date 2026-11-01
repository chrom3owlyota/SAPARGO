select 'cargo-publication' as kind, p.id as id,
       to_jsonb(p) as parent, to_jsonb(o) as entry,
       to_jsonb(v) as vehicle, case when u.id is not null then jsonb_build_object('id', u.id, 'name', u.name) end as person,
       p.created_at as created_at, (p.status = 'DRIVER_SELECTED' or (p.status = 'OPEN' and p.departure_at > :now and p.removed_at is null)) as active,
       pending.total as pending_count, 0 as confirmed_count,
       (not (p.status = 'DRIVER_SELECTED' or (p.status = 'OPEN' and p.departure_at > :now and p.removed_at is null)) or p.status = 'DRIVER_SELECTED' or pending.total > 0) as has_order, case when p.status = 'DRIVER_SELECTED' then 1 when pending.total > 0 then 0 else 2 end as priority, true as publication
from cargo_requests p
left join lateral (
    select * from cargo_offers chosen
    where chosen.cargo_request_id = p.id and chosen.status in ('ACCEPTED')
    order by chosen.created_at desc, chosen.id desc limit 1
) o on true
left join vehicles v on v.id = o.vehicle_id
left join users u on u.id = v.owner_id
cross join lateral (
    select count(*) as total from cargo_offers pending
    where pending.cargo_request_id = p.id and pending.status = 'PENDING'
      and p.status = 'OPEN' and p.departure_at > :now and p.removed_at is null
) pending
where :role = 'client' and p.client_id = :userId

union all

select 'cargo-offer' as kind, o.id as id,
       to_jsonb(p) as parent, to_jsonb(o) as entry,
       to_jsonb(v) as vehicle, case when u.id is not null then jsonb_build_object('id', u.id, 'name', u.name) end as person,
       o.created_at as created_at, ((o.status = 'PENDING' and p.status = 'OPEN' and p.departure_at > :now and p.removed_at is null) or (o.status = 'ACCEPTED' and p.status = 'DRIVER_SELECTED')) as active,
       0 as pending_count, 0 as confirmed_count,
       (true) as has_order, case when o.status = 'ACCEPTED' then 1 else 2 end as priority, false as publication
from cargo_offers o
join cargo_requests p on p.id = o.cargo_request_id
join vehicles v on v.id = o.vehicle_id
join users u on u.id = p.client_id
where :role = 'driver' and v.owner_id = :userId

union all

select 'parcel-publication' as kind, p.id as id,
       to_jsonb(p) as parent, to_jsonb(o) as entry,
       to_jsonb(v) as vehicle, case when u.id is not null then jsonb_build_object('id', u.id, 'name', u.name) end as person,
       p.created_at as created_at, (p.status = 'DRIVER_SELECTED' or (p.status = 'OPEN' and p.delivery_date >= :today and p.removed_at is null)) as active,
       pending.total as pending_count, 0 as confirmed_count,
       (not (p.status = 'DRIVER_SELECTED' or (p.status = 'OPEN' and p.delivery_date >= :today and p.removed_at is null)) or p.status = 'DRIVER_SELECTED' or pending.total > 0) as has_order, case when p.status = 'DRIVER_SELECTED' then 1 when pending.total > 0 then 0 else 2 end as priority, true as publication
from parcel_orders p
left join lateral (
    select * from parcel_offers chosen
    where chosen.parcel_order_id = p.id and chosen.status in ('ACCEPTED')
    order by chosen.created_at desc, chosen.id desc limit 1
) o on true
left join vehicles v on v.id = o.vehicle_id
left join users u on u.id = v.owner_id
cross join lateral (
    select count(*) as total from parcel_offers pending
    where pending.parcel_order_id = p.id and pending.status = 'PENDING'
      and p.status = 'OPEN' and p.delivery_date >= :today and p.removed_at is null
) pending
where :role = 'client' and p.sender_id = :userId

union all

select 'parcel-offer' as kind, o.id as id,
       to_jsonb(p) as parent, to_jsonb(o) as entry,
       to_jsonb(v) as vehicle, case when u.id is not null then jsonb_build_object('id', u.id, 'name', u.name) end as person,
       o.created_at as created_at, ((o.status = 'PENDING' and p.status = 'OPEN' and p.delivery_date >= :today and p.removed_at is null) or (o.status = 'ACCEPTED' and p.status = 'DRIVER_SELECTED')) as active,
       0 as pending_count, 0 as confirmed_count,
       (true) as has_order, case when o.status = 'ACCEPTED' then 1 else 2 end as priority, false as publication
from parcel_offers o
join parcel_orders p on p.id = o.parcel_order_id
join vehicles v on v.id = o.vehicle_id
join users u on u.id = p.sender_id
where :role = 'driver' and v.owner_id = :userId

union all

select 'ride-publication' as kind, p.id as id,
       to_jsonb(p) as parent, to_jsonb(o) as entry,
       to_jsonb(v) as vehicle, case when u.id is not null then jsonb_build_object('id', u.id, 'name', u.name) end as person,
       p.created_at as created_at, (p.status = 'DRIVER_SELECTED' or (p.status = 'OPEN' and p.departure_at > :now and p.removed_at is null)) as active,
       pending.total as pending_count, 0 as confirmed_count,
       (not (p.status = 'DRIVER_SELECTED' or (p.status = 'OPEN' and p.departure_at > :now and p.removed_at is null)) or p.status = 'DRIVER_SELECTED' or pending.total > 0) as has_order, case when p.status = 'DRIVER_SELECTED' then 1 when pending.total > 0 then 0 else 2 end as priority, true as publication
from ride_requests p
left join lateral (
    select * from ride_offers chosen
    where chosen.ride_request_id = p.id and chosen.status in ('ACCEPTED', 'CANCELLED')
    order by chosen.created_at desc, chosen.id desc limit 1
) o on true
left join vehicles v on v.owner_id = o.driver_id
left join users u on u.id = o.driver_id
cross join lateral (
    select count(*) as total from ride_offers pending
    where pending.ride_request_id = p.id and pending.status = 'PENDING'
      and p.status = 'OPEN' and p.departure_at > :now and p.removed_at is null
) pending
where :role = 'client' and p.passenger_id = :userId

union all

select 'ride-offer' as kind, o.id as id,
       to_jsonb(p) as parent, to_jsonb(o) as entry,
       to_jsonb(v) as vehicle, case when u.id is not null then jsonb_build_object('id', u.id, 'name', u.name) end as person,
       o.created_at as created_at, ((o.status = 'PENDING' and p.status = 'OPEN' and p.departure_at > :now and p.removed_at is null) or (o.status = 'ACCEPTED' and p.status = 'DRIVER_SELECTED')) as active,
       0 as pending_count, 0 as confirmed_count,
       (true) as has_order, case when o.status = 'ACCEPTED' then 1 else 2 end as priority, false as publication
from ride_offers o
join ride_requests p on p.id = o.ride_request_id
join vehicles v on v.owner_id = o.driver_id
join users u on u.id = p.passenger_id
where :role = 'driver' and o.driver_id = :userId

union all

select 'trip-publication' as kind, t.id as id,
       to_jsonb(t) as parent, null::jsonb as entry,
       to_jsonb(v) as vehicle, null::jsonb as person,
       t.created_at as created_at, (t.status = 'PUBLISHED') as active,
       counts.pending as pending_count, counts.confirmed as confirmed_count,
       (t.status <> 'PUBLISHED' or counts.pending + counts.confirmed + counts.priced > 0) as has_order, case when counts.pending > 0 then 0 when counts.confirmed > 0 then 1 else 2 end as priority, true as publication
from trips t
join vehicles v on v.id = t.vehicle_id
cross join lateral (
    select count(*) filter (where r.status in ('PENDING', 'WAITING_PRICE') and t.departure_at > :now) as pending,
           count(*) filter (where r.status = 'CONFIRMED') as confirmed,
           count(*) filter (where r.status = 'PRICE_OFFERED' and t.departure_at > :now) as priced
    from (select status from passenger_requests where trip_id = t.id
          union all select status from parcel_requests where trip_id = t.id) r
) counts
where :role = 'driver' and t.driver_id = :userId

union all

select 'passenger' as kind, r.id as id,
       to_jsonb(t) as parent, to_jsonb(r) as entry,
       to_jsonb(v) as vehicle, jsonb_build_object('id', u.id, 'name', u.name) as person,
       r.created_at as created_at, (r.status = 'CONFIRMED' or (r.status in ('PENDING') and t.status = 'PUBLISHED' and t.departure_at > :now)) as active,
       0 as pending_count, 0 as confirmed_count,
       (true) as has_order, case when r.status = 'CONFIRMED' then 1 when r.status = 'PRICE_OFFERED' then 0 else 2 end as priority, false as publication
from passenger_requests r join trips t on t.id = r.trip_id
join vehicles v on v.id = t.vehicle_id
join users u on u.id = t.driver_id
where :role = 'client' and r.passenger_id = :userId

union all

select 'parcel-request' as kind, r.id as id,
       to_jsonb(t) as parent, to_jsonb(r) as entry,
       to_jsonb(v) as vehicle, jsonb_build_object('id', u.id, 'name', u.name) as person,
       r.created_at as created_at, (r.status = 'CONFIRMED' or (r.status in ('WAITING_PRICE', 'PRICE_OFFERED') and t.status = 'PUBLISHED' and t.departure_at > :now)) as active,
       0 as pending_count, 0 as confirmed_count,
       (true) as has_order, case when r.status = 'CONFIRMED' then 1 when r.status = 'PRICE_OFFERED' then 0 else 2 end as priority, false as publication
from parcel_requests r join trips t on t.id = r.trip_id
join vehicles v on v.id = t.vehicle_id
join users u on u.id = t.driver_id
where :role = 'client' and r.sender_id = :userId

union all

select 'free-publication' as kind, f.id as id,
       to_jsonb(f) as parent, null::jsonb as entry,
       to_jsonb(v) as vehicle, null::jsonb as person,
       f.created_at as created_at, (f.status = 'BOOKED' or (f.status = 'OPEN' and f.available_until > :now and f.removed_at is null)) as active,
       0 as pending_count, 0 as confirmed_count,
       (false) as has_order, 2 as priority, true as publication
from free_transports f join vehicles v on v.id = f.vehicle_id
where :role = 'driver' and f.driver_id = :userId

union all

select 'free-request' as kind, r.id as id,
       to_jsonb(f) as parent, to_jsonb(r) as entry,
       to_jsonb(v) as vehicle, jsonb_build_object('id', u.id, 'name', u.name) as person,
       r.created_at as created_at, (r.status = 'ACCEPTED' or (r.status = 'PENDING' and f.status = 'OPEN' and f.available_until > :now and r.requested_date >= :today)) as active,
       0 as pending_count, 0 as confirmed_count,
       (true) as has_order, case when r.status = 'ACCEPTED' then 1 else 2 end as priority, false as publication
from free_transport_requests r join free_transports f on f.id = r.free_transport_id
join vehicles v on v.id = f.vehicle_id
join users u on u.id = case when :role = 'driver' then r.client_id else f.driver_id end
where ((:role = 'client' and r.client_id = :userId) or (:role = 'driver' and f.driver_id = :userId))
  and not (:role = 'driver' and r.status = 'PENDING' and (r.status = 'ACCEPTED' or (r.status = 'PENDING' and f.status = 'OPEN' and f.available_until > :now and r.requested_date >= :today)))

union all

select 'free-pending' as kind, f.id as id,
       to_jsonb(f) as parent, null::jsonb as entry,
       to_jsonb(v) as vehicle, null::jsonb as person,
       f.created_at as created_at, (true) as active,
       pending.total as pending_count, 0 as confirmed_count,
       (true) as has_order, 0 as priority, false as publication
from free_transports f join vehicles v on v.id = f.vehicle_id
cross join lateral (
    select count(*) as total from free_transport_requests r where r.free_transport_id = f.id
      and r.status = 'PENDING' and r.requested_date >= :today
) pending
where :role = 'driver' and f.driver_id = :userId and f.status = 'OPEN'
  and f.available_until > :now and pending.total > 0
