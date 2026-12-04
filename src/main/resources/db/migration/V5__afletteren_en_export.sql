-- =====================================================================================================================
-- Leveranciersbetalingen, fase 3: afletteren en boekhouding (docs/voorstel-leveranciersbetalingen.md, §17).
--
-- Het bankafschrift (camt.053) inlezen en afschrijvingen koppelen aan overboekingen (§9), de lijst "nog te koppelen",
-- en de generieke export naar de boekhouding: CSV-bestanden en pdf's in één zip (§13.4).
-- =====================================================================================================================

-- ---------------------------------------------------------------------------------------------------------------------
-- Regel uit een geüpload bankafschrift (§9). Alleen afschrijvingen en terugboekingen van onze eigen overboekingen worden
-- bewaard; andere bijschrijvingen (ontvangsten van boekers) lopen via Mollie en worden overgeslagen.
--   amount:        negatief = afschrijving, positief = terugboeking
--   bank_reference: uniek kenmerk van de bank (of afgeleid van de regel); voorkomt dubbel inlezen
--   match_type:    hoe de regel gekoppeld is; leeg = nog te koppelen (tenzij ignored)
-- ---------------------------------------------------------------------------------------------------------------------
CREATE TABLE bank_transaction (
    bank_transaction_id  UUID          NOT NULL,
    account_iban         VARCHAR(34)   NOT NULL,      -- eigen rekening waarop de regel staat
    booking_date         DATE          NOT NULL,
    amount               NUMERIC(12,2) NOT NULL,
    counterparty_iban    VARCHAR(34),
    counterparty_name    VARCHAR(140),
    description          VARCHAR(500),
    end_to_end_id        VARCHAR(35),
    bank_reference       VARCHAR(120)  NOT NULL,
    file_name            VARCHAR(255),
    supplier_payment_id  UUID,
    match_type           VARCHAR(20),
    matched_at           TIMESTAMP,
    matched_by           UUID,                         -- leeg bij automatisch koppelen
    ignored              BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at           TIMESTAMP     NOT NULL,
    created_by           UUID,
    modified_at          TIMESTAMP,
    modified_by          UUID,
    tenant_organization  UUID          NOT NULL,
    CONSTRAINT bank_transaction_pkey PRIMARY KEY (bank_transaction_id),
    CONSTRAINT bank_transaction_payment_fkey FOREIGN KEY (supplier_payment_id) REFERENCES supplier_payment (supplier_payment_id) ON DELETE SET NULL,
    CONSTRAINT fk_bank_transaction_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization (organization_id) ON DELETE RESTRICT,
    CONSTRAINT bank_transaction_reference_key UNIQUE (tenant_organization, bank_reference),
    CONSTRAINT bank_transaction_match_type_check CHECK (match_type IN ('AUTOMATIC', 'PAYMENT', 'INSTALLMENTS', 'REVERSAL')),
    CONSTRAINT bank_transaction_state_check CHECK (NOT (ignored AND match_type IS NOT NULL))
);
CREATE INDEX idx_bank_transaction_tenant_open ON bank_transaction USING btree (tenant_organization)
    WHERE match_type IS NULL AND ignored = FALSE;
CREATE INDEX idx_bank_transaction_supplier_payment_id ON bank_transaction USING btree (supplier_payment_id);

-- ---------------------------------------------------------------------------------------------------------------------
-- Export naar de boekhouding (§13.4): het zipbestand, en welke onderdelen (in welke versie) erin zaten. Een onderdeel
-- dat na de export is gewijzigd, gaat in de volgende export mee als correctie.
-- ---------------------------------------------------------------------------------------------------------------------
CREATE TABLE accounting_export (
    accounting_export_id UUID         NOT NULL,
    period_from          DATE         NOT NULL,
    period_until         DATE         NOT NULL,
    format               VARCHAR(20)  NOT NULL,
    file                 BYTEA        NOT NULL,
    file_name            VARCHAR(255) NOT NULL,
    item_count           INT          NOT NULL,
    correction_count     INT          NOT NULL,
    created_at           TIMESTAMP    NOT NULL,
    created_by           UUID,
    modified_at          TIMESTAMP,
    modified_by          UUID,
    tenant_organization  UUID         NOT NULL,
    CONSTRAINT accounting_export_pkey PRIMARY KEY (accounting_export_id),
    CONSTRAINT fk_accounting_export_tenant_organization FOREIGN KEY (tenant_organization) REFERENCES organization (organization_id) ON DELETE RESTRICT,
    CONSTRAINT accounting_export_format_check CHECK (format IN ('CSV_ZIP')),
    CONSTRAINT accounting_export_period_check CHECK (period_from <= period_until)
);
CREATE INDEX idx_accounting_export_tenant_organization ON accounting_export USING btree (tenant_organization, created_at);

CREATE TABLE accounting_export_item (
    accounting_export_id UUID        NOT NULL,
    item_type            VARCHAR(30) NOT NULL,
    item_id              UUID        NOT NULL,
    item_version         TIMESTAMP   NOT NULL,        -- gewijzigd-op bij de export: later gewijzigd = correctie
    correction           BOOLEAN     NOT NULL DEFAULT FALSE,
    CONSTRAINT accounting_export_item_pkey PRIMARY KEY (accounting_export_id, item_type, item_id),
    CONSTRAINT accounting_export_item_export_fkey FOREIGN KEY (accounting_export_id) REFERENCES accounting_export (accounting_export_id) ON DELETE CASCADE,
    CONSTRAINT accounting_export_item_type_check CHECK (item_type IN ('PURCHASE_INVOICE', 'SUPPLIER_PAYMENT', 'BOOKING',
        'BOOKER_PAYMENT', 'PRICE_CHANGE'))
);
CREATE INDEX idx_accounting_export_item_item ON accounting_export_item USING btree (item_type, item_id);

-- ---------------------------------------------------------------------------------------------------------------------
-- Authorities (§11.1). Alleen MANAGER: de export is voor de boekhouder.
-- ---------------------------------------------------------------------------------------------------------------------
INSERT INTO authority (authority_id, description, domain, tenant_assignable, introduced_at) VALUES
    ('d1000000-0000-0000-0000-000000000085', 'ACCOUNTING_EXPORT_READ',   'ACCOUNTING_EXPORT', true, '2026-12-04'),
    ('d1000000-0000-0000-0000-000000000086', 'ACCOUNTING_EXPORT_CREATE', 'ACCOUNTING_EXPORT', true, '2026-12-04');

INSERT INTO authority_requires (authority_id, required_authority_id) VALUES
    ('d1000000-0000-0000-0000-000000000085', 'd1000000-0000-0000-0000-000000000073'),  -- ACCOUNTING_EXPORT_READ   -> PURCHASE_READ
    ('d1000000-0000-0000-0000-000000000086', 'd1000000-0000-0000-0000-000000000085');  -- ACCOUNTING_EXPORT_CREATE -> ACCOUNTING_EXPORT_READ

INSERT INTO system_role_template (system_key, authority_id) VALUES
    ('MANAGER', 'd1000000-0000-0000-0000-000000000085'),
    ('MANAGER', 'd1000000-0000-0000-0000-000000000086');

SELECT sync_system_roles();
