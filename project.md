# FEI Cargo – dokumentace projektu

Ročníkový projekt, Fakulta elektrotechniky a informatiky, Univerzita Pardubice.

| Člen týmu         | Kontakt              |
|-------------------|----------------------|
| Noemi Dvořáková   | st69601@upce.cz      |
| Jiří Hejduk       | st52927@upce.cz      |
| Klára Kahounová   | st69615@upce.cz      |
| Klára Pantůčková  | st69635@upce.cz      |

Uživatelská příručka je v samostatném souboru [`user_guid.md`](user_guid.md).

---

## Obsah

1. [Zadání a cíl](#1-zadání-a-cíl)
2. [Architektura](#2-architektura)
3. [Struktura repozitáře](#3-struktura-repozitáře)
4. [Server](#4-server)
5. [Autentizace a autorizace](#5-autentizace-a-autorizace)
6. [Datový model](#6-datový-model)
7. [Železniční síť z OpenStreetMap](#7-železniční-síť-z-openstreetmap)
8. [Technický popis řešení](#8-technický-popis-řešení)
   - [8.1 Určení vagónů](#81-určení-vagónů)
   - [8.2 Výpočet trasy](#82-výpočet-trasy)
   - [8.3 Výpočet ceny přepravy](#83-výpočet-ceny-přepravy)
   - [8.4 Spojování objednávek do vlaků](#84-spojování-objednávek-do-vlaků)
   - [8.5 Životní cyklus objednávky](#85-životní-cyklus-objednávky)
   - [8.6 Validace vstupů](#86-validace-vstupů)
9. [E-mailové notifikace](#9-e-mailové-notifikace)
10. [REST API](#10-rest-api)
11. [Webový klient](#11-webový-klient)
12. [Spuštění a vývoj](#12-spuštění-a-vývoj)
13. [Testování](#13-testování)
14. [Omezení a možná rozšíření](#14-omezení-a-možná-rozšíření)

---

## 1. Zadání a cíl

Cílem je webová aplikace pro objednávání přepravy zboží nákladní železniční dopravou:

- zákazník zadá parametry nákladu (typ, objem, hmotnost), výchozí a cílovou stanici a časové
  okno přepravy,
- systém určí vhodný typ a počet vagónů, najde trasu po skutečné železniční síti ČR
  (data z OpenStreetMap) a spočítá cenu přepravy,
- menší objednávky se v inteligentní frontě spojují do společných vlaků, takže se
  zákazníci dělí o náklady na lokomotivu,
- každý uživatel má vlastní účet (Keycloak) a vidí jen své objednávky; administrátor vidí vše,
  spravuje vlaky a uživatele.

---

## 2. Architektura

```mermaid
flowchart LR
    browser(Prohlížeč)
    web(Angular SPA<br>:4200)
    server(Ktor server<br>:8080)
    db[(PostgreSQL + pgRouting<br>:5432)]
    kc(Keycloak<br>:8180)
    mail(SMTP / Mailpit<br>:1025)
    pgadmin(pgAdmin<br>:5050)
    osm([OpenStreetMap<br>Overpass API])
    scripts([Python skripty<br>openstreetmap/])

    browser --> web
    web -- REST + JWT --> server
    web -- OIDC, PKCE --> kc
    server -- R2DBC / JDBC --> db
    server -- JWKS, Admin API --> kc
    server -- SMTP --> mail
    pgadmin --> db
    osm --> scripts
    scripts -- SQL migrace --> db
```

| Vrstva          | Technologie                                                   | Verze  |
|-----------------|---------------------------------------------------------------|--------|
| Frontend        | Angular (standalone komponenty, signály), Angular Material, Leaflet, ngx-translate, angular-auth-oidc-client | 22.3 |
| Backend         | Kotlin, Ktor (Netty), Exposed (R2DBC), Ktor DI, kotlinx.serialization | Kotlin 2.4.20, Ktor 3.6.0 |
| Databáze        | PostgreSQL + pgRouting (+ PostGIS), rozšíření `unaccent`      | 18.6   |
| Migrace         | Flyway (spouští server při startu)                            | 13.8   |
| Autentizace     | Keycloak (OpenID Connect, JWT)                                | 26.8   |
| E-maily         | SMTP (lokálně Mailpit)                                        |        |
| Příprava dat    | Python 3 (jen standardní knihovna), Overpass API              |        |
| Běhové prostředí| Podman Compose                                                |        |

---

## 3. Struktura repozitáře

```
.
├── database/            # init skripty PostgreSQL, konfigurace pgAdmin, ER diagram (README.md)
├── keycloak/            # realm-feicargo.json (importuje se při každém startu), README.md
├── openstreetmap/       # Python pipeline: OSM → graf železniční sítě → SQL
├── server/              # Ktor backend
│   └── src/main/
│       ├── kotlin/cz/feicargo/
│       │   ├── application/   # moduly Ktor: DB, DI, routing, auth, plánovač, status pages
│       │   ├── commons/       # sdílené abstrakce (UseCase, Repository, Page, Exposed helpery)
│       │   ├── order/         # objednávky, výpočet ceny, synchronizace stavů
│       │   ├── route/         # železniční graf, hledání trasy
│       │   ├── trainset/      # vlakové soupravy, sestavování vlaků
│       │   ├── station/ wagon/ locomotive/ cargotype/ user/ notification/
│       └── resources/
│           ├── application.yaml
│           └── database/migration/{structure,data}/   # Flyway migrace
├── web/                 # Angular frontend
├── docker-compose.yml   # postgres, pgAdmin, Keycloak, Mailpit, server, web
└── Makefile             # make up / make infra / make down
```

---

## 4. Server

### 4.1 Vrstvy

Každá doménová oblast (`order`, `trainset`, `route`, …) má stejné členění:

| Balíček               | Odpovědnost                                                              |
|-----------------------|--------------------------------------------------------------------------|
| `entity`              | doménové entity (immutable `data class`, ID jako `value class`)          |
| `usecase`             | aplikační logika jednoho případu užití (`UseCase<Context, Result>`)      |
| `service`             | doménové služby sdílené více use casy (výpočet ceny, sestavování vlaků)  |
| `persistence`         | rozhraní repozitářů                                                      |
| `persistence/exposed` | implementace repozitářů a definice tabulek v Exposed (R2DBC)             |
| `api/rest`            | Ktor resources (URL), routy, controllery a DTO                           |

Tok požadavku: **route** (ověření role, parsování parametrů) → **controller** (DTO ↔ doména,
HTTP kódy) → **use case** (logika, transakce) → **service / repository**.

Výsledky use casů jsou `sealed interface` (`Success`, `NotFound`, `Forbidden`,
`InvalidStatus`, …), které controller převádí na HTTP odpovědi (200/201/204, 404, 403, 409).
Neplatné vstupy vyhazují `IllegalArgumentException`, kterou modul `StatusPages` převádí na `400`.

### 4.2 Moduly aplikace

Moduly se načítají v pořadí z `application.yaml`:

1. `databaseModule`: Flyway migrace přes JDBC jako role `flyway`, poté připojení Exposed přes
   R2DBC pool jako role `app`,
2. `dependencyInjectionModule`: registrace repozitářů, služeb, use casů a controllerů
   (`application/di/`),
3. `serializationModule`, `statusPagesModule`,
4. `authenticationModule`: ověřování JWT z Keycloaku,
5. `routingModule`: REST API pod `/api`, Swagger UI na `/docs/swagger`,
6. `schedulingModule`: periodické úlohy:

   | Úloha                     | První spuštění | Interval | Popis                                                         |
   |---------------------------|---------------:|---------:|---------------------------------------------------------------|
   | sestavování vlaků         | 1 min          |      1 h | [8.4](#84-spojování-objednávek-do-vlaků)                      |
   | synchronizace stavů       | 1 min          |   30 min | `CONFIRMED → IN_TRANSIT → DELIVERED` podle jízdních časů      |
   | synchronizace s Keycloakem| 10 s           |   10 min | propsání blokací uživatelů (Keycloak běží bez perzistence)   |

### 4.3 Transakce a souběh

- Pomalé operace (hledání trasy) běží mimo transakce, které zamykají data.
- Sestavování vlaků i synchronizace stavů načítají objednávky pomocí `SELECT … FOR UPDATE`.
  Úprava a zrušení objednávky ji znovu načtou pod zámkem a zkontrolují stav. Když mezitím
  objednávka přešla do vlaku, operace skončí `409 Conflict`.
- E-maily se odesílají až po potvrzení transakce (asynchronně přes `AsyncEmailDispatcher`).
  Chyba SMTP tak nikdy nevrátí změnu v databázi a e-mail nikdy neodejde o změně, která se
  neuložila.

---

## 5. Autentizace a autorizace

- Frontend se přihlašuje přes OpenID Connect (Authorization Code + PKCE) jako veřejný klient
  `feicargo-web`.
- Server je resource server (`feicargo-server`). U access tokenu ověřuje podpis (JWKS), `iss`,
  `aud = feicargo-server` a expiraci. Identita uživatele je claim `sub` (UUID), role jsou
  v claimu `roles` (`admin`, `customer`).
- `UserAccessPlugin` při každém požadavku založí nebo aktualizuje uživatele v tabulce `users`
  podle claimů tokenu a zablokovanému uživateli vrátí `403`, a to i během platnosti tokenu.
- Blokace se zapisuje do databáze (zdroj pravdy) a zároveň do Keycloaku přes Admin API
  (`enabled = false`, ukončení relací). Pokud Keycloak není dostupný, změna se vrátí
  a API odpoví `502`.

| Akce                                      | `customer`         | `admin`        |
|-------------------------------------------|--------------------|----------------|
| vyhledávání stanic, typy nákladu, kalkulace| ✔                 | ✔              |
| vytvoření objednávky                      | ✔                  | ✘              |
| přehled / detail objednávek               | jen vlastní        | všechny        |
| úprava / zrušení objednávky (`IN_QUEUE`)  | jen vlastní        | všechny        |
| vlaky, sestavení vlaků                    | ✘                  | ✔              |
| přehled a blokace uživatelů               | ✘                  | ✔ (ne sebe)    |

---

## 6. Datový model

Kompletní ER diagram je v [`database/README.md`](database/README.md). Schéma vytváří migrace
`V01_00_00__initial_stucture.sql`.

| Tabulka                | Obsah                                                                                                                |
|------------------------|----------------------------------------------------------------------------------------------------------------------|
| `railway_nodes`        | uzly železniční sítě (GPS bod, UUID + číselné `vertex_id` pro pgRouting)                                             |
| `railway_graph`        | neorientované hrany mezi uzly, `distance` v metrech                                                                  |
| `stations`             | pojmenované stanice; sdílí ID s uzlem (`stations.id → railway_nodes.id`), fulltext `search_vector`                   |
| `cargo_types`          | číselník typů nákladu (`WOOD`, `COAL`, `IRON_ORE`, `BULK_MATERIALS`, `LIQUID_CHEMICALS`)                             |
| `wagons`               | typy vagónů: tara, nosnost, objem, `rent_price` (Kč/km), `fixed_rent_price` (Kč)                                     |
| `locomotives`          | lokomotivy: max. tažená hmotnost, rychlost, `fixed_rent_price` (Kč)                                                  |
| `users`                | uživatelé (ID z Keycloaku), `is_blocked`                                                                             |
| `orders`               | objednávka: stav, kód, `total_price`, `locomotive_price`, preferované termíny, termíny nakládky/vykládky, `train_set_id` |
| `order_cargoes`        | náklad objednávky (1:1): typ, objem, hmotnost, typ a počet vagónů                                                    |
| `order_routes`         | trasa objednávky (1:1): stanice a sled uzlů trasy `uuid[]`                                                           |
| `order_status_history` | historie změn stavu objednávky                                                                                       |
| `train_sets`           | vlakové soupravy: lokomotiva, stanice, odjezd, příjezd, expirace, kód                                                |

Číselníky (typy nákladu, vagóny, lokomotivy), železniční síť a testovací data plní datové
migrace v `migration/data/`.

### Vagóny (`V01_00_50__insert_wagons.sql`)

| Typ   | Náklad              | Tara (t) | Nosnost (t) | Objem (m³) | Kč/km | Fixní cena (Kč) |
|-------|---------------------|---------:|------------:|-----------:|------:|----------------:|
| Roos  | dřevo               | 24,5     | 65,5        | 115        | 10,0  |           1 800 |
| Eaos  | uhlí                | 22,0     | 58,0        | 72         | 9,5   |           2 000 |
| Falns | železná ruda        | 24,5     | 65,5        | 75         | 12,0  |           2 400 |
| Tadns | sypké materiály     | 24,5     | 65,5        | 76         | 12,5  |           2 200 |
| Zacns | kapalné chemikálie  | 23,5     | 66,5        | 95         | 16,5  |           3 200 |

### Lokomotivy (`V01_00_60__insert_locomotives.sql`)

| Lokomotiva                  | Max. tažená hmotnost (t) | Rychlost (km/h) | Fixní cena (Kč) |
|-----------------------------|-------------------------:|----------------:|----------------:|
| CZ LOKO EffiShunter 1000    | 1 200                    | 100             |          18 000 |
| ČD Cargo 363.5 (Eso)        | 2 000                    | 120             |          26 000 |
| Bombardier TRAXX F140 MS    | 2 500                    | 140             |          38 000 |
| Škoda 109E (Emil Zátopek)   | 2 000                    | 200             |          42 000 |
| Siemens Vectron MS          | 3 200                    | 160             |          48 000 |

---

## 7. Železniční síť z OpenStreetMap

Graf železniční sítě ČR se připravuje jednorázově Python skripty v `openstreetmap/`. Výstupem
jsou SQL soubory, které se kopírují do datových migrací serveru.

```mermaid
flowchart LR
    A[get_stations.py] --> S[(railway_stations.json)]
    B[get_rails.py] --> R[(railway_rails.json)]
    R --> C[rail_segments.py] --> G[(rail_segments.csv)]
    S --> D[station_segments.py]
    G --> D --> G2[(rail_segments.csv<br>se stanicemi)]
    G2 --> E[segments_to_sql.py] --> N[railway_nodes.sql<br>railway_graph.sql]
    G2 --> F[stations_to_sql.py] --> ST[stations.sql]
```

1. **Stažení dat** z Overpass API, území ČR (`ISO3166-1 = CZ`):
   - stanice: `railway=station` (bez metra, tramvají, lanovek apod.),
   - tratě: `railway=rail|narrow_gauge` bez `service=*` (vlečky, kolejiště a odstavné koleje
     se vynechávají).
2. **Rozložení tratí na úseky** (`rail_segments.py`): každá trať (OSM *way*) se rozdělí na
   úsečky mezi sousedními body geometrie. Délka úseku se počítá Haversinovým vzorcem
   (velkokružnicová vzdálenost, poloměr Země 6 371 008,8 m). Úseky jsou neorientované a každý
   je uložen jen jednou.
3. **Napojení stanic** (`station_segments.py --max-distance 60`): bod stanice z OSM obvykle
   neleží přímo na koleji. Pro každou stanici se najdou všechny úseky do 60 m, každý se
   rozdělí na A – stanice – B a stanice se tak stane uzlem grafu. Napojení na všechny blízké
   úseky, a ne jen na nejbližší, zajistí, že se graf ve stanicích s více kolejemi nerozpadne.
   Vzdálenost bodu od úsečky se počítá v lokální ekvidistantní projekci. Vyhledávání
   urychluje mřížkový prostorový index s buňkou 0,01°.
4. **Převod do SQL**:
   - `segments_to_sql.py` → `railway_nodes` a `railway_graph`. ID uzlu je deterministické:
     `uuid5(NIL, "<int(lat·10⁷)>,<int(lon·10⁷)>")`, takže stejný bod má vždy stejné UUID,
   - `stations_to_sql.py` → `stations`, jen pojmenované stanice s unikátním názvem, které jsou
     uzlem grafu. ID stanice = ID jejího uzlu.

Pomocný skript `station_path.py` hledá Dijkstrou nejkratší cestu přímo nad CSV a slouží
k ověření grafu bez databáze.

---

## 8. Technický popis řešení

Jádro řešení tvoří tři služby serveru:

| Služba                    | Implementace                                      | Úloha                                |
|---------------------------|---------------------------------------------------|--------------------------------------|
| `RouteService`            | `route/service/implementation/RoutePostgresService.kt` | trasa a její délka              |
| `OrderCalculationService` | `order/service/implementation/OrderCalculationServiceImpl.kt` | vagóny a cena            |
| `TrainAssemblyService`    | `trainset/service/implementation/TrainAssemblyServiceImpl.kt` | spojování objednávek do vlaků |

Výpočet (`OrderCalculationService.calculate`) se volá při kalkulaci (`POST
/api/orders/calculate`, náhled bez uložení), při vytvoření i při úpravě objednávky.
Výsledky (sled uzlů trasy, typ a počet vagónů, maximální cena, podíl ceny za lokomotivu) se
uloží k objednávce, takže je sestavování vlaků už nemusí počítat znovu.

```mermaid
sequenceDiagram
    actor Z as Zákazník
    participant W as Angular
    participant S as Server
    participant DB as PostgreSQL (pgRouting)

    Z->>W: vyplní formulář, „Spočítat cenu“
    W->>S: POST /api/orders/calculate
    S->>S: validace vstupu
    S->>DB: find_shortest_path(from, to)
    DB-->>S: sled uzlů trasy
    S->>DB: hrany trasy → délka v km
    S->>DB: typ nákladu, vagón, lokomotivy
    S->>S: počet vagónů, cena
    S-->>W: souhrn + rozpis ceny + uzly pro mapu
    Z->>W: „Objednat“
    W->>S: POST /api/orders
    S->>S: znovu validace a výpočet
    S->>DB: INSERT order (IN_QUEUE) + cargo + route + historie
    S-->>Z: e-mail „objednávka vytvořena“
```

### 8.1 Určení vagónů

**Výběr typu vagónu**

Typ nákladu určuje jeden konkrétní typ vagónu (mapování
`CARGO_TO_WAGON` v `OrderCalculationServiceImpl`):

| Typ nákladu        | Vagón | Popis                                             |
|--------------------|-------|---------------------------------------------------|
| `WOOD`             | Roos  | plošinový vagón s klanicemi pro kulatinu a řezivo |
| `COAL`             | Eaos  | otevřený vysokostěnný vagón                       |
| `IRON_ORE`         | Falns | výsypný vagón pro těžké sypké substráty           |
| `BULK_MATERIALS`   | Tadns | krytý výsypný vagón (písek, štěrk, obilí…)        |
| `LIQUID_CHEMICALS` | Zacns | cisternový vagón                                  |

**Počet vagónů**

Vagón má dvě omezení: nosnost (t) a objem (m³). Náklad se musí vejít
z obou hledisek, takže rozhoduje to přísnější:

```
vagónyPodleHmotnosti = ⌈ hmotnost / nosnost ⌉
vagónyPodleObjemu    = ⌈ objem / objemVagónu ⌉
početVagónů          = max(1, vagónyPodleHmotnosti, vagónyPodleObjemu)
```
**Volná kapacita**

Pro informaci zákazníka se počítá i volná kapacita (zaokrouhlená na setiny):

```
volnáNosnost = početVagónů · nosnost − hmotnost
volnýObjem   = početVagónů · objemVagónu − objem
```

Každá objednávka má vlastní vagóny. Náklady různých zákazníků se do jednoho vagónu
nemíchají, sdílí se jen lokomotiva (viz [8.4](#84-spojování-objednávek-do-vlaků)).

**Hrubá hmotnost**

Hrubá hmotnost zásilky, kterou musí lokomotiva utáhnout a podle které se počítá energie:

```
hrubáHmotnost = hmotnost + početVagónů · tara
```

### 8.2 Výpočet trasy

**Graf**

Uzly jsou body železniční sítě (`railway_nodes`), hrany jsou neorientované úseky
kolejí s délkou v metrech (`railway_graph`). Stanice jsou uzly grafu se stejným ID, takže
hledání trasy mezi stanicemi je hledání cesty mezi dvěma uzly.

**Algoritmus**

Nejkratší cestu hledá Dijkstrův algoritmus z rozšíření pgRouting
(`pgr_dijkstra`) přímo v databázi. Je zabalený v SQL funkci `find_shortest_path(p_from,
p_to)` (migrace `V01_00_01__shortest_path_function.sql`):

- pgRouting pracuje jen s celočíselnými ID vrcholů, proto má `railway_nodes` navíc
  generovaný sloupec `vertex_id` (`bigint identity`),
- hrany se předávají jako `source = vertex_id(a)`, `target = vertex_id(b)`, `cost = distance`,
  `directed => false`,
- funkce vrací uzly trasy v pořadí od počáteční po cílovou stanici (včetně), pro stejný
  počátek a cíl jeden uzel, a pokud cesta neexistuje, nic.

Výpočet v databázi má tyto výhody:
- graf má statisíce hran a jeho přenos do aplikace by byl zbytečně drahý,
- pgRouting je ověřená implementace s binární haldou,
- funkci lze volat a ladit přímo z SQL (pgAdmin).

**Délka trasy**

`RoutePostgresService.calculateRouteLengthKm` načte hrany mezi uzly trasy
(`selectEdgesBetweenNodes`), sestaví z nich mapu vzdáleností v obou směrech a sečte délky
po sobě jdoucích dvojic uzlů. Výsledek se převede na km a zaokrouhlí na setiny:

```
délka_km = round( Σ distance(uᵢ, uᵢ₊₁) / 10 ) / 100
```

**Uložení**

Sled uzlů se uloží do `order_routes.route` (`uuid[]`).

Slouží:
- k vykreslení trasy na mapě (frontend si přes hlavičku `Include: railwayNode` vyžádá GPS
  souřadnice uzlů),
- jako klíč pro spojování objednávek se stejnou trasou (viz [8.4](#84-spojování-objednávek-do-vlaků)).

Když trasa neexistuje (stanice v odpojené části sítě), výpočet skončí chybou
`400 Bad Request` „No railway route found between the selected stations.“

### 8.3 Výpočet ceny přepravy

Cena se skládá ze čtyř složek. Při objednání se počítá maximální možná cena, která předpokládá,
že zásilka pojede samostatně s nejdražší lokomotivou:

| Složka                           | Vzorec                                                    |
|----------------------------------|-----------------------------------------------------------|
| fixní pronájem vagónů            | `početVagónů · fixed_rent_price(vagón)`                   |
| variabilní pronájem vagónů       | `délka_km · rent_price(vagón) · početVagónů`              |
| energie a trakce                 | `délka_km · hrubáHmotnost · 0,12 Kč/(t·km)`               |
| lokomotiva (maximum)             | `max(fixed_rent_price)` přes všechny lokomotivy           |
| **celková maximální možná cena** | součet všech složek                                       |

- Každá složka se zaokrouhlí na haléře (`BigDecimal`, `HALF_UP`), v databázi je cena uložena
  jako `numeric(12, 2)`.
- K objednávce se kromě `total_price` ukládá i `locomotive_price`, tedy podíl ceny za
  lokomotivu obsažený v celkové ceně. Díky tomu lze při zařazení do vlaku cenu lokomotivy
  vyměnit, aniž by se ostatní složky počítaly znovu.

**Konečná cena** se určí při zařazení do vlaku:

```
cenaLokomotivyNaObjednávku = fixed_rent_price(zvolená lokomotiva) / početObjednávekVeVlaku
konečnáCena = (total_price − locomotive_price) + cenaLokomotivyNaObjednávku
```

Zvolená lokomotiva je nejlevnější, která soupravu utáhne. Její cena tedy nepřesáhne cenu
nejdražší lokomotivy a dělí se nejméně jednou objednávkou. Konečná cena proto nikdy
nepřesáhne maximální cenu, kterou zákazník viděl při objednání.

#### Příklad

Uhlí 300 t / 250 m³, trasa 350 km (ilustrativní délka):

| Krok                    | Výpočet                                  | Výsledek        |
|-------------------------|------------------------------------------|-----------------|
| vagón                   | `COAL → Eaos` (58 t, 72 m³, tara 22 t)   |                 |
| vagóny podle hmotnosti  | ⌈300 / 58⌉                               | 6               |
| vagóny podle objemu     | ⌈250 / 72⌉                               | 4               |
| počet vagónů            | max(1, 6, 4)                             | **6**           |
| volná kapacita          | 6·58 − 300; 6·72 − 250                   | 48 t; 182 m³    |
| hrubá hmotnost          | 300 + 6·22                               | 432 t           |
| fixní pronájem vagónů   | 6 · 2 000                                | 12 000,00 Kč    |
| variabilní pronájem     | 350 · 9,5 · 6                            | 19 950,00 Kč    |
| energie                 | 350 · 432 · 0,12                         | 18 144,00 Kč    |
| lokomotiva (max.)       | Siemens Vectron MS                       | 48 000,00 Kč    |
| **maximální cena**      |                                          | **98 094,00 Kč**|

Objednávka se spojí do vlaku se dvěma dalšími, souprava váží 2 300 t. Nejlevnější lokomotiva
s tažnou silou ≥ 2 300 t je TRAXX F140 MS (38 000 Kč). Na každou objednávku připadne
38 000 / 3 = 12 666,67 Kč a konečná cena je 98 094 − 48 000 + 12 666,67 = **62 760,67 Kč**.

### 8.4 Spojování objednávek do vlaků

Spojování (sestavování vlaků) provádí `TrainAssemblyServiceImpl.assembleTrains()`. Spouští ho:

- plánovač jednou za hodinu (poprvé 1 min po startu serveru),
- administrátor tlačítkem *Aktualizovat spojení vlaků* (`POST /api/train-sets/assemble`).

Celý běh probíhá v jedné transakci. Objednávky ve stavu `IN_QUEUE` se načtou se zámkem
(`FOR UPDATE`), takže je během sestavování nelze souběžně upravit ani zrušit.

#### Parametry

| Konstanta                          | Hodnota | Význam                                                                 |
|------------------------------------|--------:|------------------------------------------------------------------------|
| `CAPACITY_UTILIZATION_THRESHOLD`   | 0,70    | vlak se vypraví, je-li vytížen alespoň na 70 % tažné síly nejsilnější lokomotivy (3 200 t → 2 240 t) |
| `URGENT_DEPARTURE_HOURS`           | 72 h    | objednávka s preferovaným odjezdem do 72 h je *naléhavá* a odjede i v nenaplněném vlaku |
| `AVERAGE_FREIGHT_SPEED_KMH`        | 60 km/h | průměrná rychlost nákladního vlaku pro odhad jízdní doby (min. 30 min) |
| `LOAD_HOURS_BEFORE_DEPARTURE`      | 6 h     | nakládka začíná 6 h před odjezdem, vlak proto nemůže odjet dřív než za 6 h od sestavení |
| `UNLOAD_HOURS_AFTER_ARRIVAL`       | 6 h     | vykládka končí 6 h po příjezdu (= expirace soupravy)                   |

#### Časové okno objednávky

Pro objednávku *o* a jízdní dobu trasy *T* = ⌈délka_km / 60 · 60⌉ minut:

```
nejdřívějšíOdjezd(o) = max(preferredDeparture(o), teď + 6 h)
nejpozdějšíOdjezd(o) = preferredArrival(o) − T
```

Odjezd vlaku v tomto okně zaručí, že vlak neodjede před preferovaným odjezdem a dorazí
nejpozději v preferovaný příjezd. Okno skupiny objednávek je průnikem oken jejích členů.

#### Algoritmus

```
fronta ← objednávky IN_QUEUE (se zámkem)
lokomotivy ← seřazené vzestupně podle ceny
maxKapacita ← max(max_towing_weight)

pro každou skupinu objednávek se stejným sledem uzlů trasy:
    T ← jízdní doba trasy
    pool ← objednávky skupiny seřazené podle preferovaného odjezdu

    dokud pool není prázdný:
        seed ← první objednávka z poolu (odebrat)

        // 1. objednávky, které už splnit nelze
        když hrubáHmotnost(seed) > maxKapacita       → EXPIRED (EXCEEDS_LOCOMOTIVE_CAPACITY)
        když nejdřívějšíOdjezd > nejpozdějšíOdjezd   → EXPIRED (ARRIVAL_NO_LONGER_ACHIEVABLE)
        pokračuj další objednávkou

        // 2. hladové přibírání kandidátů (first-fit)
        skupina ← {seed}, okno ← okno(seed)
        pro každého kandidáta c v poolu (v pořadí odjezdu):
            když hmotnost(skupina) + hmotnost(c) > maxKapacita → přeskoč
            když okno ∩ okno(c) je prázdné                     → přeskoč
            přidej c do skupiny, okno ← okno ∩ okno(c), odeber c z poolu

        // 3. rozhodnutí, zda vlak vypravit
        vytížení ← hmotnost(skupina) / maxKapacita
        naléhavá ← některá objednávka má preferovaný odjezd ≤ teď + 72 h
        když vytížení < 70 % a není naléhavá:
            seed zůstává ve frontě (čeká na další objednávky),
            ostatní členy vrať do poolu
            pokračuj

        // 4. vytvoření vlaku
        lokomotiva ← nejlevnější s max_towing_weight ≥ hmotnost(skupina)
        odjezd ← začátek okna, příjezd ← odjezd + T
        nakládka ← odjezd − 6 h, vykládka ← příjezd + 6 h, expirace ← příjezd + 6 h
        vytvoř train_set (kód TRAIN-<rok>-<6 znaků UUID>)
        pro každou objednávku ve skupině:
            nová cena (viz 8.3), stav CONFIRMED, train_set_id, load_date, unload_date

po potvrzení transakce: e-maily „potvrzeno“ / „nelze zrealizovat“
```

#### Zdůvodnění návrhu

- **Seskupení podle stejné trasy:** Vlak jede z jedné stanice do druhé a všechny objednávky
  ve vlaku mají stejný začátek i konec. Protože pgRouting vrací pro stejnou dvojici stanic
  stejnou trasu, stačí porovnat uložený sled uzlů.
- **Řazení podle preferovaného odjezdu:** Objednávky, které spěchají nejvíc, se zpracují jako
  první a kandidáti s blízkými termíny mají největší šanci na neprázdný průnik oken.
- **Hladový přístup (first-fit):** Optimální rozdělení objednávek do vlaků je varianta
  bin-packingu (NP-těžká úloha) s časovými okny. Hladová heuristika má složitost O(n²) na
  trasu, je deterministická a pro reálné počty objednávek dává rozumné výsledky.
- **Práh vytížení + naléhavost:** Vlak se nevypraví hned s první objednávkou. Čeká se,
  dokud se nenaplní aspoň ze 70 %, aby se cena lokomotivy rozdělila mezi víc zákazníků.
  Nejpozději 72 h před preferovaným odjezdem ale objednávka odjede vždy. Protože se objednává
  aspoň 7 dní dopředu, má každá objednávka aspoň ~4 dny na spojení s dalšími.
- **Nejlevnější vhodná lokomotiva:** Lokomotivy jsou seřazené podle ceny a vybere se první,
  která utáhne hrubou hmotnost celé soupravy.
- **Rovnoměrné dělení ceny lokomotivy:** Dělení rovným dílem je jednoduché a pro zákazníka
  předvídatelné: čím víc objednávek, tím levněji.

#### Příklad

Trasa Praha → Ostrava, tři objednávky ve frontě (hrubé hmotnosti a okna zjednodušeně):

| Objednávka | Hrubá hmotnost | Preferovaný odjezd | Preferovaný příjezd |
|------------|---------------:|--------------------|---------------------|
| A          | 900 t          | 10. 1. 08:00       | 14. 1. 08:00        |
| B          | 800 t          | 11. 1. 06:00       | 15. 1. 12:00        |
| C          | 700 t          | 13. 1. 10:00       | 16. 1. 10:00        |

- Při délce trasy 360 km je jízdní doba T = 6 h, okno A je tedy 10. 1. 08:00 – 14. 1. 02:00.
- Seed A přibere B (1 700 t, průnik oken 11. 1. 06:00 – 14. 1. 02:00) a C (2 400 t ≤ 3 200 t,
  průnik 13. 1. 10:00 – 14. 1. 02:00, tedy stále neprázdný).
- Vytížení 2 400 / 3 200 = 75 % ≥ 70 % → vlak se vypraví.
- Lokomotiva: nejlevnější s ≥ 2 400 t je TRAXX F140 MS (38 000 Kč), na objednávku
  12 666,67 Kč.
- Odjezd je začátek průniku 13. 1. 10:00, nakládka začíná 13. 1. 04:00, příjezd je
  13. 1. 16:00 a vykládka končí 13. 1. 22:00.

Kdyby byla ve frontě jen objednávka A, zůstala by tam (vytížení 28 %) do doby 72 h před
svým preferovaným odjezdem. Pak by odjela sama s nejlevnější lokomotivou, která ji utáhne
(EffiShunter, 18 000 Kč).

### 8.5 Životní cyklus objednávky

```mermaid
stateDiagram-v2
    [*] --> IN_QUEUE : POST /orders
    IN_QUEUE --> IN_QUEUE : PUT /orders/{id} (přepočet)
    IN_QUEUE --> CANCELLED : POST /orders/{id}/cancel
    IN_QUEUE --> CONFIRMED : sestavení vlaku
    IN_QUEUE --> EXPIRED : sestavení vlaku (nelze splnit)
    CONFIRMED --> IN_TRANSIT : sync stavů (odjezd vlaku ≤ teď)
    IN_TRANSIT --> DELIVERED : sync stavů (příjezd vlaku ≤ teď)
```

- Každá změna stavu se zapíše do `order_status_history`.
- Objednávky se nemažou. Zrušení je stav `CANCELLED`, takže přehledy i statistiky zůstávají
  úplné.
- Synchronizace stavů (`OrderStatusSyncServiceImpl`, každých 30 min) posouvá potvrzené
  objednávky podle jízdních časů vlaku. Pokud server delší dobu neběžel a vlak mezitím už
  i dorazil, objednávka projde oběma přechody najednou a zákazník dostane jen e-mail
  o doručení.

### 8.6 Validace vstupů

Server validuje vždy (`OrderValidator`). Frontend stejná pravidla kontroluje předem
(`order.validators.ts`), aby uživatel dostal okamžitou odezvu.

| Pravidlo                         | Hodnota                                                         |
|----------------------------------|-----------------------------------------------------------------|
| název                            | neprázdný, max. 100 znaků                                       |
| objem                            | 1–3 000 m³, krok 0,5                                            |
| hmotnost                         | 1–1 500 t, krok 0,5                                             |
| stanice                          | výchozí ≠ cílová, mezi nimi musí existovat trasa               |
| preferovaný odjezd               | ≥ půlnoc (Europe/Prague) dne *dnes + 7 dní*                     |
| preferovaný příjezd              | > odjezd a ≥ odjezd + 3 dny                                     |
| úprava s odjezdem do 7 dní       | odjezd lze ponechat nebo posunout později, ne dříve             |
| úprava / zrušení                 | jen ve stavu `IN_QUEUE`, jinak `409 Conflict`                   |

---

## 9. E-mailové notifikace

Modul `notification` skládá HTML e-maily (`OrderEmailTemplates`) a odesílá je přes SMTP
(`SmtpEmailSender`) asynchronně přes frontu (`AsyncEmailDispatcher`). Neúspěšné odeslání se
opakuje (3 pokusy, prodleva 30 s × číslo pokusu), potom se chyba jen zaloguje.

| Událost                 | Spouštěč                       |
|-------------------------|--------------------------------|
| objednávka vytvořena    | `CreateOrderUseCase`           |
| objednávka upravena     | `UpdateOrderUseCase`           |
| objednávka zrušena      | `CancelOrderUseCase`           |
| objednávka potvrzena    | sestavení vlaků                |
| nelze zrealizovat       | sestavení vlaků (s důvodem)    |
| v přepravě              | synchronizace stavů            |
| doručeno                | synchronizace stavů            |

Konfigurace je v sekci `mail` v `application.yaml`. Lokálně se používá Mailpit (SMTP
`localhost:1025`, webové rozhraní `http://localhost:8025`).

---

## 10. REST API

Všechny endpointy jsou pod `/api` a vyžadují `Authorization: Bearer <JWT>`. Interaktivní
dokumentace (OpenAPI) je na `http://localhost:8080/docs/swagger`.

Související entity se načítají volitelně hlavičkou `Include`, např.
`Include: trainSet,cargoType,station,user,wagon,railwayNode,locomotive`.

| Metoda | Cesta                                 | Role      | Popis                                                       |
|--------|---------------------------------------|-----------|-------------------------------------------------------------|
| GET    | `/stations/search?query=&page=&size=` | všichni   | fulltextové hledání stanic (bez diakritiky)                 |
| GET    | `/stations/{id}`                      | všichni   | detail stanice                                              |
| GET    | `/cargo-types/all`                    | všichni   | typy nákladu                                                |
| POST   | `/orders/calculate`                   | všichni   | kalkulace vagónů, trasy a ceny bez uložení                  |
| POST   | `/orders`                             | customer  | vytvoření objednávky → `201`                                |
| GET    | `/orders/search?page=&size=&userId=`  | všichni   | stránkovaný přehled (zákazník jen své, admin může filtrovat)|
| GET    | `/orders/{id}`                        | vlastník / admin | detail včetně historie stavů                         |
| PUT    | `/orders/{id}`                        | vlastník / admin | úprava (jen `IN_QUEUE`, jinak `409`)                 |
| POST   | `/orders/{id}/cancel`                 | vlastník / admin | zrušení (jen `IN_QUEUE`) → `204`                     |
| GET    | `/train-sets/search?page=&size=`      | admin     | přehled vlaků                                               |
| GET    | `/train-sets/{id}`                    | admin     | detail vlaku s objednávkami                                 |
| POST   | `/train-sets/assemble`                | admin     | ruční spuštění sestavení vlaků                              |
| GET    | `/users/search?page=&size=`           | admin     | uživatelé se statistikami objednávek                        |
| PATCH  | `/users/{id}/block`                   | admin     | blokace / odblokování (`{"isBlocked": true}`)                 |

---

## 11. Webový klient

Angular 22, standalone komponenty, signály a signal stores, Angular Material, SCSS. Stránky
se kromě úvodní načítají líně (`loadComponent`).

| Cesta                       | Komponenta      | Role               |
|-----------------------------|-----------------|--------------------|
| `/`                         | `Home`          | veřejná            |
| `/order-overview`           | `OrderOverview` | customer, admin    |
| `/order-overview/:id`       | `OrderDetail`   | customer, admin    |
| `/order-overview/:id/edit`  | `EditOrder`     | customer, admin    |
| `/new-order`                | `NewOrder`      | customer           |
| `/train-overview`           | `TrainOverview` | admin              |
| `/train-overview/:id`       | `TrainDetail`   | admin              |
| `/users`                    | `UsersOverview` | admin              |

- **Autentizace**: `angular-auth-oidc-client` (PKCE). `roleGuard` nepřihlášeného uživatele
  přesměruje na Keycloak a po přihlášení ho vrátí na původní stránku.
- **Konfigurace** (URL Keycloaku, client ID) se načítá za běhu z `public/config.json`, takže
  ji lze změnit bez nového buildu. Dev server přeposílá `/api` na `localhost:8080`
  (`proxy.conf.json`).
- **Formulář objednávky** (`OrderForm`) je společný pro novou objednávku i úpravu
  (`order-calculation.feature.ts`). Postup je dvoukrokový: kalkulace → souhrn → odeslání.
- **Mapa trasy** (`RouteMap`) vykresluje sled uzlů trasy nad podkladem OpenStreetMap
  knihovnou Leaflet.
- **Zpracování chyb**: `api-error.interceptor` převádí HTTP chyby na lokalizované hlášky.
  `retry.interceptor` opakuje GET požadavky jen při chybě serveru nebo výpadku spojení.
- **Lokalizace** cs/en přes `ngx-translate` (`public/i18n/*.json`), světlý a tmavý režim.

---

## 12. Spuštění a vývoj

Celá aplikace v kontejnerech vyžaduje jen Podman (+ podman-compose):

```sh
make up     # sestaví obrazy serveru a webu a spustí vše, aplikace běží na http://localhost:4200 a https://localhost:4443
```

Porty, hesla a další nastavení kontejnerů jsou v souboru `.env` (mimo git). Při prvním spuštění ho
`make` vytvoří z `.env.example`; při volání `podman compose` napřímo je potřeba ho nejdřív zkopírovat.
`docker-compose.yml` výchozí hodnoty nemá a bez nastavené proměnné skončí chybou.

Při prvním startu server nahrává data do databáze (~90 MB SQL), do té doby API vrací `502`.
Web v kontejneru obsluhuje nginx (`web/nginx.conf.template`), který předává `/api` serveru.
Po změně kódu je potřeba `make up` spustit znovu.

Pro HTTPS se při prvním startu vytvoří self-signed certifikát ve `web/certs/` (mimo git), prohlížeč
proto zobrazí varování. Vlastní certifikát (např. z `mkcert`) se použije, když se do této složky
uloží jako `server.crt` a `server.key` a kontejner `web` se restartuje.

Pro vývoj se server a web spouští lokálně, navíc je potřeba JDK 25 (nebo `server/.jdk`)
a Node.js + npm. Kontejnery `server` a `web` přitom nesmí běžet, používají stejné porty.

```sh
# 1. infrastruktura: PostgreSQL (pgRouting), pgAdmin, Keycloak, Mailpit
make infra

# 2. server: při prvním startu Flyway vytvoří schéma a nahraje data (~90 MB SQL)
cd server && ./gradlew run          # http://localhost:8080

# 3. frontend
cd web && npm install && npm start  # http://localhost:4200
```

| Služba      | Adresa                           | Přístup                              |
|-------------|----------------------------------|--------------------------------------|
| aplikace    | http://localhost:4200            | uživatelé z `keycloak/README.md`     |
| aplikace (HTTPS) | https://localhost:4443      | jen v kontejneru, self-signed certifikát |
| API, Swagger| http://localhost:8080/docs/swagger |                                    |
| Keycloak    | http://localhost:8180/admin      | `admin` / `password`                 |
| pgAdmin     | http://127.0.0.1:5050            | `admin@example.com` / `password`     |
| PostgreSQL  | 127.0.0.1:5432, db `feicargo`    | `app` / `password`                   |
| Mailpit     | http://localhost:8025            |                                      |

- `make down` zastaví kontejnery a smaže databázi (volumes).
- Keycloak běží bez perzistence a realm se při každém startu importuje z
  `keycloak/realm-feicargo.json`. Změny se proto dělají v tomto souboru.
- Migrace se nikdy needitují zpětně, každá změna je nový soubor
  `V<major>_<minor>_<patch>__<popis>.sql`.
- Kontrola stylu serveru: `./gradlew ktlintCheck` / `ktlintFormat`.

---

## 13. Testování

| Část     | Nástroj                                     | Příkaz                          |
|----------|---------------------------------------------|---------------------------------|
| server   | JUnit, Testcontainers (PostgreSQL + pgRouting), vlastní vydavatel testovacích JWT | `cd server && ./gradlew test` |
| web      | Vitest (`@angular/build:unit-test`)         | `cd web && npm test`            |

- **Jednotkové testy serveru** ověřují doménovou logiku (validace, ceny, skládání vlaků,
  synchronizace stavů, e-maily, Keycloak) bez databáze a kontejnerů; repozitáře a služby
  nahrazují třídy z `util/InMemoryRepositories.kt` a `util/FakeServices.kt`.
- **Repozitářové testy** (`ExposedRepositoryTest`) běží proti skutečné databázi
  v kontejneru se stejnými migracemi.
- **E2E testy API** (`E2ETest`) spouští aplikaci Ktor s testovacími tokeny (`TestTokenIssuer`,
  `TestUser`) a ověřují celý řetězec route → controller → use case → databáze.
- Frontend má testy validátorů objednávky, interceptoru chyb a tabulky objednávek.

---

## 14. Omezení a možná rozšíření

- **Spojují se jen objednávky se shodnou trasou:** Objednávky s trasou ležící *na trase* jiné
  (např. Pardubice → Ostrava ve vlaku Praha → Ostrava) se nespojují. Rozšířením by bylo
  porovnávání podposloupností uzlů a vlak s mezizastávkami.
- **Hladová heuristika** nehledá globálně optimální rozdělení objednávek. Pro větší objemy lze
  zvážit ILP/CP solver (např. OR-Tools).
- **Jeden typ vagónu na typ nákladu:** Výběr by mohl minimalizovat cenu mezi více vhodnými
  typy a hlídat i `gross_weight_limit` vagónu, který se zatím nepoužívá.
- **Jízdní doba** se odhaduje konstantní průměrnou rychlostí 60 km/h. Neberou se v úvahu
  maximální rychlost lokomotivy, traťové rychlosti ani kapacita tratí a lokomotiv (každý vlak
  dostane lokomotivu bez ohledu na to, zda je v daném čase volná).
- **Graf je neorientovaný a bez omezení:** Neuvažuje elektrifikaci, rozchod (úzkorozchodné
  tratě jsou v grafu spolu s normálními), sklonové poměry ani zákazy pro nákladní dopravu.
- `find_shortest_path` sestavuje pro pgRouting graf celé sítě při každém volání. Pro vyšší
  zátěž by pomohla cache tras mezi dvojicemi stanic nebo předpočítané kontrakční hierarchie
  (`pgr_contraction`).
