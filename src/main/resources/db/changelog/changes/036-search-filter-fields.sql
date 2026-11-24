--liquibase formatted sql
--changeset sapargo:036-search-filter-fields
ALTER TABLE trips ADD COLUMN parcel_price NUMERIC(12, 2);
ALTER TABLE trips ADD CONSTRAINT trips_parcel_price_nonnegative CHECK (parcel_price IS NULL OR parcel_price >= 0);
ALTER TABLE ride_requests ADD COLUMN vehicle_type VARCHAR(32);
ALTER TABLE parcel_orders ADD COLUMN vehicle_type VARCHAR(32);
--rollback ALTER TABLE parcel_orders DROP COLUMN vehicle_type;
--rollback ALTER TABLE ride_requests DROP COLUMN vehicle_type;
--rollback ALTER TABLE trips DROP COLUMN parcel_price;
