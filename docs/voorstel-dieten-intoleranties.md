# Voorstel: diëten en intoleranties per reiziger

Status: **gebouwd in drie fasen** (fase 1: PR #34, fase 2: PR #35, fase 3: templates, bewaartermijn en documentatie). Alle
keuzes zijn met de opdrachtgever afgestemd (§1 en §10). Afwijkingen tijdens de bouw staan in §12.

Samengevat:

- **Per reiziger** leg je diëten en intoleranties/allergieën vast. De hoofdboeker telt mee als hij meereist (hij is
  dan zelf een reiziger, zie de feature *hoofdboeker als reiziger*).
- **Vaste lijst plus toelichting.** Je kiest uit een vaste lijst (bv. vegetarisch, glutenvrij, notenallergie) en kunt
  daarnaast een vrije toelichting geven.
- **Medewerker én boeker** kunnen het invullen: de medewerker in de medewerkersapp, de boeker zelf in het boekerportaal.
- **Zichtbaar waar het ertoe doet:** op de boekingspagina, als variabele in e-mail- en Word-templates (bv. voor de
  leverancier), en de medewerker krijgt een **melding** als de boeker iets wijzigt.
- **Gezondheidsgegevens.** Allergieën en intoleranties zijn bijzondere persoonsgegevens (AVG art. 9). Dat bepaalt
  wie ze ziet, hoe lang we ze bewaren en wat de boeker vooraf te lezen krijgt (§7).

Verwante documenten: [domain.md](domain.md), [database-model.md](database-model.md), [bookerportal.md](bookerportal.md),
[templates.md](templates.md), [security.md](security.md).

---

## 1. Besluiten

| Vraag | Besluit |
|---|---|
| Voor wie? | Per reiziger. |
| Wie vult in? | Medewerker (medewerkersapp) en boeker (boekerportaal). |
| Hoe? | Vaste lijst + vrije toelichting. |
| Wat gebeurt ermee? | Tonen op de boekingspagina; beschikbaar in templates/documenten; melding bij een wijziging door de boeker. |
| Lijst per organisatie? | Nee, vast in de code (§10.1). |
| Tot wanneer wijzigt de boeker? | Tot een aantal dagen vóór vertrek; dat aantal stelt de organisatie in bij *Instellingen* (§10.2). |
| Bewaren? | Wissen 30 dagen na terugkeer (§10.3). |
| Melding bij wijziging door een collega? | Nee, alleen door de boeker (§10.4). |
| Doorgeven aan leveranciers? | Via de templatevariabelen; geen apart overzicht (§10.5). |

## 2. De vaste lijst

Twee groepen, omdat ze een ander gewicht hebben: een dieet is een voorkeur, een allergie kan gevaarlijk zijn. In de
schermen staan allergieën daarom apart en in een waarschuwingskleur.

| Groep | Waarden (code → label) |
|---|---|
| Dieet | `VEGETARISCH` vegetarisch · `VEGANISTISCH` veganistisch · `PESCOTARISCH` pescotarisch · `HALAL` halal · `KOOSJER` koosjer |
| Allergie of intolerantie | `GLUTEN` gluten · `LACTOSE` lactose · `NOTEN` noten · `PINDA` pinda's · `SCHAALDIEREN` schaaldieren · `WEEKDIEREN` weekdieren · `VIS` vis · `EI` ei · `SOJA` soja · `SELDERIJ` selderij · `MOSTERD` mosterd · `SESAM` sesam · `SULFIET` sulfiet · `LUPINE` lupine |

De allergieën zijn de 14 allergenen die horeca in de EU verplicht moet kunnen melden (lactose staat er los naast als
intolerantie). Zo sluit de lijst aan bij wat een hotel of restaurant zelf gebruikt.

De lijst ligt **vast in de code** (een enum, zoals de boekingsstatus), met labels in `nl.json`/`en.json`. Alles wat er
niet in staat, gaat in de toelichting.

## 3. Datamodel

Nieuwe migratie (de eerstvolgende vrije, nu `V29`).

```sql
-- Keuzes uit de vaste lijst: één rij per reiziger per keuze.
CREATE TABLE traveler_dietary_requirement (
    traveler_id UUID        NOT NULL REFERENCES traveler (traveler_id) ON DELETE CASCADE,
    requirement VARCHAR(30) NOT NULL,
    PRIMARY KEY (traveler_id, requirement),
    CONSTRAINT traveler_dietary_requirement_check CHECK (requirement IN (
        'VEGETARISCH', 'VEGANISTISCH', 'PESCOTARISCH', 'HALAL', 'KOOSJER',
        'GLUTEN', 'LACTOSE', 'NOTEN', 'PINDA', 'SCHAALDIEREN', 'WEEKDIEREN', 'VIS', 'EI',
        'SOJA', 'SELDERIJ', 'MOSTERD', 'SESAM', 'SULFIET', 'LUPINE'))
);

-- Vrije toelichting en wie het laatst iets aan de dieetwensen wijzigde (medewerker of boeker).
ALTER TABLE traveler ADD COLUMN dietary_notes       VARCHAR(500);
ALTER TABLE traveler ADD COLUMN dietary_modified_at TIMESTAMP;
ALTER TABLE traveler ADD COLUMN dietary_modified_by VARCHAR(20)
    CONSTRAINT traveler_dietary_modified_by_check CHECK (dietary_modified_by IN ('EMPLOYEE', 'BOOKER'));

-- Tot hoeveel dagen vóór vertrek de boeker zijn dieetwensen mag wijzigen (instelbaar per organisatie).
ALTER TABLE organization_settings ADD COLUMN dietary_change_days_before_departure INTEGER NOT NULL DEFAULT 14;
ALTER TABLE organization_settings ADD CONSTRAINT organization_settings_dietary_days_check
    CHECK (dietary_change_days_before_departure BETWEEN 0 AND 365);

-- Nieuwe soort melding.
ALTER TABLE notification DROP CONSTRAINT notification_kind_check;
ALTER TABLE notification ADD CONSTRAINT notification_kind_check
    CHECK (kind IN ('ALLES_BETAALD', 'OP_REIS', 'WEER_THUIS', 'TERUGBOEKING', 'DIEETWENSEN_GEWIJZIGD'));
```

- **Een koppeltabel, geen tekstveld met komma's:** de database bewaakt de geldige waarden, en filteren
  ("welke reizigers hebben een notenallergie?") blijft eenvoudig.
- **Geen eigen `tenant_organization`:** de rijen horen bij een reiziger en gaan met hem mee (cascade). Tenant-filtering
  loopt via de reiziger, die al tenant-gebonden is.
- In Java: `Traveler` krijgt een `@ElementCollection Set<DietaryRequirement>` en `dietaryNotes`. Geen setters: een
  methode `updateDietary(Set<…>, String notes, DietarySource source)` (immutable entities, zie CLAUDE.md).
- **`dietary_modified_by`** zegt alleen *wie* (medewerker of boeker), voor de melding en voor de tekst "laatst gewijzigd
  door de boeker op …". De gewone auditvelden (`modified_at/by`) blijven ongewijzigd in gebruik.

## 4. Backend

**Medewerkersapp** – via de bestaande reizigers-API:

- `TravelerDto` krijgt `dietaryRequirements: string[]` en `dietaryNotes` (`@Size(max = 500)`).
- `PUT /api/travelers/{id}` slaat ze op met dezelfde authority als de rest van de reiziger. Geen nieuwe authority.

**Boekerportaal** – nieuw, alleen voor de reizigers van de eigen boeking (`BookerContext`):

| Methode | Pad | Authority | Wat |
|---|---|---|---|
| GET | `/api/booker-portal/travelers` | `BOOKER_PORTAL_READ` | reizigers met voornaam, achternaam, keuzes en toelichting |
| PUT | `/api/booker-portal/travelers/{id}/dietary` | `BOOKER_PORTAL_UPDATE` | keuzes en toelichting van één reiziger opslaan |

- Een reiziger van een andere boeking geeft `404` (niet `403`: niets prijsgeven).
- Wijzigen kan tot *X* dagen vóór de vertrekdatum, met *X* uit de instellingen van de organisatie
  (`dietary_change_days_before_departure`, standaard 14; 0 = tot en met de dag vóór vertrek). Daarna `400` met een
  duidelijke melding. De overview-API geeft de uiterste wijzigdatum mee, zodat het portaal die kan tonen.
- Zonder vertrekdatum (nog geen accommodaties of activiteiten) mag de boeker altijd wijzigen.
- Business logic in een `BookerPortalTravelerService`, de controller blijft dun.

**Melding** – bij elke wijziging door de **boeker** (niet door een medewerker):

- `NotificationKind.DIEETWENSEN_GEWIJZIGD`, titel "Dieetwensen gewijzigd door de boeker (BK-…)".
- Staat er voor die boeking al een openstaande melding van deze soort, dan komt er geen tweede bij. Zo krijg je één
  melding als de boeker in één sessie drie reizigers aanpast.

## 5. Medewerkersapp

- **Reiziger-dialog:** een nieuwe sectie *Dieet en allergieën* onder de persoonsgegevens, in de bestaande opbouw
  (`.form-section`).
  - Twee groepen keuzechips (dieet / allergie of intolerantie), allergieën in de waarschuwingskleur.
  - Een tekstveld *Toelichting* (max. 500 tekens, met teller).
  - Als de boeker het laatst iets wijzigde: de regel "Laatst gewijzigd door de boeker op 12 okt 2026".
- **Boekingspagina, kaart Reizigers:** per reiziger kleine badges voor de keuzes (allergieën rood/oranje, met icoon),
  de toelichting als tooltip. Zo zie je in één oogopslag wie waar op moet letten.
- **Meldingen:** de nieuwe soort verschijnt in de bestaande meldingenlijst en op de boeking.
- **Instellingen:** bij *Instellingen* een veld *Dieetwensen wijzigen tot … dagen vóór vertrek* (0–365, standaard 14),
  naast de bestaande betalingstermijnen. Wijzigen met de bestaande authority `ORGANIZATION_SETTINGS_UPDATE`.

## 6. Boekerportaal

- Op het dashboard een kaart **Reizigers en dieetwensen**: per reiziger de keuzes en een knop *Wijzigen*.
- *Wijzigen* opent een dialog met dezelfde twee groepen keuzes en de toelichting, in de stijl van de inlogschermen
  (label in de rand, foutmeldingen onder het veld).
- Boven het formulier een korte uitleg (§7): waarvoor we het gebruiken en met wie we het delen.
- Op de kaart staat tot wanneer de boeker kan wijzigen ("U kunt dit wijzigen tot 1 juni 2027"). Daarna is de kaart
  alleen-lezen, met de tekst "Wijzigen kan niet meer; neem contact met ons op".

## 7. Privacy (AVG)

Allergieën en intoleranties zeggen iets over iemands gezondheid en zijn daarmee bijzondere persoonsgegevens. Voorstel:

- **Doel en uitleg:** in het portaal staat bij het formulier waarvoor we het gebruiken ("zodat accommodaties en
  activiteiten rekening met u kunnen houden") en dat we het delen met de betrokken leveranciers. Invullen is vrijwillig.
- **Zo min mogelijk:** alleen de vaste lijst en een korte toelichting; geen medische details vragen.
- **Toegang:** alleen wie de boeking mag zien (bestaande tenant-filtering en authorities). Het portaal toont alleen de
  reizigers van de eigen boeking.
- **Bewaren:** keuzes en toelichting worden 30 dagen na terugkeer gewist door de bestaande nachtelijke statusjob. De
  reiziger zelf blijft bestaan.
- **Templates:** de variabelen komen alleen in documenten die een medewerker bewust maakt of verstuurt.

> Dit is een technisch voorstel, geen juridisch advies. De tekst voor de boeker en de bewaartermijn moeten worden
> afgestemd met wie bij de organisatie over privacy gaat.

## 8. Templates en documenten

In `booking.travelers` (e-mail- én Word-templates) krijgt elke reiziger drie velden erbij:

| Variabele | Inhoud |
|---|---|
| `t.diets` | dieet-labels, met komma's, bv. "vegetarisch" |
| `t.allergies` | allergie-labels, met komma's, bv. "gluten, noten" |
| `t.dietaryNotes` | de toelichting |

- In de editor verschijnen ze in de variabelenlijst en in de herhaalde tabel *reizigers*.
- Leeg is leeg (geen "—"), zodat een kolom in een tabel netjes blijft.
- Backend: `TravelerContext` uitbreiden; labels in de taal van de organisatie.

## 9. Tests en documentatie

- **Backend (JUnit/Mockito):**
  - opslaan en valideren (onbekende waarde → `400`, toelichting te lang → `400`);
  - portaal alleen eigen reizigers (`404` op andermans reiziger);
  - niet meer wijzigen na de ingestelde termijn (grensgevallen: precies op de dag, 0 dagen, geen vertrekdatum);
  - wissen 30 dagen na terugkeer;
  - melding alleen bij wijziging door de boeker, en geen dubbele open melding;
  - templatevariabelen gevuld en leeg.
- **Frontend (Jasmine):** reiziger-dialog (keuzes en toelichting heen en terug), badges op de boekingspagina,
  portaalkaart en -dialog (opslaan, alleen-lezen na vertrek).
- **Docs:** `domain.md`, `database-model.md`, `bookerportal.md`, `templates.md`, `handleiding.md` en de
  gebruikershandleiding.

## 10. Besluiten op de open vragen

| # | Vraag | Besluit |
|---|---|---|
| 1 | Lijst per organisatie? | **Nee**, vast in de code. Een eigen lijst kan later, maar maakt templates en filteren ingewikkelder. |
| 2 | Tot wanneer mag de boeker wijzigen? | **Tot X dagen vóór vertrek; X is instelbaar** bij *Instellingen* (standaard 14). |
| 3 | Bewaartermijn? | **30 dagen na terugkeer** automatisch wissen. De reiziger blijft bestaan. |
| 4 | Melding ook bij wijziging door een collega? | **Nee**, alleen bij een wijziging door de boeker. |
| 5 | Doorsturen naar leveranciers? | **De templatevariabelen volstaan**; geen apart overzicht per accommodatie of activiteit. |

## 11. Fasering

| Fase | Inhoud |
|---|---|
| 1 | Migratie, backend medewerkersapp, reiziger-dialog, badges op de boekingspagina en de instelling *X dagen*. |
| 2 | Portaal-API en portaalkaart met dialog, melding bij wijziging door de boeker. |
| 3 | Templatevariabelen, bewaartermijn, documentatie en handleiding. |

Elke fase is los te mergen en te testen.

## 12. Afwijkingen tijdens de bouw

- **Laatste wijzigdag**: vertrekdatum − (instelling + 1) dagen, inclusief. Zo betekent 0 "tot en met de dag vóór
  vertrek" en 14 "tot en met 15 dagen ervoor".
- **Termijn in het portaal**: niet in de overview-API maar in `GET /api/booker-portal/travelers` (`lastChangeDate`,
  `changeable`), samen met de reizigers die de kaart toont.
- **Weigering na de termijn**: de dialog zegt "Wijzigen kan niet meer" (niet "probeer opnieuw") en de kaart ververst
  naar alleen-lezen.
- **Templates**: naast de variabelen in `booking.travelers` een kant-en-klare herhaalde tabel *Reizigers met
  dieetwensen* in de editor (naam, dieet, allergieën, toelichting).
- **Bewaartermijn**: een eigen nachtelijke job (`DietaryRetentionJob`, 02:30, instelbaar met
  `app.dietary-retention.cron`), los van de statusengine. Einde van de reis = laatste einddatum van de
  accommodatieregels; zonder regels wordt niets gewist.

