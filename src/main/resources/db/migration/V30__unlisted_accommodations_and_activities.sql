-- Losse accommodaties en activiteiten: alleen voor één boeking, niet in de vaste lijst (Accommodaties /
-- Activiteiten). Wie de rechten heeft, kan ze later in de lijst opnemen; een accommodatie in de lijst moet dan een
-- code hebben. Bestaande rijen staan in de lijst.
ALTER TABLE accommodation ADD COLUMN listed BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE accommodation ALTER COLUMN key DROP NOT NULL;
ALTER TABLE accommodation ADD CONSTRAINT accommodation_listed_key_check
    CHECK (NOT listed OR (key IS NOT NULL AND btrim(key) <> ''));
CREATE INDEX idx_accommodation_listed ON accommodation (tenant_organization, listed);

ALTER TABLE activity ADD COLUMN listed BOOLEAN NOT NULL DEFAULT TRUE;
CREATE INDEX idx_activity_listed ON activity (tenant_organization, listed);

-- Een losse accommodatie hoeft geen leverancier te hebben.
ALTER TABLE booking_line ALTER COLUMN supplier_id DROP NOT NULL;

-- Telefoonnummer van een leverancier (bv. om een losse accommodatie te bellen).
ALTER TABLE supplier ADD COLUMN telephone VARCHAR(50);
