-- =====================================================================================================================
-- RDS basisschema (vervangt V1 t/m V30)
--
-- Bouwt de database zoals die na V30 was, zonder inhoud. Alleen de vaste gegevens die de applicatie nodig heeft:
-- - de authorities, hun onderlinge vereisten en de sjablonen van de systeemrollen (ADMIN, MANAGER, EMPLOYEE);
-- - de platformorganisatie "RDS Platform" met haar ADMIN-rol en één ADMIN-gebruiker: admin / password123.
--
-- Klantorganisaties en hun gegevens horen hier niet: de startdata van De Kwinne staat in db/seed (alleen de app),
-- de testdata in src/test/resources/db/testdata (alleen de tests).
--
-- Het schema is gegenereerd met pg_dump --schema-only na V1-V30. Wijzigingen gaan voortaan weer via een nieuwe
-- migratie (V3, V4, ...); pas dit bestand niet meer aan.
-- =====================================================================================================================

CREATE FUNCTION bump_authz_version_on_account_access() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF NEW.locked IS DISTINCT FROM OLD.locked OR NEW.expires_at IS DISTINCT FROM OLD.expires_at THEN
        NEW.authz_version := OLD.authz_version + 1;
    END IF;
    RETURN NEW;
END $$;

CREATE FUNCTION bump_authz_version_on_account_role() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    UPDATE account SET authz_version = authz_version + 1 WHERE account_id = COALESCE(NEW.account_id, OLD.account_id);
    RETURN NULL;
END $$;

CREATE FUNCTION bump_authz_version_on_role_authority() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    UPDATE account SET authz_version = authz_version + 1
    WHERE account_id IN (SELECT account_id FROM account_role WHERE role_id = COALESCE(NEW.role_id, OLD.role_id));
    RETURN NULL;
END $$;

CREATE FUNCTION forbid_booking_status_change_change() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    RAISE EXCEPTION 'booking_status_change is alleen-toevoegen: een statuswijziging wijzigen of verwijderen is niet toegestaan'
        USING ERRCODE = 'integrity_constraint_violation';
END;
$$;

CREATE FUNCTION forbid_payment_delete() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    RAISE EXCEPTION '% mag niet worden verwijderd: een betaling en haar statushistorie blijven altijd bewaard', TG_TABLE_NAME
        USING ERRCODE = 'integrity_constraint_violation';
END;
$$;

CREATE FUNCTION forbid_payment_link_delete() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    RAISE EXCEPTION 'booking_mollie_payment: een koppeling tussen een betaling en een boeking wordt nooit verwijderd (gebruik een herkoppeling met reden)'
        USING ERRCODE = 'integrity_constraint_violation';
END;
$$;

CREATE FUNCTION forbid_payment_status_entry_update() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    RAISE EXCEPTION 'mollie_payment_status_entry is alleen-toevoegen: een regel wijzigen is niet toegestaan (voeg een nieuwe regel toe)'
        USING ERRCODE = 'integrity_constraint_violation';
END;
$$;

CREATE FUNCTION forbid_relink_change() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    RAISE EXCEPTION 'booking_mollie_payment_relink is alleen-toevoegen: een herkoppeling wijzigen of verwijderen is niet toegestaan'
        USING ERRCODE = 'integrity_constraint_violation';
END;
$$;

CREATE FUNCTION forbid_sent_email_change() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    RAISE EXCEPTION 'sent_email is alleen-toevoegen: een verzonden e-mail wijzigen of verwijderen is niet toegestaan'
        USING ERRCODE = 'integrity_constraint_violation';
END;
$$;

CREATE FUNCTION guard_payment_link_update() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF NEW.mollie_payment_id IS DISTINCT FROM OLD.mollie_payment_id THEN
        RAISE EXCEPTION 'booking_mollie_payment: de betaling van een koppeling kan niet worden gewijzigd'
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    IF NEW.booking_id IS DISTINCT FROM OLD.booking_id AND NOT EXISTS (
            SELECT 1 FROM (
                SELECT from_booking_id, to_booking_id
                FROM booking_mollie_payment_relink
                WHERE mollie_payment_id = OLD.mollie_payment_id
                ORDER BY relink_seq DESC
                LIMIT 1) newest
            WHERE newest.from_booking_id = OLD.booking_id AND newest.to_booking_id = NEW.booking_id) THEN
        RAISE EXCEPTION 'booking_mollie_payment: een betaling kan alleen met een geregistreerde herkoppeling (met reden) naar een andere boeking'
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    RETURN NEW;
END;
$$;

CREATE FUNCTION prevent_platform_organization_delete() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF OLD.platform THEN
        RAISE EXCEPTION 'De platformorganisatie kan niet worden verwijderd' USING ERRCODE = 'restrict_violation';
    END IF;
    RETURN OLD;
END $$;

CREATE FUNCTION protect_authorization_log() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF TG_OP = 'DELETE' AND NOT EXISTS (SELECT 1 FROM organization WHERE organization_id = OLD.tenant_organization) THEN
        RETURN OLD;
    END IF;
    RAISE EXCEPTION 'Het rechtenlogboek kan niet worden gewijzigd' USING ERRCODE = 'restrict_violation';
END $$;

CREATE FUNCTION protect_system_role_authorities() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF current_setting('rds.sync_system_roles', true) = 'on' THEN
        RETURN COALESCE(NEW, OLD);
    END IF;
    IF EXISTS (SELECT 1 FROM role WHERE role_id = COALESCE(NEW.role_id, OLD.role_id) AND system_key IS NOT NULL) THEN
        RAISE EXCEPTION 'Systeemrollen liggen vast: wijzig system_role_template en roep sync_system_roles() aan'
            USING ERRCODE = 'restrict_violation';
    END IF;
    RETURN COALESCE(NEW, OLD);
END $$;

CREATE FUNCTION protect_system_roles() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NEW.system_key = 'ADMIN'
           AND NOT EXISTS (SELECT 1 FROM organization WHERE organization_id = NEW.tenant_organization AND platform) THEN
            RAISE EXCEPTION 'De rol ADMIN bestaat alleen in de platformorganisatie' USING ERRCODE = 'restrict_violation';
        END IF;
        RETURN NEW;
    END IF;
    IF TG_OP = 'UPDATE' THEN
        IF OLD.system_key IS NOT NULL
           AND (NEW.description <> OLD.description
                OR NEW.system_key IS DISTINCT FROM OLD.system_key
                OR NEW.tenant_organization <> OLD.tenant_organization) THEN
            RAISE EXCEPTION 'Systeemrollen liggen vast' USING ERRCODE = 'restrict_violation';
        END IF;
        IF OLD.system_key IS NULL AND NEW.system_key IS NOT NULL THEN
            RAISE EXCEPTION 'Een eigen rol kan geen systeemrol worden' USING ERRCODE = 'restrict_violation';
        END IF;
        RETURN NEW;
    END IF;
    -- DELETE: alleen als de organisatie zelf wordt verwijderd.
    IF OLD.system_key IS NOT NULL AND EXISTS (SELECT 1 FROM organization WHERE organization_id = OLD.tenant_organization) THEN
        RAISE EXCEPTION 'Systeemrollen liggen vast' USING ERRCODE = 'restrict_violation';
    END IF;
    RETURN OLD;
END $$;

CREATE FUNCTION sync_system_roles() RETURNS void
    LANGUAGE plpgsql
    AS $$
BEGIN
    PERFORM set_config('rds.sync_system_roles', 'on', true);
    DELETE FROM role_authority ra
    USING role r
    WHERE r.role_id = ra.role_id
      AND r.system_key IS NOT NULL
      AND NOT EXISTS (SELECT 1 FROM system_role_template t WHERE t.system_key = r.system_key AND t.authority_id = ra.authority_id);
    INSERT INTO role_authority (role_id, authority_id, created_at)
    SELECT r.role_id, t.authority_id, now()
    FROM role r
    JOIN system_role_template t ON t.system_key = r.system_key
    ON CONFLICT DO NOTHING;
    PERFORM set_config('rds.sync_system_roles', 'off', true);
END $$;

CREATE TABLE accommodation (
    accommodation_id uuid NOT NULL,
    key character varying(255),
    name character varying(255) NOT NULL,
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    modified_at timestamp without time zone,
    modified_by uuid,
    tenant_organization uuid NOT NULL,
    listed boolean DEFAULT true NOT NULL,
    CONSTRAINT accommodation_listed_key_check CHECK (((NOT listed) OR ((key IS NOT NULL) AND (btrim((key)::text) <> ''::text))))
);

CREATE TABLE accommodation_address (
    accommodation_id uuid NOT NULL,
    address_id uuid NOT NULL,
    created_at timestamp without time zone DEFAULT now() NOT NULL,
    created_by uuid
);

CREATE TABLE accommodation_supplier (
    accommodation_id uuid NOT NULL,
    supplier_id uuid NOT NULL,
    created_at timestamp without time zone DEFAULT now() NOT NULL,
    created_by uuid
);

CREATE TABLE account (
    account_id uuid NOT NULL,
    user_name character varying(255) NOT NULL,
    password_hash character varying(255) NOT NULL,
    person_id uuid NOT NULL,
    locked boolean DEFAULT false NOT NULL,
    must_change_password boolean DEFAULT false NOT NULL,
    totp_secret character varying(255),
    totp_enabled boolean DEFAULT false NOT NULL,
    totp_verified boolean DEFAULT false NOT NULL,
    recovery_codes text,
    expires_at timestamp without time zone,
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    modified_at timestamp without time zone,
    modified_by uuid,
    tenant_organization uuid NOT NULL,
    authz_version integer DEFAULT 0 NOT NULL
);

CREATE TABLE account_role (
    account_id uuid NOT NULL,
    role_id uuid NOT NULL,
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    modified_at timestamp without time zone,
    modified_by uuid,
    tenant_organization uuid NOT NULL
);

CREATE TABLE activity (
    activity_id uuid NOT NULL,
    name character varying(255) NOT NULL,
    description character varying(255),
    activity_type character varying(255) NOT NULL,
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    modified_at timestamp without time zone,
    modified_by uuid,
    tenant_organization uuid NOT NULL,
    listed boolean DEFAULT true NOT NULL
);

CREATE TABLE address (
    address_id uuid NOT NULL,
    street character varying(255),
    housenumber integer,
    housenumber_addition character varying(255),
    postalcode character varying(255),
    city character varying(255),
    country character varying(255),
    addressrole character varying(255) NOT NULL,
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    modified_at timestamp without time zone,
    modified_by uuid,
    tenant_organization uuid NOT NULL
);

CREATE TABLE authority (
    authority_id uuid NOT NULL,
    description character varying(255) NOT NULL,
    domain character varying(50) NOT NULL,
    tenant_assignable boolean DEFAULT true NOT NULL,
    introduced_at date DEFAULT '2026-01-01'::date NOT NULL
);

CREATE TABLE authority_requires (
    authority_id uuid NOT NULL,
    required_authority_id uuid NOT NULL,
    CONSTRAINT chk_authority_requires_not_itself CHECK ((authority_id <> required_authority_id))
);

CREATE TABLE authorization_log (
    authorization_log_id uuid NOT NULL,
    tenant_organization uuid NOT NULL,
    action character varying(30) NOT NULL,
    role_id uuid,
    role_name character varying(255),
    authority character varying(255),
    account_id uuid,
    account_user_name character varying(255),
    details text,
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    created_by_name character varying(255),
    CONSTRAINT authorization_log_action_check CHECK (((action)::text = ANY ((ARRAY['ROLE_CREATED'::character varying, 'ROLE_RENAMED'::character varying, 'ROLE_DELETED'::character varying, 'AUTHORITY_ADDED'::character varying, 'AUTHORITY_REMOVED'::character varying, 'ROLE_ASSIGNED'::character varying, 'ROLE_REVOKED'::character varying])::text[])))
);

CREATE TABLE booker (
    booker_id uuid NOT NULL,
    firstname character varying(255),
    prefix character varying(255),
    lastname character varying(255),
    callsign character varying(255),
    telephone character varying(255),
    emailaddress character varying(255),
    gender character varying(255),
    birthdate date,
    initials character varying(255),
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    modified_at timestamp without time zone,
    modified_by uuid,
    tenant_organization uuid NOT NULL,
    status character varying(255) NOT NULL,
    CONSTRAINT booker_status_check CHECK (((status)::text = ANY ((ARRAY['PROSPECT'::character varying, 'ACTIVE'::character varying, 'NIETACTIEF'::character varying])::text[])))
);

CREATE TABLE booker_address (
    booker_id uuid NOT NULL,
    address_id uuid NOT NULL,
    created_at timestamp without time zone DEFAULT now() NOT NULL,
    created_by uuid
);

CREATE TABLE booking (
    booking_id uuid NOT NULL,
    booker_id uuid,
    booking_number character varying(255) NOT NULL,
    booking_status character varying(255) NOT NULL,
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    modified_at timestamp without time zone,
    modified_by uuid,
    tenant_organization uuid NOT NULL,
    quote_confirmed boolean DEFAULT false NOT NULL,
    quote_confirmed_at timestamp without time zone,
    CONSTRAINT booking_quote_confirmed_check CHECK ((quote_confirmed = (quote_confirmed_at IS NOT NULL))),
    CONSTRAINT booking_status_check CHECK (((booking_status)::text = ANY ((ARRAY['AANVRAAG'::character varying, 'OFFERTE'::character varying, 'BOEKING'::character varying, 'VOORSCHOT'::character varying, 'BETAALD'::character varying, 'OPREIS'::character varying, 'WEERTHUIS'::character varying, 'AFGEROND'::character varying])::text[])))
);

CREATE TABLE booking_activity (
    booking_activity_id uuid NOT NULL,
    booking_id uuid NOT NULL,
    activity_id uuid NOT NULL,
    meeting_point character varying(255),
    total_price numeric,
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    modified_at timestamp without time zone,
    modified_by uuid,
    tenant_organization uuid NOT NULL,
    activity_date date,
    from_time time without time zone,
    until_time time without time zone
);

CREATE TABLE booking_line (
    booking_line_id uuid NOT NULL,
    booking_id uuid NOT NULL,
    accommodation_id uuid NOT NULL,
    supplier_id uuid,
    from_date date,
    until_date date,
    price numeric,
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    modified_at timestamp without time zone,
    modified_by uuid,
    tenant_organization uuid NOT NULL
);

CREATE TABLE booking_mollie_payment (
    booking_id uuid NOT NULL,
    mollie_payment_id uuid NOT NULL,
    created_at timestamp without time zone DEFAULT now() NOT NULL,
    created_by uuid
);

CREATE TABLE booking_mollie_payment_relink (
    relink_id uuid NOT NULL,
    relink_seq bigint NOT NULL,
    mollie_payment_id uuid NOT NULL,
    from_booking_id uuid NOT NULL,
    to_booking_id uuid NOT NULL,
    reason text NOT NULL,
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    tenant_organization uuid NOT NULL,
    CONSTRAINT relink_other_booking_check CHECK ((from_booking_id <> to_booking_id)),
    CONSTRAINT relink_reason_check CHECK ((char_length(btrim(reason)) >= 5))
);

CREATE SEQUENCE booking_mollie_payment_relink_relink_seq_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

ALTER SEQUENCE booking_mollie_payment_relink_relink_seq_seq OWNED BY booking_mollie_payment_relink.relink_seq;

CREATE TABLE booking_status_change (
    booking_status_change_id uuid NOT NULL,
    booking_id uuid NOT NULL,
    from_status character varying(20) NOT NULL,
    to_status character varying(20) NOT NULL,
    automatic boolean NOT NULL,
    reason text NOT NULL,
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    tenant_organization uuid NOT NULL,
    CONSTRAINT booking_status_change_differs_check CHECK (((from_status)::text <> (to_status)::text)),
    CONSTRAINT booking_status_change_reason_check CHECK ((char_length(btrim(reason)) >= 5))
);

CREATE TABLE document (
    document_id uuid NOT NULL,
    booking_id uuid NOT NULL,
    displayname character varying(255) NOT NULL,
    mime_type character varying(255),
    document bytea,
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    modified_at timestamp without time zone,
    modified_by uuid,
    tenant_organization uuid NOT NULL,
    visible_in_portal boolean DEFAULT false NOT NULL
);

CREATE TABLE document_template (
    document_template_id uuid NOT NULL,
    name character varying(255) NOT NULL,
    description character varying(255),
    template_data bytea,
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    modified_at timestamp without time zone,
    modified_by uuid,
    tenant_organization uuid NOT NULL,
    source_html text
);

CREATE TABLE email_image (
    email_image_id uuid NOT NULL,
    original_filename character varying(255),
    content_type character varying(100) NOT NULL,
    size_bytes bigint NOT NULL,
    data bytea NOT NULL,
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    tenant_organization uuid NOT NULL
);

CREATE TABLE email_template (
    email_template_id uuid NOT NULL,
    name character varying(255) NOT NULL,
    description character varying(255),
    subject character varying(255) NOT NULL,
    body_html text,
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    modified_at timestamp without time zone,
    modified_by uuid,
    tenant_organization uuid NOT NULL
);

CREATE TABLE mollie_payment (
    mollie_payment_id uuid NOT NULL,
    mollie_payment_external_id character varying(255),
    amount numeric NOT NULL,
    currency character varying(255) NOT NULL,
    method character varying(255),
    description character varying(255),
    checkout_url character varying(255),
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    modified_at timestamp without time zone,
    modified_by uuid,
    tenant_organization uuid NOT NULL,
    payment_type character varying(20) DEFAULT 'OVERIG'::character varying NOT NULL,
    due_date date,
    CONSTRAINT mollie_payment_type_check CHECK (((payment_type)::text = ANY ((ARRAY['VOORSCHOT'::character varying, 'RESTANT'::character varying, 'DEFINITIEF'::character varying, 'OVERIG'::character varying])::text[])))
);

CREATE TABLE mollie_payment_status_entry (
    mollie_payment_status_entry_id uuid NOT NULL,
    mollie_payment_id uuid NOT NULL,
    status character varying(255) NOT NULL,
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    modified_at timestamp without time zone,
    modified_by uuid,
    correction boolean DEFAULT false NOT NULL,
    reason text,
    CONSTRAINT payment_status_entry_correction_reason_check CHECK (((NOT correction) OR ((reason IS NOT NULL) AND (char_length(btrim(reason)) >= 5)))),
    CONSTRAINT payment_status_entry_status_check CHECK (((status)::text = ANY ((ARRAY['OPEN'::character varying, 'PENDING'::character varying, 'AUTHORIZED'::character varying, 'PAID'::character varying, 'FAILED'::character varying, 'CANCELED'::character varying, 'EXPIRED'::character varying, 'CHARGED_BACK'::character varying])::text[])))
);

CREATE TABLE notification (
    notification_id uuid NOT NULL,
    booking_id uuid NOT NULL,
    kind character varying(30) NOT NULL,
    title character varying(255) NOT NULL,
    notified_at timestamp without time zone NOT NULL,
    handled boolean DEFAULT false NOT NULL,
    handled_at timestamp without time zone,
    handled_by uuid,
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    tenant_organization uuid NOT NULL,
    CONSTRAINT notification_handled_check CHECK ((handled = (handled_at IS NOT NULL))),
    CONSTRAINT notification_kind_check CHECK (((kind)::text = ANY ((ARRAY['ALLES_BETAALD'::character varying, 'OP_REIS'::character varying, 'WEER_THUIS'::character varying, 'TERUGBOEKING'::character varying, 'DIEETWENSEN_GEWIJZIGD'::character varying])::text[])))
);

CREATE TABLE organization (
    organization_id uuid NOT NULL,
    name character varying(255) NOT NULL,
    mollie_key character varying(255),
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    modified_at timestamp without time zone,
    modified_by uuid,
    email_from character varying(255),
    platform boolean DEFAULT false NOT NULL,
    roles_reviewed_at timestamp without time zone
);

CREATE TABLE organization_settings (
    organization_settings_id uuid NOT NULL,
    tenant_organization uuid NOT NULL,
    quote_document_template_id uuid,
    quote_email_template_id uuid,
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    modified_at timestamp without time zone,
    modified_by uuid,
    deposit_percentage integer DEFAULT 30 NOT NULL,
    deposit_weeks_before_departure integer DEFAULT 12 NOT NULL,
    balance_weeks_before_departure integer DEFAULT 6 NOT NULL,
    payment_email_template_id uuid,
    dietary_change_days_before_departure integer DEFAULT 14 NOT NULL,
    CONSTRAINT organization_settings_deposit_percentage_check CHECK (((deposit_percentage >= 1) AND (deposit_percentage <= 100))),
    CONSTRAINT organization_settings_dietary_days_check CHECK (((dietary_change_days_before_departure >= 0) AND (dietary_change_days_before_departure <= 365))),
    CONSTRAINT organization_settings_weeks_check CHECK (((balance_weeks_before_departure >= 0) AND (deposit_weeks_before_departure > balance_weeks_before_departure)))
);

CREATE TABLE organization_theme (
    organization_theme_id uuid NOT NULL,
    tenant_organization uuid NOT NULL,
    primary_color character varying(7) NOT NULL,
    accent_color character varying(7) NOT NULL,
    logo_url character varying(500),
    card_title_color character varying(7),
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    modified_at timestamp without time zone,
    modified_by uuid
);

CREATE TABLE otp (
    otp_id uuid NOT NULL,
    emailaddress character varying(255) NOT NULL,
    booking_number character varying(255) NOT NULL,
    code character varying(255) NOT NULL,
    created_at timestamp without time zone NOT NULL,
    expires_at timestamp without time zone NOT NULL,
    verified boolean NOT NULL
);

CREATE TABLE person (
    person_id uuid NOT NULL,
    firstname character varying(255),
    prefix character varying(255),
    lastname character varying(255),
    tenant_organization uuid NOT NULL,
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    modified_at timestamp without time zone,
    modified_by uuid
);

CREATE TABLE role (
    role_id uuid NOT NULL,
    description character varying(255) NOT NULL,
    created_at timestamp without time zone DEFAULT now() NOT NULL,
    created_by uuid,
    modified_at timestamp without time zone,
    modified_by uuid,
    tenant_organization uuid NOT NULL,
    system_key character varying(20),
    CONSTRAINT role_system_key_check CHECK (((system_key)::text = ANY ((ARRAY['ADMIN'::character varying, 'MANAGER'::character varying, 'EMPLOYEE'::character varying])::text[])))
);

CREATE TABLE role_authority (
    role_id uuid NOT NULL,
    authority_id uuid NOT NULL,
    created_at timestamp without time zone DEFAULT now() NOT NULL,
    created_by uuid
);

CREATE TABLE sent_email (
    sent_email_id uuid NOT NULL,
    booking_id uuid NOT NULL,
    from_address character varying(255) NOT NULL,
    to_address character varying(255) NOT NULL,
    subject text NOT NULL,
    body_html text NOT NULL,
    resent_from_id uuid,
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    tenant_organization uuid NOT NULL,
    attachment_document_id uuid
);

CREATE TABLE supplier (
    supplier_id uuid NOT NULL,
    key character varying(255) NOT NULL,
    name character varying(255) NOT NULL,
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    modified_at timestamp without time zone,
    modified_by uuid,
    tenant_organization uuid NOT NULL,
    telephone character varying(50)
);

CREATE TABLE supplier_address (
    supplier_id uuid NOT NULL,
    address_id uuid NOT NULL,
    created_at timestamp without time zone DEFAULT now() NOT NULL,
    created_by uuid
);

CREATE TABLE system_role_template (
    system_key character varying(20) NOT NULL,
    authority_id uuid NOT NULL,
    CONSTRAINT system_role_template_system_key_check CHECK (((system_key)::text = ANY ((ARRAY['ADMIN'::character varying, 'MANAGER'::character varying, 'EMPLOYEE'::character varying])::text[])))
);

CREATE TABLE traveler (
    traveler_id uuid NOT NULL,
    booking_id uuid NOT NULL,
    firstname character varying(255),
    prefix character varying(255),
    lastname character varying(255),
    gender character varying(255),
    birthdate date,
    initials character varying(255),
    created_at timestamp without time zone NOT NULL,
    created_by uuid,
    modified_at timestamp without time zone,
    modified_by uuid,
    tenant_organization uuid NOT NULL,
    dietary_notes character varying(500),
    dietary_modified_at timestamp without time zone,
    dietary_modified_by character varying(20),
    CONSTRAINT traveler_dietary_modified_by_check CHECK (((dietary_modified_by)::text = ANY ((ARRAY['EMPLOYEE'::character varying, 'BOOKER'::character varying])::text[]))),
    CONSTRAINT traveler_dietary_modified_check CHECK (((dietary_modified_at IS NULL) = (dietary_modified_by IS NULL)))
);

CREATE TABLE traveler_dietary_requirement (
    traveler_id uuid NOT NULL,
    requirement character varying(30) NOT NULL,
    CONSTRAINT traveler_dietary_requirement_check CHECK (((requirement)::text = ANY ((ARRAY['VEGETARISCH'::character varying, 'VEGANISTISCH'::character varying, 'PESCOTARISCH'::character varying, 'HALAL'::character varying, 'KOOSJER'::character varying, 'GLUTEN'::character varying, 'LACTOSE'::character varying, 'NOTEN'::character varying, 'PINDA'::character varying, 'SCHAALDIEREN'::character varying, 'WEEKDIEREN'::character varying, 'VIS'::character varying, 'EI'::character varying, 'SOJA'::character varying, 'SELDERIJ'::character varying, 'MOSTERD'::character varying, 'SESAM'::character varying, 'SULFIET'::character varying, 'LUPINE'::character varying])::text[])))
);

ALTER TABLE ONLY booking_mollie_payment_relink ALTER COLUMN relink_seq SET DEFAULT nextval('booking_mollie_payment_relink_relink_seq_seq'::regclass);

ALTER TABLE ONLY accommodation_address
    ADD CONSTRAINT accommodation_address_pkey PRIMARY KEY (accommodation_id, address_id);

ALTER TABLE ONLY accommodation
    ADD CONSTRAINT accommodation_pkey PRIMARY KEY (accommodation_id);

ALTER TABLE ONLY accommodation_supplier
    ADD CONSTRAINT accommodation_supplier_pkey PRIMARY KEY (accommodation_id, supplier_id);

ALTER TABLE ONLY account
    ADD CONSTRAINT account_pkey PRIMARY KEY (account_id);

ALTER TABLE ONLY account_role
    ADD CONSTRAINT account_role_pkey PRIMARY KEY (account_id, role_id);

ALTER TABLE ONLY activity
    ADD CONSTRAINT activity_pkey PRIMARY KEY (activity_id);

ALTER TABLE ONLY address
    ADD CONSTRAINT address_pkey PRIMARY KEY (address_id);

ALTER TABLE ONLY authority
    ADD CONSTRAINT authority_pkey PRIMARY KEY (authority_id);

ALTER TABLE ONLY authority_requires
    ADD CONSTRAINT authority_requires_pkey PRIMARY KEY (authority_id, required_authority_id);

ALTER TABLE ONLY authorization_log
    ADD CONSTRAINT authorization_log_pkey PRIMARY KEY (authorization_log_id);

ALTER TABLE ONLY booker_address
    ADD CONSTRAINT booker_address_pkey PRIMARY KEY (booker_id, address_id);

ALTER TABLE ONLY booker
    ADD CONSTRAINT booker_pkey PRIMARY KEY (booker_id);

ALTER TABLE ONLY booking_activity
    ADD CONSTRAINT booking_activity_pkey PRIMARY KEY (booking_activity_id);

ALTER TABLE ONLY booking_line
    ADD CONSTRAINT booking_line_pkey PRIMARY KEY (booking_line_id);

ALTER TABLE ONLY booking_mollie_payment
    ADD CONSTRAINT booking_mollie_payment_pkey PRIMARY KEY (booking_id, mollie_payment_id);

ALTER TABLE ONLY booking_mollie_payment_relink
    ADD CONSTRAINT booking_mollie_payment_relink_pkey PRIMARY KEY (relink_id);

ALTER TABLE ONLY booking_mollie_payment_relink
    ADD CONSTRAINT booking_mollie_payment_relink_relink_seq_key UNIQUE (relink_seq);

ALTER TABLE ONLY booking
    ADD CONSTRAINT booking_pkey PRIMARY KEY (booking_id);

ALTER TABLE ONLY booking_status_change
    ADD CONSTRAINT booking_status_change_pkey PRIMARY KEY (booking_status_change_id);

ALTER TABLE ONLY document
    ADD CONSTRAINT document_pkey PRIMARY KEY (document_id);

ALTER TABLE ONLY document_template
    ADD CONSTRAINT document_template_pkey PRIMARY KEY (document_template_id);

ALTER TABLE ONLY email_image
    ADD CONSTRAINT email_image_pkey PRIMARY KEY (email_image_id);

ALTER TABLE ONLY email_template
    ADD CONSTRAINT email_template_pkey PRIMARY KEY (email_template_id);

ALTER TABLE ONLY mollie_payment
    ADD CONSTRAINT mollie_payment_pkey PRIMARY KEY (mollie_payment_id);

ALTER TABLE ONLY mollie_payment_status_entry
    ADD CONSTRAINT mollie_payment_status_entry_pkey PRIMARY KEY (mollie_payment_status_entry_id);

ALTER TABLE ONLY notification
    ADD CONSTRAINT notification_pkey PRIMARY KEY (notification_id);

ALTER TABLE ONLY organization
    ADD CONSTRAINT organization_pkey PRIMARY KEY (organization_id);

ALTER TABLE ONLY organization_settings
    ADD CONSTRAINT organization_settings_pkey PRIMARY KEY (organization_settings_id);

ALTER TABLE ONLY organization_theme
    ADD CONSTRAINT organization_theme_pkey PRIMARY KEY (organization_theme_id);

ALTER TABLE ONLY otp
    ADD CONSTRAINT otp_pkey PRIMARY KEY (otp_id);

ALTER TABLE ONLY person
    ADD CONSTRAINT person_pkey PRIMARY KEY (person_id);

ALTER TABLE ONLY role_authority
    ADD CONSTRAINT role_authority_pkey PRIMARY KEY (role_id, authority_id);

ALTER TABLE ONLY role
    ADD CONSTRAINT role_pkey PRIMARY KEY (role_id);

ALTER TABLE ONLY sent_email
    ADD CONSTRAINT sent_email_pkey PRIMARY KEY (sent_email_id);

ALTER TABLE ONLY supplier_address
    ADD CONSTRAINT supplier_address_pkey PRIMARY KEY (supplier_id, address_id);

ALTER TABLE ONLY supplier
    ADD CONSTRAINT supplier_pkey PRIMARY KEY (supplier_id);

ALTER TABLE ONLY system_role_template
    ADD CONSTRAINT system_role_template_pkey PRIMARY KEY (system_key, authority_id);

ALTER TABLE ONLY traveler_dietary_requirement
    ADD CONSTRAINT traveler_dietary_requirement_pkey PRIMARY KEY (traveler_id, requirement);

ALTER TABLE ONLY traveler
    ADD CONSTRAINT traveler_pkey PRIMARY KEY (traveler_id);

ALTER TABLE ONLY account
    ADD CONSTRAINT uq_account_tenant_organization UNIQUE (account_id, tenant_organization);

ALTER TABLE ONLY booking_mollie_payment
    ADD CONSTRAINT uq_booking_mollie_payment_mollie_payment_id UNIQUE (mollie_payment_id);

ALTER TABLE ONLY organization_settings
    ADD CONSTRAINT uq_organization_settings_tenant_organization UNIQUE (tenant_organization);

ALTER TABLE ONLY organization_theme
    ADD CONSTRAINT uq_organization_theme_tenant_organization UNIQUE (tenant_organization);

ALTER TABLE ONLY person
    ADD CONSTRAINT uq_person_tenant_organization UNIQUE (person_id, tenant_organization);

ALTER TABLE ONLY role
    ADD CONSTRAINT uq_role_tenant_organization UNIQUE (role_id, tenant_organization);

CREATE INDEX idx_accommodation_listed ON accommodation USING btree (tenant_organization, listed);

CREATE INDEX idx_accommodation_tenant_organization ON accommodation USING btree (tenant_organization);

CREATE INDEX idx_account_role_role ON account_role USING btree (role_id);

CREATE INDEX idx_account_role_tenant_organization ON account_role USING btree (tenant_organization);

CREATE INDEX idx_account_tenant_organization ON account USING btree (tenant_organization);

CREATE INDEX idx_activity_listed ON activity USING btree (tenant_organization, listed);

CREATE INDEX idx_activity_tenant_organization ON activity USING btree (tenant_organization);

CREATE INDEX idx_address_tenant_organization ON address USING btree (tenant_organization);

CREATE INDEX idx_authorization_log_account ON authorization_log USING btree (account_id);

CREATE INDEX idx_authorization_log_role ON authorization_log USING btree (role_id);

CREATE INDEX idx_authorization_log_tenant_organization ON authorization_log USING btree (tenant_organization, created_at);

CREATE INDEX idx_booker_tenant_organization ON booker USING btree (tenant_organization);

CREATE INDEX idx_booking_activity_booking_date ON booking_activity USING btree (booking_id, activity_date, from_time);

CREATE INDEX idx_booking_activity_tenant_organization ON booking_activity USING btree (tenant_organization);

CREATE INDEX idx_booking_line_tenant_organization ON booking_line USING btree (tenant_organization);

CREATE INDEX idx_booking_mollie_payment_relink_tenant_organization ON booking_mollie_payment_relink USING btree (tenant_organization);

CREATE INDEX idx_booking_status_change_booking ON booking_status_change USING btree (booking_id, created_at);

CREATE INDEX idx_booking_status_change_tenant_organization ON booking_status_change USING btree (tenant_organization);

CREATE INDEX idx_booking_tenant_organization ON booking USING btree (tenant_organization);

CREATE INDEX idx_document_template_tenant_organization ON document_template USING btree (tenant_organization);

CREATE INDEX idx_document_tenant_organization ON document USING btree (tenant_organization);

CREATE INDEX idx_email_image_tenant ON email_image USING btree (tenant_organization);

CREATE INDEX idx_email_template_tenant_organization ON email_template USING btree (tenant_organization);

CREATE INDEX idx_mollie_payment_tenant_organization ON mollie_payment USING btree (tenant_organization);

CREATE INDEX idx_notification_booking ON notification USING btree (booking_id);

CREATE INDEX idx_notification_open ON notification USING btree (tenant_organization, handled);

CREATE INDEX idx_person_tenant_organization ON person USING btree (tenant_organization);

CREATE INDEX idx_relink_mollie_payment ON booking_mollie_payment_relink USING btree (mollie_payment_id);

CREATE INDEX idx_role_tenant_organization ON role USING btree (tenant_organization);

CREATE INDEX idx_sent_email_booking ON sent_email USING btree (booking_id, created_at);

CREATE INDEX idx_sent_email_tenant_organization ON sent_email USING btree (tenant_organization);

CREATE INDEX idx_supplier_tenant_organization ON supplier USING btree (tenant_organization);

CREATE INDEX idx_traveler_tenant_organization ON traveler USING btree (tenant_organization);

CREATE UNIQUE INDEX uq_organization_platform ON organization USING btree (platform) WHERE platform;

CREATE UNIQUE INDEX uq_role_name_per_organization ON role USING btree (tenant_organization, lower((description)::text));

CREATE UNIQUE INDEX uq_role_system_key_per_organization ON role USING btree (tenant_organization, system_key) WHERE (system_key IS NOT NULL);

CREATE TRIGGER booking_status_change_no_delete BEFORE DELETE ON booking_status_change FOR EACH ROW EXECUTE FUNCTION forbid_booking_status_change_change();

CREATE TRIGGER booking_status_change_no_truncate BEFORE TRUNCATE ON booking_status_change FOR EACH STATEMENT EXECUTE FUNCTION forbid_booking_status_change_change();

CREATE TRIGGER booking_status_change_no_update BEFORE UPDATE ON booking_status_change FOR EACH ROW EXECUTE FUNCTION forbid_booking_status_change_change();

CREATE TRIGGER mollie_payment_no_delete BEFORE DELETE ON mollie_payment FOR EACH ROW EXECUTE FUNCTION forbid_payment_delete();

CREATE TRIGGER mollie_payment_no_truncate BEFORE TRUNCATE ON mollie_payment FOR EACH STATEMENT EXECUTE FUNCTION forbid_payment_delete();

CREATE TRIGGER payment_link_guard_update BEFORE UPDATE ON booking_mollie_payment FOR EACH ROW EXECUTE FUNCTION guard_payment_link_update();

CREATE TRIGGER payment_link_no_delete BEFORE DELETE ON booking_mollie_payment FOR EACH ROW EXECUTE FUNCTION forbid_payment_link_delete();

CREATE TRIGGER payment_link_no_truncate BEFORE TRUNCATE ON booking_mollie_payment FOR EACH STATEMENT EXECUTE FUNCTION forbid_payment_link_delete();

CREATE TRIGGER payment_status_entry_no_delete BEFORE DELETE ON mollie_payment_status_entry FOR EACH ROW EXECUTE FUNCTION forbid_payment_delete();

CREATE TRIGGER payment_status_entry_no_truncate BEFORE TRUNCATE ON mollie_payment_status_entry FOR EACH STATEMENT EXECUTE FUNCTION forbid_payment_delete();

CREATE TRIGGER payment_status_entry_no_update BEFORE UPDATE ON mollie_payment_status_entry FOR EACH ROW EXECUTE FUNCTION forbid_payment_status_entry_update();

CREATE TRIGGER relink_no_delete BEFORE DELETE ON booking_mollie_payment_relink FOR EACH ROW EXECUTE FUNCTION forbid_relink_change();

CREATE TRIGGER relink_no_truncate BEFORE TRUNCATE ON booking_mollie_payment_relink FOR EACH STATEMENT EXECUTE FUNCTION forbid_relink_change();

CREATE TRIGGER relink_no_update BEFORE UPDATE ON booking_mollie_payment_relink FOR EACH ROW EXECUTE FUNCTION forbid_relink_change();

CREATE TRIGGER sent_email_no_delete BEFORE DELETE ON sent_email FOR EACH ROW EXECUTE FUNCTION forbid_sent_email_change();

CREATE TRIGGER sent_email_no_truncate BEFORE TRUNCATE ON sent_email FOR EACH STATEMENT EXECUTE FUNCTION forbid_sent_email_change();

CREATE TRIGGER sent_email_no_update BEFORE UPDATE ON sent_email FOR EACH ROW EXECUTE FUNCTION forbid_sent_email_change();

CREATE TRIGGER trg_account_access_bumps_authz_version BEFORE UPDATE OF locked, expires_at ON account FOR EACH ROW EXECUTE FUNCTION bump_authz_version_on_account_access();

CREATE TRIGGER trg_account_role_bumps_authz_version AFTER INSERT OR DELETE ON account_role FOR EACH ROW EXECUTE FUNCTION bump_authz_version_on_account_role();

CREATE TRIGGER trg_authorization_log_append_only BEFORE DELETE OR UPDATE ON authorization_log FOR EACH ROW EXECUTE FUNCTION protect_authorization_log();

CREATE TRIGGER trg_organization_platform_not_deletable BEFORE DELETE ON organization FOR EACH ROW EXECUTE FUNCTION prevent_platform_organization_delete();

CREATE TRIGGER trg_role_authority_bumps_authz_version AFTER INSERT OR DELETE ON role_authority FOR EACH ROW EXECUTE FUNCTION bump_authz_version_on_role_authority();

CREATE TRIGGER trg_role_authority_system_roles_locked BEFORE INSERT OR DELETE OR UPDATE ON role_authority FOR EACH ROW EXECUTE FUNCTION protect_system_role_authorities();

CREATE TRIGGER trg_role_system_roles_locked BEFORE INSERT OR DELETE OR UPDATE ON role FOR EACH ROW EXECUTE FUNCTION protect_system_roles();

ALTER TABLE ONLY accommodation_address
    ADD CONSTRAINT accommodation_address_accommodation_id_fkey FOREIGN KEY (accommodation_id) REFERENCES accommodation(accommodation_id) ON DELETE CASCADE;

ALTER TABLE ONLY accommodation_address
    ADD CONSTRAINT accommodation_address_address_id_fkey FOREIGN KEY (address_id) REFERENCES address(address_id) ON DELETE CASCADE;

ALTER TABLE ONLY accommodation_supplier
    ADD CONSTRAINT accommodation_supplier_accommodation_id_fkey FOREIGN KEY (accommodation_id) REFERENCES accommodation(accommodation_id) ON DELETE CASCADE;

ALTER TABLE ONLY accommodation_supplier
    ADD CONSTRAINT accommodation_supplier_supplier_id_fkey FOREIGN KEY (supplier_id) REFERENCES supplier(supplier_id) ON DELETE CASCADE;

ALTER TABLE ONLY account
    ADD CONSTRAINT account_person_id_fkey FOREIGN KEY (person_id) REFERENCES person(person_id) ON DELETE CASCADE;

ALTER TABLE ONLY account_role
    ADD CONSTRAINT account_role_account_id_fkey FOREIGN KEY (account_id) REFERENCES account(account_id) ON DELETE CASCADE;

ALTER TABLE ONLY account_role
    ADD CONSTRAINT account_role_role_id_fkey FOREIGN KEY (role_id) REFERENCES role(role_id) ON DELETE CASCADE;

ALTER TABLE ONLY authority_requires
    ADD CONSTRAINT authority_requires_authority_id_fkey FOREIGN KEY (authority_id) REFERENCES authority(authority_id) ON DELETE CASCADE;

ALTER TABLE ONLY authority_requires
    ADD CONSTRAINT authority_requires_required_authority_id_fkey FOREIGN KEY (required_authority_id) REFERENCES authority(authority_id) ON DELETE CASCADE;

ALTER TABLE ONLY booker_address
    ADD CONSTRAINT booker_address_address_id_fkey FOREIGN KEY (address_id) REFERENCES address(address_id) ON DELETE CASCADE;

ALTER TABLE ONLY booker_address
    ADD CONSTRAINT booker_address_booker_id_fkey FOREIGN KEY (booker_id) REFERENCES booker(booker_id) ON DELETE CASCADE;

ALTER TABLE ONLY booking_activity
    ADD CONSTRAINT booking_activity_activity_id_fkey FOREIGN KEY (activity_id) REFERENCES activity(activity_id) ON DELETE CASCADE;

ALTER TABLE ONLY booking_activity
    ADD CONSTRAINT booking_activity_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES booking(booking_id) ON DELETE CASCADE;

ALTER TABLE ONLY booking
    ADD CONSTRAINT booking_booker_id_fkey FOREIGN KEY (booker_id) REFERENCES booker(booker_id) ON DELETE CASCADE;

ALTER TABLE ONLY booking_line
    ADD CONSTRAINT booking_line_accommodation_id_fkey FOREIGN KEY (accommodation_id) REFERENCES accommodation(accommodation_id) ON DELETE CASCADE;

ALTER TABLE ONLY booking_line
    ADD CONSTRAINT booking_line_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES booking(booking_id) ON DELETE CASCADE;

ALTER TABLE ONLY booking_line
    ADD CONSTRAINT booking_line_supplier_id_fkey FOREIGN KEY (supplier_id) REFERENCES supplier(supplier_id) ON DELETE CASCADE;

ALTER TABLE ONLY booking_mollie_payment
    ADD CONSTRAINT booking_mollie_payment_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES booking(booking_id) ON DELETE CASCADE;

ALTER TABLE ONLY booking_mollie_payment
    ADD CONSTRAINT booking_mollie_payment_mollie_payment_id_fkey FOREIGN KEY (mollie_payment_id) REFERENCES mollie_payment(mollie_payment_id) ON DELETE CASCADE;

ALTER TABLE ONLY booking_mollie_payment_relink
    ADD CONSTRAINT booking_mollie_payment_relink_from_booking_id_fkey FOREIGN KEY (from_booking_id) REFERENCES booking(booking_id) ON DELETE RESTRICT;

ALTER TABLE ONLY booking_mollie_payment_relink
    ADD CONSTRAINT booking_mollie_payment_relink_mollie_payment_id_fkey FOREIGN KEY (mollie_payment_id) REFERENCES mollie_payment(mollie_payment_id) ON DELETE RESTRICT;

ALTER TABLE ONLY booking_mollie_payment_relink
    ADD CONSTRAINT booking_mollie_payment_relink_to_booking_id_fkey FOREIGN KEY (to_booking_id) REFERENCES booking(booking_id) ON DELETE RESTRICT;

ALTER TABLE ONLY booking_status_change
    ADD CONSTRAINT booking_status_change_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES booking(booking_id) ON DELETE RESTRICT;

ALTER TABLE ONLY document
    ADD CONSTRAINT document_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES booking(booking_id) ON DELETE CASCADE;

ALTER TABLE ONLY accommodation
    ADD CONSTRAINT fk_accommodation_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization(organization_id) ON DELETE RESTRICT;

ALTER TABLE ONLY account
    ADD CONSTRAINT fk_account_person_tenant_organization FOREIGN KEY (person_id, tenant_organization) REFERENCES person(person_id, tenant_organization) ON UPDATE CASCADE ON DELETE CASCADE;

ALTER TABLE ONLY account_role
    ADD CONSTRAINT fk_account_role_account_tenant_organization FOREIGN KEY (account_id, tenant_organization) REFERENCES account(account_id, tenant_organization) ON UPDATE CASCADE ON DELETE CASCADE;

ALTER TABLE ONLY account_role
    ADD CONSTRAINT fk_account_role_role_tenant_organization FOREIGN KEY (role_id, tenant_organization) REFERENCES role(role_id, tenant_organization);

ALTER TABLE ONLY account_role
    ADD CONSTRAINT fk_account_role_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization(organization_id) ON DELETE CASCADE;

ALTER TABLE ONLY account
    ADD CONSTRAINT fk_account_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization(organization_id) ON DELETE CASCADE;

ALTER TABLE ONLY activity
    ADD CONSTRAINT fk_activity_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization(organization_id) ON DELETE RESTRICT;

ALTER TABLE ONLY address
    ADD CONSTRAINT fk_address_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization(organization_id) ON DELETE RESTRICT;

ALTER TABLE ONLY authorization_log
    ADD CONSTRAINT fk_authorization_log_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization(organization_id) ON DELETE CASCADE;

ALTER TABLE ONLY booker
    ADD CONSTRAINT fk_booker_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization(organization_id) ON DELETE RESTRICT;

ALTER TABLE ONLY booking_activity
    ADD CONSTRAINT fk_booking_activity_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization(organization_id) ON DELETE RESTRICT;

ALTER TABLE ONLY booking_line
    ADD CONSTRAINT fk_booking_line_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization(organization_id) ON DELETE RESTRICT;

ALTER TABLE ONLY booking_mollie_payment_relink
    ADD CONSTRAINT fk_booking_mollie_payment_relink_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization(organization_id) ON DELETE RESTRICT;

ALTER TABLE ONLY booking_status_change
    ADD CONSTRAINT fk_booking_status_change_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization(organization_id) ON DELETE RESTRICT;

ALTER TABLE ONLY booking
    ADD CONSTRAINT fk_booking_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization(organization_id) ON DELETE RESTRICT;

ALTER TABLE ONLY document_template
    ADD CONSTRAINT fk_document_template_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization(organization_id) ON DELETE RESTRICT;

ALTER TABLE ONLY document
    ADD CONSTRAINT fk_document_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization(organization_id) ON DELETE RESTRICT;

ALTER TABLE ONLY email_image
    ADD CONSTRAINT fk_email_image_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization(organization_id) ON DELETE RESTRICT;

ALTER TABLE ONLY email_template
    ADD CONSTRAINT fk_email_template_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization(organization_id) ON DELETE RESTRICT;

ALTER TABLE ONLY mollie_payment
    ADD CONSTRAINT fk_mollie_payment_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization(organization_id) ON DELETE RESTRICT;

ALTER TABLE ONLY notification
    ADD CONSTRAINT fk_notification_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization(organization_id) ON DELETE RESTRICT;

ALTER TABLE ONLY organization_settings
    ADD CONSTRAINT fk_organization_settings_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization(organization_id) ON DELETE CASCADE;

ALTER TABLE ONLY organization_theme
    ADD CONSTRAINT fk_organization_theme_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization(organization_id) ON DELETE CASCADE;

ALTER TABLE ONLY person
    ADD CONSTRAINT fk_person_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization(organization_id) ON DELETE CASCADE;

ALTER TABLE ONLY role
    ADD CONSTRAINT fk_role_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization(organization_id) ON DELETE CASCADE;

ALTER TABLE ONLY sent_email
    ADD CONSTRAINT fk_sent_email_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization(organization_id) ON DELETE RESTRICT;

ALTER TABLE ONLY supplier
    ADD CONSTRAINT fk_supplier_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization(organization_id) ON DELETE RESTRICT;

ALTER TABLE ONLY traveler
    ADD CONSTRAINT fk_traveler_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization(organization_id) ON DELETE RESTRICT;

ALTER TABLE ONLY mollie_payment_status_entry
    ADD CONSTRAINT mollie_payment_status_entry_mollie_payment_id_fkey FOREIGN KEY (mollie_payment_id) REFERENCES mollie_payment(mollie_payment_id) ON DELETE CASCADE;

ALTER TABLE ONLY notification
    ADD CONSTRAINT notification_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES booking(booking_id) ON DELETE RESTRICT;

ALTER TABLE ONLY organization_settings
    ADD CONSTRAINT organization_settings_payment_email_template_id_fkey FOREIGN KEY (payment_email_template_id) REFERENCES email_template(email_template_id) ON DELETE SET NULL;

ALTER TABLE ONLY organization_settings
    ADD CONSTRAINT organization_settings_quote_document_template_id_fkey FOREIGN KEY (quote_document_template_id) REFERENCES document_template(document_template_id) ON DELETE SET NULL;

ALTER TABLE ONLY organization_settings
    ADD CONSTRAINT organization_settings_quote_email_template_id_fkey FOREIGN KEY (quote_email_template_id) REFERENCES email_template(email_template_id) ON DELETE SET NULL;

ALTER TABLE ONLY role_authority
    ADD CONSTRAINT role_authority_authority_id_fkey FOREIGN KEY (authority_id) REFERENCES authority(authority_id) ON DELETE CASCADE;

ALTER TABLE ONLY role_authority
    ADD CONSTRAINT role_authority_role_id_fkey FOREIGN KEY (role_id) REFERENCES role(role_id) ON DELETE CASCADE;

ALTER TABLE ONLY sent_email
    ADD CONSTRAINT sent_email_attachment_document_id_fkey FOREIGN KEY (attachment_document_id) REFERENCES document(document_id) ON DELETE RESTRICT;

ALTER TABLE ONLY sent_email
    ADD CONSTRAINT sent_email_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES booking(booking_id) ON DELETE RESTRICT;

ALTER TABLE ONLY sent_email
    ADD CONSTRAINT sent_email_resent_from_id_fkey FOREIGN KEY (resent_from_id) REFERENCES sent_email(sent_email_id) ON DELETE RESTRICT;

ALTER TABLE ONLY supplier_address
    ADD CONSTRAINT supplier_address_address_id_fkey FOREIGN KEY (address_id) REFERENCES address(address_id) ON DELETE CASCADE;

ALTER TABLE ONLY supplier_address
    ADD CONSTRAINT supplier_address_supplier_id_fkey FOREIGN KEY (supplier_id) REFERENCES supplier(supplier_id) ON DELETE CASCADE;

ALTER TABLE ONLY system_role_template
    ADD CONSTRAINT system_role_template_authority_id_fkey FOREIGN KEY (authority_id) REFERENCES authority(authority_id) ON DELETE CASCADE;

ALTER TABLE ONLY traveler
    ADD CONSTRAINT traveler_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES booking(booking_id) ON DELETE CASCADE;

ALTER TABLE ONLY traveler_dietary_requirement
    ADD CONSTRAINT traveler_dietary_requirement_traveler_id_fkey FOREIGN KEY (traveler_id) REFERENCES traveler(traveler_id) ON DELETE CASCADE;

-- =====================================================================================================================
-- Vaste gegevens: authorities, vereisten en sjablonen van de systeemrollen
-- =====================================================================================================================

INSERT INTO authority (authority_id, description, domain, tenant_assignable, introduced_at) VALUES
	('d1000000-0000-0000-0000-000000000005', 'PERSON_READ', 'PERSON', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000006', 'PERSON_CREATE', 'PERSON', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000007', 'PERSON_UPDATE', 'PERSON', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000008', 'PERSON_DELETE', 'PERSON', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000009', 'ACCOUNT_READ', 'ACCOUNT', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000010', 'ACCOUNT_CREATE', 'ACCOUNT', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000011', 'ACCOUNT_UPDATE', 'ACCOUNT', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000012', 'ACCOUNT_DELETE', 'ACCOUNT', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000013', 'ROLE_READ', 'ROLE', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000014', 'ROLE_CREATE', 'ROLE', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000015', 'ROLE_UPDATE', 'ROLE', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000016', 'ROLE_DELETE', 'ROLE', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000017', 'AUTHORITY_READ', 'AUTHORITY', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000021', 'ACCOUNTROLE_READ', 'ACCOUNTROLE', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000022', 'ACCOUNTROLE_CREATE', 'ACCOUNTROLE', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000023', 'ACCOUNTROLE_DELETE', 'ACCOUNTROLE', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000024', 'ROLEAUTHORITY_READ', 'ROLEAUTHORITY', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000025', 'ROLEAUTHORITY_CREATE', 'ROLEAUTHORITY', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000026', 'ROLEAUTHORITY_DELETE', 'ROLEAUTHORITY', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000027', 'BOOKING_READ', 'BOOKING', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000028', 'BOOKING_CREATE', 'BOOKING', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000029', 'BOOKING_UPDATE', 'BOOKING', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000030', 'BOOKING_DELETE', 'BOOKING', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000031', 'PAYMENT_READ', 'PAYMENT', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000032', 'PAYMENT_CREATE', 'PAYMENT', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000033', 'PAYMENT_UPDATE', 'PAYMENT', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000034', 'PAYMENT_DELETE', 'PAYMENT', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000037', 'ACCOMMODATION_READ', 'ACCOMMODATION', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000038', 'ACCOMMODATION_CREATE', 'ACCOMMODATION', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000039', 'ACCOMMODATION_UPDATE', 'ACCOMMODATION', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000040', 'ACCOMMODATION_DELETE', 'ACCOMMODATION', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000041', 'SUPPLIER_READ', 'SUPPLIER', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000042', 'SUPPLIER_CREATE', 'SUPPLIER', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000043', 'SUPPLIER_UPDATE', 'SUPPLIER', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000044', 'SUPPLIER_DELETE', 'SUPPLIER', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000045', 'ORGANIZATION_THEME_READ', 'ORGANIZATION_THEME', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000046', 'ORGANIZATION_THEME_CREATE', 'ORGANIZATION_THEME', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000049', 'TEMPLATE_READ', 'TEMPLATE', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000001', 'ORGANIZATION_READ', 'ORGANIZATION', false, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000002', 'ORGANIZATION_CREATE', 'ORGANIZATION', false, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000003', 'ORGANIZATION_UPDATE', 'ORGANIZATION', false, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000004', 'ORGANIZATION_DELETE', 'ORGANIZATION', false, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000035', 'BOOKER_PORTAL_READ', 'BOOKER_PORTAL', false, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000036', 'BOOKER_PORTAL_UPDATE', 'BOOKER_PORTAL', false, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000047', 'ORGANIZATION_THEME_UPDATE', 'ORGANIZATION_THEME', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000048', 'ORGANIZATION_THEME_DELETE', 'ORGANIZATION_THEME', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000050', 'TEMPLATE_CREATE', 'TEMPLATE', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000051', 'TEMPLATE_UPDATE', 'TEMPLATE', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000052', 'TEMPLATE_DELETE', 'TEMPLATE', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000053', 'ACTIVITY_READ', 'ACTIVITY', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000054', 'ACTIVITY_CREATE', 'ACTIVITY', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000055', 'ACTIVITY_UPDATE', 'ACTIVITY', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000056', 'ACTIVITY_DELETE', 'ACTIVITY', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000057', 'DOCUMENT_READ', 'DOCUMENT', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000058', 'DOCUMENT_CREATE', 'DOCUMENT', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000059', 'DOCUMENT_UPDATE', 'DOCUMENT', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000064', 'ORGANIZATION_SETTINGS_READ', 'ORGANIZATION_SETTINGS', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000065', 'ORGANIZATION_SETTINGS_UPDATE', 'ORGANIZATION_SETTINGS', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000067', 'NOTIFICATION_READ', 'NOTIFICATION', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000068', 'NOTIFICATION_UPDATE', 'NOTIFICATION', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000066', 'QUOTE_SEND', 'BOOKING', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000069', 'BOOKING_STATUS_REVERT', 'BOOKING', true, '2026-01-01'),
	('d1000000-0000-0000-0000-00000000006a', 'BOOKING_STATUS_REVERT_PAID', 'BOOKING', true, '2026-01-01'),
	('d1000000-0000-0000-0000-00000000006b', 'BOOKING_COMPLETE', 'BOOKING', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000061', 'EMAIL_SEND', 'EMAIL', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000062', 'PAYMENT_CORRECT', 'PAYMENT', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000063', 'PAYMENT_RELINK', 'PAYMENT', true, '2026-01-01'),
	('d1000000-0000-0000-0000-000000000071', 'USER_SCOPE_ORGANIZATION', 'PERSON', true, '2026-11-17'),
	('d1000000-0000-0000-0000-000000000070', 'PLATFORM_ADMIN', 'PLATFORM', false, '2026-11-17'),
	('d1000000-0000-0000-0000-000000000072', 'PAYMENT_OVERVIEW', 'PAYMENT', true, '2026-11-18');

INSERT INTO authority_requires (authority_id, required_authority_id) VALUES
	('d1000000-0000-0000-0000-000000000008', 'd1000000-0000-0000-0000-000000000005'),
	('d1000000-0000-0000-0000-000000000007', 'd1000000-0000-0000-0000-000000000005'),
	('d1000000-0000-0000-0000-000000000006', 'd1000000-0000-0000-0000-000000000005'),
	('d1000000-0000-0000-0000-000000000012', 'd1000000-0000-0000-0000-000000000009'),
	('d1000000-0000-0000-0000-000000000011', 'd1000000-0000-0000-0000-000000000009'),
	('d1000000-0000-0000-0000-000000000010', 'd1000000-0000-0000-0000-000000000009'),
	('d1000000-0000-0000-0000-000000000016', 'd1000000-0000-0000-0000-000000000013'),
	('d1000000-0000-0000-0000-000000000015', 'd1000000-0000-0000-0000-000000000013'),
	('d1000000-0000-0000-0000-000000000014', 'd1000000-0000-0000-0000-000000000013'),
	('d1000000-0000-0000-0000-000000000023', 'd1000000-0000-0000-0000-000000000021'),
	('d1000000-0000-0000-0000-000000000022', 'd1000000-0000-0000-0000-000000000021'),
	('d1000000-0000-0000-0000-000000000026', 'd1000000-0000-0000-0000-000000000024'),
	('d1000000-0000-0000-0000-000000000025', 'd1000000-0000-0000-0000-000000000024'),
	('d1000000-0000-0000-0000-000000000030', 'd1000000-0000-0000-0000-000000000027'),
	('d1000000-0000-0000-0000-000000000029', 'd1000000-0000-0000-0000-000000000027'),
	('d1000000-0000-0000-0000-000000000028', 'd1000000-0000-0000-0000-000000000027'),
	('d1000000-0000-0000-0000-000000000034', 'd1000000-0000-0000-0000-000000000031'),
	('d1000000-0000-0000-0000-000000000033', 'd1000000-0000-0000-0000-000000000031'),
	('d1000000-0000-0000-0000-000000000032', 'd1000000-0000-0000-0000-000000000031'),
	('d1000000-0000-0000-0000-000000000040', 'd1000000-0000-0000-0000-000000000037'),
	('d1000000-0000-0000-0000-000000000039', 'd1000000-0000-0000-0000-000000000037'),
	('d1000000-0000-0000-0000-000000000038', 'd1000000-0000-0000-0000-000000000037'),
	('d1000000-0000-0000-0000-000000000044', 'd1000000-0000-0000-0000-000000000041'),
	('d1000000-0000-0000-0000-000000000043', 'd1000000-0000-0000-0000-000000000041'),
	('d1000000-0000-0000-0000-000000000042', 'd1000000-0000-0000-0000-000000000041'),
	('d1000000-0000-0000-0000-000000000048', 'd1000000-0000-0000-0000-000000000045'),
	('d1000000-0000-0000-0000-000000000047', 'd1000000-0000-0000-0000-000000000045'),
	('d1000000-0000-0000-0000-000000000046', 'd1000000-0000-0000-0000-000000000045'),
	('d1000000-0000-0000-0000-000000000052', 'd1000000-0000-0000-0000-000000000049'),
	('d1000000-0000-0000-0000-000000000051', 'd1000000-0000-0000-0000-000000000049'),
	('d1000000-0000-0000-0000-000000000050', 'd1000000-0000-0000-0000-000000000049'),
	('d1000000-0000-0000-0000-000000000004', 'd1000000-0000-0000-0000-000000000001'),
	('d1000000-0000-0000-0000-000000000003', 'd1000000-0000-0000-0000-000000000001'),
	('d1000000-0000-0000-0000-000000000002', 'd1000000-0000-0000-0000-000000000001'),
	('d1000000-0000-0000-0000-000000000036', 'd1000000-0000-0000-0000-000000000035'),
	('d1000000-0000-0000-0000-000000000056', 'd1000000-0000-0000-0000-000000000053'),
	('d1000000-0000-0000-0000-000000000055', 'd1000000-0000-0000-0000-000000000053'),
	('d1000000-0000-0000-0000-000000000054', 'd1000000-0000-0000-0000-000000000053'),
	('d1000000-0000-0000-0000-000000000059', 'd1000000-0000-0000-0000-000000000057'),
	('d1000000-0000-0000-0000-000000000058', 'd1000000-0000-0000-0000-000000000057'),
	('d1000000-0000-0000-0000-000000000065', 'd1000000-0000-0000-0000-000000000064'),
	('d1000000-0000-0000-0000-000000000068', 'd1000000-0000-0000-0000-000000000067'),
	('d1000000-0000-0000-0000-000000000071', 'd1000000-0000-0000-0000-000000000005'),
	('d1000000-0000-0000-0000-000000000071', 'd1000000-0000-0000-0000-000000000009'),
	('d1000000-0000-0000-0000-000000000021', 'd1000000-0000-0000-0000-000000000009'),
	('d1000000-0000-0000-0000-000000000024', 'd1000000-0000-0000-0000-000000000013'),
	('d1000000-0000-0000-0000-000000000021', 'd1000000-0000-0000-0000-000000000013'),
	('d1000000-0000-0000-0000-000000000024', 'd1000000-0000-0000-0000-000000000017'),
	('d1000000-0000-0000-0000-000000000061', 'd1000000-0000-0000-0000-000000000027'),
	('d1000000-0000-0000-0000-00000000006b', 'd1000000-0000-0000-0000-000000000027'),
	('d1000000-0000-0000-0000-000000000069', 'd1000000-0000-0000-0000-000000000027'),
	('d1000000-0000-0000-0000-000000000066', 'd1000000-0000-0000-0000-000000000027'),
	('d1000000-0000-0000-0000-000000000057', 'd1000000-0000-0000-0000-000000000027'),
	('d1000000-0000-0000-0000-000000000031', 'd1000000-0000-0000-0000-000000000027'),
	('d1000000-0000-0000-0000-000000000066', 'd1000000-0000-0000-0000-000000000049'),
	('d1000000-0000-0000-0000-000000000066', 'd1000000-0000-0000-0000-000000000058'),
	('d1000000-0000-0000-0000-00000000006a', 'd1000000-0000-0000-0000-000000000069'),
	('d1000000-0000-0000-0000-000000000066', 'd1000000-0000-0000-0000-000000000061'),
	('d1000000-0000-0000-0000-000000000072', 'd1000000-0000-0000-0000-000000000031');

INSERT INTO system_role_template (system_key, authority_id) VALUES
	('ADMIN', 'd1000000-0000-0000-0000-000000000001'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000002'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000003'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000004'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000005'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000006'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000007'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000008'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000009'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000010'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000011'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000012'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000013'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000014'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000015'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000016'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000017'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000021'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000022'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000023'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000024'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000025'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000026'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000005'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000006'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000007'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000008'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000009'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000010'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000011'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000012'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000013'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000017'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000021'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000022'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000023'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000024'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000027'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000028'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000029'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000030'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000031'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000032'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000033'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000034'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000037'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000038'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000039'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000040'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000041'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000042'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000043'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000044'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000045'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000046'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000047'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000048'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000049'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000050'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000051'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000052'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000053'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000054'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000055'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000056'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000057'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000058'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000059'),
	('EMPLOYEE', 'd1000000-0000-0000-0000-000000000005'),
	('EMPLOYEE', 'd1000000-0000-0000-0000-000000000007'),
	('EMPLOYEE', 'd1000000-0000-0000-0000-000000000009'),
	('EMPLOYEE', 'd1000000-0000-0000-0000-000000000011'),
	('EMPLOYEE', 'd1000000-0000-0000-0000-000000000027'),
	('EMPLOYEE', 'd1000000-0000-0000-0000-000000000028'),
	('EMPLOYEE', 'd1000000-0000-0000-0000-000000000029'),
	('EMPLOYEE', 'd1000000-0000-0000-0000-000000000030'),
	('EMPLOYEE', 'd1000000-0000-0000-0000-000000000031'),
	('EMPLOYEE', 'd1000000-0000-0000-0000-000000000032'),
	('EMPLOYEE', 'd1000000-0000-0000-0000-000000000037'),
	('EMPLOYEE', 'd1000000-0000-0000-0000-000000000041'),
	('EMPLOYEE', 'd1000000-0000-0000-0000-000000000049'),
	('EMPLOYEE', 'd1000000-0000-0000-0000-000000000053'),
	('EMPLOYEE', 'd1000000-0000-0000-0000-000000000057'),
	('EMPLOYEE', 'd1000000-0000-0000-0000-000000000058'),
	('EMPLOYEE', 'd1000000-0000-0000-0000-000000000059'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000061'),
	('EMPLOYEE', 'd1000000-0000-0000-0000-000000000061'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000062'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000062'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000063'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000063'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000064'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000065'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000066'),
	('EMPLOYEE', 'd1000000-0000-0000-0000-000000000064'),
	('EMPLOYEE', 'd1000000-0000-0000-0000-000000000066'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000067'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000068'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000069'),
	('MANAGER', 'd1000000-0000-0000-0000-00000000006a'),
	('MANAGER', 'd1000000-0000-0000-0000-00000000006b'),
	('EMPLOYEE', 'd1000000-0000-0000-0000-000000000067'),
	('EMPLOYEE', 'd1000000-0000-0000-0000-000000000068'),
	('EMPLOYEE', 'd1000000-0000-0000-0000-000000000069'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000070'),
	('ADMIN', 'd1000000-0000-0000-0000-000000000071'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000071'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000014'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000015'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000016'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000025'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000026'),
	('MANAGER', 'd1000000-0000-0000-0000-000000000072');

-- =====================================================================================================================
-- Platformorganisatie, ADMIN-rol en de ADMIN-gebruiker (admin / password123)
-- =====================================================================================================================

INSERT INTO organization (organization_id, name, platform, created_at)
VALUES ('a0000000-0000-0000-0000-000000000001', 'RDS Platform', true, '2026-12-01 00:00:00');

INSERT INTO role (role_id, description, tenant_organization, system_key, created_at)
VALUES ('c1000000-0000-0000-0000-000000000001', 'ADMIN', 'a0000000-0000-0000-0000-000000000001', 'ADMIN', '2026-12-01 00:00:00');

-- De rechten van de systeemrollen komen uit system_role_template.
SELECT sync_system_roles();

INSERT INTO person (person_id, firstname, prefix, lastname, tenant_organization, created_at)
VALUES ('a0100000-0000-0000-0000-000000000001', 'RDS', NULL, 'Beheerder', 'a0000000-0000-0000-0000-000000000001',
        '2026-12-01 00:00:00');

INSERT INTO account (account_id, user_name, password_hash, person_id, tenant_organization, locked, must_change_password,
                     totp_enabled, totp_verified, expires_at, created_at)
VALUES ('a0200000-0000-0000-0000-000000000001', 'admin', '$2a$10$kTLZtPFTPFRb4lXnP9dlL.5XiJzHzb8rD3Si7PXUycOkzJobk0dPW', 'a0100000-0000-0000-0000-000000000001',
        'a0000000-0000-0000-0000-000000000001', false, false, false, false, NULL, '2026-12-01 00:00:00');

INSERT INTO account_role (account_id, role_id, tenant_organization, created_at)
VALUES ('a0200000-0000-0000-0000-000000000001', 'c1000000-0000-0000-0000-000000000001',
        'a0000000-0000-0000-0000-000000000001', '2026-12-01 00:00:00');
