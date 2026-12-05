# Voorstel: inkoop, leveranciersfacturen en betalingen aan leveranciers

Status: **fase 1 (inkoop vastleggen), fase 2 (facturen en betaalrun) en fase 3 (afletteren en export) gebouwd**
(03/04-12-2026, branch `feature/implementatie-leveranciersbetalingen`). Fase 4 is **uitgesteld** (06-12-2026): niet
nu bouwen, wel op de lijst houden (§17). Alle open punten zijn
besloten; de besluiten staan in §18. Nog niet gebouwd: bulk-inkoop verdeeld over boekingen, termijnen herberekenen
bij gewijzigde reisdatums of annulering, een termijn annuleren, het lampje *Facturen* en e-facturen inlezen (§6.7).
Een bankkoppeling via een API komt er niet (§18, besluit 14). Gebruik: [handleiding.md](handleiding.md) §6.9, §6.10 en §6.11.

**Keuzes bij het bouwen van fase 2** (aanvulling op het ontwerp):

- Een factuurregel heeft het vinkje **deelfactuur**. Zo onderscheidt RDS een voorschotfactuur van de laatste factuur:
  alleen de laatste wordt met de afgesproken prijs vergeleken (§6.5); een deelfactuur geeft termijnen vrij tot het
  gefactureerde bedrag.
- Een nog niet bevestigde inkooppost wordt bevestigd zodra de factuur waarop hij staat is goedgekeurd.
- Zoeken in de open posten (§6.2) gebeurt in de applicatie, niet met een database-extensie. Met een zoektekst geldt
  de periode niet; de standaardperiode is twee maanden vóór tot een maand na de factuurmaand.
- De melding van een IBAN-wijziging bij één goedkeurder gaat naar het afzenderadres van de organisatie: gebruikers
  hebben in RDS geen eigen e-mailadres.
- Een geannuleerde betaalrun zet zijn overboekingen op *mislukt*; de termijnen komen weer vrij.
- Zonder bankafschrift zet een medewerker overboekingen met de hand op betaald of mislukt (per overboeking of alles tegelijk).
- *Betalen via RDS* is in de instellingen een gewone keuze voor de manager, en geen eenmalige keuze bij het inrichten.

**Keuzes bij het bouwen van fase 3** (aanvulling op het ontwerp):

- **Bankafschrift.** Alleen camt.053, elke versie. Bijschrijvingen zonder bekend betaalkenmerk en regels in een andere
  munt worden overgeslagen: ontvangsten van boekers lopen via Mollie. Een bijschrijving van het IBAN van een bekende
  leverancier (een terugbetaling) komt wel in *nog te koppelen* en koppel je aan het tegoed. Een afschrift moet van een eigen betaalrekening
  zijn, als de organisatie die heeft vastgelegd. Een verzamelboeking wordt per overboeking gesplitst.
- Een afschrijving met het kenmerk van een overboeking die al met de hand op betaald stond, wordt alleen gekoppeld
  (*bevestigd door de bank*); de betaaldatum blijft staan. Staat er al een afschrijving bij die overboeking, dan is een
  tweede een **dubbele betaling**: die komt in *nog te koppelen*. Het kenmerk van de bank is uniek per rekening.
- Alleen een **bijschrijving** met het kenmerk van een overboeking is een terugboeking. Een afschrijving met RvslInd
  (de bank draait een eerdere terugboeking terug) is weer een afschrijving.
- **Handmatig koppelen aan termijnen** legt een betaling (*overboeking*) vast op die termijnen. Het bedrag wordt in
  volgorde verdeeld; het laatste termijn mag deels betaald worden. Meer dan de termijnen kan niet. Bij een leverancier
  buiten de euro pas je eerst de inkoopprijs aan (logboek van prijswijzigingen), en koppel je daarna. Dat is eenvoudiger
  dan het automatisch aanpassen uit besluit 3.
- **Ontkoppelen** zet een overboeking uit een run terug op *verstuurd*; een betaling die bij het koppelen aan termijnen
  ontstond wordt verwijderd, of *mislukt* als ze al geëxporteerd is. Een terugboeking ontkoppel je niet. Koppelen en
  ontkoppelen kan alleen binnen de eigen organisatie, ook voor een platformbeheerder.
- **Annuleren** van een betaalrun kan niet meer als het betaalbestand gemaakt is: het kan al bij de bank liggen. Zet dan
  de overboekingen die de bank niet uitvoerde op mislukt.
- **Gelijktijdig werken.** Een betaalrun maken of wijzigen, een afschrift inlezen, koppelen, een betaling vastleggen en
  een export maken nemen een slot per organisatie, zodat twee verzoeken tegelijk hetzelfde termijn niet dubbel betalen.
- **Rapportage** gaat over de reizen die in de periode vertrekken (status *boeking* tot en met *afgerond*). Per
  leverancier komen daar de algemene kosten bij die in de periode zijn vastgelegd.
- **Export.** Een onderdeel gaat mee als het in de periode valt en nieuw of gewijzigd is (gewijzigd = correctie).
  Iets uit een eerdere periode gaat mee als het daarna is gewijzigd, of als het pas na de vorige export is ingevoerd.
  Een reis telt in de maand van vertrek, een prijswijziging op de dag dat hij is gemaakt. Een geëxporteerde betaling
  die daarna is teruggeboekt, losgekoppeld of verwijderd, gaat één keer mee als correctie met *Vervallen* = *ja*; ze
  wordt daarom niet meer echt verwijderd maar op *mislukt* gezet. De kolommen (besluit 13) staan
  in de handleiding §6.11; ze worden nog met de boekhouders van de eerste organisaties nagelopen.
- De rechten `ACCOUNTING_EXPORT_READ/CREATE` zijn alleen voor MANAGER. Het bankafschrift en de rapportage vallen onder
  de bestaande rechten `SUPPLIER_PAYMENT_*` en `PURCHASE_READ`.

Samengevat:

- Het reisdossier weet nu wat de **boeker** betaalt (verkoopprijs, Mollie). Dit voorstel voegt de andere kant toe:
  wat **wij aan leveranciers** betalen, en of dat al gebeurd is.
- Alles wat we inkopen wordt een **inkooppost**: een overnachting bij een villa, een boottocht, museumkaartjes, de
  toeristenbelasting. Het maakt niet uit of het een accommodatie of een activiteit is.
- Er zijn **drie manieren van inkopen**: *op rekening* (leverancier stuurt een factuur), *direct gekocht* (zelf
  betaald met bijvoorbeeld de creditcard, er komt geen factuur) en *geen inkoop* (het kost ons niets).
- Bij *op rekening* betalen we volgens het **betaalschema** van de leverancier in **termijnen** (voorschot en restant).
- Facturen, ook **verzamelfacturen** met regels voor veel boekingen, worden regel voor regel aan inkoopposten
  gekoppeld en gecontroleerd tegen wat we hebben afgesproken.
- Eén keer per week (of wanneer je wilt) maak je een **betaalrun**: alles wat betaald moet worden, opgeteld tot
  **één overboeking per leverancier**. Het systeem maakt daar een bestand van dat je in je bankomgeving uploadt; daar
  teken je zoals je gewend bent. Het reisdossier kan zelf nooit geld overmaken.
- Het **bankafschrift** bevestigt dat er echt betaald is.
- Per boeking zie je in één overzicht: **verkocht, ontvangen, ingekocht, gefactureerd, betaald en de marge** (§12).
- RDS is **geen boekhoudpakket**. Elke organisatie kiest zelf haar boekhouder en pakket. RDS geeft de gegevens
  pakket-onafhankelijk door via een generieke export. Wat de boekhouder daarmee doet, valt buiten RDS (§13).
- **Weinig instellingen.** RDS werkt met vaste, verstandige regels. Een organisatie stelt alleen in of ze **via RDS
  betaalt** en **van welke rekening**; al het andere ligt vast (§13.5).

Verwante documenten: [mollie.md](mollie.md), [database-model.md](database-model.md), [domain.md](domain.md),
[security.md](security.md).

---

## 1. Het hele plaatje

Er lopen twee geldstromen door een boeking. De linkerkant bestaat al, de rechterkant is nieuw.

```mermaid
flowchart LR
    B["Boeker"] -->|"betaalt totaalbedrag via Mollie"| W["Onze organisatie"]
    W -->|"betaalt per inkooppost"| L1["Villa / hotel"]
    W -->|"betaalt per inkooppost"| L2["Touraanbieder"]
    W -->|"koopt zelf, creditcard"| L3["Kaartjes-webshop"]

    subgraph bestaat["Bestaat al"]
        B
    end
    subgraph nieuw["Nieuw in dit voorstel"]
        L1
        L2
        L3
    end
```

| | Verkoopkant (bestaat) | Inkoopkant (nieuw) |
|---|---|---|
| Met wie | De boeker | Leveranciers |
| Bedrag | Verkoopprijs per regel en activiteit; de boeker ziet alleen het totaal | Inkoopprijs per inkooppost |
| Op welk niveau "betaald" | De boeking als geheel | Per inkooppost; de boeking is klaar als alle posten klaar zijn |
| Hoe betaald | Boeker via Mollie | Overboeking via betaalrun, of direct (creditcard, pin, contant) |
| Bewijs | Mollie-status (webhook) | Bankafschrift, of de bon bij een directe aankoop |
| Wie ziet het | Medewerker en boeker | **Alleen medewerkers** met het juiste recht |

---

## 2. Woordenlijst (zonder boekhoudtaal)

| Woord | Betekenis | Voorbeeld |
|---|---|---|
| **Verkoopprijs** | Wat de boeker ons betaalt. Bestaat al: `price` op de boekingsregel, `total_price` op de boekingsactiviteit. | Villa € 1.400 |
| **Inkoopprijs** | Wat wij de leverancier betalen. | Villa € 1.000 |
| **Marge (vóór btw)** | Verkoopprijs min inkoopprijs, beide inclusief btw. Over deze marge betaalt de organisatie nog btw volgens de margeregeling; dat rekent de boekhouder uit. Het is dus niet de winst. | € 400 |
| **Inkooppost** | Eén ding dat we inkopen voor een boeking, met een inkoopprijs. | "Villa Maslina, 15–22 juni" |
| **Inkoopwijze** | Hoe we iets inkopen: op rekening, direct gekocht of geen inkoop. | Op rekening |
| **Betaalschema** | De afspraak met een leverancier over *wanneer* we betalen. | 30% na bevestiging, rest 30 dagen vóór aankomst |
| **Termijn** | Eén concreet bedrag met een vervaldatum, gemaakt uit het betaalschema. | € 300 uiterlijk 15 maart |
| **Inkoopfactuur** | Een factuur die wíj ontvangen van een leverancier. | Factuur 2027-118 van Villa Maslina |
| **Verzamelfactuur** | Eén factuur met regels voor meerdere boekingen. | Maandfactuur juni van Plavi Tours |
| **Creditnota** | Een "min-factuur": de leverancier geeft geld terug of verrekent het. | Annulering boottocht −€ 240 |
| **Vrijgeven** | Een termijn goedkeuren voor betaling. | "Ja, dit voorschot mag mee in de betaalrun" |
| **Betaalrun** | Eén keer alles betalen wat vervalt, gebundeld per leverancier. | Betaalrun van maandag 14 juni |
| **Betaalbestand (pain.001)** | Standaardbestand met overboekingen dat elke Europese bank begrijpt. Je uploadt het in je bankomgeving. | `betaalrun-2027-06-14.xml` |
| **Bankafschrift (camt.053)** | Standaardbestand met de bij- en afschrijvingen op je rekening, te downloaden uit je bankomgeving. | `afschrift-juni.xml` |
| **Afletteren** | Een afschrijving op het bankafschrift koppelen aan onze betaling: "deze € 2.150 is die betaalrun naar Villa Maslina". | |
| **Vier-ogenprincipe** | Iemand anders dan degene die iets klaarzet moet het goedkeuren. | Anna maakt de betaalrun, Bram keurt hem goed |
| **Soort** | De vaste indeling van RDS: wat voor geld het is. | `ACCOMMODATIE`, `TOUR`, `ALGEMEEN` |
| **Prijswijziging** | Een aanpassing van de inkoopprijs, met oud en nieuw bedrag, wie, wanneer en waarom. | "€ 1.000 → € 1.004, aangepast op factuur" |
| **Export** | Het pakket bestanden dat RDS per periode voor de boekhouder maakt. | `export-2027-06.zip` |
| **UBL** | Europees standaardformaat voor e-facturen, dat veel boekhoudpakketten direct inlezen. | |

---

## 3. Drie manieren van inkopen

Elke inkooppost heeft een inkoopwijze. Die bepaalt wat er daarna gebeurt.

| Inkoopwijze | Wanneer | Factuur? | Wanneer betalen we | Hoe | Voorbeeld |
|---|---|---|---|---|---|
| **Op rekening** | Er is een afspraak met de leverancier | Ja | Later, volgens het betaalschema, via de betaalrun | Overboeking | Villa, hotel, lokale touraanbieder |
| **Direct gekocht** | We kopen het zelf en betalen meteen | Nee, hooguit een bon of orderbevestiging | Meteen bij aankoop | Creditcard, iDEAL, pin, contant, of voorgeschoten door een medewerker | Museumkaartjes online, parkeerkaart ter plaatse |
| **Geen inkoop** | Het kost ons niets | Nee | Niet | Niet | Gratis wandeling, of iets dat de gast zelf ter plaatse betaalt |

```mermaid
flowchart TD
    S["Nieuw onderdeel in de boeking"] --> Q1{"Kost het ons geld?"}
    Q1 -->|"Nee"| G["Geen inkoop: klaar"]
    Q1 -->|"Ja"| Q2{"Stuurt de leverancier een factuur?"}
    Q2 -->|"Ja"| R["Op rekening: termijnen volgens betaalschema, factuur, betaalrun"]
    Q2 -->|"Nee, we betalen meteen"| D["Direct gekocht: bedrag + bon vastleggen, meteen betaald"]
```

> **In gewone woorden:** bij *op rekening* plan je een betaling en controleer je later de factuur. Bij *direct
> gekocht* is het geld al weg en leg je alleen vast wát je hebt betaald, met de bon erbij.

---

## 4. De inkooppost

### 4.1 Wat het is

Een inkooppost is één ding dat we inkopen. Hij hangt aan een boeking en eventueel aan een boekingsregel
(accommodatie) of een boekingsactiviteit.

| Hangt aan | Wanneer | Voorbeeld |
|---|---|---|
| Een **boekingsregel** | Inkoop voor een accommodatie | Villa Maslina 15–22 juni |
| Een **boekingsactiviteit** | Inkoop voor een activiteit | Boottocht 17 juni |
| Alleen de **boeking** | Kosten voor de hele boeking | Groepstransfer van het vliegveld |
| **Niets** (algemene kosten) | Een regel op een verzamelfactuur die bij geen boeking hoort | Administratiekosten € 15 op de maandfactuur |

Eén regel of activiteit mag **meerdere** inkoopposten hebben: bijvoorbeeld de villa zelf bij de verhuurder én de
toeristenbelasting die we apart betalen. De verkoopprijs blijft één bedrag op de regel.

### 4.2 Waarom een aparte tabel en geen extra kolommen op de boekingsregel

| Reden | Uitleg |
|---|---|
| Eén aanpak voor alles | Accommodaties, activiteiten, transfers en algemene kosten werken hetzelfde. "Is alles betaald?" is één vraag. |
| Meerdere posten per onderdeel | Kamer plus toeristenbelasting, of kaartjes van twee verkopers. |
| **Beveiliging** | Inkoopprijzen staan niet in de tabellen waar het boekerportaal uit leest. Ze kunnen dus ook niet per ongeluk bij de boeker terechtkomen. |
| Verkoopkant blijft ongewijzigd | `price`, `total_price` en de berekende `totalSum` van de boeking blijven zoals ze zijn. |

### 4.3 Wat je per inkooppost vastlegt

| Veld | Uitleg | Verplicht |
|---|---|---|
| Omschrijving | Wat het is | Ja |
| Inkoopwijze | Op rekening / direct gekocht / geen inkoop | Ja |
| Leverancier | Wie we betalen. Mag een *losse* leverancier zijn (zie §4.4). | Ja bij op rekening; optioneel bij direct gekocht |
| Inkoopprijs | Wat we betalen | Ja (bij geen inkoop: € 0) |
| Prijsstatus | **Geschat** (uit prijslijst of offerte) of **Bevestigd** (de leverancier heeft het bevestigd) | Ja |
| Referentie leverancier | Het reserveringsnummer bij de leverancier. Staat later vaak op de factuur: handig om te zoeken bij het invoeren (§6.2), en bij e-facturen koppelt RDS er zelf op (§6.7). | Nee, maar sterk aangeraden |
| Bevestigd op / door | Wanneer en door wie de bevestiging is vastgelegd | Bij bevestigen |

### 4.4 Losse leveranciers

Voor een webshop of kassa waar je één keer iets koopt, wil je geen volwaardige leverancier in de lijst. Hier
volgen we hetzelfde patroon als bij losse accommodaties en activiteiten (V30): een leverancier met `listed = false`,
alleen aangemaakt vanuit een inkooppost, met het label "los". Je kunt hem later alsnog in de lijst opnemen. Zo zie je
toch hoeveel je in totaal bij die partij hebt uitgegeven.

---

## 5. Betaalschema en termijnen

### 5.1 Het betaalschema hoort bij de leverancier

Elke leverancier heeft eigen voorwaarden. Die leg je één keer vast bij de leverancier, als een lijstje regels.

| Leverancier | Regel 1 | Regel 2 |
|---|---|---|
| Villa Maslina | 30% — 14 dagen na bevestiging | Rest — 30 dagen vóór aankomst |
| Hotel Aurora | 50% — bij bevestiging | Rest — 60 dagen vóór aankomst |
| Plavi Tours | 100% — einde van de maand van de activiteit | |
| B&B Lavanda | 100% — 30 dagen na factuurdatum | |

Elke regel bestaat uit:

| Onderdeel | Mogelijke waarden |
|---|---|
| Hoeveel | Een percentage, of "de rest" (alleen de laatste regel) |
| Vanaf welke datum (anker) | Bevestigingsdatum · aankomstdatum · vertrekdatum · einde van de maand van aankomst · **factuurdatum** |
| Hoeveel dagen ervoor of erna | Bijvoorbeeld +14 of −30 |

Voor een activiteit zijn aankomst en vertrek allebei de activiteitsdatum. Voor een inkooppost op de hele boeking is
het de eerste dag van de reis.

**Het anker "factuurdatum".** Veel leveranciers hanteren gewoon "betalen binnen 30 dagen na factuurdatum", de
standaard in het zakelijke verkeer. Bij bevestiging bestaat die factuur nog niet, dus RDS werkt in twee stappen:

| Moment | Vervaldatum van het termijn |
|---|---|
| Bij bevestiging | Een **verwachte** datum: de vertrekdatum. Die gebruikt RDS voor de overzichten en de dekking. Het termijn staat op **wacht op factuur**. |
| Factuur gekoppeld (§6) | De **echte** datum: factuurdatum + het aantal dagen uit het schema |

Een termijn dat wacht op factuur komt niet in de betaalrun; zonder factuur valt er niets te betalen.

### 5.2 Leveranciers zonder eigen schema

Niet elke leverancier heeft een eigen schema, zeker losse leveranciers niet. Dan geldt een **vaste regel**: **100%,
30 dagen na factuurdatum**. Dat is geen instelling; wie het voor een leverancier anders wil, vult bij die leverancier
een eigen schema in.

| Regel | Uitleg |
|---|---|
| Zonder eigen schema: **100%, 30 dagen na factuurdatum** | In Nederland is 30 dagen na ontvangst van de factuur de wettelijke termijn als er niets is afgesproken: de veiligste aanname |
| RDS meldt het als de vaste regel is gebruikt | "Deze leverancier heeft geen eigen betaalschema; 30 dagen na factuurdatum is gebruikt." Zo zie je dat je het schema bij de leverancier nog kunt invullen. |
| Termijnen blijven per inkooppost aan te passen | Voor een eenmalige afspraak die afwijkt van het schema |
| Bevestigen wordt nooit geblokkeerd door een ontbrekend schema | De vaste regel geldt altijd |

**Voorbeeld:**

| Leverancier | Eigen schema? | Termijnen bij bevestiging |
|---|---|---|
| Villa Maslina | Ja: 30% na bevestiging, rest 30 dagen vóór aankomst | € 300 op 15 maart, € 700 op 16 mei |
| Nieuwe B&B, nog geen schema | Nee: vaste regel | € 450, *wacht op factuur*, verwacht rond 22 juni; wordt factuurdatum + 30 dagen |
| Kaartjes-webshop (direct gekocht) | Niet van toepassing | Eén termijn, meteen betaald |

### 5.3 Bij bevestiging worden het termijnen

Zodra je een inkooppost op *bevestigd* zet, maakt het systeem uit het schema de termijnen: echte bedragen met echte
vervaldatums. Heeft de boeker nog te weinig betaald, dan waarschuwt RDS vóór het bevestigen (§12.4).

**Voorbeeld:** villa € 1.000, bevestigd op 1 maart, aankomst 15 juni.

| Termijn | Soort | Bedrag | Vervalt | Status |
|---|---|---|---|---|
| 1 | Voorschot | € 300 | 15 maart | Open |
| 2 | Restant | € 700 | 16 mei | Open |

Vaste spelregels:

| Regel | Waarom |
|---|---|
| Het laatste termijn is altijd **de rest**: inkoopprijs min de eerdere termijnen | Het totaal klopt altijd, ook bij afronding (33,33% van € 100) |
| Ligt een vervaldatum in het verleden, dan **vervalt hij vandaag** | Late boekingen |
| Vallen daardoor termijnen op dezelfde dag, dan worden ze **samengevoegd** | Bij een late boeking is het gewoon 100% nu |
| Heeft de leverancier geen schema, dan geldt het **vaste regel (100%, 30 dagen na factuurdatum)**, met een melding | Zie §5.2 |
| Een termijn met anker *factuurdatum* krijgt eerst een verwachte datum en staat op **wacht op factuur** | Zie §5.1 |
| Bij *direct gekocht* is er altijd één termijn van 100%, meteen betaald | Zie §8 |

```mermaid
flowchart TD
    A["Inkooppost op bevestigd gezet"] --> B{"Inkoopwijze?"}
    B -->|"Geen inkoop"| Z["Geen termijnen: afgehandeld"]
    B -->|"Direct gekocht"| C["Eén termijn 100%, meteen betaald, zie paragraaf 8"]
    B -->|"Op rekening"| D{"Heeft de leverancier een betaalschema?"}
    D -->|"Ja"| E["Gebruik schema leverancier"]
    D -->|"Nee"| F["Gebruik vaste regel 30 dagen na factuurdatum en meld dat"]
    E --> G["Bereken per regel bedrag en vervaldatum"]
    F --> G
    G --> H["Laatste termijn = inkoopprijs min de rest"]
    H --> H2["Anker factuurdatum: verwachte datum = vertrekdatum, wacht op factuur"]
    H2 --> I{"Vervaldatum in het verleden?"}
    I -->|"Ja"| J["Vervaldatum = vandaag, gelijke dagen samenvoegen"]
    I -->|"Nee"| K["Termijnen opslaan, status Open"]
    J --> K
```

### 5.4 Een termijn is een verwachting

> **In gewone woorden:** een termijn zegt "dit moeten we op die datum aan die leverancier betalen". Het is nog
> geen betaling. Pas als het bankafschrift laat zien dat het geld weg is, is het termijn **betaald**.

```mermaid
stateDiagram-v2
    [*] --> Open: bevestigd
    Open --> Vrijgegeven: factuur goedgekeurd of handmatig vrijgegeven
    Vrijgegeven --> InBetaalrun: opgenomen in betaalrun
    InBetaalrun --> Betaald: bankafschrift bevestigt
    InBetaalrun --> Vrijgegeven: betaling mislukt of run geannuleerd
    Open --> Vervallen: annulering
    Vrijgegeven --> Vervallen: annulering
    Betaald --> [*]
    Vervallen --> [*]
```

| Status | Betekenis |
|---|---|
| Open | Gepland, nog niet goedgekeurd om te betalen |
| Open, wacht op factuur | Gepland met een verwachte datum; de echte vervaldatum volgt uit de factuur (§5.1) |
| Vrijgegeven | Mag betaald worden zodra hij vervalt |
| In betaalrun | Zit in een betaalrun die naar de bank is |
| Betaald | Het bankafschrift (of de bon) bevestigt het |
| Vervallen | Hoeft niet meer betaald te worden (bijvoorbeeld door annulering) |

Een termijn kan ook **deels betaald** zijn, bijvoorbeeld als een leverancier om twee kleinere betalingen vraagt. Het
scherm toont dan "€ 150 van € 300 betaald".

---

## 6. Inkoopfacturen en verzamelfacturen

### 6.1 De factuur is de controle

De factuur bepaalt niet wát we moeten betalen; dat staat al in de termijnen. De factuur is de **controle**: vraagt de
leverancier wat we hebben afgesproken?

| Wat je vastlegt | Uitleg |
|---|---|
| Leverancier | Van wie de factuur komt |
| Factuurnummer | Uniek per leverancier: dezelfde factuur twee keer invoeren kan niet |
| Factuurdatum, vervaldatum | Zoals op de factuur |
| Totaalbedrag | Zoals op de factuur, **inclusief btw**. RDS legt de btw niet apart vast (§12.5). |
| Het pdf-bestand | De factuur zelf, als bewijs |
| Factuurregels | Per regel: omschrijving, bedrag en de **inkooppost** waar hij bij hoort |

Een creditnota is een factuur met een negatief bedrag.

**Eerst de inkooppost, dan de factuur.** De inkooppost ontstaat als de medewerker de reis samenstelt en bevestigt,
dus vóórdat er een factuur is. Een factuurregel wordt daarna aan die inkooppost gekoppeld. Een betaling hoort bij een
termijn; factuur en betaling raken elkaar dus niet rechtstreeks, maar komen samen bij de inkooppost.

```
boeking
  └─ inkooppost  (wat we afspraken: villa, € 1.000)
       ├─ termijnen          (wanneer we betalen: € 300 + € 700)
       │    └─ betalingen    (wat er echt betaald is) ← bankafschrift
       └─ factuurregels      (wat de leverancier vraagt) ← factuur
```

| Waarom de inkooppost eerst komt | Uitleg |
|---|---|
| Een factuur **controleren** | Je kunt alleen controleren tegen een afspraak die er al is |
| **Voorschotten** betalen | Veel leveranciers sturen voor het voorschot geen factuur (§6.4) |
| **Dekking** waarschuwen | Bij het bevestigen, ruim vóór de factuur (§12.4) |
| Zien wat er **nog** betaald moet worden | Een factuur die nog niet binnen is, zie je anders nergens |
| De **marge** tonen | Al bij het samenstellen van de reis, niet pas achteraf |

Een gewoon boekhoudpakket werkt andersom: daar ontstaat een kostenpost pas als de factuur binnenkomt. Dan zie je alleen
achteraf wat iets kostte en kun je niets controleren. Voor de uitzonderingen waarbij een factuurregel tóch een
inkooppost maakt, zie §6.6.

### 6.2 Een factuur invoeren: aanvinken in plaats van overtypen

Je typt de regels van een factuur niet over om ze daarna te koppelen. RDS toont wat het al verwacht, en jij **vinkt
aan** wat er op de factuur staat. Aanvinken ís koppelen. Dat werkt ook bij leveranciers die geen referentie- of
boekingsnummers op hun factuur zetten.

**Stap 1: de kop van de factuur.**

| RDS vraagt | Waarom |
|---|---|
| **Leverancier** (kiezen uit de lijst) | Daarna zoekt RDS alleen nog in de open inkoopposten van deze leverancier |
| **Factuurnummer** | Controle op dubbel invoeren |
| **Factuurdatum** | Vervaldatum van termijnen met "30 dagen na factuurdatum" (§5.1), en de standaardperiode van de lijst |
| **Totaalbedrag** (inclusief btw) | Controle: de regels moeten samen precies dit bedrag zijn |
| **Pdf** | Het bewijs; staat tijdens het invoeren naast de lijst |

**Stap 2: aanvinken uit de verwachte posten.** RDS toont de inkoopposten van de leverancier die nog niet (helemaal)
gefactureerd zijn:

| ☐ | Datum | Boeking | Reizigers | Omschrijving | Ref. leverancier | Afgesproken | Gefactureerd |
|---|---|---|---|---|---|---|---|
| ☑ | 17-06 | 2027-041 | Jansen (4) | Boottocht | PT-4410 | € 240 | € 240 |
| ☑ | 19-06 | 2027-047 | De Vries (2) | Boottocht | | € 480 | € 480 |
| ☑ | 24-06 | 2027-052 | Bakker (3) | Jeeptour | | € 260 | **€ 280** |
| ☐ | 02-07 | 2027-058 | Smit (2) | Boottocht | | € 180 | |

Het gefactureerde bedrag is vooraf ingevuld met het afgesproken bedrag; alleen bij een afwijking pas je het aan.

**Zo vind je snel de juiste post, ook zonder nummers:**

| Hulpmiddel | Hoe het werkt |
|---|---|
| **Kleine lijst vooraf** | Alleen open posten van deze leverancier, standaard met een datum in de periode vóór de factuurdatum (bijvoorbeeld de maand van een maandfactuur); de periode is te verruimen. Gesorteerd op datum, gegroepeerd per boeking. |
| **Eén zoekveld voor alles** | Wat je op de factuur ziet, typ je in: |
| — een naam, ook deels of anders gespeld | Zoekt in de hoofdboeker **en alle reizigers** (hotels gebruiken vaak de naam van wie incheckt); "Janssen" vindt ook "Jansen" |
| — een datum ("17-06", "17 juni", "17.6.") | Posten op die dag, of een verblijf dat die dag beslaat |
| — een bedrag ("240") | Posten met dat afgesproken bedrag, of binnen de tolerantie ervan |
| — een woord ("boot") | Omschrijving, activiteit of accommodatie |
| — een nummer | Referentie van de leverancier of ons boekingsnummer, als het er tóch op staat |
| **Herkenbare regels** | Elke regel toont datum of periode, alle namen van de reizigers, het aantal personen, de omschrijving en het afgesproken bedrag; één klik opent de boeking |
| **Restbedrag wijst de weg** | Een lopende telling: "Factuur € 1.015, aangevinkt € 720, nog € 295 te verdelen". Is er een open post, of een paar posten, van precies dat bedrag, dan markeert RDS die als **waarschijnlijk**. |
| **Vangnet: andere leveranciers** | "Zoek ook bij andere leveranciers", voor een post die onder een andere naam van dezelfde partij is vastgelegd (bijvoorbeeld "Plavi Tours" en "Plavi d.o.o.") |
| **Vangnet: losse regel** | Staat er iets op de factuur dat niet in de lijst staat (administratiekosten, een extra bed, iets wat vergeten was), dan voeg je een losse regel toe; daaruit ontstaat een inkooppost (§6.6) |

**Voorbeeld van een factuur zonder één nummer.** Op de factuur staat: *"17.06 boat trip, Janssen, 4 pax, € 240"*.

1. Leverancier Plavi Tours kiezen: de lijst toont 18 open posten in juni.
2. "jans" typen: er blijft één post over, boeking 2027-041, Jansen, 4 reizigers, 17-06, boottocht, € 240.
3. Aanvinken; het bedrag staat al ingevuld.

**Stap 3: RDS controleert.**

| Controle | Voorbeeld (maandfactuur juni van Plavi Tours, € 1.015) |
|---|---|
| Regels samen = totaalbedrag? | € 240 + € 480 + € 280 + € 15 = € 1.015 ✅. Klopt het niet, dan meldt RDS: "Verschil € 20: ontbreekt er een regel?" |
| Elke regel binnen de tolerantie? | € 280 tegen € 260 is +€ 20, boven de grens: een mens beslist (§6.5) |
| Regels zonder afspraak? | De administratiekosten € 15: gemarkeerd als "ontstaan uit factuur" (§6.6) |

Een verschil boven de tolerantie (zoals de +€ 20) moet een medewerker beoordelen voordat de factuur goedgekeurd kan
worden:

| Keuze | Wat er gebeurt |
|---|---|
| Inkoopprijs aanpassen | De inkoopprijs wordt € 280; het open restant-termijn groeit mee. De marge daalt. |
| Factuur afkeuren | De factuur gaat terug naar de leverancier; er wordt niets vrijgegeven. |

**Nummers helpen wel.** Ze zijn niet nodig, maar maken zoeken nog sneller en zijn onmisbaar voor e-facturen (§6.7):

- Leg bij het bevestigen de **referentie van de leverancier** vast (§4.3).
- Zet **ons boekingsnummer** in de reserveringsaanvraag aan de leverancier, en vraag de leverancier dat nummer op de
  factuur te vermelden. Het boekingsnummer is al beschikbaar in de e-mail- en documenttemplates.

### 6.3 Van factuur tot vrijgave

```mermaid
sequenceDiagram
    actor M as Medewerker
    participant S as Reisdossier
    actor G as Tweede medewerker

    M->>S: Factuur invoeren, pdf uploaden
    S->>S: Controle: factuurnummer niet eerder ingevoerd bij deze leverancier
    S-->>M: Open inkoopposten van deze leverancier in de periode
    M->>S: Zoeken op naam, datum, bedrag of nummer en aanvinken
    S-->>M: Lopende telling en waarschijnlijke posten voor het restbedrag
    M->>S: Losse regels toevoegen voor wat niet in de lijst staat
    S->>S: Per regel vergelijken met afgesproken bedrag
    alt Verschil boven tolerantie
        S-->>M: Afwijking tonen
        M->>S: Inkoopprijs aanpassen of factuur afkeuren
    end
    M->>S: Klaar voor goedkeuring
    Note over G: Alleen bij een afwijking boven de tolerantie een tweede persoon, anders keurt M zelf goed
    G->>S: Factuur goedkeuren
    S->>S: Termijnen met anker factuurdatum krijgen hun echte vervaldatum
    S->>S: Open termijnen van de gekoppelde inkoopposten vrijgeven tot het gefactureerde bedrag
    S-->>G: Termijnen staan klaar voor de betaalrun
```

> **Hoe vrijgeven werkt:** keurt iemand de factuur goed, dan geeft het systeem per gekoppelde inkooppost de oudste
> open termijnen vrij, tot het bedrag op de factuur. Een voorschotfactuur van € 300 geeft dus het voorschot vrij, de
> eindfactuur van € 700 het restant.

### 6.4 Voorschot zonder factuur

In de reisbranche sturen leveranciers vaak geen factuur voor het voorschot; ze verwachten het geld na de bevestiging.
Een medewerker kan een termijn dan **handmatig vrijgeven**. De eindfactuur toont later het volledige bedrag met
"reeds ontvangen voorschot" eraf. Die regel koppel je aan dezelfde inkooppost, zodat het totaal per inkooppost weer
klopt.

### 6.5 De tolerantie: welk verschil accepteert RDS zelf?

Een leverancier factureert bijna nooit precies wat in RDS staat: afronding, een paar euro toeristenbelasting die
anders is berekend, een bankkostje. Bij elk verschil van een paar cent zelf beslissen maakt het controleren een
kwelling; een verschil van € 20 wil je wél zien. De tolerantie is de grens: **tot hier accepteert RDS het verschil
zelf, daarboven beslist een mens.**

**Besloten:** de grens is **de kleinste van een vast bedrag en een percentage** van het afgesproken bedrag. Kleine
bedragen worden zo begrensd door het percentage, grote door het vaste bedrag.

| Soort grens | Probleem |
|---|---|
| Alleen een vast bedrag, bijvoorbeeld € 5 | Bij een kaartje van € 12 is € 5 bijna de helft: veel te ruim |
| Alleen een percentage, bijvoorbeeld 2% | Bij een villa van € 8.000 is 2% € 160: veel te ruim |
| **Beide, de kleinste geldt** | Past bij kleine én grote bedragen |

De grens ligt vast op **€ 5 en 2%**; het is geen instelling.

**Voorbeelden:**

| Afgesproken | Gefactureerd | Verschil | Grens | Uitkomst |
|---|---|---|---|---|
| € 240 | € 241 | € 1 | € 4,80 | ✅ Automatisch geaccepteerd |
| € 1.000 | € 1.004 | € 4 | € 5 | ✅ Automatisch geaccepteerd |
| € 1.000 | € 1.012 | € 12 | € 5 | ⚠️ Een mens beslist |
| € 60 | € 62 | € 2 | € 1,20 | ⚠️ Een mens beslist |
| € 1.000 | € 940 | −€ 60 | € 5 | ⚠️ Een mens beslist: is er een nacht weggevallen? |

Spelregels:

| Regel | Waarom |
|---|---|
| De grens geldt in **beide richtingen** | Een lagere factuur kan betekenen dat er iets ontbreekt of dat er nog een factuur komt |
| De grens geldt per **inkooppost** (het totaal van de factuurregels voor die post), niet per factuur | Anders vallen een te hoge en een te lage regel tegen elkaar weg |
| Bij een geaccepteerd verschil wordt de inkoopprijs het **gefactureerde bedrag**; het laatste open termijn schuift mee en de marge verandert mee | Je betaalt wat de leverancier vraagt, dus het afletteren met de bank klopt tot op de cent |
| Elk geaccepteerd verschil komt in het **logboek van prijswijzigingen** van de inkooppost: oud en nieuw bedrag, automatisch of door wie, wanneer, met de reden "aangepast op factuur" | Achteraf te verantwoorden |
| Een verschil boven de grens volgt het vier-ogenbesluit (§11.2) | Met twee of meer mensen beslist een tweede persoon |
| Prijswijzigingen op factuur worden per leverancier opgeteld (§12.2) | Een leverancier die op elke factuur € 4 te veel rekent, valt zo toch op |

```mermaid
flowchart TD
    A["Factuurregel gekoppeld aan inkooppost"] --> B["Verschil = gefactureerd min afgesproken"]
    B --> C{"Verschil binnen de kleinste van vast bedrag en percentage?"}
    C -->|"Ja"| D["Automatisch accepteren, inkoopprijs = gefactureerd, in logboek"]
    C -->|"Nee"| E{"Meer dan één goedkeurder?"}
    E -->|"Ja"| F["Tweede persoon beslist"]
    E -->|"Nee"| G["Medewerker beslist zelf"]
    F --> H{"Beslissing"}
    G --> H
    H -->|"Accepteren"| I["Inkoopprijs = gefactureerd, in logboek met naam"]
    H -->|"Afkeuren"| J["Factuur afgekeurd, terug naar leverancier"]
```

### 6.6 Wanneer een factuurregel tóch een inkooppost maakt

Er zijn drie uitzonderingen op "eerst de inkooppost". In alle drie maakt de medewerker bij het koppelen een inkooppost
aan **vanuit de factuurregel**; de regel is er meteen aan gekoppeld.

| Situatie | Voorbeeld | Wat er gebeurt |
|---|---|---|
| **Algemene kosten** op een verzamelfactuur | Administratiekosten € 15 | Een inkooppost zonder boeking, soort `ALGEMEEN` (§4.1) |
| **Iets extra's** dat niet was vastgelegd | Een extra bed, of een activiteit die ter plaatse is bijgeboekt | Een nieuwe inkooppost bij de juiste boeking (en eventueel regel of activiteit) |
| **Vergeten** vast te leggen | De boottocht is nooit als inkooppost ingevoerd | Hetzelfde als hierboven |

Zo'n inkooppost krijgt het kenmerk **"ontstaan uit factuur"**. RDS toont daarbij: "Er was geen afspraak om deze
factuurregel tegen te controleren." Het bedrag van de factuurregel wordt de inkoopprijs; de tolerantie (§6.5) speelt
dus geen rol. Bij twee of meer goedkeurders keurt een tweede persoon zo'n factuur goed, net als bij een afwijking
(§11.2).

De termijnen volgen het schema van de leverancier, of de vaste regel van 30 dagen na factuurdatum (§5.2).

### 6.7 E-facturen inlezen (later)

Het grootste handwerk bij facturen is het overnemen van kop en regels van de pdf. Een leverancier die een
**e-factuur** stuurt (UBL, het Europese standaardformaat), levert die gegevens al als data mee. RDS kan zo'n factuur
dan zelf inlezen: leverancier herkennen aan IBAN of naam, en kop en regels overnemen. Daarna koppelt RDS de regels
**automatisch**, in deze volgorde:

| # | RDS zoekt op | Wat er gebeurt |
|---|---|---|
| 1 | De **referentie van de leverancier**, en die past bij precies één open inkooppost | RDS koppelt zelf |
| 2 | **Ons boekingsnummer** in de omschrijving | RDS koppelt zelf als er bij die boeking precies één open post van deze leverancier is; anders een voorstel |
| 3 | **Datum en bedrag** (en naam, als die erin staat) | Voorstel |
| — | Niets gevonden | De medewerker vinkt aan of voegt een losse regel toe, zoals in §6.2 |

| | Pdf-factuur | E-factuur (UBL) |
|---|---|---|
| Kop invoeren | Medewerker neemt over van de pdf | RDS leest in |
| Kop en regels koppelen | Medewerker vinkt aan uit de verwachte posten (§6.2) | RDS koppelt automatisch waar mogelijk; de rest vinkt de medewerker aan |
| Controle en goedkeuren | Hetzelfde | Hetzelfde |

Dit hoort bij fase 4 (§17), naast de UBL-export naar de boekhouding. Facturen lezen uit een pdf (OCR) blijft buiten
scope (§19).

---

## 7. De betaalrun

### 7.1 Wat het is

> De betaalrun is er alleen voor organisaties die **betalen via RDS** hebben aangezet (§13.2). Anders betaalt de
> organisatie zelf vanuit haar pakket of bank, en houdt RDS alleen bij wat er betaald is.

Je betaalt niet elke termijn apart. Eén keer per week, of wanneer je wilt, verzamel je alles wat moet worden betaald.
Posten waardoor een boeking op rood komt in de dekking (de boeker heeft minder betaald dan wij voorschieten), zijn in
de run gemarkeerd (§12.4).

```mermaid
flowchart TD
    A["Medewerker start betaalrun, kiest 'betalen tot en met' datum"] --> B["Systeem zoekt termijnen: vrijgegeven en vervallen tot die datum"]
    B --> C["Per leverancier optellen, creditnota's verrekenen"]
    C --> D{"Saldo per leverancier positief?"}
    D -->|"Nee"| E["Leverancier overslaan, tegoed blijft staan"]
    D -->|"Ja"| F["Eén overboeking per leverancier"]
    F --> G["Medewerker controleert, haalt eventueel posten eruit"]
    G --> H["Goedkeuren: tweede medewerker, of zelf bij één persoon"]
    H --> I["Systeem maakt betaalbestand pain.001"]
    I --> J["Upload in bankomgeving en teken bij de bank"]
```

### 7.2 Voorbeeld van één overboeking

```
Villa Maslina — overboeking € 2.150 — IBAN HR12 3456 7890 1234 5678 9
  ├─ Boeking 2027-041, voorschot   € 300    ref. VM-118
  ├─ Boeking 2027-047, restant     € 1.400  ref. VM-123
  └─ Boeking 2027-052, voorschot   € 450    ref. VM-131
Omschrijving: "RDS betaalrun 14-06 ref VM-118 VM-123 VM-131"
```

De omschrijving van een overboeking mag maximaal 140 tekens zijn. Passen niet alle referenties erin, dan maakt het
systeem een **betaalspecificatie** (pdf of mail) die je naar de leverancier stuurt.

### 7.3 Van betaalrun tot bankafschrift

```mermaid
sequenceDiagram
    actor M as Medewerker
    actor G as Tweede medewerker
    participant S as Reisdossier
    participant B as Bank

    M->>S: Betaalrun maken tot en met 14-06
    S-->>M: Overzicht per leverancier
    M->>S: Controleren, posten eventueel weghalen
    Note over G: Bij één persoon keurt M zelf goed
    G->>S: Goedkeuren
    S->>S: Betaalbestand pain.001 maken, termijnen op In betaalrun
    M->>S: Bestand downloaden
    M->>B: Bestand uploaden in bankomgeving
    M->>B: Ondertekenen met bankpas of app
    B->>B: Overboekingen uitvoeren
    Note over B: Een of meer dagen later
    M->>B: Bankafschrift camt.053 downloaden
    M->>S: Bankafschrift uploaden
    S->>S: Afschrijvingen koppelen via betaalkenmerk
    S-->>M: Betaald: 5 van 5 overboekingen
```

Elke overboeking krijgt een uniek **betaalkenmerk** (in het bestand heet dat *EndToEndId*). De bank zet dat kenmerk
terug in het afschrift. Daardoor kan het systeem de afschrijving foutloos aan de juiste overboeking koppelen.

> **Waarom niet direct vanuit het reisdossier betalen?** Met een bestand blijft het ondertekenen bij de bank. Zelfs
> als iemand in het reisdossier inbreekt, kan hij geen geld overmaken. Een koppeling met de bank (fase 4, §17) kan
> later, maar ook dan teken je in de bank-app.

### 7.4 Statussen van een betaalrun en een overboeking

```mermaid
stateDiagram-v2
    [*] --> Concept
    Concept --> Goedgekeurd: tweede medewerker keurt goed
    Concept --> Geannuleerd
    Goedgekeurd --> BestandGemaakt: pain.001 gemaakt
    BestandGemaakt --> Afgerond: alle overboekingen op afschrift gevonden
    BestandGemaakt --> Geannuleerd: niet bij de bank ingediend
    Afgerond --> [*]
    Geannuleerd --> [*]
```

| Status overboeking | Betekenis |
|---|---|
| Klaargezet | Zit in een betaalrun |
| Verstuurd | Het bestand is gemaakt en (vermoedelijk) bij de bank ingediend |
| Betaald | Gevonden op het bankafschrift |
| Mislukt | De bank heeft hem geweigerd of teruggestort (bijvoorbeeld een fout IBAN). De termijnen gaan terug naar *vrijgegeven*. |

### 7.5 Het betaalbestand

Het betaalbestand (pain.001) is een Europese standaard, maar er bestaan meerdere versies. De bank moet de versie
begrijpen die RDS maakt, anders weigert ze het bestand. Omdat RDS voor veel organisaties bij veel banken werkt, moet de
keuze voor vrijwel iedereen werken.

| Versie | Wat het is | Stand |
|---|---|---|
| **pain.001.001.03** | De oude versie, uit 2009 | Wordt nog door veel banken aangenomen, maar is aan het uitfaseren |
| **pain.001.001.09** | De nieuwe versie, uit 2019; de Europese betaalorganisatie (EPC) is ernaartoe overgestapt | Wordt door de grote Europese banken ondersteund; de richting voor de komende jaren |

**Besloten:**

- RDS maakt **alleen versie 09**. Er is geen keuze.
- Neemt een bank van een organisatie versie 09 (nog) niet aan, dan lossen we dat op als het zich voordoet.

Daarnaast liggen deze punten vast:

| Punt | Wat er speelt | Besluit |
|---|---|---|
| **Losse afschrijvingen** | De bank kan een hele betaalrun als één bedrag afschrijven. Dan kan RDS de overboekingen niet afzonderlijk afletteren. | Altijd **losse afschrijvingen** (in het bestand: `BtchBookg = false`), zodat elke overboeking met haar betaalkenmerk op het afschrift staat |
| **Bijzondere tekens** | Het Europese betaalverkeer accepteert alleen een beperkte tekenset. "Kuća Maslina" of "Đurđević" kan een bank laten weigeren. | RDS zet tekens in het betaalbestand automatisch om: č/ć → c, š → s, ž → z, đ → d, enzovoort. In RDS zelf blijft de naam ongewijzigd. De controle van naam en IBAN bij de bank (§11.3) kan daardoor iets minder zeker zijn. |
| **Adres van de leverancier** | Binnen Europa is een adres meestal niet verplicht. Wie het meestuurt, moet het (deels) gestructureerd aanleveren: straat, postcode en plaats in aparte velden. | Alleen meesturen als het gestructureerd in `supplier_address` staat; anders weglaten |
| **Rekening van de organisatie** | Het bestand vermeldt van welke rekening wordt betaald | De organisatie legt haar betaalrekening(en) vast: IBAN, BIC en naam. Per betaalrun kies je er één. |
| **Land van de ontvanger** | Een SEPA-overboeking kan alleen naar een bank in het SEPA-gebied (EU, EER, Zwitserland, VK, enkele kleine staten en sinds 2025 enkele Balkanlanden). Een geldig IBAN uit bijvoorbeeld Turkije of Servië keurt de bank af. | RDS kijkt naar de landcode van het IBAN. Valt die buiten het SEPA-gebied, dan blijft de leverancier buiten de betaalrun met de reden *IBAN buiten het SEPA-gebied: zelf betalen*. De lijst staat vast in de code (`SepaCountries`) en wordt aangevuld als een land toetreedt. |
| **Uitvoeringsdatum** | De datum waarop de bank moet betalen | Standaard de eerstvolgende werkdag; een latere datum kan |
| **Directe overboeking** (binnen 10 seconden) | Europese banken moeten dat sinds 2025 aanbieden tegen dezelfde prijs | Voorlopig niet: een betaalrun hoeft niet binnen seconden aan te komen. Later eventueel als optie. |
| **Testen** | Banken hebben elk kleine eigen eisen bovenop de standaard | Vóór de livegang het bestand laten testen bij de banken van de eerste organisaties, via hun testomgeving of validatie |

### 7.6 Leveranciers buiten de euro

Voor Kroatië is het eenvoudig: daar is de euro sinds 2023 de munt. Maar organisaties verkopen ook reizen naar landen
met een andere munt, zoals Turkije, Zwitserland, het Verenigd Koninkrijk of de Verenigde Staten.

| Probleem | Uitleg | Voorbeeld |
|---|---|---|
| **Koersrisico** | De boeker betaalt in euro's, de leverancier wil lira. Tussen bevestigen en betalen verandert de koers, en daarmee je marge. | Hotel kost 30.000 lira: bij bevestigen € 800, bij betalen € 850 |
| **Geen SEPA** | SEPA en de betaalrun werken alleen in euro's. Een betaling in een andere munt is een internationale overboeking: duurder, langzamer, en elke bank doet het anders. | |
| **Twee bedragen** | Het bedrag in de munt van de leverancier (de factuur) en het bedrag in euro's (wat er van je rekening gaat) | Factuur 30.000 lira, afschrift € 851,20 |

**Besloten: RDS kent alleen euro's; de bank rekent om.** Echte ondersteuning voor meerdere munten komt er pas als een
organisatie daarom vraagt (§19).

| Moment | Wat er in RDS staat |
|---|---|
| Bevestigen | Een **geschatte** inkoopprijs in euro's, met de koers van vandaag. Het bedrag in de vreemde munt staat in de omschrijving, bijvoorbeeld "30.000 TRY". RDS toont dat het een schatting is. |
| Betalen | **Buiten de betaalrun**: in de bankomgeving of via een betaaldienst voor internationale overboekingen. Daarna zet je de betaling in RDS op *betaald* met het **echte eurobedrag** van het afschrift. |
| Na betaling | De inkoopprijs wordt dat echte eurobedrag; het laatste open termijn en de marge veranderen mee |

Spelregels:

| Regel | Waarom |
|---|---|
| Een leverancier heeft het kenmerk **"betaalt niet in euro"** | RDS houdt zijn termijnen automatisch buiten de betaalrun en toont bij bevestigen dat het bedrag een schatting is |
| De **tolerantie** (§6.5) geldt hier niet | Een verschil door de koers is geen fout van de leverancier |
| De aanpassing komt in het **logboek van prijswijzigingen**, met de reden "aangepast op betaald bedrag" | Achteraf zie je waarom de inkoopprijs veranderde |
| De factuurcontrole gaat in euro's, niet in de vreemde munt | Gevolg van deze eenvoudige aanpak; de medewerker vergelijkt het bedrag in de vreemde munt zelf met de omschrijving |
| De verkoopkant blijft altijd in euro's | De boeker betaalt via Mollie in euro's |

Het datamodel laat echte meerdere munten later toe: er komen dan een kolom voor de munt en een voor het bedrag in die
munt bij. Bestaande gegevens hoeven daarvoor niet om, want die zijn allemaal in euro's.

---

## 8. Direct gekocht

Bij een directe aankoop is het geld al weg. Je legt achteraf vast wat je hebt betaald.

```mermaid
sequenceDiagram
    actor M as Medewerker
    participant W as Webshop museum
    participant S as Reisdossier

    M->>W: 4 kaartjes kopen, betalen met zakelijke creditcard
    W-->>M: Orderbevestiging en e-tickets
    M->>S: Inkooppost: direct gekocht, € 60, creditcard
    M->>S: Bon of orderbevestiging uploaden
    S->>S: Eén termijn van € 60, meteen betaald
    Note over S: Komt niet in de betaalrun
    Note over M,S: Later: creditcardoverzicht afletteren, fase 3
```

| Betaalwijze | Bewijs | Later afletteren met |
|---|---|---|
| Creditcard | Bon / orderbevestiging | Creditcardoverzicht |
| iDEAL / pin | Bon / orderbevestiging | Bankafschrift |
| Contant (kas) | Bon | Kasboek (buiten scope) |
| Voorgeschoten door medewerker | Bon | Declaratie aan de medewerker (buiten scope, §19) |

**Kaartjes in bulk.** Koop je 40 kaartjes in één keer en verdeel je ze over 12 boekingen, dan maak je één betaling
die over 12 inkoopposten wordt verdeeld. Elke boeking krijgt zo zijn eigen deel van de kosten.

Hoe het bedrag verdeeld wordt, beslist de organisatie zelf, **per aankoop**, op het moment van verdelen. Het is
geen instelling. RDS biedt twee hulpjes en laat elk bedrag aanpassen:

| Hulpje | Voorbeeld: 40 kaartjes voor € 600 |
|---|---|
| **Per stuk**: totaal gedeeld door het aantal kaartjes, maal het aantal per boeking | Een boeking met 4 kaartjes krijgt € 60 |
| **Gelijk over de boekingen** | Elke boeking krijgt € 50 |
| **Zelf invullen** | De medewerker typt per boeking een bedrag |

De enige regel: de verdeelde bedragen zijn samen precies het betaalde bedrag. Het laatste bedrag vangt de afronding
op.

---

## 9. Afletteren met het bankafschrift

> **In gewone woorden:** afletteren is het vinkje zetten. "Deze afschrijving van € 2.150 op 15 juni is onze
> overboeking aan Villa Maslina." Pas daarna geldt een termijn als betaald.

| Wat het systeem vindt op het afschrift | Wat er gebeurt |
|---|---|
| Afschrijving met een bekend betaalkenmerk | Automatisch gekoppeld, overboeking op *betaald* |
| Terugboeking met een bekend betaalkenmerk | Overboeking op *mislukt*, termijnen terug naar *vrijgegeven*, melding aan de medewerker |
| Afschrijving zonder bekend kenmerk | Staat in de lijst "nog te koppelen"; een medewerker koppelt hem of markeert hem als "hoort niet bij het reisdossier" |
| Bijschrijving (geld binnen) | Genegeerd: ontvangsten van boekers lopen via Mollie |

Staat *betalen via RDS* uit, dan hebben de betalingen geen betaalkenmerk van RDS. Het systeem doet dan een voorstel op
basis van IBAN, bedrag en factuurnummer in de omschrijving, en een medewerker bevestigt (§13.2).

Tot fase 3 (§17) kan een medewerker een overboeking ook handmatig op *betaald* zetten. Het systeem legt dan vast wie
dat deed en wanneer.

---

## 10. Wijzigingen en annuleringen

| Situatie | Wat er gebeurt met de inkoop |
|---|---|
| Inkoopprijs omhoog of omlaag na bevestiging | Alleen **open** termijnen veranderen; het verschil komt in het laatste open termijn. Betaalde termijnen blijven zoals ze zijn. |
| Prijswijziging terwijl alles al betaald is | Er komt een extra termijn (bijbetalen) of een tegoed (terugkrijgen). |
| Datums van de reis schuiven | Vervaldatums van open termijnen worden opnieuw berekend. |
| Annulering, niets betaald | Open termijnen *vervallen*. Rekent de leverancier annuleringskosten, dan komt er een termijn "annuleringskosten". |
| Annulering, voorschot al betaald | Krijgen we geld terug, dan wordt het een **tegoed**: een negatief termijn. De volgende betaalrun aan die leverancier wordt daarmee verlaagd. Of de leverancier maakt het terug over (dan afletteren als bijschrijving). |
| Verkoopprijs voor de boeker | Verandert **nooit vanzelf** door een inkoopwijziging. Dat is altijd een bewuste keuze van een medewerker. |

Elke wijziging van een inkoopprijs komt in het **logboek van prijswijzigingen** van de inkooppost: oud bedrag, nieuw
bedrag, wie (of "automatisch"), wanneer, en de reden in gewone woorden:

| Reden | Wanneer |
|---|---|
| Aangepast op factuur | Een factuur wijkt af en het verschil is geaccepteerd (§6.5) |
| Aangepast op betaald bedrag | Leverancier buiten de euro: het echte eurobedrag van het afschrift (§7.6) |
| Handmatig aangepast | Een medewerker wijzigt de prijs, bijvoorbeeld na een nieuwe afspraak met de leverancier |

---

## 11. Rechten en beveiliging

### 11.1 Nieuwe authorities

Zichtbaarheid in de frontend gaat op authorities, niet op rollen (zoals overal in het reisdossier).

| Authority | Mag | Vereist ook |
|---|---|---|
| `PURCHASE_READ` | Inkoopposten, inkoopprijzen en marge zien | `BOOKING_READ` |
| `PURCHASE_CREATE` / `PURCHASE_UPDATE` / `PURCHASE_DELETE` | Inkoopposten en termijnen beheren, directe aankopen vastleggen, termijn handmatig vrijgeven | `PURCHASE_READ` |
| `PURCHASE_INVOICE_READ` | Inkoopfacturen zien | `PURCHASE_READ` |
| `PURCHASE_INVOICE_CREATE` / `PURCHASE_INVOICE_UPDATE` | Facturen invoeren en koppelen | `PURCHASE_INVOICE_READ` |
| `PURCHASE_INVOICE_APPROVE` | Facturen goedkeuren | `PURCHASE_INVOICE_READ` |
| `SUPPLIER_PAYMENT_READ` | Betaalruns en overboekingen zien | `PURCHASE_READ` |
| `SUPPLIER_PAYMENT_CREATE` | Betaalrun maken, bankafschrift uploaden | `SUPPLIER_PAYMENT_READ` |
| `SUPPLIER_PAYMENT_APPROVE` | Betaalrun goedkeuren | `SUPPLIER_PAYMENT_READ` |
| `SUPPLIER_BANK_UPDATE` | Bankgegevens van een leverancier wijzigen | `SUPPLIER_UPDATE` |
| `ACCOUNTING_EXPORT_READ` | Exports zien en opnieuw downloaden | `PURCHASE_READ` |
| `ACCOUNTING_EXPORT_CREATE` | Een export naar de boekhouding maken | `ACCOUNTING_EXPORT_READ` |

De twee instellingen (*betalen via RDS* en de betaalrekeningen, §13.5) vallen onder de bestaande
`ORGANIZATION_SETTINGS_UPDATE`.

Voorstel voor de standaardrollen:

| Rol | Krijgt |
|---|---|
| ADMIN | Alles (platform) |
| MANAGER | Alles hierboven binnen de eigen organisatie |
| EMPLOYEE | Lezen, inkoopposten en facturen vastleggen; **niet** goedkeuren en geen bankgegevens wijzigen |

### 11.2 Vier ogen

Bij een gevoelige handeling keurt iemand anders goed dan degene die hem klaarzet. Dat beschermt tegen
**vergissingen** (verkeerd bedrag, dubbel betalen) en **fraude** (een nep-factuur of een "nieuw" IBAN).

RDS wordt gebruikt door organisaties van elke omvang; een kleine reisorganisatie heeft soms maar één medewerker.
Verplicht vier ogen zou RDS voor haar onbruikbaar maken, en helemaal niets is voor het IBAN te riskant. Daarom
**besloten:** per handeling een passende maatregel, afhankelijk van hoeveel mensen er zijn.

| Handeling | Hoe ernstig | Twee of meer mensen met het goedkeuringsrecht | Eén persoon |
|---|---|---|---|
| **IBAN wijzigen** | Hoog: alle volgende betalingen gaan naar de oplichter | Altijd een tweede persoon, plus het vinkje "telefonisch gecontroleerd" (§11.3) | Het vinkje "telefonisch gecontroleerd", een **wachttijd van 24 uur** en een melding per mail (§11.3) |
| **Betaalrun goedkeuren** | Middel: de bank is nog een laatste controle | Altijd een tweede persoon: niet door degene die de run maakte | Zelf. Kan de bank zelf twee handtekeningen vereisen, dan is dat de tweede controle. |
| **Factuur goedkeuren** | Laag tot middel: de koppeling met de afspraak en de tolerantie vangen al veel af | Alleen bij een **afwijking** boven de tolerantie (§6.5) of een regel zonder afspraak (§6.6): niet door degene die de factuur invoerde | Zelf; de controle tegen de afspraak blijft |

Spelregels:

| Regel | Uitleg |
|---|---|
| RDS bepaalt zelf de kolom | RDS telt de actieve gebruikers met het goedkeuringsrecht (`SUPPLIER_BANK_UPDATE`, `SUPPLIER_PAYMENT_APPROVE` of `PURCHASE_INVOICE_APPROVE`). Bij één persoon geldt automatisch de rechterkolom; je hoeft niets in te stellen. |
| Altijd vastleggen wie wat deed | Met of zonder vier ogen: RDS bewaart wie iets klaarzette en wie het goedkeurde, met datum en tijd |
| Komt er een tweede persoon bij | Vanaf dat moment gelden de regels uit de middelste kolom; wat al goedgekeurd was, blijft goedgekeurd |

```mermaid
flowchart TD
    A["Gevoelige handeling klaargezet"] --> B{"Meer dan één actieve gebruiker met het goedkeuringsrecht?"}
    B -->|"Ja"| C{"Welke handeling?"}
    C -->|"IBAN"| D["Tweede persoon keurt goed"]
    C -->|"Betaalrun"| D
    C -->|"Factuur"| F{"Afwijking boven de tolerantie, of regel zonder afspraak?"}
    F -->|"Ja"| D
    F -->|"Nee"| G["Zelf goedkeuren"]
    B -->|"Nee"| H{"IBAN?"}
    H -->|"Ja"| I["Zelf goedkeuren, 24 uur wachttijd en mailmelding"]
    H -->|"Nee"| G
```

### 11.3 Factuurfraude: het IBAN

De bekendste fraude is een "nieuwe" factuur of mail met een ander rekeningnummer. Daarom:

- Een IBAN wordt **nooit** van een factuur overgenomen; alleen via het leveranciersscherm.
- Bij elke IBAN-wijziging is het vinkje **"telefonisch gecontroleerd bij de leverancier, op het telefoonnummer dat al
  bekend was"** verplicht. Het telefoonnummer staat sinds V30 bij de leverancier. Een nummer uit de mail of van de
  factuur telt niet: dat kan van de oplichter zijn. Terugbellen op een bekend nummer is wat banken zelf adviseren.
- Een IBAN-wijziging wordt gelogd (oud, nieuw, wie, wanneer, telefonisch gecontroleerd door wie) en geldt pas na
  goedkeuring (§11.2).
- Bij één persoon geldt een **wachttijd van 24 uur**: pas daarna kan het nieuwe IBAN in een betaalrun. Tegelijk gaat er
  een mail naar het e-mailadres van de gebruiker. Een indringer die het account heeft overgenomen, valt zo eerder op.
- De betaalrun toont een waarschuwing bij een leverancier waarvan het IBAN in de laatste 30 dagen is gewijzigd.
- Elke overboeking bewaart het IBAN en de tenaamstelling **zoals ze op dat moment waren** (snapshot).
- Banken controleren sinds oktober 2025 of naam en IBAN bij elkaar passen. Leg daarom de **exacte tenaamstelling**
  vast, niet de handelsnaam.

### 11.4 Niets naar de boeker

Inkoopposten, inkoopprijzen, marge, facturen en betalingen aan leveranciers komen **nooit** in de API van het
boekerportaal. Ze staan in eigen tabellen en DTO's, en elke endpoint vereist een `PURCHASE_*`- of
`SUPPLIER_PAYMENT_*`-authority. Tenant-filtering geldt zoals overal.

---

## 12. Klopt het? Het controle-overzicht

Dit is het overzicht waarmee je achteraf kunt verantwoorden dat bedragen kloppen, zonder boekhouder te zijn.

### 12.1 Per boeking

**Voorbeeld:** boeking 2027-041, familie Jansen.

| Onderdeel | Verkoop | Inkoopwijze | Inkoop afgesproken | Gefactureerd | Betaald aan leverancier | Marge (vóór btw) |
|---|---|---|---|---|---|---|
| Villa Maslina 15–22 juni | € 1.400 | Op rekening | € 1.000 | € 1.000 | € 1.000 | € 400 |
| Boottocht 17 juni | € 320 | Op rekening | € 240 | € 240 | € 0 (vervalt 30-06) | € 80 |
| Museumbezoek 18 juni | € 80 | Direct gekocht | € 60 | n.v.t. (bon) | € 60 | € 20 |
| Wandeling op eigen gelegenheid | € 0 | Geen inkoop | € 0 | n.v.t. | n.v.t. | € 0 |
| **Totaal** | **€ 1.800** | | **€ 1.300** | | **€ 1.060** | **€ 500 (27,8%)** |

Daaronder vier stoplichten:

| Controle | Vraag | Hier |
|---|---|---|
| Boeker | Heeft de boeker alles betaald? (Mollie: betaald ten opzichte van totaal) | 🟢 € 1.800 van € 1.800 |
| Facturen | Is er voor elke post op rekening een factuur, en klopt die met de afspraak? | 🟢 2 van 2, geen verschillen |
| Leveranciers | Is alles betaald wat betaald moet worden? | 🟠 € 240 open, nog niet vervallen |
| Dekking | Heeft de boeker minstens zoveel betaald als wij aan leveranciers hebben betaald? (§12.4) | 🟢 € 1.800 ontvangen, € 1.060 betaald |

```mermaid
flowchart TD
    A["Per inkooppost van de boeking"] --> B{"Inkoopwijze?"}
    B -->|"Geen inkoop"| OK["Afgehandeld"]
    B -->|"Direct gekocht"| C{"Bon aanwezig?"}
    C -->|"Ja"| OK
    C -->|"Nee"| W["Oranje: bon ontbreekt"]
    B -->|"Op rekening"| D{"Alle termijnen betaald?"}
    D -->|"Ja"| E{"Gefactureerd = afgesproken?"}
    E -->|"Ja"| OK
    E -->|"Nee"| R["Rood: verschil factuur"]
    D -->|"Nee"| F{"Termijn over de vervaldatum?"}
    F -->|"Ja"| R2["Rood: te laat"]
    F -->|"Nee"| W2["Oranje: nog open, op tijd"]
```

### 12.2 Per leverancier

| Leverancier | Afgesproken (lopende boekingen) | Gefactureerd | Betaald | Nog te betalen | Waarvan te laat | Aangepast op factuur deze periode |
|---|---|---|---|---|---|---|
| Villa Maslina | € 12.400 | € 8.100 | € 7.650 | € 4.750 | € 0 | +€ 3 (2×) |
| Plavi Tours | € 3.180 | € 1.015 | € 0 | € 3.180 | € 1.015 | +€ 36 (9×) ⚠️ |

De laatste kolom telt de prijswijzigingen met de reden "aangepast op factuur" (§6.5, §10). Veel kleine verschillen in
dezelfde richting zijn een signaal om met de leverancier te praten.

### 12.3 Per periode (maand of kwartaal)

| | Juni 2027 |
|---|---|
| Verkocht (boekingen met vertrek in juni) | € 84.200 |
| Ontvangen van boekers (Mollie) | € 81.900 |
| Ingekocht (afgesproken) | € 61.300 |
| Betaald aan leveranciers | € 55.700 |
| Marge (vóór btw) | € 22.900 (27,2%) |

Dit overzicht gaat ook mee in de export naar de boekhouding (§13.4). De boekhouder heeft het nodig voor de
**btw-margeregeling voor reisbureaus**: daarbij betaal je btw over de marge per reis, dus moet je per reis de inkoop
kunnen laten zien. Hoe de berekening precies moet, bepaalt de boekhouder.

### 12.5 Btw: alle bedragen inclusief, geen btw-velden

**Besloten:** RDS legt **geen btw** vast. Elk bedrag in RDS is **inclusief btw**: wat je afspreekt, wat de leverancier
vraagt en wat je betaalt.

| RDS gebruikt bedragen voor | Welk bedrag daarvoor nodig is |
|---|---|
| Controleren of de factuur klopt met de afspraak | Wat de leverancier vraagt: inclusief btw |
| Betalen en afletteren met de bank | Wat er van je rekening gaat: inclusief btw |
| Dekking (§12.4) | Geld dat binnenkomt en uitgaat: inclusief btw |
| Marge per boeking | Wat je ontvangt min wat je betaalt: inclusief btw |

Waarom dat klopt en genoeg is:

| Reden | Uitleg |
|---|---|
| RDS doet niets met de btw zelf | De btw is alleen van belang voor de boekhouder |
| Btw op ingekochte reisdiensten is meestal geen voordeel | Bij de margeregeling voor reisbureaus vraag je die niet terug, en buitenlandse btw (zoals Kroatische PDV) ook niet. Het bedrag inclusief btw is voor de organisatie de kostprijs. |
| De boekhouder heeft de pdf | De pdf van elke factuur gaat mee in de export (§13.4); daar staat de btw op |
| Later komt de btw vanzelf mee | Een UBL-factuur (fase 4) bevat de btw al, zonder dat iemand hem in RDS invoert |

De marge in RDS heet daarom **marge (vóór btw)**, met de uitleg: "Over deze marge betaalt de organisatie nog btw
volgens de margeregeling; dat rekent de boekhouder uit."

| | Bedrag |
|---|---|
| Verkocht aan de boeker | € 1.800 |
| Ingekocht, inclusief btw van de leveranciers | € 1.300 |
| **Marge (vóór btw)** | **€ 500** |
| *Btw over de marge* | *Rekent de boekhouder uit* |

### 12.4 Dekking: een leverancier betalen vóórdat de boeker heeft betaald

**Het risico.** Je betaalt een leverancier een voorschot, maar de boeker heeft zelf nog niets betaald. Haakt de
boeker af, dan ben je dat geld mogelijk kwijt: je hebt het voorgeschoten uit je eigen kas.

**Het juiste moment.** De verplichting ontstaat al wanneer de **leverancier de boeking bevestigt**. Vanaf dan moet je
volgens zijn voorwaarden meestal betalen, of de boeker nu betaald heeft of niet. Een harde blokkade in de betaalrun
komt dus te laat en levert alleen gedoe met de leverancier op.

| Moment | Wat je dan nog kunt doen |
|---|---|
| **Bevestigen bij de leverancier** | Wachten met bevestigen tot de boeker het voorschot heeft betaald, of bewust het risico nemen |
| Betalen in de betaalrun | Weinig meer: de afspraak staat al |

**De dekking per boeking** vergelijkt wat de boeker heeft betaald met wat wij aan leveranciers hebben betaald of
moeten betalen.

| Boeking | Ontvangen van boeker | Betaald aan leveranciers | Bevestigd maar nog open | Dekking |
|---|---|---|---|---|
| 2027-041 Jansen | € 540 | € 300 | € 940 | 🟢 Ontvangen is meer dan betaald |
| 2027-047 De Vries | € 0 | € 0 | € 1.880 | 🟠 Bevestigd, nog niets ontvangen |
| 2027-052 Bakker | € 0 | € 450 | € 1.050 | 🔴 Al betaald, nog niets ontvangen |

| Kleur | Betekenis |
|---|---|
| 🟢 Groen | Ontvangen van de boeker ≥ betaald aan leveranciers |
| 🟠 Oranje | Nog niets voorgeschoten, maar er staan bevestigde inkoopposten open terwijl de boeker minder heeft betaald dan die posten |
| 🔴 Rood | Betaald aan leveranciers > ontvangen van de boeker: we schieten geld voor |

**Besluit: waarschuwen op twee momenten, nooit blokkeren.**

| Moment | Wat RDS doet |
|---|---|
| **Bij bevestigen** van een inkooppost | Heeft de boeker minder betaald dan de leveranciers na deze bevestiging zouden krijgen, dan meldt RDS: "De boeker heeft nog geen voorschot betaald. Toch bevestigen?" |
| **In de betaalrun** | Posten waardoor de dekking van een boeking rood wordt, zijn gemarkeerd. Je kunt ze meenemen of eruit halen. |

Het is altijd een gewone waarschuwing: één klik om door te gaan. RDS legt vast wie doorging en wanneer. Een harde blokkade is er bewust niet: de afspraak met de leverancier staat op dat moment al vast, en de medewerker kent
de boeker vaak beter dan het systeem.

```mermaid
flowchart TD
    A["Medewerker bevestigt inkooppost"] --> B{"Ontvangen van boeker minder dan betaald plus deze post?"}
    B -->|"Nee"| OK["Bevestigd, termijnen gemaakt"]
    B -->|"Ja"| D["Melding: boeker heeft nog niet betaald"]
    D --> F{"Toch bevestigen?"}
    F -->|"Ja"| OK
    F -->|"Nee"| G["Niet bevestigd: eerst voorschot boeker afwachten"]
```

---

## 13. RDS en de boekhouding

RDS wordt gebruikt door veel reisorganisaties, en elke organisatie kiest **zelf** haar boekhouder en boekhoudpakket.
RDS is daarom **geen boekhoudpakket** en kiest ook geen pakket. RDS handelt alles af wat met de **reis** te maken
heeft, geeft inzage in wat er binnenkomt en uitgaat, en draagt de gegevens daarna **pakket-onafhankelijk** over.

### 13.1 De grens

| In RDS | Overdracht (generiek) | Niet in RDS |
|---|---|---|
| Verkoop per boeking, ontvangsten van de boeker (Mollie) | Export per periode: overzichten plus de bijbehorende pdf's (§13.4) | De boekhouding zelf: dat doet de boekhouder in zijn eigen pakket |
| Inkoopposten, afspraken met leveranciers, termijnen | Bankbestanden in Europese standaardformaten (pain.001, camt.053) | De keuze van een boekhoudpakket |
| Inkoopfacturen invoeren, aan boekingen koppelen en controleren | | Een koppeling die alleen voor pakket X werkt, in de kern van RDS |
| Betaalrun en afletteren, als de organisatie dat wil (§13.2) | | |
| Inzage: verkocht, ontvangen, ingekocht, betaald, marge (§12) | | |

> **In gewone woorden:** RDS weet *waarom* geld binnenkomt of uitgaat (welke boeking, welke leverancier, welke
> afspraak). Het boekhoudpakket weet *hoe* je dat boekt. RDS geeft het "waarom" mee, zodat de boekhouder het "hoe"
> niet hoeft uit te zoeken.

De overdracht werkt als een **stopcontact**: RDS heeft één vaste aansluiting, en daar passen verschillende stekkers
op. De eerste stekker is een generieke export die elke boekhouder kan inlezen. Een directe koppeling met een
specifiek pakket kan later als losse stekker worden toegevoegd, zonder dat de kern van RDS verandert.

```mermaid
flowchart LR
    subgraph rds["RDS"]
        K["Inkoop, verkoop, betalingen per boeking"] --> A["Aansluiting boekhouding"]
    end
    A --> S1["Stekker 1: generieke export, CSV + pdf, later UBL"]
    A -.-> S2["Later: koppeling pakket X"]
    A -.-> S3["Later: koppeling pakket Y"]
    S1 --> P["Elk boekhoudpakket, via import door de boekhouder"]
    S2 -.-> PX["Pakket X"]
    S3 -.-> PY["Pakket Y"]
```

Zolang er alleen de generieke export is, valt er niets te kiezen. Pas als er een tweede stekker komt, kiest een
organisatie welke ze gebruikt.

### 13.2 Betalen via RDS: een keuze per organisatie

De ene boekhouder wil dat RDS de betaalrun doet, de andere betaalt liever zelf vanuit het boekhoudpakket. Daarom is
**betalen via RDS** een instelling per organisatie. Die wordt bepaald bij het **inrichten** van de organisatie en
staat standaard **aan**. Zolang er nog geen betaalrekening is vastgelegd, toont de betaalrun: "Leg eerst een
betaalrekening vast" (§7.5).

| | Betalen via RDS: aan | Betalen via RDS: uit |
|---|---|---|
| Inkoopposten, termijnen, facturen koppelen | Ja | Ja |
| Betaalrun en pain.001 (§7) | Ja | Nee: de schermen zijn verborgen |
| Wie betaalt | RDS maakt het bestand, de organisatie tekent bij de bank | De boekhouder of de organisatie, vanuit pakket of bank |
| Hoe weet RDS dat er betaald is | Bankafschrift via het betaalkenmerk, of handmatig | Bankafschrift: RDS herkent de betaling aan IBAN, bedrag en factuurnummer in de omschrijving (minder zeker, een medewerker bevestigt). Of handmatig. |
| Controle-overzicht (§12) | Volledig | Volledig |

In beide gevallen weet je in RDS per boeking of de leveranciers betaald zijn.

### 13.3 Soorten: waar een bedrag voor is

RDS kent een **vaste lijst soorten**. Die ligt in de code vast, net als de lijst met diëten. Elke inkooppost en elk
verkoopbedrag krijgt automatisch een soort; een medewerker kan die bij een inkooppost aanpassen. De soort zegt alleen
waar een bedrag voor is. Ze gaat mee in de export, zodat de boekhouder dat ook ziet.

| Soort | Inkoop | Verkoop | Wordt automatisch gekozen bij |
|---|---|---|---|
| `ACCOMMODATIE` | ✔ | ✔ | Boekingsregel |
| `TOUR` | ✔ | ✔ | Activiteit van het type TOUR |
| `EXCURSIE` | ✔ | ✔ | Activiteit van het type EXCURSIE |
| `TICKET` | ✔ | ✔ | Activiteit van het type TICKET |
| `TRANSFER` | ✔ | ✔ | Activiteit van het type TRANSFER, of een transfer voor de hele boeking |
| `TOERISTENBELASTING` | ✔ | ✔ | Handmatig |
| `ALGEMEEN` | ✔ | | Kosten zonder boeking, zoals administratiekosten op een verzamelfactuur |

### 13.4 De generieke export

De boekhouder (of een medewerker) maakt per periode een export. Standaard bevat die alles wat **nog niet eerder is
geëxporteerd**.

| Onderdeel | Per regel | Bijlagen |
|---|---|---|
| Inkoopfacturen | Leverancier (naam en IBAN), factuurnummer, datums, bedrag inclusief btw, per factuurregel de soort en het boekingsnummer | Pdf van de factuur (met de btw) |
| Directe aankopen | Datum, verkoper, bedrag, betaalwijze, soort, boekingsnummer | Bon |
| Betalingen aan leveranciers | Datum, leverancier, bedrag, IBAN, betaalkenmerk, welke facturen of termijnen | — |
| Verkoop per boeking | Boekingsnummer, boeker, reisdatums, bedrag per soort | — |
| Ontvangsten van boekers | Datum, boekingsnummer, bedrag, Mollie-kenmerk | — |
| Marge per reis | Verkoop, inkoop, marge vóór btw (§12.3) | — |
| Prijswijzigingen | Inkooppost, oud en nieuw bedrag, reden, wanneer (§10) | — |

Formaten:

| Formaat | Wanneer | Waarom |
|---|---|---|
| **CSV + pdf's in één zip** | Vanaf de eerste versie (fase 3) | Elk pakket en elke boekhouder kan CSV inlezen of in een spreadsheet openen |
| **UBL** per inkoopfactuur | Later | Het Europese standaardformaat voor e-facturen; veel pakketten lezen het direct in als inkoopfactuur, met de pdf erin |

```mermaid
sequenceDiagram
    actor H as Boekhouder of medewerker
    participant R as RDS
    participant P as Boekhoudpakket

    H->>R: Export maken voor juni
    R->>R: Alles verzamelen dat nog niet geëxporteerd is
    R-->>H: Zip met CSV-bestanden en pdf's
    R->>R: Onderdelen markeren als geëxporteerd
    H->>P: Importeren of overnemen
    Note over R: Wijzigt later iets dat al geëxporteerd is
    R-->>H: Melding: gewijzigd na export, komt mee in de volgende export als correctie
```

Elke export wordt bewaard. Je kunt hem opnieuw downloaden, en je ziet per factuur of betaling in welke export hij zat.

### 13.5 Vaste regels en de twee instellingen

**Uitgangspunt:** RDS werkt met één verstandige vaste regel. Een instelling per organisatie komt er alleen als
organisaties echt anders werken én het zonder instelling niet kan. Geen "instelling voor alles".

**Wat een organisatie instelt (twee dingen):**

| Instelling | Waarom geen vaste regel |
|---|---|
| **Betalen via RDS** aan of uit (§13.2); bepaald bij het inrichten, standaard aan | Een wezenlijke keuze van de organisatie en haar boekhouder |
| **Betaalrekening(en)**: IBAN, BIC, naam (§7.5) | Een feit: zonder rekening geen betaalbestand |

**Wat vastligt:**

| Onderwerp | Vaste regel |
|---|---|
| Leverancier zonder eigen betaalschema (§5.2) | 100%, 30 dagen na factuurdatum |
| Tolerantie bij afwijkende facturen (§6.5) | De kleinste van € 5 en 2%, in beide richtingen, per inkooppost |
| Vier ogen (§11.2) | Automatisch. Met twee of meer goedkeurders: een tweede persoon bij IBAN, betaalrun en facturen met een afwijking of een regel zonder afspraak. Met één persoon: bij een IBAN-wijziging telefonische controle, 24 uur wachttijd en een mail. |
| Dekkingswaarschuwing (§12.4) | Altijd een gewone waarschuwing, nooit een blokkade |
| Betaalbestand (§7.5) | Alleen pain.001.001.09, losse afschrijvingen, eerstvolgende werkdag |
| Export (§13.4) | CSV en pdf's in één zip |
| Soorten (§13.3) | Vaste lijst in de code |

Per leverancier legt een medewerker alleen **feiten** vast: bankgegevens, eventueel een eigen betaalschema, en of hij
in euro's betaalt.

**Waarom een vaste lijst soorten en geen vrije lijst per organisatie:** overzichten in RDS betekenen dan bij elke
organisatie hetzelfde, en RDS kan de soort automatisch kiezen bij accommodaties en activiteiten.

---

## 14. Datamodel

### 14.1 Overzicht

```mermaid
erDiagram
    SUPPLIER ||--o{ SUPPLIER_PAYMENT_RULE : "betaalschema"
    SUPPLIER ||--o{ BOOKING_COST : "levert"
    BOOKING ||--o{ BOOKING_COST : "heeft"
    BOOKING_LINE |o--o{ BOOKING_COST : "voor"
    BOOKING_ACTIVITY |o--o{ BOOKING_COST : "voor"
    BOOKING_COST ||--o{ BOOKING_COST_INSTALLMENT : "termijnen"
    SUPPLIER ||--o{ PURCHASE_INVOICE : "stuurt"
    PURCHASE_INVOICE ||--o{ PURCHASE_INVOICE_LINE : "regels"
    BOOKING_COST ||--o{ PURCHASE_INVOICE_LINE : "gefactureerd op"
    SUPPLIER_PAYMENT ||--o{ SUPPLIER_PAYMENT_ALLOCATION : "verdeeld over"
    BOOKING_COST_INSTALLMENT ||--o{ SUPPLIER_PAYMENT_ALLOCATION : "betaald door"
    PAYMENT_BATCH |o--o{ SUPPLIER_PAYMENT : "bevat"
    BANK_TRANSACTION |o--o| SUPPLIER_PAYMENT : "bevestigt"
    ACCOUNTING_EXPORT ||--o{ ACCOUNTING_EXPORT_ITEM : "bevat"
```

| Tabel | Wat | Relatie |
|---|---|---|
| `supplier` (uitbreiding) | IBAN, BIC, tenaamstelling, `listed`, betaalt niet in euro | |
| `accounting_export` | Een gemaakte export naar de boekhouding, met het zipbestand | |
| `accounting_export_item` | Welke factuur, betaling of boeking in welke export zat | export 1 — N |
| `supplier_payment_rule` | Betaalschema van een leverancier | leverancier 1 — N regels |
| `booking_cost` | **Inkooppost** | boeking 1 — N; regel of activiteit 1 — N (optioneel) |
| `booking_cost_installment` | **Termijn** | inkooppost 1 — N |
| `purchase_invoice` | Inkoopfactuur | leverancier 1 — N |
| `purchase_invoice_line` | Factuurregel | factuur 1 — N; inkooppost 1 — N |
| `booking_cost_price_change` | Logboek van prijswijzigingen van een inkooppost (§10) | inkooppost 1 — N |
| `supplier_payment` | Eén betaling: overboeking of directe aankoop | |
| `supplier_payment_allocation` | Welk deel van een betaling bij welk termijn hoort | betaling N — M termijn |
| `payment_batch` | Betaalrun | betaalrun 1 — N betalingen |
| `organization_bank_account` | Betaalrekening(en) van de organisatie (§7.5) | rekening 1 — N betaalruns |
| `bank_transaction` | Regel uit een geüpload bankafschrift | 0..1 betaling |
| `supplier_bank_change` | Logboek en goedkeuring van IBAN-wijzigingen | leverancier 1 — N |

Waarom betaling N — M termijn?

| Situatie | Betalingen | Termijnen |
|---|---|---|
| Betaalrun: één overboeking voor drie boekingen | 1 | 3 |
| Leverancier wil een termijn in twee keer | 2 | 1 |
| 40 kaartjes in één keer, verdeeld over 12 boekingen | 1 | 12 |

### 14.2 Schets van de migratie (V3)

Alle tabellen krijgen `tenant_organization` en de auditvelden (`created_at`, `created_by`, `modified_at`,
`modified_by`), zoals elke tenant-entity. Die zijn hieronder weggelaten.

```sql
ALTER TABLE supplier
    ADD COLUMN iban                 VARCHAR(34),
    ADD COLUMN bic                  VARCHAR(11),
    ADD COLUMN account_holder_name  VARCHAR(140),
    ADD COLUMN listed               BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN non_euro             BOOLEAN NOT NULL DEFAULT FALSE;  -- betaalt niet in euro (§7.6)

CREATE TABLE supplier_payment_rule (
    supplier_payment_rule_id UUID PRIMARY KEY,
    supplier_id   UUID         NOT NULL REFERENCES supplier ON DELETE CASCADE,
    sequence      INT          NOT NULL,
    percentage    NUMERIC(5,2),                      -- NULL = de rest (alleen laatste regel)
    anchor        VARCHAR(20)  NOT NULL,             -- CONFIRMATION | ARRIVAL | DEPARTURE | END_OF_MONTH | INVOICE_DATE
    offset_days   INT          NOT NULL DEFAULT 0,
    UNIQUE (supplier_id, sequence)
);

CREATE TABLE booking_cost (                          -- inkooppost
    booking_cost_id      UUID PRIMARY KEY,
    booking_id           UUID REFERENCES booking,    -- NULL = algemene kosten
    booking_line_id      UUID REFERENCES booking_line,
    booking_activity_id  UUID REFERENCES booking_activity,
    supplier_id          UUID REFERENCES supplier,
    description          VARCHAR(255) NOT NULL,
    purchase_method      VARCHAR(20)  NOT NULL,      -- ON_ACCOUNT | DIRECT | NONE
    category             VARCHAR(30)  NOT NULL,      -- soort (§13.3): ACCOMMODATIE | TOUR | ... | ALGEMEEN
    purchase_price       NUMERIC(12,2) NOT NULL,
    price_status         VARCHAR(20)  NOT NULL,      -- ESTIMATED | CONFIRMED
    supplier_reference   VARCHAR(100),
    confirmed_at         TIMESTAMP,
    confirmed_by         UUID,
    created_from_invoice BOOLEAN NOT NULL DEFAULT FALSE,   -- "ontstaan uit factuur" (§6.6)
    CHECK (booking_line_id IS NULL OR booking_activity_id IS NULL),
    CHECK ((booking_line_id IS NULL AND booking_activity_id IS NULL) OR booking_id IS NOT NULL),
    CHECK (purchase_method <> 'ON_ACCOUNT' OR supplier_id IS NOT NULL)
);

CREATE TABLE booking_cost_installment (              -- termijn
    booking_cost_installment_id UUID PRIMARY KEY,
    booking_cost_id  UUID NOT NULL REFERENCES booking_cost ON DELETE CASCADE,
    sequence         INT  NOT NULL,
    kind             VARCHAR(20)   NOT NULL,         -- DEPOSIT | BALANCE | FULL | CANCELLATION_FEE | CREDIT
    amount           NUMERIC(12,2) NOT NULL,         -- negatief bij CREDIT (tegoed)
    due_date         DATE NOT NULL,                  -- bij anker INVOICE_DATE eerst de verwachte datum
    awaiting_invoice BOOLEAN NOT NULL DEFAULT FALSE, -- wacht op factuur (§5.1)
    invoice_offset_days INT,                         -- dagen na factuurdatum, voor de echte vervaldatum
    released_at      TIMESTAMP,                      -- vrijgegeven
    released_by      UUID,
    cancelled        BOOLEAN NOT NULL DEFAULT FALSE  -- vervallen
    -- betaald / deels betaald volgt uit de allocaties, wordt niet opgeslagen
);

CREATE TABLE purchase_invoice (
    purchase_invoice_id UUID PRIMARY KEY,
    supplier_id      UUID NOT NULL REFERENCES supplier,
    invoice_number   VARCHAR(50)   NOT NULL,
    invoice_date     DATE          NOT NULL,
    due_date         DATE,
    total_amount     NUMERIC(12,2) NOT NULL,         -- inclusief btw; negatief = creditnota (geen btw-veld, §12.5)
    status           VARCHAR(20)   NOT NULL,         -- RECEIVED | READY | APPROVED | REJECTED
    file             BYTEA,
    file_name        VARCHAR(255),
    approved_at      TIMESTAMP,
    approved_by      UUID,
    UNIQUE (tenant_organization, supplier_id, invoice_number)
);

CREATE TABLE purchase_invoice_line (
    purchase_invoice_line_id UUID PRIMARY KEY,
    purchase_invoice_id UUID NOT NULL REFERENCES purchase_invoice ON DELETE CASCADE,
    booking_cost_id     UUID REFERENCES booking_cost,     -- NULL = nog niet gekoppeld
    matched_by          VARCHAR(20),                      -- SELECTED (aangevinkt, §6.2) | AUTOMATIC (e-factuur, §6.7) | NEW_COST (losse regel, §6.6)
    description         VARCHAR(255)  NOT NULL,
    amount              NUMERIC(12,2) NOT NULL
);

CREATE TABLE booking_cost_price_change (             -- logboek van prijswijzigingen (§10)
    booking_cost_price_change_id UUID PRIMARY KEY,
    booking_cost_id      UUID NOT NULL REFERENCES booking_cost,
    old_price            NUMERIC(12,2) NOT NULL,
    new_price            NUMERIC(12,2) NOT NULL,
    reason               VARCHAR(20)   NOT NULL,   -- INVOICE | PAID_AMOUNT | MANUAL
    purchase_invoice_id  UUID REFERENCES purchase_invoice,   -- bij INVOICE
    automatic            BOOLEAN NOT NULL DEFAULT FALSE      -- TRUE = binnen tolerantie, door RDS zelf
    -- wie en wanneer: de auditvelden created_by / created_at
);

CREATE TABLE organization_bank_account (             -- betaalrekening(en) van de organisatie (§7.5)
    organization_bank_account_id UUID PRIMARY KEY,
    iban            VARCHAR(34)  NOT NULL,
    bic             VARCHAR(11),
    account_holder  VARCHAR(140) NOT NULL,
    is_default      BOOLEAN      NOT NULL DEFAULT FALSE,
    UNIQUE (tenant_organization, iban)
);

CREATE TABLE payment_batch (                         -- betaalrun
    payment_batch_id UUID PRIMARY KEY,
    pay_until_date   DATE NOT NULL,
    execution_date   DATE NOT NULL,                  -- standaard eerstvolgende werkdag
    organization_bank_account_id UUID NOT NULL REFERENCES organization_bank_account,
    status           VARCHAR(20) NOT NULL,           -- DRAFT | APPROVED | FILE_CREATED | COMPLETED | CANCELLED
    approved_at      TIMESTAMP,
    approved_by      UUID,
    pain001_file     BYTEA
);

CREATE TABLE supplier_payment (
    supplier_payment_id UUID PRIMARY KEY,
    supplier_id         UUID REFERENCES supplier,
    payment_batch_id    UUID REFERENCES payment_batch,   -- NULL bij directe aankoop
    payment_method      VARCHAR(20)   NOT NULL,          -- TRANSFER | CREDIT_CARD | IDEAL | PIN | CASH | ADVANCED
    amount              NUMERIC(12,2) NOT NULL,
    payment_date        DATE,
    status              VARCHAR(20)   NOT NULL,          -- PREPARED | SENT | PAID | FAILED
    end_to_end_id       VARCHAR(35) UNIQUE,              -- betaalkenmerk in pain.001 en camt.053
    iban_snapshot       VARCHAR(34),
    account_holder_snapshot VARCHAR(140),
    remittance_info     VARCHAR(140),                    -- omschrijving overboeking
    receipt_file        BYTEA,                           -- bon bij directe aankoop
    receipt_file_name   VARCHAR(255)
);

CREATE TABLE supplier_payment_allocation (
    supplier_payment_id         UUID NOT NULL REFERENCES supplier_payment ON DELETE CASCADE,
    booking_cost_installment_id UUID NOT NULL REFERENCES booking_cost_installment,
    amount                      NUMERIC(12,2) NOT NULL,
    PRIMARY KEY (supplier_payment_id, booking_cost_installment_id)
);

CREATE TABLE bank_transaction (
    bank_transaction_id UUID PRIMARY KEY,
    booking_date        DATE NOT NULL,
    amount              NUMERIC(12,2) NOT NULL,      -- negatief = afschrijving
    counterparty_iban   VARCHAR(34),
    counterparty_name   VARCHAR(140),
    description         VARCHAR(500),
    end_to_end_id       VARCHAR(35),
    bank_reference      VARCHAR(100) NOT NULL,       -- uniek kenmerk van de bank: voorkomt dubbel importeren
    supplier_payment_id UUID REFERENCES supplier_payment,
    ignored             BOOLEAN NOT NULL DEFAULT FALSE,
    UNIQUE (tenant_organization, bank_reference)
);

CREATE TABLE supplier_bank_change (                  -- IBAN-wijzigingen (§11.3)
    supplier_bank_change_id UUID PRIMARY KEY,
    supplier_id          UUID NOT NULL REFERENCES supplier,
    old_iban             VARCHAR(34),
    new_iban             VARCHAR(34) NOT NULL,
    old_account_holder   VARCHAR(140),
    new_account_holder   VARCHAR(140) NOT NULL,
    phone_verified_by    UUID NOT NULL,              -- vinkje "telefonisch gecontroleerd"
    phone_verified_at    TIMESTAMP NOT NULL,
    status               VARCHAR(20) NOT NULL,       -- PENDING | APPROVED | REJECTED
    approved_by          UUID,                       -- tweede persoon, of dezelfde bij één persoon
    approved_at          TIMESTAMP,
    effective_from       TIMESTAMP                   -- bij één persoon: goedkeuring + 24 uur
);

CREATE TABLE accounting_export (
    accounting_export_id UUID PRIMARY KEY,
    period_from    DATE NOT NULL,
    period_until   DATE NOT NULL,
    format         VARCHAR(20) NOT NULL,             -- nu altijd CSV_ZIP
    file           BYTEA
);

CREATE TABLE accounting_export_item (
    accounting_export_id UUID NOT NULL REFERENCES accounting_export ON DELETE CASCADE,
    item_type   VARCHAR(30) NOT NULL,                -- PURCHASE_INVOICE | SUPPLIER_PAYMENT | BOOKING | ...
    item_id     UUID NOT NULL,
    item_version TIMESTAMP NOT NULL,                 -- modified_at bij export: later gewijzigd = correctie
    PRIMARY KEY (accounting_export_id, item_type, item_id)
);

-- De enige nieuwe instelling per organisatie (bestaande instellingen uitbreiden):
--   pay_via_rds         BOOLEAN NOT NULL DEFAULT TRUE  (§13.2; bepaald bij het inrichten)
-- De andere instelling is de betaalrekening(en): tabel organization_bank_account.
```

Opmerkingen:

- Facturen en bonnen staan **niet** in de bestaande tabel `document`: die vereist een `booking_id`, en een
  verzamelfactuur hoort bij veel boekingen. Ze krijgen daarom hun eigen bestandskolom.
- Bedragen zijn `NUMERIC(12,2)` in euro's. Leveranciers buiten de euro werken met een geschat en daarna het echte
  eurobedrag (§7.6); echte meerdere munten kunnen later met extra kolommen.
- *Betaald* wordt niet opgeslagen maar berekend uit de allocaties van betalingen met status `PAID`. Zo kan het nooit
  uit de pas lopen.
- `booking_cost.booking_id` mag leeg zijn voor algemene kosten van een verzamelfactuur (de administratiekosten uit
  §6.2). Die tellen niet mee in de marge van een boeking.
- Het zoekveld bij het invoeren van facturen (§6.2) vindt namen ook bij afwijkende spelling. Daarvoor gebruiken we de
  PostgreSQL-extensie `pg_trgm` ("lijkt op") met een index op de namen van boekers en reizigers. Er zijn geen nieuwe
  velden nodig: alles wat het zoekveld doorzoekt, staat al in de boeking, bij de reizigers, de regels, de activiteiten
  en de inkooppost.
- De soorten (`category`) zijn een enum in de code. De soort van een verkoopbedrag wordt niet opgeslagen maar afgeleid:
  een boekingsregel is `ACCOMMODATIE`, een activiteit krijgt de soort van haar type.
- In de backend is de overdracht een interface (bijvoorbeeld `AccountingExporter`) met als eerste uitvoering de
  CSV-zip. Een pakketkoppeling is later een extra uitvoering in een eigen pakket; pas dan komt er een keuze per
  organisatie.

---

## 15. API (schets)

Volgens de REST-conventies van het project. Alle endpoints vereisen de genoemde authority en zijn tenant-gefilterd.

| Methode en pad | Authority | Doel |
|---|---|---|
| `GET /api/booking-costs?bookingId=` | `PURCHASE_READ` | Inkoopposten van een boeking |
| `POST /api/booking-costs` | `PURCHASE_CREATE` | Inkooppost aanmaken (ook direct gekocht, met bon) |
| `PUT /api/booking-costs/{id}` | `PURCHASE_UPDATE` | Wijzigen, inkoopprijs aanpassen |
| `PUT /api/booking-costs/{id}/confirm` | `PURCHASE_UPDATE` | Bevestigen: maakt de termijnen |
| `PUT /api/booking-cost-installments/{id}/release` | `PURCHASE_UPDATE` | Termijn handmatig vrijgeven |
| `GET /api/bookings/{id}/purchase-summary` | `PURCHASE_READ` | Controle-overzicht per boeking (§12.1) |
| `GET/POST/PUT /api/purchase-invoices` | `PURCHASE_INVOICE_*` | Inkoopfacturen |
| `PUT /api/purchase-invoices/{id}/approve` | `PURCHASE_INVOICE_APPROVE` | Goedkeuren en termijnen vrijgeven |
| `GET /api/booking-costs/open?supplierId=&from=&until=&q=&otherSuppliers=` | `PURCHASE_INVOICE_UPDATE` | Open inkoopposten om aan te vinken, met het zoekveld (§6.2) |
| `POST /api/payment-batches` | `SUPPLIER_PAYMENT_CREATE` | Betaalrun maken |
| `PUT /api/payment-batches/{id}/approve` | `SUPPLIER_PAYMENT_APPROVE` | Goedkeuren |
| `GET /api/payment-batches/{id}/pain001` | `SUPPLIER_PAYMENT_CREATE` | Betaalbestand downloaden |
| `POST /api/bank-statements` | `SUPPLIER_PAYMENT_CREATE` | camt.053 uploaden en afletteren |
| `GET /api/suppliers/{id}/balance` | `SUPPLIER_PAYMENT_READ` | Overzicht per leverancier (§12.2) |
| `GET /api/reports/purchase?from=&until=` | `PURCHASE_READ` | Periodeoverzicht en CSV-export (§12.3) |
| `PUT /api/suppliers/{id}/bank` | `SUPPLIER_BANK_UPDATE` | IBAN wijzigen (wacht op goedkeuring) |
| `GET /api/accounting-exports` | `ACCOUNTING_EXPORT_READ` | Gemaakte exports |
| `POST /api/accounting-exports` | `ACCOUNTING_EXPORT_CREATE` | Export maken voor een periode |
| `GET /api/accounting-exports/{id}/file` | `ACCOUNTING_EXPORT_READ` | Zip opnieuw downloaden |

---

## 16. Schermen (medewerkersapp)

| Scherm | Wat je er doet |
|---|---|
| Boeking → tab **Inkoop** | Inkoopposten per regel en activiteit, termijnen, de vier stoplichten en de marge (vóór btw) |
| **Leverancier** (uitbreiding) | Bankgegevens, betaalschema, openstaand saldo |
| **Inkoopfacturen** | Lijst met filter op status; factuur invoeren met de pdf naast de lijst van verwachte posten om aan te vinken, met zoekveld, lopende telling en losse regels (§6.2) |
| **Betaalruns** | Nieuwe run, controleren, goedkeuren, bestand downloaden, afschrift uploaden |
| **Nog te koppelen** | Bankregels zonder bekend betaalkenmerk |
| **Rapportage inkoop** | Per leverancier en per periode |
| **Export boekhouding** | Export maken voor een periode, eerdere exports downloaden, "gewijzigd na export" zien |
| **Instellingen → Inkoop en betalen** | De twee instellingen: betalen via RDS aan of uit, en de betaalrekening(en) |

---

## 17. Fasering

Elke fase is op zichzelf bruikbaar.

| Fase | Inhoud | Wat je er dan aan hebt |
|---|---|---|
| **1. Inkoop vastleggen** | Inkoopposten (drie inkoopwijzen, losse leveranciers, soort), betaalschema bij leverancier, termijnen, handmatig "betaald" zetten met datum en bewijs, controle-overzicht per boeking | Je ziet per boeking wat het kost, wat de marge is en wat nog betaald moet worden |
| **2. Facturen en betaalrun** | Inkoopfacturen en verzamelfacturen invoeren door aan te vinken uit de verwachte posten, met zoekveld en lopende telling, inkooppost maken vanuit een factuurregel, goedkeuren, instelling *betalen via RDS*, betaalrun, pain.001-bestand, vier ogen, IBAN-beheer met goedkeuring | Je betaalt leveranciers in één keer per week, gecontroleerd |
| **3. Afletteren en boekhouding** | camt.053 uploaden, automatisch koppelen, lijst "nog te koppelen", rapportage per leverancier en periode, generieke export (CSV + pdf's) | Je hoeft niets meer handmatig af te vinken, kunt alles verantwoorden en de boekhouder krijgt alles in één zip |
| **4. Optioneel — uitgesteld** (06-12-2026: niet nu, wel onthouden) | E-facturen (UBL) van leveranciers inlezen (§6.7), UBL-export per inkoopfactuur, koppelingen met specifieke pakketten als losse uitvoering, declaraties voor voorgeschoten bedragen | Minder overtypen |

```mermaid
flowchart LR
    F1["Fase 1: inkoop vastleggen"] --> F2["Fase 2: facturen en betaalrun"] --> F3["Fase 3: afletteren en export boekhouding"] --> F4["Fase 4: UBL, pakketkoppelingen, declaraties"]
```

---

## 18. Besluiten

Bij elk besluit geldt het uitgangspunt uit §13.5: een vaste regel, tenzij organisaties echt anders werken en het
zonder instelling niet kan.

| # | Vraag | Besluit |
|---|---|---|
| 1 | Welke pain.001-versie maken we? Organisaties zitten bij verschillende banken. | **Besloten:** alleen pain.001.001.09, geen keuze. Losse afschrijvingen, tekens omzetten, adres alleen gestructureerd, betaalrekening per organisatie, eerstvolgende werkdag, geen directe overboeking, testen bij de eerste banken (§7.5). |
| 2 | Welk boekhoudpakket? | **Besloten:** RDS kiest geen pakket; generieke export (§13). |
| 3 | Alleen euro? | **Besloten:** RDS kent alleen euro's; de bank rekent om. Leveranciers buiten de euro krijgen een kenmerk, blijven buiten de betaalrun en worden met het echte eurobedrag van het afschrift op betaald gezet; de aanpassing komt in het logboek van prijswijzigingen (§7.6, §10). |
| 4 | Betaalschema als een leverancier geen eigen schema heeft? | **Besloten:** vaste regel, geen instelling: 100%, 30 dagen na factuurdatum. Nieuw anker *factuurdatum* met "wacht op factuur". RDS meldt wanneer de vaste regel is gebruikt (§5.1, §5.2). |
| 5 | Tolerantie bij verschil tussen factuur en afspraak? | **Besloten:** vast de kleinste van € 5 en 2%, in beide richtingen, per inkooppost; geen instelling. Aanpassingen komen in het logboek van prijswijzigingen en worden per leverancier opgeteld (§6.5). |
| 6 | Mag je een leverancier betalen voordat de boeker heeft betaald? | **Besloten:** ja, met een gewone waarschuwing bij het bevestigen van een inkooppost én in de betaalrun; nooit een blokkade, geen instelling (§12.4). |
| 7 | Vier ogen verplicht? | **Besloten:** automatisch per handeling, geen instelling (§11.2). Met twee of meer goedkeurders een tweede persoon bij IBAN, betaalrun en afwijkende facturen. Met één persoon bij IBAN telefonische controle, 24 uur wachttijd en een mail. |
| 8 | Btw per factuurregel vastleggen? | **Besloten:** geen btw in RDS. Alle bedragen zijn inclusief btw; de boekhouder haalt de btw van de pdf (later uit UBL). De marge heet "marge (vóór btw)" (§12.5). |
| 9 | Kaartjes in bulk: kosten verdelen per stuk of gelijk over boekingen? | **Besloten:** de organisatie beslist zelf, per aankoop bij het verdelen; geen instelling. RDS biedt "per stuk" en "gelijk" als hulp, elk bedrag is aan te passen, en samen moeten ze het betaalde bedrag zijn (§8). |
| 10 | Mag een medewerker met `PURCHASE_UPDATE` een termijn handmatig vrijgeven, of alleen met een goedkeuringsrecht? | **Besloten:** met `PURCHASE_UPDATE`; de betaalrun gaat bij twee of meer goedkeurders toch nog door een tweede persoon (§11.2). |
| 11 | Staat *betalen via RDS* standaard aan of uit voor een nieuwe organisatie? | **Besloten:** bepaald bij het inrichten van de organisatie; standaard aan (§13.2). |
| 12 | Is de lijst soorten compleet? | **Besloten:** voorlopig wel. Nieuwe soorten komen erbij als de praktijk erom vraagt (§13.3). |
| 13 | Welke kolommen staan precies in de CSV-export? | **Besloten:** uitwerken in fase 3, samen met één of twee boekhouders van de eerste organisaties. Een eerste opzet is gebouwd (handleiding §6.11); nalopen met de boekhouders volgt. |
| 14 | Een bankkoppeling via een API (bijvoorbeeld Ponto of bunq), zodat RDS afschriften zelf ophaalt en betalingen klaarzet? | **Besloten (06-12-2026):** niet doen. Het betaalbestand (pain.001) uploaden en het afschrift (camt.053) downloaden werkt bij elke bank zonder contract en kost een paar minuten per betaalrun. Een koppeling vraagt bouw en onderhoud, een abonnement per rekening, een extra partij met toegang tot bankgegevens en elk half jaar opnieuw toestemming. Tekenen blijft hoe dan ook bij de bank (§7.3, §9). |

---

## 19. Buiten scope

| Onderwerp | Waarom niet nu |
|---|---|
| De boekhouding zelf | Dat doet de boekhouder van de organisatie in zijn eigen pakket; RDS is geen boekhoudpakket (§13) |
| Een koppeling met één specifiek pakket in de kern van RDS | Organisaties gebruiken verschillende pakketten; koppelingen kunnen later alleen als losse uitvoering (§13.1) |
| Facturen uit een pdf lezen (OCR) | Onbetrouwbaar en veel werk; e-facturen (§6.7) lossen hetzelfde netter op |
| Declaraties van medewerkers | Kleine, aparte stroom; fase 4 |
| Kasboek | Contante aankopen worden vastgelegd met bon; een echt kasboek valt erbuiten |
| Echte meerdere munten (munt per leverancier, controle in vreemde munt, internationale betalingen in de betaalrun) | Veel werk en elke bank doet het anders; pas bouwen als een organisatie erom vraagt (§7.6) |
| Bankkoppeling via een API (Ponto, bunq, EBICS) | Bestanden uploaden en downloaden volstaat en werkt bij elke bank; besluit 14 (§18) |
| Uitbetalen via Mollie | Mollie kan alleen uitbetalen aan partijen met een eigen Mollie-account (Mollie Connect); leveranciers hebben dat niet |
| Verkoopfacturen aan boekers | Dit voorstel gaat alleen over de inkoopkant; de verkoopkant (boeking en Mollie) blijft zoals hij is |
