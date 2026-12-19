--liquibase formatted sql
--changeset sapargo:051-negotiable-budgets
-- A NULL budget denotes a negotiable listing. Existing amounts are preserved.
ALTER TABLE cargo_requests ALTER COLUMN budget DROP NOT NULL;
ALTER TABLE parcel_orders ALTER COLUMN budget DROP NOT NULL;
