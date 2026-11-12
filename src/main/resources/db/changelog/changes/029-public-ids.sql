--liquibase formatted sql
--changeset yan:029-public-ids splitStatements:false

CREATE TABLE public_ids (
    public_id varchar(11) PRIMARY KEY CHECK (public_id ~ '^SGO[A-Z0-9]{8}$'),
    entity_table varchar(40) NOT NULL,
    entity_id uuid NOT NULL,
    UNIQUE (entity_table, entity_id)
);

CREATE FUNCTION reserve_public_id(target_table text, target_id uuid) RETURNS varchar AS $$
DECLARE
    result varchar(11);
    attempt integer;
BEGIN
    FOR attempt IN 1..100 LOOP
        SELECT public_id INTO result FROM public_ids
        WHERE entity_table = target_table AND entity_id = target_id;
        IF FOUND THEN RETURN result; END IF;

        SELECT 'SGO' || string_agg(substr('ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789',
            1 + floor(random() * 36)::integer, 1), '') INTO result
        FROM generate_series(1, 8);
        INSERT INTO public_ids(public_id, entity_table, entity_id)
        VALUES (result, target_table, target_id)
        ON CONFLICT DO NOTHING
        RETURNING public_id INTO result;
        IF FOUND THEN RETURN result; END IF;
    END LOOP;
    RAISE EXCEPTION 'Could not reserve a public ID';
END;
$$ LANGUAGE plpgsql;

CREATE FUNCTION assign_public_id() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NEW.public_id IS NOT NULL THEN
            RAISE EXCEPTION 'Public IDs are assigned by the server' USING ERRCODE = '23514';
        END IF;
        NEW.public_id := reserve_public_id(TG_TABLE_NAME, NEW.id);
    ELSIF NEW.public_id IS DISTINCT FROM OLD.public_id OR NEW.id IS DISTINCT FROM OLD.id THEN
        RAISE EXCEPTION 'Public IDs and their owners are immutable' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

DO $$
DECLARE
    target text;
BEGIN
    FOREACH target IN ARRAY ARRAY['trips', 'passenger_requests', 'parcel_requests', 'cargo_requests',
            'parcel_orders', 'ride_requests', 'free_transports', 'free_transport_requests'] LOOP
        EXECUTE format('ALTER TABLE %I ADD COLUMN public_id varchar(11)', target);
        EXECUTE format('UPDATE %I SET public_id = reserve_public_id(%L, id)', target, target);
        EXECUTE format('ALTER TABLE %I ALTER COLUMN public_id SET NOT NULL', target);
        EXECUTE format('ALTER TABLE %I ADD UNIQUE (public_id)', target);
        EXECUTE format('ALTER TABLE %I ADD FOREIGN KEY (public_id) REFERENCES public_ids(public_id)', target);
        EXECUTE format('CREATE TRIGGER assign_public_id BEFORE INSERT OR UPDATE ON %I
            FOR EACH ROW EXECUTE FUNCTION assign_public_id()', target);
    END LOOP;
END;
$$;

CREATE FUNCTION keep_public_id_reservations() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'Issued public IDs must be retained' USING ERRCODE = '23514';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER keep_public_id_reservations BEFORE UPDATE OR DELETE ON public_ids
FOR EACH ROW EXECUTE FUNCTION keep_public_id_reservations();
