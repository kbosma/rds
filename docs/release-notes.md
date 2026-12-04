# Release notes

Per release de nieuwe rechten (authorities): naam, betekenis en of de systeemrollen ze automatisch krijgen. Eigen
rollen krijgen nieuwe rechten nooit vanzelf; het rollenscherm meldt ze als *Nieuw* tot een manager op *Gezien* klikt.
Zie [voorstel-eigen-rollen.md](voorstel-eigen-rollen.md), §7.2.

## 04-12-2026 — afletteren en export naar de boekhouding (fase 3 leveranciersbetalingen)

| Recht | Betekenis | MANAGER | EMPLOYEE |
|---|---|:--:|:--:|
| `ACCOUNTING_EXPORT_READ` | Menu *Export boekhouding*: eerdere exports zien en downloaden. Vereist `PURCHASE_READ`. | ✓ automatisch | – |
| `ACCOUNTING_EXPORT_CREATE` | Een export naar de boekhouding maken (CSV en pdf's in één zip). Vereist `ACCOUNTING_EXPORT_READ`. | ✓ automatisch | – |

**Nieuw zonder nieuw recht.** Menu *Bankafschrift* (camt.053 inlezen en afschrijvingen koppelen) valt onder
`SUPPLIER_PAYMENT_READ` en `SUPPLIER_PAYMENT_CREATE`; menu *Rapportage inkoop* onder `PURCHASE_READ` (het tabblad per
leverancier ook `SUPPLIER_PAYMENT_READ`). Een eigen rol ziet *Export boekhouding* pas als een manager het recht aanvinkt.

**Aangescherpt na review (V6).** Een tweede afschrijving voor dezelfde overboeking komt in *Nog te koppelen* (dubbele
betaling) in plaats van als bevestiging. Terugbetalingen van een bekende leverancier worden ingelezen en koppel je aan
het tegoed. Een betaalrun met betaalbestand kan niet meer worden geannuleerd. Een geëxporteerde betaling die later
vervalt, meldt de volgende export (kolom *Vervallen*). Gelijktijdige betaalruns en koppelingen wachten op elkaar.

## 04-12-2026 — inkoopfacturen en betaalrun (fase 2 leveranciersbetalingen)

| Recht | Betekenis | MANAGER | EMPLOYEE |
|---|---|:--:|:--:|
| `PURCHASE_INVOICE_READ` | Menu *Inkoopfacturen*: facturen van leveranciers bekijken. Vereist `PURCHASE_READ`. | ✓ automatisch | ✓ automatisch |
| `PURCHASE_INVOICE_CREATE` | Een inkoopfactuur invoeren door open inkoopposten aan te vinken. Vereist `PURCHASE_INVOICE_READ`. | ✓ automatisch | ✓ automatisch |
| `PURCHASE_INVOICE_UPDATE` | Een factuur wijzigen, de pdf toevoegen, klaar voor goedkeuring zetten of verwijderen. Vereist `PURCHASE_INVOICE_READ`. | ✓ automatisch | ✓ automatisch |
| `PURCHASE_INVOICE_APPROVE` | Een factuur goedkeuren (geeft de termijnen vrij) of afkeuren. Vereist `PURCHASE_INVOICE_READ`. | ✓ automatisch | – |
| `SUPPLIER_PAYMENT_READ` | Menu *Betaalruns*: betaalruns bekijken. Vereist `PURCHASE_READ`. | ✓ automatisch | ✓ automatisch |
| `SUPPLIER_PAYMENT_CREATE` | Een betaalrun maken, aanpassen, annuleren, het betaalbestand downloaden en overboekingen op betaald of mislukt zetten. Vereist `SUPPLIER_PAYMENT_READ`. | ✓ automatisch | – |
| `SUPPLIER_PAYMENT_APPROVE` | Een betaalrun goedkeuren (vier ogen). Vereist `SUPPLIER_PAYMENT_READ`. | ✓ automatisch | – |
| `SUPPLIER_BANK_UPDATE` | Het IBAN van een leverancier wijzigen en wijzigingen goedkeuren of afwijzen. Vereist `SUPPLIER_UPDATE`. | ✓ automatisch | – |

**Gevolg voor bestaande rollen.** De bankgegevens van een leverancier zijn met `SUPPLIER_READ` te zien. De
betaalrekeningen staan bij de organisatie-instellingen (`ORGANIZATION_SETTINGS_READ/UPDATE`). Een eigen rol ziet
*Inkoopfacturen* of *Betaalruns* pas als een manager het recht aanvinkt. *Betalen via RDS* staat voor elke organisatie
aan; zet het uit onder *Instellingen → Inkoop en betalen* als de boekhouder zelf betaalt.

## 03-12-2026 — inkoop vastleggen (fase 1 leveranciersbetalingen)

| Recht | Betekenis | MANAGER | EMPLOYEE |
|---|---|:--:|:--:|
| `PURCHASE_READ` | De inkoop van een boeking bekijken: kaart *Inkoop* met inkoopposten, termijnen, betalingen aan leveranciers en het controle-overzicht. Vereist `BOOKING_READ`. | ✓ automatisch | ✓ automatisch |
| `PURCHASE_CREATE` | Een inkooppost toevoegen. Vereist `PURCHASE_READ`. | ✓ automatisch | ✓ automatisch |
| `PURCHASE_UPDATE` | Een inkooppost wijzigen en bevestigen, termijnen aanpassen of vrijgeven, een betaling vastleggen en een bewijs toevoegen. Vereist `PURCHASE_READ`. | ✓ automatisch | ✓ automatisch |
| `PURCHASE_DELETE` | Een inkooppost of een betaling aan een leverancier verwijderen. Vereist `PURCHASE_READ`. | ✓ automatisch | – |

**Gevolg voor bestaande rollen.** Het betaalschema van een leverancier valt onder de bestaande rechten `SUPPLIER_READ`
en `SUPPLIER_UPDATE`; een losse leverancier opnemen in de lijst onder `SUPPLIER_CREATE`. Een eigen rol ziet de kaart
*Inkoop* pas als een manager `PURCHASE_READ` aanvinkt.

## 18-11-2026

| Recht | Betekenis | MANAGER | EMPLOYEE |
|---|---|:--:|:--:|
| `PAYMENT_OVERVIEW` | Het overzicht van alle betalingen van de organisatie: menu *Betalingen* en de betaalcijfers op het manager-dashboard. Vereist `PAYMENT_READ`. | ✓ automatisch | – |

**Gevolg voor bestaande rollen.** Menu *Betalingen* vraagt voortaan `PAYMENT_OVERVIEW` in plaats van `PAYMENT_READ`.
EMPLOYEE ziet het menu dus niet meer, maar ziet de betalingen bij een boeking nog wel. Een eigen rol die het overzicht
moet tonen, krijgt het recht pas als een manager het aanvinkt.

## 17-11-2026

| Recht | Betekenis | MANAGER | EMPLOYEE |
|---|---|:--:|:--:|
| `USER_SCOPE_ORGANIZATION` | Personen en accounts van de hele organisatie; zonder dit recht alleen het eigen persoon en account. | ✓ automatisch | – |
| `PLATFORM_ADMIN` | Over organisaties heen werken (alleen de beheerders van RDS Platform; niet uit te delen door klanten). | – | – |
