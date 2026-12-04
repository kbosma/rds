# Database Model

Dit document beschrijft het volledige databasemodel per tabel/entiteit (stand: basismigratie **V1** = oude V1–V30, 01-12-2026, plus **V3** inkoop vastleggen, 03-12-2026). Onderaan staan relatiediagrammen per module.
Gebruik dit als referentie bij het aanvragen van database-wijzigingen die doorgevoerd moeten worden in alle lagen (Entity, DTO, Mapper, Service, Repository, Controller en frontend).

De waarheid is het Flyway-schema in `src/main/resources/db/migration`. Sinds 01-12-2026 is dat één basismigratie **`V1__baseline.sql`**: het schema zoals het na de oude migraties V1–V30 was, plus de vaste gegevens (authorities, `authority_requires`, `system_role_template`, de platformorganisatie *RDS Platform* met de ADMIN-rol en de gebruiker `admin`). Daarnaast:

| Locatie | Versie | Inhoud | Geladen door |
|---|---|---|---|
| `db/migration` | V1, daarna V3, V4, V5, … | schema en vaste gegevens | app, tests en demo |
| `db/seed` | V2, V6.1 | startdata: reisorganisatie **De Kwinne** met manager `kees.bosma`, stamgegevens en 12 boekingen in 2027 (V2); daarbovenop inkoop (V6.1): betaalafspraken, 18 inkoopregels met termijnen, drie goedgekeurde inkoopfacturen, een afgeronde betaalrun met twee overboekingen en het bijbehorende, gekoppelde bankafschrift | alleen de app (`application.yaml`) |
| `src/test/resources/db/testdata` | V2 | de testdata (Puurkroatie, TechPartner BV en hun gebruikers en boekingen) | alleen de tests |

Een leeg schema plus een deploy geeft dus weer precies de basis met De Kwinne (`StartDataSeedTest` bewaakt dat). De inkoopseed heeft nummer 6.1, zodat de volgende migratie gewoon V7 blijft. Hij slaat zichzelf over (met een NOTICE in het log) als De Kwinne ontbreekt, als een van de boekingsregels uit V2 weg is, of als De Kwinne al eigen inkoop, inkoopfacturen of bankrekeningen heeft: een database waarin al gewerkt is blijft dus ongemoeid. Een nieuwe wijziging gaat **altijd** via een nieuwe migratie in `db/migration` (V3 en verder); pas `V1__baseline.sql` en de seeds niet aan, behalve de seeds samen met hun tests. Waar dit document of een ander nog een oud nummer noemt (V5, V24, …), gaat het over de geschiedenis van een kolom of tabel vóór de basismigratie. Hibernate staat op `ddl-auto: validate`: een entity die niet exact bij het schema past laat de applicatie niet starten.

---

## Conventies

- **Primary keys**: UUID, auto-gegenereerd (`@GeneratedValue(strategy = GenerationType.UUID)`)
- **Naamgeving**: snake_case in database, camelCase in Java
- **Multi-tenancy**: Entiteiten met `tenant_organization` kolom worden gefilterd op organisatie via `TenantContext`. Sinds V21 is `tenant_organization` overal een foreign key naar `organization`: voor bedrijfsgegevens met `ON DELETE RESTRICT`, voor de gegevens van de organisatie zelf (`person`, `account`, `organization_theme`, `organization_settings`, V22) met `ON DELETE CASCADE`; overal met een index
- **Audit fields**: `created_at`, `created_by`, `modified_at`, `modified_by` — automatisch gezet via `@PrePersist`/`@PreUpdate`
- **Enums**: Opgeslagen als `STRING` (`@Enumerated(EnumType.STRING)`), JSON-serialisatie in lowercase via `@JsonValue`/`@JsonCreator` (parsing via `EnumValues.parse`, hoofdletterongevoelig, foutmelding met toegestane waarden). In het template-model (documenten/e-mail) is een enum de hoofdletter-naam
- **Relaties**: Altijd `FetchType.LAZY`
- **Composite keys**: Aparte `@IdClass` klassen die `Serializable` implementeren met `equals()`/`hashCode()`

---

## Auth Module

### organization

Tenant/organisatie. Dit IS de tenant — heeft zelf geen `tenant_organization`.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| organization_id | UUID | PK, auto-generated | |
| name | VARCHAR | NOT NULL | Naam organisatie |
| mollie_key | VARCHAR | | Mollie API key per organisatie. **Wordt nog niet gebruikt** voor API-aanroepen (zie [open-items.md](open-items.md)) |
| email_from | VARCHAR(255) | | Afzenderadres (`From`) voor e-mails van deze organisatie (V6) |
| platform | BOOLEAN | NOT NULL, default false; uniek waar true (V24) | De ene platformorganisatie "RDS Platform" met de beheerders; niet te verwijderen (trigger) |
| roles_reviewed_at | TIMESTAMP | (V24) | Wanneer de organisatie nieuwe rechten voor het laatst als gezien markeerde (rollenscherm) |
| created_at | TIMESTAMP | NOT NULL, immutable | |
| created_by | UUID | immutable | |
| modified_at | TIMESTAMP | | |
| modified_by | UUID | | |

**Backend bestanden:**
- Entity: `auth/entity/Organization.java`
- DTO: `auth/dto/OrganizationDto.java`
- Mapper: `auth/mapper/OrganizationMapper.java`
- Service: `auth/service/OrganizationService.java`
- ServiceImpl: `auth/service/impl/OrganizationServiceImpl.java`
- Repository: `auth/repository/OrganizationRepository.java`
- Controller: `auth/controller/OrganizationController.java`

**Frontend bestanden:**
- Model: `frontend-employee/src/app/shared/models/organization.model.ts`
- Service: `frontend-employee/src/app/features/admin/organization.service.ts`
- Components: `frontend-employee/src/app/features/admin/organization-list.component.ts`, `organization-detail.component.ts`, `organization-onboarding.component.ts` (wizard: organisatie → persoon → account → rol)

---

### organization_theme

Huisstijl per organisatie (één rij per organisatie). De UI gebruikt de kleuren als CSS-variabelen (`--theme-primary`, `--theme-accent`, `--theme-card-title`).

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| organization_theme_id | UUID | PK | |
| tenant_organization | UUID | FK → organization ON DELETE CASCADE, NOT NULL, **UNIQUE** | Organisatie (heette `organization_id` tot V22) |
| primary_color | VARCHAR(7) | NOT NULL | bv. `#1976d2` |
| accent_color | VARCHAR(7) | NOT NULL | |
| logo_url | VARCHAR(500) | | |
| card_title_color | VARCHAR(7) | | |
| created_at / created_by / modified_at / modified_by | | | audit |

**Bestanden:** `auth/entity/OrganizationTheme.java`, `auth/controller/OrganizationThemeController.java` (`GET /api/organization-themes/my-theme` voor de eigen organisatie); frontend `features/admin/organization-theme.component.ts`, `theme.service.ts`.

---

### organization_settings *(V18)*

Instellingen per organisatie (één rij per organisatie), nodig om het systeem zelf iets te laten doen. Geen rij = alle keuzes leeg.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| organization_settings_id | UUID | PK | |
| tenant_organization | UUID | FK → organization ON DELETE CASCADE, NOT NULL, **UNIQUE** | Organisatie (heette `organization_id` tot V22) |
| quote_document_template_id | UUID | FK → document_template ON DELETE SET NULL | Word-template van de offerte |
| quote_email_template_id | UUID | FK → email_template ON DELETE SET NULL | e-mail die de offerte begeleidt |
| deposit_percentage | INTEGER | NOT NULL, default 30, CHECK 1–100 (V19) | voorschot als percentage van het totaal |
| deposit_weeks_before_departure | INTEGER | NOT NULL, default 12 (V19) | voorschot vervalt zoveel weken voor vertrek |
| balance_weeks_before_departure | INTEGER | NOT NULL, default 6, CHECK ≥ 0 en < deposit_weeks (V19) | restant vervalt zoveel weken voor vertrek |
| payment_email_template_id | UUID | FK → email_template ON DELETE SET NULL (V19) | betaalmail aan de hoofdboeker; leeg = geen mail |
| dietary_change_days_before_departure | INTEGER | NOT NULL, default 14, CHECK 0–365 (V29) | de boeker kan dieetwensen wijzigen t/m vertrek − (dit + 1) dagen |
| pay_via_rds | BOOLEAN | NOT NULL, default TRUE (V4 inkoop) | **betalen via RDS**: RDS maakt de betaalrun en het betaalbestand; uit = de boekhouder betaalt zelf |
| created_at / created_by / modified_at / modified_by | | | audit |

**Bestanden:** `settings/entity/OrganizationSettings.java`, `OrganizationSettingsService(+Impl)`, `OrganizationSettingsController` (`GET`/`PUT /api/organization-settings/mine`); frontend `features/organization-settings/*`. Gebruikt door `quote/service/QuoteService` (offerte versturen).

---

### person

Persoon, gekoppeld aan een organisatie.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| person_id | UUID | PK, auto-generated | |
| firstname | VARCHAR | | Voornaam |
| prefix | VARCHAR | | Tussenvoegsel |
| lastname | VARCHAR | | Achternaam |
| tenant_organization | UUID | FK → organization ON DELETE CASCADE, NOT NULL, index; UNIQUE (person_id, tenant_organization) | Organisatie (heette `organization_id` tot V22) |
| created_at | TIMESTAMP | NOT NULL, immutable | |
| created_by | UUID | immutable | |
| modified_at | TIMESTAMP | | |
| modified_by | UUID | | |

**Relaties:** ManyToOne → Organization

**Backend bestanden:**
- Entity: `auth/entity/Person.java`
- DTO: `auth/dto/PersonDto.java`
- Mapper: `auth/mapper/PersonMapper.java`
- Service: `auth/service/PersonService.java`
- ServiceImpl: `auth/service/impl/PersonServiceImpl.java`
- Repository: `auth/repository/PersonRepository.java`
- Controller: `auth/controller/PersonController.java`

**Frontend bestanden:**
- Model: `frontend-employee/src/app/shared/models/person.model.ts`
- Service: `frontend-employee/src/app/features/admin/person.service.ts`
- Component: `frontend-employee/src/app/features/admin/person-list.component.ts` *(placeholder)*

---

### account

Gebruikersaccount met login-gegevens en optionele TOTP 2FA.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| account_id | UUID | PK, auto-generated | |
| user_name | VARCHAR | NOT NULL | Gebruikersnaam |
| password_hash | VARCHAR | NOT NULL | BCrypt hash |
| person_id | UUID | FK → person, NOT NULL | Gekoppelde persoon |
| authz_version | INTEGER | NOT NULL, default 0 (V26) | Rechtenversie; triggers verhogen hem bij elke wijziging in de rechten of toegang van het account (claim `av` in het token) |
| tenant_organization | UUID | FK → organization ON DELETE CASCADE, NOT NULL, index; FK (person_id, tenant_organization) → person ON UPDATE/DELETE CASCADE (V22) | Altijd gelijk aan de organisatie van de persoon |
| locked | BOOLEAN | NOT NULL | Account vergrendeld |
| must_change_password | BOOLEAN | NOT NULL | Wachtwoord wijzigen verplicht |
| totp_secret | VARCHAR | | TOTP geheim (base32) |
| totp_enabled | BOOLEAN | NOT NULL | 2FA ingeschakeld |
| totp_verified | BOOLEAN | NOT NULL | 2FA setup bevestigd |
| recovery_codes | TEXT | | Herstelcodes (comma-separated) |
| expires_at | TIMESTAMP | | Verloopt op |
| created_at | TIMESTAMP | NOT NULL, immutable | |
| created_by | UUID | immutable | |
| modified_at | TIMESTAMP | | |
| modified_by | UUID | | |

**Relaties:** ManyToOne → Person

**Bijzonderheden:** `password` is een `@Transient` veld dat automatisch gehashed wordt via BCryptPasswordEncoder in `@PrePersist`/`@PreUpdate`. TOTP-velden (`totp_enabled`, `totp_verified`) worden default op `false` gezet in `@PrePersist`.

**Backend bestanden:**
- Entity: `auth/entity/Account.java`
- DTO: `auth/dto/AccountDto.java`
- Mapper: `auth/mapper/AccountMapper.java`
- Service: `auth/service/AccountService.java`, `auth/service/TotpService.java`
- ServiceImpl: `auth/service/impl/AccountServiceImpl.java`, `auth/service/impl/TotpServiceImpl.java`
- Repository: `auth/repository/AccountRepository.java`
- Controller: `auth/controller/AccountController.java`

**Frontend bestanden:**
- Model: `frontend-employee/src/app/shared/models/account.model.ts`
- Service: `frontend-employee/src/app/features/admin/account.service.ts`
- Components:
  - `frontend-employee/src/app/features/admin/account-list.component.ts`
  - `frontend-employee/src/app/features/profile/totp-settings.component.ts`
  - `frontend-employee/src/app/features/profile/totp-setup-dialog.component.ts`
  - `frontend-employee/src/app/features/profile/totp-disable-dialog.component.ts`

---

### role

Rol voor RBAC, per organisatie (V24). Systeemrollen (`system_key`) zijn vergrendelde kopieën van `system_role_template`; eigen rollen maakt de organisatie zelf.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| role_id | UUID | PK, auto-generated | |
| description | VARCHAR | NOT NULL; uniek per organisatie (hoofdletterongevoelig) | Rolnaam |
| tenant_organization | UUID | FK → organization ON DELETE CASCADE, NOT NULL, index; UNIQUE (role_id, tenant_organization) | Organisatie (V24) |
| system_key | VARCHAR(20) | ADMIN/MANAGER/EMPLOYEE of leeg; uniek per organisatie | Systeemrol; ADMIN alleen in het platform (trigger) |
| created_at / created_by / modified_at / modified_by | | created_at NOT NULL (V22) | audit |

**Backend bestanden:**
- Entity: `auth/entity/Role.java`
- DTO: `auth/dto/RoleDto.java`
- Mapper: `auth/mapper/RoleMapper.java`
- Service: `auth/service/RoleService.java`
- ServiceImpl: `auth/service/impl/RoleServiceImpl.java`
- Repository: `auth/repository/RoleRepository.java`
- Controller: `auth/controller/RoleController.java`

**Frontend bestanden:**
- Component: `frontend-employee/src/app/features/admin/role-list.component.ts` *(placeholder)*

---

### authority

Autorisatie/permissie voor RBAC. Ligt vast: alleen via Flyway, de API is alleen-lezen (V24).

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| authority_id | UUID | PK, auto-generated | |
| description | VARCHAR | NOT NULL | Permissie-naam |
| domain | VARCHAR(50) | NOT NULL (V24) | Onderwerp voor de rechtenmatrix (BOOKING, PAYMENT, …) |
| tenant_assignable | BOOLEAN | NOT NULL (V24) | Mag een klantorganisatie dit uitdelen? |
| introduced_at | DATE | NOT NULL (V24) | Sinds wanneer de authority bestaat ("nieuwe rechten") |

**Gerelateerd (V24):** `authority_requires` (authority_id, required_authority_id: welke rechten een recht nodig heeft) en `system_role_template` (system_key, authority_id: de inhoud van ADMIN, MANAGER en EMPLOYEE). De functie `sync_system_roles()` maakt de `role_authority` van alle systeemrollen gelijk aan het sjabloon.

**Backend bestanden:**
- Entity: `auth/entity/Authority.java`
- DTO: `auth/dto/AuthorityDto.java` (met `requires`)
- Service: `auth/service/AuthorityService.java`
- ServiceImpl: `auth/service/impl/AuthorityServiceImpl.java`
- Repository: `auth/repository/AuthorityRepository.java`
- Controller: `auth/controller/AuthorityController.java`

**Frontend bestanden:** *Geen*

---

### authorization_log

Rechtenlogboek (V24): wie gaf of nam wanneer welke rol of welk recht. Alleen toevoegen: een trigger weigert wijzigen en verwijderen (behalve samen met de hele organisatie).

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| authorization_log_id | UUID | PK | |
| tenant_organization | UUID | FK → organization ON DELETE CASCADE, NOT NULL, index | |
| action | VARCHAR(30) | NOT NULL, CHECK | ROLE_CREATED, ROLE_RENAMED, ROLE_DELETED, AUTHORITY_ADDED, AUTHORITY_REMOVED, ROLE_ASSIGNED, ROLE_REVOKED |
| role_id / role_name | UUID / VARCHAR | | De rol; de naam wordt bewaard |
| authority | VARCHAR | | Bij AUTHORITY_* |
| account_id / account_user_name | UUID / VARCHAR | | Bij ROLE_ASSIGNED/ROLE_REVOKED |
| details | TEXT | | Bijv. oude → nieuwe naam, "vereist voor …" |
| created_at / created_by | | created_at NOT NULL | |

**Backend bestanden:** `auth/entity/AuthorizationLog.java`, `AuthorizationLogService`, `AuthorizationLogController` (`GET /api/authorization-log`).

---

### account_role *(koppeltabel)*

Koppeling Account ↔ Role (many-to-many).

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| account_id | UUID | PK (composite), FK → account, NOT NULL | |
| role_id | UUID | PK (composite), FK → role, NOT NULL | |
| tenant_organization | UUID | FK → organization ON DELETE CASCADE, NOT NULL; FK (account_id, tenant_organization) → account en FK (role_id, tenant_organization) → role (V24) | Account en rol horen bij dezelfde organisatie |
| created_at | TIMESTAMP | NOT NULL, immutable | |
| created_by | UUID | immutable | |
| modified_at | TIMESTAMP | | |
| modified_by | UUID | | |

**Backend bestanden:**
- Entity: `auth/entity/AccountRole.java`
- IdClass: `auth/entity/AccountRoleId.java`
- DTO: `auth/dto/AccountRoleDto.java`
- Service: `auth/service/AccountRoleService.java`
- Repository: `auth/repository/AccountRoleRepository.java`
- Controller: `auth/controller/AccountRoleController.java`

**Frontend bestanden:** *Geen*

---

### role_authority *(koppeltabel)*

Koppeling Role ↔ Authority (many-to-many).

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| role_id | UUID | PK (composite), FK → role, NOT NULL | |
| authority_id | UUID | PK (composite), FK → authority, NOT NULL | |
| created_at / created_by | | created_at NOT NULL (V22) | wie de koppeling wanneer maakte; een koppeling wijzigt nooit |

**Backend bestanden:**
- Entity: `auth/entity/RoleAuthority.java`
- IdClass: `auth/entity/RoleAuthorityId.java`
- DTO: `auth/dto/RoleAuthorityDto.java`
- Service: `auth/service/RoleAuthorityService.java`
- Repository: `auth/repository/RoleAuthorityRepository.java`
- Controller: `auth/controller/RoleAuthorityController.java`

**Frontend bestanden:** *Geen*

---

## Booking Module

### booking

Hoofdentiteit voor boekingen. Multi-tenant.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| booking_id | UUID | PK, auto-generated | |
| booker_id | UUID | FK → booker | Gekoppelde booker |
| booking_number | VARCHAR | NOT NULL | Boekingnummer |
| booking_status | VARCHAR | NOT NULL, CHECK `booking_status_check` (V9), enum BookingStatus | Status |
| quote_confirmed | BOOLEAN | NOT NULL, default FALSE (V17) | de hoofdboeker heeft de offerte bevestigd |
| quote_confirmed_at | TIMESTAMP | CHECK `booking_quote_confirmed_check`: gevuld precies als `quote_confirmed` (V17) | moment van bevestigen, gezet door de server |
| tenant_organization | UUID | NOT NULL, immutable | Tenant |
| created_at | TIMESTAMP | NOT NULL, immutable | |
| created_by | UUID | immutable | |
| modified_at | TIMESTAMP | | |
| modified_by | UUID | | |

**Berekende velden (niet in database, `@Transient`):**
- `fromDate` (LocalDate) — kleinste `fromDate` van alle gekoppelde BookingLines
- `untilDate` (LocalDate) — grootste `untilDate` van alle gekoppelde BookingLines
- `totalSum` (BigDecimal) — som van alle `BookingLine.price` + alle `BookingActivity.totalPrice`

**Relaties:**
- OneToOne → Booker (optional)
- OneToMany ← Traveler (mappedBy="booking")
- OneToMany ← BookingLine (mappedBy="booking")
- OneToMany ← BookingActivity (mappedBy="booking")

**Enum BookingStatus:** `AANVRAAG`, `OFFERTE`, `BOEKING`, `VOORSCHOT`, `BETAALD`, `OPREIS`, `WEERTHUIS`, `AFGEROND`. De database dwingt dezelfde lijst af met een CHECK-constraint (V9); een status toevoegen of hernoemen vraagt dus een migratie (zie de uitleg bovenin `V9__status_check_constraints.sql`) en `StatusConstraintsTest` faalt als enum en constraint uit elkaar lopen.

**Backend bestanden:**
- Entity: `booking/entity/Booking.java`
- DTO: `booking/dto/BookingDto.java`
- Mapper: `booking/mapper/BookingMapper.java`
- Service: `booking/service/BookingService.java`
- ServiceImpl: `booking/service/impl/BookingServiceImpl.java`
- Repository: `booking/repository/BookingRepository.java`
- Controller: `booking/controller/BookingController.java`

**Frontend bestanden:**
- Model: `frontend-employee/src/app/shared/models/booking.model.ts`
- Service: `frontend-employee/src/app/features/bookings/booking.service.ts`
- Components:
  - `frontend-employee/src/app/features/bookings/booking-list.component.ts` (lijst met filters)
  - `frontend-employee/src/app/features/bookings/booking-detail.component.ts` (detail/bewerken)
  - `frontend-employee/src/app/features/dashboard/dashboard.component.ts` (dashboard)

---

### booker

Boeker/opdrachtgever. Multi-tenant.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| booker_id | UUID | PK, auto-generated | |
| firstname | VARCHAR | | Voornaam |
| prefix | VARCHAR | | Tussenvoegsel |
| lastname | VARCHAR | | Achternaam |
| callsign | VARCHAR | | Roepnaam |
| telephone | VARCHAR | | Telefoon |
| emailaddress | VARCHAR | | E-mailadres |
| gender | VARCHAR | enum Gender | Geslacht |
| birthdate | DATE | | Geboortedatum |
| initials | VARCHAR | | Initialen |
| status | VARCHAR | NOT NULL, CHECK `booker_status_check` (V9) | enum `BookerStatus` (V4) |
| tenant_organization | UUID | NOT NULL, immutable | Tenant |
| created_at | TIMESTAMP | NOT NULL, immutable | |
| created_by | UUID | immutable | |
| modified_at | TIMESTAMP | | |
| modified_by | UUID | | |

**Enum Gender:** `MAN`, `VROUW`, `ANDERS`

**Enum BookerStatus:** `PROSPECT` (potentiële klant, nog geen boeking), `ACTIVE` (reguliere boeker), `NIETACTIEF` (alle boekingen afgerond). De status wordt **afgeleid** uit de boekingen (`BookerStatusUpdater`, V17): geen boeking `PROSPECT`, een niet-afgeronde boeking `ACTIVE`, alles afgerond `NIETACTIEF`; de API negeert een meegestuurde status. Een prospect is dus **geen aparte tabel** maar een Booker met status `PROSPECT`; bestaande bookers zijn bij V4 `ACTIVE` geworden. `GET /api/bookers?status=prospect` filtert.

**Backend bestanden:**
- Entity: `booking/entity/Booker.java`
- DTO: `booking/dto/BookerDto.java`
- Mapper: `booking/mapper/BookerMapper.java`
- Service: `booking/service/BookerService.java`
- ServiceImpl: `booking/service/impl/BookerServiceImpl.java`
- Repository: `booking/repository/BookerRepository.java`
- Controller: `booking/controller/BookerController.java`

**Frontend bestanden:**
- Model: `frontend-employee/src/app/shared/models/booker.model.ts`
- Service: `frontend-employee/src/app/features/bookers/booker.service.ts`
- Components:
  - `frontend-employee/src/app/features/bookers/booker-list.component.ts` (lijst)
  - `frontend-employee/src/app/features/bookings/booking-detail.component.ts` (booker-info in boeking)
  - `frontend-booker/src/app/features/dashboard/dashboard.component.ts` (booker portal)

---

### traveler

Reiziger, gekoppeld aan een boeking. Multi-tenant.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| traveler_id | UUID | PK, auto-generated | |
| booking_id | UUID | FK → booking, NOT NULL | Boeking |
| firstname | VARCHAR | | Voornaam |
| prefix | VARCHAR | | Tussenvoegsel |
| lastname | VARCHAR | | Achternaam |
| gender | VARCHAR | enum Gender | Geslacht |
| birthdate | DATE | | Geboortedatum |
| initials | VARCHAR | | Initialen |
| dietary_notes | VARCHAR(500) | (V29) | Vrije toelichting bij de dieetwensen |
| dietary_modified_at | TIMESTAMP | (V29); samen met `dietary_modified_by` gevuld of leeg | Wanneer de dieetwensen het laatst wijzigden |
| dietary_modified_by | VARCHAR(20) | CHECK `EMPLOYEE`/`BOOKER` (V29) | Door wie (medewerker of boeker via het portaal) |
| tenant_organization | UUID | NOT NULL, immutable | Tenant |
| created_at | TIMESTAMP | NOT NULL, immutable | |
| created_by | UUID | immutable | |
| modified_at | TIMESTAMP | | |
| modified_by | UUID | | |

**Relaties:** ManyToOne → Booking; de keuzes staan in `traveler_dietary_requirement`.

**Dieetwensen (V29)** — tabel `traveler_dietary_requirement`: één rij per reiziger per keuze.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| traveler_id | UUID | PK (samen met requirement), FK → traveler ON DELETE CASCADE | Reiziger |
| requirement | VARCHAR(30) | PK, CHECK vaste lijst | `VEGETARISCH`, `VEGANISTISCH`, `PESCOTARISCH`, `HALAL`, `KOOSJER` (dieet); `GLUTEN`, `LACTOSE`, `NOTEN`, `PINDA`, `SCHAALDIEREN`, `WEEKDIEREN`, `VIS`, `EI`, `SOJA`, `SELDERIJ`, `MOSTERD`, `SESAM`, `SULFIET`, `LUPINE` (allergie/intolerantie) |

Geen eigen `tenant_organization`: de rijen horen bij de reiziger. Java: `@ElementCollection Set<DietaryRequirement>` op `Traveler`. De nachtelijke job `DietaryRetentionJob` wist keuzes, toelichting en `dietary_modified_*` 30 dagen na het einde van de reis (laatste `booking_line.until_date`).

**Backend bestanden:**
- Entity: `booking/entity/Traveler.java`
- DTO: `booking/dto/TravelerDto.java`
- Mapper: `booking/mapper/TravelerMapper.java`
- Service: `booking/service/TravelerService.java`
- ServiceImpl: `booking/service/impl/TravelerServiceImpl.java`
- Repository: `booking/repository/TravelerRepository.java`
- Controller: `booking/controller/TravelerController.java`

**Frontend bestanden:**
- Model: `frontend-employee/src/app/shared/models/traveler.model.ts`
- Service: `frontend-employee/src/app/features/travelers/traveler.service.ts`
- Components:
  - `frontend-employee/src/app/features/travelers/traveler-list.component.ts` *(placeholder)*
  - `frontend-employee/src/app/features/bookings/booking-detail.component.ts` (reizigers-tabel)

---

### accommodation

Accommodatie. Multi-tenant.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| accommodation_id | UUID | PK, auto-generated | |
| key | VARCHAR | verplicht als `listed` (CHECK `accommodation_listed_key_check`, V30) | Code |
| name | VARCHAR | NOT NULL | Naam |
| listed | BOOLEAN | NOT NULL, default TRUE (V30) | Staat in de accommodatielijst; `false` = *losse* accommodatie, alleen aangemaakt vanuit een boekingsregel |
| tenant_organization | UUID | NOT NULL, immutable | Tenant |
| created_at | TIMESTAMP | NOT NULL, immutable | |
| created_by | UUID | immutable | |
| modified_at | TIMESTAMP | | |
| modified_by | UUID | | |

**Backend bestanden:**
- Entity: `booking/entity/Accommodation.java`
- DTO: `booking/dto/AccommodationDto.java`
- Mapper: `booking/mapper/AccommodationMapper.java`
- Service: `booking/service/AccommodationService.java`
- ServiceImpl: `booking/service/impl/AccommodationServiceImpl.java`
- Repository: `booking/repository/AccommodationRepository.java`
- Controller: `booking/controller/AccommodationController.java`

**Frontend bestanden:**
- Model: `frontend-employee/src/app/shared/models/accommodation.model.ts`
- Service: `frontend-employee/src/app/features/accommodations/accommodation.service.ts`
- Components:
  - `frontend-employee/src/app/features/accommodations/accommodation-list.component.ts` (kaartweergave)
  - `frontend-employee/src/app/features/accommodations/accommodation-detail.component.ts` (detail)

---

### supplier

Leverancier. Multi-tenant.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| supplier_id | UUID | PK, auto-generated | |
| key | VARCHAR | (V3: nullable) | Code; verplicht zodra `listed` (CHECK `supplier_listed_key_check`) |
| name | VARCHAR | NOT NULL | Naam |
| telephone | VARCHAR(50) | (V30) | Telefoonnummer |
| iban, bic, account_holder_name | VARCHAR(34), VARCHAR(11), VARCHAR(140) | (V4) | Bankgegevens; alleen te wijzigen via een goedgekeurde `supplier_bank_change` |
| bank_effective_from | TIMESTAMP | (V4) | vanaf wanneer het IBAN in een betaalrun mag (bij één goedkeurder: goedkeuring + 24 uur) |
| non_euro | BOOLEAN | NOT NULL, default FALSE (V4) | betaalt niet in euro's: buiten de betaalrun |
| listed | BOOLEAN | NOT NULL, default TRUE (V3) | In de leverancierslijst. FALSE = **losse leverancier**, aangemaakt vanuit een inkooppost; staat niet in `GET /api/suppliers`. Opnemen in de lijst: `PUT /api/suppliers/{id}/listed` met een code (`SUPPLIER_CREATE`) |
| tenant_organization | UUID | NOT NULL, immutable | Tenant |
| created_at | TIMESTAMP | NOT NULL, immutable | |
| created_by | UUID | immutable | |
| modified_at | TIMESTAMP | | |
| modified_by | UUID | | |

**Backend bestanden:**
- Entity: `booking/entity/Supplier.java`
- DTO: `booking/dto/SupplierDto.java`
- Mapper: `booking/mapper/SupplierMapper.java`
- Service: `booking/service/SupplierService.java`
- ServiceImpl: `booking/service/impl/SupplierServiceImpl.java`
- Repository: `booking/repository/SupplierRepository.java`
- Controller: `booking/controller/SupplierController.java`

**Frontend bestanden:**
- Model: `frontend-employee/src/app/shared/models/supplier.model.ts`
- Service: `frontend-employee/src/app/features/suppliers/supplier.service.ts`
- Components:
  - `frontend-employee/src/app/features/suppliers/supplier-list.component.ts`
  - `frontend-employee/src/app/features/suppliers/supplier-detail.component.ts` (gegevens, losse leverancier opnemen in de lijst, adressen, accommodaties, betaalschema)
  - `frontend-employee/src/app/features/accommodations/accommodation-list.component.ts` (leveranciernaam bij accommodatie)
  - `frontend-employee/src/app/features/accommodations/accommodation-detail.component.ts` (leverancier-details)

---

### activity

Activiteit (tour, excursie, ticket, transfer). Multi-tenant. Referentie-entity die door MANAGERs beheerd wordt.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| activity_id | UUID | PK, auto-generated | |
| name | VARCHAR | NOT NULL | Naam |
| description | VARCHAR | | Omschrijving |
| activity_type | VARCHAR | NOT NULL, enum ActivityType | Type activiteit |
| listed | BOOLEAN | NOT NULL, default TRUE (V30) | Staat in de activiteitenlijst; `false` = *losse* activiteit, alleen aangemaakt vanuit een boekingsactiviteit |
| tenant_organization | UUID | NOT NULL, immutable | Tenant |
| created_at | TIMESTAMP | NOT NULL, immutable | |
| created_by | UUID | immutable | |
| modified_at | TIMESTAMP | | |
| modified_by | UUID | | |

**Enum ActivityType:** `TOUR`, `EXCURSIE`, `TICKET`, `TRANSFER`

**Backend bestanden:**
- Entity: `booking/entity/Activity.java`
- Enum: `booking/entity/ActivityType.java`
- DTO: `booking/dto/ActivityDto.java`
- Mapper: `booking/mapper/ActivityMapper.java`
- Service: `booking/service/ActivityService.java`
- ServiceImpl: `booking/service/impl/ActivityServiceImpl.java`
- Repository: `booking/repository/ActivityRepository.java`
- Controller: `booking/controller/ActivityController.java`

**Frontend bestanden:**
- Model: `frontend-employee/src/app/shared/models/activity.model.ts`
- Service: `frontend-employee/src/app/features/activities/activity.service.ts`
- Components:
  - `frontend-employee/src/app/features/activities/activity-list.component.ts` (lijst)
  - `frontend-employee/src/app/features/activities/activity-detail.component.ts` (detail/bewerken)

---

### address

Adres met adresrol. Multi-tenant.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| address_id | UUID | PK, auto-generated | |
| street | VARCHAR | | Straat |
| housenumber | INTEGER | | Huisnummer |
| housenumber_addition | VARCHAR | | Toevoeging |
| postalcode | VARCHAR | | Postcode |
| city | VARCHAR | | Plaats |
| country | VARCHAR | | Land |
| addressrole | VARCHAR | NOT NULL, enum AddressRole | Adresrol |
| tenant_organization | UUID | NOT NULL, immutable | Tenant |
| created_at | TIMESTAMP | NOT NULL, immutable | |
| created_by | UUID | immutable | |
| modified_at | TIMESTAMP | | |
| modified_by | UUID | | |

**Enum AddressRole:** `WOON`, `FACTUUR`, `ACCOMMODATIE`, `LEVERANCIER`

**Backend bestanden:**
- Entity: `booking/entity/Address.java`
- DTO: `booking/dto/AddressDto.java`
- Mapper: `booking/mapper/AddressMapper.java`
- Service: `booking/service/AddressService.java`
- ServiceImpl: `booking/service/impl/AddressServiceImpl.java`
- Repository: `booking/repository/AddressRepository.java`
- Controller: `booking/controller/AddressController.java`

**Frontend bestanden:**
- Model: `frontend-employee/src/app/shared/models/address.model.ts`
- Service: `frontend-employee/src/app/features/accommodations/address.service.ts`
- Components:
  - `frontend-employee/src/app/features/accommodations/accommodation-list.component.ts`
  - `frontend-employee/src/app/features/accommodations/accommodation-detail.component.ts`

---

### document

Document (binair), gekoppeld aan een boeking. Multi-tenant.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| document_id | UUID | PK, auto-generated | |
| visible_in_portal | BOOLEAN | NOT NULL, default FALSE | Of de boeker het document in het boekerportaal ziet (V15). Het enige veld dat na het aanmaken nog wijzigt (`PUT /api/documents/{id}`); bestaande documenten zijn bij V15 op TRUE gezet zodat er niets verdwijnt |
| booking_id | UUID | FK → booking, NOT NULL | Boeking |
| displayname | VARCHAR | NOT NULL | Weergavenaam |
| document | BYTEA | @Lob | Binaire inhoud |
| tenant_organization | UUID | NOT NULL, immutable | Tenant |
| created_at | TIMESTAMP | NOT NULL, immutable | |
| created_by | UUID | immutable | |
| modified_at | TIMESTAMP | | |
| modified_by | UUID | | |

**Relaties:** ManyToOne → Booking

**Backend bestanden:**
- Entity: `booking/entity/Document.java`
- DTO: `booking/dto/DocumentDto.java`
- Mapper: `booking/mapper/DocumentMapper.java`
- Service: `booking/service/DocumentService.java`
- ServiceImpl: `booking/service/impl/DocumentServiceImpl.java`
- Repository: `booking/repository/DocumentRepository.java`
- Controller: `booking/controller/DocumentController.java`

**Frontend bestanden:**
- Model: `frontend-employee/src/app/shared/models/document.model.ts`
- Service: `frontend-employee/src/app/features/documents/document.service.ts`
- Components:
  - `frontend-employee/src/app/features/documents/document-upload-dialog.component.ts`
  - `frontend-employee/src/app/features/bookings/booking-detail.component.ts` (tijdlijn Berichten en documenten via `booking-messages-card.component.ts`; het menu-item Documenten met een eigen lijst bestaat niet meer)
- Booker portal: `frontend-booker/src/app/features/documents/documents.component.ts`

---

### document_template

Documenttemplate (DOCX) voor het genereren van documenten met XDocReport. Multi-tenant.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| document_template_id | UUID | PK, auto-generated | |
| name | VARCHAR | NOT NULL | Naam |
| description | VARCHAR | | Omschrijving |
| template_data | BYTEA | @Lob | DOCX template (binair) |
| source_html | TEXT | nullable | Alleen bij een template uit de editor: de HTML waaruit `template_data` bij het opslaan is gebouwd (zie [templates.md](templates.md)); `NULL` bij een geüploade .docx. Migratie `V8__document_template_source_html.sql` |
| tenant_organization | UUID | NOT NULL, immutable | Tenant |
| created_at | TIMESTAMP | NOT NULL, immutable | |
| created_by | UUID | immutable | |
| modified_at | TIMESTAMP | | |
| modified_by | UUID | | |

**Backend bestanden:**
- Entity: `booking/entity/DocumentTemplate.java`
- DTO: `booking/dto/DocumentTemplateDto.java`
- Mapper: `booking/mapper/DocumentTemplateMapper.java`
- Service: `booking/service/DocumentTemplateService.java`
- ServiceImpl: `booking/service/impl/DocumentTemplateServiceImpl.java`
- Repository: `booking/repository/DocumentTemplateRepository.java`
- Controller: `booking/controller/DocumentTemplateController.java`

**Frontend bestanden:**
- Model: `frontend-employee/src/app/shared/models/document-template.model.ts`
- Components:
  - `frontend-employee/src/app/features/document-templates/document-template-list.component.ts`
  - `frontend-employee/src/app/features/document-templates/document-template-dialog.component.ts`

---

### booking_line

Boekingsregel: koppeling Booking ↔ Accommodation ↔ Supplier met eigen UUID PK en extra velden. Multi-tenant.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| booking_line_id | UUID | PK, auto-generated | |
| booking_id | UUID | FK → booking, NOT NULL | Boeking |
| accommodation_id | UUID | FK → accommodation, NOT NULL | Accommodatie |
| supplier_id | UUID | FK → supplier, optioneel (V30) | Leverancier |
| from_date | DATE | | Startdatum |
| until_date | DATE | | Einddatum |
| price | DECIMAL | | Prijs |
| tenant_organization | UUID | NOT NULL, immutable | Tenant |
| created_at | TIMESTAMP | NOT NULL, immutable | |
| created_by | UUID | immutable | |
| modified_at | TIMESTAMP | | |
| modified_by | UUID | | |

**Relaties:** ManyToOne → Booking, ManyToOne → Accommodation, ManyToOne → Supplier (optioneel)

**Backend bestanden:**
- Entity: `booking/entity/BookingLine.java`
- DTO: `booking/dto/BookingLineDto.java`
- Mapper: `booking/mapper/BookingLineMapper.java`
- Service: `booking/service/BookingLineService.java`
- ServiceImpl: `booking/service/impl/BookingLineServiceImpl.java`
- Repository: `booking/repository/BookingLineRepository.java`
- Controller: `booking/controller/BookingLineController.java`

**Frontend bestanden:**
- Model: `frontend-employee/src/app/shared/models/booking-line.model.ts`
- Service: `frontend-employee/src/app/features/bookings/booking-line.service.ts`
- Components:
  - `frontend-employee/src/app/features/bookings/booking-detail.component.ts` (boekingsregels)
  - `frontend-employee/src/app/features/bookings/booking-line-dialog.component.ts` (add/edit dialog)

---

### booking_activity

Boekingsactiviteit: koppeling Booking ↔ Activity met eigen UUID PK en extra velden (n:m, dezelfde activiteit kan meerdere keren in een booking). Multi-tenant.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| booking_activity_id | UUID | PK, auto-generated | |
| booking_id | UUID | FK → booking, NOT NULL | Boeking |
| activity_id | UUID | FK → activity, NOT NULL | Activiteit |
| activity_date | DATE | | Dag waarop de activiteit plaatsvindt (API: verplicht) |
| from_time | TIME | | Van-tijd, 24-uurs (API: verplicht) |
| until_time | TIME | | Tot-tijd, 24-uurs (API: verplicht) |
| meeting_point | VARCHAR | | Trefpunt |
| total_price | DECIMAL | | Totaalprijs |
| tenant_organization | UUID | NOT NULL, immutable | Tenant |
| created_at | TIMESTAMP | NOT NULL, immutable | |
| created_by | UUID | immutable | |
| modified_at | TIMESTAMP | | |
| modified_by | UUID | | |

**Relaties:** ManyToOne → Booking, ManyToOne → Activity

**Bijzonderheden:** `totalPrice` telt mee in de berekende `Booking.totalSum`. Een activiteit vindt altijd op één dag plaats; er is geen einddatum. Is `until_time` < `from_time`, dan eindigt de activiteit de volgende dag (nachtelijk). De entity biedt daarvoor `getStartDateTime()`/`getEndDateTime()`; de boekerportal (`fromDate`/`untilDate` als datum-tijd) en de document-/e-mailtemplates (`bookingActivities[].fromDate`/`untilDate`) krijgen die afgeleide waarden, dus hun contract blijft gelijk. Index `idx_booking_activity_booking_date (booking_id, activity_date, from_time)`. V13 vult de nieuwe kolommen uit de oude `from_date`/`until_date` (timestamps, daarna verwijderd); een einddatum meer dan één dag na de start gaat daarbij verloren.

**Backend bestanden:**
- Entity: `booking/entity/BookingActivity.java`
- DTO: `booking/dto/BookingActivityDto.java`
- Mapper: `booking/mapper/BookingActivityMapper.java`
- Service: `booking/service/BookingActivityService.java`
- ServiceImpl: `booking/service/impl/BookingActivityServiceImpl.java`
- Repository: `booking/repository/BookingActivityRepository.java`
- Controller: `booking/controller/BookingActivityController.java`

**Frontend bestanden:**
- Model: `frontend-employee/src/app/shared/models/booking-activity.model.ts`
- Service: `frontend-employee/src/app/features/bookings/booking-activity.service.ts`
- Components:
  - `frontend-employee/src/app/features/bookings/booking-detail.component.ts` (activiteiten-tabel)
  - `frontend-employee/src/app/features/bookings/booking-activity-dialog.component.ts` (add/edit dialog)
- Booker portal: `frontend-booker/src/app/features/activities/activities.component.ts`

---

### booker_address *(koppeltabel)*

Koppeling Booker ↔ Address.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| booker_id | UUID | PK (composite), FK → booker, NOT NULL | |
| address_id | UUID | PK (composite), FK → address, NOT NULL | |
| created_at / created_by | | created_at NOT NULL (V22) | wie de koppeling wanneer maakte; een koppeling wijzigt nooit |

**Backend bestanden:**
- Entity: `booking/entity/BookerAddress.java`
- IdClass: `booking/entity/BookerAddressId.java`
- DTO: `booking/dto/BookerAddressDto.java`
- Mapper: `booking/mapper/BookerAddressMapper.java`
- Service: `booking/service/BookerAddressService.java`
- ServiceImpl: `booking/service/impl/BookerAddressServiceImpl.java`
- Repository: `booking/repository/BookerAddressRepository.java`
- Controller: `booking/controller/BookerAddressController.java`

**Frontend bestanden:** *Geen frontend model*

---

### accommodation_address *(koppeltabel)*

Koppeling Accommodation ↔ Address.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| accommodation_id | UUID | PK (composite), FK → accommodation, NOT NULL | |
| address_id | UUID | PK (composite), FK → address, NOT NULL | |
| created_at / created_by | | created_at NOT NULL (V22) | wie de koppeling wanneer maakte; een koppeling wijzigt nooit |

**Backend bestanden:**
- Entity: `booking/entity/AccommodationAddress.java`
- IdClass: `booking/entity/AccommodationAddressId.java`
- DTO: `booking/dto/AccommodationAddressDto.java`
- Mapper: `booking/mapper/AccommodationAddressMapper.java`
- Service: `booking/service/AccommodationAddressService.java`
- ServiceImpl: `booking/service/impl/AccommodationAddressServiceImpl.java`
- Repository: `booking/repository/AccommodationAddressRepository.java`
- Controller: `booking/controller/AccommodationAddressController.java`

**Frontend bestanden:**
- Model: `frontend-employee/src/app/shared/models/accommodation-address.model.ts`
- Service: `frontend-employee/src/app/features/accommodations/accommodation-address.service.ts`
- Components:
  - `frontend-employee/src/app/features/accommodations/accommodation-list.component.ts`
  - `frontend-employee/src/app/features/accommodations/accommodation-detail.component.ts`

---

### accommodation_supplier *(koppeltabel)*

Koppeling Accommodation ↔ Supplier.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| accommodation_id | UUID | PK (composite), FK → accommodation, NOT NULL | |
| supplier_id | UUID | PK (composite), FK → supplier, NOT NULL | |
| created_at / created_by | | created_at NOT NULL (V22) | wie de koppeling wanneer maakte; een koppeling wijzigt nooit |

**Backend bestanden:**
- Entity: `booking/entity/AccommodationSupplier.java`
- IdClass: `booking/entity/AccommodationSupplierId.java`
- DTO: `booking/dto/AccommodationSupplierDto.java`
- Mapper: `booking/mapper/AccommodationSupplierMapper.java`
- Service: `booking/service/AccommodationSupplierService.java`
- ServiceImpl: `booking/service/impl/AccommodationSupplierServiceImpl.java`
- Repository: `booking/repository/AccommodationSupplierRepository.java`
- Controller: `booking/controller/AccommodationSupplierController.java`

**Frontend bestanden:**
- Model: `frontend-employee/src/app/shared/models/accommodation-supplier.model.ts`
- Service: `frontend-employee/src/app/features/accommodations/accommodation-supplier.service.ts`
- Components:
  - `frontend-employee/src/app/features/accommodations/accommodation-list.component.ts`
  - `frontend-employee/src/app/features/accommodations/accommodation-detail.component.ts`

---

### supplier_address *(koppeltabel)*

Koppeling Supplier ↔ Address.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| supplier_id | UUID | PK (composite), FK → supplier, NOT NULL | |
| address_id | UUID | PK (composite), FK → address, NOT NULL | |
| created_at / created_by | | created_at NOT NULL (V22) | wie de koppeling wanneer maakte; een koppeling wijzigt nooit |

**Backend bestanden:**
- Entity: `booking/entity/SupplierAddress.java`
- IdClass: `booking/entity/SupplierAddressId.java`
- DTO: `booking/dto/SupplierAddressDto.java`
- Mapper: `booking/mapper/SupplierAddressMapper.java`
- Service: `booking/service/SupplierAddressService.java`
- ServiceImpl: `booking/service/impl/SupplierAddressServiceImpl.java`
- Repository: `booking/repository/SupplierAddressRepository.java`
- Controller: `booking/controller/SupplierAddressController.java`

**Frontend bestanden:**
- Model: `frontend-employee/src/app/shared/models/supplier-address.model.ts`
- Service: `frontend-employee/src/app/features/accommodations/supplier-address.service.ts`
- Components:
  - `frontend-employee/src/app/features/accommodations/accommodation-list.component.ts`
  - `frontend-employee/src/app/features/accommodations/accommodation-detail.component.ts`

---

### sent_email *(alleen-toevoegen, V14)*

Verzonden e-mail aan de hoofdboeker van een boeking, bewaard zoals verstuurd.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| sent_email_id | UUID | PK | |
| booking_id | UUID | FK → booking ON DELETE RESTRICT, NOT NULL | |
| from_address / to_address | VARCHAR(255) | NOT NULL | |
| subject | TEXT | NOT NULL | gemergd onderwerp |
| body_html | TEXT | NOT NULL | gemergde HTML met absolute afbeeldings-URL's |
| resent_from_id | UUID | FK → sent_email | gevuld bij opnieuw versturen |
| attachment_document_id | UUID | FK → document ON DELETE RESTRICT (V18) | document dat als bijlage meeging (bv. de offerte-PDF); leeg zonder bijlage |
| created_at / created_by | | NOT NULL / | wie en wanneer |
| tenant_organization | UUID | NOT NULL | uit de boeking |

Triggers `forbid_sent_email_change` (UPDATE/DELETE/TRUNCATE). Backend: `email/entity/SentEmail`, `SentEmailRepository`, `SentEmailService(+Impl)`, `SentEmailController`, `SentEmailDto`.

### notification *(V20)*

Notificatie bij een boeking: iets dat een medewerker moet oppakken. Wordt afgehandeld, nooit verwijderd.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| notification_id | UUID | PK | |
| booking_id | UUID | FK → booking ON DELETE RESTRICT, NOT NULL | |
| kind | VARCHAR(30) | NOT NULL, CHECK `ALLES_BETAALD`, `OP_REIS`, `WEER_THUIS`, `TERUGBOEKING` | soort |
| title | VARCHAR(255) | NOT NULL | titel |
| notified_at | TIMESTAMP | NOT NULL | datum |
| handled | BOOLEAN | NOT NULL, default FALSE; CHECK gevuld precies als handled_at | afgehandeld |
| handled_at / handled_by | TIMESTAMP / UUID | | wanneer en door wie afgehandeld |
| created_at / created_by / tenant_organization | | | audit en tenant |

Backend: `bookingstatus/entity/Notification`, `NotificationService(+Impl)`, `NotificationController` (`/api/notifications/open`, `/booking/{id}`, `/{id}/handle`).

### booking_status_change *(alleen-toevoegen, V20)*

Statusgeschiedenis van een boeking. Triggers weigeren `UPDATE`/`DELETE`/`TRUNCATE`.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| booking_status_change_id | UUID | PK | |
| booking_id | UUID | FK → booking ON DELETE RESTRICT, NOT NULL | |
| from_status / to_status | VARCHAR(20) | NOT NULL, verschillend | van en naar |
| automatic | BOOLEAN | NOT NULL | door het systeem (true) of een medewerker |
| reason | TEXT | NOT NULL, minstens 5 tekens | reden |
| created_at / created_by / tenant_organization | | | wie en wanneer |

Backend: `bookingstatus/entity/BookingStatusChange`, `BookingStatusRecorder`, `BookingStatusService(+Impl)`, `BookingStatusController`.

### booking_mollie_payment *(koppeltabel)*

Koppeling Booking ↔ MolliePayment.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| booking_id | UUID | PK (composite), FK → booking, NOT NULL | |
| mollie_payment_id | UUID | PK (composite), FK → mollie_payment, NOT NULL, UNIQUE | |
| created_at / created_by | | created_at NOT NULL (V22) | wie de koppeling wanneer maakte; een koppeling wijzigt nooit |

Een koppeling wordt nooit losgemaakt (V12: triggers weigeren `DELETE`/`TRUNCATE`); `mollie_payment_id` is onveranderlijk en `booking_id` wijzigt alleen via een herkoppeling met reden (zie hieronder).

### booking_mollie_payment_relink *(alleen-toevoegen, V12)*

Registratie van elke herkoppeling van een betaling naar een andere boeking.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| relink_id | UUID | PK | |
| relink_seq | BIGSERIAL | UNIQUE | volgorde, bepaalt de nieuwste regel voor de trigger |
| mollie_payment_id | UUID | FK → mollie_payment ON DELETE RESTRICT, NOT NULL | |
| from_booking_id / to_booking_id | UUID | FK → booking ON DELETE RESTRICT, NOT NULL, CHECK from <> to | |
| reason | TEXT | NOT NULL, CHECK `char_length(btrim(reason)) >= 5` | |
| created_at / created_by | | NOT NULL | wie en wanneer |
| tenant_organization | UUID | NOT NULL | uit de betaling |

Triggers: `forbid_relink_change` (UPDATE/DELETE/TRUNCATE), `forbid_payment_link_delete` (DELETE/TRUNCATE op de koppeltabel), `guard_payment_link_update` (booking_id alleen wijzigen als de nieuwste herkoppelregel van die betaling precies van OLD naar NEW gaat). V12 voegt ook authority `PAYMENT_RELINK` toe voor ADMIN en MANAGER.

**Backend bestanden:**
- Entity: `booking/entity/BookingMolliePayment.java`, `BookingMolliePaymentRelink.java`
- IdClass: `booking/entity/BookingMolliePaymentId.java`
- DTO: `booking/dto/BookingMolliePaymentDto.java`
- Mapper: `booking/mapper/BookingMolliePaymentMapper.java`
- Service: `booking/service/BookingMolliePaymentService.java`
- ServiceImpl: `booking/service/impl/BookingMolliePaymentServiceImpl.java`
- Repository: `booking/repository/BookingMolliePaymentRepository.java`
- Controller: `booking/controller/BookingMolliePaymentController.java`

**Frontend bestanden:** *Geen frontend model*

---

## Inkoop Module *(V3 fase 1 en V4 fase 2 van [voorstel-leveranciersbetalingen.md](voorstel-leveranciersbetalingen.md))*

Wat de organisatie inkoopt voor een boeking, wanneer dat betaald moet worden en wat er al betaald is. Alle bedragen in euro's **inclusief btw**; RDS rekent geen btw uit. Pakket `nl.puurkroatie.rds.purchase` (entity, dto, mapper, repository, service, controller). Rechten: `PURCHASE_READ/CREATE/UPDATE/DELETE` (zie [security.md](security.md)); het betaalschema valt onder `SUPPLIER_READ/UPDATE`.

### supplier_payment_rule

Het betaalschema van een leverancier: maximaal 6 regels, in volgorde. Geen regels = de vaste regel **100%, 30 dagen na factuurdatum**. Multi-tenant.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| supplier_payment_rule_id | UUID | PK | |
| supplier_id | UUID | FK → supplier, NOT NULL, ON DELETE CASCADE | |
| sequence | INT | NOT NULL, UNIQUE (supplier_id, sequence) | volgorde |
| percentage | NUMERIC(5,2) | CHECK 0 < p ≤ 100 | NULL = **de rest** (alleen de laatste regel) |
| anchor | VARCHAR(20) | NOT NULL, CHECK | `CONFIRMATION`, `ARRIVAL`, `DEPARTURE`, `END_OF_MONTH` (laatste dag van de aankomstmaand), `INVOICE_DATE` |
| offset_days | INT | NOT NULL, default 0 | dagen ervoor (negatief) of erna |
| tenant_organization + audit | | | |

### booking_cost

Een inkooppost: wat er voor (een onderdeel van) een boeking is ingekocht. Multi-tenant.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| booking_cost_id | UUID | PK | |
| booking_id | UUID | FK → booking, ON DELETE CASCADE | NULL = algemene kosten (later) |
| booking_line_id | UUID | FK → booking_line, ON DELETE SET NULL | het verblijf waar de post bij hoort |
| booking_activity_id | UUID | FK → booking_activity, ON DELETE SET NULL | of de activiteit; nooit allebei |
| supplier_id | UUID | FK → supplier, ON DELETE RESTRICT | verplicht bij `ON_ACCOUNT` |
| description | VARCHAR(255) | NOT NULL | |
| purchase_method | VARCHAR(20) | NOT NULL, CHECK | `ON_ACCOUNT` (op rekening), `DIRECT` (direct gekocht), `NONE` (geen inkoop, prijs 0) |
| category | VARCHAR(30) | NOT NULL, CHECK | `ACCOMMODATIE`, `TOUR`, `EXCURSIE`, `TICKET`, `TRANSFER`, `TOERISTENBELASTING`, `ALGEMEEN`; leeg bij aanmaken = afgeleid van het onderdeel |
| purchase_price | NUMERIC(12,2) | NOT NULL, ≥ 0 | inclusief btw |
| price_status | VARCHAR(20) | NOT NULL, CHECK | `ESTIMATED` (nog niet bevestigd), `CONFIRMED` |
| supplier_reference | VARCHAR(100) | | reserveringsnummer bij de leverancier |
| confirmed_at, confirmed_by | TIMESTAMP, UUID | | bevestigd: toen zijn de termijnen gemaakt |
| default_schedule_used | BOOLEAN | NOT NULL | de leverancier had geen eigen schema |
| coverage_acknowledged_at, _by | TIMESTAMP, UUID | | toch bevestigd ondanks de dekkingswaarschuwing |
| created_from_invoice | BOOLEAN | NOT NULL | ontstaan uit een losse factuurregel (V4: fase 2) |
| tenant_organization + audit | | | |

### booking_cost_installment

Een termijn van een inkooppost. "Betaald" wordt niet opgeslagen maar berekend uit de toewijzingen van betaalde betalingen. Multi-tenant.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| booking_cost_installment_id | UUID | PK | |
| booking_cost_id | UUID | FK → booking_cost, ON DELETE CASCADE | |
| sequence | INT | NOT NULL, UNIQUE (booking_cost_id, sequence) | |
| kind | VARCHAR(20) | NOT NULL, CHECK | `DEPOSIT`, `BALANCE`, `FULL`, `CANCELLATION_FEE`, `CREDIT` (negatief bedrag) |
| amount | NUMERIC(12,2) | NOT NULL, CHECK (negatief alleen bij `CREDIT`) | |
| due_date | DATE | NOT NULL | bij anker factuurdatum eerst de **verwachte** datum (vertrek) |
| awaiting_invoice | BOOLEAN | NOT NULL | wacht op de factuur; vervaldatum = factuurdatum + `invoice_offset_days` |
| invoice_offset_days | INT | | |
| released_at, released_by | TIMESTAMP, UUID | | vrijgegeven om te betalen zonder factuur |
| cancelled | BOOLEAN | NOT NULL | |
| tenant_organization + audit | | | |

### booking_cost_price_change

Logboek van prijswijzigingen van een inkooppost (alleen toevoegen). Multi-tenant.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| booking_cost_price_change_id | UUID | PK | |
| booking_cost_id | UUID | FK → booking_cost, ON DELETE CASCADE | |
| old_price, new_price | NUMERIC(12,2) | NOT NULL | |
| reason | VARCHAR(20) | NOT NULL, CHECK | `INVOICE` (bij goedkeuren van een factuur), `PAID_AMOUNT`, `MANUAL` |
| automatic | BOOLEAN | NOT NULL | binnen de tolerantie, zonder menselijke beslissing |
| purchase_invoice_id | UUID | FK → purchase_invoice, ON DELETE SET NULL (V4) | de factuur waarop de prijs is aangepast |
| tenant_organization + audit | | | |

### supplier_payment

Een betaling aan een leverancier: handmatig vastgelegd (status `PAID`, eventueel met een bewijs: pdf, jpeg, png of webp), of een overboeking in een betaalrun (V4: `PREPARED` → `SENT` → `PAID`/`FAILED`). Multi-tenant.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| supplier_payment_id | UUID | PK | |
| supplier_id | UUID | FK → supplier, ON DELETE RESTRICT | leeg bij direct gekocht zonder leverancier |
| payment_method | VARCHAR(20) | NOT NULL, CHECK | `TRANSFER`, `CREDIT_CARD`, `IDEAL`, `PIN`, `CASH`, `ADVANCED` (voorgeschoten) |
| amount | NUMERIC(12,2) | NOT NULL | |
| payment_date | DATE | | |
| status | VARCHAR(20) | NOT NULL, CHECK | `PREPARED`, `SENT`, `PAID`, `FAILED` (fase 1: `PAID`) |
| note | VARCHAR(255) | | |
| receipt_file, receipt_file_name, receipt_content_type | BYTEA, VARCHAR | | het bewijs (bon, orderbevestiging) |
| payment_batch_id | UUID | FK → payment_batch, ON DELETE RESTRICT (V4) | de betaalrun; zo'n betaling is niet los te verwijderen (`409`) |
| end_to_end_id | VARCHAR(35) | UNIQUE (V4) | betaalkenmerk in het betaalbestand: `RDS` + 32 hex-tekens (voor het afletteren in fase 3) |
| iban_snapshot, bic_snapshot, account_holder_snapshot | VARCHAR | (V4) | de bankgegevens zoals ze in het bestand gingen |
| remittance_info | VARCHAR(140) | (V4) | omschrijving van de overboeking: referenties van de leverancier of onze boekingsnummers |
| tenant_organization + audit | | | |

### supplier_payment_allocation *(koppeltabel)*

Welk deel van een betaling bij welk termijn hoort. PK (`supplier_payment_id`, `booking_cost_installment_id`). Betaling verwijderen neemt de toewijzingen mee (CASCADE); een termijn met een toewijzing is niet weg te halen (RESTRICT), en een inkooppost met betalingen ook niet (`409`).

### supplier_bank_change *(V4)*

Een IBAN-wijziging van een leverancier (§11.3 van het voorstel): wie het telefonisch controleerde, wie goedkeurde en vanaf wanneer het geldt. Hooguit één `PENDING` per leverancier (unieke partiële index). Multi-tenant.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| supplier_bank_change_id | UUID | PK | |
| supplier_id | UUID | FK → supplier, ON DELETE CASCADE | |
| old_iban, new_iban | VARCHAR(34) | new NOT NULL | |
| old_bic, new_bic | VARCHAR(11) | | |
| old_account_holder, new_account_holder | VARCHAR(140) | new NOT NULL | |
| phone_verified_by, phone_verified_at | UUID, TIMESTAMP | NOT NULL | het vinkje *telefonisch gecontroleerd* |
| status | VARCHAR(20) | NOT NULL, CHECK | `PENDING`, `APPROVED`, `REJECTED` |
| approved_by, approved_at | UUID, TIMESTAMP | | een ander, of dezelfde als er maar één goedkeurder is |
| effective_from | TIMESTAMP | | bij één goedkeurder: goedkeuring + 24 uur |
| tenant_organization + audit | | | |

### purchase_invoice *(V4)*

Een inkoopfactuur of verzamelfactuur van een leverancier. Het bestand staat in de eigen kolom (een verzamelfactuur hoort bij veel boekingen). Een creditnota heeft een negatief totaal. Multi-tenant.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| purchase_invoice_id | UUID | PK | |
| supplier_id | UUID | FK → supplier, ON DELETE RESTRICT | |
| invoice_number | VARCHAR(50) | NOT NULL, UNIQUE (tenant_organization, supplier_id, invoice_number) | |
| invoice_date, due_date | DATE | invoice_date NOT NULL | |
| total_amount | NUMERIC(12,2) | NOT NULL | inclusief btw |
| status | VARCHAR(20) | NOT NULL, CHECK | `RECEIVED` (in invoer), `READY` (klaar voor goedkeuring), `APPROVED`, `REJECTED` |
| file, file_name, file_content_type | BYTEA, VARCHAR | | de pdf of foto |
| submitted_at, submitted_by | TIMESTAMP, UUID | | klaar voor goedkeuring gezet |
| approved_at, approved_by | TIMESTAMP, UUID | | goedgekeurd of afgekeurd |
| rejection_reason | VARCHAR(255) | | |
| tenant_organization + audit | | | |

### purchase_invoice_line *(V4)*

Een regel van een inkoopfactuur: een aangevinkte inkooppost of een losse regel waaruit een post ontstond. Multi-tenant.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| purchase_invoice_line_id | UUID | PK | |
| purchase_invoice_id | UUID | FK → purchase_invoice, ON DELETE CASCADE | |
| sequence | INT | NOT NULL, UNIQUE (purchase_invoice_id, sequence) | |
| booking_cost_id | UUID | FK → booking_cost, ON DELETE RESTRICT | een inkooppost op een factuur is niet te verwijderen |
| matched_by | VARCHAR(20) | CHECK; NULL ⇔ geen inkooppost | `SELECTED` (aangevinkt), `AUTOMATIC` (later: e-factuur), `NEW_COST` (losse regel) |
| description | VARCHAR(255) | NOT NULL | |
| amount | NUMERIC(12,2) | NOT NULL | |
| partial | BOOLEAN | NOT NULL, default FALSE | **deelfactuur**: niet tegen de afspraak gecontroleerd; de laatste factuur van een post wel |
| tenant_organization + audit | | | |

### organization_bank_account *(V4)*

De eigen betaalrekening(en) waarvan de betaalrun betaalt; altijd precies één `is_default`. Multi-tenant.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| organization_bank_account_id | UUID | PK | |
| iban | VARCHAR(34) | NOT NULL, UNIQUE (tenant_organization, iban) | |
| bic | VARCHAR(11) | | |
| account_holder | VARCHAR(140) | NOT NULL | |
| is_default | BOOLEAN | NOT NULL, default FALSE | |
| tenant_organization + audit | | | |

### payment_batch *(V4)*

Een betaalrun. Multi-tenant.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| payment_batch_id | UUID | PK | |
| pay_until_date | DATE | NOT NULL | alle vrijgegeven termijnen die uiterlijk dan vervallen |
| execution_date | DATE | NOT NULL | gewenste uitvoerdatum (standaard de eerstvolgende werkdag) |
| organization_bank_account_id | UUID | FK → organization_bank_account, ON DELETE RESTRICT | |
| status | VARCHAR(20) | NOT NULL, CHECK | `DRAFT`, `APPROVED`, `FILE_CREATED`, `COMPLETED`, `CANCELLED` |
| approved_at, approved_by | TIMESTAMP, UUID | | vier ogen: een ander dan de maker, als die er is |
| pain001_file | BYTEA | | het betaalbestand (pain.001.001.09), gemaakt bij de eerste download |
| file_created_at, file_created_by | TIMESTAMP, UUID | | |
| tenant_organization + audit | | | |

Een termijn heeft (berekend, niet opgeslagen) de status `IN_PAYMENT_RUN` zolang hij in een niet-afgeronde run zit.

### bank_transaction *(V5)*

Een regel uit een ingelezen bankafschrift (camt.053). Alleen afschrijvingen, terugboekingen van onze eigen
overboekingen en bijschrijvingen van een bekende leverancier (terugbetalingen) worden bewaard; andere bijschrijvingen
(ontvangsten van boekers) lopen via Mollie. Multi-tenant.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| bank_transaction_id | UUID | PK | |
| account_iban | VARCHAR(34) | NOT NULL | eigen rekening waarop de regel staat |
| booking_date | DATE | NOT NULL | boekdatum bij de bank |
| amount | NUMERIC(12,2) | NOT NULL | negatief = afschrijving, positief = terugboeking of terugbetaling |
| counterparty_iban, counterparty_name | VARCHAR(34), VARCHAR(140) | | tegenpartij |
| description | VARCHAR(500) | | omschrijving van de regel |
| end_to_end_id | VARCHAR(35) | | betaalkenmerk; `NOTPROVIDED` wordt leeg |
| bank_reference | VARCHAR(120) | NOT NULL, UNIQUE (tenant_organization, account_iban, bank_reference) (V6) | kenmerk van de bank (bij een verzamelboeking `kenmerk/1`, `/2`; zonder kenmerk afgeleid van de regel); voorkomt dubbel inlezen |
| file_name | VARCHAR(255) | | bestand waaruit de regel kwam |
| supplier_payment_id | UUID | FK → supplier_payment, ON DELETE SET NULL | de gekoppelde betaling |
| match_type | VARCHAR(20) | CHECK | `AUTOMATIC`, `PAYMENT`, `INSTALLMENTS`, `REVERSAL`; leeg = nog te koppelen |
| matched_at, matched_by | TIMESTAMP, UUID | | `matched_by` leeg bij automatisch koppelen |
| ignored | BOOLEAN | NOT NULL, default FALSE; CHECK niet samen met `match_type` | opzijgezet (bankkosten, privé) |
| tenant_organization + audit | | | |

Index op de open regels (`match_type IS NULL AND ignored = FALSE`).

### accounting_export *(V5)*

Een gemaakte export naar de boekhouding, met het zipbestand. Multi-tenant.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| accounting_export_id | UUID | PK | |
| period_from, period_until | DATE | NOT NULL, CHECK `period_from <= period_until` | |
| format | VARCHAR(20) | NOT NULL, CHECK | `CSV_ZIP` |
| file, file_name | BYTEA, VARCHAR(255) | NOT NULL | de zip |
| item_count, correction_count | INT | NOT NULL | aantal onderdelen, waarvan correcties |
| tenant_organization + audit | | | |

### accounting_export_item *(V5)*

Welke onderdelen in een export zaten, en in welke versie. Een onderdeel dat daarna is gewijzigd, gaat in de volgende
export mee als correctie.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| accounting_export_id | UUID | PK, FK → accounting_export, ON DELETE CASCADE | |
| item_type | VARCHAR(30) | PK, CHECK | `PURCHASE_INVOICE`, `SUPPLIER_PAYMENT`, `BOOKING`, `BOOKER_PAYMENT`, `PRICE_CHANGE` |
| item_id | UUID | PK | id van het onderdeel (geen FK: verschillende tabellen) |
| item_version | TIMESTAMP | NOT NULL | gewijzigd-op bij de export; bij een reis de laatste wijziging van boeking, regels, activiteiten en inkoop |
| correction | BOOLEAN | NOT NULL, default FALSE | eerder geëxporteerd en daarna gewijzigd |
| withdrawn | BOOLEAN | NOT NULL, default FALSE (V6) | een eerder geëxporteerde betaling die niet meer betaald is (teruggeboekt, losgekoppeld of verwijderd) |

**Frontend bestanden:**
- Model: `frontend-employee/src/app/shared/models/purchase.model.ts`, `purchase-invoice.model.ts` (facturen, betaalruns, bankgegevens)
- Service: `frontend-employee/src/app/features/purchases/purchase.service.ts`
- Components (`features/purchases/`): `booking-purchase-card` (kaart *Inkoop* op de boeking), `booking-cost-dialog`, `installment-payment-dialog`, `installment-edit-dialog`, `supplier-payment-schedule-card` (kaart *Betaalschema* op de leverancier)
- Fase 2: `features/purchase-invoices/` (lijst en editor, `PurchaseInvoiceService`, `BankService`), `features/payment-batches/` (lijst en detail, `PaymentBatchService`), `features/suppliers/supplier-bank-card`, `features/organization-settings/organization-bank-accounts-card` en `pay-via-rds.service`
- Backend fase 2: `purchase/sepa/` (IBAN-controle, tekens voor SEPA, werkdagen, landcodes, `Pain001Writer`), `OpenCostMatcher` (zoeken), `InvoiceTolerance` (de kleinste van € 5 en 2%), `FourEyes`, `CostPlanner`
- Fase 3: `features/bookkeeping/` (`bank-statement`, `link-installments-dialog`, `purchase-report`, `accounting-export`, `BankStatementService`, `BookkeepingService`), model `bookkeeping.model.ts`
- Backend fase 3: `purchase/sepa/Camt053Reader`, `BankStatementService`, `BatchCompletion`, `TripFigures`, `PurchaseReportService`, `AccountingExportService`, `purchase/export/` (`CsvZipExporter`, `Csv`, `ExportBundle`)

---

## Mollie Module

### mollie_payment

Mollie-betaling. Multi-tenant.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| mollie_payment_id | UUID | PK, auto-generated | |
| mollie_payment_external_id | VARCHAR | | Mollie extern ID |
| status | VARCHAR | NOT NULL, enum MolliePaymentStatus | Betalingsstatus |
| amount | DECIMAL | NOT NULL | Bedrag |
| currency | VARCHAR | NOT NULL | Valuta |
| method | VARCHAR | enum MolliePaymentMethod | Betaalmethode |
| description | VARCHAR | | Omschrijving |
| checkout_url | VARCHAR | | Checkout URL |
| payment_type | VARCHAR(20) | NOT NULL, default `OVERIG`, CHECK `mollie_payment_type_check` (V19) | `VOORSCHOT`, `RESTANT`, `DEFINITIEF` (systeem) of `OVERIG` (handmatig) |
| due_date | DATE | (V19) | uiterlijke betaaldatum |
| tenant_organization | UUID | NOT NULL, immutable | Tenant |
| created_at | TIMESTAMP | NOT NULL, immutable | |
| created_by | UUID | immutable | |
| modified_at | TIMESTAMP | | |
| modified_by | UUID | | |

**Enum MolliePaymentStatus:** `OPEN`, `PENDING`, `AUTHORIZED`, `PAID`, `FAILED`, `CANCELED`, `EXPIRED`

**Enum MolliePaymentMethod:** `IDEAL`, `CREDITCARD`, `BANCONTACT`, `SOFORT`, `BANKTRANSFER`, `PAYPAL`, `BELFIUS`, `KBC`, `EPS`, `GIROPAY`, `PRZELEWY24`, `APPLEPAY`, `GOOGLEPAY`, `IN3`, `KLARNA`, `RIVERTY`

**Bijzonderheden:** Status wordt automatisch op `OPEN` gezet in `@PrePersist`. Heeft een extra constructor met expliciete `tenantOrganization` voor gebruik vanuit het booker portal (waar geen `TenantContext` beschikbaar is).

**Backend bestanden:**
- Entity: `mollie/entity/MolliePayment.java`
- Enums: `mollie/entity/MolliePaymentStatus.java`, `mollie/entity/MolliePaymentMethod.java`
- DTO: `mollie/dto/MolliePaymentDto.java`
- Mapper: `mollie/mapper/MolliePaymentMapper.java`
- Service: `mollie/service/MollieService.java`
- ServiceImpl: `mollie/service/impl/MollieServiceImpl.java`
- Repository: `mollie/repository/MolliePaymentRepository.java`
- Controller: `mollie/controller/MolliePaymentController.java`

**Frontend bestanden:**
- Model: `frontend-employee/src/app/shared/models/mollie-payment.model.ts`
- Model: `frontend-booker/src/app/shared/models/mollie-payment.model.ts`
- Service: `frontend-employee/src/app/features/mollie/mollie-payment.service.ts`
- Service: `frontend-booker/src/app/features/payments/payment.service.ts`
- Components:
  - `frontend-employee/src/app/features/mollie/mollie-payments.component.ts` (betalingslijst)
  - `frontend-booker/src/app/features/payments/payments.component.ts` (booker portal)

---

### mollie_payment_status_entry

Statushistorie van een Mollie-betaling. Geen tenant-filtering (gekoppeld via MolliePayment). **Alleen-toevoegen:** een regel wordt nooit gewijzigd, vervangen of verwijderd (triggers weigeren elke `UPDATE`, `DELETE` en `TRUNCATE`; V10, V11; dezelfde `DELETE`/`TRUNCATE`-triggers staan op `mollie_payment`); een handmatige correctie door een medewerker is altijd een nieuwe regel met `correction = true` en een verplichte `reason` (V10).

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| mollie_payment_status_entry_id | UUID | PK, auto-generated | |
| mollie_payment_id | UUID | FK → mollie_payment, NOT NULL | Betaling |
| status | VARCHAR | NOT NULL, CHECK `payment_status_entry_status_check`, enum MolliePaymentStatus | Status |
| correction | BOOLEAN | NOT NULL, default false, immutable | true = handmatige correctie door een medewerker; false = Mollie, het systeem of de boeker |
| reason | TEXT | immutable; verplicht (≥ 5 tekens) als `correction` | Reden van de correctie (CHECK `payment_status_entry_correction_reason_check`) |
| created_at | TIMESTAMP | NOT NULL, immutable | |
| created_by | UUID | immutable | Account van de medewerker (correctie), boeker (portal) of leeg (Mollie/systeem) |
| modified_at | TIMESTAMP | | ongebruikt (regels worden niet gewijzigd) |
| modified_by | UUID | | ongebruikt |

**Relaties:** ManyToOne → MolliePayment

**Backend bestanden:**
- Entity: `mollie/entity/MolliePaymentStatusEntry.java`
- DTO: `mollie/dto/MolliePaymentStatusEntryDto.java`
- Service: `mollie/service/MolliePaymentStatusEntryService.java`
- ServiceImpl: `mollie/service/impl/MolliePaymentStatusEntryServiceImpl.java`
- Repository: `mollie/repository/MolliePaymentStatusEntryRepository.java`
- Controller: `mollie/controller/MolliePaymentStatusEntryController.java`

**Frontend bestanden:**
- Model: onderdeel van `frontend-employee/src/app/shared/models/mollie-payment.model.ts`
- Component: `frontend-employee/src/app/features/bookings/booking-detail.component.ts` (status-historie in expanded payment row)
- Booker portal: `frontend-booker/src/app/features/payments/payments.component.ts`

---

## Booker Portal Module

### otp

One-Time Password voor booker portal authenticatie. Geen tenant-filtering.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| otp_id | UUID | PK, auto-generated | |
| emailaddress | VARCHAR | NOT NULL | E-mailadres |
| booking_number | VARCHAR | NOT NULL | Boekingnummer |
| code | VARCHAR | NOT NULL | OTP code |
| created_at | TIMESTAMP | NOT NULL, immutable | |
| expires_at | TIMESTAMP | NOT NULL | Verloopt op |
| verified | BOOLEAN | NOT NULL | Geverifieerd |

**Backend bestanden:**
- Entity: `bookerportal/entity/Otp.java`
- DTO: `bookerportal/dto/OtpRequestDto.java`, `bookerportal/dto/OtpVerifyDto.java`
- Service: `bookerportal/service/BookerAuthService.java`, `bookerportal/service/OtpEmailService.java`
- Repository: `bookerportal/repository/OtpRepository.java`
- Controller: `bookerportal/controller/BookerAuthController.java`

**Frontend bestanden:**
- Components:
  - `frontend-booker/src/app/features/otp-login/request-otp.component.ts`
  - `frontend-booker/src/app/features/otp-login/verify-otp.component.ts`

---

## E-mail Module

### email_template

E-mailtemplate (onderwerp + HTML-body), per organisatie. FreeMarker-placeholders `${prospect.*}` en `${booking.*}` (zie [email.md](email.md), [templates.md](templates.md)). Multi-tenant. Migratie V5.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| email_template_id | UUID | PK | |
| name | VARCHAR(255) | NOT NULL | |
| description | VARCHAR(255) | | |
| subject | VARCHAR(255) | NOT NULL | platte tekst, mag placeholders bevatten |
| body_html | TEXT | | HTML uit de WYSIWYG-editor (afbeeldingen als relatief pad `/api/public/email-images/{uuid}`) |
| tenant_organization, created_*, modified_* | | | zoals overal |

**Bestanden:** `email/entity/EmailTemplate.java`, `email/service/EmailTemplateService(+impl)`, `email/service/EmailRenderService(+impl)`, `email/service/EmailSendService(+impl)`, `email/controller/EmailTemplateController.java`; frontend `features/email-templates/*`.

---

### email_image

Afbeelding voor templates (e-mail **en** Word-templates; de naam is historisch). Bytes in de database; een afbeelding is onveranderlijk (nieuwe versie = nieuwe rij). Migratie V7.

| Kolom | Type | Constraints | Omschrijving |
|-------|------|-------------|--------------|
| email_image_id | UUID | PK | tevens de onraadbare sleutel in de publieke URL |
| original_filename | VARCHAR(255) | | alleen informatief |
| content_type | VARCHAR(100) | NOT NULL | uit de **bytes** bepaald (PNG, JPEG, GIF, WebP) |
| size_bytes | BIGINT | NOT NULL | maximaal 2 MB |
| data | BYTEA | NOT NULL | |
| tenant_organization | UUID | NOT NULL, index | herkomst/opruimen; niet gebruikt bij publiek uitleveren |
| created_at / created_by | | | audit |

**Bestanden:** `email/entity/EmailImage.java`, `email/service/EmailImageService(+impl)`, `ImageTypes`, `EmailImageUrlResolver`, `TemplateImages`; `email/controller/EmailImageController.java` (beheer) en `PublicEmailImageController.java` (publiek, GET); frontend `shared/template-editor/*`.

---

## Enums Overzicht

| Enum | Waarden | Gebruikt in |
|------|---------|-------------|
| BookingStatus | AANVRAAG, OFFERTE, BOEKING, VOORSCHOT, BETAALD, OPREIS, WEERTHUIS, AFGEROND | booking.booking_status |
| Gender | MAN, VROUW, ANDERS | booker.gender, traveler.gender |
| BookerStatus | PROSPECT, ACTIVE | booker.status |
| AddressRole | WOON, FACTUUR, ACCOMMODATIE, LEVERANCIER | address.addressrole |
| ActivityType | TOUR, EXCURSIE, TICKET, TRANSFER | activity.activity_type |
| MolliePaymentStatus | OPEN, PENDING, AUTHORIZED, PAID, FAILED, CANCELED, EXPIRED | mollie_payment.status, mollie_payment_status_entry.status |
| PurchaseMethod | ON_ACCOUNT, DIRECT, NONE | booking_cost.purchase_method |
| CostCategory | ACCOMMODATIE, TOUR, EXCURSIE, TICKET, TRANSFER, TOERISTENBELASTING, ALGEMEEN | booking_cost.category |
| PriceStatus | ESTIMATED, CONFIRMED | booking_cost.price_status |
| PaymentAnchor | CONFIRMATION, ARRIVAL, DEPARTURE, END_OF_MONTH, INVOICE_DATE | supplier_payment_rule.anchor |
| InstallmentKind | DEPOSIT, BALANCE, FULL, CANCELLATION_FEE, CREDIT | booking_cost_installment.kind |
| PriceChangeReason | INVOICE, PAID_AMOUNT, MANUAL | booking_cost_price_change.reason |
| SupplierPaymentMethod | TRANSFER, CREDIT_CARD, IDEAL, PIN, CASH, ADVANCED | supplier_payment.payment_method |
| SupplierPaymentStatus | PREPARED, SENT, PAID, FAILED | supplier_payment.status |
| PurchaseInvoiceStatus | RECEIVED, READY, APPROVED, REJECTED | purchase_invoice.status |
| InvoiceLineMatch | SELECTED, AUTOMATIC, NEW_COST | purchase_invoice_line.matched_by |
| PaymentBatchStatus | DRAFT, APPROVED, FILE_CREATED, COMPLETED, CANCELLED | payment_batch.status |
| BankChangeStatus | PENDING, APPROVED, REJECTED | supplier_bank_change.status |
| BankTransactionMatch | AUTOMATIC, PAYMENT, INSTALLMENTS, REVERSAL | bank_transaction.match_type |
| ExportItemType | PURCHASE_INVOICE, SUPPLIER_PAYMENT, BOOKING, BOOKER_PAYMENT, PRICE_CHANGE | accounting_export_item.item_type |
| MolliePaymentMethod | IDEAL, CREDITCARD, BANCONTACT, SOFORT, BANKTRANSFER, PAYPAL, BELFIUS, KBC, EPS, GIROPAY, PRZELEWY24, APPLEPAY, GOOGLEPAY, IN3, KLARNA, RIVERTY | mollie_payment.method |

Alle enums worden als `STRING` (naam in hoofdletters) opgeslagen en serialiseren naar lowercase in JSON (`@JsonValue toValue()`); invoer wordt hoofdletterongevoelig geparsed (`EnumValues.parse`). In het template-model voor documenten en e-mail is een enum de hoofdletter-naam.

---

## Relatiediagrammen

Per module; koppeltabellen staan als veel-op-veel-relatie getekend. Alle tabellen met bedrijfsgegevens hebben daarnaast
een `tenant_organization` naar `organization` (niet getekend, zie *Conventies*).

### Organisatie, accounts en rechten (V22–V26)

```mermaid
erDiagram
    ORGANIZATION ||--o{ PERSON : "tenant_organization"
    ORGANIZATION ||--o| ORGANIZATION_THEME : "huisstijl"
    ORGANIZATION ||--o| ORGANIZATION_SETTINGS : "instellingen"
    ORGANIZATION ||--o{ ROLE : "rollen (systeemrol = kopie)"
    ORGANIZATION ||--o{ AUTHORIZATION_LOG : "rechtenlogboek"
    PERSON ||--o{ ACCOUNT : "zelfde organisatie"
    ACCOUNT ||--o{ ACCOUNT_ROLE : ""
    ROLE ||--o{ ACCOUNT_ROLE : "zelfde organisatie"
    ROLE ||--o{ ROLE_AUTHORITY : ""
    AUTHORITY ||--o{ ROLE_AUTHORITY : ""
    AUTHORITY ||--o{ AUTHORITY_REQUIRES : "vereist"
    AUTHORITY ||--o{ SYSTEM_ROLE_TEMPLATE : "inhoud systeemrollen"
    ORGANIZATION {
        boolean platform "precies één: RDS Platform"
    }
    ROLE {
        string system_key "ADMIN, MANAGER, EMPLOYEE of leeg"
    }
    ACCOUNT {
        int authz_version "rechtenversie (claim av)"
    }
```

### Boekingen, betalingen en berichten

```mermaid
erDiagram
    BOOKER |o--o{ BOOKING : "hoofdboeker"
    BOOKING ||--o{ TRAVELER : ""
    BOOKING ||--o{ BOOKING_LINE : ""
    BOOKING_LINE }o--|| ACCOMMODATION : ""
    BOOKING_LINE }o--o| SUPPLIER : ""
    BOOKING ||--o{ BOOKING_ACTIVITY : ""
    BOOKING_ACTIVITY }o--|| ACTIVITY : ""
    BOOKING ||--o{ DOCUMENT : ""
    BOOKING ||--o{ SENT_EMAIL : "alleen toevoegen"
    SENT_EMAIL }o--o| DOCUMENT : "bijlage"
    BOOKING ||--o{ NOTIFICATION : ""
    BOOKING ||--o{ BOOKING_STATUS_CHANGE : "alleen toevoegen"
    BOOKING ||--o{ BOOKING_MOLLIE_PAYMENT : ""
    BOOKING_MOLLIE_PAYMENT |o--|| MOLLIE_PAYMENT : "max. één boeking"
    MOLLIE_PAYMENT ||--o{ MOLLIE_PAYMENT_STATUS_ENTRY : "alleen toevoegen"
    MOLLIE_PAYMENT ||--o{ BOOKING_MOLLIE_PAYMENT_RELINK : "herkoppelingen"
    ACCOMMODATION }o--o{ SUPPLIER : "accommodation_supplier"
    BOOKER }o--o{ ADDRESS : "booker_address"
    ACCOMMODATION }o--o{ ADDRESS : "accommodation_address"
    SUPPLIER }o--o{ ADDRESS : "supplier_address"
```

Los van een boeking (per organisatie): `document_template` (optioneel `source_html` voor de editor), `email_template`,
`email_image` (vanuit HTML verwezen als pad, geen foreign key). Zonder organisatie: `otp` (inloggen in het reisportaal).
