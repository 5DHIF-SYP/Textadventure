# AGENTS.md — Text Adventure Project

## Current approved live integration

The latest explicit team approval includes the final story's sticker/coin trades
and authored schema-1 weekday NPC schedules, overriding the older E18 deferrals
for those mechanics only. Approved defaults: coin = 1 LS, DS = 10 LS, ticket =
10 LS plus 20% tax, one coin per five game minutes. The user requires story files
to remain unchanged; keep compatibility/configuration and documentation in the
backend/root/frontend instead. Additive V7 stores recurring coin periods and a
narrow archived demo-to-campus upgrade; published V1–V6 stay unchanged. Current
root/backend READMEs supersede older unsupported-mechanics paragraphs below.

The current game-logic-team task extends the integration below with data-driven
object opening/shared doors, numbered dialogue choices/per-player gifts, handover quest objectives
and item rewards, command/absolute-time events and schema-2 simple daily NPC
routines. V6 is additive; published V1-V5 remain unchanged. V5 snapshots restore
with empty defaults for new grant/open-state fields. Story TODO text stays owned
by the story team. Stable keys allow new content and text updates without resets;
mechanics changes affecting saved progress still require explicit migrations.
Legacy schema-1 weekday schedules, currencies/shops/maps and other E18 exclusions
remain deferred. See the current root/backend/content READMEs for contracts and tests.

The user's approved integration task expands the earlier scaffold milestone. This
status supersedes older incomplete-runtime/view/frontend status paragraphs below;
architectural rules and functional-requirements.md still apply. With
APP_WORLD_CONTENT_PATH configured, PersistentGameRuntime restores V5 gameplay
snapshots and executes existing engine commands. Startup validates/imports optional
items, objects, NPCs, dialogs, recipes and quests atomically with world/rooms.
Stable keys and per-key seed markers protect saved progress. Published V1-V4
remain unchanged. Additive V5 stores definitions separately from world/player
snapshots and per-player quest status/objective progress.

Authenticated POST /api/game/start initializes absent player/backpack records once;
GET and session creation/authentication remain free of spawning side effects. The
frontend calls start before view loading after signup/reconnect/retry. Views include
current-tile visible entities, permitted directions and persisted-clock date/time.
Time and active-quest commands execute; NPC-assigned ordered HAVE_ITEM,
INTERACT_WITH_NPC and ENTER_ROOM quests persist progress. HAND_OVER_ITEM, rewards,
quest events and schedules remain unsupported; currency stays excluded. Changed
state/progress publishes same-world metadata invalidations only after commit.
The frontend consumes /api/realtime (no replay), refreshes authorized views,
coalesces updates while commands run, accepts partial views and never resends
commands automatically. Both nginx image paths stream SSE. Frontend Vitest and
Node/nginx tests are separate, and CI runs Vitest/lint/build. See the current root,
backend and frontend READMEs for contracts, run commands and remaining product scope.

The current approved Carla integration wires the school AI only as a fallback for
unrecognized deterministic commands. AI context is read-only and visible-only;
HTTP calls hold no transaction/world lock. Typed proposals are revalidated against
current player version/visible context and then the normal engine under the world
lock. actions.yaml now supplies production instructions/schema. Credentials stay
backend-only in environment variables; absence disables AI. TIME/QUESTS are read
queries, and START_QUEST cannot bypass NPC assignment. Provider verification for
this task uses simulated HTTP responses at the user's explicit preference.

Current approved multiplayer movement policy (2026-12-09): players may share an
otherwise accessible tile. Other players' saved positions, including offline or
revoked sessions, are visibility data and never movement obstacles. For E02-04,
retain destination/connection, walkability, environmental blocking and access
validation; collision checks apply to explicit non-player obstacles. Do not
reintroduce player collision through runtime occupancy loading or test adapters.
Shared item/state writes still use the existing world-lock transaction protocol.

## Mission and authoritative requirements

This repository contains a **Java 21 Spring Boot backend scaffold**, a **React/TypeScript frontend scaffold**, and **story content in Markdown and YAML** for a text adventure game. The intended product includes a React text/ASCII frontend, a Java backend that owns all game logic and game state, a PostgreSQL database, an AI command interpreter, a persistent shared multiplayer world, and real-time events. The architectural rules and milestone below describe work to implement; they are not a claim that these features already exist.

**Read `functional-requirements.md` in the repository root before planning or implementing a feature.** It is the **authoritative translated specification**, derived from the team's requirements spreadsheet. Its feature descriptions, Must/Should/Could/Won't priorities, and team assignments take precedence over earlier suggestions or examples in this file. Do not silently change those requirements. Use requirement IDs such as `E02-02` when planning, coding, testing, or reporting work. The Markdown IDs were added for traceability; they did not exist as row-level IDs in the workbook.

The two governance files belong at the **repository root**:

```text
project-root/
  AGENTS.md
  functional-requirements.md
  README.md
  Backend/
    pom.xml
    mvnw / mvnw.cmd
    Dockerfile
    docker-compose.yml
    README.md
    src/main/java/at/htl/textadventure/
    src/main/resources/application.properties
    src/test/java/at/htl/textadventure/
  Frontend/
    package.json
    Dockerfile
    README.md
    src/
    nginx/default.conf.template
  Story/
    README.md
    Main_Plot/Notes.md
    Characters/
    Environment/
    content-yaml/
      README.md
      world.yaml
      rooms.yaml
      actions.yaml
      ...
  Docker/Dockerfile
  .github/workflows/release.yml
```

Do not require extra planning/architecture/requirements files as a condition of implementing a feature. Additional project documentation can live in the `README.md` and code-level documentation as appropriate. Keep these two files at the top level.

### Current implementation and development commands

The current backend uses Maven, Spring Boot 3.5.6, Java 21, and the base package `at.htl.textadventure`. Keep backend code and tests under `Backend/`; do not create a second Maven project at the repository root. The suggested packages below belong inside that existing base package and should be added only as needed.

- **Backend:** `GET /api/hello` is a static connectivity example. `GET /api/help` provides read-only API help through `api/HelpController`, `api/dto/HelpResponse`, and `application/HelpService`, using `Backend/src/main/resources/help/en.txt`. This is groundwork for `E13-11`, not an in-game help command. `POST /api/commands` accepts a JSON `text` string (non-blank, at most 1000 UTF-16 code units), validates it, resolves a server-controlled player identity from a bearer session, and forwards identity and unchanged text through `api/CommandController` to `application/GameCommandService`. The application boundary now orchestrates the existing parser/engine via the GameRuntime contract, but no complete production content/state adapter is registered, so valid authenticated commands still return HTTP 501. API and parser share the original-text limit of 1000 UTF-16 code units without truncation. Invalid text/JSON returns HTTP 400 before reaching the service; valid command bodies without a valid session return HTTP 401. Messages live in `Backend/src/main/resources/messages.properties`. PostgreSQL/JDBC and Flyway are integrated; startup requires valid datasource environment configuration and a reachable database. Readiness includes database health; liveness does not. A deterministic parser, pure tile movement/look rules and a pure engine for item/inventory, recipe and NPC-dialogue commands exist and have an application orchestration boundary, but production runtime integration is incomplete. Engine state/content snapshots have no persistence, HTTP or YAML-loading side effects. Production migration V1 adds world/room/tile definitions and separate runtime world/player position records, with JDBC repositories, optimistic player versions, and `application/WorldTransactions` for world-locked transactions. V2 adds separate player identity and hashed bearer-session records. Published V3 adds the persistent game clock; V4 adds authored directed connections/time metadata and deferred coordinate uniqueness. Published V1-V3 remain unchanged. Session creation/current/revocation APIs and `CurrentPlayerResolver` provide stable request identity with absolute expiry and reconnect support. Names never authorize access. Session UUIDs are the trusted IDs for future runtime-player association; no automatic spawn/backfill occurs. See `Backend/README.md` for the combined contracts, migration-history compatibility and ER model. GET /api/game/view now returns only the authenticated player's saved room/tile text in a read-only transaction; an unassociated identity receives 409 without spawning. Complete engine directions require GameRuntime; game time is not yet delivered through the view. The supported world/rooms slice is validated and synchronized transactionally at startup when APP_WORLD_CONTENT_PATH is configured, creating only the shared world when absent. Player initialization is a separate trusted-identity operation that preserves saved state; no session/GET/demo auto-spawn is added. GameClockService derives continuous date/time from a persisted UTC anchor with an exact 20-minute-day default, preserved downtime and versioned safe scale changes. Ordered definition import runs before clock initialization. There is no production command execution, complete content importer, automatic demo-player seed, or HTTP game-time delivery yet (`E02`, `E08`, `E10`–`E12`). This limited foundation does not complete persistent gameplay requirements.
- **Frontend:** `Frontend/src/App.tsx` displays the result of `/api/hello`; `Frontend/src/api/client.ts` owns that request. Vite proxies `/api` to the backend during development. There is no player command input, scrollable game history, or server-push integration yet (`E13-01`, `E13-07`, `E13-08`). Current display strings are hard-coded; moving them into content/resources remains work for `E13-02`.
- **Content:** `Story/content-yaml/` is the existing authored YAML source. It contains examples and intentional story placeholders. WorldYamlLoader and WorldDefinitionSync import world schema 1/2 and room schema 1 only; unsupported files/types are not read. Non-null doorKey and nonempty objectKeys/npcKeys/eventKeys are rejected until their models are supported. Stable world/room/tile/exit identities cannot be removed or renamed implicitly; restore them or request an explicit migration. Authored time metadata is stored separately and never activates a runtime clock. `actions.yaml` describes a proposed LLM response contract, not an implemented interpreter or validation pipeline (`E01`, `E12-05`, `E14`). Do not infer feature completion from these files.
- **Tests:** Testcontainers application tests use disposable PostgreSQL 17 containers to check connection/readiness, invalid credentials, and preservation of test rows and migration history after application restart. `PersistenceIntegrationTest` additionally uses the real production migration to test definitions/player position, constraints, initialization without resets, rollback, optimistic concurrent writes, world-lock serialization, and restart preservation. Session unit/HTTP/configuration tests cover authentication and isolation; PostgreSQL session tests cover expiry, revoke and reconnect across restarts. Upgrade tests preserve existing world/player state from V1 to V2, and a migration-resource test rejects duplicate versions. Test-only SQL migrations are not packaged in the runtime JAR. A running Docker engine is required for full backend verification; do not silently skip these tests. MVC tests cover the hello/help endpoints and command submission, including unchanged forwarding and rejection of invalid input (`E01-01` partial, `NFR-06`, `NFR-10`). Parser, pure tile-rule, game-engine and content-validation unit tests also exist. GameViewControllerTest and GameBoundaryIntegrationTest cover view projection, session isolation, real-engine command orchestration through a test-only PostgreSQL adapter, rejection without saves, transaction rollback and the shared input limit. Backend/API.md distinguishes current endpoints from proposed full runtime formats and follows the current session contract. WorldYamlLoaderTest, WorldDefinitionSyncIntegrationTest, WorldContentConfigurationTest and WorldContentStartupIntegrationTest cover strict YAML validation, safe upserts/rollback, concurrency, startup failure and restart/runtime preservation. Clock service/configuration and PostgreSQL restart/scale-transition tests are implemented. Full gameplay, container crash recovery and AI tests remain future work (`E17`). The frontend currently has lint/build scripts but no automated test script.
- **Documentation:** keep root `README.md` as the project entry point. Update `Backend/README.md`, `Frontend/README.md`, and `Story/content-yaml/README.md` when their respective workflows or formats change, and link them from the root README.

Run commands from their component directory:

| Directory | Windows PowerShell | macOS / Linux / Git Bash | Purpose |
|---|---|---|---|
| `Backend/` | `.\mvnw.cmd spring-boot:run` | `./mvnw spring-boot:run` | Start the backend on port 8080 with datasource environment variables set |
| `Backend/` | `.\mvnw.cmd -B verify` | `./mvnw -B verify` | Run backend tests (Docker required) and build `target/app.jar` |
| `Backend/` | `docker compose up --build` | `docker compose up --build` | Start backend/PostgreSQL after configuring `.env` from `.env.example` |
| `Frontend/` | `npm ci` then `npm run dev` | `npm ci` then `npm run dev` | Install locked dependencies and start Vite on port 5173 |
| `Frontend/` | `npm run lint` then `npm run build` | `npm run lint` then `npm run build` | Lint, type-check, and build the frontend |

Backend development requires JDK 21 and a reachable PostgreSQL instance; frontend development requires Node.js 22 or newer. Maven is supplied by the wrapper. Full backend verification requires a running Docker engine, and container startup requires Compose. For local Maven/IDE/JAR startup, set `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD`; Maven does not automatically load Compose's `.env`. See `Backend/README.md` for configuration and migration policy.

### Source-of-truth and conflict order

1. `functional-requirements.md`: **what the product must do**, including tile movement and AI/multiplayer expectations.
2. Explicit current user/team-approved milestone instructions: **what to implement now**. A Must requirement for the product is **not automatically included in the first backend MVP**.
3. `AGENTS.md`: **how agents should implement, test, coordinate, and document** the work.
4. Existing code/contracts: implementation details, only where consistent with the above.

If these conflict, follow the higher-priority source, report the inconsistency, and do not silently invent a new requirement. Clarify substantive ambiguities with the team before making irreversible design choices. The `Won't` rows in E18 (and E02-07) must not be implemented in the first release unless explicitly reprioritized.

### Known content and specification differences

- **Time scale (`E08-02`):** world.yaml now uses schema 2 with exact realSecondsPerGameDay: 1200 and scaleVersion: 1, matching the implemented 20-minute-day default. The importer supports that canonical schema and explicitly legacy world v1 (minute units converted to day seconds); other YAML types remain v1. It stores authored hints separately from runtime anchors. Definition import runs before the existing clock initializer. Backend configuration/defaults and persisted anchors govern actual time; YAML replay never changes a runtime clock. Higher configured scale versions rebase without losing elapsed time; lower versions and epoch changes fail.
- **Story release scope (`E18-02`–`E18-04`):** `Story/Main_Plot/Notes.md` includes sticker/coin currencies, Rosie's shop, and an entrance map. Those are story proposals, not approval to implement excluded currency/map features. Currency-dependent quest steps need a team-approved alternative for the first release or explicit reprioritization. The shop's precise scope also needs review against `E18-03` before implementation.
- **NPC schedules (`E06-07`, `E18-07`):** extensive schedules appear as both **Could** and **Won't** in the translated requirements. Preserve both rows and keep extensive schedules deferred until the team clarifies the intended boundary. The weekday example in `Story/content-yaml/schedules.yaml` does not settle that conflict or require its implementation in the first backend milestone.
- **AI state changes (`E14-01`):** the translation preserves the source's qualified wording. This project's stricter implementation policy is that the AI must never directly mutate authoritative state; only the validated backend execution pipeline may do so. Keep that policy here rather than presenting it as a literal translation.
- **Source verification:** `TA_Functional_Requirements.xlsx` is not present in the repository. The Markdown has 136 entries covering `Filter!5`–`Filter!140`, but translation accuracy and original team assignments cannot be independently verified from this checkout. Do not claim workbook verification without access to the source.

## Mandatory agent and developer rules

1. **Update `README.md` for every change** affecting behavior, API, configuration, architecture, build/development workflow, database schema, YAML format, or deployment. The README must describe the new behavior and how to run or verify it. If the change is internal-only, document the relevant developer-facing effects or state explicitly in the change summary why no user-facing README section was needed; do not silently omit documentation.
2. **Create or update automated tests for every new behavior and every bug fix.** Include success, invalid-input, edge, and persistence cases as applicable. Run the relevant tests/build and report what actually ran; never claim success without executing them.
3. **Consult the relevant requirement rows before editing**, and cite the IDs in the task summary or pull request. Do not change a requirement's scope or priority without explicit approval. If a requirement is unclear, keep the ambiguity visible.
4. Keep changes small, cohesive, and reviewable. Follow the existing base package and build tool, avoiding unrelated refactors and unused scaffolding.
5. Never expose credentials, API keys, or hidden game information to the frontend or the AI. Use environment variables/secrets for deployment configuration.
6. Protect persistent player progress and shared game state. Use versioned migrations; never reset data, drop tables, or overwrite runtime state as a side effect of startup synchronization.
7. Keep gameplay rules and authoritative state changes **server-side**. The frontend and AI may submit requests or typed action proposals, but may not directly mutate PostgreSQL or bypass the engine.
8. Coordinate shared interfaces, database migrations, configuration, `README.md`, `AGENTS.md`, and `functional-requirements.md` before concurrent agents edit them. Assign one integration owner for merge conflicts and cross-module tests.
9. Any partial feature must be honestly described as partial. Do not claim compliance with a Must requirement simply because an interface, stub, or TODO exists.

## Core architectural direction

Use a **modular Spring Boot monolith**, not microservices, for the initial backend. Java 21, PostgreSQL, Spring Data JPA where useful, versioned Flyway SQL migrations, and Docker Compose are recommended implementation choices. Avoid additional queues/brokers unless a concrete requirement calls for them.

Keep responsibilities separated:

```text
api/                 HTTP input/output, DTOs, authentication/session boundary
application/         Command orchestration, transactions, authorization
command/             Deterministic parser, structured actions, handlers
ai/                  Future LLM fallback adapter and response validation
domain/              Tiles, rooms, players, objects, game rules and events
worlddefinition/     YAML models, validation and definition synchronization
time/                Authoritative clock, future scheduling and time rules
persistence/         Entities, repositories, mappings
config/              Spring infrastructure wiring
```

These are suggested logical boundaries under `Backend/src/main/java/at/htl/textadventure/`, not mandatory package names or existing modules. The current backend includes `api/`, `application/`, `command/`, `domain/`, and the JDBC `persistence/` foundation; add further packages only when implementing their behavior. Parsing, pure tile rules and the application/API boundary exist; complete production runtime/content integration and persistent gameplay remain future work. The game-logic team owns gameplay implementation; follow the published persistence contracts in `Backend/README.md` and coordinate extensions before adding gameplay tables or orchestration. The domain/game engine must not depend on React, HTTP controllers, LLM vendor SDKs, or mutable global process state. Prefer clear ports/interfaces only where they solve a real boundary.

### Movement and world model — follow E02/E03, not older room-only MVP sketches

- The map is **made of tiles**. Players move **one tile per command** in North/East/South/West (`E02-01` to `E02-06`).
- Validate that the destination tile exists, is walkable, not blocked, and has no collision before saving the new tile position. Invalid movement leaves persistent state unchanged.
- **Rooms also exist** (`E03`): they have names, descriptions, positions, adjacency, objects/NPCs, and potentially access conditions. Define the relationship between rooms and tiles carefully (e.g. a room encompasses one or more tiles); do **not** implement room-to-room movement as a substitute for tile movement.
- Seed a defined starting tile. Load authored rooms/tiles from data, not hard-coded Java constants. The frontend receives only the view the current player is allowed to see.
- Later room keys, item interactions, NPCs, quests, and events are governed by the requirements, not by invented mechanics.

### Commands and AI — follow E01/E14

The target system accepts natural-language text. Process it through a deterministic parser when possible and a future AI interpreter when needed, producing **typed commands** for the same backend validation/execution pipeline:

```text
player text -> deterministic parser -> structured command candidate
                       | unrecognized
                       v
                 AI interpreter (future)
                       |
                       v
           validated typed action -> game engine -> state/result
```

- The requirement's AI capability (`E01`) is **part of the intended product**, not an optional replacement for normal parsing. The previously agreed milestone may defer its integration; track that explicitly rather than marking `E01` complete.
- The requirements call for AI interpretation of directions, interactions, items, combinations, and invalid/impossible commands, with safe fallback if the model is unavailable or malformed.
- Project implementation policy for `E14-01`: the AI must **never directly change game state**; it may only submit structured proposals. The engine verifies permissions, game rules, and actual server state. Treat model output as untrusted input and apply size limits/timeouts and response schema validation.
- School-provided AI is preferred where technically possible (`E14-02`), behind a replaceable adapter (`E14-03`). MCP is a later integration (`E14-04`). No live LLM is needed for the minimal backend milestone.
- Return player-friendly feedback for invalid inputs without unwanted mutations. Do not guess an invalid state-changing action.

### Shared state and concurrency — follow E10/E11/E12

- Architect for **one persistent world with multiple concurrent players**, even if the first milestone uses one server-selected demo player. Identify players by stable ID and later authenticated name/session; never trust arbitrary client-selected identities.
- PostgreSQL owns state: player **tile position**, inventory, item ownership, quest progress, NPC state, world/object changes, event status, and game time. Keep relational data consistent and use transactions, uniqueness constraints, and locking/versioning appropriate to a shared world.
- Concurrent actions must resolve consistently: e.g. a unique item can be picked up by only one player (`E10-04`).
- React remains a thin input/output client. REST is fine for the first command API. The **product requires real-time server push** (`E10-02`, `E13-08`), so add authorized WebSocket/event delivery in a later milestone; do not claim REST-only polling satisfies that requirement.
- Follow the UML-to-ER documentation requirement `E12-03` when the corresponding data-model work is undertaken. New *content* should be data-driven without needing a schema migration for every new room/item/quest (`E12-02`); schema evolution itself remains versioned.

### YAML authoring and safe startup synchronization

YAML content and synchronization are **agreed project implementation decisions** supplementing `E12-05`'s content-import requirement (the spreadsheet mentions import/seed mechanisms but does not specifically require YAML or startup synchronization).

- Keep initial world definitions in `Story/content-yaml/` with **stable keys** for tiles, rooms, and other definitions (`worldKey`, `key`, `startTileKey`, and reference keys in the existing examples). These keys are the stable definition IDs referred to in this file; they need not be database-generated primary keys. Follow the documented format rather than inventing a second content source under `Backend/`.
- The content directory is outside `Backend/src/main/resources/` and is never implicitly on the classpath. APP_WORLD_CONTENT_PATH explicitly enables startup loading of world.yaml/rooms.yaml; no path disables import, while a configured invalid source fails startup. Component/root Compose mount Story/content-yaml read-only; the combined Dockerfile copies only the two files into its external /app/content directory. The JAR contains no duplicate YAML source. See Backend/README.md for exact loading paths and sync ownership. Versioned SQL migrations belong under `Backend/src/main/resources/db/migration/`; V1 provides the minimum world/room/tile definition and runtime world/player foundation; V2 adds player identity/session metadata without changing V1; V3 supplies the persistent game clock; V4 adds definition connections, authored time metadata and deferred coordinate uniqueness without rewriting published V1-V3. The persistence task owns migration numbering and integration; other tasks submit schema requests to that owner. Flyway validates on startup, with cleanup and automatic baselining disabled. Test-only migration fixtures live under `Backend/src/test/resources/db/test-migration/` and must never become a runtime content/schema source.
- On startup, **validate and upsert definition-owned fields** into PostgreSQL: names, descriptions, coordinates, walkability, room/tile associations, adjacency and static access definitions as appropriate.
- Never reset **runtime-owned fields**: player position, inventory, item ownership, door/room unlocked status, NPC progress, quest progress, event statuses, game-time anchor, etc.
- Sync must be **idempotent and transactional**. Validate duplicate IDs, invalid coordinates, missing tile references/room associations, and invalid spawn tiles. Fail clearly rather than partially importing.
- Deleted or renamed IDs must not silently delete or strand runtime references. Reject unsafe changes or require an explicit migration; document the policy in `README.md`.
- Seed the shared world and a demo player only when absent; preserve both on every restart.

### Continuous, accelerated game time — follow E08

- The backend must be the **only authoritative source** of in-game date/time. It must advance continuously, not when commands are submitted. Intended milestone default: **20 real minutes = one in-game day**, configurable as required by `E08-02`. GameClockService and the documented game.clock.* settings now implement the clock foundation; authored world schema 2 matches the default. The spreadsheet gives a different *example* conversion; that example does not prescribe the default.
- Persist a clock reference (absolute UTC real instant + base game elapsed time + configured scale/version) so time continues over restarts and downtime. Derive the current time mathematically; do not write every second. Make `java.time.Clock` injectable for tests.
- Treat in-game time as elapsed time with a day/date component, not only a repeating `HH:mm` clock (`E08-01`).
- Future schedules/events (`E07`, `E08-04`) should use persisted trigger/state records, safely execute missed important work after downtime, and avoid duplicate changes. Keep scheduler mechanics separate from domain rules.

### Deployment, language, UX, safety, quality

- Product-level deployment requires separate frontend/backend/database containers with one-command Compose startup, persistent volumes, secrets in environment variables, and crash restart policy (`E15`). The very first backend milestone can provide PostgreSQL Compose only, if explicitly scoped that way.
- Current deployment is partial: `Backend/docker-compose.yml` defines backend and PostgreSQL services with the existing persistent `db-data` volume and a database health check. Database credentials come from environment/ignored `.env` configuration; copy `.env.example` and set the required password first. Existing volumes require matching existing credentials; changing Compose variables does not update database accounts. The published database port binds to localhost only. Root, backend and frontend Docker ignore rules exclude private `.env` and `.env.*` files. Root `compose.yaml` runs the published combined image on port 8367 with `unless-stopped` restart behavior and requires the three `SPRING_DATASOURCE_*` values for an external reachable database. It does not build local source or create PostgreSQL. There is still no separate frontend Compose service or restart policy for the component backend/database stack (`E15-01`–`E15-05`, partial).
- `Backend/Dockerfile` and `Frontend/Dockerfile` provide separate image builds, but `.github/workflows/release.yml` currently builds `Docker/Dockerfile`, which bundles the frontend into the backend JAR. Preserve awareness of both build paths when changing packaging; the combined release image does not satisfy the separate-container product requirement (`E15-01`). CI runs backend verification and frontend lint/build for pushes and pull requests targeting `main`, not every branch push (`E15-06`).
- The first version's player-facing language is **English** (`E13-02`). Move player-facing UI text into content/resources to support later languages; the scaffold's hard-coded strings do not yet satisfy that requirement. Developer documentation may use the repository's existing English/German conventions. The interface should be text/ASCII, **not a permanently visible graphical map** (`E13-01` to `E13-04`). Humor belongs in content, not in rules (`E16-01`).
- Validate input lengths and types; do not allow prompt injection to override game rules (`Security` requirement). Minimize player personal data and do not send unnecessary personal information to an AI.
- Prefer deterministic tests for rules, injected clocks, seeded randomness, PostgreSQL integration tests (e.g. Testcontainers), and checks for crash recovery/concurrency as features are introduced. Record test coverage against requirement IDs.
- The spreadsheet's proposed latency/capacity thresholds remain **proposals**, not finalized commitments until the team confirms them.

## First backend milestone — deliberately smaller than final Must scope

This milestone is a target, not completed work. The Java/Spring Boot scaffold, command reception, PostgreSQL/Flyway integration, pure parser/tile rules, and minimum world/player persistence foundation and persistent player sessions exist, but no integrated gameplay slice is implemented. Current backend work excludes game logic, which is owned by a separate team. Unless a newer task explicitly changes this milestone, the eventual smallest useful backend slice must respect the required **tile model**:

1. Boot on Java 21, connect to PostgreSQL via Docker Compose, and apply Flyway migrations.
2. Define a tiny YAML map of interconnected **tiles**, grouped into at least one or more rooms, with a valid spawn tile; synchronize static definitions safely to PostgreSQL on startup.
3. Persist one shared world, one demo player on a tile, and the clock anchor. Repeated startup preserves runtime state.
4. Expose REST commands for `look` and one-tile directional moves (North/East/South/West plus short natural-language forms); parse text into typed actions and validate actual tile occupancy, walkability and blocking. Save successful movement, return useful room/tile descriptions, and leave state unchanged on failure.
5. Expose a read-only view endpoint returning only authorized/visible state and continuously derived game date/time.
6. Provide automated tests for parsing, all four directions, blocking/collision behavior where represented, invalid commands, YAML idempotency/updates, restart persistence, and time scaling/date rollover with an injected clock.
7. Update `README.md` with run/test commands, API request/response examples, world YAML format and sync policy, environment variables, and explicit **not-yet-implemented** requirements.

**Deferred from this small milestone, but still required according to priority for the product:** AI-based natural-language interpretation (`E01`), keyed rooms (`E03`), full objects/inventory (`E04/E05`), NPCs (`E06`), events (`E07`), quests (`E09`), multiplayer and server push (`E10/E13`), full container setup (`E15`), and related tests. Do not label those requirements implemented merely because the architecture anticipates them. The MVP should not add fake implementations of these systems.

## Multi-agent workflow

1. Read the relevant requirement IDs and inspect existing implementations/tests before claiming a task.
2. Agree on explicit contracts for shared DTOs/domain types, persistence interfaces and schema before splitting work. Suggested task boundaries: tiles/rooms + YAML, persistence/migrations, commands/rules, time, API, testing/README.
3. Give **one agent ownership of each schema migration or heavily shared file** at a time. Other agents propose changes for review rather than racing to edit it.
4. Include applicable requirement IDs in test names/descriptions or PR summaries. If a Must requirement is deliberately deferred, say so.
5. Each implementation agent contributes tests and a README update in the same change. The integration owner resolves shared edits and reruns the full available build/test suite after merging.
6. At completion, report: requirement IDs addressed; files changed; behavior implemented; tests run/results; README changes; anything deferred or unresolved.

## Definition of done

A change is complete only when **(1)** it follows `functional-requirements.md` and the approved milestone, **(2)** its behavior is implemented in the correct layer, **(3)** tests exist and their actual execution status is reported, **(4)** `README.md` is updated for the change, **(5)** database/YAML/config changes are safe and documented, and **(6)** remaining gaps and unresolved requirements are reported accurately.
