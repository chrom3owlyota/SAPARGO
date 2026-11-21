--liquibase formatted sql
--changeset sapargo:034-cargo-dimensions

ALTER TABLE cargo_requests
    ADD COLUMN length_m NUMERIC(4, 2),
    ADD COLUMN width_m NUMERIC(4, 2),
    ADD COLUMN height_m NUMERIC(4, 2),
    ADD CONSTRAINT ck_cargo_requests_size_range CHECK (
        (length_m IS NULL OR length_m BETWEEN 0.01 AND 30)
        AND (width_m IS NULL OR width_m BETWEEN 0.01 AND 30)
        AND (height_m IS NULL OR height_m BETWEEN 0.01 AND 30)
    ),
    ADD CONSTRAINT ck_cargo_requests_size_complete CHECK (
        (length_m IS NULL AND width_m IS NULL AND height_m IS NULL)
        OR (length_m IS NOT NULL AND width_m IS NOT NULL AND height_m IS NOT NULL)
    ),
    ADD CONSTRAINT ck_cargo_requests_size_kind CHECK (request_type = 'CARGO' OR length_m IS NULL);