--liquibase formatted sql
--changeset argen:032-cancellation-reviews
CREATE TABLE order_cancellations (
                                     id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                     order_type VARCHAR(20) NOT NULL,
                                     order_id UUID NOT NULL,
                                     initiator_id UUID REFERENCES users(id) ON DELETE SET NULL,
                                     initiator_role VARCHAR(10),
                                     kind VARCHAR(10) NOT NULL,
                                     reason VARCHAR(1000),
                                     cancelled_at TIMESTAMPTZ NOT NULL DEFAULT now(),
                                     excused BOOLEAN NOT NULL DEFAULT false,
                                     excused_reason VARCHAR(1000),
                                     excused_by_id UUID REFERENCES users(id) ON DELETE SET NULL,
                                     excused_at TIMESTAMPTZ,
                                     CONSTRAINT uq_order_cancellations_order UNIQUE (order_type, order_id),
                                     CONSTRAINT ck_order_cancellations_type CHECK (
                                         order_type IN ('PASSENGER','PARCEL','CARGO','ANIMALS','PARCEL_ORDER','RIDE','FREE_TRANSPORT')),
                                     CONSTRAINT ck_order_cancellations_kind CHECK (kind IN ('USER','ADMIN')),
                                     CONSTRAINT ck_order_cancellations_role CHECK (initiator_role IS NULL OR initiator_role IN ('CLIENT','DRIVER')),
                                     CONSTRAINT ck_order_cancellations_user CHECK (
                                         kind <> 'USER' OR (initiator_id IS NOT NULL AND initiator_role IS NOT NULL)),
                                     CONSTRAINT ck_order_cancellations_excused CHECK (
                                         NOT excused OR (excused_reason IS NOT NULL AND excused_at IS NOT NULL))
);

CREATE INDEX ix_order_cancellations_initiator
    ON order_cancellations (initiator_id, initiator_role, cancelled_at)
    WHERE kind = 'USER';

CREATE TABLE cancellation_reviews (
                                      id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                      user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                                      role VARCHAR(10) NOT NULL,
                                      status VARCHAR(10) NOT NULL DEFAULT 'OPEN',
                                      period_from TIMESTAMPTZ NOT NULL,
                                      period_to TIMESTAMPTZ NOT NULL,
                                      agreed_orders INTEGER NOT NULL,
                                      cancelled_orders INTEGER NOT NULL,
                                      created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
                                      updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
                                      decision VARCHAR(20),
                                      decision_reason VARCHAR(1000),
                                      decided_by_id UUID REFERENCES users(id) ON DELETE SET NULL,
                                      decided_at TIMESTAMPTZ,
                                      restriction_id UUID REFERENCES user_restrictions(id) ON DELETE SET NULL,
                                      CONSTRAINT ck_cancellation_reviews_role CHECK (role IN ('CLIENT','DRIVER')),
                                      CONSTRAINT ck_cancellation_reviews_status CHECK (status IN ('OPEN','CLOSED')),
                                      CONSTRAINT ck_cancellation_reviews_decision CHECK (
                                          decision IS NULL OR decision IN ('NO_ACTION','RESTRICT','BLOCK')),
                                      CONSTRAINT ck_cancellation_reviews_closed CHECK (
                                          status = 'OPEN' OR (decision IS NOT NULL AND decision_reason IS NOT NULL AND decided_at IS NOT NULL)),
                                      CONSTRAINT ck_cancellation_reviews_counts CHECK (agreed_orders >= 0 AND cancelled_orders >= 0)
);

CREATE UNIQUE INDEX uq_cancellation_reviews_open ON cancellation_reviews (user_id) WHERE status = 'OPEN';
CREATE INDEX ix_cancellation_reviews_user ON cancellation_reviews (user_id, created_at DESC);
CREATE INDEX ix_cancellation_reviews_status ON cancellation_reviews (status, updated_at DESC, id);

CREATE VIEW agreed_orders AS
SELECT 'PASSENGER'::varchar AS order_type, r.id AS order_id, r.passenger_id AS client_id,
       t.driver_id AS driver_id, a.agreed_at
FROM (SELECT entity_id, min(changed_at) AS agreed_at FROM status_history
      WHERE entity_type = 'PASSENGER_REQUEST' AND status IN ('CONFIRMED','COMPLETED')
      GROUP BY entity_id) a
         JOIN passenger_requests r ON r.id = a.entity_id
         JOIN trips t ON t.id = r.trip_id
UNION ALL
SELECT 'PARCEL', r.id, r.sender_id, t.driver_id, a.agreed_at
FROM (SELECT entity_id, min(changed_at) AS agreed_at FROM status_history
      WHERE entity_type = 'PARCEL_REQUEST' AND status IN ('CONFIRMED','COMPLETED')
      GROUP BY entity_id) a
         JOIN parcel_requests r ON r.id = a.entity_id
         JOIN trips t ON t.id = r.trip_id
UNION ALL
SELECT CASE WHEN c.request_type = 'ANIMALS' THEN 'ANIMALS' ELSE 'CARGO' END, c.id, c.client_id, v.owner_id,
       min(a.agreed_at)
FROM (SELECT entity_id, min(changed_at) AS agreed_at FROM status_history
      WHERE entity_type = 'CARGO_OFFER' AND status = 'ACCEPTED'
      GROUP BY entity_id) a
         JOIN cargo_offers o ON o.id = a.entity_id
         JOIN cargo_requests c ON c.id = o.cargo_request_id
         JOIN vehicles v ON v.id = o.vehicle_id
GROUP BY c.id, c.request_type, c.client_id, v.owner_id
UNION ALL
SELECT 'PARCEL_ORDER', p.id, p.sender_id, v.owner_id, min(a.agreed_at)
FROM (SELECT entity_id, min(changed_at) AS agreed_at FROM status_history
      WHERE entity_type = 'PARCEL_OFFER' AND status = 'ACCEPTED'
      GROUP BY entity_id) a
         JOIN parcel_offers o ON o.id = a.entity_id
         JOIN parcel_orders p ON p.id = o.parcel_order_id
         JOIN vehicles v ON v.id = o.vehicle_id
GROUP BY p.id, p.sender_id, v.owner_id
UNION ALL
SELECT 'RIDE', r.id, r.passenger_id, o.driver_id, min(a.agreed_at)
FROM (SELECT entity_id, min(changed_at) AS agreed_at FROM status_history
      WHERE entity_type = 'RIDE_OFFER' AND status = 'ACCEPTED'
      GROUP BY entity_id) a
         JOIN ride_offers o ON o.id = a.entity_id
         JOIN ride_requests r ON r.id = o.ride_request_id
GROUP BY r.id, r.passenger_id, o.driver_id
UNION ALL
SELECT 'FREE_TRANSPORT', r.id, r.client_id, f.driver_id, a.agreed_at
FROM (SELECT entity_id, min(changed_at) AS agreed_at FROM status_history
      WHERE entity_type = 'FREE_TRANSPORT_REQUEST' AND status IN ('ACCEPTED','COMPLETED')
      GROUP BY entity_id) a
         JOIN free_transport_requests r ON r.id = a.entity_id
         JOIN free_transports f ON f.id = r.free_transport_id;
--rollback DROP VIEW agreed_orders; DROP TABLE cancellation_reviews; DROP TABLE order_cancellations;