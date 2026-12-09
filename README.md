# Textadventure

Java 21/Spring Boot backend, PostgreSQL, a React/TypeScript text console, and
external YAML story content. The live slice supports authenticated player
initialization, persistent tile movement, look/object/item/inventory commands,
recipes, NPC dialogue/gifts, item-delivery quests, persisted doors and events, daily
NPC routines, authoritative time and SSE view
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

The YAML example and backend default both use 20 real minutes per game day (`E08-02`). Currency-dependent story proposals and extensive weekday/date schedules remain outside the approved release (`E18-02`–`E18-04`, `E18-07`).

## Where things live

| Area | Responsibility |
|---|---|
| `functional-requirements.md`, `AGENTS.md` | Authoritative requirements and implementation policy |
| `Story/` | Evolving plot/character notes; `content-yaml/` is the runtime content source |
| `Backend/.../command`, `ai` | Deterministic parsing and bounded AI proposals for the same typed commands |
| `Backend/.../engine`, `domain`, `worlddefinition` | Pure gameplay rules, immutable state, validated content models |
| `Backend/.../application` | Sessions, world-locked commands, quest/event effects and the independent world timeline |
| `Backend/.../persistence`, `src/main/resources/db/migration` | PostgreSQL state, additive Flyway migrations; published V1–V5 remain unchanged |
| `Frontend/src/api`, `game`, `components`, `content` | Authenticated API/SSE, console history, rendering and English UI text; no authoritative rules |
| `Docker/`, `compose.yaml`, `.github/workflows/` | Separate release images, persistent database stack and verification/release CI |
| `docs/` | Technical documentation and diagrams; historical proposals can differ from the current contracts below |

The `...` backend paths above start at `Backend/src/main/java/at/htl/textadventure/`.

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
and basic lifecycle. Additional authored quests can use `HAND_OVER_ITEM` with
`give <item> to <npc>`, item rewards and completion events. The existing example
story is preserved; see [content authoring](Story/content-yaml/README.md).

Numbered dialogue answers can be selected with `answer <number> to <npc>`;
conversation choices and once-only gifts persist separately per player.
Views list authored interactions for visible objects/items/NPCs.
Objects can explicitly allow examine/use/open. `open <object>` and using the
required key persist shared unlocks; connections can reference the same door from
both sides. NPC dialogue nodes can grant items once per player. Events support
pickup, conversation, room entry, opening, quest completion and absolute game-time
triggers, with validated message/item/open actions and injectable randomness.
Daily routines use schedule schema 2; legacy schema-1 weekday examples stay inactive.
Timed events and NPC movement run on the server independently of commands, catch
up after downtime and publish view invalidations after commit. Scheduled messages
are persisted for enrolled players and delivered with their next accepted gameplay
action; view/time/quest queries remain read-only.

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

## Remaining product scope

Extensive weekday/date schedules, recurring/random-event chains, time-gated
rooms/quests, backups and complete crash/deployment acceptance remain outside
this integration. Excluded currencies/maps/survival
features remain excluded. Story text still contains intentional placeholders.
Carla interpretation is wired into unknown-command execution when AI_API_KEY is configured. Its validated typed proposals use the same authoritative engine; see [Backend/API.md](Backend/API.md).
See [functional requirements](functional-requirements.md) for priorities and
[AGENTS.md](AGENTS.md) for architectural rules and implementation policy.

This integration addresses E02-01–E02-06, E05-02/E05-04/E05-09, E06-08,
E08-01–E08-03/E08-05/E08-06, E09-03/E09-05/E09-06, E10-02–E10-07,
E11-01–E11-05, E12-04/E12-05 and E13-05–E13-09 as applicable to the implemented
slice, without claiming every row or full product acceptance is complete.
The game-logic extension additionally implements E03-03–E03-05/E03-07,
E04-01/E04-05/E04-06, E05-08, E06-02–E06-06/E06-08, E07-01–E07-04,
E08-04, E09-02/E09-04, and NFR-08/NFR-11 within the supported content formats.
Story placeholders and proposals are not treated as implementation TODOs or
approval for excluded mechanics. New definitions/text are imported by stable key;
existing inventories, collected items, grants, event decisions and quests survive.

Game-logic verification (2026-12-09): Java 21 backend `verify` reported 593 tests,
592 passed and one opt-in live-provider test skipped. After the final recipe/key
precedence fix, 87 affected engine/boundary/content/PostgreSQL regression tests
passed and the JAR was rebuilt. All 130 frontend tests, lint and production build
passed. V1–V5 migrations and authored story text remain unchanged. No live AI
request, deployment, or database reset was performed.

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

Legacy gameplay regression tests use the frozen YAML under Backend/src/test/resources/legacy-content so story edits do not change their scenarios. Production content tests load Story/content-yaml directly (E12-05).

Final story import supports information/object objectives, conditional dialogues, container/tool definitions, quantity recipes and approved weekday routines. Compatibility aliases and the configurable floor link are resolved in memory; authored YAML is never rewritten (E06-07, E12-05).

The engine executes pet/interact commands, conditional dialogue choices, quantity pickups/recipes, tool-gated shared containers and sticker purchases/exchanges. Trades use whole stickers and atomic capacity checks: coin = 1 LS, DS = 10 LS, tickets = 10 LS plus 20% tax (E04-06, E05-06, approved E18-02/E18-03).

Additive V7 persists recurring coin periods and archives the recognized two-tile demo before a one-time campus relocation. Player knowledge, pet counters, shared container claims and dialogue quest events survive restarts; inventories, completed objectives and clock anchors are preserved. SchoolStoryIntegrationTest exercises the full production quest and upgrade on PostgreSQL (E07, E08-04, E09, E11-05).

AI fallback can propose typed BUY, EXCHANGE and INTERACT actions and pickup quantities. Only visible shop offers/currencies join its context; the output schema is extended in memory, with no actions.yaml edits or live-provider calls. SchoolStoryRulesTest covers economy limits, container claims, conditional answers, parser forms and AI validation (E14-01).

The local English guide explains stack pickups, petting, object interactions and shop commands. It remains available offline; the frontend only forwards commands and renders backend-provided offers/replies. Verified with all 130 frontend tests, lint and production build (E13-02, E13-11).

The isolated HTTP/SSE regression fixture imports PlayerPresence explicitly, matching the production realtime configuration. Backend verify requires Docker and exercises real PostgreSQL integration tests.
