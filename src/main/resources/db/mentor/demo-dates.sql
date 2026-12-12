-- Spread creation dates of the #332 demo data over 1-12 December (it was all created on 12.12).
-- Each publication moves together with its requests, offers, chats, notifications and status history.
-- Show-window publications keep their departure dates; archive orders move to the past with their departure.
-- Balance operations and promotions keep their real dates.

CREATE TEMP TABLE demo_users ON COMMIT DROP AS
SELECT id, 15 + abs(hashtext(id::text)) % 20 AS days
FROM users
WHERE lower(email) ~ '\.(c|d)[0-9]{2}@demo\.test$';

CREATE TEMP TABLE demo_shift (id uuid PRIMARY KEY, days int NOT NULL, archive boolean NOT NULL) ON COMMIT DROP;

INSERT INTO demo_shift
SELECT t.id, 1 + abs(hashtext(t.id::text)) % 10, t.departure_at < timestamptz '2026-12-13 00:00+06'
FROM trips t JOIN demo_users u ON u.id = t.driver_id;
INSERT INTO demo_shift
SELECT r.id, 1 + abs(hashtext(r.id::text)) % 10, r.departure_at < timestamptz '2026-12-13 00:00+06'
FROM ride_requests r JOIN demo_users u ON u.id = r.passenger_id;
INSERT INTO demo_shift
SELECT p.id, 1 + abs(hashtext(p.id::text)) % 10, p.delivery_date < date '2026-12-13'
FROM parcel_orders p JOIN demo_users u ON u.id = p.sender_id;
INSERT INTO demo_shift
SELECT c.id, 1 + abs(hashtext(c.id::text)) % 10, c.departure_at < timestamptz '2026-12-13 00:00+06'
FROM cargo_requests c JOIN demo_users u ON u.id = c.client_id;
INSERT INTO demo_shift
SELECT f.id, 1 + abs(hashtext(f.id::text)) % 10, f.available_from < timestamptz '2026-12-13 00:00+06'
FROM free_transports f JOIN demo_users u ON u.id = f.driver_id;

-- children inherit the shift of their publication
INSERT INTO demo_shift SELECT x.id, s.days, s.archive FROM passenger_requests x JOIN demo_shift s ON s.id = x.trip_id ON CONFLICT DO NOTHING;
INSERT INTO demo_shift SELECT x.id, s.days, s.archive FROM parcel_requests x JOIN demo_shift s ON s.id = x.trip_id ON CONFLICT DO NOTHING;
INSERT INTO demo_shift SELECT x.id, s.days, s.archive FROM ride_offers x JOIN demo_shift s ON s.id = x.ride_request_id ON CONFLICT DO NOTHING;
INSERT INTO demo_shift SELECT x.id, s.days, s.archive FROM parcel_offers x JOIN demo_shift s ON s.id = x.parcel_order_id ON CONFLICT DO NOTHING;
INSERT INTO demo_shift SELECT x.id, s.days, s.archive FROM cargo_offers x JOIN demo_shift s ON s.id = x.cargo_request_id ON CONFLICT DO NOTHING;
INSERT INTO demo_shift SELECT x.id, s.days, s.archive FROM free_transport_requests x JOIN demo_shift s ON s.id = x.free_transport_id ON CONFLICT DO NOTHING;

-- publications and their requests/offers
UPDATE trips x SET created_at = created_at - s.days * interval '1 day', updated_at = updated_at - s.days * interval '1 day',
    departure_at = CASE WHEN s.archive THEN departure_at - s.days * interval '1 day' ELSE departure_at END
FROM demo_shift s WHERE s.id = x.id;
UPDATE ride_requests x SET created_at = created_at - s.days * interval '1 day', updated_at = updated_at - s.days * interval '1 day',
    departure_at = CASE WHEN s.archive THEN departure_at - s.days * interval '1 day' ELSE departure_at END
FROM demo_shift s WHERE s.id = x.id;
UPDATE cargo_requests x SET created_at = created_at - s.days * interval '1 day', updated_at = updated_at - s.days * interval '1 day',
    departure_at = CASE WHEN s.archive THEN departure_at - s.days * interval '1 day' ELSE departure_at END
FROM demo_shift s WHERE s.id = x.id;
UPDATE parcel_orders x SET created_at = created_at - s.days * interval '1 day', updated_at = updated_at - s.days * interval '1 day',
    delivery_date = CASE WHEN s.archive THEN delivery_date - s.days ELSE delivery_date END
FROM demo_shift s WHERE s.id = x.id;
UPDATE free_transports x SET created_at = created_at - s.days * interval '1 day', updated_at = updated_at - s.days * interval '1 day',
    available_from = CASE WHEN s.archive THEN available_from - s.days * interval '1 day' ELSE available_from END,
    available_until = CASE WHEN s.archive THEN available_until - s.days * interval '1 day' ELSE available_until END
FROM demo_shift s WHERE s.id = x.id;
UPDATE passenger_requests x SET created_at = created_at - s.days * interval '1 day', updated_at = updated_at - s.days * interval '1 day'
FROM demo_shift s WHERE s.id = x.id;
UPDATE parcel_requests x SET created_at = created_at - s.days * interval '1 day', updated_at = updated_at - s.days * interval '1 day'
FROM demo_shift s WHERE s.id = x.id;
UPDATE ride_offers x SET created_at = created_at - s.days * interval '1 day', updated_at = updated_at - s.days * interval '1 day'
FROM demo_shift s WHERE s.id = x.id;
UPDATE cargo_offers x SET created_at = created_at - s.days * interval '1 day', updated_at = updated_at - s.days * interval '1 day'
FROM demo_shift s WHERE s.id = x.id;
UPDATE parcel_offers x SET created_at = created_at - s.days * interval '1 day', updated_at = updated_at - s.days * interval '1 day',
    pickup_at = CASE WHEN s.archive THEN pickup_at - s.days * interval '1 day' ELSE pickup_at END
FROM demo_shift s WHERE s.id = x.id;
UPDATE free_transport_requests x SET created_at = created_at - s.days * interval '1 day', updated_at = updated_at - s.days * interval '1 day',
    requested_date = CASE WHEN s.archive THEN requested_date - s.days ELSE requested_date END
FROM demo_shift s WHERE s.id = x.id;

-- events around the orders
UPDATE status_history x SET changed_at = changed_at - s.days * interval '1 day' FROM demo_shift s WHERE s.id = x.entity_id;
UPDATE order_cancellations x SET cancelled_at = cancelled_at - s.days * interval '1 day' FROM demo_shift s WHERE s.id = x.order_id;
UPDATE complaints x SET created_at = created_at - s.days * interval '1 day' FROM demo_shift s WHERE s.id = x.order_id;
UPDATE favorites x SET created_at = created_at - s.days * interval '1 day' FROM demo_shift s WHERE s.id = x.listing_id;
UPDATE reviews x SET created_at = created_at - s.days * interval '1 day' FROM demo_shift s
WHERE s.id IN (x.passenger_request_id, x.parcel_request_id, x.ride_request_id, x.parcel_order_id, x.cargo_request_id, x.free_transport_request_id);
UPDATE notifications x SET created_at = created_at - s.days * interval '1 day', read_at = read_at - s.days * interval '1 day'
FROM demo_shift s WHERE s.id = coalesce(x.target_id, x.cargo_offer_id, x.cargo_request_id);

CREATE TEMP TABLE demo_conversations ON COMMIT DROP AS
SELECT c.id, s.days FROM chat_conversations c JOIN demo_shift s ON s.id = c.order_id;
UPDATE chat_conversations x SET created_at = created_at - c.days * interval '1 day' FROM demo_conversations c WHERE c.id = x.id;
UPDATE chat_messages x SET created_at = created_at - c.days * interval '1 day' FROM demo_conversations c WHERE c.id = x.conversation_id;
UPDATE chat_read_states x SET updated_at = updated_at - c.days * interval '1 day' FROM demo_conversations c WHERE c.id = x.conversation_id;

-- accounts registered earlier than their publications
UPDATE users x SET created_at = created_at - u.days * interval '1 day', updated_at = updated_at - u.days * interval '1 day'
FROM demo_users u WHERE u.id = x.id;
UPDATE vehicles x SET created_at = created_at - u.days * interval '1 day', updated_at = updated_at - u.days * interval '1 day'
FROM demo_users u WHERE u.id = x.owner_id;
UPDATE photos x SET created_at = created_at - u.days * interval '1 day' FROM demo_users u WHERE u.id = x.profile_owner_id;
