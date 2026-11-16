--liquibase formatted sql
--changeset sapargo:033-publication-contacts

ALTER TABLE trips
    ADD COLUMN contact_method VARCHAR(10) CHECK (contact_method IN ('CALL', 'WHATSAPP', 'TELEGRAM')),
    ADD COLUMN telegram_contact VARCHAR(100),
    ADD CONSTRAINT ck_trips_telegram_contact CHECK (
        (contact_method IS NOT DISTINCT FROM 'TELEGRAM') = (telegram_contact IS NOT NULL)
    );

ALTER TABLE cargo_requests
    ADD COLUMN contact_method VARCHAR(10) CHECK (contact_method IN ('CALL', 'WHATSAPP', 'TELEGRAM')),
    ADD COLUMN telegram_contact VARCHAR(100),
    ADD CONSTRAINT ck_cargo_requests_telegram_contact CHECK (
        (contact_method IS NOT DISTINCT FROM 'TELEGRAM') = (telegram_contact IS NOT NULL)
    );

ALTER TABLE parcel_orders
    ADD COLUMN contact_method VARCHAR(10) CHECK (contact_method IN ('CALL', 'WHATSAPP', 'TELEGRAM')),
    ADD COLUMN telegram_contact VARCHAR(100),
    ADD CONSTRAINT ck_parcel_orders_telegram_contact CHECK (
        (contact_method IS NOT DISTINCT FROM 'TELEGRAM') = (telegram_contact IS NOT NULL)
    );

ALTER TABLE free_transports
    ADD COLUMN contact_method VARCHAR(10) CHECK (contact_method IN ('CALL', 'WHATSAPP', 'TELEGRAM')),
    ADD COLUMN telegram_contact VARCHAR(100),
    ADD CONSTRAINT ck_free_transports_telegram_contact CHECK (
        (contact_method IS NOT DISTINCT FROM 'TELEGRAM') = (telegram_contact IS NOT NULL)
    );

--rollback ALTER TABLE trips DROP COLUMN telegram_contact, DROP COLUMN contact_method;
--rollback ALTER TABLE cargo_requests DROP COLUMN telegram_contact, DROP COLUMN contact_method;
--rollback ALTER TABLE parcel_orders DROP COLUMN telegram_contact, DROP COLUMN contact_method;
--rollback ALTER TABLE free_transports DROP COLUMN telegram_contact, DROP COLUMN contact_method;
