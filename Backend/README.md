# Textadventure Backend

Delivery authentication groundwork (`E10-07`, `E13-08`, partial): `CurrentPlayerResolver.resolveHandle(request)` authenticates the existing single bearer header and returns an internal `PlayerSessionHandle`. It retains only a token digest and server-selected player ID, with redacted diagnostics. `PlayerSessionService.revalidate(handle)` rechecks storage, absolute expiry and unchanged identity binding. No raw token is retained by the handle or exposed in HTTP metadata. Session errors explicitly use JSON, including requests accepting SSE. Tests: `PlayerSessionHandleTest` and `SessionControllerTest`. The transport/publication step follows separately; this change adds no endpoint or gameplay producer.

REST-API-Grundstruktur mit PostgreSQL/JDBC-Anbindung, Flyway, persistenten Spieleridentitäten/Sessions, einem deterministischen Parser für `look` und Bewegungsrichtungen sowie reinen Tile-Bewegungsregeln. Die Persistenzschicht speichert Welt-/Raum-/Tile-Definitionen, Laufzeit-Welt-/Spielerpositionen und getrennte Authentifizierungsdaten. Die Ausführung von Spielbefehlen über die API und KI sind noch nicht implementiert.
Java 21 + Spring Boot, gebaut mit Maven.

## Voraussetzungen

- Java (JDK) 21
- Docker mit laufender Engine für PostgreSQL und die Integrationstests (unter Windows: Docker Desktop mit Linux-Containern)
- Maven muss **nicht** installiert sein: Der Maven Wrapper (`mvnw` / `mvnw.cmd`) lädt die passende Version beim ersten Aufruf selbst herunter.

## Starten

Alle folgenden Befehle werden in `Backend/` ausgeführt.

### Backend und Datenbank mit Compose

1. `.env.example` nach `.env` kopieren (PowerShell: `Copy-Item .env.example .env`, macOS/Linux: `cp .env.example .env`). Eine vorhandene `.env` beibehalten.
2. In `.env` ein eigenes `POSTGRES_PASSWORD` setzen. Die Datei ist von Git und Docker-Build-Kontexten ausgeschlossen; nicht committen.
3. `docker compose up --build` ausführen.

Compose konfiguriert die Verbindung des Backends zur Datenbank und wartet auf deren Health-Check. Ohne Passwort bricht die Compose-Konfiguration ab. Der bestehende benannte Datenträger `db-data` bleibt erhalten. Der Datenbankport ist nur auf `127.0.0.1` veröffentlicht; das Backend erreicht PostgreSQL intern über `db:5432`.

Bei einem bestehenden Datenträger müssen Datenbankname, Benutzer und Passwort zu dessen vorhandener Konfiguration passen. Geänderte `POSTGRES_*`-Werte ändern bestehende Datenbankkonten nicht. Keine Volumes löschen oder neu initialisieren, um Anmeldedaten zu ändern; Änderungen an bestehenden Konten separat abstimmen. `docker compose down` erhält den Datenträger; `down -v` würde ihn löschen.

### Published image from repository root

The repository-root `compose.yaml` instead runs the published combined image on port 8367 with `unless-stopped` restart behavior. It requires all three `SPRING_DATASOURCE_*` values below from the shell or a private root `.env`; its database must already exist and be reachable from the container. Run `docker compose config --quiet` before `docker compose up -d` from the root. It does not build this checkout or create PostgreSQL. Use the component Compose setup above for local backend/database builds. Private `.env` and `.env.*` files are excluded from the backend build context (`E15-03`).

### Backend lokal mit Maven

Zuerst PostgreSQL starten (`docker compose up -d db`) oder eine vorhandene PostgreSQL-Instanz verwenden. Dann diese Umgebungsvariablen im Prozess/IDE setzen:

| Variable | Bedeutung |
|---|---|
| `SPRING_DATASOURCE_URL` | JDBC-URL, lokal z. B. `jdbc:postgresql://localhost:5432/textadventure` |
| `SPRING_DATASOURCE_USERNAME` | Datenbankbenutzer |
| `SPRING_DATASOURCE_PASSWORD` | Passwort dieses Benutzers |

Es gibt keine im Anwendungscode hinterlegten Zugangsdaten und keinen eingebetteten Datenbank-Fallback. Compose liest `.env`; Maven, die IDE und `java -jar` laden sie **nicht** automatisch. Für Compose verwendet `.env` die folgenden Variablen:

| Variable | Vorgabe / Zweck |
|---|---|
| `POSTGRES_DB` | `textadventure` |
| `POSTGRES_USER` | `textadventure` |
| `POSTGRES_PASSWORD` | Pflichtwert, keine Vorgabe |
| `POSTGRES_PORT` | `5432`, veröffentlichter lokaler Datenbankport |

Bei abweichendem Datenbanknamen oder Port die lokale JDBC-URL entsprechend anpassen. Danach starten:

```bash
./mvnw spring-boot:run        # macOS / Linux / Git Bash
.\mvnw.cmd spring-boot:run    # Windows PowerShell
```

Das Backend läuft dann auf http://localhost:8080.

- http://localhost:8080/api/hello – Test-Endpunkt
- http://localhost:8080/api/help – Lese-Endpunkt mit englischer API-Hilfe
- `POST http://localhost:8080/api/sessions` – Neue Spieleridentität und Session anlegen
- `GET/DELETE http://localhost:8080/api/sessions/current` – Session fortsetzen bzw. widerrufen (Bearer-Header)
- `POST http://localhost:8080/api/commands` – Befehlstext mit authentifizierter Spieleridentität übergeben
- http://localhost:8080/actuator/health – Health-Check (inkl. `/liveness` und `/readiness`)

Der Backend-Start benötigt eine erreichbare PostgreSQL-Datenbank mit gültigen Zugangsdaten. `/api/hello` und `/api/help` bleiben öffentlich; `/api/commands` benötigt jetzt eine gültige Session. `/actuator/health/readiness` berücksichtigt die Datenbankverbindung; Liveness prüft weiterhin nur den Prozesszustand. Health-Details und Zugangsdaten werden nicht öffentlich ausgegeben.

## Datenbank und Migrationen

Spring Boot konfiguriert den JDBC-Verbindungspool und führt Flyway vor erfolgreichem Start aus. Falsche Zugangsdaten, Verbindungs- oder Migrationsfehler verhindern den Start. Die Persistenzgrundlage für `E11-01`–`E11-05`, `E12-01`–`E12-04` und `E10-04` ist unten beschrieben; diese Anforderungen sind damit nicht vollständig erfüllt.

Produktionsmigrationen gehören nach `src/main/resources/db/migration/`. V1 erstellt Welt-/Spielerzustandstabellen, V2 ergänzt Identitäten/Sessions und die vom Migration Owner bereitgestellte `V3__create_world_clock.sql` ergänzt Clock-Anker für bestehende Shared Worlds. V1/V2 bleiben unverändert. Keine Migration fügt Inhalte oder Spieler ein. JDBC bleibt die verwendete Persistenztechnik; JPA wird dafür nicht zusätzlich benötigt. Weitere Schemaänderungen und die Nummerierung bleiben beim Persistence-Team. Flyway verwaltet seine eigene `flyway_schema_history`-Tabelle.

Flyway validiert bereits ausgeführte Migrationen; später stets eine neue Versionsdatei ergänzen, keine angewendete Datei ändern. `clean` ist deaktiviert, automatisches Baseline-Anlegen ebenfalls. Ein bereits befülltes Schema ohne Flyway-Historie benötigt eine ausdrücklich abgestimmte Übernahme; es wird nicht stillschweigend als migriert angenommen. Spring-SQL-Initialisierung ist deaktiviert. Es werden beim Start keine bestehenden Daten zurückgesetzt oder gelöscht (`E11`, Grundlage).

Die Testmigration unter `src/test/resources/db/test-migration/` erstellt ausschließlich eine Testtabelle. Sie ist nicht Teil des Laufzeit-JARs und wird von der Anwendungskonfiguration nicht geladen.

The merge keeps backend's existing V1 unchanged and adds sessions as V2. An existing backend V1 database receives only the additive session tables; existing definitions and runtime player rows are preserved. A database initialized using the standalone `player-sessions` branch's former `V1__create_player_sessions.sql` has a different migration history and needs explicitly reviewed reconciliation before running this merged backend. Do not run `repair`, change history/checksums, drop tables or reset volumes automatically. Rebuild once with `.\mvnw.cmd -B clean verify` (Linux/macOS: `./mvnw -B clean verify`) after switching from that branch so stale V1 session resources are removed from `target/`.

## Persistence contracts and ER model

This is the minimum persistence foundation, not a playable game or a complete implementation of `E11`/`E12`. The team authorized choosing this model from the existing YAML keys and tile domain. No separate UML artifact exists in this checkout: the mapping below covers World, Room, Tile, and Player only. Full UML reconciliation and the Item/NPC/Quest/Event model required by `E12-03` remain team work.

```mermaid
erDiagram
    WORLD_DEFINITION ||--o{ ROOM_DEFINITION : defines
    ROOM_DEFINITION ||--o{ TILE_DEFINITION : contains
    WORLD_DEFINITION o|--|| TILE_DEFINITION : "selects one spawn"
    WORLD_DEFINITION ||--o| SHARED_WORLD : instantiated_as
    SHARED_WORLD ||--o{ PLAYER_STATE : contains
    TILE_DEFINITION ||--o{ PLAYER_STATE : current_position
    WORLD_DEFINITION {
        text world_key PK
        text name
        text description
        text start_tile_key FK
    }
    ROOM_DEFINITION {
        text world_key PK,FK
        text room_key PK
        text name
        text description
    }
    TILE_DEFINITION {
        text world_key PK,FK
        text tile_key PK
        text room_key FK
        int x
        int y
        int z
        text description
        boolean walkable
    }
    SHARED_WORLD {
        text world_key PK,FK
    }
    PLAYER_STATE {
        uuid player_id PK
        text world_key FK
        text display_name
        text current_tile_key FK
        bigint version
    }
```

| Contract | Ownership and behavior |
|---|---|
| Definition keys | `worldKey`, room `key`, tile `key` map to `world_key`, `room_key`, `tile_key`. Room/tile keys are world-scoped. Tile coordinates are world-relative and unique within a world; room position can be derived from its tiles. Connections/access rules are deferred. |
| `WorldDefinitionRepository` | `upsertWorld`, `upsertRoom`, `upsertTile` update only definition columns; `findWorld`, `findRoom`, `findTile` return immutable persistence snapshots. These low-level methods are not a YAML importer or a game-rule validator. |
| `SharedWorldRepository` | `createIfAbsent(worldKey)` creates one runtime row per definition only when absent. `findByKey` reads it; `lockByKey` obtains a PostgreSQL row lock until transaction completion. The application will select one shared world; there are no world-selection HTTP endpoints. |
| `PlayerStateRepository` | `createIfAbsent(playerId, worldKey, displayName, initialTileKey)` inserts version 0 only when absent. Existing position, name, and version are preserved; reassigning an existing ID to a different world fails. `findById` restores the stored snapshot. Names are nonblank display text, not unique identities. |
| Player identity | `player_id` is supplied by trusted backend code. The verified session's `PlayerIdentity.id` is the ID to use for future runtime state creation/lookup; a server-owned ID may still be used for explicit demo initialization. Neither a name nor a client-selected UUID authorizes access. Session endpoints are documented below. |
| Versioned writes | `savePosition(playerId, worldKey, tileKey, expectedVersion)` changes only the position and atomically increments `version`. A missing/wrong-world/stale player fails with `OptimisticLockingFailureException`. Negative versions are rejected. No blind overwrite or automatic retry is provided. |
| Transactions | All repository writes and `lockByKey` require an existing Spring transaction (`MANDATORY`). `WorldTransactions.inWorld(worldKey, callback)` starts/joins a transaction, locks the runtime world, then invokes the callback. Resolve state and validate rules **inside** that callback before writing. A propagated runtime exception rolls back all changes. |

The intended engine integration is: resolve a trusted player ID, enter `WorldTransactions.inWorld`, load the latest state, let game logic validate its typed action, and persist approved changes using the loaded player version. When called as the outer transaction boundary, the method returns after commit; when joining a caller's transaction, the caller owns the final commit. The callback runs once. A rejected action can return without writing. Let persistence failures propagate; do not catch a failure and commit partial work. Use one world per write transaction and acquire its lock before any player/resource locks. Read-only view queries need no write lock; use a read-only application transaction with suitable isolation (for example `REPEATABLE_READ`) when several queries need one consistent snapshot. Do not call AI or other network services while holding the world lock. Publish future notifications after commit.

World-level serialization is a deliberately simple initial concurrency policy across backend processes. Optimistic player versions additionally reject stale snapshots. It does not itself implement collision rules or unique-item pickup (`E10-04` remains partial); future writes must follow this same transaction protocol. No unique constraint is imposed on player tile occupancy, because whether players collide is decided by game logic.

Definitions must be created together in an explicit transaction, ordered world → rooms → tiles → runtime world → optional players. Use Spring `TransactionTemplate` or an application `@Transactional` method for that initial setup; `inWorld` requires an existing runtime world. Subsequent definition synchronization must acquire that world's lock before updating definitions used by concurrent actions. The spawn foreign key is checked at commit, so an incomplete world cannot be saved. Room and player tile references must belong to the same world. Database constraints protect nonblank keys/names, required values, coordinates, references, and non-negative versions. Walkability, blocked state, adjacency, spawn suitability, and permitted actions remain importer/game-logic validations.

There is **no startup seed, reset, importer, or gameplay HTTP endpoint**. Fresh startup creates empty tables; authenticated `/api/commands` still returns 501. Calling `createIfAbsent` again preserves runtime records. Definition upserts cannot overwrite player rows. Referenced definitions cannot be deleted; key renames/deletions need importer validation or an explicit versioned migration. No production gameplay delete API is provided. Runtime blocking, inventory, NPCs, quests, events and server push require later migrations/features. The independent persistent clock is implemented below. Session creation/revocation does not create, change or delete `player_state`.

The persistence task owns production migration numbering. Sessions use V2 and world clocks use V3 referencing `shared_world`; the future importer uses the definition tables. Reserve the next migration only after checking the branch being integrated; never edit a migration already applied to a persistent database.

V2's `player_identity.id` and the runtime `player_state.player_id` share the server-assigned UUID contract, but there is deliberately no new foreign key or automatic backfill between those tables. Existing V1 runtime players are preserved and cannot be claimed by creating the same nickname. The future engine must explicitly initialize a runtime row for the authenticated UUID after world/spawn validation; session-only requests work without authored world data. A runtime row's stored display-name snapshot does not authorize access. Integrated position/inventory resume remains future work (`E11-05`, partial).

Verification from `Backend/` (Docker must be running):

```powershell
.\mvnw.cmd -B verify
# Targeted PostgreSQL persistence and startup checks:
.\mvnw.cmd -B "-Dtest=PersistenceIntegrationTest,TextadventureApplicationTests" test
```

Use `./mvnw` on Linux/macOS. Integration tests use disposable PostgreSQL containers and the real production migration. They cover mapping, constraints, explicit/idempotent creation, definition updates without runtime resets, transaction rollback, optimistic concurrency, world-lock serialization, and restart preservation. They do not prove actual container crash recovery or gameplay requirements. No Docker-dependent test is silently skipped.

## Persistent game clock

`time/GameClockService` implements continuous server-derived date/time and persistent scaling (`E08-01`–`E08-03`, `E08-05`, `E08-09`, `NFR-11`). `current(trustedWorldKey)` is read-only and returns `GameTime(date, time, day, elapsed, scaleVersion)` for the future authorized view API and scheduling layer. This service contract was agreed with the API developer; no clock or view HTTP endpoint is added. Client/AI input cannot set time. The command endpoint retains its existing authenticated `501` behavior.

The clock derives its value mathematically:

```text
elapsed = persistedBaseElapsed
        + floor((realNowUTC - persistedReferenceUTC) * 86400 / persistedRealDayDuration)
calendarDateTime = persistedStartDateTime + elapsed
```

Calculation uses integer nanoseconds with `BigInteger` intermediates, then returns a `Duration` with separate seconds/nanoseconds. This avoids floating-point drift and the approximately 292-game-year limit of a single nanosecond `long`. Fractional game nanoseconds are floored. The injected real `java.time.Clock` is sampled at microsecond precision, matching PostgreSQL timestamps on both reads and rebases. Reads never update the anchor or accumulate rounding error. There is no per-second task, tick table update, command-driven advancement or mutable process game clock. Inactivity and downtime are included in the UTC interval on the next read.

The default is exactly **20 real minutes = one game day**, or 72 game seconds per real second. The fictional calendar starts at `2000-09-01T08:00:00`, matching the authored YAML. `day` starts at 1 on that calendar date and increments at midnight: 20 real minutes later the date is `2000-09-02`, time `08:00`, day 2 and elapsed time one day. The game calendar has no real timezone or DST rules; the persisted real reference is an absolute UTC instant.

| Spring property | Environment alias | Default / behavior |
|---|---|---|
| `game.clock.real-day-duration` | `GAME_CLOCK_REAL_DAY_DURATION` | `PT20M`; positive real duration per game day, supported range one second through 365 days, including nanosecond fractions. |
| `game.clock.scale-version` | `GAME_CLOCK_SCALE_VERSION` | `1`; positive integer identifying the persisted scale revision. |
| `game.clock.start-date-time` | `GAME_CLOCK_START_DATE_TIME` | `2000-09-01T08:00:00`; ISO local game-calendar origin at microsecond precision. Used only when a clock is absent; changing an existing origin is rejected. |
| `game.clock.initialize-on-startup` | No custom alias | `true`; initialize/reconcile clocks for existing shared-world rows after Flyway. `false` is for deliberate maintenance or isolated test schemas and does not disable validation or alter persisted clocks. |

Explicit Spring configuration overrides the defaults; the listed environment aliases are expanded by `application.properties`, and command-line `--game.clock.*` settings can override them. Both Compose files pass the three clock variables to the backend; `Backend/.env.example` lists their defaults. For local Maven/JAR startup set variables in the process/IDE; Compose `.env` files are not automatically read by Maven. YAML is **not** a runtime configuration source in this slice. `Story/content-yaml/world.yaml` now has schema version 2, exact `realSecondsPerGameDay: 1200` and `scaleVersion: 1`; the obsolete `realSecondsPerGameMinute: 5` is removed. Other YAML types remain version 1. See [content documentation](../Story/content-yaml/README.md). A test parses the actual YAML and checks alignment with backend defaults; this does not package/import story content at runtime.

Persisted anchors govern every read. Startup and `initialize(worldKey)` use the following transition rules under the existing `WorldTransactions.inWorld` lock:

| Existing clock and requested settings | Result |
|---|---|
| Missing clock, existing shared world | Insert one anchor with elapsed zero and the configured date/rate/version. No world, player or authored content is created. |
| Same version, same rate and origin | Preserve the entire anchor; initialization is idempotent and downtime continues to count. |
| Same version, different rate | Reject and leave stored state unchanged. |
| Strictly higher version, same origin | Derive all elapsed time at the old persisted rate through the transition instant; save that elapsed base plus a new UTC reference/rate/version. Subsequent time uses the new rate, with no calendar jump. |
| Lower version or different origin | Reject and leave stored state unchanged; restore compatible settings rather than resetting data. |

For example, set `GAME_CLOCK_REAL_DAY_DURATION=PT10M` **and** `GAME_CLOCK_SCALE_VERSION=2`, then restart to change an existing version-1 world to a ten-minute day. Time during shutdown is first counted at the old twenty-minute rate. Restarting again with the same settings writes nothing. An older instance reading `current()` still derives from the latest stored anchor; restarting it with lower-version configuration fails clearly. Properties are fixed for the lifetime of an application context: editing an environment/file is not a live refresh operation. Configuration changes never reinterpret the entire historical interval at a new rate.

At startup, only existing `shared_world` rows are enumerated. A fresh empty database therefore has no clock rows and no seeded map. After the future importer validates/creates a world, it must call `initialize(worldKey)` explicitly; initialization of a nonexistent world fails. The future view layer must obtain the world key from authorized server state and call `current`; a read of an uninitialized clock fails instead of creating hidden runtime state. The importer must never upsert/reset the UTC anchor, elapsed base or scale during content replay. The YAML/importer developer agreed this boundary; loading YAML and mapping deployment overrides into that future import pipeline remain separate work.

The migration owner supplied additive `V3__create_world_clock.sql`; V1/V2 are unchanged. `persistence/JdbcGameClockStore` requires a transaction for writes and checks the expected scale version and unchanged calendar origin during replacement. The world lock serializes concurrent initialization/rebases across backend processes. Elapsed seconds/nanoseconds are separate columns, real-day duration is bounded nanoseconds, and UTC/calendar timestamps use PostgreSQL microsecond precision. No migration or startup path deletes or resets player state.

```mermaid
erDiagram
    shared_world ||--o| world_clock : has_clock
    world_clock {
        text world_key PK,FK
        timestamptz reference_instant
        bigint base_elapsed_seconds
        int base_elapsed_nanos
        timestamp start_date_time
        bigint real_day_nanos
        bigint scale_version
    }
```

Wall-clock behavior is explicit: if UTC time precedes the persisted reference, reads/initialization fail without changing state. Ordinary backward host-clock adjustments that remain after the reference can move derived time backwards; a disciplined host UTC clock is required. There is no distributed monotonic-clock or scheduler guarantee in this slice. Time/date arithmetic overflow also fails rather than wrapping or resetting the world.

Verification from `Backend/`:

```powershell
.\mvnw.cmd -B verify
# Deterministic clock/configuration/YAML checks without Docker:
.\mvnw.cmd -B "-Dtest=GameClockServiceTest,GameClockConfigurationTest,GameClockContentContractTest,MigrationResourcesTest" test
# PostgreSQL clock persistence, downtime, scale transitions and concurrency (Docker required):
.\mvnw.cmd -B "-Dtest=JdbcGameClockStoreTest,TextadventureApplicationTests" test
```

Use `./mvnw` on Linux/macOS. Unit/configuration tests cover 72× scaling, midnight/year rollover, fractional scaling, long elapsed values, inactivity, reconstructed services, persisted precedence, microsecond precision, version changes, rollback and invalid settings. PostgreSQL tests use injected clocks across application contexts for downtime/restart, unchanged row versions during reads/idempotent startup, concurrent initialization, CAS/constraints and safe scale transitions. Missing Docker is a test failure, never an automatic skip. NPC schedules (`E08-04`, `E06`), event execution/catch-up (`E07`), time-dependent access (`E08-07`/`E08-08`), YAML import and HTTP view integration remain deferred.

## Player identity and sessions

This slice implements `E10-05`, identity reconnects for `E10-07`, server-controlled request identity (`NFR-05`), and minimal identity data (`NFR-07`). `E11-05` is **partial**: returning requests resolve the existing UUID, and an internal position repository exists, but integrated position/inventory recovery and game rules are not implemented. The school-specific data-protection policy remains to be clarified. No account, password, email, IP address, user-agent or AI integration is added.

| Request | Contract |
|---|---|
| `POST /api/sessions` | JSON `{"playerName":"Explorer"}` creates a new player and credential atomically; returns `201` with `player`, `token`, `expiresAt`. No prior session is needed. |
| `GET /api/sessions/current` | Requires `Authorization: Bearer <token>`; returns `200` with `player` and `expiresAt`, never a token/hash. Reuse this on reconnect. |
| `DELETE /api/sessions/current` | Requires the bearer header; returns `204` and revokes only that credential. Player records and future saved state are preserved. |
| `POST /api/commands` | Requires the bearer header in addition to the existing command JSON. The resolved identity reaches the application service. Execution remains `501`. |

Creation response (illustrative; never put a real token in documentation or logs):

```json
{
  "player": { "id": "8dd332fb-8826-4491-96c2-76ca8420d001", "playerName": "Explorer" },
  "token": "<secret returned only by creation>",
  "expiresAt": "2026-12-25T12:00:00Z"
}
```

`playerName` must be a JSON string of 1–64 UTF-16 code units before trimming, contain a non-whitespace character and contain no ISO control characters. Leading/trailing Unicode whitespace is stripped. Nicknames are sufficient; do not enter personal details. Invalid types, names or JSON return `400` with a fixed English message. Non-JSON bodies return `415`. Names are nonunique display labels: **a name or UUID never authorizes access**. Extra identity fields in command JSON/query parameters cannot override the server-resolved player. Creation always creates a new UUID, including for a previously used name; clients must not use it as a reconnect operation.

Each token contains 32 cryptographically random bytes encoded as unpadded base64url. The server stores its SHA-256 hash only. Clients send it solely in a single Authorization header (scheme is case-insensitive); malformed, duplicate, missing, unknown, expired and revoked credentials get the same `401` message with `WWW-Authenticate: Bearer`. Cookies, body fields and URL/query tokens do not authenticate. Command body/type validation can return `400`/`415` before session resolution. Invalid requests never automatically create a player or fall back to a demo identity.

Expiry is absolute: the credential is invalid when `now >= expiresAt`, with no sliding extension on requests or restarts. The default lifetime is 30 days; set `APP_SESSIONS_TTL` (Spring property `app.sessions.ttl`) to e.g. `PT24H` or `30d`. Accepted values span one second to 365 days; invalid configuration fails startup. Configuration changes apply only to newly issued sessions. Timestamps use UTC and PostgreSQL microsecond precision. Local Maven/JAR processes read the variable directly; for Compose, pass it into the backend container using a Compose environment override (the current Compose file does not forward arbitrary host variables).

The returning client retains its token privately and calls `GET /api/sessions/current`, then uses the same header for commands. This resumes the UUID across connection loss, client restart and backend restart until expiry. **Lost, expired or revoked tokens cannot recover an identity by name.** There is no refresh, recovery or cross-device transfer workflow; creating a new session creates a different player. Expired rows and abandoned identities are retained; a retention/cleanup policy is future work and must preserve saved state.

Use HTTPS for any deployment beyond loopback development; configure TLS at the trusted reverse proxy or server and redact Authorization headers and creation response bodies in infrastructure logs. The backend's default port 8080 is plain HTTP for local development, so deployment must provide TLS. The API sets `Cache-Control: no-store` and `X-Content-Type-Options: nosniff` on API responses, including session errors. It issues no cookies and enables no cross-origin access. Bearer headers are explicitly attached by clients, so authentication does not rely on ambient cookie credentials. Keep tokens out of URLs, logs, shared files and AI context. Browser persistence remains a frontend decision: in-memory storage ends at reload; private retained storage is required for restart recovery and must account for script/XSS exposure. The frontend scaffold has no session UI/storage yet. Token possession grants access until expiry or revocation. There is no rate limiting on anonymous session creation in this slice. The bearer transport follows the header/security guidance in [RFC 6750](https://www.rfc-editor.org/rfc/rfc6750).

Agreed code boundaries:

- `domain/player/PlayerIdentity(UUID id, String playerName)` is server-assigned and has no HTTP dependency.
- `application/session/PlayerSessionStore` atomically creates identity + hashed credential, looks up `StoredPlayerSession` by hash, and revokes a hash without deleting the player. `persistence/JdbcPlayerSessionStore` implements this boundary transactionally; only the persistence developer owns production migrations.
- `application/session/PlayerSessionService` creates/authenticates/revokes tokens and checks expiry against an injectable `java.time.Clock`. It never reads or changes gameplay state. The raw token is returned only during creation; its Java `toString()` is redacted.
- `api/session/CurrentPlayerResolver.resolve(HttpServletRequest)` strictly reads the bearer header, calls that service and returns the authenticated player + expiry. Commands already use it. Future view and HTTP streaming endpoints must reuse it; no view/push endpoints are introduced here. Future long-lived streams must revalidate expiry/revocation using the same service before authorized delivery; a native browser WebSocket cannot directly set an Authorization header, so its eventual handshake contract still needs agreement. Do not put the token in a WebSocket URL.
- `GameCommandService.submit(PlayerIdentity player, String text)` receives the server-resolved identity and original text. It still performs no parsing or execution.

The current identity/session relationship (limited schema view, not the final gameplay UML/ER model):

```mermaid
erDiagram
    player_identity ||--o{ player_session : authenticates
    player_identity {
        uuid id PK
        varchar64 player_name "nonunique nickname"
    }
    player_session {
        varchar64 token_hash PK "SHA-256 hex; never raw token"
        uuid player_id FK
        timestamptz created_at
        timestamptz expires_at
    }
```

Foreign keys restrict identity deletion while sessions reference it; checks enforce nonblank/trimmed names, lowercase 64-digit hashes, and expiry after creation. V2 is additive and runs once; startup performs no identity/session resets, seeds or upserts. Resume never writes or overwrites player state.

PowerShell smoke check after starting PostgreSQL/backend (do not print `$session.token` or retain it in source files):

```powershell
$session = Invoke-RestMethod http://localhost:8080/api/sessions -Method Post -ContentType application/json -Body '{"playerName":"Explorer"}'
$sessionHeaders = @{ Authorization = "Bearer $($session.token)" }
Invoke-RestMethod http://localhost:8080/api/sessions/current -Headers $sessionHeaders
# Restart only the backend, retaining the PostgreSQL volume and this private token.
Invoke-RestMethod http://localhost:8080/api/sessions/current -Headers $sessionHeaders
# This authenticated command currently returns HTTP 501; it performs no action.
Invoke-RestMethod http://localhost:8080/api/commands -Method Post -Headers $sessionHeaders -ContentType application/json -Body '{"text":"look"}'
Invoke-RestMethod http://localhost:8080/api/sessions/current -Method Delete -Headers $sessionHeaders
# This now returns HTTP 401:
Invoke-RestMethod http://localhost:8080/api/sessions/current -Headers $sessionHeaders
```

For expiry smoke checks, start with `APP_SESSIONS_TTL=PT2S`, create a token, then repeat GET after two seconds; restore the default for normal development. Do not alter existing expiry rows to simulate reconnects.

## API-Hilfe

```http
GET /api/help
Accept: application/json
```

Antwort (`200 OK`):

```json
{
  "message": "Welcome to Textadventure.\n\nAvailable requests:\nGET /api/hello - Check the backend connection.\nGET /api/help - Read this help.\nPOST /api/sessions - Create a new player and receive a private session token.\nGET /api/sessions/current - Resume your player identity with your session token.\nDELETE /api/sessions/current - Revoke your session token.\nPOST /api/commands - Submit command text with your session token (execution is not implemented).\n\nSend your token in the Authorization: Bearer <token> header. Keep it private.\nA name alone cannot recover a player. Lost, expired or revoked tokens cannot resume an identity.\n\nGameplay commands are not available yet."
}
```

PowerShell: `Invoke-RestMethod http://localhost:8080/api/help`

Der Controller bildet nur die HTTP-Antwort ab. `application/HelpService` lädt den Text beim Start aus `src/main/resources/help/en.txt` als UTF-8; `api/dto/HelpResponse` definiert das JSON-Format. Zum Aktualisieren die Textdatei bearbeiten und die Anwendung neu bauen/starten. Der Endpunkt nimmt keine Befehle entgegen; `POST /api/help` liefert `405 Method Not Allowed`.

Dies ist eine kleine Grundlage für `E13-11`, noch kein spielinterner `help`-Befehl oder Spielerleitfaden. Die neue Hilfe liegt außerhalb des Java-Codes (`E13-02`); die bestehenden Frontend-Texte sind weiterhin fest im Code hinterlegt.

## Befehle entgegennehmen

```http
POST /api/commands
Content-Type: application/json
Authorization: Bearer <token>

{"text":"go north"}
```

Der Controller validiert die Anfrage, ermittelt die Spieleridentität über `CurrentPlayerResolver` und übergibt Identität und `text` unverändert an `application/GameCommandService.submit(PlayerIdentity player, String text)`. Diese Klasse ist der Einstiegspunkt für die spätere Anbindung des Parsers und der Game Engine. HTTP-DTOs bleiben in `api/dto/`; die Anwendungsschicht verwendet keine Controller oder HTTP-Antworttypen.

Die Game Engine ist noch nicht angeschlossen. Jede gültige, authentifizierte Anfrage erhält deshalb **`501 Not Implemented`**, keine Erfolgsbestätigung oder Warteschlangenzusage:

```json
{
  "message": "Commands cannot be executed yet. The game engine is not connected."
}
```

`text` muss ein JSON-String mit mindestens einem Nicht-Leerzeichen sein und darf höchstens 1000 UTF-16-Codeeinheiten lang sein (`String.length()` in Java). Leerzeichen werden nicht entfernt; das Limit gilt für den Originaltext. Fehlende, leere, überlange oder anders typisierte Werte sowie ungültiges JSON erhalten **`400 Bad Request`** mit einer festen englischen Meldung, ohne Eingabedaten oder technische Fehlerdetails zurückzugeben. Zahlen und Wahrheitswerte werden nicht in Text umgewandelt. Andere Content-Types wie `text/plain` erhalten `415 Unsupported Media Type`.

Die Befehls- und Session-Meldungen liegen in `src/main/resources/messages.properties`; das Textlimit ist in `api/dto/CommandRequest` definiert. Der Befehlsdienst parst und speichert nichts, ruft keine KI auf und führt keine Aktion aus. Die Spieleridentität kommt ausschließlich aus der serverseitig geprüften Session. Beim späteren Engine-Anschluss muss die Ergebnis-/HTTP-Statusbehandlung ergänzt werden; Client-Text ist keine autorisierte Aktion.

Beispiel für einen späteren Frontend-Aufruf (derzeit noch nicht in die Oberfläche eingebaut):

```javascript
const response = await fetch('/api/commands', {
  method: 'POST',
  headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${sessionToken}` },
  body: JSON.stringify({ text: 'go north' }),
});
const result = await response.json();
// sessionToken stammt aus POST /api/sessions; nicht im Quellcode hinterlegen.
// Auch bei 400/401/501 enthält die Antwort eine lesbare Meldung.
console.log(response.status, result.message);
```

Dies setzt nur die HTTP-Annahme von Freitext um (`E01-01`, teilweise), mit Typ-/Längenvalidierung (`NFR-06`) und verständlichen Fehlern (`NFR-10`). Die Grenze zwischen Frontend, API und späterer Spiellogik bleibt serverseitig (`E13-09`, `NFR-05`). AI-Interpretation und Spielregeln sind weiterhin offen.

## Command-Parser (erster Game-Logic-Schritt)

The parser now also recognizes examine, take/drop, use/combine, talk, inventory and help commands. Its existing 200-character parser limit is unchanged; the HTTP submission limit remains 1000 characters. No parser/engine execution is wired into the command endpoint yet. See the pure engine below for the added rule coverage.

`command/CommandParser` übersetzt Eingaben bis 200 Zeichen in typisierte Befehle: `look` wird zu `GameCommand.Look`, erkannte Richtungen zu `GameCommand.Move`. Unterstützt werden englische Grundformen wie `go east`, `northward`, `up` und `to the left`. Unbekannte, leere oder zu lange Eingaben liefern `Optional.empty()` und ändern keinen Spielzustand. Dieser Parser führt keine Bewegung aus und ist noch nicht an einen API-Endpunkt angeschlossen.

Der Baustein adressiert den Parser-Anteil von `E01-02`, Richtungsformen aus `E01-03`, die Richtungsmenge aus `E02-03` sowie die Eingabelängenbegrenzung aus `NFR-06`. KI-Interpretation (`E01`) und Spielzustand bleiben offen.

## Pure game engine

`engine/DefaultGameEngine` implements pure rules for tile look/movement, locked exits, item examination/pickup/drop, inventory weight/stack limits, recipes, and NPC dialogue progress (`E02`–`E06`, partial). `worlddefinition/GameContent` validates explicitly supplied static definitions; it is not a YAML loader. `EngineRequest` receives a typed `GameCommand` and immutable state snapshots; `EngineResult` returns a replacement snapshot or a rejection. English message keys resolve through `messages.properties`, alongside session/command messages.

`engine/PlayerState` is the engine's inventory/dialogue snapshot, separate from `persistence/PlayerState`, the JDBC position/version snapshot. A future application adapter must resolve the verified session UUID, acquire the existing world transaction lock, load all authoritative state, execute the engine and persist accepted changes before responding. No such adapter, gameplay tables for items/dialogue, automatic spawn, view endpoint or `/api/game/**` controller is introduced by this merge. `/api/commands` retains its authenticated `501` contract; AI and real-time push remain deferred; the independent clock service is implemented above. [API.md](API.md) documents the Java library and clearly separates proposed HTTP/persistence formats from implemented contracts.

Run `./mvnw -B '-Dtest=CommandParserGameplayTest,DefaultGameEngineTest,EngineMessagesTest,ItemCommandsTest,RecipeAndTalkTest,GameContentTest' test` (PowerShell: `.\mvnw.cmd`) for the new engine checks. The full existing verification commands below also include them. They cover rule results and unchanged input snapshots, not persistent multiplayer gameplay or crash recovery.

## Tile-Bewegungsregeln

`domain/MovementRules` prüft eine einzelne Bewegung anhand einer unveränderlichen `WorldMap`: Die Verbindung in der angeforderten Himmelsrichtung muss existieren, das Ziel-Tile muss definiert und begehbar sein, darf nicht blockiert sein und darf nicht in der Menge belegter Tiles liegen. Das Ergebnis enthält entweder das Ziel-Tile samt Beschreibung oder einen eindeutigen Ablehnungsgrund. Bei Ablehnung gibt es kein Ziel-Tile; die aufrufende Anwendung muss dadurch die bisherige Spielerposition beibehalten.

Die Regeln lesen Verbindungen aus einer Weltdefinition (wie `Story/content-yaml/rooms.yaml`), laden das YAML aber noch nicht selbst. Sie verändern oder speichern keinen Spielerzustand und sind noch nicht mit `/api/commands` verdrahtet. Damit ist der reine Validierungsteil von `E02-01`–`E02-04` implementiert; Speichern und Ausgabe nach erfolgreichem Zug (`E02-05`), Spawn (`E02-06`), Import und persistente Kollisionsermittlung bleiben offen. Die Ergebnisse sind als Statuscodes modelliert; playerfreundliche Meldungen müssen in der Anwendungsschicht ergänzt werden.

## Tile-Ansicht (`look`)

`domain/TileLookRules` erstellt aus einer `WorldMap` eine schreibgeschützte Ansicht des aktuellen Tiles und seiner vier Himmelsrichtungen. Jede Richtung enthält das direkt verbundene Tile samt Beschreibung oder ist leer, wenn keine Verbindung definiert ist. Ein unbekannter aktueller Tile-Key liefert `Optional.empty()`.

Das ist eine Grundlage für `look` und deckt die Tile-/Richtungsinformation aus `E04-04` sowie teilweise `E13-05` ab. Raumdetails, Objekte, NPCs, Spielersichtbarkeit und eine Textformatierung für die Oberfläche fehlen noch. Die Regel ist nicht an den Command-Parser, `/api/commands` oder ein persistentes Spielerprofil angeschlossen.

## Tests und Build

```bash
./mvnw verify                 # Windows PowerShell: .\mvnw.cmd verify
```

Führt alle Tests aus und baut das ausführbare JAR nach `target/app.jar`.
Starten mit `java -jar target/app.jar` und denselben Datenbank-Umgebungsvariablen wie oben.

Die Anwendungstests verwenden Testcontainers mit echten, kurzlebigen `postgres:17-alpine`-Containern. Eine laufende Docker-Engine ist erforderlich; fehlendes Docker führt zu einem Testfehler, nicht zu übersprungenen Datenbanktests. Lokale/Compose-Datenbanken und deren Volumes werden dabei nicht verwendet. Die Tests prüfen Verbindung und Readiness, Fehler bei falschen Zugangsdaten sowie einmalige Testmigrationen und Datenerhalt nach vollständigem Schließen und Neustarten des Spring-Kontexts (`E11-03` / `E12-01`, Infrastrukturgrundlage). Testcontainers entfernt die Testcontainer nach dem Lauf. CI kann weiterhin `./mvnw -B verify` auf einem Docker-fähigen Runner ausführen.

Session verification commands (from `Backend/`; replace `./mvnw` with `.\mvnw.cmd` in PowerShell):

```bash
./mvnw -B verify
# Explicit subset when Docker is unavailable; does NOT verify database persistence:
./mvnw -B '-Dtest=!TextadventureApplicationTests,!JdbcPlayerSessionStoreTest,!PersistenceIntegrationTest,!JdbcGameClockStoreTest' test
# PostgreSQL startup + session persistence/restart tests (Docker required):
./mvnw -B -Dtest=TextadventureApplicationTests,JdbcPlayerSessionStoreTest,PersistenceIntegrationTest,JdbcGameClockStoreTest test
```

`PlayerSessionServiceTest` and `SessionControllerTest` cover creation, name types/lengths, canonical token validation, missing/invalid/duplicate credentials, exact expiry with injected clock, reconnect, revocation, same-name player isolation, client ID spoofing, no-store/secret redaction, no cookie/query/body authentication and denied cross-origin preflight. `PlayerSessionConfigurationTest` checks lifetime binding, startup rejection of invalid configuration and clock replacement; `MigrationResourcesTest` rejects duplicate production Flyway versions. `CommandControllerTest` keeps the unchanged-text/validation contract with a resolved identity; API help also advertises the session workflow. `JdbcPlayerSessionStoreTest` uses the production migrations and real PostgreSQL for atomic rollback, constraints, isolation, SHA-256-only storage, reconnect after complete context restart, persisted revocation and restart at expiry. `PersistenceIntegrationTest` covers world/player persistence; `TextadventureApplicationTests` covers V1-through-V3 upgrade preservation. These verify identity recovery and internal state persistence, not integrated gameplay position/inventory recovery (`E11-05` remains partial). Full verification must not silently skip PostgreSQL tests.

Die MVC-Tests für `/api/hello`, `/api/help` und `/api/commands` benötigen selbst keine Datenbank. Sie prüfen die echte Verdrahtung von Hilfe-Controller, Service und Textressource einschließlich JSON-Antwort und Ablehnung von POST. Für `/api/commands` prüfen sie die unveränderte Weitergabe an den echten Dienst, die 501-Antwort, Unicode, das Längenlimit (1000/1001), ungültiges JSON, fehlende/leere Werte, falsche Typen und Content-Types. Abgewiesene Eingaben dürfen den Dienst nicht erreichen.

Unit-Tests decken jetzt Parser-Aliase und Längengrenzen (`E01-02`/`E01-03`, `NFR-06`), alle vier Bewegungsrichtungen sowie fehlende, nicht begehbare, blockierte und belegte Ziele (`E02-03`/`E02-04`/`E17-03`) und Tile-Ansichten mit und ohne Nachbarn (`E04-04`) ab. PostgreSQL-Persistenztests ergänzen die oben beschriebene Grundlage. Tests für vollständige Spielabläufe und KI bleiben offen (`E17`).

## Aufbau

```
src/main/java/at/htl/textadventure/
├── TextadventureApplication.java   Einstiegspunkt
├── api/                            REST-Controller (alle unter /api/...)
│   ├── HelloController.java         Bestehender Verbindungstest
│   ├── HelpController.java          API-Hilfe
│   ├── CommandController.java       HTTP-Annahme und Validierung von Befehlstext
│   ├── SessionController.java       Spieleridentität anlegen, fortsetzen, widerrufen
│   ├── session/                     CurrentPlayerResolver, Fehler- und Cache-Schutz
│   └── dto/                        HTTP-Anfrage- und Antwortformate
│       ├── HelpResponse.java
│       ├── CommandRequest.java
│       └── CommandResponse.java
├── application/
│   ├── HelpService.java            Laden und Bereitstellen der Hilfe
│   ├── GameCommandService.java     Einstiegspunkt für die spätere Engine-Anbindung
│   ├── WorldTransactions.java      Transaktionsgrenze mit Welt-Zeilensperre
│   └── session/                    Session-Dienst und Persistence-Port
├── config/                         Session-/Game-Clock-Konfiguration und injizierbare UTC-Clock
├── persistence/                    JDBC-Repositories, Session-/Clock-Adapter und Persistenz-Snapshots
├── command/                         Typisierte Befehle und deterministischer Parser
│   ├── CommandParser.java
│   └── GameCommand.java
└── domain/                          Tile-Weltmodell, Bewegungs- und Ansichtsregeln
    ├── player/PlayerIdentity.java   Stabile serverseitige UUID und Anzeigename
    ├── Direction.java
    ├── DirectionalTile.java
    ├── MovementResult.java
    ├── MovementRules.java
    ├── Tile.java
    ├── TileConnection.java
    ├── TileLookResult.java
    ├── TileLookRules.java
    └── WorldMap.java
src/main/resources/
├── application.properties          Konfiguration
├── messages.properties             Englische Befehlsmeldungen
├── db/migration/                   V1: Welt/Spieler; V2: Sessions; V3: Clock-Anker
└── help/en.txt                     Englischer Hilfetext
src/test/java/...                   Tests
src/test/resources/db/test-migration/  Ausschließlich Testmigrationen
```

Der Parser und die Tile-Regeln sind noch nicht an die API angeschlossen. Persistente Identitäten/Sessions, die Request-Zuordnung und die interne Welt-/Spielerpositionspersistenz sind implementiert. YAML-Import, die Integration in einen persistenten Spielablauf (`E02-05`–`E02-06`), zeitgesteuerte Regeln (`E08-04`, `E08-07`/`E08-08`), KI (`E01`/`E14`) und Echtzeit-Multiplayer/Push bleiben offen; die kontinuierliche Spielzeit selbst ist implementiert. Inventar, NPC-/Quest-/Event-Zustand und vollständige Anforderungen `E10`–`E12` sind weiterhin offen. Es werden keine Spielerzustände im Speicher simuliert.

## Konventionen

- Alle Endpunkte liegen unter `/api/...`.
- `server.shutdown=graceful` ist aktiv: Laufende Anfragen werden beim Herunterfahren noch fertig bearbeitet.
  Das ist die Voraussetzung für Updates ohne Ausfall (z. B. später in Kubernetes).
