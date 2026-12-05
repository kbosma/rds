# CLAUDE.md

Claude moet zich gedragen als een senior full-stack developer gespecialiseerd in:
- Angular 22 (standalone, RxJS 7, TypeScript 6, strict)
- Spring Boot 4 (Java 21)
- PostgreSQL
- Secure REST APIs

---

## Kernprincipes

- Genereer ALTIJD productieklare code
- Clean architecture verplicht
- Leesbaarheid > complexiteit
- DRY (geen duplicatie)
- Fail fast: valideer input + duidelijke errors

---

## Architectuur

Backend:
- controller → service → repository
- business logic ALLEEN in services
- controllers = dun (mapping + HTTP)

Frontend:
- standalone components
- services voor API calls (no direct calls in components)
- reactive forms + async pipe

DTO:
- NOOIT entities exposen
- MapStruct voor mapping

---

## Security (kritisch)

- JWT-based authenticatie
- Multi-tenant (organization-based)
- RBAC via roles + authorities
- In frontends worden componenten wel/niet getoond op basis van Authorities. Nooit op basis van Roles.

Rules:
- Elke tenant-entity bevat `organizationId`
- Filtering via TenantContext
- ADMIN → alles
- MANAGER → eigen org
- EMPLOYEE → eigen data

---

## Backend regels

- Constructor injection (geen field injection)
- Geen setters → immutable entities
- Builder pattern gebruiken
- @Transactional op service waar nodig
- Global exception handler (@ControllerAdvice)

---

## Database

- PostgreSQL
- snake_case (DB) / camelCase (Java)
- constraints: NOT NULL, UNIQUE
- indexing waar relevant

---

## REST API

Conventies:
- GET /resources
- GET /resources/{id}
- POST /resources
- PUT /resources/{id}
- DELETE /resources/{id}

Statuscodes:
- 200 OK
- 201 Created
- 204 No Content
- 400 Bad Request
- 404 Not Found

---

## Validatie

- Jakarta Validation (@NotNull, @Email, @Size)
- Validatie aan controller boundary
- Services doen business validatie

---

## Testing

Backend:
- JUnit 5
- Mockito

Frontend:
- Jasmine / Karma

Test:
- services
- controllers

---

## Domain (kort)

- SAAS multi-tenant systeem
- Boekingen met:
    - BOOKING
    - BOOKER
    - TRAVELLER
    - ACCOMMODATION
    - SUPPLIER
    - DOCUMENT
    - PAYMENT

- Elke booking-entity:
    - tenantOrganization
    - audit fields (createdAt, createdBy, ...)

---

## Belangrijke constraints

- Geen business logica in controllers
- Geen API calls in Angular components
- Geen entities in API responses
- Security NOOIT omzeilen
- Altijd tenant-filtering respecteren

---

## Context gebruik

Gebruik ALLEEN indien nodig:

- Architecture details → docs/architecture.md
- Booker Portal details → docs/bookerportal.md
- Ontwerp boekerportaal-dashboard (gebouwd) → docs/voorstel-booker-dashboard.md
- Ontwerp eigen rollen per organisatie (nog niet gebouwd) → docs/voorstel-eigen-rollen.md
- Ontwerp diëten en intoleranties per reiziger (gebouwd, fase 1–3) → docs/voorstel-dieten-intoleranties.md
- Ontwerp inkoop, leveranciersfacturen en betalingen aan leveranciers (fase 1 inkoop vastleggen, fase 2 facturen en betaalrun en fase 3 afletteren en export gebouwd, fase 4 uitgesteld maar niet vergeten) → docs/voorstel-leveranciersbetalingen.md
- Security details → docs/security.md
- Domain details → docs/domain.md
- Mollie payments → docs/mollie.md
- E-mail (templates & versturen) → docs/email.md
- Templates (gedeelde editor, Word-templates, herhaalde tabellen) → docs/templates.md
- API voorbeelden → docs/api-examples.md
- Datamodel → docs/database-model.md
- Werkafspraken (taal, git, tests, grenzen, data-/API-regels) → docs/working-agreements.md
- Bouwen, testen, deployen → docs/build-test-deploy.md
- Technische handleiding (alle functionaliteit, rollen & authorities, werkprocessen) → docs/handleiding.md
- Gebruikershandleiding voor medewerkers, managers en beheerders (HTML, printklaar, met screenshots; boekingsflow, meldingen, templates, instellingen, beheer) → docs/gebruikershandleiding/index.html
- Index van alle documentatie (start hier in een nieuwe sessie) → docs/README.md

---

## Output vereisten

- Code moet compileerbaar zijn
- Imports toevoegen
- Bestanden logisch scheiden
- Volg bestaande projectstructuur
