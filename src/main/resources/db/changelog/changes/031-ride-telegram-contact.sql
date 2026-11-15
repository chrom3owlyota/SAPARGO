--liquibase formatted sql
--changeset sapargo:031-ride-telegram-contact
ALTER TABLE ride_requests ADD COLUMN telegram_contact VARCHAR(33);
--rollback ALTER TABLE ride_requests DROP COLUMN telegram_contact;
