--liquibase formatted sql
--changeset sapargo:039-delivery-size-and-recipient
-- Existing text, metre dimensions and recipient snapshots remain intact.
ALTER TABLE cargo_requests
    ALTER COLUMN length_m TYPE NUMERIC(6,4),
    ALTER COLUMN width_m TYPE NUMERIC(6,4),
    ALTER COLUMN height_m TYPE NUMERIC(6,4);
ALTER TABLE cargo_requests DROP CONSTRAINT ck_animal_recipient;
ALTER TABLE cargo_requests ADD CONSTRAINT ck_delivery_recipient CHECK (
    (recipient_type IS NULL AND recipient_name IS NULL AND recipient_phone IS NULL AND handover_comment IS NULL)
    OR (recipient_type IN ('SENDER','OTHER') AND recipient_name IS NOT NULL AND length(trim(recipient_name)) > 0
        AND recipient_phone IS NOT NULL AND length(trim(recipient_phone)) > 0)
);
ALTER TABLE free_transports ADD COLUMN allows_pets BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE parcel_orders
    ADD COLUMN length_cm NUMERIC(8,2), ADD COLUMN width_cm NUMERIC(8,2), ADD COLUMN height_cm NUMERIC(8,2),
    ADD COLUMN recipient_type VARCHAR(16), ADD COLUMN recipient_name VARCHAR(100),
    ADD COLUMN recipient_phone VARCHAR(20), ADD COLUMN handover_comment VARCHAR(1000),
    ADD CONSTRAINT ck_parcel_order_size CHECK (
        (length_cm IS NULL AND width_cm IS NULL AND height_cm IS NULL)
        OR (length_cm IS NOT NULL AND width_cm IS NOT NULL AND height_cm IS NOT NULL
            AND length_cm > 0 AND width_cm > 0 AND height_cm > 0)),
    ADD CONSTRAINT ck_parcel_order_recipient CHECK (
        (recipient_type IS NULL AND recipient_name IS NULL AND recipient_phone IS NULL AND handover_comment IS NULL)
        OR (recipient_type IN ('SENDER','OTHER') AND recipient_name IS NOT NULL AND length(trim(recipient_name)) > 0
            AND recipient_phone IS NOT NULL AND length(trim(recipient_phone)) > 0));
ALTER TABLE parcel_requests
    ADD COLUMN length_cm NUMERIC(8,2), ADD COLUMN width_cm NUMERIC(8,2), ADD COLUMN height_cm NUMERIC(8,2),
    ADD COLUMN recipient_type VARCHAR(16), ADD COLUMN recipient_name VARCHAR(100),
    ADD COLUMN recipient_phone VARCHAR(20), ADD COLUMN handover_comment VARCHAR(1000),
    ADD CONSTRAINT ck_trip_parcel_size CHECK (
        (length_cm IS NULL AND width_cm IS NULL AND height_cm IS NULL)
        OR (length_cm IS NOT NULL AND width_cm IS NOT NULL AND height_cm IS NOT NULL
            AND length_cm > 0 AND width_cm > 0 AND height_cm > 0)),
    ADD CONSTRAINT ck_trip_parcel_recipient CHECK (
        (recipient_type IS NULL AND recipient_name IS NULL AND recipient_phone IS NULL AND handover_comment IS NULL)
        OR (recipient_type IN ('SENDER','OTHER') AND recipient_name IS NOT NULL AND length(trim(recipient_name)) > 0
            AND recipient_phone IS NOT NULL AND length(trim(recipient_phone)) > 0));
ALTER TABLE free_transport_requests
    ADD COLUMN length_cm NUMERIC(8,2), ADD COLUMN width_cm NUMERIC(8,2), ADD COLUMN height_cm NUMERIC(8,2),
    ADD COLUMN recipient_type VARCHAR(16), ADD COLUMN recipient_name VARCHAR(100),
    ADD COLUMN recipient_phone VARCHAR(20), ADD COLUMN handover_comment VARCHAR(1000),
    ADD CONSTRAINT ck_free_request_size CHECK (
        (length_cm IS NULL AND width_cm IS NULL AND height_cm IS NULL)
        OR (length_cm IS NOT NULL AND width_cm IS NOT NULL AND height_cm IS NOT NULL
            AND length_cm > 0 AND width_cm > 0 AND height_cm > 0)),
    ADD CONSTRAINT ck_free_request_recipient CHECK (
        (recipient_type IS NULL AND recipient_name IS NULL AND recipient_phone IS NULL AND handover_comment IS NULL)
        OR (recipient_type IN ('SENDER','OTHER') AND recipient_name IS NOT NULL AND length(trim(recipient_name)) > 0
            AND recipient_phone IS NOT NULL AND length(trim(recipient_phone)) > 0));
