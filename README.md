# Textadventure

Java 21/Spring Boot backend, PostgreSQL, a React/TypeScript text console, and
external YAML story content. The live slice supports authenticated player
initialization, persistent tile movement, look/object/item/inventory commands,
recipes, NPC dialogue, a small quest lifecycle, authoritative time and SSE view
refreshes. This is a working integration slice, not completion of every product
requirement.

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

The technical documentation (game concept, target architecture, operations, ADRs) is written in German under [`docs/`](docs/README.md) and built with Typst:

```bash
make docs-setup   # once: Python environment for the generators
make docs         # builds docs/build/answer-key-dokumentation-v<version>.pdf
make docs-check   # spelling, links, references and PDF checks
```

Requirements: Typst 0.15.1, D2 0.9.0, Python 3.12+ and poppler. Nothing is built automatically; the workflow `.github/workflows/docs.yml` only runs when started from the Actions tab. Details are in [`docs/README.md`](docs/README.md).

PDFs in the repository: an [example of the documentation](docs/examples/answer-key-dokumentation-v1.0.0.pdf) and the [project overview](docs/projektvorstellung/answer-key-projektvorstellung-v1.0.0.pdf).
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

## Verify

From `Backend/`: `.\mvnw.cmd -B verify` or `./mvnw -B verify`, with Docker running.
The suite includes production PostgreSQL migrations, live gameplay, restart,
rollback, concurrency, clock, session and content tests. No database tests are
silently skipped.

From `Frontend/`: `npm test`, `npm run test:person3`, `npm run lint`, and
`npm run build`. With nginx available, set `NGINX_BINARY` and run
`npm run test:proxy` to check streaming/authentication/cancellation for both Docker
proxy paths. CI runs backend verification and frontend tests/lint/build.

## Backend console logs

SafeLog bounds and escapes diagnostic text, redacts common credential patterns, and retains exception types/source frames without arbitrary exception messages. SafeLogTest covers redaction, injection, size limits and cause cycles.

LogContext provides scoped diagnostic IDs, explicit context snapshots and cleanup on reused worker threads. LogContextTest checks nested failures and thread reuse.

Console output includes timestamp, severity, thread and request/command/player fields. INFO is the default; APP_LOG_LEVEL=DEBUG enables application diagnostics. Framework HTTP/JDBC logging stays at INFO to avoid payload and SQL-value dumps.

HTTP requests receive a server-generated X-Request-ID and log mapped route, status and duration without raw URLs, queries or headers. SSE opening and terminal completion/timeout/error are separate; RequestLoggingFilterTest covers ID trust, errors and async cleanup.

Session creation/revocation logs player UUID and expiry, with authentication at DEBUG. Player names, session tokens and token hashes are omitted and covered by session lifecycle tests.

Authenticated request diagnostics attach only the server-resolved player UUID. Authentication rejection logs UNAUTHORIZED without credentials; existing session/controller tests cover unchanged authentication behavior.

Each command logs a command UUID, sanitized input, typed parser/AI action, final outcome/code and duration. ConsoleLoggingTest checks actual MVC/console output for accepted/rejected commands, AI proposals, invalid input, authentication and database failures.

Mapped game errors log their reason and HTTP status; unexpected application/database failures include credential-safe source stack traces. Existing boundary and console tests exercise HTTP error mapping.

World-lock wait and actual transaction completion are diagnosed at DEBUG; rollback is WARN. Prepared saves/service results are not commit guarantees inside an outer transaction. PostgreSQL tests check commit/outer-transaction rollback logs and preserved state.

AI diagnostics include attempt number, outcome/type, duration and sanitized input; configured URLs, prompts, context and provider bodies are omitted. Unexpected fallback failures retain safe source traces. Simulated retry/fallback tests verify redaction.

Explicit player start logs requested UUID and created/resumed enrollment preparation with pendingCommit=true. Transaction completion establishes the final outcome; existing start and live-gameplay tests cover initialization/resume preservation.

Startup logs whether content import is disabled, import start and successful counts/duration for the supported definitions. Content paths and authored payloads are omitted; existing content startup/import tests cover successful and failing imports.

Clock startup reports the number of initialized worlds without dumping anchors or world definitions. Existing clock configuration and persistence tests cover initialization and preservation.

After-commit invalidation logs correlate notification UUID and audience count. Transport failure explicitly records committed=true and resyncRequired=true without reporting a rollback; publisher tests check safe failure diagnostics.

Realtime diagnostics identify subscriptions, streams, notification metadata, expiry and queue/dispatch/delivery failures. Worker context is explicitly restored and cleaned up; realtime tests verify correlation without thread leakage.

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