-- =====================================================================================================================
-- Leveranciersbetalingen, fase 2: facturen en betaalrun (docs/voorstel-leveranciersbetalingen.md, §17).
--
-- Inkoopfacturen en verzamelfacturen (invoeren door aan te vinken), goedkeuren en vrijgeven, de instelling
-- "betalen via RDS", betaalrekeningen van de organisatie, de betaalrun met pain.001, vier ogen en IBAN-beheer met
-- goedkeuring. Alle bedragen zijn in euro's en inclusief btw (§12.5). Afletteren met het bankafschrift en de export naar
-- de boekhouding volgen in fase 3.
-- =====================================================================================================================

-- ---------------------------------------------------------------------------------------------------------------------
-- Bankgegevens van de leverancier (§11.3). Alleen te wijzigen via een goedgekeurde IBAN-wijziging; nooit van een factuur.
-- bank_effective_from: vanaf wanneer het huidige IBAN in een betaalrun mag (bij één persoon: goedkeuring + 24 uur).
-- ---------------------------------------------------------------------------------------------------------------------
ALTER TABLE supplier
    ADD COLUMN iban                VARCHAR(34),
    ADD COLUMN bic                 VARCHAR(11),
    ADD COLUMN account_holder_name VARCHAR(140),
    ADD COLUMN bank_effective_from TIMESTAMP,
    ADD COLUMN non_euro            BOOLEAN NOT NULL DEFAULT FALSE;  -- betaalt niet in euro (§7.6)

CREATE TABLE supplier_bank_change (
    supplier_bank_change_id UUID         NOT NULL,
    supplier_id             UUID         NOT NULL,
    old_iban                VARCHAR(34),
    new_iban                VARCHAR(34)  NOT NULL,
    old_bic                 VARCHAR(11),
    new_bic                 VARCHAR(11),
    old_account_holder      VARCHAR(140),
    new_account_holder      VARCHAR(140) NOT NULL,
    phone_verified_by       UUID         NOT NULL,   -- vinkje "telefonisch gecontroleerd"
    phone_verified_at       TIMESTAMP    NOT NULL,
    status                  VARCHAR(20)  NOT NULL,
    approved_by             UUID,                    -- tweede persoon, of dezelfde bij één persoon
    approved_at             TIMESTAMP,
    effective_from          TIMESTAMP,               -- bij één persoon: goedkeuring + 24 uur
    created_at              TIMESTAMP    NOT NULL,
    created_by              UUID,
    modified_at             TIMESTAMP,
    modified_by             UUID,
    tenant_organization     UUID         NOT NULL,
    CONSTRAINT supplier_bank_change_pkey PRIMARY KEY (supplier_bank_change_id),
    CONSTRAINT supplier_bank_change_supplier_id_fkey FOREIGN KEY (supplier_id) REFERENCES supplier (supplier_id) ON DELETE CASCADE,
    CONSTRAINT fk_supplier_bank_change_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization (organization_id) ON DELETE RESTRICT,
    CONSTRAINT supplier_bank_change_status_check CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED'))
);
CREATE INDEX idx_supplier_bank_change_supplier_id ON supplier_bank_change USING btree (supplier_id);
CREATE INDEX idx_supplier_bank_change_tenant_organization ON supplier_bank_change USING btree (tenant_organization);
-- Hooguit één openstaande wijziging per leverancier.
CREATE UNIQUE INDEX uq_supplier_bank_change_pending ON supplier_bank_change (supplier_id) WHERE status = 'PENDING';

-- ---------------------------------------------------------------------------------------------------------------------
-- Inkoopfactuur (§6.1). Een creditnota heeft een negatief totaal. Het bestand staat in de eigen kolom: een
-- verzamelfactuur hoort bij veel boekingen, de tabel document vereist er één.
-- ---------------------------------------------------------------------------------------------------------------------
CREATE TABLE purchase_invoice (
    purchase_invoice_id UUID          NOT NULL,
    supplier_id         UUID          NOT NULL,
    invoice_number      VARCHAR(50)   NOT NULL,
    invoice_date        DATE          NOT NULL,
    due_date            DATE,
    total_amount        NUMERIC(12,2) NOT NULL,
    status              VARCHAR(20)   NOT NULL,
    file                BYTEA,
    file_name           VARCHAR(255),
    file_content_type   VARCHAR(100),
    submitted_at        TIMESTAMP,                 -- klaar voor goedkeuring
    submitted_by        UUID,
    approved_at         TIMESTAMP,                 -- goedgekeurd of afgekeurd
    approved_by         UUID,
    rejection_reason    VARCHAR(255),
    created_at          TIMESTAMP     NOT NULL,
    created_by          UUID,
    modified_at         TIMESTAMP,
    modified_by         UUID,
    tenant_organization UUID          NOT NULL,
    CONSTRAINT purchase_invoice_pkey PRIMARY KEY (purchase_invoice_id),
    CONSTRAINT purchase_invoice_supplier_id_fkey FOREIGN KEY (supplier_id) REFERENCES supplier (supplier_id) ON DELETE RESTRICT,
    CONSTRAINT fk_purchase_invoice_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization (organization_id) ON DELETE RESTRICT,
    CONSTRAINT purchase_invoice_number_key UNIQUE (tenant_organization, supplier_id, invoice_number),
    CONSTRAINT purchase_invoice_status_check CHECK (status IN ('RECEIVED', 'READY', 'APPROVED', 'REJECTED'))
);
CREATE INDEX idx_purchase_invoice_supplier_id ON purchase_invoice USING btree (supplier_id);
CREATE INDEX idx_purchase_invoice_tenant_status ON purchase_invoice USING btree (tenant_organization, status);

-- partial: een deelfactuur (bijvoorbeeld voor het voorschot). Die wordt niet tegen de afgesproken prijs gecontroleerd;
-- de laatste factuur voor een inkooppost wel (§6.3, §6.5).
CREATE TABLE purchase_invoice_line (
    purchase_invoice_line_id UUID          NOT NULL,
    purchase_invoice_id      UUID          NOT NULL,
    sequence                 INT           NOT NULL,
    booking_cost_id          UUID,
    matched_by               VARCHAR(20),
    description              VARCHAR(255)  NOT NULL,
    amount                   NUMERIC(12,2) NOT NULL,
    partial                  BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at               TIMESTAMP     NOT NULL,
    created_by               UUID,
    modified_at              TIMESTAMP,
    modified_by              UUID,
    tenant_organization      UUID          NOT NULL,
    CONSTRAINT purchase_invoice_line_pkey PRIMARY KEY (purchase_invoice_line_id),
    CONSTRAINT purchase_invoice_line_invoice_fkey FOREIGN KEY (purchase_invoice_id) REFERENCES purchase_invoice (purchase_invoice_id) ON DELETE CASCADE,
    CONSTRAINT purchase_invoice_line_booking_cost_fkey FOREIGN KEY (booking_cost_id) REFERENCES booking_cost (booking_cost_id) ON DELETE RESTRICT,
    CONSTRAINT fk_purchase_invoice_line_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization (organization_id) ON DELETE RESTRICT,
    CONSTRAINT purchase_invoice_line_sequence_key UNIQUE (purchase_invoice_id, sequence),
    CONSTRAINT purchase_invoice_line_matched_by_check CHECK (matched_by IN ('SELECTED', 'AUTOMATIC', 'NEW_COST')),
    CONSTRAINT purchase_invoice_line_cost_check CHECK ((booking_cost_id IS NULL) = (matched_by IS NULL))
);
CREATE INDEX idx_purchase_invoice_line_booking_cost_id ON purchase_invoice_line USING btree (booking_cost_id);
CREATE INDEX idx_purchase_invoice_line_tenant_organization ON purchase_invoice_line USING btree (tenant_organization);

-- Bij reden INVOICE: de factuur waarop de prijs is aangepast.
ALTER TABLE booking_cost_price_change
    ADD COLUMN purchase_invoice_id UUID,
    ADD CONSTRAINT booking_cost_price_change_invoice_fkey FOREIGN KEY (purchase_invoice_id) REFERENCES purchase_invoice (purchase_invoice_id) ON DELETE SET NULL;

-- ---------------------------------------------------------------------------------------------------------------------
-- Betaalrekening(en) van de organisatie (§7.5) en de instelling "betalen via RDS" (§13.2).
-- ---------------------------------------------------------------------------------------------------------------------
CREATE TABLE organization_bank_account (
    organization_bank_account_id UUID         NOT NULL,
    iban                         VARCHAR(34)  NOT NULL,
    bic                          VARCHAR(11),
    account_holder               VARCHAR(140) NOT NULL,
    is_default                   BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at                   TIMESTAMP    NOT NULL,
    created_by                   UUID,
    modified_at                  TIMESTAMP,
    modified_by                  UUID,
    tenant_organization          UUID         NOT NULL,
    CONSTRAINT organization_bank_account_pkey PRIMARY KEY (organization_bank_account_id),
    CONSTRAINT fk_organization_bank_account_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization (organization_id) ON DELETE RESTRICT,
    CONSTRAINT organization_bank_account_iban_key UNIQUE (tenant_organization, iban)
);

ALTER TABLE organization_settings
    ADD COLUMN pay_via_rds BOOLEAN NOT NULL DEFAULT TRUE;

-- ---------------------------------------------------------------------------------------------------------------------
-- Betaalrun (§7) en de uitbreiding van de betaling aan een leverancier.
-- ---------------------------------------------------------------------------------------------------------------------
CREATE TABLE payment_batch (
    payment_batch_id             UUID        NOT NULL,
    pay_until_date               DATE        NOT NULL,
    execution_date               DATE        NOT NULL,
    organization_bank_account_id UUID        NOT NULL,
    status                       VARCHAR(20) NOT NULL,
    approved_at                  TIMESTAMP,
    approved_by                  UUID,
    pain001_file                 BYTEA,
    file_created_at              TIMESTAMP,
    file_created_by              UUID,
    created_at                   TIMESTAMP   NOT NULL,
    created_by                   UUID,
    modified_at                  TIMESTAMP,
    modified_by                  UUID,
    tenant_organization          UUID        NOT NULL,
    CONSTRAINT payment_batch_pkey PRIMARY KEY (payment_batch_id),
    CONSTRAINT payment_batch_bank_account_fkey FOREIGN KEY (organization_bank_account_id) REFERENCES organization_bank_account (organization_bank_account_id) ON DELETE RESTRICT,
    CONSTRAINT fk_payment_batch_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization (organization_id) ON DELETE RESTRICT,
    CONSTRAINT payment_batch_status_check CHECK (status IN ('DRAFT', 'APPROVED', 'FILE_CREATED', 'COMPLETED', 'CANCELLED'))
);
CREATE INDEX idx_payment_batch_tenant_organization ON payment_batch USING btree (tenant_organization);

ALTER TABLE supplier_payment
    ADD COLUMN payment_batch_id        UUID,
    ADD COLUMN end_to_end_id           VARCHAR(35),
    ADD COLUMN iban_snapshot           VARCHAR(34),
    ADD COLUMN bic_snapshot            VARCHAR(11),
    ADD COLUMN account_holder_snapshot VARCHAR(140),
    ADD COLUMN remittance_info         VARCHAR(140),
    ADD CONSTRAINT supplier_payment_batch_fkey FOREIGN KEY (payment_batch_id) REFERENCES payment_batch (payment_batch_id) ON DELETE RESTRICT,
    ADD CONSTRAINT supplier_payment_end_to_end_id_key UNIQUE (end_to_end_id);
CREATE INDEX idx_supplier_payment_batch_id ON supplier_payment USING btree (payment_batch_id);

-- ---------------------------------------------------------------------------------------------------------------------
-- Authorities (§11.1). MANAGER krijgt alles; EMPLOYEE lezen en facturen invoeren, niet goedkeuren en geen bankgegevens.
-- ---------------------------------------------------------------------------------------------------------------------
INSERT INTO authority (authority_id, description, domain, tenant_assignable, introduced_at) VALUES
    ('d1000000-0000-0000-0000-000000000077', 'PURCHASE_INVOICE_READ',    'PURCHASE_INVOICE', true, '2026-12-03'),
    ('d1000000-0000-0000-0000-000000000078', 'PURCHASE_INVOICE_CREATE',  'PURCHASE_INVOICE', true, '2026-12-03'),
    ('d1000000-0000-0000-0000-000000000079', 'PURCHASE_INVOICE_UPDATE',  'PURCHASE_INVOICE', true, '2026-12-03'),
    ('d1000000-0000-0000-0000-000000000080', 'PURCHASE_INVOICE_APPROVE', 'PURCHASE_INVOICE', true, '2026-12-03'),
    ('d1000000-0000-0000-0000-000000000081', 'SUPPLIER_PAYMENT_READ',    'SUPPLIER_PAYMENT', true, '2026-12-03'),
    ('d1000000-0000-0000-0000-000000000082', 'SUPPLIER_PAYMENT_CREATE',  'SUPPLIER_PAYMENT', true, '2026-12-03'),
    ('d1000000-0000-0000-0000-000000000083', 'SUPPLIER_PAYMENT_APPROVE', 'SUPPLIER_PAYMENT', true, '2026-12-03'),
    ('d1000000-0000-0000-0000-000000000084', 'SUPPLIER_BANK_UPDATE',     'SUPPLIER',         true, '2026-12-03');

INSERT INTO authority_requires (authority_id, required_authority_id) VALUES
    ('d1000000-0000-0000-0000-000000000077', 'd1000000-0000-0000-0000-000000000073'),  -- PURCHASE_INVOICE_READ    -> PURCHASE_READ
    ('d1000000-0000-0000-0000-000000000078', 'd1000000-0000-0000-0000-000000000077'),  -- PURCHASE_INVOICE_CREATE  -> PURCHASE_INVOICE_READ
    ('d1000000-0000-0000-0000-000000000079', 'd1000000-0000-0000-0000-000000000077'),  -- PURCHASE_INVOICE_UPDATE  -> PURCHASE_INVOICE_READ
    ('d1000000-0000-0000-0000-000000000080', 'd1000000-0000-0000-0000-000000000077'),  -- PURCHASE_INVOICE_APPROVE -> PURCHASE_INVOICE_READ
    ('d1000000-0000-0000-0000-000000000081', 'd1000000-0000-0000-0000-000000000073'),  -- SUPPLIER_PAYMENT_READ    -> PURCHASE_READ
    ('d1000000-0000-0000-0000-000000000082', 'd1000000-0000-0000-0000-000000000081'),  -- SUPPLIER_PAYMENT_CREATE  -> SUPPLIER_PAYMENT_READ
    ('d1000000-0000-0000-0000-000000000083', 'd1000000-0000-0000-0000-000000000081'),  -- SUPPLIER_PAYMENT_APPROVE -> SUPPLIER_PAYMENT_READ
    ('d1000000-0000-0000-0000-000000000084', 'd1000000-0000-0000-0000-000000000043');  -- SUPPLIER_BANK_UPDATE     -> SUPPLIER_UPDATE

INSERT INTO system_role_template (system_key, authority_id) VALUES
    ('MANAGER',  'd1000000-0000-0000-0000-000000000077'),
    ('MANAGER',  'd1000000-0000-0000-0000-000000000078'),
    ('MANAGER',  'd1000000-0000-0000-0000-000000000079'),
    ('MANAGER',  'd1000000-0000-0000-0000-000000000080'),
    ('MANAGER',  'd1000000-0000-0000-0000-000000000081'),
    ('MANAGER',  'd1000000-0000-0000-0000-000000000082'),
    ('MANAGER',  'd1000000-0000-0000-0000-000000000083'),
    ('MANAGER',  'd1000000-0000-0000-0000-000000000084'),
    ('EMPLOYEE', 'd1000000-0000-0000-0000-000000000077'),
    ('EMPLOYEE', 'd1000000-0000-0000-0000-000000000078'),
    ('EMPLOYEE', 'd1000000-0000-0000-0000-000000000079'),
    ('EMPLOYEE', 'd1000000-0000-0000-0000-000000000081');

SELECT sync_system_roles();
