-- =====================================================================================================================
-- Leveranciersbetalingen, fase 1: inkoop vastleggen (docs/voorstel-leveranciersbetalingen.md, §17).
--
-- Inkoopposten (booking_cost) met drie inkoopwijzen en een soort, losse leveranciers, het betaalschema per leverancier,
-- termijnen, handmatig betaald zetten met datum en bewijs (supplier_payment + allocatie) en het logboek van
-- prijswijzigingen. Alle bedragen zijn in euro's en inclusief btw (§12.5). Facturen, betaalrun, IBAN-beheer en
-- afletteren volgen in fase 2 en 3.
-- =====================================================================================================================

-- ---------------------------------------------------------------------------------------------------------------------
-- Losse leveranciers (§4.4): alleen aangemaakt vanuit een inkooppost, zonder code, niet in de lijst.
-- ---------------------------------------------------------------------------------------------------------------------
ALTER TABLE supplier
    ADD COLUMN listed BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE supplier
    ALTER COLUMN key DROP NOT NULL;
ALTER TABLE supplier
    ADD CONSTRAINT supplier_listed_key_check CHECK (NOT listed OR (key IS NOT NULL AND btrim(key) <> ''));
CREATE INDEX idx_supplier_listed ON supplier USING btree (tenant_organization, listed);

-- ---------------------------------------------------------------------------------------------------------------------
-- Betaalschema van een leverancier (§5.1)
-- ---------------------------------------------------------------------------------------------------------------------
CREATE TABLE supplier_payment_rule (
    supplier_payment_rule_id UUID         NOT NULL,
    supplier_id              UUID         NOT NULL,
    sequence                 INT          NOT NULL,
    percentage               NUMERIC(5,2),                -- NULL = de rest (alleen de laatste regel)
    anchor                   VARCHAR(20)  NOT NULL,
    offset_days              INT          NOT NULL DEFAULT 0,
    created_at               TIMESTAMP    NOT NULL,
    created_by               UUID,
    modified_at              TIMESTAMP,
    modified_by              UUID,
    tenant_organization      UUID         NOT NULL,
    CONSTRAINT supplier_payment_rule_pkey PRIMARY KEY (supplier_payment_rule_id),
    CONSTRAINT supplier_payment_rule_supplier_id_fkey FOREIGN KEY (supplier_id) REFERENCES supplier (supplier_id) ON DELETE CASCADE,
    CONSTRAINT fk_supplier_payment_rule_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization (organization_id) ON DELETE RESTRICT,
    CONSTRAINT supplier_payment_rule_sequence_key UNIQUE (supplier_id, sequence),
    CONSTRAINT supplier_payment_rule_anchor_check CHECK (anchor IN ('CONFIRMATION', 'ARRIVAL', 'DEPARTURE', 'END_OF_MONTH', 'INVOICE_DATE')),
    CONSTRAINT supplier_payment_rule_percentage_check CHECK (percentage IS NULL OR (percentage > 0 AND percentage <= 100))
);
CREATE INDEX idx_supplier_payment_rule_tenant_organization ON supplier_payment_rule USING btree (tenant_organization);

-- ---------------------------------------------------------------------------------------------------------------------
-- Inkooppost (§4)
-- ---------------------------------------------------------------------------------------------------------------------
CREATE TABLE booking_cost (
    booking_cost_id          UUID          NOT NULL,
    booking_id               UUID,                         -- NULL = algemene kosten
    booking_line_id          UUID,
    booking_activity_id      UUID,
    supplier_id              UUID,
    description              VARCHAR(255)  NOT NULL,
    purchase_method          VARCHAR(20)   NOT NULL,
    category                 VARCHAR(30)   NOT NULL,
    purchase_price           NUMERIC(12,2) NOT NULL,
    price_status             VARCHAR(20)   NOT NULL,
    supplier_reference       VARCHAR(100),
    confirmed_at             TIMESTAMP,
    confirmed_by             UUID,
    default_schedule_used    BOOLEAN       NOT NULL DEFAULT FALSE,  -- vaste regel gebruikt (§5.2)
    coverage_acknowledged_at TIMESTAMP,                              -- toch bevestigd ondanks de dekking (§12.4)
    coverage_acknowledged_by UUID,
    created_from_invoice     BOOLEAN       NOT NULL DEFAULT FALSE,  -- ontstaan uit een factuurregel (fase 2, §6.6)
    created_at               TIMESTAMP     NOT NULL,
    created_by               UUID,
    modified_at              TIMESTAMP,
    modified_by              UUID,
    tenant_organization      UUID          NOT NULL,
    CONSTRAINT booking_cost_pkey PRIMARY KEY (booking_cost_id),
    CONSTRAINT booking_cost_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES booking (booking_id) ON DELETE CASCADE,
    CONSTRAINT booking_cost_booking_line_id_fkey FOREIGN KEY (booking_line_id) REFERENCES booking_line (booking_line_id) ON DELETE SET NULL,
    CONSTRAINT booking_cost_booking_activity_id_fkey FOREIGN KEY (booking_activity_id) REFERENCES booking_activity (booking_activity_id) ON DELETE SET NULL,
    CONSTRAINT booking_cost_supplier_id_fkey FOREIGN KEY (supplier_id) REFERENCES supplier (supplier_id) ON DELETE RESTRICT,
    CONSTRAINT fk_booking_cost_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization (organization_id) ON DELETE RESTRICT,
    CONSTRAINT booking_cost_purchase_method_check CHECK (purchase_method IN ('ON_ACCOUNT', 'DIRECT', 'NONE')),
    CONSTRAINT booking_cost_category_check CHECK (category IN ('ACCOMMODATIE', 'TOUR', 'EXCURSIE', 'TICKET', 'TRANSFER', 'TOERISTENBELASTING', 'ALGEMEEN')),
    CONSTRAINT booking_cost_price_status_check CHECK (price_status IN ('ESTIMATED', 'CONFIRMED')),
    CONSTRAINT booking_cost_line_or_activity_check CHECK (booking_line_id IS NULL OR booking_activity_id IS NULL),
    CONSTRAINT booking_cost_part_needs_booking_check CHECK ((booking_line_id IS NULL AND booking_activity_id IS NULL) OR booking_id IS NOT NULL),
    CONSTRAINT booking_cost_on_account_supplier_check CHECK (purchase_method <> 'ON_ACCOUNT' OR supplier_id IS NOT NULL),
    CONSTRAINT booking_cost_none_free_check CHECK (purchase_method <> 'NONE' OR purchase_price = 0),
    CONSTRAINT booking_cost_price_check CHECK (purchase_price >= 0)
);
CREATE INDEX idx_booking_cost_booking_id ON booking_cost USING btree (booking_id);
CREATE INDEX idx_booking_cost_booking_line_id ON booking_cost USING btree (booking_line_id);
CREATE INDEX idx_booking_cost_booking_activity_id ON booking_cost USING btree (booking_activity_id);
CREATE INDEX idx_booking_cost_supplier_id ON booking_cost USING btree (supplier_id);
CREATE INDEX idx_booking_cost_tenant_organization ON booking_cost USING btree (tenant_organization);

-- ---------------------------------------------------------------------------------------------------------------------
-- Termijn (§5.3, §5.4). Betaald / deels betaald volgt uit de allocaties en wordt niet opgeslagen.
-- ---------------------------------------------------------------------------------------------------------------------
CREATE TABLE booking_cost_installment (
    booking_cost_installment_id UUID          NOT NULL,
    booking_cost_id             UUID          NOT NULL,
    sequence                    INT           NOT NULL,
    kind                        VARCHAR(20)   NOT NULL,
    amount                      NUMERIC(12,2) NOT NULL,   -- negatief bij CREDIT (tegoed)
    due_date                    DATE          NOT NULL,   -- bij anker INVOICE_DATE eerst de verwachte datum
    awaiting_invoice            BOOLEAN       NOT NULL DEFAULT FALSE,
    invoice_offset_days         INT,
    released_at                 TIMESTAMP,
    released_by                 UUID,
    cancelled                   BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at                  TIMESTAMP     NOT NULL,
    created_by                  UUID,
    modified_at                 TIMESTAMP,
    modified_by                 UUID,
    tenant_organization         UUID          NOT NULL,
    CONSTRAINT booking_cost_installment_pkey PRIMARY KEY (booking_cost_installment_id),
    CONSTRAINT booking_cost_installment_booking_cost_id_fkey FOREIGN KEY (booking_cost_id) REFERENCES booking_cost (booking_cost_id) ON DELETE CASCADE,
    CONSTRAINT fk_booking_cost_installment_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization (organization_id) ON DELETE RESTRICT,
    CONSTRAINT booking_cost_installment_sequence_key UNIQUE (booking_cost_id, sequence),
    CONSTRAINT booking_cost_installment_kind_check CHECK (kind IN ('DEPOSIT', 'BALANCE', 'FULL', 'CANCELLATION_FEE', 'CREDIT')),
    CONSTRAINT booking_cost_installment_amount_check CHECK ((kind = 'CREDIT' AND amount < 0) OR (kind <> 'CREDIT' AND amount >= 0))
);
CREATE INDEX idx_booking_cost_installment_tenant_organization ON booking_cost_installment USING btree (tenant_organization);

-- ---------------------------------------------------------------------------------------------------------------------
-- Logboek van prijswijzigingen (§10). Wie en wanneer: de auditvelden.
-- ---------------------------------------------------------------------------------------------------------------------
CREATE TABLE booking_cost_price_change (
    booking_cost_price_change_id UUID          NOT NULL,
    booking_cost_id              UUID          NOT NULL,
    old_price                    NUMERIC(12,2) NOT NULL,
    new_price                    NUMERIC(12,2) NOT NULL,
    reason                       VARCHAR(20)   NOT NULL,
    automatic                    BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at                   TIMESTAMP     NOT NULL,
    created_by                   UUID,
    modified_at                  TIMESTAMP,
    modified_by                  UUID,
    tenant_organization          UUID          NOT NULL,
    CONSTRAINT booking_cost_price_change_pkey PRIMARY KEY (booking_cost_price_change_id),
    CONSTRAINT booking_cost_price_change_booking_cost_id_fkey FOREIGN KEY (booking_cost_id) REFERENCES booking_cost (booking_cost_id) ON DELETE CASCADE,
    CONSTRAINT fk_booking_cost_price_change_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization (organization_id) ON DELETE RESTRICT,
    CONSTRAINT booking_cost_price_change_reason_check CHECK (reason IN ('INVOICE', 'PAID_AMOUNT', 'MANUAL'))
);
CREATE INDEX idx_booking_cost_price_change_booking_cost_id ON booking_cost_price_change USING btree (booking_cost_id);
CREATE INDEX idx_booking_cost_price_change_tenant_organization ON booking_cost_price_change USING btree (tenant_organization);

-- ---------------------------------------------------------------------------------------------------------------------
-- Betaling aan een leverancier (§14). In fase 1 alleen handmatig vastgelegd (status PAID), met optioneel bewijs.
-- ---------------------------------------------------------------------------------------------------------------------
CREATE TABLE supplier_payment (
    supplier_payment_id  UUID          NOT NULL,
    supplier_id          UUID,
    payment_method       VARCHAR(20)   NOT NULL,
    amount               NUMERIC(12,2) NOT NULL,
    payment_date         DATE,
    status               VARCHAR(20)   NOT NULL,
    note                 VARCHAR(255),
    receipt_file         BYTEA,
    receipt_file_name    VARCHAR(255),
    receipt_content_type VARCHAR(100),
    created_at           TIMESTAMP     NOT NULL,
    created_by           UUID,
    modified_at          TIMESTAMP,
    modified_by          UUID,
    tenant_organization  UUID          NOT NULL,
    CONSTRAINT supplier_payment_pkey PRIMARY KEY (supplier_payment_id),
    CONSTRAINT supplier_payment_supplier_id_fkey FOREIGN KEY (supplier_id) REFERENCES supplier (supplier_id) ON DELETE RESTRICT,
    CONSTRAINT fk_supplier_payment_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization (organization_id) ON DELETE RESTRICT,
    CONSTRAINT supplier_payment_method_check CHECK (payment_method IN ('TRANSFER', 'CREDIT_CARD', 'IDEAL', 'PIN', 'CASH', 'ADVANCED')),
    CONSTRAINT supplier_payment_status_check CHECK (status IN ('PREPARED', 'SENT', 'PAID', 'FAILED'))
);
CREATE INDEX idx_supplier_payment_supplier_id ON supplier_payment USING btree (supplier_id);
CREATE INDEX idx_supplier_payment_tenant_organization ON supplier_payment USING btree (tenant_organization);

CREATE TABLE supplier_payment_allocation (
    supplier_payment_id         UUID          NOT NULL,
    booking_cost_installment_id UUID          NOT NULL,
    amount                      NUMERIC(12,2) NOT NULL,
    CONSTRAINT supplier_payment_allocation_pkey PRIMARY KEY (supplier_payment_id, booking_cost_installment_id),
    CONSTRAINT supplier_payment_allocation_payment_fkey FOREIGN KEY (supplier_payment_id) REFERENCES supplier_payment (supplier_payment_id) ON DELETE CASCADE,
    CONSTRAINT supplier_payment_allocation_installment_fkey FOREIGN KEY (booking_cost_installment_id) REFERENCES booking_cost_installment (booking_cost_installment_id) ON DELETE RESTRICT
);
CREATE INDEX idx_supplier_payment_allocation_installment ON supplier_payment_allocation USING btree (booking_cost_installment_id);

-- ---------------------------------------------------------------------------------------------------------------------
-- Authorities (§11.1). MANAGER krijgt alles, EMPLOYEE lezen, aanmaken en wijzigen (niet verwijderen).
-- ---------------------------------------------------------------------------------------------------------------------
INSERT INTO authority (authority_id, description, domain, tenant_assignable, introduced_at) VALUES
    ('d1000000-0000-0000-0000-000000000073', 'PURCHASE_READ',   'PURCHASE', true, '2026-12-03'),
    ('d1000000-0000-0000-0000-000000000074', 'PURCHASE_CREATE', 'PURCHASE', true, '2026-12-03'),
    ('d1000000-0000-0000-0000-000000000075', 'PURCHASE_UPDATE', 'PURCHASE', true, '2026-12-03'),
    ('d1000000-0000-0000-0000-000000000076', 'PURCHASE_DELETE', 'PURCHASE', true, '2026-12-03');

INSERT INTO authority_requires (authority_id, required_authority_id) VALUES
    ('d1000000-0000-0000-0000-000000000073', 'd1000000-0000-0000-0000-000000000027'),  -- PURCHASE_READ   -> BOOKING_READ
    ('d1000000-0000-0000-0000-000000000074', 'd1000000-0000-0000-0000-000000000073'),  -- PURCHASE_CREATE -> PURCHASE_READ
    ('d1000000-0000-0000-0000-000000000075', 'd1000000-0000-0000-0000-000000000073'),  -- PURCHASE_UPDATE -> PURCHASE_READ
    ('d1000000-0000-0000-0000-000000000076', 'd1000000-0000-0000-0000-000000000073');  -- PURCHASE_DELETE -> PURCHASE_READ

INSERT INTO system_role_template (system_key, authority_id) VALUES
    ('MANAGER',  'd1000000-0000-0000-0000-000000000073'),
    ('MANAGER',  'd1000000-0000-0000-0000-000000000074'),
    ('MANAGER',  'd1000000-0000-0000-0000-000000000075'),
    ('MANAGER',  'd1000000-0000-0000-0000-000000000076'),
    ('EMPLOYEE', 'd1000000-0000-0000-0000-000000000073'),
    ('EMPLOYEE', 'd1000000-0000-0000-0000-000000000074'),
    ('EMPLOYEE', 'd1000000-0000-0000-0000-000000000075');

SELECT sync_system_roles();
