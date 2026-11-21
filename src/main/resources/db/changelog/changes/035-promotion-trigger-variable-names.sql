--liquibase formatted sql
--changeset almuhamed:035-promotion-trigger-variable-names splitStatements:false
-- Replace the installed function without changing migration 034 or its existing triggers.
CREATE OR REPLACE FUNCTION stop_listing_promotions() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    v_listing_type text;
    v_current_until timestamptz;
    v_old_until timestamptz;
    v_is_open boolean;
    v_reason text;
    v_ended_at timestamptz;
BEGIN
    v_listing_type := TG_ARGV[0];
    IF v_listing_type = 'CARGO' THEN v_listing_type := NEW.request_type; END IF;

    SELECT listing_window.available_until, listing_window.open INTO v_current_until, v_is_open
    FROM promotion_listing_windows AS listing_window
    WHERE listing_window.listing_type = v_listing_type AND listing_window.listing_id = NEW.id;

    IF v_listing_type = 'PARCEL_ORDER' THEN
        v_old_until := (OLD.delivery_date + 1)::timestamp AT TIME ZONE 'Asia/Bishkek';
    ELSIF v_listing_type = 'FREE_TRANSPORT' THEN
        v_old_until := OLD.available_until;
    ELSE
        v_old_until := OLD.departure_at;
    END IF;

    IF NEW.removed_at IS NOT NULL THEN v_reason := 'ADMIN_REMOVED'; v_ended_at := NEW.removed_at;
    ELSIF NOT v_is_open THEN v_reason := 'LISTING_CLOSED'; v_ended_at := clock_timestamp();
    ELSIF v_old_until <= clock_timestamp() THEN v_reason := 'LISTING_EXPIRED'; v_ended_at := v_old_until;
    ELSIF v_current_until <= clock_timestamp() THEN v_reason := 'LISTING_EXPIRED'; v_ended_at := v_current_until;
    ELSE RETURN NEW;
    END IF;

    UPDATE listing_promotions AS promotion
    SET terminated_at = least(promotion.ends_at, greatest(promotion.starts_at, v_ended_at)),
        termination_reason = CASE WHEN promotion.ends_at <= v_ended_at THEN 'TIME_EXPIRED' ELSE v_reason END
    WHERE promotion.listing_type = v_listing_type AND promotion.listing_id = NEW.id
        AND promotion.starts_at IS NOT NULL AND promotion.terminated_at IS NULL AND promotion.disabled_at IS NULL;
    RETURN NEW;
END $$;
