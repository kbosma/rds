-- Diëten en intoleranties/allergieën per reiziger (zie docs/voorstel-dieten-intoleranties.md).

-- Keuzes uit de vaste lijst: één rij per reiziger per keuze. Hoort bij de reiziger (en daarmee bij diens organisatie)
-- en verdwijnt met hem.
CREATE TABLE traveler_dietary_requirement (
    traveler_id UUID        NOT NULL REFERENCES traveler (traveler_id) ON DELETE CASCADE,
    requirement VARCHAR(30) NOT NULL,
    PRIMARY KEY (traveler_id, requirement),
    CONSTRAINT traveler_dietary_requirement_check CHECK (requirement IN (
        'VEGETARISCH', 'VEGANISTISCH', 'PESCOTARISCH', 'HALAL', 'KOOSJER',
        'GLUTEN', 'LACTOSE', 'NOTEN', 'PINDA', 'SCHAALDIEREN', 'WEEKDIEREN', 'VIS', 'EI',
        'SOJA', 'SELDERIJ', 'MOSTERD', 'SESAM', 'SULFIET', 'LUPINE'))
);

-- Vrije toelichting, en wanneer en door wie (medewerker of boeker) de dieetwensen het laatst wijzigden.
ALTER TABLE traveler ADD COLUMN dietary_notes       VARCHAR(500);
ALTER TABLE traveler ADD COLUMN dietary_modified_at TIMESTAMP;
ALTER TABLE traveler ADD COLUMN dietary_modified_by VARCHAR(20);
ALTER TABLE traveler ADD CONSTRAINT traveler_dietary_modified_by_check
    CHECK (dietary_modified_by IN ('EMPLOYEE', 'BOOKER'));
ALTER TABLE traveler ADD CONSTRAINT traveler_dietary_modified_check
    CHECK ((dietary_modified_at IS NULL) = (dietary_modified_by IS NULL));

-- Tot hoeveel dagen vóór vertrek de boeker zijn dieetwensen mag wijzigen (instelbaar per organisatie).
ALTER TABLE organization_settings ADD COLUMN dietary_change_days_before_departure INTEGER NOT NULL DEFAULT 14;
ALTER TABLE organization_settings ADD CONSTRAINT organization_settings_dietary_days_check
    CHECK (dietary_change_days_before_departure BETWEEN 0 AND 365);

-- Nieuwe soort melding: de boeker heeft dieetwensen gewijzigd (gebruikt vanaf fase 2, het boekerportaal).
ALTER TABLE notification DROP CONSTRAINT notification_kind_check;
ALTER TABLE notification ADD CONSTRAINT notification_kind_check
    CHECK (kind IN ('ALLES_BETAALD', 'OP_REIS', 'WEER_THUIS', 'TERUGBOEKING', 'DIEETWENSEN_GEWIJZIGD'));
