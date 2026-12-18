# Textadventure

Java 21/Spring Boot backend, PostgreSQL, a React/TypeScript text console, and
external YAML story content. The live slice supports authenticated player
initialization, persistent tile movement, look/object/item/inventory commands,
recipes, conditional NPC dialogue/gifts, information and item-delivery quests,
persisted doors and events, weekday NPC routines, sticker trading, authoritative time and SSE view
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

## Run locally

For the released container stack, start Docker, copy `example.env` to a private
root `.env`, set `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD`,
then run `docker compose up -d` from the root and open http://localhost:8367.
Root Compose uses PostgreSQL 17 and separately published frontend/backend images;
it pulls releases rather than building this checkout. Existing volumes are preserved.
The console header displays the release version built into the frontend image.
For current-source development, use a reachable PostgreSQL 17 instance and run
the backend with the datasource/content environment settings below.

The backend and final story use 20 real minutes per game day (`E08-02`). Authored
clock metadata never replaces an existing
clock. The team explicitly approved sticker/coin trading and the authored weekday
schedules for this integration (`E06-07`, limited override of `E18-02`, `E18-03`,
`E18-07`).

## Final story integration

The backend loads 145 rooms, 409 tiles, nine NPCs and their weekday routines, and the
answer-key quest. Talk to WL and select the classroom answers to begin. The cat
gives an objective-specific hint after every third pet; information, interactions,
dialogue conditions, ticket handover, ladder repair, shelf access and key return
advance through the same persisted command pipeline.

New players start on the ground floor in Main Hall, `main-hall-25-21` in `world.yaml`
(`E02-06`). The school map marks that tile with `@` at x=25, y=21 and the EG/OG
stair landings with `==`. Main Hall OG, east of the upper landing at OG x=32, y=2,
carries the OG `@`.
Returning players keep their saved positions and progress (`E11-05`).

The ground-floor tiles, rooms and exits in `rooms.yaml` follow the EG diagram in
[`Story/map/Map.md`](Story/map/Map.md): blank cells between light dividers are
hallway tiles, each enclosed room is one tile on one of its cells, and `#`/light
dividers become exits. Tile keys carry the map coordinates (for example
`cafe-31-18`). Main Hall is not drawn; it lies directly south of the `@` start.
This layout renamed and removed earlier EG tile keys, so a world imported from the
previous layout fails the stable-key check: run **Reset world** (or start with an
empty database) once after deploying it. Verify with `SchoolStoryContentTest`,
`GameMapServiceTest` and `SchoolStoryIntegrationTest`.

Rosie exchanges coins/stickers and sells the authored tickets: 1 coin = 1 LS,
1 DS = 10 LS; each ticket costs 10 LS plus 20% tax. The coffee machine produces
one coin every five game minutes. Missed intervals are caught up transactionally,
with at most the item's maximum ground stack. Shop payments, change, item grants
and dialogue events either succeed together or leave state unchanged.

Compatibility lives in backend code/configuration: legacy tile/dialog/NPC aliases,
the answer-key container, and two otherwise disconnected floor grids are resolved
without rewriting story files. The configurable floor connection runs south from
`eg-hallway-30-20` to `og-hallway-31-2` and north back. See the backend README for
`game.story.*` settings and migration safeguards. A recognized old two-tile demo
is archived and its players and items move to Main Hall once. Saved inventories,
quest progress and clocks are preserved. Map edits may drop tiles and exits of rooms
that still exist: their players, ground items and NPCs move to the nearest tile of the
same room on import, so an existing database upgrades without a reset. Removed rooms
and other removed stable keys still fail import.

Wurzinger’s office appears as **WU** in room output, directions and the ground-floor
map (`E03-01`, `E13-04`, `E13-05`). Startup updates the display label using the existing
room and tile keys.

The YAML's prose about debt, haunting and being caught/reset has no executable
triggers or rules yet. Those passages remain story text; this integration does not
invent mechanics for them. NPC views show their public opening sentence, keeping
private biographies out of player/AI projections.

Verify the production story and upgrade using `SchoolStoryContentTest`,
`SchoolStoryRulesTest` and `SchoolStoryIntegrationTest`; run the complete backend
verification and frontend checks listed below. Historical sample tests now use the
frozen `Backend/src/test/resources/legacy-content` fixture.

## Where things live

| Area | Responsibility |
|---|---|
| `functional-requirements.md`, `AGENTS.md` | Authoritative requirements and implementation policy |
| `Story/` | Evolving plot/character notes; `content-yaml/` is the runtime content source |
| `Backend/.../command`, `ai` | Deterministic parsing and bounded AI proposals for the same typed commands |
| `Backend/.../engine`, `domain`, `worlddefinition` | Pure gameplay rules, immutable state, validated content models |
| `Backend/.../application` | Sessions, world-locked commands, quest/event effects and the independent world timeline |
| `Backend/.../persistence`, `src/main/resources/db/migration` | PostgreSQL state and additive Flyway migrations through V9 |
| `Frontend/src/api`, `game`, `components`, `content` | Authenticated API/SSE, console history, rendering and English UI text; no authoritative rules |
| `Docker/`, `compose.yaml`, `.github/workflows/` | Separate release images, persistent database stack and verification/release CI |
| `docs/` | Technical documentation and diagrams; historical proposals can differ from the current contracts below |

The `...` backend paths above start at `Backend/src/main/java/at/htl/textadventure/`.

From `Frontend/` run `npm ci` and `npm run dev`, then open http://localhost:5173.
Choose **School account** to sign in and save progress, or **Join as a guest**
to play in the shared world with a temporary player. An isolated UI demo remains available at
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

## Documentation

The technical documentation (game concept, architecture, operations, reference) is a German website under [`docs/`](docs/README.md), built with Astro/Starlight and D2. Tables, diagrams and code excerpts are generated from the repository on every build.

```bash
make docs-setup   # once: Python environment and Node packages
make docs-dev     # development server on http://localhost:4321
make docs         # builds docs/dist and checks all internal links
make docs-image   # same image as CI, on http://localhost:8368
```

Requirements: Node.js 22+, Python 3.12+ and D2 0.9.0 (or only Docker for `make docs-image`). The workflow `.github/workflows/docs.yml` checks the build on pull requests and, after every successful release on `main`, publishes `ghcr.io/5dhif-syp/textadventure/docs` with the release version. The Kubernetes manifest serves it on port 8368. Details are in [`docs/README.md`](docs/README.md).

## Play and API

The **Enter the world** screen offers school sign-in and guest play. After
joining, it shows the welcome and command examples until the first command.
The first school sign-in asks for a player name. Returning players use the same
school account to resume their save. Player names are unique across school
accounts and active guests, so `Explorer` and `explorer` claim the same name.
Guest progress ends when the tab closes or reloads. A guest has up to four hours
to play, and any shared world changes still apply.
The V8 upgrade retires the previous name-only saves and frees their names.

The **World administration** panel appears after a fresh school sign-in for
`sneeld22` and `trelud22`. **Reload YAML** imports the configured content and
preserves progress. **Reset world** requires typing `RESET`, then clears the game
data, player accounts and sessions and rebuilds the world from YAML. Everyone
signs in again after a reset. [Admin API and verification](Backend/README.md#world-administration)

Set `LDAP_SERVER`, `LDAP_DOMAIN`, and `BASE_DN` in the backend environment to
enable school sign-in. Set `LDAP_KERBEROS_REALM` to use Kerberos with encrypted
LDAP in an Active Directory domain. LDAPS is the default.
Serve the game over HTTPS outside loopback development.
[LDAP configuration and verification](Backend/README.md#configure-school-sign-in)

School sessions use browser session storage. Guest credentials live in page
memory. After sign-in, joining as a guest, or reconnecting, the client calls
idempotent `POST /api/game/start`, which enrolls that trusted identity
at the authored starting tile only when absent. Existing position, inventory,
dialogue and quests are preserved. `GET /api/game/view` remains read-only.

`POST /api/game/commands` (alias `/api/commands`) accepts unchanged JSON text with
a bearer token. Try `look`, `go east`, `go west`, `inventory`, `pet cat`,
`look at blackboard`, `talk to Birgit Walzl`, `show quests`, `time`
and `help`. The console's `players` command lists players visible on your tile.
A command moves at most one cardinal tile. Invalid actions leave
state unchanged. Inventory is displayed only on command with server-owned weight.

In the frontend, `help` displays a local English player guide covering movement,
items and backpack weight, combinations, conversations, quests, time and console
controls (`E13-02`, `E13-11`). It works without fetching server help and also backs
the offline `Game help` panel. Demo mode provides instructions for its sample
commands. Verify with the frontend tests, lint and build commands below.

The ASCII school grid is always shown beside the console in every room, as if
`map` had been typed (`E13-04`). **Requirement deviation:** `E13-03` (Must) says there is no permanently visible map. The always-visible map was explicitly requested and deliberately deviates from that row; `functional-requirements.md` is unchanged, so the team must confirm or reprioritize `E13-03`. A highlighted `●` marks the player's own
tile; the backend sends that coordinate as `location.position` `{x,y,z}` in every
view, and the panel follows the player's floor (z `0` = EG, `1` = OG). `map eg` or
`map og` shows another floor until the player changes floors; `map` follows the
player again. `hide map` only explains that the map stays visible. The panel
refreshes the diagram from [`Story/map/Map.md`](Story/map/Map.md) through the
backend every two seconds and closes only on logout. Walkable tiles and exits still
come from `Story/content-yaml/rooms.yaml`. Verify with
`npm test -- tests/map-panel.test.tsx` and the backend `GameViewControllerTest`.

Type `debug` to toggle diagnostics. Signed-in players can check their own saved
room, tile and coordinates through the read-only `GET /api/debug/location` endpoint.
See [the frontend guide](Frontend/README.md) and [backend map endpoint/configuration](Backend/README.md#external-content-and-startup).

The legacy test quest starts by talking to the teacher and returning chalk.
Ordered HAVE_ITEM, INTERACT_WITH_NPC and ENTER_ROOM objectives support persisted ACTIVE/COMPLETED progress per player;
absence means NOT_STARTED. There are no currency rewards. This covers the query
and basic lifecycle. Additional authored quests can use `HAND_OVER_ITEM` with
`give <item> to <npc>`, item rewards and completion events. The existing example
story source is preserved; the current integration contract is documented above
and in [the backend README](Backend/README.md).

Dialogue prompts show how to select a numbered answer with `answer <number> to <npc>`.
Use an answer to take a branch or choose an item-gated option. Talking again after
a dialogue ends opens it from the start. Common titles work in NPC commands, as in
`talk to Mr. Loibner`. Choices and once-only gifts persist separately per player
(`E06-02`, `E06-08`). A failed background refresh leaves commands available while
the frontend retries the visible room. Verify with the backend and frontend test
commands below.
Views list authored interactions for visible objects/items/NPCs.
Objects can explicitly allow examine/use/open. `open <object>` and using the
required key persist shared unlocks; connections can reference the same door from
both sides. NPC dialogue nodes can grant items once per player. Events support
pickup, conversation, room entry, opening, quest completion and absolute game-time
triggers, with validated message/item/open actions and injectable randomness.
Gameplay rolls use a generator built into the release Java runtime so the
backend can start in the Temurin 21 JRE container.
Daily routines use schedule schema 2; the approved schema-1 weekday schedules also execute.
Timed events and NPC movement run on the server independently of commands, catch
up after downtime and publish view invalidations after commit. Scheduled messages
are persisted for enrolled players and delivered with their next accepted gameplay
action; view/time/quest queries remain read-only.

Views expose only current-tile visible objects/items/NPCs/other players, permitted
directions and backend-derived day/date/time. The default is exactly 20 real
minutes per game day. PostgreSQL anchors preserve downtime. The console header
estimates the display between snapshots at the default scale, and `time`
returns the server clock. Scale/version settings are documented in the backend.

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
seeded once by stable key; collected items never respawn on replay. Dropped tiles
relocate their runtime state within the same room; removing rooms or other keys, or
changing quest objectives, requires an explicit migration. No database or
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

Absolute dated appointments, recurring/random-event chains beyond coin spawning, time-gated
rooms/quests, backups and complete crash/deployment acceptance remain outside
this integration. Survival stats and currencies beyond the approved sticker/coin
trades remain deferred. Story text still contains intentional placeholders.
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
The final story integration adds E06-07 weekday routines and the explicitly approved
sticker/shop portions of E18-02/E18-03/E18-07; the translated priority rows stay intact.
Story placeholders and proposals are not treated as implementation TODOs or
approval for excluded mechanics. New definitions/text are imported by stable key;
existing inventories, collected items, grants, event decisions and quests survive.

The latest merged story also contains one orphaned WEST exit between the retired
demo tiles inside the EG hallway. The importer ignores only that exact known
remnant when both old tiles are absent; other missing/misplaced exits still fail.

Final-story verification (2026-12-09): Java 21 backend `verify` reported 693 tests,
691 passed and two opt-in live-provider tests skipped. This includes real
PostgreSQL quest, trade, shared-tile, rollback, migration and restart tests.
All 130 frontend tests, lint and production build passed. V1–V6 migrations remain
unchanged. All Story files match story commit `fb403b3` exactly. No live AI
request, deployment, or database reset was performed. Production-content tests
allow additive rooms/items/NPCs; frozen legacy fixtures keep regression scenarios
independent of ongoing story edits.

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
Accuracy measurement: a versioned AI test set (movement, items, combinations, NPCs,
invalid input, prompt injection) reports per-category accuracy against the real AI and
fails on any injection-caused state change. It is opt-in (AI_API_KEY plus -Dai.eval=true)
and never runs in CI; see [Backend/AI-EVAL.md](Backend/AI-EVAL.md).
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
