-- =====================================================================================================================
-- Leveranciersbetalingen, fase 3 aangescherpt na review (docs/voorstel-leveranciersbetalingen.md, §9 en §13.4).
-- =====================================================================================================================

-- Het kenmerk van de bank is uniek per rekening, niet per organisatie: twee banken kunnen hetzelfde kenmerk gebruiken.
ALTER TABLE bank_transaction DROP CONSTRAINT bank_transaction_reference_key;
ALTER TABLE bank_transaction
    ADD CONSTRAINT bank_transaction_reference_key UNIQUE (tenant_organization, account_iban, bank_reference);

-- Een geëxporteerde betaling die daarna is teruggeboekt of losgekoppeld, gaat in de volgende export mee als vervallen.
ALTER TABLE accounting_export_item ADD COLUMN withdrawn BOOLEAN NOT NULL DEFAULT FALSE;
