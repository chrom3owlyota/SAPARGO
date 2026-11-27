--liquibase formatted sql
--changeset sapargo:038-parcel-delivery-time
ALTER TABLE parcel_orders ADD COLUMN delivery_time TIME;
--rollback ALTER TABLE parcel_orders DROP COLUMN delivery_time;
