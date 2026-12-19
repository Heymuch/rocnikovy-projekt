# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

FEICargo: ordering of rail freight transport (university year project, UPCE, team of four). A customer enters cargo, two stations and a time window; the system picks wagons, finds a route on the real Czech railway network, prices it, and later merges queued orders into shared trains. Documentation, code comments and commit messages are written in **Czech**; code identifiers, API messages and server test names are in English.

Angular SPA (`web/`, :4200) → Ktor/Kotlin REST API (`server/`, :8080) → PostgreSQL + pgRouting, with Keycloak for auth and SMTP for notifications.

`project.md` is the detailed design document (pricing formulas, train assembly algorithm, order lifecycle, permission matrix, endpoint list); read the relevant section before changing domain logic and update it along with the code. It lags behind in places (e.g. the header is `X-Include`, not `Include`; train assembly runs hourly, not daily), so the code wins.

## Local stack

Runs with **Podman** (not Docker) via `docker-compose.yml`:

```sh
make up     # podman compose up --build — everything including server (:8080) and web (:4200), foreground
make infra  # only postgres, pgAdmin, Keycloak, Mailpit; for running server and web locally
make down   # podman compose down --volumes — also WIPES the database
```

- PostgreSQL: `127.0.0.1:5432`, db `feicargo`, user `app` / `password`
- pgAdmin: http://127.0.0.1:5050 (`admin@example.com` / `password`)
- Keycloak: http://localhost:8180 (`admin` / `password`). Realm `feicargo` is imported from `keycloak/realm-feicargo.json` on every container start and there is no volume, so admin-console changes are lost; edit the JSON instead. App users (password `Password123!`) are listed in `keycloak/README.md`.
- Mailpit (outgoing e-mails): http://localhost:8025, SMTP on 1025
- `docker-compose.yml` takes ports and credentials from `.env` (git-ignored; `make` creates it from `.env.example`) and has no defaults: a missing variable is an error (`${VAR:?}`). Add new variables to `.env.example`, and tell the user to add them to their existing `.env`.
- Containerized `server` is configured by environment variables in `docker-compose.yml` (defaults in `application.yaml` are for a local run). The JWT issuer must stay the browser-visible `localhost:8180`, while the server calls Keycloak at `keycloak:8080`. `web` is nginx serving the production build and proxying `/api` (`web/nginx.conf.template`), over HTTP (:4200) and HTTPS (:4443). The certificate is read from `web/certs/` (git-ignored) and generated as self-signed if missing. Both origins must be allowed in the realm JSON.
- There is no migration container: the server runs Flyway on startup, so the schema exists only after the server has been started once (the first start loads ~90 MB of SQL).

## Server (`server/`)

```sh
cd server
./gradlew run
./gradlew test                                          # everything; needs a container runtime
./gradlew test --tests '*CancelOrderE2ETest'            # one class
./gradlew test --tests '*CancelOrderE2ETest.reject repeated cancellation'   # one test
./gradlew ktlintCheck                                   # ktlintFormat to fix
```

JDK 25. `server/Makefile` wraps the same tasks with the JDK from `server/.jdk` (git-ignored); `make check` and `make assemble` pipe through `tee`, so they exit 0 even when Gradle fails.

### Architecture

Ktor modules are listed in `application.yaml` and **load in that order**: database → dependency injection → serialization → status pages → authentication → routing → scheduling. The DB module runs Flyway over JDBC as role `flyway` (Flyway has no R2DBC support), then connects Exposed through an R2DBC pool as role `app`.

Each feature package (`order/`, `trainset/`, `station/`, `user/`, …) has the same layers, and a request flows through them:

- `api/rest/<Feature>.kt` — type-safe `@Resource` URLs
- `api/rest/route` — role checks, parameter parsing, OpenAPI `describe {}`
- `api/rest/controller` — one controller per endpoint; DTO ↔ domain, maps results to HTTP codes
- `usecase` — `UseCase<Context, Result>`; expected failures are variants of a sealed `Result`, invalid input throws `IllegalArgumentException` (→ 400 in `StatusPages.kt`)
- `service` — domain logic shared by use cases (interface + `implementation/`)
- `persistence` (interfaces) and `persistence/exposed` (tables, implementations)

Adding an endpoint therefore also means registering its classes in `application/di/{Repositories,Services,UseCases,Controllers}.kt` and its route in `application/Routing.kt`.

Things that are easy to get wrong:

- **Transactions** are opened by use cases/services via `TransactionManager.newTransaction`; repositories assume one is active. Keep slow work (route search) and Keycloak calls outside of transactions that lock rows, then re-read the order with `forUpdate = true` and re-check its state (see `UpdateOrderUseCase`).
- **E-mails** are sent only after the transaction commits; the train assembly collects them as pending and sends them at the end.
- **`X-Include` header**: responses contain only IDs; related entities are returned in `extend` when the client lists them (`trainSet,station,…`, enum `Include`). `OrderRelationsLoader` does the loading.
- `UseCase` and `Controller` must not extend `suspend` function types (Ktor DI crashes on them).
- Exposed queries are mutable, so repositories build a new one per call.
- **Auth**: everything under `/api` requires a Keycloak JWT. `UserAccessPlugin` upserts the user into `users` from token claims on each request and returns 403 to blocked ones. `users.is_blocked` is the source of truth and is propagated to Keycloak, also periodically, because Keycloak loses its state on restart.
- **Routes** come from the SQL function `find_shortest_path` (`pgr_dijkstra`). The node sequence stored in `order_routes.route` is also the key by which orders are grouped into trains.
- Order limits exist twice: `OrderValidator.kt` on the server and `order.validation.ts` / `order.validators.ts` in the web; change both.

Swagger UI: http://localhost:8080/docs/swagger (basic auth `swagger` / `password`).

### Tests

Repository and E2E tests run against a real pgRouting container (Testcontainers) with the production migrations, including the seed data. With Podman, its socket must be running and `DOCKER_HOST` must point to it (`unix:///run/user/<uid>/podman/podman.sock`). The compose stack is not needed.

- Unit tests (services, use cases, validation, e-mail templates) need no container: `runBlocking<Unit> { }` with the fakes from `util/InMemoryRepositories.kt` and `util/FakeServices.kt` and entities from `util/SampleData.kt`; no mocking library. `FakeTransactionManager` fails the test when a repository is called outside of a transaction, or an e-mail, Keycloak or order calculation inside of one.
- `ExposedRepositoryTest` → `repositoryTest { }`: each test is rolled back.
- `E2ETest` → `e2eTest { client -> }`: starts the whole application without the scheduler, with `FakeKeycloak`, `TestTokenIssuer` and `TestEmailSender`; afterwards the tables listed in `TestDatabase.mutableTables` are restored. Add a table there if the application starts writing to it.
- `TestData.kt` holds IDs of seeded stations, orders and train sets from `V01_00_80__insert_complex_test_data.sql`. Those rows have fixed calendar dates, so derive time-sensitive test input from `daysFromNow()`.

## Database & migrations

- ER diagram: `database/README.md`.
- Plain SQL in `server/src/main/resources/database/migration/` (`structure/` for schema, `data/` for seed data), named `V<major>_<minor>_<patch>__<description>.sql`.
- Never edit an already-applied migration; add a new versioned file instead (Flyway checksum validation fails otherwise).
- The railway nodes, graph and stations migrations are copies of the SQL generated in `openstreetmap/sql/` — regenerate there and copy over as a new migration version. Don't open these files whole (tens of MB).
- `database/init/` creates the `flyway` role and the `pgrouting` extension (needs a superuser). The postgres image runs it **only when the data volume is first initialized**.
- SQL style: lowercase keywords, double-quoted identifiers, plural table names.

## Web (`web/`)

Angular 22 (standalone components, signals, OnPush), Angular Material, NgRx Signal Store, Vitest.

```sh
cd web
npm start                       # dev server :4200, proxies /api to localhost:8080
npm run build
npm test -- --watch=false       # all tests, single run
npx ng test --watch=false --include "src/app/order/order.validators.spec.ts"   # one file
npm run test:integration        # only src/integration/
npx prettier --check <files>    # 100 columns, single quotes; some existing files don't pass
```

- Data flow: component → `*.store.ts` (`signalStore` with `rxMethod` + `tapResponse`) → `*.service.ts` (extends `ApiService`, returns DTOs) → `*.transformer.ts` (joins the `extend` lists into view models). Shared store features: `withPagination`, `withOrderCalculation`.
- Errors in stores are **translation keys** chosen by `apiErrorKey(err, fallback, { 409: '…' })`. 401, 5xx, connection failures and blocked accounts are already reported globally by `apiErrorInterceptor`.
- Every UI text goes to both `public/i18n/cs.json` and `en.json`.
- Pages are lazy-loaded in `app.routes.ts` and protected by `roleGuard` with `data.roles`.
- Import with absolute `src/app/…` paths, relative only within the same directory or below. `src/styles/` is only for theme and shared patterns; component styles belong in the component's own `.scss`.
- Keycloak URL and client ID are read at runtime from `public/config.json`.
- Integration tests (`src/integration/`) start the whole app with the real `appConfig` and only fake HTTP and OIDC (`startApp`, `app.respond(…)`). They fail on unanswered requests and unexpected `console.error`, and the date is fixed to 1 December 2026.

## OpenStreetMap railway pipeline (`openstreetmap/`)

Only needed to regenerate the railway network. Python 3 stdlib only. Default paths are relative (`./json/`, `./csv/`), so **run the scripts from inside `openstreetmap/`**. JSON/CSV outputs are git-ignored, the generated `sql/*.sql` files are committed.

```sh
python3 get_stations.py        # Overpass → json/railway_stations.json
python3 get_rails.py           # Overpass → json/railway_rails.json (rail + narrow_gauge, no service tracks)
python3 rail_segments.py       # rails → csv/rail_segments.csv (undirected edges between GPS points, metres)
python3 station_segments.py --max-distance 60   # splices stations into rail_segments.csv IN PLACE
python3 station_path.py --from "Cheb" --to node/3036772660   # Dijkstra over the CSV, for checking the graph
python3 segments_to_sql.py -i csv/rail_segments.csv   # → sql/railway_nodes.sql + sql/railway_graph.sql
python3 stations_to_sql.py -i csv/rail_segments.csv   # → sql/stations.sql (named, unique stations that are graph nodes)
```

- `station_segments.py` rewrites its input, so re-run `rail_segments.py` before running it again.
- Node IDs are deterministic: `uuid5(NIL, "<int(lat*1e7)>,<int(lon*1e7)>")`. A station shares the ID of its node (FK `stations.id → railway_nodes.id`).
- `openstreetmap/Makefile` is partly stale: several targets call scripts that no longer exist, and `segments_to_sql`/`stations_to_sql` run without the `-i` argument shown above.

## Conventions

`.editorconfig`: LF, final newline, 4-space indent (2 in `web/`), tabs in `Makefile`.
