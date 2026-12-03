--liquibase formatted sql
--changeset sapargo:042-offer-rejection-statuses
ALTER TABLE cargo_offers DROP CONSTRAINT ck_cargo_offers_status;
ALTER TABLE cargo_offers ADD CONSTRAINT ck_cargo_offers_status CHECK (status IN ('PENDING', 'ACCEPTED', 'NOT_SELECTED', 'WITHDRAWN', 'REJECTED'));
ALTER TABLE parcel_offers DROP CONSTRAINT ck_parcel_offers_status;
ALTER TABLE parcel_offers ADD CONSTRAINT ck_parcel_offers_status CHECK (status IN ('PENDING', 'ACCEPTED', 'NOT_SELECTED', 'WITHDRAWN', 'REJECTED'));

--changeset sapargo:042-offer-rejection-notifications
ALTER TABLE notifications DROP CONSTRAINT ck_notifications_type;
ALTER TABLE notifications ADD CONSTRAINT ck_notifications_type CHECK (
  (type IN ('CARGO_OFFER_RECEIVED','CARGO_OFFER_ACCEPTED','CARGO_OFFER_NOT_SELECTED')
    AND cargo_request_id IS NOT NULL AND cargo_offer_id IS NOT NULL AND admin_action_id IS NULL)
  OR (type IN ('ACCOUNT_RESTRICTED','ACCOUNT_RESTRICTION_LIFTED')
    AND admin_action_id IS NOT NULL AND restriction_id IS NOT NULL)
  OR (type IN ('LISTING_REMOVED','ORDER_CANCELLED_BY_ADMIN','REVIEW_HIDDEN','COMPLAINT_RESOLVED')
    AND admin_action_id IS NOT NULL AND link IS NOT NULL)
  OR (type IN ('REQUEST_RECEIVED','PRICE_OFFERED','REQUEST_ACCEPTED','REQUEST_REJECTED',
               'OFFER_RECEIVED','OFFER_ACCEPTED','OFFER_NOT_SELECTED','OFFER_REJECTED',
               'ORDER_CANCELLED','ORDER_COMPLETED','REQUEST_CLOSED')
    AND target_type IS NOT NULL AND target_id IS NOT NULL AND link IS NOT NULL
    AND event_key IS NOT NULL)
);

--changeset sapargo:042-offer-rejection-inbox
CREATE OR REPLACE VIEW notification_inbox AS
SELECT n.id,
       CASE
           WHEN n.type IN ('CARGO_OFFER_ACCEPTED', 'CARGO_OFFER_NOT_SELECTED', 'OFFER_ACCEPTED', 'OFFER_NOT_SELECTED', 'OFFER_REJECTED')
               THEN 'DRIVER'
           WHEN n.type = 'REQUEST_RECEIVED' AND n.target_type IN ('PASSENGER_REQUEST', 'PARCEL_REQUEST', 'FREE_TRANSPORT_REQUEST')
               THEN 'DRIVER'
           WHEN n.type = 'REQUEST_ACCEPTED' AND n.target_type = 'PARCEL_REQUEST'
               THEN 'DRIVER'
           WHEN n.type = 'LISTING_REMOVED' AND a.target_kind IN ('TRIP', 'FREE_TRANSPORT')
               THEN 'DRIVER'
           WHEN n.type IN ('ORDER_CANCELLED', 'ORDER_COMPLETED', 'ORDER_CANCELLED_BY_ADMIN', 'REQUEST_REJECTED')
                AND n.recipient_id <> coalesce(p.passenger_id, pr.sender_id, rr.passenger_id,
                                               cr.client_id, po.sender_id, fr.client_id)
               THEN 'DRIVER'
           ELSE 'CLIENT'
       END AS inbox_role,
       CASE
           WHEN n.target_type = 'PASSENGER_REQUEST' THEN 'PASSENGER'
           WHEN n.target_type IN ('RIDE_OFFER', 'RIDE_REQUEST') THEN 'RIDE'
           WHEN n.target_type = 'PARCEL_REQUEST' THEN 'PARCEL'
           WHEN n.target_type IN ('PARCEL_OFFER', 'PARCEL_ORDER') THEN 'PARCEL_ORDER'
           WHEN cr.request_type = 'ANIMALS' THEN 'ANIMALS'
           WHEN cr.id IS NOT NULL OR n.target_type IN ('CARGO_REQUEST', 'CARGO_OFFER') THEN 'CARGO'
           WHEN n.target_type = 'FREE_TRANSPORT_REQUEST' THEN 'FREE_TRANSPORT'
       END AS request_kind,
       coalesce(p.public_id, pr.public_id, rr.public_id, cr.public_id, po.public_id, fr.public_id) AS public_id,
       coalesce(nullif(t.from_locality_name, ''), nullif(rr.from_locality_name, ''),
                nullif(cr.from_locality_name, ''), nullif(po.from_locality_name, ''),
                nullif(ft.from_locality_name, ''), nullif(ft.area_locality_name, '')) AS route_from,
       coalesce(nullif(t.to_locality_name, ''), nullif(rr.to_locality_name, ''),
                nullif(cr.to_locality_name, ''), nullif(po.to_locality_name, ''),
                nullif(ft.to_locality_name, '')) AS route_to,
       CASE
           WHEN t.status = 'PUBLISHED' AND t.removed_at IS NULL AND n.recipient_id = t.driver_id
                AND n.type = 'REQUEST_RECEIVED' AND (p.status = 'PENDING' OR pr.status = 'WAITING_PRICE')
               THEN t.departure_at
           WHEN t.status = 'PUBLISHED' AND t.removed_at IS NULL AND n.recipient_id = pr.sender_id
                AND n.type = 'PRICE_OFFERED' AND pr.status = 'PRICE_OFFERED'
               THEN t.departure_at
           WHEN n.type = 'OFFER_RECEIVED' AND ro.status = 'PENDING'
                AND rr.status = 'OPEN' AND rr.removed_at IS NULL AND n.recipient_id = rr.passenger_id
               THEN rr.departure_at
           WHEN n.type = 'CARGO_OFFER_RECEIVED' AND co.status = 'PENDING'
                AND cr.status = 'OPEN' AND cr.removed_at IS NULL AND n.recipient_id = cr.client_id
               THEN cr.departure_at
           WHEN n.type = 'OFFER_RECEIVED' AND pf.status = 'PENDING'
                AND po.status = 'OPEN' AND po.removed_at IS NULL AND n.recipient_id = po.sender_id
               THEN (po.delivery_date + 1)::timestamp AT TIME ZONE 'Asia/Bishkek'
           WHEN n.type = 'REQUEST_RECEIVED' AND fr.status = 'PENDING'
                AND ft.status = 'OPEN' AND ft.removed_at IS NULL AND n.recipient_id = ft.driver_id
               THEN least(ft.available_until, (fr.requested_date + 1)::timestamp AT TIME ZONE 'Asia/Bishkek')
       END AS action_until
FROM notifications n
LEFT JOIN admin_actions a ON a.id = n.admin_action_id AND n.type IN ('ORDER_CANCELLED_BY_ADMIN', 'LISTING_REMOVED')
LEFT JOIN passenger_requests p ON p.id = CASE
    WHEN n.target_type = 'PASSENGER_REQUEST' THEN n.target_id WHEN a.target_kind = 'PASSENGER' THEN a.target_id END
LEFT JOIN parcel_requests pr ON pr.id = CASE
    WHEN n.target_type = 'PARCEL_REQUEST' THEN n.target_id WHEN a.target_kind = 'PARCEL' THEN a.target_id END
LEFT JOIN trips t ON t.id = coalesce(p.trip_id, pr.trip_id)
LEFT JOIN ride_offers ro ON n.target_type = 'RIDE_OFFER' AND ro.id = n.target_id
LEFT JOIN ride_requests rr ON rr.id = CASE
    WHEN n.target_type = 'RIDE_REQUEST' THEN n.target_id WHEN a.target_kind = 'RIDE' THEN a.target_id ELSE ro.ride_request_id END
LEFT JOIN cargo_offers co ON co.id = coalesce(n.cargo_offer_id, CASE WHEN n.target_type = 'CARGO_OFFER' THEN n.target_id END)
LEFT JOIN cargo_requests cr ON cr.id = coalesce(n.cargo_request_id, co.cargo_request_id, CASE
    WHEN n.target_type = 'CARGO_REQUEST' THEN n.target_id WHEN a.target_kind IN ('CARGO','ANIMALS') THEN a.target_id END)
LEFT JOIN parcel_offers pf ON n.target_type = 'PARCEL_OFFER' AND pf.id = n.target_id
LEFT JOIN parcel_orders po ON po.id = CASE
    WHEN n.target_type = 'PARCEL_ORDER' THEN n.target_id WHEN a.target_kind = 'PARCEL_ORDER' THEN a.target_id ELSE pf.parcel_order_id END
LEFT JOIN free_transport_requests fr ON fr.id = CASE
    WHEN n.target_type = 'FREE_TRANSPORT_REQUEST' THEN n.target_id WHEN a.target_kind = 'FREE_TRANSPORT' AND n.type = 'ORDER_CANCELLED_BY_ADMIN' THEN a.target_id END
LEFT JOIN free_transports ft ON ft.id = fr.free_transport_id;
