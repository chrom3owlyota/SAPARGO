--
-- PostgreSQL database dump
--

\restrict MCdGYlvx45ZBdh0pEfaYoqtaUNefXXeMwyUMuOOe5Mg9FuuyWwcdwFEZWSifblL

-- Dumped from database version 18.3 (Debian 18.3-1.pgdg13+1)
-- Dumped by pg_dump version 18.3 (Debian 18.3-1.pgdg13+1)

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET transaction_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

--
-- Name: listing_is_boosted(text, uuid); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.listing_is_boosted(text, uuid) RETURNS boolean
    LANGUAGE sql STABLE
    AS $_$select exists (select 1 from promotion_history where listing_type = $1 and listing_id = $2 and kind = 'BOOST' and status = 'ACTIVE')$_$;


--
-- Name: record_status_change(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.record_status_change() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
  action_setting text := nullif(current_setting('sapargo.admin_action', true), '');
BEGIN
  IF TG_OP = 'UPDATE' AND OLD.status IS NOT DISTINCT FROM NEW.status THEN
    RETURN NULL;
  END IF;
  INSERT INTO status_history (entity_type, entity_id, status, admin_action_id)
  VALUES (TG_ARGV[0], NEW.id, NEW.status, action_setting::uuid);
  RETURN NULL;
END;
$$;


SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: admin_actions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.admin_actions (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    admin_id uuid NOT NULL,
    action character varying(40) NOT NULL,
    target_type character varying(30) NOT NULL,
    target_kind character varying(30),
    target_id uuid NOT NULL,
    user_id uuid,
    reason character varying(1000),
    changes text NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT ck_admin_actions_action CHECK (((action)::text = ANY (ARRAY[('RESTRICTION_APPLIED'::character varying)::text, ('RESTRICTION_LIFTED'::character varying)::text, ('LISTING_REMOVED'::character varying)::text, ('ORDER_CANCELLED'::character varying)::text, ('CATALOG_ITEM_CREATED'::character varying)::text, ('CATALOG_ITEM_UPDATED'::character varying)::text, ('CATALOG_ITEM_DELETED'::character varying)::text, ('REVIEW_HIDDEN'::character varying)::text, ('CHAT_VIEWED'::character varying)::text, ('COMPLAINT_REVIEWED'::character varying)::text, ('COMPLAINT_CLOSED'::character varying)::text]))),
    CONSTRAINT ck_admin_actions_reason CHECK ((((reason IS NULL) OR (length(btrim((reason)::text)) > 0)) AND ((reason IS NOT NULL) OR ((action)::text = ANY (ARRAY[('CATALOG_ITEM_CREATED'::character varying)::text, ('CATALOG_ITEM_UPDATED'::character varying)::text, ('CATALOG_ITEM_DELETED'::character varying)::text]))))),
    CONSTRAINT ck_admin_actions_target CHECK (((((target_type)::text = 'RESTRICTION'::text) AND (target_kind IS NULL)) OR (((target_type)::text = 'LISTING'::text) AND ((target_kind)::text = ANY (ARRAY[('TRIP'::character varying)::text, ('CARGO'::character varying)::text, ('ANIMALS'::character varying)::text, ('PARCEL_ORDER'::character varying)::text, ('RIDE_REQUEST'::character varying)::text, ('FREE_TRANSPORT'::character varying)::text]))) OR (((target_type)::text = 'ORDER'::text) AND ((target_kind)::text = ANY (ARRAY[('PASSENGER'::character varying)::text, ('PARCEL'::character varying)::text, ('CARGO'::character varying)::text, ('ANIMALS'::character varying)::text, ('PARCEL_ORDER'::character varying)::text, ('RIDE'::character varying)::text, ('FREE_TRANSPORT'::character varying)::text]))) OR (((target_type)::text = 'CATALOG_ITEM'::text) AND ((target_kind)::text = ANY (ARRAY[('SERVICE_TYPE'::character varying)::text, ('VEHICLE_TYPE'::character varying)::text, ('BODY_TYPE'::character varying)::text, ('PARCEL_CATEGORY'::character varying)::text, ('ANIMAL_TYPE'::character varying)::text]))) OR (((target_type)::text = 'REVIEW'::text) AND (target_kind IS NULL)) OR (((target_type)::text = 'COMPLAINT'::text) AND ((target_kind)::text = 'COMPLAINT'::text))))
);


--
-- Name: balance_operations; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.balance_operations (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    driver_id uuid NOT NULL,
    type character varying(20) NOT NULL,
    amount numeric(19,2) NOT NULL,
    balance_after numeric(19,2) NOT NULL,
    reason character varying(1000) NOT NULL,
    order_type character varying(20),
    order_id uuid,
    order_link character varying(255),
    order_amount numeric(19,2),
    commission_percent numeric(5,2),
    commission_enabled boolean,
    commission_scope character varying(20),
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT balance_operations_commission_percent_check CHECK (((commission_percent >= (0)::numeric) AND (commission_percent <= (100)::numeric))),
    CONSTRAINT balance_operations_order_amount_check CHECK ((order_amount >= (0)::numeric)),
    CONSTRAINT balance_operations_reason_check CHECK ((length(TRIM(BOTH FROM reason)) > 0)),
    CONSTRAINT balance_operations_type_check CHECK (((type)::text = ANY (ARRAY[('TOP_UP'::character varying)::text, ('COMMISSION'::character varying)::text, ('ADJUSTMENT'::character varying)::text, ('REFUND'::character varying)::text]))),
    CONSTRAINT ck_balance_operation_commission CHECK ((((type)::text <> 'COMMISSION'::text) OR ((amount <= (0)::numeric) AND (order_id IS NOT NULL) AND (order_type IS NOT NULL) AND (order_link IS NOT NULL) AND (commission_percent IS NOT NULL) AND (commission_enabled IS NOT NULL)))),
    CONSTRAINT ck_balance_operation_order CHECK ((((order_type IS NULL) AND (order_id IS NULL)) OR ((order_id IS NOT NULL) AND ((order_type)::text = ANY (ARRAY[('PASSENGER'::character varying)::text, ('PARCEL'::character varying)::text, ('CARGO'::character varying)::text, ('ANIMALS'::character varying)::text, ('PARCEL_ORDER'::character varying)::text, ('RIDE'::character varying)::text, ('FREE_TRANSPORT'::character varying)::text])))))
);


--
-- Name: cargo_offers; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.cargo_offers (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    cargo_request_id uuid NOT NULL,
    vehicle_id uuid NOT NULL,
    price numeric(12,2) NOT NULL,
    comment character varying(1000),
    status character varying(30) DEFAULT 'PENDING'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    agreed_vehicle_id uuid,
    agreed_vehicle_type character varying(32),
    agreed_vehicle_brand character varying(100),
    agreed_vehicle_model character varying(100),
    agreed_vehicle_color character varying(100),
    agreed_vehicle_license_plate character varying(30),
    agreed_vehicle_passenger_capacity integer,
    agreed_vehicle_load_capacity_kg numeric(12,3),
    agreed_vehicle_body_type character varying(32),
    agreed_vehicle_supports_animals boolean,
    CONSTRAINT ck_cargo_offers_status CHECK (((status)::text = ANY (ARRAY[('PENDING'::character varying)::text, ('ACCEPTED'::character varying)::text, ('NOT_SELECTED'::character varying)::text, ('WITHDRAWN'::character varying)::text])))
);


--
-- Name: cargo_requests; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.cargo_requests (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    client_id uuid NOT NULL,
    from_label character varying(255) NOT NULL,
    from_latitude numeric(10,7),
    from_longitude numeric(10,7),
    from_locality_key character varying(100),
    from_locality_name character varying(255),
    to_label character varying(255) NOT NULL,
    to_latitude numeric(10,7),
    to_longitude numeric(10,7),
    to_locality_key character varying(100),
    to_locality_name character varying(255),
    departure_at timestamp with time zone NOT NULL,
    cargo_type character varying(200),
    vehicle_type character varying(30) NOT NULL,
    weight_kg numeric(12,3),
    dimensions character varying(1000),
    budget numeric(12,2) NOT NULL,
    comment character varying(1000),
    status character varying(30) DEFAULT 'OPEN'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    loaders integer DEFAULT 0 NOT NULL,
    request_type character varying(20) DEFAULT 'CARGO'::character varying NOT NULL,
    animal_type character varying(30),
    animal_count integer,
    removed_at timestamp with time zone,
    removal_reason character varying(1000),
    animal_type_kind character varying(30) DEFAULT 'ANIMAL_TYPE'::character varying NOT NULL,
    CONSTRAINT ck_cargo_requests_animal_type_kind CHECK (((animal_type_kind)::text = 'ANIMAL_TYPE'::text)),
    CONSTRAINT ck_cargo_requests_kind CHECK (((((request_type)::text = 'CARGO'::text) AND (cargo_type IS NOT NULL) AND (weight_kg IS NOT NULL) AND (weight_kg > (0)::numeric) AND (dimensions IS NOT NULL) AND (animal_type IS NULL) AND (animal_count IS NULL)) OR (((request_type)::text = 'ANIMALS'::text) AND (cargo_type IS NULL) AND (weight_kg IS NULL) AND (dimensions IS NULL) AND (animal_type IS NOT NULL) AND (animal_count IS NOT NULL) AND (animal_count > 0)))),
    CONSTRAINT ck_cargo_requests_loaders CHECK (((loaders >= 0) AND (loaders <= 3))),
    CONSTRAINT ck_cargo_requests_removal CHECK (((removed_at IS NULL) = (removal_reason IS NULL))),
    CONSTRAINT ck_cargo_requests_request_type CHECK (((request_type)::text = ANY (ARRAY[('CARGO'::character varying)::text, ('ANIMALS'::character varying)::text]))),
    CONSTRAINT ck_cargo_requests_status CHECK (((status)::text = ANY (ARRAY[('OPEN'::character varying)::text, ('DRIVER_SELECTED'::character varying)::text, ('CANCELLED'::character varying)::text, ('COMPLETED'::character varying)::text]))),
    CONSTRAINT ck_cargo_requests_vehicle_type CHECK (((((request_type)::text = 'CARGO'::text) AND ((vehicle_type)::text = ANY (ARRAY[('PORTER'::character varying)::text, ('GAZELLE'::character varying)::text, ('TRUCK'::character varying)::text]))) OR (((request_type)::text = 'ANIMALS'::text) AND ((vehicle_type)::text = ANY (ARRAY[('CAR'::character varying)::text, ('MINIVAN'::character varying)::text, ('PORTER'::character varying)::text, ('GAZELLE'::character varying)::text, ('TRUCK'::character varying)::text])))))
);


--
-- Name: catalog_items; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.catalog_items (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    kind character varying(30) NOT NULL,
    code character varying(30) NOT NULL,
    name_ru character varying(100) NOT NULL,
    name_ky character varying(100) NOT NULL,
    active boolean DEFAULT true NOT NULL,
    system boolean DEFAULT false NOT NULL,
    sort_order integer DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_by_id uuid,
    CONSTRAINT ck_catalog_items_code CHECK (((code)::text ~ '^[A-Z][A-Z0-9_]{1,29}$'::text)),
    CONSTRAINT ck_catalog_items_kind CHECK (((kind)::text = ANY (ARRAY[('SERVICE_TYPE'::character varying)::text, ('VEHICLE_TYPE'::character varying)::text, ('BODY_TYPE'::character varying)::text, ('PARCEL_CATEGORY'::character varying)::text, ('ANIMAL_TYPE'::character varying)::text]))),
    CONSTRAINT ck_catalog_items_names CHECK (((length(btrim((name_ru)::text)) > 0) AND (length(btrim((name_ky)::text)) > 0))),
    CONSTRAINT ck_catalog_items_sort CHECK (((sort_order >= 0) AND (sort_order <= 9999)))
);


--
-- Name: chat_auto_replies; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.chat_auto_replies (
    user_id uuid NOT NULL,
    enabled boolean DEFAULT false NOT NULL,
    body character varying(500) DEFAULT ''::character varying NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT ck_chat_auto_replies_body CHECK (((NOT enabled) OR (length(btrim((body)::text)) > 0)))
);


--
-- Name: chat_conversations; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.chat_conversations (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    order_type character varying(20) NOT NULL,
    order_id uuid NOT NULL,
    customer_id uuid NOT NULL,
    driver_id uuid NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT ck_chat_conversations_parties CHECK ((customer_id <> driver_id)),
    CONSTRAINT ck_chat_conversations_type CHECK (((order_type)::text = ANY (ARRAY[('PASSENGER'::character varying)::text, ('PARCEL'::character varying)::text, ('CARGO'::character varying)::text, ('ANIMALS'::character varying)::text, ('PARCEL_ORDER'::character varying)::text, ('RIDE'::character varying)::text, ('FREE_TRANSPORT'::character varying)::text])))
);


--
-- Name: chat_messages; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.chat_messages (
    id bigint NOT NULL,
    conversation_id uuid NOT NULL,
    sender_id uuid NOT NULL,
    client_message_id uuid NOT NULL,
    body character varying(2000) NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    automatic boolean DEFAULT false NOT NULL,
    CONSTRAINT ck_chat_messages_body CHECK ((length(btrim((body)::text)) > 0))
);


--
-- Name: chat_messages_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.chat_messages ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.chat_messages_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: chat_read_states; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.chat_read_states (
    conversation_id uuid NOT NULL,
    user_id uuid NOT NULL,
    last_read_message_id bigint DEFAULT 0 NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: commission_settings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.commission_settings (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    scope character varying(20) NOT NULL,
    service_type character varying(30),
    vehicle_type character varying(30),
    enabled boolean NOT NULL,
    percent numeric(5,2),
    updated_by uuid NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    CONSTRAINT ck_commission_percent CHECK ((((enabled = false) AND (percent IS NULL)) OR ((enabled = true) AND (percent IS NOT NULL) AND ((percent >= (0)::numeric) AND (percent <= (100)::numeric))))),
    CONSTRAINT ck_commission_scope CHECK (((((scope)::text = 'GENERAL'::text) AND (service_type IS NULL) AND (vehicle_type IS NULL)) OR (((scope)::text = 'SERVICE'::text) AND (service_type IS NOT NULL) AND (vehicle_type IS NULL)) OR (((scope)::text = 'VEHICLE'::text) AND (service_type IS NULL) AND (vehicle_type IS NOT NULL))))
);


--
-- Name: complaints; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.complaints (
    id uuid NOT NULL,
    order_type character varying(20) NOT NULL,
    order_id uuid NOT NULL,
    author_id uuid NOT NULL,
    subject_id uuid NOT NULL,
    reason character varying(20) NOT NULL,
    description character varying(1000) NOT NULL,
    status character varying(20) NOT NULL,
    result character varying(20),
    explanation character varying(1000),
    resolved_by_id uuid,
    resolved_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT complaints_check CHECK ((author_id <> subject_id)),
    CONSTRAINT complaints_check1 CHECK (((((status)::text = 'CLOSED'::text) AND (result IS NOT NULL) AND (explanation IS NOT NULL) AND (length(TRIM(BOTH FROM explanation)) > 0) AND (resolved_by_id IS NOT NULL) AND (resolved_at IS NOT NULL)) OR (((status)::text <> 'CLOSED'::text) AND (result IS NULL) AND (explanation IS NULL) AND (resolved_by_id IS NULL) AND (resolved_at IS NULL)))),
    CONSTRAINT complaints_description_check CHECK ((length(TRIM(BOTH FROM description)) > 0)),
    CONSTRAINT complaints_order_type_check CHECK (((order_type)::text = ANY (ARRAY[('PASSENGER'::character varying)::text, ('PARCEL'::character varying)::text, ('CARGO'::character varying)::text, ('ANIMALS'::character varying)::text, ('PARCEL_ORDER'::character varying)::text, ('RIDE'::character varying)::text, ('FREE_TRANSPORT'::character varying)::text]))),
    CONSTRAINT complaints_reason_check CHECK (((reason)::text = ANY (ARRAY[('NO_SHOW'::character varying)::text, ('AGREEMENT'::character varying)::text, ('PAYMENT'::character varying)::text, ('BEHAVIOR'::character varying)::text, ('OTHER'::character varying)::text]))),
    CONSTRAINT complaints_result_check CHECK (((result)::text = ANY (ARRAY[('UPHELD'::character varying)::text, ('REJECTED'::character varying)::text]))),
    CONSTRAINT complaints_status_check CHECK (((status)::text = ANY (ARRAY[('NEW'::character varying)::text, ('IN_REVIEW'::character varying)::text, ('CLOSED'::character varying)::text])))
);


--
-- Name: databasechangelog; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.databasechangelog (
    id character varying(255) NOT NULL,
    author character varying(255) NOT NULL,
    filename character varying(255) NOT NULL,
    dateexecuted timestamp without time zone NOT NULL,
    orderexecuted integer NOT NULL,
    exectype character varying(10) NOT NULL,
    md5sum character varying(35),
    description character varying(255),
    comments character varying(255),
    tag character varying(255),
    liquibase character varying(20),
    contexts character varying(255),
    labels character varying(255),
    deployment_id character varying(10)
);


--
-- Name: databasechangeloglock; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.databasechangeloglock (
    id integer NOT NULL,
    locked boolean NOT NULL,
    lockgranted timestamp without time zone,
    lockedby character varying(255)
);


--
-- Name: driver_balances; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.driver_balances (
    driver_id uuid NOT NULL,
    amount numeric(19,2) DEFAULT 0 NOT NULL
);


--
-- Name: favorites; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.favorites (
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    listing_type character varying(40) NOT NULL,
    listing_id uuid NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: free_transport_requests; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.free_transport_requests (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    free_transport_id uuid NOT NULL,
    client_id uuid NOT NULL,
    requested_date date NOT NULL,
    description character varying(1000) NOT NULL,
    comment character varying(1000),
    status character varying(20) DEFAULT 'PENDING'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT ck_free_transport_requests_description CHECK ((length(TRIM(BOTH FROM description)) > 0)),
    CONSTRAINT ck_free_transport_requests_status CHECK (((status)::text = ANY (ARRAY[('PENDING'::character varying)::text, ('ACCEPTED'::character varying)::text, ('REJECTED'::character varying)::text, ('CANCELLED'::character varying)::text, ('COMPLETED'::character varying)::text, ('CLOSED'::character varying)::text])))
);


--
-- Name: free_transports; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.free_transports (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    driver_id uuid NOT NULL,
    vehicle_id uuid NOT NULL,
    mode character varying(20) NOT NULL,
    from_label character varying(255),
    from_latitude numeric(10,7),
    from_longitude numeric(10,7),
    from_locality_key character varying(100),
    from_locality_name character varying(100),
    to_label character varying(255),
    to_latitude numeric(10,7),
    to_longitude numeric(10,7),
    to_locality_key character varying(100),
    to_locality_name character varying(100),
    area_label character varying(255),
    area_latitude numeric(10,7),
    area_longitude numeric(10,7),
    area_locality_key character varying(100),
    area_locality_name character varying(100),
    available_from timestamp with time zone NOT NULL,
    available_until timestamp with time zone NOT NULL,
    conditions character varying(1000),
    price_unit character varying(20) NOT NULL,
    price numeric(12,2),
    status character varying(30) DEFAULT 'OPEN'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    removed_at timestamp with time zone,
    removal_reason character varying(1000),
    agreed_vehicle_id uuid,
    agreed_vehicle_type character varying(32),
    agreed_vehicle_brand character varying(100),
    agreed_vehicle_model character varying(100),
    agreed_vehicle_color character varying(100),
    agreed_vehicle_license_plate character varying(30),
    agreed_vehicle_passenger_capacity integer,
    agreed_vehicle_load_capacity_kg numeric(12,3),
    agreed_vehicle_body_type character varying(32),
    agreed_vehicle_supports_animals boolean,
    CONSTRAINT ck_free_transports_area_coordinates CHECK (((area_latitude >= ('-90'::integer)::numeric) AND (area_latitude <= (90)::numeric) AND ((area_longitude >= ('-180'::integer)::numeric) AND (area_longitude <= (180)::numeric)))),
    CONSTRAINT ck_free_transports_from_coordinates CHECK (((from_latitude >= ('-90'::integer)::numeric) AND (from_latitude <= (90)::numeric) AND ((from_longitude >= ('-180'::integer)::numeric) AND (from_longitude <= (180)::numeric)))),
    CONSTRAINT ck_free_transports_locations CHECK (((((mode)::text = 'ROUTE'::text) AND (from_label IS NOT NULL) AND (from_latitude IS NOT NULL) AND (from_longitude IS NOT NULL) AND (from_locality_key IS NOT NULL) AND (from_locality_name IS NOT NULL) AND (to_label IS NOT NULL) AND (to_latitude IS NOT NULL) AND (to_longitude IS NOT NULL) AND (to_locality_key IS NOT NULL) AND (to_locality_name IS NOT NULL) AND (area_label IS NULL) AND (area_latitude IS NULL) AND (area_longitude IS NULL) AND (area_locality_key IS NULL) AND (area_locality_name IS NULL)) OR (((mode)::text = 'AREA'::text) AND (from_label IS NULL) AND (from_latitude IS NULL) AND (from_longitude IS NULL) AND (from_locality_key IS NULL) AND (from_locality_name IS NULL) AND (to_label IS NULL) AND (to_latitude IS NULL) AND (to_longitude IS NULL) AND (to_locality_key IS NULL) AND (to_locality_name IS NULL) AND (area_label IS NOT NULL) AND (area_latitude IS NOT NULL) AND (area_longitude IS NOT NULL) AND (area_locality_key IS NOT NULL) AND (area_locality_name IS NOT NULL)))),
    CONSTRAINT ck_free_transports_mode CHECK (((mode)::text = ANY (ARRAY[('ROUTE'::character varying)::text, ('AREA'::character varying)::text]))),
    CONSTRAINT ck_free_transports_period CHECK ((available_until > available_from)),
    CONSTRAINT ck_free_transports_price CHECK (((((price_unit)::text = 'NEGOTIABLE'::text) AND (price IS NULL)) OR (((price_unit)::text = ANY (ARRAY[('PER_TRIP'::character varying)::text, ('PER_HOUR'::character varying)::text])) AND (price IS NOT NULL) AND (price >= (0)::numeric)))),
    CONSTRAINT ck_free_transports_removal CHECK (((removed_at IS NULL) = (removal_reason IS NULL))),
    CONSTRAINT ck_free_transports_status CHECK (((status)::text = ANY (ARRAY[('OPEN'::character varying)::text, ('BOOKED'::character varying)::text, ('WITHDRAWN'::character varying)::text, ('COMPLETED'::character varying)::text]))),
    CONSTRAINT ck_free_transports_to_coordinates CHECK (((to_latitude >= ('-90'::integer)::numeric) AND (to_latitude <= (90)::numeric) AND ((to_longitude >= ('-180'::integer)::numeric) AND (to_longitude <= (180)::numeric))))
);


--
-- Name: listing_promotions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.listing_promotions (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    listing_type character varying(20) NOT NULL,
    listing_id uuid NOT NULL,
    owner_id uuid NOT NULL,
    kind character varying(12) NOT NULL,
    price numeric(10,2) NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    demo_paid_at timestamp with time zone,
    activated_by uuid,
    starts_at timestamp with time zone,
    ends_at timestamp with time zone,
    disabled_by uuid,
    disabled_at timestamp with time zone,
    CONSTRAINT listing_promotions_check CHECK ((((starts_at IS NULL) AND (ends_at IS NULL) AND (activated_by IS NULL)) OR ((starts_at IS NOT NULL) AND (ends_at IS NOT NULL) AND (ends_at > starts_at) AND (activated_by IS NOT NULL) AND (demo_paid_at IS NOT NULL)))),
    CONSTRAINT listing_promotions_check1 CHECK (((disabled_by IS NULL) = (disabled_at IS NULL))),
    CONSTRAINT listing_promotions_listing_type_check CHECK (((listing_type)::text = ANY (ARRAY[('TRIP'::character varying)::text, ('CARGO'::character varying)::text, ('ANIMALS'::character varying)::text, ('PARCEL_ORDER'::character varying)::text, ('RIDE_REQUEST'::character varying)::text, ('FREE_TRANSPORT'::character varying)::text]))),
    CONSTRAINT listing_promotions_price_check CHECK ((price > (0)::numeric))
);


--
-- Name: notifications; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.notifications (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    recipient_id uuid NOT NULL,
    type character varying(40) NOT NULL,
    cargo_request_id uuid,
    cargo_offer_id uuid,
    read_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    admin_action_id uuid,
    restriction_id uuid,
    link character varying(300),
    event_key character varying(200),
    target_type character varying(40),
    target_id uuid,
    reason_code character varying(40),
    CONSTRAINT ck_notifications_type CHECK (((((type)::text = ANY (ARRAY[('CARGO_OFFER_RECEIVED'::character varying)::text, ('CARGO_OFFER_ACCEPTED'::character varying)::text, ('CARGO_OFFER_NOT_SELECTED'::character varying)::text])) AND (cargo_request_id IS NOT NULL) AND (cargo_offer_id IS NOT NULL) AND (admin_action_id IS NULL)) OR (((type)::text = ANY (ARRAY[('ACCOUNT_RESTRICTED'::character varying)::text, ('ACCOUNT_RESTRICTION_LIFTED'::character varying)::text])) AND (admin_action_id IS NOT NULL) AND (restriction_id IS NOT NULL)) OR (((type)::text = ANY (ARRAY[('LISTING_REMOVED'::character varying)::text, ('ORDER_CANCELLED_BY_ADMIN'::character varying)::text, ('REVIEW_HIDDEN'::character varying)::text, ('COMPLAINT_RESOLVED'::character varying)::text])) AND (admin_action_id IS NOT NULL) AND (link IS NOT NULL)) OR (((type)::text = ANY (ARRAY[('REQUEST_RECEIVED'::character varying)::text, ('PRICE_OFFERED'::character varying)::text, ('REQUEST_ACCEPTED'::character varying)::text, ('REQUEST_REJECTED'::character varying)::text, ('OFFER_RECEIVED'::character varying)::text, ('OFFER_ACCEPTED'::character varying)::text, ('OFFER_NOT_SELECTED'::character varying)::text, ('ORDER_CANCELLED'::character varying)::text, ('ORDER_COMPLETED'::character varying)::text, ('REQUEST_CLOSED'::character varying)::text])) AND (target_type IS NOT NULL) AND (target_id IS NOT NULL) AND (link IS NOT NULL) AND (event_key IS NOT NULL))))
);


--
-- Name: parcel_offers; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.parcel_offers (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    parcel_order_id uuid NOT NULL,
    vehicle_id uuid NOT NULL,
    price numeric(12,2) NOT NULL,
    pickup_at timestamp with time zone NOT NULL,
    comment character varying(1000),
    status character varying(30) DEFAULT 'PENDING'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    agreed_vehicle_id uuid,
    agreed_vehicle_type character varying(32),
    agreed_vehicle_brand character varying(100),
    agreed_vehicle_model character varying(100),
    agreed_vehicle_color character varying(100),
    agreed_vehicle_license_plate character varying(30),
    agreed_vehicle_passenger_capacity integer,
    agreed_vehicle_load_capacity_kg numeric(12,3),
    agreed_vehicle_body_type character varying(32),
    agreed_vehicle_supports_animals boolean,
    CONSTRAINT ck_parcel_offers_price CHECK ((price >= (0)::numeric)),
    CONSTRAINT ck_parcel_offers_status CHECK (((status)::text = ANY (ARRAY[('PENDING'::character varying)::text, ('ACCEPTED'::character varying)::text, ('NOT_SELECTED'::character varying)::text, ('WITHDRAWN'::character varying)::text])))
);


--
-- Name: parcel_orders; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.parcel_orders (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    sender_id uuid NOT NULL,
    from_label character varying(255) NOT NULL,
    from_latitude numeric(10,7) NOT NULL,
    from_longitude numeric(10,7) NOT NULL,
    from_locality_key character varying(100) NOT NULL,
    from_locality_name character varying(100) NOT NULL,
    to_label character varying(255) NOT NULL,
    to_latitude numeric(10,7) NOT NULL,
    to_longitude numeric(10,7) NOT NULL,
    to_locality_key character varying(100) NOT NULL,
    to_locality_name character varying(100) NOT NULL,
    category character varying(30) NOT NULL,
    description character varying(1000) NOT NULL,
    weight_kg numeric(12,3) NOT NULL,
    dimensions character varying(200),
    delivery_date date NOT NULL,
    budget numeric(12,2) NOT NULL,
    status character varying(30) DEFAULT 'OPEN'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    removed_at timestamp with time zone,
    removal_reason character varying(1000),
    category_kind character varying(30) DEFAULT 'PARCEL_CATEGORY'::character varying NOT NULL,
    CONSTRAINT ck_parcel_orders_budget CHECK ((budget >= (0)::numeric)),
    CONSTRAINT ck_parcel_orders_category_kind CHECK (((category_kind)::text = 'PARCEL_CATEGORY'::text)),
    CONSTRAINT ck_parcel_orders_coordinates CHECK (((from_latitude >= ('-90'::integer)::numeric) AND (from_latitude <= (90)::numeric) AND ((to_latitude >= ('-90'::integer)::numeric) AND (to_latitude <= (90)::numeric)) AND ((from_longitude >= ('-180'::integer)::numeric) AND (from_longitude <= (180)::numeric)) AND ((to_longitude >= ('-180'::integer)::numeric) AND (to_longitude <= (180)::numeric)))),
    CONSTRAINT ck_parcel_orders_removal CHECK (((removed_at IS NULL) = (removal_reason IS NULL))),
    CONSTRAINT ck_parcel_orders_status CHECK (((status)::text = ANY (ARRAY[('OPEN'::character varying)::text, ('DRIVER_SELECTED'::character varying)::text, ('COMPLETED'::character varying)::text, ('CANCELLED'::character varying)::text]))),
    CONSTRAINT ck_parcel_orders_weight CHECK ((weight_kg > (0)::numeric))
);


--
-- Name: parcel_requests; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.parcel_requests (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    trip_id uuid NOT NULL,
    sender_id uuid NOT NULL,
    description character varying(1000) NOT NULL,
    price numeric(12,2),
    status character varying(20) DEFAULT 'WAITING_PRICE'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT ck_parcel_requests_status CHECK (((status)::text = ANY (ARRAY[('WAITING_PRICE'::character varying)::text, ('PRICE_OFFERED'::character varying)::text, ('CONFIRMED'::character varying)::text, ('REJECTED'::character varying)::text, ('CANCELLED'::character varying)::text, ('CLOSED'::character varying)::text, ('COMPLETED'::character varying)::text])))
);


--
-- Name: passenger_requests; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.passenger_requests (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    trip_id uuid NOT NULL,
    passenger_id uuid NOT NULL,
    agreed_price numeric(12,2),
    status character varying(20) DEFAULT 'PENDING'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT ck_passenger_requests_status CHECK (((status)::text = ANY (ARRAY[('PENDING'::character varying)::text, ('CONFIRMED'::character varying)::text, ('REJECTED'::character varying)::text, ('CANCELLED'::character varying)::text, ('CLOSED'::character varying)::text, ('COMPLETED'::character varying)::text])))
);


--
-- Name: password_reset_tokens; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.password_reset_tokens (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    token_hash character varying(64) NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    used_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: photos; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.photos (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    profile_owner_id uuid,
    vehicle_id uuid,
    cargo_request_id uuid,
    parcel_order_id uuid,
    parcel_request_id uuid,
    storage_key character varying(80) NOT NULL,
    content_type character varying(30) NOT NULL,
    size_bytes bigint NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    complaint_id uuid,
    CONSTRAINT ck_photos_content_type CHECK (((content_type)::text = ANY (ARRAY[('image/jpeg'::character varying)::text, ('image/png'::character varying)::text, ('image/webp'::character varying)::text]))),
    CONSTRAINT ck_photos_single_owner CHECK ((num_nonnulls(profile_owner_id, vehicle_id, cargo_request_id, parcel_order_id, parcel_request_id, complaint_id) = 1)),
    CONSTRAINT ck_photos_size CHECK (((size_bytes > 0) AND (size_bytes <= 5242880)))
);


--
-- Name: promotion_history; Type: VIEW; Schema: public; Owner: -
--

CREATE VIEW public.promotion_history AS
 SELECT id,
    listing_type,
    listing_id,
    owner_id,
    kind,
    price,
    created_at,
    demo_paid_at,
    activated_by,
    starts_at,
    ends_at,
    disabled_by,
    disabled_at,
        CASE
            WHEN (disabled_at IS NOT NULL) THEN 'DISABLED'::text
            WHEN (ends_at <= CURRENT_TIMESTAMP) THEN 'EXPIRED'::text
            WHEN (starts_at IS NOT NULL) THEN 'ACTIVE'::text
            WHEN (demo_paid_at IS NOT NULL) THEN 'AWAITING_ACTIVATION'::text
            ELSE 'AWAITING_PAYMENT'::text
        END AS status
   FROM public.listing_promotions p;


--
-- Name: promotion_tariffs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.promotion_tariffs (
    kind character varying(12) NOT NULL,
    price numeric(10,2) NOT NULL,
    CONSTRAINT promotion_tariffs_kind_check CHECK (((kind)::text = ANY (ARRAY[('BOOST'::character varying)::text, ('HIGHLIGHT'::character varying)::text, ('URGENT'::character varying)::text]))),
    CONSTRAINT promotion_tariffs_price_check CHECK ((price > (0)::numeric))
);


--
-- Name: reviews; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.reviews (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    author_id uuid NOT NULL,
    recipient_id uuid NOT NULL,
    passenger_request_id uuid,
    parcel_request_id uuid,
    cargo_request_id uuid,
    rating smallint NOT NULL,
    text character varying(1000),
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    free_transport_request_id uuid,
    parcel_order_id uuid,
    ride_request_id uuid,
    hidden_at timestamp with time zone,
    hidden_by_id uuid,
    hidden_reason character varying(1000),
    CONSTRAINT ck_reviews_hidden CHECK ((((hidden_at IS NULL) AND (hidden_by_id IS NULL) AND (hidden_reason IS NULL)) OR ((hidden_at IS NOT NULL) AND (hidden_by_id IS NOT NULL) AND (length(btrim((hidden_reason)::text)) > 0)))),
    CONSTRAINT ck_reviews_participants CHECK ((author_id <> recipient_id)),
    CONSTRAINT ck_reviews_rating CHECK (((rating >= 1) AND (rating <= 5))),
    CONSTRAINT ck_reviews_target CHECK ((num_nonnulls(passenger_request_id, parcel_request_id, cargo_request_id, free_transport_request_id, parcel_order_id, ride_request_id) = 1))
);


--
-- Name: ride_offers; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.ride_offers (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    ride_request_id uuid NOT NULL,
    driver_id uuid NOT NULL,
    price numeric(12,2) NOT NULL,
    comment character varying(1000),
    status character varying(20) DEFAULT 'PENDING'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    agreed_vehicle_id uuid,
    agreed_vehicle_type character varying(32),
    agreed_vehicle_brand character varying(100),
    agreed_vehicle_model character varying(100),
    agreed_vehicle_color character varying(100),
    agreed_vehicle_license_plate character varying(30),
    agreed_vehicle_passenger_capacity integer,
    agreed_vehicle_load_capacity_kg numeric(12,3),
    agreed_vehicle_body_type character varying(32),
    agreed_vehicle_supports_animals boolean,
    CONSTRAINT ck_ride_offers_price CHECK ((price >= (0)::numeric))
);


--
-- Name: ride_requests; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.ride_requests (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    passenger_id uuid NOT NULL,
    from_label character varying(255) NOT NULL,
    from_latitude numeric(10,7) NOT NULL,
    from_longitude numeric(10,7) NOT NULL,
    from_locality_key character varying(100) NOT NULL,
    from_locality_name character varying(100) NOT NULL,
    to_label character varying(255) NOT NULL,
    to_latitude numeric(10,7) NOT NULL,
    to_longitude numeric(10,7) NOT NULL,
    to_locality_key character varying(100) NOT NULL,
    to_locality_name character varying(100) NOT NULL,
    departure_at timestamp with time zone NOT NULL,
    passengers integer NOT NULL,
    baggage boolean NOT NULL,
    desired_price numeric(12,2),
    comment character varying(1000),
    contact_method character varying(20) NOT NULL,
    status character varying(30) DEFAULT 'OPEN'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    removed_at timestamp with time zone,
    removal_reason character varying(1000),
    CONSTRAINT ck_ride_requests_coordinates CHECK (((from_latitude >= ('-90'::integer)::numeric) AND (from_latitude <= (90)::numeric) AND ((to_latitude >= ('-90'::integer)::numeric) AND (to_latitude <= (90)::numeric)) AND ((from_longitude >= ('-180'::integer)::numeric) AND (from_longitude <= (180)::numeric)) AND ((to_longitude >= ('-180'::integer)::numeric) AND (to_longitude <= (180)::numeric)))),
    CONSTRAINT ck_ride_requests_passengers CHECK (((passengers >= 1) AND (passengers <= 8))),
    CONSTRAINT ck_ride_requests_price CHECK (((desired_price IS NULL) OR (desired_price >= (0)::numeric))),
    CONSTRAINT ck_ride_requests_removal CHECK (((removed_at IS NULL) = (removal_reason IS NULL)))
);


--
-- Name: roles; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.roles (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    role_name character varying(50) NOT NULL,
    CONSTRAINT ck_roles_role_name CHECK (((role_name)::text = ANY (ARRAY[('CLIENT'::character varying)::text, ('DRIVER'::character varying)::text, ('ADMIN'::character varying)::text])))
);


--
-- Name: status_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.status_history (
    id bigint NOT NULL,
    entity_type character varying(40) NOT NULL,
    entity_id uuid NOT NULL,
    status character varying(30) NOT NULL,
    changed_at timestamp with time zone DEFAULT clock_timestamp() NOT NULL,
    admin_action_id uuid
);


--
-- Name: status_history_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.status_history ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.status_history_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: trips; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.trips (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    driver_id uuid NOT NULL,
    vehicle_id uuid NOT NULL,
    from_label character varying(255) NOT NULL,
    from_latitude numeric(10,7),
    from_longitude numeric(10,7),
    from_locality_key character varying(100),
    from_locality_name character varying(255),
    to_label character varying(255) NOT NULL,
    to_latitude numeric(10,7),
    to_longitude numeric(10,7),
    to_locality_key character varying(100),
    to_locality_name character varying(255),
    departure_at timestamp with time zone NOT NULL,
    offered_seats integer NOT NULL,
    allows_parcels boolean DEFAULT false NOT NULL,
    allows_baggage boolean DEFAULT false NOT NULL,
    comment character varying(1000),
    price_per_passenger numeric(12,2),
    status character varying(20) DEFAULT 'PUBLISHED'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    allows_pickup_at_address boolean DEFAULT false NOT NULL,
    pickup_area character varying(200),
    allows_small_cargo boolean DEFAULT false NOT NULL,
    allows_animals boolean DEFAULT false NOT NULL,
    removed_at timestamp with time zone,
    removal_reason character varying(1000),
    agreed_vehicle_id uuid,
    agreed_vehicle_type character varying(32),
    agreed_vehicle_brand character varying(100),
    agreed_vehicle_model character varying(100),
    agreed_vehicle_color character varying(100),
    agreed_vehicle_license_plate character varying(30),
    agreed_vehicle_passenger_capacity integer,
    agreed_vehicle_load_capacity_kg numeric(12,3),
    agreed_vehicle_body_type character varying(32),
    agreed_vehicle_supports_animals boolean,
    CONSTRAINT ck_trips_pickup_area CHECK ((allows_pickup_at_address OR (pickup_area IS NULL))),
    CONSTRAINT ck_trips_removal CHECK (((removed_at IS NULL) = (removal_reason IS NULL))),
    CONSTRAINT ck_trips_small_cargo CHECK (((NOT allows_small_cargo) OR allows_parcels)),
    CONSTRAINT ck_trips_status CHECK (((status)::text = ANY (ARRAY[('PUBLISHED'::character varying)::text, ('COMPLETED'::character varying)::text, ('CANCELLED'::character varying)::text])))
);


--
-- Name: user_restrictions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_restrictions (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    type character varying(20) NOT NULL,
    reason character varying(1000) NOT NULL,
    ends_at timestamp with time zone,
    created_by_id uuid NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    lifted_at timestamp with time zone,
    lifted_by_id uuid,
    lift_reason character varying(1000),
    CONSTRAINT ck_user_restrictions_lift CHECK ((((lifted_by_id IS NULL) AND (lift_reason IS NULL)) OR ((lifted_by_id IS NOT NULL) AND (lifted_at IS NOT NULL) AND (length(btrim((lift_reason)::text)) > 0)))),
    CONSTRAINT ck_user_restrictions_period CHECK (((ends_at IS NULL) OR (ends_at > created_at))),
    CONSTRAINT ck_user_restrictions_reason CHECK ((length(btrim((reason)::text)) > 0)),
    CONSTRAINT ck_user_restrictions_type CHECK (((type)::text = ANY (ARRAY[('ACTIONS'::character varying)::text, ('LOGIN'::character varying)::text])))
);


--
-- Name: user_roles; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_roles (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    role_id uuid NOT NULL
);


--
-- Name: users; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.users (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    name character varying(100) NOT NULL,
    email character varying(254) NOT NULL,
    password character varying(255) NOT NULL,
    phone character varying(20),
    language character varying(2) DEFAULT 'ru'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    session_version integer DEFAULT 0 NOT NULL,
    version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT ck_users_language CHECK (((language)::text = ANY (ARRAY[('ru'::character varying)::text, ('ky'::character varying)::text])))
);


--
-- Name: vehicles; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.vehicles (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    owner_id uuid NOT NULL,
    vehicle_type character varying(30) NOT NULL,
    brand character varying(100) NOT NULL,
    model character varying(100) NOT NULL,
    license_plate character varying(20) NOT NULL,
    color character varying(100) NOT NULL,
    passenger_capacity integer NOT NULL,
    load_capacity_kg numeric(12,3),
    body_type character varying(20),
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    supports_animal_transport boolean DEFAULT false NOT NULL,
    CONSTRAINT ck_vehicles_body_type CHECK (((body_type IS NULL) OR ((body_type)::text = ANY (ARRAY[('OPEN'::character varying)::text, ('CLOSED'::character varying)::text, ('TENT'::character varying)::text, ('REFRIGERATED'::character varying)::text, ('OTHER'::character varying)::text])))),
    CONSTRAINT ck_vehicles_vehicle_type CHECK (((vehicle_type)::text = ANY (ARRAY[('CAR'::character varying)::text, ('MINIVAN'::character varying)::text, ('PORTER'::character varying)::text, ('GAZELLE'::character varying)::text, ('TRUCK'::character varying)::text])))
);


--
-- Name: admin_actions admin_actions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.admin_actions
    ADD CONSTRAINT admin_actions_pkey PRIMARY KEY (id);


--
-- Name: balance_operations balance_operations_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.balance_operations
    ADD CONSTRAINT balance_operations_pkey PRIMARY KEY (id);


--
-- Name: cargo_offers cargo_offers_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.cargo_offers
    ADD CONSTRAINT cargo_offers_pkey PRIMARY KEY (id);


--
-- Name: cargo_requests cargo_requests_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.cargo_requests
    ADD CONSTRAINT cargo_requests_pkey PRIMARY KEY (id);


--
-- Name: catalog_items catalog_items_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.catalog_items
    ADD CONSTRAINT catalog_items_pkey PRIMARY KEY (id);


--
-- Name: chat_auto_replies chat_auto_replies_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.chat_auto_replies
    ADD CONSTRAINT chat_auto_replies_pkey PRIMARY KEY (user_id);


--
-- Name: chat_conversations chat_conversations_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.chat_conversations
    ADD CONSTRAINT chat_conversations_pkey PRIMARY KEY (id);


--
-- Name: chat_messages chat_messages_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.chat_messages
    ADD CONSTRAINT chat_messages_pkey PRIMARY KEY (id);


--
-- Name: chat_read_states chat_read_states_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.chat_read_states
    ADD CONSTRAINT chat_read_states_pkey PRIMARY KEY (conversation_id, user_id);


--
-- Name: commission_settings commission_settings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.commission_settings
    ADD CONSTRAINT commission_settings_pkey PRIMARY KEY (id);


--
-- Name: complaints complaints_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.complaints
    ADD CONSTRAINT complaints_pkey PRIMARY KEY (id);


--
-- Name: databasechangeloglock databasechangeloglock_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.databasechangeloglock
    ADD CONSTRAINT databasechangeloglock_pkey PRIMARY KEY (id);


--
-- Name: driver_balances driver_balances_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_balances
    ADD CONSTRAINT driver_balances_pkey PRIMARY KEY (driver_id);


--
-- Name: favorites favorites_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.favorites
    ADD CONSTRAINT favorites_pkey PRIMARY KEY (id);


--
-- Name: free_transport_requests free_transport_requests_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.free_transport_requests
    ADD CONSTRAINT free_transport_requests_pkey PRIMARY KEY (id);


--
-- Name: free_transports free_transports_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.free_transports
    ADD CONSTRAINT free_transports_pkey PRIMARY KEY (id);


--
-- Name: listing_promotions listing_promotions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.listing_promotions
    ADD CONSTRAINT listing_promotions_pkey PRIMARY KEY (id);


--
-- Name: notifications notifications_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notifications
    ADD CONSTRAINT notifications_pkey PRIMARY KEY (id);


--
-- Name: parcel_offers parcel_offers_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.parcel_offers
    ADD CONSTRAINT parcel_offers_pkey PRIMARY KEY (id);


--
-- Name: parcel_orders parcel_orders_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.parcel_orders
    ADD CONSTRAINT parcel_orders_pkey PRIMARY KEY (id);


--
-- Name: parcel_requests parcel_requests_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.parcel_requests
    ADD CONSTRAINT parcel_requests_pkey PRIMARY KEY (id);


--
-- Name: passenger_requests passenger_requests_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.passenger_requests
    ADD CONSTRAINT passenger_requests_pkey PRIMARY KEY (id);


--
-- Name: password_reset_tokens password_reset_tokens_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.password_reset_tokens
    ADD CONSTRAINT password_reset_tokens_pkey PRIMARY KEY (id);


--
-- Name: photos photos_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.photos
    ADD CONSTRAINT photos_pkey PRIMARY KEY (id);


--
-- Name: photos photos_storage_key_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.photos
    ADD CONSTRAINT photos_storage_key_key UNIQUE (storage_key);


--
-- Name: promotion_tariffs promotion_tariffs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.promotion_tariffs
    ADD CONSTRAINT promotion_tariffs_pkey PRIMARY KEY (kind);


--
-- Name: reviews reviews_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reviews
    ADD CONSTRAINT reviews_pkey PRIMARY KEY (id);


--
-- Name: ride_offers ride_offers_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ride_offers
    ADD CONSTRAINT ride_offers_pkey PRIMARY KEY (id);


--
-- Name: ride_requests ride_requests_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ride_requests
    ADD CONSTRAINT ride_requests_pkey PRIMARY KEY (id);


--
-- Name: roles roles_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.roles
    ADD CONSTRAINT roles_pkey PRIMARY KEY (id);


--
-- Name: roles roles_role_name_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.roles
    ADD CONSTRAINT roles_role_name_key UNIQUE (role_name);


--
-- Name: status_history status_history_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.status_history
    ADD CONSTRAINT status_history_pkey PRIMARY KEY (id);


--
-- Name: trips trips_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.trips
    ADD CONSTRAINT trips_pkey PRIMARY KEY (id);


--
-- Name: catalog_items uq_catalog_items_kind_code; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.catalog_items
    ADD CONSTRAINT uq_catalog_items_kind_code UNIQUE (kind, code);


--
-- Name: chat_conversations uq_chat_conversations_order; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.chat_conversations
    ADD CONSTRAINT uq_chat_conversations_order UNIQUE (order_type, order_id);


--
-- Name: chat_messages uq_chat_messages_client; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.chat_messages
    ADD CONSTRAINT uq_chat_messages_client UNIQUE (conversation_id, sender_id, client_message_id);


--
-- Name: favorites uq_favorites_user_listing; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.favorites
    ADD CONSTRAINT uq_favorites_user_listing UNIQUE (user_id, listing_type, listing_id);


--
-- Name: notifications uq_notifications_recipient_action; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notifications
    ADD CONSTRAINT uq_notifications_recipient_action UNIQUE (recipient_id, admin_action_id);


--
-- Name: notifications uq_notifications_recipient_type_offer; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notifications
    ADD CONSTRAINT uq_notifications_recipient_type_offer UNIQUE (recipient_id, type, cargo_offer_id);


--
-- Name: password_reset_tokens uq_password_reset_tokens_hash; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.password_reset_tokens
    ADD CONSTRAINT uq_password_reset_tokens_hash UNIQUE (token_hash);


--
-- Name: reviews uq_reviews_cargo; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reviews
    ADD CONSTRAINT uq_reviews_cargo UNIQUE (author_id, cargo_request_id);


--
-- Name: reviews uq_reviews_free_transport; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reviews
    ADD CONSTRAINT uq_reviews_free_transport UNIQUE (author_id, free_transport_request_id);


--
-- Name: reviews uq_reviews_parcel; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reviews
    ADD CONSTRAINT uq_reviews_parcel UNIQUE (author_id, parcel_request_id);


--
-- Name: reviews uq_reviews_parcel_order; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reviews
    ADD CONSTRAINT uq_reviews_parcel_order UNIQUE (author_id, parcel_order_id);


--
-- Name: reviews uq_reviews_passenger; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reviews
    ADD CONSTRAINT uq_reviews_passenger UNIQUE (author_id, passenger_request_id);


--
-- Name: reviews uq_reviews_ride; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reviews
    ADD CONSTRAINT uq_reviews_ride UNIQUE (author_id, ride_request_id);


--
-- Name: user_roles uq_user_roles_user_role; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_roles
    ADD CONSTRAINT uq_user_roles_user_role UNIQUE (user_id, role_id);


--
-- Name: user_restrictions user_restrictions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_restrictions
    ADD CONSTRAINT user_restrictions_pkey PRIMARY KEY (id);


--
-- Name: user_roles user_roles_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_roles
    ADD CONSTRAINT user_roles_pkey PRIMARY KEY (id);


--
-- Name: users users_email_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_email_key UNIQUE (email);


--
-- Name: users users_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_pkey PRIMARY KEY (id);


--
-- Name: vehicles vehicles_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehicles
    ADD CONSTRAINT vehicles_pkey PRIMARY KEY (id);


--
-- Name: idx_admin_actions_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_admin_actions_created ON public.admin_actions USING btree (created_at DESC);


--
-- Name: idx_admin_actions_target; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_admin_actions_target ON public.admin_actions USING btree (target_type, target_id);


--
-- Name: idx_admin_actions_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_admin_actions_user ON public.admin_actions USING btree (user_id);


--
-- Name: idx_catalog_items_kind_sort; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_catalog_items_kind_sort ON public.catalog_items USING btree (kind, sort_order, code);


--
-- Name: idx_complaints_author; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_complaints_author ON public.complaints USING btree (author_id, created_at DESC);


--
-- Name: idx_complaints_queue; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_complaints_queue ON public.complaints USING btree (created_at DESC, id DESC);


--
-- Name: idx_favorites_user_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_favorites_user_created ON public.favorites USING btree (user_id, created_at);


--
-- Name: idx_notifications_recipient_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_notifications_recipient_created ON public.notifications USING btree (recipient_id, created_at DESC);


--
-- Name: idx_photos_complaint; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_photos_complaint ON public.photos USING btree (complaint_id) WHERE (complaint_id IS NOT NULL);


--
-- Name: idx_promotion_listing; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_promotion_listing ON public.listing_promotions USING btree (listing_type, listing_id, kind);


--
-- Name: idx_promotion_queue; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_promotion_queue ON public.listing_promotions USING btree (created_at DESC, id DESC);


--
-- Name: idx_reviews_recipient_visible; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_reviews_recipient_visible ON public.reviews USING btree (recipient_id, created_at DESC) WHERE (hidden_at IS NULL);


--
-- Name: idx_status_history_entity; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_status_history_entity ON public.status_history USING btree (entity_type, entity_id, id);


--
-- Name: idx_user_restrictions_user_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_user_restrictions_user_created ON public.user_restrictions USING btree (user_id, created_at DESC);


--
-- Name: ix_balance_operations_driver; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_balance_operations_driver ON public.balance_operations USING btree (driver_id, created_at DESC, id DESC);


--
-- Name: ix_chat_conversations_customer; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_chat_conversations_customer ON public.chat_conversations USING btree (customer_id);


--
-- Name: ix_chat_conversations_driver; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_chat_conversations_driver ON public.chat_conversations USING btree (driver_id);


--
-- Name: ix_chat_messages_conversation; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_chat_messages_conversation ON public.chat_messages USING btree (conversation_id, id);


--
-- Name: ix_commission_statistics; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_commission_statistics ON public.balance_operations USING btree (created_at) WHERE ((type)::text = 'COMMISSION'::text);


--
-- Name: ix_free_transport_requests_client; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_free_transport_requests_client ON public.free_transport_requests USING btree (client_id, status, created_at, id);


--
-- Name: ix_free_transport_requests_publication; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_free_transport_requests_publication ON public.free_transport_requests USING btree (free_transport_id, created_at, id);


--
-- Name: ix_free_transports_area; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_free_transports_area ON public.free_transports USING btree (area_locality_key, available_from, id);


--
-- Name: ix_free_transports_driver; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_free_transports_driver ON public.free_transports USING btree (driver_id, created_at, id);


--
-- Name: ix_free_transports_route; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_free_transports_route ON public.free_transports USING btree (from_locality_key, to_locality_key, available_from, id);


--
-- Name: ix_free_transports_search; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_free_transports_search ON public.free_transports USING btree (status, available_from, id);


--
-- Name: ix_parcel_offers_order_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_parcel_offers_order_created ON public.parcel_offers USING btree (parcel_order_id, created_at, id);


--
-- Name: ix_parcel_offers_vehicle_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_parcel_offers_vehicle_created ON public.parcel_offers USING btree (vehicle_id, created_at, id);


--
-- Name: ix_parcel_orders_search; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_parcel_orders_search ON public.parcel_orders USING btree (status, delivery_date, id);


--
-- Name: ix_parcel_orders_sender; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_parcel_orders_sender ON public.parcel_orders USING btree (sender_id, created_at, id);


--
-- Name: ix_password_reset_tokens_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_password_reset_tokens_user ON public.password_reset_tokens USING btree (user_id, created_at);


--
-- Name: ix_photos_cargo_request; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_photos_cargo_request ON public.photos USING btree (cargo_request_id, created_at, id) WHERE (cargo_request_id IS NOT NULL);


--
-- Name: ix_photos_parcel_order; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_photos_parcel_order ON public.photos USING btree (parcel_order_id, created_at, id) WHERE (parcel_order_id IS NOT NULL);


--
-- Name: ix_photos_parcel_request; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_photos_parcel_request ON public.photos USING btree (parcel_request_id, created_at, id) WHERE (parcel_request_id IS NOT NULL);


--
-- Name: ix_photos_vehicle; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_photos_vehicle ON public.photos USING btree (vehicle_id, created_at, id) WHERE (vehicle_id IS NOT NULL);


--
-- Name: ix_reviews_recipient_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_reviews_recipient_created ON public.reviews USING btree (recipient_id, created_at DESC, id DESC);


--
-- Name: ix_ride_offers_driver_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_ride_offers_driver_status ON public.ride_offers USING btree (driver_id, status, created_at);


--
-- Name: ix_ride_offers_request_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_ride_offers_request_status ON public.ride_offers USING btree (ride_request_id, status, created_at);


--
-- Name: ix_ride_requests_passenger; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_ride_requests_passenger ON public.ride_requests USING btree (passenger_id, created_at, id);


--
-- Name: ix_ride_requests_search; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_ride_requests_search ON public.ride_requests USING btree (status, departure_at, id);


--
-- Name: ix_status_history_statistics; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_status_history_statistics ON public.status_history USING btree (entity_type, entity_id, status, changed_at) WHERE ((status)::text = ANY (ARRAY[('COMPLETED'::character varying)::text, ('CANCELLED'::character varying)::text]));


--
-- Name: uq_balance_order_commission; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_balance_order_commission ON public.balance_operations USING btree (order_type, order_id) WHERE ((type)::text = 'COMMISSION'::text);


--
-- Name: uq_chat_messages_automatic; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_chat_messages_automatic ON public.chat_messages USING btree (conversation_id, sender_id) WHERE automatic;


--
-- Name: uq_commission_general; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_commission_general ON public.commission_settings USING btree (scope) WHERE ((scope)::text = 'GENERAL'::text);


--
-- Name: uq_commission_service; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_commission_service ON public.commission_settings USING btree (service_type) WHERE ((scope)::text = 'SERVICE'::text);


--
-- Name: uq_commission_vehicle; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_commission_vehicle ON public.commission_settings USING btree (vehicle_type) WHERE ((scope)::text = 'VEHICLE'::text);


--
-- Name: uq_complaints_open; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_complaints_open ON public.complaints USING btree (author_id, order_type, order_id) WHERE ((status)::text <> 'CLOSED'::text);


--
-- Name: uq_free_transport_requests_accepted; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_free_transport_requests_accepted ON public.free_transport_requests USING btree (free_transport_id) WHERE ((status)::text = ANY (ARRAY[('ACCEPTED'::character varying)::text, ('COMPLETED'::character varying)::text]));


--
-- Name: uq_free_transport_requests_active_client; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_free_transport_requests_active_client ON public.free_transport_requests USING btree (free_transport_id, client_id) WHERE ((status)::text = ANY (ARRAY[('PENDING'::character varying)::text, ('ACCEPTED'::character varying)::text]));


--
-- Name: uq_notifications_event_key; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_notifications_event_key ON public.notifications USING btree (event_key);


--
-- Name: uq_passenger_requests_active; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_passenger_requests_active ON public.passenger_requests USING btree (trip_id, passenger_id) WHERE ((status)::text = ANY (ARRAY[('PENDING'::character varying)::text, ('CONFIRMED'::character varying)::text]));


--
-- Name: uq_photos_profile_avatar; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_photos_profile_avatar ON public.photos USING btree (profile_owner_id) WHERE (profile_owner_id IS NOT NULL);


--
-- Name: uq_ride_offers_active_driver_request; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_ride_offers_active_driver_request ON public.ride_offers USING btree (ride_request_id, driver_id) WHERE ((status)::text = 'PENDING'::text);


--
-- Name: uq_user_restrictions_unlifted; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_user_restrictions_unlifted ON public.user_restrictions USING btree (user_id, type) WHERE (lifted_at IS NULL);


--
-- Name: uq_users_email_ci; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_users_email_ci ON public.users USING btree (lower((email)::text));


--
-- Name: uq_vehicles_owner_id; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_vehicles_owner_id ON public.vehicles USING btree (owner_id);


--
-- Name: ux_parcel_offers_one_active_driver; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_parcel_offers_one_active_driver ON public.parcel_offers USING btree (parcel_order_id, vehicle_id) WHERE ((status)::text = ANY (ARRAY[('PENDING'::character varying)::text, ('ACCEPTED'::character varying)::text]));


--
-- Name: ux_parcel_offers_single_selected; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_parcel_offers_single_selected ON public.parcel_offers USING btree (parcel_order_id) WHERE ((status)::text = 'ACCEPTED'::text);


--
-- Name: cargo_offers trg_cargo_offers_status; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_cargo_offers_status AFTER INSERT OR UPDATE OF status ON public.cargo_offers FOR EACH ROW EXECUTE FUNCTION public.record_status_change('CARGO_OFFER');


--
-- Name: cargo_requests trg_cargo_requests_status; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_cargo_requests_status AFTER INSERT OR UPDATE OF status ON public.cargo_requests FOR EACH ROW EXECUTE FUNCTION public.record_status_change('CARGO_REQUEST');


--
-- Name: free_transport_requests trg_free_transport_requests_status; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_free_transport_requests_status AFTER INSERT OR UPDATE OF status ON public.free_transport_requests FOR EACH ROW EXECUTE FUNCTION public.record_status_change('FREE_TRANSPORT_REQUEST');


--
-- Name: free_transports trg_free_transports_status; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_free_transports_status AFTER INSERT OR UPDATE OF status ON public.free_transports FOR EACH ROW EXECUTE FUNCTION public.record_status_change('FREE_TRANSPORT');


--
-- Name: parcel_offers trg_parcel_offers_status; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_parcel_offers_status AFTER INSERT OR UPDATE OF status ON public.parcel_offers FOR EACH ROW EXECUTE FUNCTION public.record_status_change('PARCEL_OFFER');


--
-- Name: parcel_orders trg_parcel_orders_status; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_parcel_orders_status AFTER INSERT OR UPDATE OF status ON public.parcel_orders FOR EACH ROW EXECUTE FUNCTION public.record_status_change('PARCEL_ORDER');


--
-- Name: parcel_requests trg_parcel_requests_status; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_parcel_requests_status AFTER INSERT OR UPDATE OF status ON public.parcel_requests FOR EACH ROW EXECUTE FUNCTION public.record_status_change('PARCEL_REQUEST');


--
-- Name: passenger_requests trg_passenger_requests_status; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_passenger_requests_status AFTER INSERT OR UPDATE OF status ON public.passenger_requests FOR EACH ROW EXECUTE FUNCTION public.record_status_change('PASSENGER_REQUEST');


--
-- Name: ride_offers trg_ride_offers_status; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_ride_offers_status AFTER INSERT OR UPDATE OF status ON public.ride_offers FOR EACH ROW EXECUTE FUNCTION public.record_status_change('RIDE_OFFER');


--
-- Name: ride_requests trg_ride_requests_status; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_ride_requests_status AFTER INSERT OR UPDATE OF status ON public.ride_requests FOR EACH ROW EXECUTE FUNCTION public.record_status_change('RIDE_REQUEST');


--
-- Name: trips trg_trips_status; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_trips_status AFTER INSERT OR UPDATE OF status ON public.trips FOR EACH ROW EXECUTE FUNCTION public.record_status_change('TRIP');


--
-- Name: balance_operations balance_operations_driver_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.balance_operations
    ADD CONSTRAINT balance_operations_driver_id_fkey FOREIGN KEY (driver_id) REFERENCES public.driver_balances(driver_id);


--
-- Name: catalog_items catalog_items_updated_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.catalog_items
    ADD CONSTRAINT catalog_items_updated_by_id_fkey FOREIGN KEY (updated_by_id) REFERENCES public.users(id);


--
-- Name: chat_auto_replies chat_auto_replies_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.chat_auto_replies
    ADD CONSTRAINT chat_auto_replies_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: chat_conversations chat_conversations_customer_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.chat_conversations
    ADD CONSTRAINT chat_conversations_customer_id_fkey FOREIGN KEY (customer_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: chat_conversations chat_conversations_driver_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.chat_conversations
    ADD CONSTRAINT chat_conversations_driver_id_fkey FOREIGN KEY (driver_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: chat_messages chat_messages_conversation_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.chat_messages
    ADD CONSTRAINT chat_messages_conversation_id_fkey FOREIGN KEY (conversation_id) REFERENCES public.chat_conversations(id) ON DELETE CASCADE;


--
-- Name: chat_messages chat_messages_sender_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.chat_messages
    ADD CONSTRAINT chat_messages_sender_id_fkey FOREIGN KEY (sender_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: chat_read_states chat_read_states_conversation_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.chat_read_states
    ADD CONSTRAINT chat_read_states_conversation_id_fkey FOREIGN KEY (conversation_id) REFERENCES public.chat_conversations(id) ON DELETE CASCADE;


--
-- Name: chat_read_states chat_read_states_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.chat_read_states
    ADD CONSTRAINT chat_read_states_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: commission_settings commission_settings_updated_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.commission_settings
    ADD CONSTRAINT commission_settings_updated_by_fkey FOREIGN KEY (updated_by) REFERENCES public.users(id);


--
-- Name: complaints complaints_author_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.complaints
    ADD CONSTRAINT complaints_author_id_fkey FOREIGN KEY (author_id) REFERENCES public.users(id);


--
-- Name: complaints complaints_resolved_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.complaints
    ADD CONSTRAINT complaints_resolved_by_id_fkey FOREIGN KEY (resolved_by_id) REFERENCES public.users(id);


--
-- Name: complaints complaints_subject_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.complaints
    ADD CONSTRAINT complaints_subject_id_fkey FOREIGN KEY (subject_id) REFERENCES public.users(id);


--
-- Name: driver_balances driver_balances_driver_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.driver_balances
    ADD CONSTRAINT driver_balances_driver_id_fkey FOREIGN KEY (driver_id) REFERENCES public.users(id);


--
-- Name: admin_actions fk_admin_actions_admin; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.admin_actions
    ADD CONSTRAINT fk_admin_actions_admin FOREIGN KEY (admin_id) REFERENCES public.users(id);


--
-- Name: cargo_offers fk_cargo_offers_request; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.cargo_offers
    ADD CONSTRAINT fk_cargo_offers_request FOREIGN KEY (cargo_request_id) REFERENCES public.cargo_requests(id);


--
-- Name: cargo_offers fk_cargo_offers_vehicle; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.cargo_offers
    ADD CONSTRAINT fk_cargo_offers_vehicle FOREIGN KEY (vehicle_id) REFERENCES public.vehicles(id);


--
-- Name: cargo_requests fk_cargo_requests_animal_type; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.cargo_requests
    ADD CONSTRAINT fk_cargo_requests_animal_type FOREIGN KEY (animal_type_kind, animal_type) REFERENCES public.catalog_items(kind, code);


--
-- Name: cargo_requests fk_cargo_requests_client; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.cargo_requests
    ADD CONSTRAINT fk_cargo_requests_client FOREIGN KEY (client_id) REFERENCES public.users(id);


--
-- Name: favorites fk_favorites_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.favorites
    ADD CONSTRAINT fk_favorites_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: notifications fk_notifications_cargo_offer; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notifications
    ADD CONSTRAINT fk_notifications_cargo_offer FOREIGN KEY (cargo_offer_id) REFERENCES public.cargo_offers(id) ON DELETE CASCADE;


--
-- Name: notifications fk_notifications_cargo_request; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notifications
    ADD CONSTRAINT fk_notifications_cargo_request FOREIGN KEY (cargo_request_id) REFERENCES public.cargo_requests(id) ON DELETE CASCADE;


--
-- Name: notifications fk_notifications_recipient; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notifications
    ADD CONSTRAINT fk_notifications_recipient FOREIGN KEY (recipient_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: parcel_offers fk_parcel_offers_order; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.parcel_offers
    ADD CONSTRAINT fk_parcel_offers_order FOREIGN KEY (parcel_order_id) REFERENCES public.parcel_orders(id);


--
-- Name: parcel_offers fk_parcel_offers_vehicle; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.parcel_offers
    ADD CONSTRAINT fk_parcel_offers_vehicle FOREIGN KEY (vehicle_id) REFERENCES public.vehicles(id);


--
-- Name: parcel_orders fk_parcel_orders_category; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.parcel_orders
    ADD CONSTRAINT fk_parcel_orders_category FOREIGN KEY (category_kind, category) REFERENCES public.catalog_items(kind, code);


--
-- Name: parcel_orders fk_parcel_orders_sender; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.parcel_orders
    ADD CONSTRAINT fk_parcel_orders_sender FOREIGN KEY (sender_id) REFERENCES public.users(id);


--
-- Name: parcel_requests fk_parcel_requests_sender; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.parcel_requests
    ADD CONSTRAINT fk_parcel_requests_sender FOREIGN KEY (sender_id) REFERENCES public.users(id);


--
-- Name: parcel_requests fk_parcel_requests_trip; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.parcel_requests
    ADD CONSTRAINT fk_parcel_requests_trip FOREIGN KEY (trip_id) REFERENCES public.trips(id);


--
-- Name: passenger_requests fk_passenger_requests_passenger; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.passenger_requests
    ADD CONSTRAINT fk_passenger_requests_passenger FOREIGN KEY (passenger_id) REFERENCES public.users(id);


--
-- Name: passenger_requests fk_passenger_requests_trip; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.passenger_requests
    ADD CONSTRAINT fk_passenger_requests_trip FOREIGN KEY (trip_id) REFERENCES public.trips(id);


--
-- Name: ride_offers fk_ride_offers_driver; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ride_offers
    ADD CONSTRAINT fk_ride_offers_driver FOREIGN KEY (driver_id) REFERENCES public.users(id);


--
-- Name: ride_offers fk_ride_offers_ride_request; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ride_offers
    ADD CONSTRAINT fk_ride_offers_ride_request FOREIGN KEY (ride_request_id) REFERENCES public.ride_requests(id);


--
-- Name: ride_requests fk_ride_requests_passenger; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ride_requests
    ADD CONSTRAINT fk_ride_requests_passenger FOREIGN KEY (passenger_id) REFERENCES public.users(id);


--
-- Name: trips fk_trips_driver; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.trips
    ADD CONSTRAINT fk_trips_driver FOREIGN KEY (driver_id) REFERENCES public.users(id);


--
-- Name: trips fk_trips_vehicle; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.trips
    ADD CONSTRAINT fk_trips_vehicle FOREIGN KEY (vehicle_id) REFERENCES public.vehicles(id);


--
-- Name: user_restrictions fk_user_restrictions_created_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_restrictions
    ADD CONSTRAINT fk_user_restrictions_created_by FOREIGN KEY (created_by_id) REFERENCES public.users(id);


--
-- Name: user_restrictions fk_user_restrictions_lifted_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_restrictions
    ADD CONSTRAINT fk_user_restrictions_lifted_by FOREIGN KEY (lifted_by_id) REFERENCES public.users(id);


--
-- Name: user_restrictions fk_user_restrictions_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_restrictions
    ADD CONSTRAINT fk_user_restrictions_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: user_roles fk_user_roles_role; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_roles
    ADD CONSTRAINT fk_user_roles_role FOREIGN KEY (role_id) REFERENCES public.roles(id);


--
-- Name: user_roles fk_user_roles_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_roles
    ADD CONSTRAINT fk_user_roles_user FOREIGN KEY (user_id) REFERENCES public.users(id);


--
-- Name: vehicles fk_vehicles_owner; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehicles
    ADD CONSTRAINT fk_vehicles_owner FOREIGN KEY (owner_id) REFERENCES public.users(id);


--
-- Name: free_transport_requests free_transport_requests_client_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.free_transport_requests
    ADD CONSTRAINT free_transport_requests_client_id_fkey FOREIGN KEY (client_id) REFERENCES public.users(id);


--
-- Name: free_transport_requests free_transport_requests_free_transport_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.free_transport_requests
    ADD CONSTRAINT free_transport_requests_free_transport_id_fkey FOREIGN KEY (free_transport_id) REFERENCES public.free_transports(id);


--
-- Name: free_transports free_transports_driver_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.free_transports
    ADD CONSTRAINT free_transports_driver_id_fkey FOREIGN KEY (driver_id) REFERENCES public.users(id);


--
-- Name: free_transports free_transports_vehicle_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.free_transports
    ADD CONSTRAINT free_transports_vehicle_id_fkey FOREIGN KEY (vehicle_id) REFERENCES public.vehicles(id);


--
-- Name: listing_promotions listing_promotions_activated_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.listing_promotions
    ADD CONSTRAINT listing_promotions_activated_by_fkey FOREIGN KEY (activated_by) REFERENCES public.users(id);


--
-- Name: listing_promotions listing_promotions_disabled_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.listing_promotions
    ADD CONSTRAINT listing_promotions_disabled_by_fkey FOREIGN KEY (disabled_by) REFERENCES public.users(id);


--
-- Name: listing_promotions listing_promotions_kind_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.listing_promotions
    ADD CONSTRAINT listing_promotions_kind_fkey FOREIGN KEY (kind) REFERENCES public.promotion_tariffs(kind);


--
-- Name: listing_promotions listing_promotions_owner_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.listing_promotions
    ADD CONSTRAINT listing_promotions_owner_id_fkey FOREIGN KEY (owner_id) REFERENCES public.users(id);


--
-- Name: notifications notifications_admin_action_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notifications
    ADD CONSTRAINT notifications_admin_action_id_fkey FOREIGN KEY (admin_action_id) REFERENCES public.admin_actions(id) ON DELETE CASCADE;


--
-- Name: notifications notifications_restriction_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notifications
    ADD CONSTRAINT notifications_restriction_id_fkey FOREIGN KEY (restriction_id) REFERENCES public.user_restrictions(id) ON DELETE CASCADE;


--
-- Name: password_reset_tokens password_reset_tokens_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.password_reset_tokens
    ADD CONSTRAINT password_reset_tokens_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: photos photos_cargo_request_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.photos
    ADD CONSTRAINT photos_cargo_request_id_fkey FOREIGN KEY (cargo_request_id) REFERENCES public.cargo_requests(id) ON DELETE CASCADE;


--
-- Name: photos photos_complaint_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.photos
    ADD CONSTRAINT photos_complaint_id_fkey FOREIGN KEY (complaint_id) REFERENCES public.complaints(id) ON DELETE CASCADE;


--
-- Name: photos photos_parcel_order_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.photos
    ADD CONSTRAINT photos_parcel_order_id_fkey FOREIGN KEY (parcel_order_id) REFERENCES public.parcel_orders(id) ON DELETE CASCADE;


--
-- Name: photos photos_parcel_request_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.photos
    ADD CONSTRAINT photos_parcel_request_id_fkey FOREIGN KEY (parcel_request_id) REFERENCES public.parcel_requests(id) ON DELETE CASCADE;


--
-- Name: photos photos_profile_owner_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.photos
    ADD CONSTRAINT photos_profile_owner_id_fkey FOREIGN KEY (profile_owner_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: photos photos_vehicle_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.photos
    ADD CONSTRAINT photos_vehicle_id_fkey FOREIGN KEY (vehicle_id) REFERENCES public.vehicles(id) ON DELETE CASCADE;


--
-- Name: reviews reviews_author_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reviews
    ADD CONSTRAINT reviews_author_id_fkey FOREIGN KEY (author_id) REFERENCES public.users(id);


--
-- Name: reviews reviews_cargo_request_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reviews
    ADD CONSTRAINT reviews_cargo_request_id_fkey FOREIGN KEY (cargo_request_id) REFERENCES public.cargo_requests(id);


--
-- Name: reviews reviews_free_transport_request_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reviews
    ADD CONSTRAINT reviews_free_transport_request_id_fkey FOREIGN KEY (free_transport_request_id) REFERENCES public.free_transport_requests(id);


--
-- Name: reviews reviews_hidden_by_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reviews
    ADD CONSTRAINT reviews_hidden_by_id_fkey FOREIGN KEY (hidden_by_id) REFERENCES public.users(id);


--
-- Name: reviews reviews_parcel_order_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reviews
    ADD CONSTRAINT reviews_parcel_order_id_fkey FOREIGN KEY (parcel_order_id) REFERENCES public.parcel_orders(id);


--
-- Name: reviews reviews_parcel_request_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reviews
    ADD CONSTRAINT reviews_parcel_request_id_fkey FOREIGN KEY (parcel_request_id) REFERENCES public.parcel_requests(id);


--
-- Name: reviews reviews_passenger_request_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reviews
    ADD CONSTRAINT reviews_passenger_request_id_fkey FOREIGN KEY (passenger_request_id) REFERENCES public.passenger_requests(id);


--
-- Name: reviews reviews_recipient_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reviews
    ADD CONSTRAINT reviews_recipient_id_fkey FOREIGN KEY (recipient_id) REFERENCES public.users(id);


--
-- Name: reviews reviews_ride_request_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reviews
    ADD CONSTRAINT reviews_ride_request_id_fkey FOREIGN KEY (ride_request_id) REFERENCES public.ride_requests(id);


--
-- Name: status_history status_history_admin_action_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.status_history
    ADD CONSTRAINT status_history_admin_action_id_fkey FOREIGN KEY (admin_action_id) REFERENCES public.admin_actions(id) ON DELETE SET NULL;


--
-- PostgreSQL database dump complete
--

\unrestrict MCdGYlvx45ZBdh0pEfaYoqtaUNefXXeMwyUMuOOe5Mg9FuuyWwcdwFEZWSifblL

