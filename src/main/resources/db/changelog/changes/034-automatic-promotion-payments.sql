--liquibase formatted sql
--changeset almuhamed:034-automatic-promotion-payments splitStatements:false
-- Preserve every original period and historical administrator. New activations are by SYSTEM.
ALTER TABLE listing_promotions ADD COLUMN activation_source varchar(10),
    ADD COLUMN terminated_at timestamptz, ADD COLUMN termination_reason varchar(1000);
UPDATE listing_promotions SET activation_source = 'ADMIN' WHERE starts_at IS NOT NULL;
DO $$ DECLARE c record; BEGIN
    FOR c IN SELECT conname FROM pg_constraint WHERE conrelid = 'listing_promotions'::regclass
        AND contype = 'c' AND pg_get_constraintdef(oid) LIKE '%starts_at%'
    LOOP EXECUTE format('ALTER TABLE listing_promotions DROP CONSTRAINT %I', c.conname); END LOOP;
END $$;
ALTER TABLE listing_promotions ADD CONSTRAINT ck_promotion_activation CHECK (
    (starts_at IS NULL AND ends_at IS NULL AND activation_source IS NULL AND activated_by IS NULL)
    OR (starts_at IS NOT NULL AND ends_at IS NOT NULL AND ends_at > starts_at AND demo_paid_at IS NOT NULL AND activation_source IS NOT NULL
        AND ((activation_source = 'SYSTEM' AND activated_by IS NULL)
          OR (activation_source = 'ADMIN' AND activated_by IS NOT NULL))));
ALTER TABLE listing_promotions ADD CONSTRAINT ck_promotion_termination CHECK (
    (terminated_at IS NULL AND termination_reason IS NULL)
    OR (terminated_at IS NOT NULL AND termination_reason IS NOT NULL AND length(trim(termination_reason)) > 0));

-- Availability has the same statuses and Bishkek day boundary as ListingAvailabilityService.
CREATE VIEW promotion_listing_windows AS
    SELECT 'TRIP'::varchar AS listing_type, id AS listing_id, driver_id AS owner_id,
        departure_at AS available_until, status = 'PUBLISHED' AND removed_at IS NULL AS open,
        removed_at FROM trips
    UNION ALL SELECT request_type, id, client_id, departure_at, status = 'OPEN' AND removed_at IS NULL, removed_at FROM cargo_requests
    UNION ALL SELECT 'PARCEL_ORDER', id, sender_id,
        (delivery_date + 1)::timestamp AT TIME ZONE 'Asia/Bishkek', status = 'OPEN' AND removed_at IS NULL, removed_at FROM parcel_orders
    UNION ALL SELECT 'RIDE_REQUEST', id, passenger_id, departure_at, status = 'OPEN' AND removed_at IS NULL, removed_at FROM ride_requests
    UNION ALL SELECT 'FREE_TRANSPORT', id, driver_id, available_until, status = 'OPEN' AND removed_at IS NULL, removed_at FROM free_transports;

-- One-time conversion of already-paid pending requests, with no new financial debit.
WITH stamp AS MATERIALIZED (SELECT clock_timestamp() AS at)
UPDATE listing_promotions p SET activation_source = 'SYSTEM', starts_at = stamp.at,
    ends_at = stamp.at + interval '24 hours'
FROM promotion_listing_windows l, stamp
WHERE p.listing_type = l.listing_type AND p.listing_id = l.listing_id
    AND p.demo_paid_at IS NOT NULL AND p.starts_at IS NULL AND p.disabled_at IS NULL
    AND l.open AND l.available_until > stamp.at
    AND NOT EXISTS (SELECT 1 FROM user_restrictions r WHERE r.user_id = p.owner_id
        AND r.lifted_at IS NULL AND (r.ends_at IS NULL OR r.ends_at > stamp.at));
UPDATE listing_promotions SET terminated_at = clock_timestamp(), termination_reason = 'LEGACY_UNAVAILABLE'
WHERE demo_paid_at IS NOT NULL AND starts_at IS NULL AND disabled_at IS NULL;
UPDATE listing_promotions SET terminated_at = disabled_at, termination_reason = 'LEGACY_DISABLED'
WHERE disabled_at IS NOT NULL;

-- Keep the old view columns in their original order; append additional metadata after status.
CREATE OR REPLACE VIEW promotion_history AS
SELECT p.id, p.listing_type, p.listing_id, p.owner_id, p.kind, p.price, p.created_at,
    p.demo_paid_at, p.activated_by, p.starts_at, p.ends_at, p.disabled_by, p.disabled_at,
    CASE WHEN p.disabled_at IS NOT NULL THEN 'DISABLED'
         WHEN p.terminated_at IS NOT NULL THEN CASE WHEN p.termination_reason = 'TIME_EXPIRED' THEN 'EXPIRED' ELSE 'DISABLED' END
         WHEN p.ends_at <= clock_timestamp() AND (l.available_until IS NULL OR p.ends_at <= l.available_until) THEN 'EXPIRED'
         WHEN p.starts_at IS NOT NULL AND (l.listing_id IS NULL OR NOT l.open OR l.available_until <= clock_timestamp()) THEN 'DISABLED'
         WHEN p.starts_at IS NOT NULL THEN 'ACTIVE'
         ELSE 'AWAITING_PAYMENT' END AS status,
    p.activation_source,
    coalesce(p.terminated_at, CASE WHEN p.starts_at IS NOT NULL AND (p.ends_at <= clock_timestamp() OR l.available_until <= clock_timestamp())
        THEN least(p.ends_at, l.available_until) END) AS terminated_at,
    coalesce(p.termination_reason, CASE
        WHEN p.ends_at <= clock_timestamp() AND (l.available_until IS NULL OR p.ends_at <= l.available_until) THEN 'TIME_EXPIRED'
        WHEN p.starts_at IS NOT NULL AND l.available_until <= clock_timestamp() THEN 'LISTING_EXPIRED'
        WHEN p.starts_at IS NOT NULL AND NOT l.open THEN CASE WHEN l.removed_at IS NOT NULL THEN 'ADMIN_REMOVED' ELSE 'LISTING_CLOSED' END END) AS termination_reason
FROM listing_promotions p LEFT JOIN promotion_listing_windows l
    ON l.listing_type = p.listing_type AND l.listing_id = p.listing_id;

ALTER TABLE balance_operations DROP CONSTRAINT balance_operations_type_check;
ALTER TABLE balance_operations ADD CONSTRAINT balance_operations_type_check
    CHECK (type IN ('TOP_UP','COMMISSION','ADJUSTMENT','REFUND','SERVICE_PAYMENT'));
ALTER TABLE balance_operations ADD COLUMN promotion_id uuid REFERENCES listing_promotions(id),
    ADD COLUMN service_kind varchar(12) REFERENCES promotion_tariffs(kind),
    ADD COLUMN listing_type varchar(20), ADD COLUMN listing_id uuid;
ALTER TABLE balance_operations DROP CONSTRAINT ck_balance_operation_admin;
ALTER TABLE balance_operations ADD CONSTRAINT ck_balance_operation_admin CHECK (
    (type = 'SERVICE_PAYMENT' AND created_by_id IS NULL AND request_id IS NOT NULL)
    OR (type <> 'SERVICE_PAYMENT' AND ((created_by_id IS NULL AND request_id IS NULL)
        OR (created_by_id IS NOT NULL AND request_id IS NOT NULL AND type IN ('TOP_UP','ADJUSTMENT')))));
ALTER TABLE balance_operations ADD CONSTRAINT ck_balance_service_payment CHECK (
    (type = 'SERVICE_PAYMENT' AND amount < 0 AND balance_after >= 0 AND promotion_id IS NOT NULL
        AND service_kind IS NOT NULL AND listing_type IS NOT NULL AND listing_type IN ('TRIP','CARGO','ANIMALS','PARCEL_ORDER','RIDE_REQUEST','FREE_TRANSPORT') AND listing_id IS NOT NULL)
    OR (type <> 'SERVICE_PAYMENT' AND promotion_id IS NULL AND service_kind IS NULL AND listing_type IS NULL AND listing_id IS NULL));
CREATE UNIQUE INDEX uq_balance_promotion_payment ON balance_operations(promotion_id) WHERE type = 'SERVICE_PAYMENT';

CREATE TABLE promotion_payments (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    promotion_id uuid NOT NULL REFERENCES listing_promotions(id),
    owner_id uuid NOT NULL REFERENCES users(id), request_id uuid UNIQUE,
    method varchar(20) NOT NULL CHECK (method IN ('DIRECT_DEMO','BALANCE')),
    outcome varchar(10) NOT NULL CHECK (outcome IN ('SUCCESS','FAILED')),
    requested_outcome varchar(10) NOT NULL CHECK (requested_outcome IN ('SUCCESS','FAILED')),
    failure_code varchar(100),
    amount numeric(10,2) NOT NULL CHECK (amount > 0),
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(), paid_at timestamptz,
    starts_at timestamptz, ends_at timestamptz,
    balance_operation_id uuid UNIQUE REFERENCES balance_operations(id), balance_after numeric(19,2),
    legacy boolean NOT NULL DEFAULT false,
    CHECK ((legacy AND request_id IS NULL) OR (NOT legacy AND request_id IS NOT NULL)),
    CHECK ((outcome = 'SUCCESS' AND paid_at IS NOT NULL) OR (outcome = 'FAILED' AND paid_at IS NULL AND starts_at IS NULL AND ends_at IS NULL)),
    CHECK (legacy OR outcome = 'FAILED' OR (starts_at IS NOT NULL AND ends_at IS NOT NULL AND ends_at = starts_at + interval '24 hours')),
    CHECK ((method = 'DIRECT_DEMO' AND balance_operation_id IS NULL AND balance_after IS NULL)
        OR (method = 'BALANCE' AND ((outcome = 'SUCCESS' AND balance_operation_id IS NOT NULL AND balance_after IS NOT NULL AND balance_after >= 0)
            OR (outcome = 'FAILED' AND balance_operation_id IS NULL AND balance_after IS NULL AND failure_code IS NOT NULL))))
);
CREATE UNIQUE INDEX uq_promotion_successful_payment ON promotion_payments(promotion_id) WHERE outcome = 'SUCCESS';
CREATE INDEX ix_promotion_payment_history ON promotion_payments(promotion_id, created_at, id);
INSERT INTO promotion_payments(promotion_id, owner_id, method, outcome, requested_outcome, amount, created_at, paid_at, starts_at, ends_at, legacy)
SELECT id, owner_id, 'DIRECT_DEMO', 'SUCCESS', 'SUCCESS', price, demo_paid_at, demo_paid_at, starts_at, ends_at, true
FROM listing_promotions WHERE demo_paid_at IS NOT NULL;
CREATE TRIGGER trg_promotion_payments_immutable BEFORE UPDATE ON promotion_payments
    FOR EACH ROW EXECUTE FUNCTION forbid_balance_operation_update();

-- End effects permanently on a state change, including reopening an already expired listing.
CREATE FUNCTION stop_listing_promotions() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE kind text; current_until timestamptz; old_until timestamptz; is_open boolean; reason text; ended timestamptz;
BEGIN
    kind := TG_ARGV[0];
    IF kind = 'CARGO' THEN kind := NEW.request_type; END IF;
    SELECT available_until, open INTO current_until, is_open FROM promotion_listing_windows
        WHERE listing_type = kind AND listing_id = NEW.id;
    IF kind = 'PARCEL_ORDER' THEN old_until := (OLD.delivery_date + 1)::timestamp AT TIME ZONE 'Asia/Bishkek';
    ELSIF kind = 'FREE_TRANSPORT' THEN old_until := OLD.available_until;
    ELSE old_until := OLD.departure_at; END IF;
    IF NEW.removed_at IS NOT NULL THEN reason := 'ADMIN_REMOVED'; ended := NEW.removed_at;
    ELSIF NOT is_open THEN reason := 'LISTING_CLOSED'; ended := clock_timestamp();
    ELSIF old_until <= clock_timestamp() THEN reason := 'LISTING_EXPIRED'; ended := old_until;
    ELSIF current_until <= clock_timestamp() THEN reason := 'LISTING_EXPIRED'; ended := current_until;
    ELSE RETURN NEW; END IF;
    UPDATE listing_promotions SET terminated_at = least(ends_at, greatest(starts_at, ended)),
        termination_reason = CASE WHEN ends_at <= ended THEN 'TIME_EXPIRED' ELSE reason END
    WHERE listing_type = kind AND listing_id = NEW.id AND starts_at IS NOT NULL
        AND terminated_at IS NULL AND disabled_at IS NULL;
    RETURN NEW;
END $$;
CREATE TRIGGER trg_trip_promotion_end AFTER UPDATE OF status, removed_at, departure_at ON trips FOR EACH ROW EXECUTE FUNCTION stop_listing_promotions('TRIP');
CREATE TRIGGER trg_cargo_promotion_end AFTER UPDATE OF status, removed_at, departure_at ON cargo_requests FOR EACH ROW EXECUTE FUNCTION stop_listing_promotions('CARGO');
CREATE TRIGGER trg_parcel_promotion_end AFTER UPDATE OF status, removed_at, delivery_date ON parcel_orders FOR EACH ROW EXECUTE FUNCTION stop_listing_promotions('PARCEL_ORDER');
CREATE TRIGGER trg_ride_promotion_end AFTER UPDATE OF status, removed_at, departure_at ON ride_requests FOR EACH ROW EXECUTE FUNCTION stop_listing_promotions('RIDE_REQUEST');
CREATE TRIGGER trg_free_promotion_end AFTER UPDATE OF status, removed_at, available_until ON free_transports FOR EACH ROW EXECUTE FUNCTION stop_listing_promotions('FREE_TRANSPORT');

CREATE FUNCTION expire_promotions() RETURNS integer LANGUAGE plpgsql AS $$
DECLARE changed integer;
BEGIN
    UPDATE listing_promotions p SET terminated_at = coalesce(h.terminated_at, clock_timestamp()),
        termination_reason = coalesce(h.termination_reason, 'LISTING_CLOSED')
    FROM promotion_history h WHERE p.id = h.id AND p.starts_at IS NOT NULL
        AND p.terminated_at IS NULL AND p.disabled_at IS NULL AND h.status IN ('EXPIRED','DISABLED');
    GET DIAGNOSTICS changed = ROW_COUNT;
    RETURN changed;
END $$;
SELECT expire_promotions();

ALTER TABLE admin_actions DROP CONSTRAINT ck_admin_actions_action;
ALTER TABLE admin_actions ADD CONSTRAINT ck_admin_actions_action CHECK (action IN ('RESTRICTION_APPLIED','RESTRICTION_LIFTED',
    'LISTING_REMOVED','ORDER_CANCELLED','CATALOG_ITEM_CREATED','CATALOG_ITEM_UPDATED','CATALOG_ITEM_DELETED',
    'REVIEW_HIDDEN','CHAT_VIEWED','COMPLAINT_REVIEWED','COMPLAINT_CLOSED','BALANCE_TOPPED_UP','BALANCE_ADJUSTED',
    'PROMOTION_TARIFF_CHANGED','PROMOTION_DISABLED'));
ALTER TABLE admin_actions DROP CONSTRAINT ck_admin_actions_target;
ALTER TABLE admin_actions ADD CONSTRAINT ck_admin_actions_target CHECK ((target_type = 'RESTRICTION' AND target_kind IS NULL)
    OR (target_type = 'LISTING' AND target_kind IN ('TRIP','CARGO','ANIMALS','PARCEL_ORDER','RIDE_REQUEST','FREE_TRANSPORT'))
    OR (target_type = 'ORDER' AND target_kind IN ('PASSENGER','PARCEL','CARGO','ANIMALS','PARCEL_ORDER','RIDE','FREE_TRANSPORT'))
    OR (target_type = 'CATALOG_ITEM' AND target_kind IN ('SERVICE_TYPE','VEHICLE_TYPE','BODY_TYPE','PARCEL_CATEGORY','ANIMAL_TYPE'))
    OR (target_type = 'REVIEW' AND target_kind IS NULL) OR (target_type = 'COMPLAINT' AND target_kind = 'COMPLAINT')
    OR (target_type = 'BALANCE_OPERATION' AND target_kind IN ('TOP_UP','ADJUSTMENT','SERVICE_PAYMENT'))
    OR (target_type IN ('PROMOTION','PROMOTION_TARIFF') AND target_kind IN ('BOOST','HIGHLIGHT','URGENT')));
