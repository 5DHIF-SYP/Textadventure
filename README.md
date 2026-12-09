# Textadventure

Java 21/Spring Boot backend, PostgreSQL, a React/TypeScript text console, and
external YAML story content. The live slice supports authenticated player
initialization, persistent tile movement, look/object/item/inventory commands,
recipes, NPC dialogue, a small quest lifecycle, authoritative time and SSE view
refreshes. This is a working integration slice, not completion of every product
requirement.

Players may share any otherwise accessible tile, including entering one another's
saved positions. Connected, disconnected and logged-out players never block
movement. Player visibility and shared-item concurrency remain server-controlled;
tile connections, walkability, environmental blocking and access checks still apply
(`E02-04`, `E10-01`, `E10-04`, user-approved multiplayer movement policy).
From `Backend/`, run `.\mvnw.cmd -B '-Dtest=SharedTileMovementIntegrationTest' test`
with Docker for the isolated PostgreSQL shared-tile regression, including races,
logout, rollback, unique-item ownership and restart preservation.
See [the backend API contract](Backend/API.md) for the distinction between player
presence and explicit non-player collision obstacles.

Shared-tile verification (2026-12-09): 37 focused movement/engine/API tests and the
isolated PostgreSQL shared-tile regression passed. Full `-B verify` ran 582 tests:
574 passed, one failed, six errored, and the opt-in live AI test was skipped.
The current story merge removed `chalk` while the quest still references it;
six tests fail loading that content. Another startup test still replaces the old
`Main World` name, while the authored name is now `Schulalltag`. These inherited
story/test inconsistencies remain unresolved; the full suite is not green.

## Run locally

For the released container stack, start Docker, copy `example.env` to a private
root `.env`, set `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD`,
then run `docker compose up -d` from the root and open http://localhost:8367.
Root Compose uses PostgreSQL 17 and separately published frontend/backend images;
it pulls releases rather than building this checkout. Existing volumes are preserved.
The console header displays the release version built into the frontend image.
For current-source development, use a reachable PostgreSQL 17 instance and run
the backend with the datasource/content environment settings below.

The YAML example currently represents 120 real minutes per game day, while the intended milestone default is 20 minutes (`E08-02`). AGENTS.md records this mismatch and the unresolved story/schedule scope differences (`E06-07`, `E18-02`–`E18-04`, `E18-07`). A documentation update does not implement or reprioritize those features.

## Documentation (PDF)

The technical documentation (game concept, target architecture, operations) is written in German under [`docs/`](docs/README.md) and built with Typst:

```bash
make docs-setup   # once: Python environment for the generators
make docs         # builds docs/build/answer-key-dokumentation.pdf
make docs-check   # spelling, links, references and PDF checks
```

Requirements: Typst 0.15.1, D2 0.9.0, Python 3.12+ and poppler. After every app release, `.github/workflows/docs.yml` builds the PDF and attaches it to that release; the latest version is always at [releases/latest](https://github.com/5DHIF-SYP/Textadventure/releases/latest/download/answer-key-dokumentation.pdf). An [example PDF](docs/examples/answer-key-dokumentation.pdf) is committed and updated by hand. Details are in [`docs/README.md`](docs/README.md).

The [project overview](docs/projektvorstellung/answer-key-projektvorstellung-v1.0.0.pdf) is built by hand and committed.
From `Frontend/` run `npm ci` and `npm run dev`, then open http://localhost:5173.
Create a named session to start. An isolated UI demo remains available at
http://localhost:5173/?mock=1; it does not use or change the shared backend world.

For Maven/IDE/JAR startup set `SPRING_DATASOURCE_URL`,
`SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` and an absolute
`APP_WORLD_CONTENT_PATH` pointing to `Story/content-yaml`, then run
`.\mvnw.cmd spring-boot:run` from `Backend/` (`./mvnw` on Linux/macOS).
Maven does not read Compose's `.env`. Without a content path, import and the live
runtime are disabled; commands return 501 rather than inventing game state.

Root `compose.yaml` starts PostgreSQL and the separately published frontend/backend
images on port 8367. Set `SPRING_DATASOURCE_USERNAME` and
`SPRING_DATASOURCE_PASSWORD`, then use `docker compose up -d`. It pulls published
images rather than building current source. Existing volumes are preserved.
See [backend setup](Backend/README.md), [frontend setup](Frontend/README.md),
[optional Kubernetes deployment](k8s/README.md).

## Play and API

The frontend stores the issued bearer token in sessionStorage. Session creation
and authentication never spawn or reset a player. After signup or reconnect the
client calls idempotent `POST /api/game/start`, which enrolls that trusted identity
at the authored starting tile only when absent. Existing position, inventory,
dialogue and quests are preserved. `GET /api/game/view` remains read-only.

`POST /api/game/commands` (alias `/api/commands`) accepts unchanged JSON text with
a bearer token. Try `look`, `go east`, `go west`, `inventory`, `take flashlight`,
`drop flashlight`, `look at blackboard`, `talk to teacher`, `show quests`, `time`
and `help`. A command moves at most one cardinal tile. Invalid actions leave
state unchanged. Inventory is displayed only on command with server-owned weight.

In the frontend, `help` displays a local English player guide covering movement,
items and backpack weight, combinations, conversations, quests, time and console
controls (`E13-02`, `E13-11`). It works without fetching server help and also backs
the offline `Game help` panel. Demo mode provides instructions for its sample
commands. Verify with the frontend tests, lint and build commands below.

The authored sample quest starts by talking to the teacher, then finding chalk
and speaking to the teacher again. Ordered HAVE_ITEM, INTERACT_WITH_NPC and
ENTER_ROOM objectives support persisted ACTIVE/COMPLETED progress per player;
absence means NOT_STARTED. There are no currency rewards. This covers the query
and basic lifecycle; handing over items, quest-triggered events and rewards
remain separate work (E09-02/E09-04 partial; E18-02 excluded).

Views expose only current-tile visible objects/items/NPCs/other players, permitted
directions and backend-derived day/date/time. The default is exactly 20 real
minutes per game day. PostgreSQL anchors preserve downtime; the frontend never
advances authoritative time. Scale/version settings are documented in the backend.

`GET /api/realtime` sends private versioned metadata invalidations with bearer
authentication. Committed changes notify enrolled players in the same world.
The frontend refreshes the authorized view after connection/reconnection or a
change, defers refresh while a command runs, and records changes in history.
There is no replay cursor, separate `/api/events` protocol or command replay.
Both frontend nginx configurations disable SSE buffering/caching/compression.

## Persistence and authoring

Published Flyway V1-V4 are unchanged. Additive V5 stores validated gameplay
definitions separately from typed world/player JSONB snapshots and per-player
quest progress. All relevant reads/rules/writes run under the shared-world lock;
player versions detect stale writes and failed transactions roll back everything.
Only committed changes publish notifications. Inventory and shared item transfers
use the same transaction, so concurrent players cannot both take a unique item.
See [schema and current HTTP contracts](Backend/README.md#live-gameplay-integration).

Startup imports `world.yaml`, `rooms.yaml` and optional v1 `items.yaml`,
`objects.yaml`, `npcs.yaml`, `dialogs.yaml`, `recipes.yaml` and `quests.yaml`.
Import is bounded, validated, transactional and idempotent. Runtime items/NPCs are
seeded once by stable key; collected items never respawn on replay. Unsafe removal
of keys or quest objective changes requires an explicit migration. No database or
progress reset is performed. [Authoring format](Story/content-yaml/README.md).

The authored content retains the published `chalk`, `flashlight`, `battery`,
`working-flashlight` and `charged-flashlight` recipe keys alongside newer story
definitions. This repairs the chalk quest reference and preserves compatibility
with existing saves. `AuthoredContentTest` validates the real source and checks
published item/recipe key retention (`E11-01`, `E12-05`).

## Verify

From `Backend/`: `.\mvnw.cmd -B verify` or `./mvnw -B verify`, with Docker running.
The suite includes production PostgreSQL migrations, live gameplay, restart,
rollback, concurrency, clock, session and content tests. No database tests are
silently skipped.

After switching branches, use `.\mvnw.cmd -B clean verify` (Linux/macOS:
`./mvnw -B clean verify`) to remove stale compiled tests from other branches.
Maven cleans build artifacts only; it does not reset PostgreSQL data or volumes.

Gameplay, AI-orchestration, view, configuration and startup regression tests use
fixed YAML under `Backend/src/test/resources/content/gameplay/` through the
test-only `TestContent` helper. It uses stable keys and a deliberately independent
world name, and is excluded from the runtime JAR (`E17-01`, `E17-03`). Startup tests
edit parsed YAML fields, so a story title change cannot silently disable an update
scenario. Separate authored-content tests still validate the production source.

`AuthoredContentUpgradeIntegrationTest` boots the published fixture, saves gameplay,
then restarts against the current authored story. It checks session, position,
inventory, completed quest and clock preservation, and rejects item respawning
(`E11-01`, `E11-05`, `E12-05`).

Content/test repair verification (2026-12-09): `-B clean verify` passed with 584
reported tests: 583 passed, zero failures/errors, one opt-in live AI skip. Real
PostgreSQL tests ran, including authored-content upgrades and restart preservation.
The built JAR was checked to exclude gameplay fixtures and test-only migrations.

From `Frontend/`: `npm test`, `npm run test:person3`, `npm run lint`, and
`npm run build`. With nginx available, set `NGINX_BINARY` and run
`npm run test:proxy` to check streaming/authentication/cancellation for both Docker
proxy paths. CI runs backend verification and frontend tests/lint/build.

## Backend console logs

Backend logs go to the console/stdout with timestamps, severity, thread, request ID,
command ID and trusted player UUID (`NFR-12`, `E15-07`). HTTP responses include a
server-generated `X-Request-ID` for finding the matching logs. Commands record
sanitized input, the parser/AI action, outcome/error code and elapsed milliseconds.
Session lifecycle, content imports, clock initialization and realtime delivery are
also logged. Unexpected failures include source stack traces with exception
messages omitted to protect credentials and payloads.

Normal logging is `INFO`. Set `APP_LOG_LEVEL=DEBUG` in the backend process for
transaction lock/commit and detailed realtime diagnostics. For Compose, follow
`docker compose logs -f backend`; local Maven/JAR logs appear in its terminal.
Log level changes require restarting/recreating the backend. No log file or
database logging table is created. See [console logging](Backend/README.md#console-logging)
for configuration, redaction limits and troubleshooting examples.

Console logging verification (2026-12-09): `.\mvnw.cmd -B verify` from `Backend/` passed
with 581 reported tests: 580 passed, no failures/errors, and only the opt-in live AI
test skipped. PostgreSQL persistence, rollback and concurrency tests ran with Docker.

## Remaining product scope

Extensive NPC schedules, timed events, handing over quest
items/rewards, quest-triggered events, backups and complete crash/deployment
acceptance remain outside this integration. Excluded currencies/maps/survival
features remain excluded. Story text still contains intentional placeholders.
Carla interpretation is wired into unknown-command execution when AI_API_KEY is configured. Its validated typed proposals use the same authoritative engine; see [Backend/API.md](Backend/API.md).
See [functional requirements](functional-requirements.md) for priorities and
[AGENTS.md](AGENTS.md) for architectural rules and implementation policy.

This integration addresses E02-01–E02-06, E05-02/E05-04/E05-09, E06-08,
E08-01–E08-03/E08-05/E08-06, E09-03/E09-05/E09-06, E10-02–E10-07,
E11-01–E11-05, E12-04/E12-05 and E13-05–E13-09 as applicable to the implemented
slice, without claiming every row or full product acceptance is complete.
Integration verification (2026-12-02): the merged main passed 436 backend tests
with real PostgreSQL containers and no skips, 123 frontend tests, frontend lint
and production build, both real nginx proxy tests, and root Compose configuration
validation using example.env. Published V1-V4 migration files remain unchanged.

Carla command integration (E01-02–E01-07, E14-01–E14-03): unknown deterministic
commands now fall back to the configured school AI. Set AI_API_KEY in the root
.env for Compose, or the process environment for Maven; AI_BASE_URL defaults to
https://carla.htl-kaindorf.at/api and AI_MODEL to kaindorf/Qwen3.5-9B.
No key means deterministic-only operation. No key is sent to the browser or stored
in game snapshots. actions.yaml supplies bounded, validated instructions/schema;
TIME and QUESTS are supported, direct START_QUEST remains unsupported.
Visible context is read in a short read-only transaction, then the provider is
called without any open transaction/world lock. Recognized proposals are executed
only after reloading current state under the world lock, checking player version
and visible-context equality, and running the normal engine validation. Concurrent
changes produce CONFLICT instead of applying stale intent. Failures/malformed
responses return AI_UNAVAILABLE without saves; unclear input can ask a bounded
clarification question. HTTP response bodies are capped at 64 KiB, connect timeout
is 2 seconds and read timeout 8 seconds, with at most two attempts.
The frontend uses the same command endpoint/loading/history and never contacts
Carla directly. Provider testing for this integration uses simulated responses;
a real Carla request is deliberately not run without an explicitly configured key.
Carla integration verification: full backend verify succeeded (553 reported,
552 passed, one opt-in live-provider test skipped at the user's request), including
real PostgreSQL and a simulated HTTP provider. All 130 frontend tests, lint and
production build passed. No live Carla credentials or requests were used.
After setting AI_API_KEY in root .env, rebuild current-source images and recreate
backend/frontend containers; changing .env alone does not update a running process.
For this Compose file, build locally with `docker build -f Docker/backend.Dockerfile
-t ghcr.io/5dhif-syp/textadventure/backend:latest .` and the corresponding
`Docker/frontend.Dockerfile` / `ghcr.io/5dhif-syp/textadventure/frontend:latest`, then
run `docker compose up -d --pull never backend frontend`. Existing database volumes
are preserved. Compose has image references rather than build sections, so
`docker compose up --build` alone does not compile this checkout.
