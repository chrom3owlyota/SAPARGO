--liquibase formatted sql
--changeset sapargo:034-free-transport-agreed-price

ALTER TABLE free_transport_requests
    ADD COLUMN agreed_price NUMERIC(12, 2) CHECK (agreed_price >= 0);

--rollback ALTER TABLE free_transport_requests DROP COLUMN agreed_price;
