--liquibase formatted sql
--changeset sapargo:043-english-language
ALTER TABLE users DROP CONSTRAINT ck_users_language;
ALTER TABLE users ADD CONSTRAINT ck_users_language CHECK (language IN ('ru', 'ky', 'en'));
