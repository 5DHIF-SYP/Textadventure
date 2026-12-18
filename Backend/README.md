# Textadventure Backend

## Final story runtime (current contract)

The user's approved scope includes the final story's sticker/coin trading and
weekday schedules (`E06-07`, limited exceptions to `E18-02`, `E18-03`, `E18-07`).
Final story content remains unchanged except `world.yaml`, whose starting tile is
now Main Hall `main-hall-25-21`, matching the `@` marker in `Story/map/Map.md`.
The player-facing ASCII map is authored separately in `Story/map/Map.md` and served
from that file by `GET /api/game/map?floor=eg|og`.
The root README describes the playable quest and remaining prose-only content.

- Schema-1 room entity references, conditional `requires.hasItem` choices,
  `DIALOG_NODE_REACHED` events with `START_QUEST`/`TAKE_ITEM`, `GIVE_ITEM` quest
  objectives, `FIND_INFORMATION`, `INTERACT_OBJECT`, pet hints, contained items,
  `requiresItemKey`, recipe quantities and weekly routines now execute.
- Legacy `*-intro` dialogues resolve to a unique dialogue owned by the NPC;
  abbreviated NPC references resolve uniquely. Missing `room-0-0` aliases resolve
  only for a room with one tile. The answer-key room/lock aliases resolve through
  the authored containing object. Other invalid references still fail startup.
  A bare `description: -` is read as the literal placeholder in memory; `none` is
  also a placeholder in the current story. Runtime
  tile views use the room name for this placeholder. Source bytes are untouched.
  The campus's exact orphaned `main-hall-1-0 WEST main-hall-0-0` exit in
  `eg-hallway` is ignored only when both retired demo tiles are absent. Other
  invalid exits still fail; archived demo saves retain their old definitions.
- Weekly entries use the authoritative calendar date, half-open times and the
  starting weekday for overnight entries. Null locations mean the NPC's home;
  room-only locations choose the nearest walkable tile to home, with stable-key
  tie-breaking. Free-text activity labels do not invent patrol/random movement.
  Daily schema-2 entries continue to work. Restart/downtime derives the current
  location directly, rather than replaying obsolete movements.
- Examining relevant room objects and hearing spoken room/NPC clues records
  knowledge per player. Matching uses the referenced room name or NPC surname
  from the definitions. Ordered objectives reuse known facts/interactions but
  never consume an item or complete a future handover early. The classroom's
  authored event assigns the quest; merely talking to WL does not.
- `pet <target>`, `interact with <target>`, `take <amount> <item>`,
  `buy <amount> <item> from <npc>` and
  `exchange <amount> <item> for <currency> with <npc>` use the normal parser,
  engine, transaction and visibility checks. LS/DS abbreviations are accepted.
  Conditional answers are filtered and revalidated when selected. Dialogue item
  debits, grants and progress changes are atomic; once decisions persist.
- Contained items are not seeded on the floor. A successful tool interaction
  grants the item and persists a shared claim; failure cannot consume the claim.
  The shelf's unique answer key cannot be duplicated by another player/restart.
- AI receives visible shop offers alongside visible/carried entities, never shop
  stock from an absent NPC or hidden container contents. BUY/EXCHANGE/INTERACT and
  pickup quantities extend the loaded output schema in memory; `actions.yaml`
  stays untouched. Missing OPEN/GIVE/CHOOSE schema entries are also supplied in
  memory. Proposals still use current-state validation and the engine.
  Provider verification uses simulated responses only.

`game.story.*` settings bind defaults absent from the source YAML. Spring's normal
environment-variable/property binding applies; for example
`GAME_STORY_UNIT_PRICE=10` or `--game.story.coin-interval-seconds=300`.

| Property | Default |
|---|---|
| `coin-item`, `base-item`, `large-item` | `coin`, `lumbus-sticker`, `dixi-sticker` |
| `large-value` | 10 base stickers per large sticker; coin/base are both worth 1 |
| `shop-npc`, `sale-item` | `staff-rosie`, `musical-tickets` |
| `unit-price`, `tax-percent` | 10 LS per ticket, 20%; tax rounds up to whole LS |
| `coin-interval-seconds` | 300 game seconds, independent of the real-time scale |
| `lower-landing`, `upper-landing` | `eg-hallway-30-20`, `og-hallway-31-2` |

Economy binding activates only when all referenced items/NPC and the authored coin
machine exist. The two floor endpoints add reciprocal SOUTH/NORTH exits only when
both exist; an authored conflicting exit fails rather than being overwritten.
These are integration defaults, not changes to the story map. Denomination values
cannot silently change on an existing save. Definition mechanics affecting saved
quests/events still require explicit migrations.

Additive **V7** adds `world_story_clock` (last processed recurring coin period) and
`story_compatibility_archive` (original demo map/definitions). Published V1–V6
remain unchanged. JSON snapshots add nullable-default player knowledge/pet counters
and shared container claims; V5/V6 snapshots restore with empty defaults. The world
lock protects coin catch-up and shared claims. Catch-up caps the ground coin stack
at the authored maximum and records every elapsed period, including capped ones.

An explicit, narrow compatibility upgrade recognizes only the original
`main-world` two-tile demo when importing the final campus. It archives the old
definitions, retains old stable IDs at reserved nonwalkable coordinates, preserves
legacy definitions/quests, and moves players, ground items and NPCs from those two
tiles to Main Hall once (`main-hall-25-21`; databases upgraded under earlier layouts
used `main-hall-28-21` or `main-hall-29-24`, which a later import relocates into the
current Main Hall tile like any other removed tile). Backpacks, grants, completed objectives and
clock anchors are preserved. This does not relax deletion checks for other maps.

Run `.\mvnw.cmd -B verify` with JDK 21 and Docker (or `./mvnw -B verify`).
`SchoolStoryIntegrationTest` walks the actual final quest through production
services/PostgreSQL, rejects premature/underfunded trades and handovers, checks
restart/coin idempotence, and upgrades an existing demo twice. Pure content/rule
tests cover all map imports, quantities, rates, stack limits and weekday edges.
Legacy examples live in `src/test/resources/legacy-content` and the team's
`src/test/resources/content/gameplay` fixture; no test fixture
is packaged as runtime content. Story source ownership stays with the story team.

## Live gameplay integration

This current contract supersedes the older scaffold/deferred-runtime status notes
in the architectural history below. Run the existing Java 21 backend with
PostgreSQL and APP_WORLD_CONTENT_PATH pointing to Story/content-yaml. Import is
explicit; without that path the production runtime is absent and commands return
501. With the path, the live engine restores and persists its complete supported
state through PersistentGameRuntime and GameplayStore.

Players may share an accessible tile. `GameplayStore.load` does not use any other
player's saved position as a collision obstacle, regardless of session/connection
status. Player names still appear in the permitted current-tile view. Existing
connections, walkability, blocked-tile and access checks remain in the engine;
`WorldState.occupiedTileKeys` is reserved for explicit non-player obstacles and is
currently empty in production. World locking and optimistic player versions still
protect concurrent writes and unique-item ownership. No migration or saved-state
reset is needed (`E02-04`, `E10-01`, `E10-04`, approved shared-tile policy).

`SharedTileMovementIntegrationTest` runs the real importer, runtime, transactions
and PostgreSQL against a temporary three-position world with a wall and unique
item. It checks shared spawn/destinations, same-tile visibility, logged-out players,
simultaneous arrivals, adjacent swaps, rejected wall/missing-exit moves, rollback,
unique-item races and overlapping positions after application restart. Its YAML is
test-only and does not replace `Story/content-yaml` in production. Run
`.\mvnw.cmd -B '-Dtest=SharedTileMovementIntegrationTest' test` with Docker.

- Create/resume a bearer session, then POST `/api/game/start` (204). This explicit,
  trusted-identity operation initializes absent player/backpack records only.
  Repeating it preserves saved position, inventory, dialogue, quests and version.
  GET/session authentication never spawns players or initializes missing state.
- GET `/api/game/view` is read-only and returns location (including `position`
  `{x,y,z}`, the requesting player's own authored tile coordinate used for the map
  marker; command results carry the same view), four permitted direction
  descriptions, `{day,date,time}` and current-tile visible `objects`, `npcs` and
  `players`. No internal IDs, hidden targets or other players' inventories pass
  through. Current-tile fixed objects and ground items share the objects list.
- GET `/api/game/map?floor=eg|og` returns the matching fenced diagram from
  `APP_MAP_CONTENT_PATH` as `{floor,content}`. The file is read on every request;
  the always-visible frontend map panel refreshes every two seconds, so edits appear without
  rebuilding or restarting. This changes the displayed diagram only; gameplay
  tile connections remain authored in `rooms.yaml`.
- POST `/api/game/commands` and `/api/commands` share the unchanged-text, typed
  parser, engine and world-locked transaction pipeline. Look, cardinal movement,
  item/inventory/recipe and dialogue commands now execute in production. Inventory
  is the optional top-level field; quest/time details are the optional `result`.
- `time`/`show time` use the persisted clock; `quests`/`show quests` query only the
  authenticated player's active progress. NPC conversations assign authored
  quests. Ordered HAVE_ITEM, INTERACT_WITH_NPC and ENTER_ROOM objectives advance
  only from accepted state, and completed quests never restart. Unstarted quests
  have no row and are omitted. HAND_OVER_ITEM, item rewards, command/time events
  and simple daily schedules are now supported as described below. Currency
  rewards remain rejected (E18-02).
- The sample `find-chalk` quest obtains chalk through the teacher's help dialogue.
  The once-per-player dialogue grant lets every player complete this quest while
  shared world pickups remain unique and non-respawning (E09-01, E09-02, E10-04).
- Changed engine state or quest progress publishes through the existing
  AfterCommitNotificationPublisher for all enrolled players in the same world.
  Rejected/unchanged commands do not publish; rollback cancels notices. The
  metadata-only `/api/realtime` stream always starts with resync-required. The
  frontend refetches an authorized view; there is no gameplay payload or replay.
- Player names are projected from saved positions on the current tile, including
  disconnected players. Player positions never block movement. Explicit non-player
  obstacles and access conditions still do. Realtime connection presence remains
  instance-local for stream management.
- Boundary failures retain `{status:"error",code,message}` with appropriate HTTP
  status. Gameplay rejection is HTTP 200 with `{status:"rejected",code,message}`.
  A player who has not used the explicit start operation receives 409 from GET.

V5 adds `gameplay_content` (schema version 1 validated definition JSONB),
`world_game_state` (shared items, NPC positions and per-key seed markers),
`player_game_state` (inventory and dialogue JSONB), and `player_quest_progress`
(ACTIVE/COMPLETED plus completed objective keys). Position/version remain in the
existing player_state table. Player presence is projected separately for views;
non-player collision input is runtime-only and currently empty.
Definition import and runtime changes use the same world lock. Published V1-V4
are unchanged; snapshots never replace missing state during reads/commands.
Stable keys cannot disappear and quest assignment/objective changes require an
explicit progress migration. New definition keys seed once; replay preserves
collected items, inventories, NPC state and clock references.

The final story replaces the original demo's item and recipe definitions.
The explicit archived compatibility upgrade retains those keys for existing saves
without putting them back into story files. `AuthoredContentTest` validates the
actual source independently of fixtures; `AuthoredContentUpgradeIntegrationTest`
verifies preserved inventories/completed quests and the intentional spawn relocation
(`E11-01`, `E12-05`). Other stable-key removals still require explicit migrations.

```mermaid
erDiagram
    SHARED_WORLD ||--o| GAMEPLAY_CONTENT : defines
    GAMEPLAY_CONTENT ||--|| WORLD_GAME_STATE : persists
    SHARED_WORLD ||--o{ PLAYER_STATE : contains
    PLAYER_STATE ||--o| PLAYER_GAME_STATE : persists
    PLAYER_GAME_STATE ||--o{ PLAYER_QUEST_PROGRESS : tracks
```

This extends the documented persistence model; the original UML artifact is still
unavailable, so this is not a claim of full E12-03 source verification.

## Game logic and evolving content

The current implementation extends E03–E09 and supersedes earlier deferred-feature
notes in the architectural history below. `engine/` remains pure; application
services orchestrate all writes under `WorldTransactions`. Content is read from
PostgreSQL definitions, with no mutable world cache or hard-coded storyline.
The command boundary validates the engine view before attempting any save, then
validates rewards/events before committing the combined transition. A bad view
cannot cause even an attempted persistence call; failures after a write still roll
back through the enclosing transaction.
See [the YAML contract and examples](../Story/content-yaml/README.md) before authoring.

- `open <object>` and `use <key> on <door>` validate visible targets, allowed verbs
  and carried keys. Movement through a closed keyed passage checks possession
  before unlocking. A collision/invalid move never unlocks it. Open state is shared
  and persisted by object key. Both directed connections may reference one door;
  reverse movement is never synthesized. Locked destinations do not leak their
  descriptions in views. Recipes may set `opensTarget: true` atomically with inputs
  and result items. Disallowed actions leave state unchanged.
  An exact authored recipe takes precedence over generic key use, so its input
  consumption and results cannot be bypassed by the key-opening shortcut.
- Dialogue nodes may define `giveItems`, granted once per NPC/node/player. Grant
  markers and the last shown node persist independently. `answer <number> to <npc>`
  (alias `choose <number> with <npc>`) selects only an offered numbered answer from
  that visible NPC's last shown node. A null nextNodeKey ends/resets the conversation;
  grants remain claimed. Another `talk` follows a single unconditional continuation
  for compatibility, repeats the prompt at branches or item-gated steps, and starts
  again at the opening node after a terminal line. Prompts include the command to
  select an answer. Common titles such as `Mr.` are accepted in talk, answer and
  handover commands. Invalid answers leave all progress unchanged. Visible object
  interactions are included in the optional view `interactions` list using resource
  strings already supported by the frontend.
  Grant markers survive drops and restarts. Quest `HAND_OVER_ITEM` accepts only the
  current ordered objective of an active quest, consuming exactly its requested
  amount through `give <item> to <npc>`. `recipientNpcKey` optionally overrides
  the assigning NPC. Matching multiple quests chooses the first authored eligible
  quest; one delivery never counts for two. Completion item rewards are once-only.
- NPC interactions, pickup, actual room changes, object opening and quest completion
  can trigger events. Each matching event rolls once; `chancePercent` is finite
  0–100. `oncePerSession` is retained from the authored format and means once per
  persistent player identity, including a failed roll, across reconnect/restart.
  Non-once events evaluate on each matching action. Event decisions/counts and
  effects commit atomically. Actions cannot recursively invoke events/quests.
- `SHOW_MESSAGE`, `GIVE_ITEM`, `OPEN_OBJECT`, `SPAWN_ITEM` are explicit allowlisted
  event actions. Dialogue/event/quest inventory grants all enforce weight and stack
  limits; failure rejects the entire triggering command before writes. This also
  preserves handover items/progress on reward failure. Make backpack room and retry.
- Absolute `GAME_TIME` events evaluate once per world, in timestamp/key order,
  including missed triggers after downtime. They can announce, open or spawn;
  personal `GIVE_ITEM` and recurring time triggers are rejected. Announcements go
  to a durable inbox for currently enrolled players and appear in their next
  accepted non-query command. They are not SSE message payloads. A rolled-back
  command does not acknowledge announcements. GET, look, inventory, time, quests
  and help remain read-only and never start/advance a quest or event.
- Daily NPC schedules use schema 2, quoted ISO local times, nonoverlapping
  half-open intervals `[start,end)`, with overnight intervals allowed. Outside an
  interval the NPC returns to its authored initial tile. Runtime loading derives
  current NPC positions without writes, so reads/AI validation do not depend on
  ticker lag. The world timeline persists current positions and publishes after
  commit independently of player input. It derives the current interval after
  downtime rather than replaying obsolete intermediate moves. Legacy schema-1
  weekday schedules now execute under the explicit final-story approval (E06-07).

The campus import corrects Wurzinger’s office label to `WU` using the existing
`wv` room and `wv-38-20` tile keys. Regular startup synchronization applies the
display correction to existing worlds and preserves saved positions.
Run `.\mvnw.cmd -B "-Dtest=SchoolStoryContentTest,SchoolStoryRulesTest,SchoolStoryIntegrationTest" test`
from `Backend/` with Docker to verify dialogue choices, the imported label and
saved office positions across restart (`E03-01`, `E06-02`, `E06-08`).

`WorldTimelineService` starts ticking after application readiness, every 1000 ms
by default. Configure `game.timeline.tick-ms` / `GAME_TIMELINE_TICK_MS` and
`game.timeline.initial-delay-ms` / `GAME_TIMELINE_INITIAL_DELAY_MS` (default 5000).
`game.timeline.enabled=false` / `GAME_TIMELINE_ENABLED=false` disables automatic
world ticks for deterministic tests. Scheduled positions are still derived on
reads and expired guest sessions are still cleaned up.
The production random generator is a replaceable Spring `RandomGenerator` bean.
It uses `java.util.Random` from `java.base` so gameplay starts in the Temurin 21
release JRE, which omits the `jdk.random` provider. Tests can still inject seeded
or controlled generators. Run
`./mvnw -B "-Dtest=GameplayConfigurationTest,GameplayProbabilityTest" test` from
`Backend/` (use `.\mvnw.cmd` on Windows) to verify the default, injection, and
event probability boundaries. World locks and durable decisions prevent competing
tickers from repeating committed world events. SSE delivery retains its
documented single-process limitation.

V6 adds nullable connection `door_key`, `player_event_progress`,
`world_event_progress`, and `player_event_inbox`. Event progress references the
existing player/world records, with stable definition keys validated by import.
Player JSON adds `receivedDialogGrants` and `shownDialogNodes`; shared JSON adds `openedObjects`.
These are additive optional fields: old V5 snapshots restore with empty markers
without being rewritten by reads. No published migration or existing progress
is reset. New content keys seed once, including definitions with no ground spawn.
Names/descriptions, quest objective descriptions and event message text can change.
Removing stable keys or changing quest mechanics/rewards, existing dialogue gifts/routes
or event trigger/action mechanics requires an explicit progress migration.
Append new node/event/quest keys for new story behavior. Appending choices to an
existing node preserves earlier indexes/routes; removing/repointing earlier choices
requires migration. A previously gift-free node can receive its first gift, but
an existing claimed gift definition cannot be changed implicitly. Schedule times/locations
are definition-owned and may change; runtime inventories and completed progress
remain owned by persistence.

```mermaid
erDiagram
    GAMEPLAY_CONTENT ||--o{ WORLD_EVENT_PROGRESS : records
    PLAYER_GAME_STATE ||--o{ PLAYER_EVENT_PROGRESS : records
    PLAYER_GAME_STATE ||--o{ PLAYER_EVENT_INBOX : receives
```

Run `.\mvnw.cmd -B verify` from `Backend/` with JDK 21 and Docker running.
`ExtendedGameplayTest`, `ExtendedContentValidationTest`, `GameplayProbabilityTest`,
`DailyScheduleRulesTest`, `ExtendedGameplayIntegrationTest` and
`GameplayUpgradeIntegrationTest` cover commands, invalid input, RNG boundaries,
shared unlocks, gifts/rewards, rollback, content additions/text updates, unsafe
removals, downtime, full-context restart and upgrading genuine V5 snapshots.
The original sample story remains unchanged apart from the expanded AI action schema.
`LiveGameplayIntegrationTest` boots the real production importer/runtime, checks
quest lifecycle, item-transfer concurrency, shared-tile movement, enrollment preservation,
rollback and full-context restart. `RuntimeVisibilityTest`, `GameplayActionsTest`,
`GameViewClockTest`, `QuestProgressRulesTest`, `GameStartControllerTest` and
`GameplayYamlLoaderTest` cover projection, publication decisions, rules, input and
contracts. Run `.\mvnw.cmd -B verify` from Backend/ with Docker (Linux: `./mvnw`).

## Content regression fixtures

Gameplay scenarios, view/quest presentation, AI orchestration, loader contracts,
configuration and restart tests load fixed test-only YAML through
`support/TestContent`. The fixture lives under `src/test/resources/content/gameplay/`
and uses `Regression School` as its display name. Tests may assert that fixture's
counts and example names without constraining authored story additions. The
production content path and importer are unchanged; test resources are excluded
from `target/app.jar`.

`WorldContentStartupIntegrationTest` copies the fixed world/rooms slice and edits
parsed YAML mappings for the name and authored clock metadata. Its update check
does not search for an old display name. `AuthoredContentTest` separately loads
the real `Story/content-yaml` supported slice and checks references and published
item/recipe keys. Run full `-B verify` with Docker, or target the loader/presentation
unit checks with `-Dtest=GameplayYamlLoaderTest,RuntimeVisibilityTest,GameplayActionsTest,WorldContentConfigurationTest,WorldYamlLoaderTest`.

`AuthoredContentUpgradeIntegrationTest` uses real PostgreSQL and the production
importer/runtime to save progress with the published fixture, then restart with
current authored content. The new import must preserve the player row/version,
session, inventory, completed quest and clock anchor, update allowed definition
text, and never respawn a collected item. Run
`.\mvnw.cmd -B '-Dtest=AuthoredContentTest,AuthoredContentUpgradeIntegrationTest,WorldContentStartupIntegrationTest' test`
for the authored-source and startup/upgrade regression subset (`E11-01`, `E11-05`,
`E12-05`, `E17-03`). These tests require Docker; simulated AI tests use only a local
HTTP fixture, and the opt-in live-provider test remains disabled without a key.

After switching branches, run `.\mvnw.cmd -B clean verify` (`./mvnw -B clean verify`
on Linux/macOS). Plain incremental `verify` can execute a stale compiled test whose
source existed on the previous branch. Cleaning removes `target/` build artifacts,
including those class files; it does not reset databases or container volumes.

Verification on 2026-12-09: `.\mvnw.cmd -B clean verify` succeeded with 584 reported
tests, 583 passed, zero failures/errors and one opt-in live-provider skip. All
PostgreSQL tests ran; provider integration used simulated HTTP responses. The
packaged `target/app.jar` contains production V5, with no gameplay regression YAML,
`TestContent` helper or test-only SQL migrations.

Authenticated SSE at `GET /api/realtime` and an after-commit publication boundary now provide delivery infrastructure. See [real-time delivery](#real-time-delivery) for the protocol and integration status. Clients refresh the existing authorized `/api/game/view`; production gameplay notification producers remain deferred.

## Console logging

The backend uses the existing SLF4J/Logback console appender; no additional service,
database tables, log files or dependency is required (`NFR-12`, `E15-07`). Every
application log line has an ISO timestamp with offset, level, thread and diagnostic
IDs. For example (abbreviated UUIDs below are illustrative):

```text
2026-12-09T10:00:00.123+01:00 INFO [http-worker] [request=... command=... player=...] GameCommandService - command.parsed source=parser action=Move[direction=NORTH]
2026-12-09T10:00:00.130+01:00 INFO [http-worker] [request=... command=... player=...] GameCommandService - command.completed outcome=OK code=NONE durationMs=7
```

- `RequestLoggingFilter` generates a new UUID for each request and returns it in
  `X-Request-ID`; incoming IDs are ignored. HTTP completion logs include the matched
  route template, method, status and duration. Unknown routes are `unmapped`.
  Request URLs, query strings, headers and request/response bodies are not dumped.
  Validation/authentication failures appear as HTTP 400/401 even when no command
  reaches the application service. Healthy health-check requests log at DEBUG.
- Each command gets its own `commandId`, including calls outside HTTP. Logs contain
  bounded, escaped, redacted player input, the recognized typed action and its
  arguments, parser/AI source, final outcome/code and duration. Normal engine
  rejection is an INFO outcome, even though its HTTP status is 200. Conflicts and
  unavailable runtime are WARN; unexpected application/database failures are ERROR.
- Sessions log create/revoke by trusted player UUID and expiry, with authentication
  at DEBUG. Player names, bearer tokens and token hashes are omitted. Startup logs
  summarize import counts/duration and clock initialization. AI attempts log retry
  number, result/type and duration; configured URLs, prompts, context and provider
  response bodies are omitted.
- `APP_LOG_LEVEL=DEBUG` adds world-lock wait times, actual transaction completion
  (`COMMITTED`, `ROLLED_BACK`, `UNKNOWN`), pending saves and realtime frame/fanout
  metadata. Rollback completion is always WARN. A prepared save or completed service
  call is not a commit guarantee if an outer transaction still exists; use the
  transaction completion event to establish the final database outcome.
- Realtime logs identify stream and notification UUIDs, subscriptions, expiry,
  bounded-queue/dispatch failures and disconnects. SSE HTTP logs distinguish opening
  from completion/timeout/error. Scoped context is restored on reused threads,
  transaction callbacks and asynchronous stream delivery. A notification transport
  failure after commit explicitly logs `committed=true`; it does not undo gameplay.

To enable application diagnostics locally, set the variable **in the backend
process environment**, then start/restart it:

```powershell
$env:APP_LOG_LEVEL = 'DEBUG'
.\mvnw.cmd spring-boot:run
```

Linux/macOS: `APP_LOG_LEVEL=DEBUG ./mvnw spring-boot:run`.
Default: `INFO`; use `WARN` or `ERROR` for less application output. Standard Spring
logging configuration can override levels and `logging.pattern.console`. Framework
HTTP/JDBC logging stays at INFO by default because DEBUG/TRACE can expose DTOs or
SQL bound values. Prefer `APP_LOG_LEVEL=DEBUG` over global/framework TRACE. These
settings do not change game behavior or transaction boundaries. For container
stdout use `docker compose logs -f backend`; `APP_LOG_LEVEL` must be passed into the
container environment, and changing a host `.env` alone does not configure a
variable absent from that Compose service's environment.

Troubleshoot by copying `X-Request-ID` from the failing response and searching the
console output for it, then use `commandId` to follow parsing, AI attempts and the
transaction outcome. Unexpected failures retain exception/cause types and source
frames; arbitrary exception messages and suppressed messages are omitted because
they may contain SQL values, credentials or response bodies. Cause/frame counts are
bounded. Player input redaction covers labelled passwords, secrets, tokens and API
keys, Bearer/Basic credentials, long opaque tokens and common provider keys.
Control characters are escaped/replaced and each input/action field is capped at
1000 characters plus a truncation marker. This does not recognize every possible
personal detail or arbitrary short secret; logs are developer diagnostics and
should not be shared publicly. There is no durable audit-log guarantee.

Verification: `.\mvnw.cmd -B verify` with Docker. `ConsoleLoggingTest` checks actual
console output through MVC and the real command service, including validation,
identity, parser/AI results and database-error mapping. `SafeLogTest`,
`LogContextTest` and `RequestLoggingFilterTest` cover redaction, bounded/injection-safe
fields, exception traces, context cleanup and async completion. Session, AI fallback,
retry and realtime tests check their diagnostics. `PersistenceIntegrationTest`
checks real PostgreSQL commit/outer-transaction rollback logs and preserved state.

Verification on 2026-12-09: `-B verify` succeeded with 581 reported tests, 580 passed,
zero failures/errors and one opt-in live-provider skip. All PostgreSQL tests ran;
provider integration used simulated HTTP responses, without live AI credentials.

## World YAML validation

`worlddefinition/importer/WorldYamlLoader.load(Path)` reads external UTF-8 `world.yaml` and `rooms.yaml`, validates world schema versions 1/2 and room schema version 1 and returns immutable `ImportedWorld` definitions. Only these files are read. Each is limited to 1 MiB, with safe YAML construction, duplicate-map rejection and bounded nesting/collection aliases. Numeric/string/boolean fields are checked without coercion. Duplicate keys/coordinates/exits, missing references, invalid spawn and unsupported fields fail with file/key diagnostics before any database work (`E12-05`, `E02-06`, `E11-04`).

The loader has no database side effects. Optional `gameTime` is authored metadata, not effective clock configuration. World schema 2 uses exact `realSecondsPerGameDay` and positive integer `scaleVersion`; it rejects the legacy minute field and mixed units. Legacy world schema 1 is explicitly supported: `realSecondsPerGameMinute` converts exactly by multiplying by 1440 and implies scale version 1. Both map to canonical seconds-per-day metadata, never an approximate recurring fraction. Calendar origins require microsecond precision. The authored v2 file now matches the published clock defaults (1200 seconds/day).

Verify from `Backend/`: `.\mvnw.cmd -B "-Dtest=WorldYamlLoaderTest" test` (Linux/macOS: `./mvnw`). See [the supported YAML slice](../Story/content-yaml/README.md#world-and-rooms-import-scope).

## World definition synchronization

The migration owner preserves the published clock **V3** and adds definition import as **V4**, without changing V1-V3. `tile_connection_definition` stores `(world_key, from_tile_key, direction)` identities and target tile references. `world_time_definition` stores optional authored local date/time and scale hints, separately from any future runtime clock anchor. The existing tile-coordinate uniqueness constraint becomes deferred so valid coordinate swaps can commit atomically; uniqueness is still enforced at commit. No data is reset or seeded by the migration.

```mermaid
erDiagram
    WORLD_DEFINITION ||--o| WORLD_TIME_DEFINITION : authors
    TILE_DEFINITION ||--o{ TILE_CONNECTION_DEFINITION : source
    TILE_DEFINITION ||--o{ TILE_CONNECTION_DEFINITION : destination
    WORLD_TIME_DEFINITION {
        text world_key PK,FK
        timestamp start_date_time
        numeric real_seconds_per_game_day
        bigint scale_version
    }
    TILE_CONNECTION_DEFINITION {
        text world_key PK,FK
        text from_tile_key PK,FK
        text direction PK
        text to_tile_key FK
    }
```

`WorldDefinitionSync.synchronize(ImportedWorld)` revalidates the full supported snapshot, acquires PostgreSQL transaction advisory lock **8462030501** to serialize initial imports across backend instances, then locks the existing `shared_world` row before reading/updating definitions. It upserts definition-owned fields and calls `SharedWorldRepository.createIfAbsent`. The whole operation is one transaction; any validation, reference, SQL or commit failure rolls back every change. Existing engine commands continue using their world row lock. Imports must be top-level operations: never call them while already holding an engine/world lock.

The policy is deliberately conservative: the configured import targets one shared world; a different existing world key, missing old room key, or removal of previously stored time metadata is rejected with an actionable restore-keys/migration message. This applies even if a definition currently has no runtime references. Map edits are the one supported removal: a stored tile that `rooms.yaml` no longer contains is replaced by the nearest authored tile of the **same room** (walkable first, then same floor, Manhattan distance, key). In the same transaction, players on it move there with a version bump, ground items merge into that tile's stacks, NPC positions follow, exits the file no longer lists are deleted, and the old tile is deleted. Each move logs `content.tile_relocated from=… to=…`. A dropped tile whose room has no remaining tile fails the import. Inventories, quests, dialogue, events, sessions and the clock hold no tile keys and are untouched, so a deployed database upgrades to a revised map without a reset. No duplicate world, room cascade, baseline, migration repair or runtime reset is performed. Adding definitions/exits, changing text, coordinates, room associations, walkability, spawn and exit targets is supported when the full snapshot remains valid. Reverse exits are authored explicitly.

`WorldDefinitionSync.initializePlayer(worldKey, PlayerIdentity)` is a separate backend-only operation for a future engine/session integration owner. It requires an already imported world, locks the same transaction protocol, validates the stored spawn and invokes `PlayerStateRepository.createIfAbsent` using the trusted identity UUID. Repeated calls preserve name, position and version. It issues no token and is not called automatically by session creation, views or synchronization. There is no demo-player seed or new public initialization endpoint. This implements spawn/preservation groundwork for `E02-06`, not complete playable-session recovery.

`WorldImportRepository` joins existing transactions for connection upserts/reads, definition-key inventory, authored time metadata and the import lock. Runtime ownership remains unchanged: players, inventory, item ownership, door state, NPC/dialogue/quest/event progress, session credentials and future clock anchors are not synchronized from these files. The existing `GameRuntime` is still unavailable; importing only map definitions does not supply its missing inventory/dialogue/NPC/item persistence.

Verify real PostgreSQL behavior with `.\mvnw.cmd -B "-Dtest=WorldDefinitionSyncIntegrationTest,PersistenceIntegrationTest,WorldYamlLoaderTest" test` from `Backend/` (Docker required; `./mvnw` on Linux/macOS). Tests cover first/repeated import, coordinate swaps, allowed updates, tile relocation, unsafe removals, invalid snapshots, rollback after a later SQL failure, initialization without resets, concurrent imports/world actions, and restart/session preservation.

## External content and startup

The presentation map is configured independently with `APP_MAP_CONTENT_PATH`
(Spring property `app.map-content.path`). Its Maven/IDE default is
`../Story/map/Map.md` when launched from `Backend/`. The release backend image
includes a copy; root Compose mounts `Story/map` read-only at
`/opt/textadventure/map` so host edits are served immediately. `Map.md` must have
exactly one fenced text diagram below each `## Erdgeschoss (EG)` and
`## Obergeschoss (OG)` heading. Keep the ASCII grid aligned with
`Story/map/grid_map_sketch.md`, including the EG design in lines 34–115.
Run `.\mvnw.cmd -B "-Dtest=GameMapServiceTest,GameMapControllerTest,SchoolStoryContentTest" test`
from `Backend/` to verify the relative file path, floor diagrams, spawn marker,
invalid or duplicate sections and live reads after a file edit.

Set **`APP_WORLD_CONTENT_PATH`** (Spring property `app.world-content.path`) to the external directory containing both files. There is no classpath or working-directory fallback. Without this property, import is disabled and existing scaffold/session-only workflows remain valid. Unset the variable to disable it; do not point it to an empty/missing directory. A configured unreadable, malformed, unsupported or unsafe source fails startup before readiness. Spring runs `WorldContentConfiguration`'s application runner after Flyway and before application readiness; parsing/validation precedes the synchronized database transaction. A failure never changes the committed world/player state.

PowerShell from `Backend/`, with the datasource environment configured as described below:

```powershell
$env:APP_WORLD_CONTENT_PATH = (Resolve-Path ../Story/content-yaml).Path
.\mvnw.cmd spring-boot:run
# Or: java -jar target/app.jar, with the same environment.
```

Linux/macOS from `Backend/`:

```bash
APP_WORLD_CONTENT_PATH="$(cd ../Story/content-yaml && pwd)" ./mvnw spring-boot:run
```

Keep this as an external authoring source; no second YAML directory is added under `Backend/src/main/resources`, and Maven does not bundle story files in the JAR. Loading arrangements are explicit:

| Launch | Content source |
|---|---|
| Maven/IDE/JAR | Set `APP_WORLD_CONTENT_PATH` to `Story/content-yaml/` (prefer an absolute path). |
| `Backend/docker-compose.yml` | Mounts `../Story/content-yaml` read-only at `/opt/textadventure/content`, with `APP_WORLD_CONTENT_PATH` set accordingly. Existing database volume/credentials are unchanged. |
| Standalone `Backend/Dockerfile` | Its build context is `Backend/`; mount an external content directory read-only and pass the property, as component Compose does. No parent-directory COPY is assumed. |
| Combined `Docker/Dockerfile` | Root build context explicitly copies the two authoritative Story files to `/app/content`; image default sets `APP_WORLD_CONTENT_PATH=/app/content`. Other YAML files are not copied/imported. |
| Root `compose.yaml` | Uses the published combined image and overrides its content source with the repository's read-only `Story/content-yaml` mount at `/opt/textadventure/content`. A newly built/released image containing this importer is required; Compose does not build local changes. |

Change authored files, then restart the backend to revalidate/synchronize. Editing files does not mutate a running world automatically. Do not delete volumes, repair Flyway history, or alter runtime rows to update content. Definitions are updated by stable key; unsupported removals/renames must be reviewed as a new migration. Do not run inconsistent content versions against the same shared world.

`gameTime` remains authored metadata in `world_time_definition`, including the exact day duration and scale version. Startup runs the ordered definition importer first and the existing clock initializer afterward, so newly imported worlds receive a clock before readiness. Effective clock origin/rate/version still come exclusively from backend configuration/defaults and persisted anchors. YAML edits never upsert the runtime `world_clock` table or request a rate transition. Clocks are changed only through `GameClockService.initialize` and its version/epoch rules. No clock HTTP API, NPC scheduling, full `GameContent` adapter or production `GameRuntime` is enabled by import.

Run `.\mvnw.cmd -B verify` with Docker running (`./mvnw` on Linux/macOS). `WorldContentConfigurationTest` checks path binding/disabled mode; `WorldContentStartupIntegrationTest` starts the actual application with external authored files, checks restart updates without losing position/session state, and verifies invalid/missing startup sources fail without partial imports. Full verification must include these PostgreSQL tests. To run only non-Docker tests explicitly, add `!WorldDefinitionSyncIntegrationTest,!WorldContentStartupIntegrationTest` to the existing exclusion list below.

REST-API-Grundstruktur mit PostgreSQL/JDBC-Anbindung, Flyway, persistenten Spieleridentitäten/Sessions, einem deterministischen Parser für `look` und Bewegungsrichtungen sowie reinen Tile-Bewegungsregeln. Die Persistenzschicht speichert Welt-/Raum-/Tile-Definitionen, Laufzeit-Welt-/Spielerpositionen und getrennte Authentifizierungsdaten. Die Anwendungsgrenze und eine schreibgeschützte Positionsansicht sind implementiert; vollständige Runtime-/Content-Persistenz und KI fehlen. Produktionsbefehle liefern bis dahin weiterhin 501.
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

Produktionsmigrationen gehören nach `src/main/resources/db/migration/`. `V1__world_and_player_persistence.sql` erstellt die fünf unten dokumentierten Welt-/Spielerzustandstabellen. Die vom Persistence-Entwickler integrierte `V2__create_player_sessions.sql` ergänzt Identitäten und Session-Metadaten ohne V1 zu verändern. Beide Migrationen fügen keine Inhalte oder Spieler ein. JDBC bleibt die verwendete Persistenztechnik; JPA wird dafür nicht zusätzlich benötigt. Weitere Schemaänderungen und die Nummerierung bleiben beim Persistence-Team. Flyway verwaltet seine eigene `flyway_schema_history`-Tabelle.

Flyway validiert bereits ausgeführte Migrationen; später stets eine neue Versionsdatei ergänzen, keine angewendete Datei ändern. `clean` ist deaktiviert, automatisches Baseline-Anlegen ebenfalls. Ein bereits befülltes Schema ohne Flyway-Historie benötigt eine ausdrücklich abgestimmte Übernahme; es wird nicht stillschweigend als migriert angenommen. Spring-SQL-Initialisierung ist deaktiviert. Es werden beim Start keine bestehenden Daten zurückgesetzt oder gelöscht (`E11`, Grundlage).

Die Testmigration unter `src/test/resources/db/test-migration/` erstellt ausschließlich eine Testtabelle. Sie ist nicht Teil des Laufzeit-JARs und wird von der Anwendungskonfiguration nicht geladen.

The merge keeps backend's existing V1 unchanged and adds sessions as V2. An existing backend V1 database receives only the additive session tables; existing definitions and runtime player rows are preserved. A database initialized using the standalone `player-sessions` branch's former `V1__create_player_sessions.sql` has a different migration history and needs explicitly reviewed reconciliation before running this merged backend. Do not run `repair`, change history/checksums, drop tables or reset volumes automatically. Rebuild once with `.\mvnw.cmd -B clean verify` (Linux/macOS: `./mvnw -B clean verify`) after switching from that branch so stale V1 session resources are removed from `target/`.

## Merge migration compatibility

The published backend clock migration remains `V3__create_world_clock.sql` byte-for-byte. The previously unpublished YAML-branch migration is now `V4__world_definition_import.sql`, using canonical seconds-per-day authored metadata and a separate scale version. A clean build is required after switching branches to remove stale copied V3 resources: `.\mvnw.cmd -B clean verify` (`./mvnw -B clean verify` on Linux/macOS). Tests cover upgrading a database at published V3 while preserving its clock checksum, anchor and player state.

If a development database was initialized from the unpublished YAML branch's former V3 instead, its migration history differs from published backend V3. It needs explicitly reviewed reconciliation before startup; no automatic repair, history rewrite, reset or volume deletion is performed. Content synchronization and clock initialization each keep their own transaction boundaries. A clock configuration failure stops startup without resetting the persisted clock; a completed definition sync is not rolled back by a later clock-runner failure.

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
| Definition keys | `worldKey`, room `key`, tile `key` map to `world_key`, `room_key`, `tile_key`. Room/tile keys are world-scoped. Tile coordinates are world-relative and unique within a world; room position can be derived from its tiles. Directed connections are stored by V4; door/access rules remain deferred. |
| `WorldDefinitionRepository` | `upsertWorld`, `upsertRoom`, `upsertTile` update only definition columns; `findWorld`, `findRoom`, `findTile` return immutable persistence snapshots. These low-level methods are not a YAML importer or a game-rule validator. |
| `SharedWorldRepository` | `createIfAbsent(worldKey)` creates one runtime row per definition only when absent. `findByKey` reads it; `lockByKey` obtains a PostgreSQL row lock until transaction completion. The application will select one shared world; there are no world-selection HTTP endpoints. |
| `PlayerStateRepository` | `createIfAbsent(playerId, worldKey, displayName, initialTileKey)` inserts version 0 only when absent. Existing position, name, and version are preserved; reassigning an existing ID to a different world fails. `findById` restores the stored snapshot. Names are nonblank display text, not unique identities. |
| Player identity | `player_id` is supplied by trusted backend code. The verified session's `PlayerIdentity.id` is the ID to use for future runtime state creation/lookup; a server-owned ID may still be used for explicit demo initialization. Neither a name nor a client-selected UUID authorizes access. Session endpoints are documented below. |
| Versioned writes | `savePosition(playerId, worldKey, tileKey, expectedVersion)` changes only the position and atomically increments `version`. A missing/wrong-world/stale player fails with `OptimisticLockingFailureException`. Negative versions are rejected. No blind overwrite or automatic retry is provided. |
| Transactions | All repository writes and `lockByKey` require an existing Spring transaction (`MANDATORY`). `WorldTransactions.inWorld(worldKey, callback)` starts/joins a transaction, locks the runtime world, then invokes the callback. Resolve state and validate rules **inside** that callback before writing. A propagated runtime exception rolls back all changes. |

The intended engine integration is: resolve a trusted player ID, enter `WorldTransactions.inWorld`, load the latest state, let game logic validate its typed action, and persist approved changes using the loaded player version. When called as the outer transaction boundary, the method returns after commit; when joining a caller's transaction, the caller owns the final commit. The callback runs once. A rejected action can return without writing. Let persistence failures propagate; do not catch a failure and commit partial work. Use one world per write transaction and acquire its lock before any player/resource locks. Read-only view queries need no write lock; use a read-only application transaction with suitable isolation (for example `REPEATABLE_READ`) when several queries need one consistent snapshot. Do not call AI or other network services while holding the world lock. Register invalidations with `AfterCommitNotificationPublisher` inside the successful write transaction; it queues only after the final commit.

World-level serialization is a deliberately simple initial concurrency policy across backend processes. Optimistic player versions additionally reject stale snapshots. Engine/runtime rules govern environmental collisions and unique-item pickup; writes must follow this same transaction protocol. No unique constraint is imposed on player tile occupancy: the approved multiplayer policy allows players to share a tile. Player positions must not be used as movement obstacles.

Definitions must be created together in an explicit transaction, ordered world → rooms → tiles → runtime world → optional players. Use Spring `TransactionTemplate` or an application `@Transactional` method for that initial setup; `inWorld` requires an existing runtime world. Subsequent definition synchronization must acquire that world's lock before updating definitions used by concurrent actions. The spawn foreign key is checked at commit, so an incomplete world cannot be saved. Room and player tile references must belong to the same world. Database constraints protect nonblank keys/names, required values, coordinates, references, and non-negative versions. Walkability, blocked state, adjacency, spawn suitability, and permitted actions remain importer/game-logic validations.

Without `APP_WORLD_CONTENT_PATH`, startup leaves content import disabled. With a configured path, map definitions and the shared world are synchronized as described above; there is no demo-player seed or runtime reset. Authenticated `/api/commands` still returns 501. Calling `createIfAbsent` again preserves runtime records. Definition upserts cannot overwrite player rows. Referenced definitions cannot be deleted; key renames/deletions need importer validation or an explicit versioned migration. No production gameplay delete API is provided. Runtime blocking, inventory, NPCs, quests and gameplay events require later migrations/features. Authenticated SSE infrastructure is implemented below. Session creation/revocation does not create, change or delete `player_state`.

The persistence task owns production migration numbering. Session integration uses V2; later clock work can extend/reference `shared_world`, and the importer uses the definition tables. Reserve the next migration only after checking the branch being integrated; never edit a migration already applied to a persistent database.

V2's `player_identity.id` and the runtime `player_state.player_id` share the server-assigned UUID contract, but there is deliberately no new foreign key or automatic backfill between those tables. Existing V1 runtime players are preserved and cannot be claimed by creating the same nickname. The future engine must explicitly initialize a runtime row for the authenticated UUID after world/spawn validation; session-only requests work without authored world data. A runtime row's stored display-name snapshot does not authorize access. Integrated position/inventory resume remains future work (`E11-05`, partial).

Verification from `Backend/` (Docker must be running):

```powershell
.\mvnw.cmd -B verify
# Targeted PostgreSQL persistence and startup checks:
.\mvnw.cmd -B "-Dtest=PersistenceIntegrationTest,TextadventureApplicationTests" test
```

Use `./mvnw` on Linux/macOS. Integration tests use disposable PostgreSQL containers and the real production migration. They cover mapping, constraints, explicit/idempotent creation, definition updates without runtime resets, transaction rollback, optimistic concurrency, world-lock serialization, and restart preservation. They do not prove actual container crash recovery or gameplay requirements. No Docker-dependent test is silently skipped.

## Persistent game clock

`time/GameClockService` implements continuous server-derived date/time and persistent scaling (`E08-01`–`E08-03`, `E08-05`, `E08-09`, `NFR-11`). `current(trustedWorldKey)` is read-only and returns `GameTime(date, time, day, elapsed, scaleVersion)` for future clock-to-view integration and the scheduling layer. This service contract was agreed with the API developer; no clock HTTP endpoint is added; the existing location view does not yet include game time. Client/AI input cannot set time. The command endpoint retains its existing authenticated `501` behavior.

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

Explicit Spring configuration overrides the defaults; the listed environment aliases are expanded by `application.properties`, and command-line `--game.clock.*` settings can override them. Both Compose files pass the three clock variables to the backend; `Backend/.env.example` lists their defaults. Local Maven/JAR processes require their own environment. YAML is imported as definition metadata, **not** effective runtime clock configuration. `Story/content-yaml/world.yaml` uses schema 2, exact `realSecondsPerGameDay: 1200` and `scaleVersion: 1`; other authored types remain version 1. The loader rejects minute fields in v2 and only converts them for explicitly legacy v1 input. Source/default alignment and restart/anchor preservation are tested.

Persisted anchors govern every read. Startup and `initialize(worldKey)` use the following transition rules under the existing `WorldTransactions.inWorld` lock:

| Existing clock and requested settings | Result |
|---|---|
| Missing clock, existing shared world | Insert one anchor with elapsed zero and the configured date/rate/version. No world, player or authored content is created. |
| Same version, same rate and origin | Preserve the entire anchor; initialization is idempotent and downtime continues to count. |
| Same version, different rate | Reject and leave stored state unchanged. |
| Strictly higher version, same origin | Derive all elapsed time at the old persisted rate through the transition instant; save that elapsed base plus a new UTC reference/rate/version. Subsequent time uses the new rate, with no calendar jump. |
| Lower version or different origin | Reject and leave stored state unchanged; restore compatible settings rather than resetting data. |

For example, set `GAME_CLOCK_REAL_DAY_DURATION=PT10M` **and** `GAME_CLOCK_SCALE_VERSION=2`, then restart to change an existing version-1 world to a ten-minute day. Time during shutdown is first counted at the old twenty-minute rate. Restarting again with the same settings writes nothing. An older instance reading `current()` still derives from the latest stored anchor; restarting it with lower-version configuration fails clearly. Properties are fixed for the lifetime of an application context: editing an environment/file is not a live refresh operation. Configuration changes never reinterpret the entire historical interval at a new rate.

At startup, the ordered content runner validates and commits definitions first when `APP_WORLD_CONTENT_PATH` is configured. The clock runner then enumerates existing `shared_world` rows and calls `GameClockService.initialize`. Without configured content or existing shared worlds, no clock/map is invented. Explicit programmatic synchronization outside startup must separately initialize a clock through that service; it must never write anchor columns. A read of an uninitialized clock fails rather than creating runtime state. The authorized view layer can later call `current(trustedWorldKey)`; this merge leaves HTTP time delivery deferred.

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

Use `./mvnw` on Linux/macOS. Unit/configuration tests cover 72× scaling, midnight/year rollover, fractional scaling, long elapsed values, inactivity, reconstructed services, persisted precedence, microsecond precision, version changes, rollback and invalid settings. PostgreSQL tests use injected clocks across application contexts for downtime/restart, unchanged row versions during reads/idempotent startup, concurrent initialization, CAS/constraints and safe scale transitions. Missing Docker is a test failure, never an automatic skip. NPC schedules (`E08-04`, `E06`), event execution/catch-up (`E07`), time-dependent access (`E08-07`/`E08-08`), full engine-content import and HTTP clock delivery remain deferred.

## Player identity and sessions

A school account signs in to one persistent player UUID (`E10-05`, `E10-07`, `E11-05`).
On the first sign-in the player chooses a nickname. Guests choose a name and
join the same world with a temporary identity. PostgreSQL reserves nicknames
across school and active guest players using a unique index on the normalized,
lowercase name. The chosen display spelling is preserved. Names must contain
1–64 UTF-16 code units before trimming and contain no control characters.

### Configure school sign-in

Set the three base variables on the backend, or leave all settings empty for guest-only
operation. Root Compose forwards them from the ignored `.env`. Maven and the
JAR read them from the process environment. The Kubernetes deployment can read
them from its optional LDAP Secret.

| Variable | Value |
|---|---|
| `LDAP_SERVER` | Directory server hostname. Use an optional `ldaps://` URL in default mode (port 636) or an optional `ldap://` URL with the server's fully qualified DNS name in Kerberos mode (port 389). |
| `LDAP_DOMAIN` | NetBIOS domain, for example `SCHOOL`. |
| `BASE_DN` | LDAP search base containing the school user accounts, in the same AD domain as the bind. |
| `LDAP_KERBEROS_REALM` | Optional Active Directory Kerberos realm, for example `EXAMPLE.EDU`. Leave empty for LDAPS. |

The backend binds as `DOMAIN\username` over LDAPS using the standard Java TLS
trust store and host verification. If the school uses a private CA, add its
approved certificate chain to a truststore available to the backend JVM, and
set `-Djavax.net.ssl.trustStore` through the deployment configuration.
Use the directory certificate's DNS name or an IP listed on the certificate.

With `LDAP_KERBEROS_REALM` set, the backend obtains a Kerberos ticket for
`username@REALM` from the KDC and binds using GSSAPI. It requires server
authentication and SASL encryption (`auth-conf`) for LDAP. This mode needs
working Kerberos DNS discovery or a JVM Kerberos configuration, access to the
KDC (port 88) and LDAP (port 389 by default), synchronized clocks, and an
`ldap/<server hostname>` service principal in Active Directory. Configure
explicit discovery through the JVM's `krb5.conf` when needed. For a single
realm, you can also set both JVM options
`-Djava.security.krb5.realm=EXAMPLE.EDU` and
`-Djava.security.krb5.kdc=kdc.example.edu`. Both modes look up the same account
GUID, so existing school players keep their saves when switching modes within
the same directory.

The backend reads only the authenticated account's `objectGUID` and stores
its SHA-256 digest. Only the authentication endpoint handles the school
username and password. Expose school sign-in over
HTTPS, and keep credential request bodies and Authorization headers out of
proxy logs. The frontend permits HTTP for loopback development only.

### HTTP contract

| Request | Contract |
|---|---|
| `POST /api/sessions` | JSON `{"playerName":"Explorer"}` creates a guest and returns `201` with `player`, `token`, and `expiresAt`. |
| `POST /api/sessions/school` | JSON `{"username":"student","password":"..."}` returns the same session shape with `200` for a returning school player. For a new account the first request returns `409 PLAYER_NAME_REQUIRED`. Repeat with the credentials and a `playerName` to complete enrollment. A returning account retains its original name and UUID. |
| `GET /api/sessions/current` | Requires `Authorization: Bearer <token>`. Returns `200` with `player` and `expiresAt`. |
| `DELETE /api/sessions/current` | Revokes the bearer token and returns `204`. For guests it also ends the temporary player session and releases the name. |
| `POST /api/game/start` | Enrolls the authenticated player at the spawn tile once. Sign-in itself has no gameplay side effects. |

`player` contains only `id` and `playerName`. Either creation endpoint returns
`409 PLAYER_NAME_TAKEN` on a name conflict. Invalid school credentials return
`401 INVALID_CREDENTIALS`. Missing or unavailable directory configuration, TLS
failures, and Kerberos infrastructure failures return
`503 SCHOOL_LOGIN_UNAVAILABLE`. When the concurrent LDAP bind limit is reached, the endpoint returns
`429 TOO_MANY_LOGIN_ATTEMPTS`. Malformed requests and invalid nicknames return
`400`. Use a single Authorization header for authenticated requests. Missing
or invalid bearer tokens return `401` with `WWW-Authenticate: Bearer`.

Run `./mvnw -B -Dtest=ActiveDirectoryTest,SchoolLdapPropertiesTest,SessionControllerTest test`
for simulated bind and API tests. After deployment, test through HTTPS with a
school account to verify the directory's Kerberos or LDAPS configuration.

Session tokens come from 32 random bytes, and PostgreSQL stores only the
SHA-256 hashes. Expiry is absolute. School tokens default to 30 days
(`APP_SESSIONS_TTL` accepts one second to 365 days). Guest tokens last up to four
hours and use page memory in the frontend. On page close or reload the browser
attempts to revoke the guest token. If closing the tab interrupts the request,
expiry releases the name. The backend periodically removes ended guest positions,
inventories, and quest/event progress. Before removing the backpack it returns
held items to the player's last tile under the world lock. Shared world actions,
such as opening a door, persist independently of a guest's personal progress.

### Migration and verification

V8 revokes the old name-only credentials and releases those names. The same
world-locked cleanup returns items held by the old profiles before deleting
those profiles and their personal saves. Existing shared world state and
Flyway V1–V7 are retained. The next school login starts a fresh profile.

```mermaid
erDiagram
    player_identity ||--o{ player_session : authenticates
    player_identity ||--o| player_state : plays_as
    player_identity {
        uuid id PK
        varchar player_name "unique normalized name among current players"
        text account_kind
        varchar school_account_key UK "SHA-256 of AD objectGUID for school accounts"
        timestamptz guest_expires_at
        timestamptz guest_retired_at
    }
    player_session {
        varchar token_hash PK
        uuid player_id FK
        timestamptz expires_at
    }
```

With Docker running, run `.\mvnw.cmd -B verify` from `Backend/` (`./mvnw -B
verify` on macOS/Linux). The session tests cover mocked school authentication,
PostgreSQL name conflicts and races, and returning school players. The live
gameplay test covers save recovery by fresh school sign-in and guest cleanup.
For a deployment smoke test, open the HTTPS game from a host on the school
network and sign in with an authorized school account. Choose a nickname,
move a tile, sign out, then sign in again and check the location. Join as a
guest, reload the tab, and verify that the next guest starts at the spawn tile.

## World administration

V9 adds an administrator flag to bearer sessions. A fresh successful school
LDAP sign-in grants it to `sneeld22` and `trelud22` (case-insensitive).
The game nickname does not grant privileges. The frontend reads the `admin`
flag from the session response and the backend checks it for each request.

| Request | Effect |
|---|---|
| `POST /api/admin/world/reload` | Read YAML from `APP_WORLD_CONTENT_PATH` and run the same validated import used on startup. Saved progress, sessions and the existing game clock carry forward. Stable key and migration checks apply. |
| `POST /api/admin/world/reset` | With JSON `{"confirmation":"RESET"}`, clear the game's PostgreSQL data, including player profiles, sessions, world definitions and state, and reimport YAML with a new clock in one transaction. This preserves PostgreSQL's schema and Flyway history. |

Send `Authorization: Bearer <token>` from a current admin session. Both calls
return `204` on success, `401` for invalid sessions, `403` for players without
admin access, `422` for rejected YAML or unsafe reloads, and `503` when the content
path is unset. Reset returns `400` for missing confirmation and can return `409`
while the tables are in use. A failed reset rolls the transaction back. A
successful reset invalidates all existing sessions, including the caller's.
The YAML source must be visible to the running backend. A deployment that
bakes content into the image needs the updated image to make changed files available.

From `Backend/`, run `./mvnw -B "-Dtest=AdminWorldIntegrationTest" test` with
Docker running (use `.\mvnw.cmd` on Windows). The test exercises bearer
authorization, progress retention, reset, and rollback on a disposable
PostgreSQL database (`E11-01`, `E11-04`, `E12-05`, `NFR-05`).

## Real-time delivery

This slice provides infrastructure for `E10-01`–`E10-04`, `E10-07`, `E13-07`/`E13-08` and server authority (`NFR-05`). The API/session integration owner agreed the envelope and resolver, the persistence owner approved the after-commit contract, and the deployment owner agreed the SSE proxy requirements. SSE uses Spring MVC `SseEmitter`, needs no broker, and fits one-way invalidation alongside existing HTTP commands. No WebSocket endpoint or second command channel is added. No production migration is required or modified.

`GET /api/realtime` requires the same single `Authorization: Bearer <token>` header as commands. It subscribes only to the server-resolved player; it accepts no query parameters, body, player/world IDs or topics. Missing/invalid/expired/revoked/duplicate credentials return `401` JSON with a Bearer challenge, selectors/bodies return `400`, other methods return `405`, and exhausted connection capacity returns `429` JSON with `Retry-After: 5`. Cookies, names and URL tokens never authenticate. API responses are `no-store`; cross-origin access is disabled. Use HTTPS and redact bearer headers at every proxy. Session storage is rechecked before each outgoing frame or heartbeat; expiry, revocation or a storage error closes the stream. An already authorized in-flight frame may finish during a concurrent revocation.

Example after creating a session (PowerShell: use `curl.exe` and `$env:SESSION_TOKEN`):

```bash
curl -N -H "Authorization: Bearer $SESSION_TOKEN" -H 'Accept: text/event-stream' \
  http://localhost:8080/api/realtime
```

The first frame on **every** connection is `resync-required`, including reconnects with `Last-Event-ID`. Example wire format (UUIDs/timestamp vary):

```text
id: 36ce059c-d2d7-4490-915c-46a036da9420:1
event: resync-required
data: {"protocolVersion":1,"streamId":"36ce059c-d2d7-4490-915c-46a036da9420","sequence":1,"type":"resync-required","notificationId":"51e92138-dc6d-43d6-929a-82fe19222fd5","emittedAt":"2026-11-25T12:00:00Z"}

```

Committed publications use `event: state-changed` and the same envelope with `type: "state-changed"`. The six fields above are the entire payload: no world contents, hidden state, player IDs, session IDs or secrets. `protocolVersion` versions the wire contract. `streamId` changes on reconnect; `sequence` starts at 1 and increases for each event on that connection. Heartbeats are comments (`:keepalive`), not events, and do not increment it. `notificationId` correlates one invalidation across its recipients, not a durable event record. Ordering means **delivery order on one connection**, not database revision or cross-player/commit order. Concurrent callbacks can arrive in a different order, so never apply these as state deltas.

Clients must obtain their current **authorized** view after initial `resync-required`, reconnect, sequence gaps, and each `state-changed`. Open the stream before fetching; serialize/coalesce view requests and repeat a fetch if another invalidation arrives while it is in flight, so stale responses cannot replace newer state. `Last-Event-ID` is ignored: there is no retained history/replay. On EOF/network failure, reconnect with the same retained session token using bounded backoff/jitter; honor `Retry-After`, and stop on `401` until the session is resolved. Connections expire after 60 seconds by default to force periodic resynchronization without extending session lifetime. This also bounds recovery from a lost best-effort notification. Use the existing bearer-authenticated `GET /api/game/view` with `Accept: application/json` for this refresh. Its current production projection is location-only; `409 PLAYER_NOT_READY` means the verified identity has no runtime-world association and GET will not spawn it. Complete inventory/directions/time recovery still needs runtime/clock-to-view integration. `GET /api/sessions/current` only restores identity and is not a game-state view.

Use browser `fetch` streaming rather than native `EventSource`, which cannot attach this bearer header. A future client can open the stream as follows; it must implement the SSE parser, cancellation, reconnection and view refresh separately. A response chunk is not necessarily a complete SSE event.

```javascript
const controller = new AbortController();
const response = await fetch('/api/realtime', {
  headers: { Accept: 'text/event-stream', Authorization: `Bearer ${sessionToken}` },
  cache: 'no-store', signal: controller.signal,
});
if (!response.ok) throw new Error(`Stream rejected: ${response.status}`);
const reader = response.body.pipeThrough(new TextDecoderStream()).getReader();
// Consume and parse SSE blocks; controller.abort() disconnects.
```

The backend retains an opaque digest-only `PlayerSessionHandle` and reuses the session service for authorization. `RealtimeHub` manages bounded, instance-local connections. Four bounded writer threads perform socket writes and session-store reads; transaction callbacks only submit work. A separate two-thread executor completes sockets so slow closes cannot block heartbeat maintenance. Pending closes retain a global capacity slot until completion; its bounded queue covers the maximum 512 connections. Rejected completion tasks retain that reservation and rely on the servlet timeout, failing closed. Slow clients, full pending queues, rejected writer tasks, I/O failures and maximum connection age close streams or drop an unqueued invalidation, requiring resync. Do not supply inline/caller-runs executors when constructing the hub.

| Spring property (normal environment binding supported) | Default | Allowed |
|---|---|---|
| `app.realtime.heartbeat-interval` | `15s` | `1s`–`60s` |
| `app.realtime.max-connection-age` | `60s` | Greater than heartbeat, at most `10m` |
| `app.realtime.max-connections` | `128` | `1`–`512` |
| `app.realtime.max-connections-per-player` | `3` | `1`–`16`, at most global limit |
| `app.realtime.pending-messages` | `32` | `1`–`256` per stream, including pending heartbeats |

For example, `APP_REALTIME_MAXCONNECTIONS=64` overrides the global limit. Invalid settings fail startup. The writer task queue is fixed at 128. These are safety bounds, not verified latency/capacity promises. Configure properties in the backend environment or standard Spring configuration; Compose does not explicitly forward custom real-time settings yet.

The trusted application publication contract is `AfterCommitNotificationPublisher.publishAfterCommit(Set<UUID> affectedPlayerIds)`. Call it **inside** the same successful writable Spring transaction that saves the state, after determining the authorized audience server-side. The immutable audience is a set of verified session-player UUIDs, not HTTP input or all connected clients. A future producer typically registers it inside `WorldTransactions.inWorld(...)` after accepted writes. No producer, audience rule or public publishing endpoint ships in this slice; test fixtures exercise it without fake gameplay.

Publication requires an actual transaction with active synchronization and rejects read-only transactions. `TransactionSynchronization.afterCommit` queues only after the outer transaction commits; rollback, rollback-only and database commit failure queue nothing. Joined transactions wait for the final commit. Any Spring-managed savepoint rollback conservatively cancels already registered notices, including notices for valid outer writes; the periodic reconnect/resync repairs these omissions. Register a new invalidation after recovering from a savepoint when appropriate. Transport failure cannot undo a committed change and is logged without secrets. Workers do no network I/O or authorization queries on the commit callback thread. See Spring's [SSE emitter](https://docs.spring.io/spring-framework/docs/6.2.11/javadoc-api/org/springframework/web/servlet/mvc/method/annotation/SseEmitter.html) and [transaction synchronization](https://docs.spring.io/spring-framework/docs/6.2.11/javadoc-api/org/springframework/transaction/support/TransactionSynchronization.html) contracts.

Delivery is **best effort on one backend process**. There is no durable outbox, replay log, cross-instance fan-out or atomic database-to-network guarantee. A crash after commit can lose a notice; restart discards connections/queues but preserves existing PostgreSQL sessions/state, and reconnect starts with resync. Deploy one backend instance until shared delivery is designed; database world locking alone does not make notifications cross-instance. Production gameplay producers, visible view loading and frontend event history are now wired. Durable delivery and cross-instance fan-out remain deferred. The current authorized location view can already be used after reconnect. Thus `E10`/`E13` are partial, and no gameplay event or schedule is implemented.

Proxy contract: `Frontend/nginx/default.conf.template` has an exact `/api/realtime` location using HTTP/1.1, explicit Authorization forwarding, empty Connection header, response buffering/cache/gzip disabled, `X-Accel-Buffering: no`, and `proxy_read_timeout 75s`. It preserves the original URI so the backend can reject selectors. No WebSocket upgrade is needed. The Vite `/api` proxy needs no change. Outer ingress/CDN proxies must also disable buffering/caching/compression for this path and keep idle timeouts greater than the configured heartbeat (at most 60 seconds). Nginx documents [buffering and its response header control](https://nginx.org/en/docs/http/ngx_http_proxy_module.html#proxy_buffering). TLS remains the deployment owner's responsibility; redact Authorization and never put tokens in URLs. Root Compose now serves the separately published frontend nginx image on port 8367; its Docker/nginx.conf has equivalent streaming settings. Component Compose exposes the backend on port 8080; no frontend service or broker is added.

Verification from `Backend/` (PowerShell: replace `./mvnw` with `.\mvnw.cmd`):

```bash
./mvnw -B -Dtest=PlayerSessionHandleTest,RealtimeHubTest,RealtimeConfigurationTest,AfterCommitNotificationPublisherTest,RealtimeHttpTest,HelpControllerTest test
# Real PostgreSQL commit/rollback/savepoint verification; Docker required:
./mvnw -B -Dtest=RealtimePublicationIntegrationTest test
./mvnw -B verify
```

`RealtimeHttpTest` uses a real embedded HTTP server, test-only session store/notifications and mocked authorized view source to check unauthorized requests/subscriptions, selectors/bodies, duplicate credentials, CORS, capacity, metadata, isolation, delivery, revocation, reconnect and refreshing only the same identity's current location view. That fixture verifies wire/identity integration, not PostgreSQL restoration. `RealtimeHubTest` uses injected time/controlled workers for expiry, ordering, multiple connections, queue overflow, rejection, I/O cleanup and a new server instance. `AfterCommitNotificationPublisherTest` exercises real Spring callbacks with a test transaction manager, including failed commit and savepoint cancellation. `RealtimePublicationIntegrationTest` uses production migrations and PostgreSQL transactions plus a test-only table/sink to verify committed rows are visible from another connection before publication, deferred commit failure, outer rollback, programmatic savepoints and nested rollback. It is never silently skipped when Docker is missing.

From `Frontend/`, `NGINX_BINARY=/path/to/nginx npm run test:proxy` verifies the rendered nginx template with a disposable upstream: prompt delivery before upstream completion, heartbeat comments, bearer/URI forwarding, 401 preservation, compression/cache headers, generic API routing and upstream cancellation. It also runs `nginx -t`. See [Windows commands and proxy status](../Frontend/README.md#real-time-proxy). This checks the proxy separately from the actual backend HTTP tests; it is not a full PostgreSQL/browser deployment test.

Merged delivery verification on 2026-11-25: the explicit non-Docker Maven `verify` passed all 327 tests and built `target/app.jar`. Full `verify` reported 345 cases: 327 passed, zero assertion failures, 18 Docker setup errors, none skipped. No usable Docker engine is available here, so PostgreSQL publication/restart cases remain unverified. Execution used the available JDK 25 targeting Java 21 and IntelliJ's bundled Maven because the Windows wrapper bootstrap fails in this environment. The real nginx test (portable nginx 1.30.8, Node 22.23.5), frontend lint and frontend build passed. The runtime JAR contains no test classes/migration fixtures. No full container/browser multiplayer test or capacity benchmark was run.

## API-Hilfe

```http
GET /api/help
Accept: application/json
```

Die Antwort (`200 OK`) enthält den aktuellen englischen Hilfetext als JSON-Feld
`message`. Er enthält die Endpunkte für Gast- und Schulanmeldung, den
Bearer-Header und Beispiele für Spielbefehle.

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

Die vollständige Runtime-/Content-Persistenz ist noch nicht angeschlossen. Im aktuellen Produktionsaufbau erhält deshalb jede gültige, authentifizierte Anfrage **`501 Not Implemented`**, keine Erfolgsbestätigung oder Warteschlangenzusage:

```json
{
  "message": "Commands cannot be executed yet. The game engine is not connected."
}
```

`text` muss ein JSON-String mit mindestens einem Nicht-Leerzeichen sein und darf höchstens 1000 UTF-16-Codeeinheiten lang sein (`String.length()` in Java). Leerzeichen werden nicht entfernt; das Limit gilt für den Originaltext. Fehlende, leere, überlange oder anders typisierte Werte sowie ungültiges JSON erhalten **`400 Bad Request`** mit einer festen englischen Meldung, ohne Eingabedaten oder technische Fehlerdetails zurückzugeben. Zahlen und Wahrheitswerte werden nicht in Text umgewandelt. Andere Content-Types wie `text/plain` erhalten `415 Unsupported Media Type`.

Die Befehls- und Session-Meldungen liegen in `src/main/resources/messages.properties`; API und Parser verwenden gemeinsam `command/CommandText.MAX_LENGTH` (1000 UTF-16-Codeeinheiten des Originaltexts). Der Dienst führt die unten beschriebene Orchestrierung nur mit einem vollständigen `GameRuntime`-Adapter aus. Ohne diesen Adapter bleibt es bei HTTP 501. Die Spieleridentität kommt ausschließlich aus der serverseitig geprüften Session; Client-Text ist keine autorisierte Aktion.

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

## Application boundary and read-only view

This change implements orchestration and response mapping for `E01-01`, `E02-05`, `E10-03`, `E12-04`, `NFR-05`/`NFR-06` and the milestone view API. It introduces no game rules or schema migration. Published V1-V3 remain unchanged. `E02-05` is verified with a real-engine/PostgreSQL test adapter; it is **not enabled in production** because complete state/content loading and saving remain missing.

`POST /api/commands` keeps its existing path. It now returns an additive envelope: `status`, optional `code`, `message`, optional `view`. Invalid JSON/text returns 400 with `status: "error", code: "INVALID_REQUEST"`. Existing 401 session errors retain their established `{ "message": "..." }` shape. Without a production runtime, a valid authenticated request returns:

```json
{"status":"error","code":"UNAVAILABLE","message":"Commands cannot be executed yet. The game engine is not connected."}
```

`GET /api/game/view` requires the same `Authorization: Bearer <token>` header. A saved `player_state` associated with that exact session UUID receives only its current room name and tile description:

```json
{"location":{"name":"Main Hall","description":"You are standing inside the school."}}
```

This example represents already persisted authored data, not a startup seed. Fresh sessions currently have no runtime-player association: GET returns **409 `PLAYER_NOT_READY`**, without creating a world, spawning a player, resetting state or revealing another player's location. Session creation also remains free of gameplay side effects. Body/query fields such as `playerId`, `worldKey`, or `tileKey` never select the acting player. All API responses retain `Cache-Control: no-store`.

Without a configured runtime the fallback view omits directions; both projections now include the persisted clock. The configured production runtime additionally projects visible entities. It does not infer adjacency from coordinates, return a map, or invent time. When a complete runtime is registered, the same endpoint and successful command responses additionally include four lower-case direction descriptions projected from `GameEngine.view`; absent passages use an English resource message. Tile keys, coordinates, walkability/blocking flags, raw engine snapshots, inventories, dialogue progress, occupancy, credentials and remote world content are never serialized by this view DTO. Engine-returned message arguments remain player-visible output under the engine's visibility policy.

Integration contracts for the content/persistence developers:

1. Register exactly one `application/game/GameRuntime` bean only when it can provide real, validated content and fully restore/save engine state. PersistentGameRuntime is registered when app.world-content.path is configured, with V5 state persistence; no fake fallback is registered.
2. `engineFor(worldKey)` supplies the existing `engine.GameEngine` bound to that world's content. `load(persistence.PlayerState)` restores the full `engine.GameState` for that player/world, including inventory, dialogue, items, NPCs and authoritative derived occupancy. It must support read-only transactions and must not silently use `startingAt`, `initial`, or empty maps to replace missing saved state.
3. `save(previousPlayer, before, after)` persists **every changed field**, joins the current transaction, and uses the loaded player's optimistic version. Unsupported state must fail rather than be partially saved. Derived occupancy is not stored as a separate snapshot. Needed remaining schema extensions (runtime items/inventory/dialogue/NPC state) must be submitted to the migration owner as new migrations; V1-V4 are reserved.
4. `GameCommandService` validates the original text, checks runtime availability, parses to the existing `GameCommand`, then routes by the persisted player's world. Inside `WorldTransactions.inWorld` it reloads the player, loads the complete state, invokes `GameEngine.execute`, and saves only changed `Accepted` results. `Rejected` and read-only `Accepted` results save nothing. No rules are duplicated. Rendering and view projection happen inside that transaction so their failures also roll back writes. The outer service translates failures only after the transaction boundary returns or rolls back. It does not automatically retry state-changing commands.
5. `GameViewService` uses a read-only `REPEATABLE_READ` transaction. Its explicit DTO projection exposes location text or the engine's permitted view, never the internal snapshots. The loaded/viewed tile must match the acting player's current tile. A missing/invalid engine view fails rather than leaking a different tile. Future push publication must occur after commit; future AI calls must remain outside the world lock.

When integrated, an accepted command returns `200 {"status":"ok","message":"...","view":{...}}`; an engine rejection returns `200 {"status":"rejected","code":"MOVE_BLOCKED","message":"..."}` without a view or writes. Unknown input uses the existing `UNKNOWN_COMMAND` engine message; Unrecognized deterministic input now uses the configured Carla fallback before validated engine execution. Other failures return `status: "error"` with resource-based English messages:

| HTTP | Code | Meaning |
|---|---|---|
| 400 | `INVALID_REQUEST` | Invalid text/body; no application execution. |
| 409 | `PLAYER_NOT_READY` | Authenticated identity has no runtime player yet. |
| 409 | `CONFLICT` | Optimistic/locking failure; retrieve the current view before retrying. |
| 501 | `UNAVAILABLE` | No complete production runtime adapter. |
| 503 | `WORLD_UNAVAILABLE` | Missing/inconsistent world data or persistence failure; no success confirmed. |
| 500 | `INTERNAL_ERROR` | Unexpected processing failure; no exception text or stack trace in response. |

Example calls after session creation:

```javascript
const headers = { Authorization: `Bearer ${sessionToken}` };
const viewResponse = await fetch('/api/game/view', { headers });
const commandResponse = await fetch('/api/commands', {
  method: 'POST', headers: { ...headers, 'Content-Type': 'application/json' },
  body: JSON.stringify({ text: 'go east' }),
});
// Check response.status before treating a result as success.
```

Run `.\mvnw.cmd -B verify` from `Backend/` with Docker running (`./mvnw` on Linux/macOS). `GameViewControllerTest` covers DTO/status mapping and authentication. `GameBoundaryIntegrationTest` uses real bearer sessions, production migrations, PostgreSQL, and the existing `DefaultGameEngine` through a **test-only** adapter for an intentionally item/NPC-free fixture. It checks actual position saving, identity isolation, hidden-state filtering, read-only/rejected actions, 1000/1001 limits, missing runtime/association, conflict mapping and rollback after a real database write. The test adapter is not packaged or enabled at runtime. Full engine content import, snapshot persistence, clock-to-view delivery and end-to-end gameplay remain dependencies.

## Debug location

`GET /api/debug/location` returns the authenticated player's own saved tile for the
frontend's runtime diagnostics panel. It uses the same `Authorization: Bearer <token>`
header as `/api/game/view`, ignores client-supplied player IDs, reads only and never
spawns a player:

```json
{"worldKey":"school","roomKey":"og14","roomName":"OG14","tileKey":"og14-30-1","x":30,"y":1,"z":1}
```

`x/y/z` are the authored tile coordinates from `rooms.yaml` (`z` is the floor: `0`
ground floor, `1` upper floor, `-1` bunker). `roomName` is omitted if the room has no
definition. Errors use the game status codes above: `401` without a valid session,
`409 PLAYER_NOT_READY` for an identity without saved player state and
`503 WORLD_UNAVAILABLE` if the saved tile is missing from the definitions. Responses
are `no-store`. It exposes only the caller's own position, which the view already
reveals as room text. Verify with `DebugLocationControllerTest` and
`DebugLocationServiceTest`.

## Command-Parser (erster Game-Logic-Schritt)

The parser now also recognizes examine, take/drop, use/combine, talk, inventory and help commands. Its existing 200-character parser limit is unchanged; the HTTP submission limit remains 1000 characters. No parser/engine execution is wired into the command endpoint yet. See the pure engine below for the added rule coverage.

`command/CommandParser` übersetzt Eingaben bis 1000 UTF-16-Codeeinheiten in typisierte Befehle: `look` wird zu `GameCommand.Look`, erkannte Richtungen zu `GameCommand.Move`. API und Parser verwenden denselben Grenzwert aus `CommandText`; Text wird nicht gekürzt. Unterstützt werden englische Grundformen wie `go east`, `northward`, `up` und `to the left` sowie die unten dokumentierten Engine-Befehle. Ein Bewegungsverb (`go`, `move`, `walk`, `run`, `head`) und optional `to`/`to the` dürfen vor jedem Richtungswort stehen, auch vor Kurzformen: `go e`, `move n`, `walk to the north` und `go left` verhalten sich wie `e`, `n` und `west`. `open <object>` sowie `give <item> to <npc>` (auch `hand over …`) werden zu `GameCommand.Open` bzw. `GameCommand.Give`; die Spielregeln dazu liegen in der Engine. Unbekannte, leere oder zu lange Eingaben liefern `Optional.empty()` und ändern keinen Spielzustand. Der Parser wird von der Anwendungsgrenze verwendet, sobald ein vollständiger Runtime-Adapter verfügbar ist; er führt selbst keine Bewegung aus.

Versteht der Parser einen Text nicht und ist keine KI eingerichtet (oder fragt die KI nicht zurück), sucht `command/CommandSuggester` einen Hinweis, ohne etwas auszuführen: Tippfehler im Verb oder in der Richtung ergeben `I do not understand that. Did you mean "take chalk"?` (für `tkae chalk`, `go nrth`, `opne door`), ein bekanntes Verb in falscher Form ergibt die Verwendung (`give chalk` → `Try: give <item> to <person>`). Ohne passenden Hinweis (`I fly to the moon`) kommt ein freundlicher Standardtext mit Beispielen. Der Code bleibt `UNKNOWN_COMMAND`; alle Texte stehen in `messages.properties` (`command.unknown.*`, `command.usage.*`). Tests: `CommandParserTest`, `CommandParserGameplayTest`, `CommandSuggesterTest`, `GameBoundaryIntegrationTest`.

Der Baustein adressiert den Parser-Anteil von `E01-02`, Richtungsformen aus `E01-03`, die Richtungsmenge aus `E02-03` sowie die Eingabelängenbegrenzung aus `NFR-06`. KI-Interpretation (`E01`) und Spielzustand bleiben offen.

## Pure game engine

`engine/DefaultGameEngine` implements pure rules for tile look/movement, locked exits, item examination/pickup/drop, inventory weight/stack limits, recipes, and NPC dialogue progress (`E02`–`E06`, partial). `worlddefinition/GameContent` validates explicitly supplied static definitions; it is not a YAML loader. `EngineRequest` receives a typed `GameCommand` and immutable state snapshots; `EngineResult` returns a replacement snapshot or a rejection. English message keys resolve through `messages.properties`, alongside session/command messages.

`engine/PlayerState` is the engine inventory/dialogue snapshot, separate from the JDBC position/version snapshot. PersistentGameRuntime restores/saves the supported state under the world transaction lock when content is configured. Carla interprets unknown text outside that lock, then the backend revalidates the candidate against current state. Views include authoritative clock and visible entities; committed changes notify clients. See the current live integration and Carla contracts above/below.

Run `./mvnw -B '-Dtest=CommandParserGameplayTest,DefaultGameEngineTest,EngineMessagesTest,ItemCommandsTest,RecipeAndTalkTest,GameContentTest' test` (PowerShell: `.\mvnw.cmd`) for the new engine checks. The full existing verification commands below also include them. They cover rule results and unchanged input snapshots, not persistent multiplayer gameplay or crash recovery.

## Tile-Bewegungsregeln

`domain/MovementRules` prüft eine einzelne Bewegung anhand einer unveränderlichen `WorldMap`: Die Verbindung in der angeforderten Himmelsrichtung muss existieren, das Ziel-Tile muss definiert und begehbar sein, darf nicht blockiert sein und darf nicht in der Menge belegter Tiles liegen. Das Ergebnis enthält entweder das Ziel-Tile samt Beschreibung oder einen eindeutigen Ablehnungsgrund. Bei Ablehnung gibt es kein Ziel-Tile; die aufrufende Anwendung muss dadurch die bisherige Spielerposition beibehalten.

Die Regeln lesen Verbindungen aus einer Weltdefinition (wie `Story/content-yaml/rooms.yaml`), laden das YAML aber noch nicht selbst. Sie verändern oder speichern keinen Spielerzustand und sind noch nicht mit `/api/commands` verdrahtet. Damit ist der reine Validierungsteil von `E02-01`–`E02-04` implementiert; Speichern und Ausgabe nach erfolgreichem Zug (`E02-05`), Spawn (`E02-06`), Import und persistente Kollisionsermittlung bleiben offen. Die Ergebnisse sind als Statuscodes modelliert; playerfreundliche Meldungen müssen in der Anwendungsschicht ergänzt werden.

## Tile-Ansicht (`look`)

`domain/TileLookRules` erstellt aus einer `WorldMap` eine schreibgeschützte Ansicht des aktuellen Tiles und seiner vier Himmelsrichtungen. Jede Richtung enthält das direkt verbundene Tile samt Beschreibung oder ist leer, wenn keine Verbindung definiert ist. Ein unbekannter aktueller Tile-Key liefert `Optional.empty()`.

Das ist eine Grundlage für `look` und deckt die Tile-/Richtungsinformation aus `E04-04` sowie teilweise `E13-05` ab. Die Anwendungsgrenze projiziert diese Engine-Ansicht, sobald ein vollständiger Runtime-Adapter verfügbar ist. Bis dahin zeigt der GET-Endpunkt nur die gespeicherte Position mit Raumname und Tile-Text. Erweiterte Spieleransichten bleiben offen.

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
./mvnw -B '-Dtest=!TextadventureApplicationTests,!JdbcPlayerSessionStoreTest,!PersistenceIntegrationTest,!GameBoundaryIntegrationTest,!WorldDefinitionSyncIntegrationTest,!WorldContentStartupIntegrationTest,!JdbcGameClockStoreTest,!RealtimePublicationIntegrationTest' test
# PostgreSQL startup + session persistence/restart tests (Docker required):
./mvnw -B -Dtest=TextadventureApplicationTests,JdbcPlayerSessionStoreTest,PersistenceIntegrationTest,JdbcGameClockStoreTest,GameBoundaryIntegrationTest,WorldDefinitionSyncIntegrationTest,WorldContentStartupIntegrationTest,RealtimePublicationIntegrationTest test
```

`PlayerSessionServiceTest` and `SessionControllerTest` cover creation, name types/lengths, canonical token validation, missing/invalid/duplicate credentials, exact expiry with injected clock, reconnect, revocation, same-name player isolation, client ID spoofing, no-store/secret redaction, no cookie/query/body authentication and denied cross-origin preflight. `PlayerSessionConfigurationTest` checks lifetime binding, startup rejection of invalid configuration and clock replacement; `MigrationResourcesTest` rejects duplicate production Flyway versions. `CommandControllerTest` keeps the unchanged-text/validation contract with a resolved identity; API help also advertises the session workflow. `JdbcPlayerSessionStoreTest` uses production V1-V4 and real PostgreSQL for atomic rollback, constraints, isolation, SHA-256-only storage, reconnect after complete context restart, persisted revocation and restart at expiry. `PersistenceIntegrationTest` covers world/player persistence; `TextadventureApplicationTests` covers V1-to-V4 and published-clock-V3-to-V4 upgrade preservation. These verify identity recovery and internal state persistence, not integrated gameplay position/inventory recovery (`E11-05` remains partial). Full verification must not silently skip PostgreSQL tests.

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
│   ├── GameViewController.java       Authentifizierte schreibgeschützte Positionsansicht
│   ├── SessionController.java       Spieleridentität anlegen, fortsetzen, widerrufen
│   ├── session/                     CurrentPlayerResolver, Fehler- und Cache-Schutz
│   └── dto/                        HTTP-Anfrage- und Antwortformate
│       ├── HelpResponse.java
│       ├── CommandRequest.java
│       └── CommandResponse.java
├── application/
│   ├── HelpService.java            Laden und Bereitstellen der Hilfe
│   ├── GameCommandService.java     Parser-/Engine-Orchestrierung über GameRuntime
│   ├── GameViewService.java        Schreibgeschützte Ansichtsabfrage
│   ├── game/                       Runtime-Vertrag, Ergebnis-/Ansichtsprojektion
│   ├── WorldTransactions.java      Transaktionsgrenze mit Welt-Zeilensperre
│   └── session/                    Session-Dienst und Persistence-Port
├── config/                         Session-Laufzeit und injizierbare UTC-Clock
├── persistence/                    JDBC-Repositories, Session-Adapter und Persistenz-Snapshots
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
├── db/migration/                   V1: Welt-/Spielerzustand; V2: Identitäten/Sessions
└── help/en.txt                     Englischer Hilfetext
src/test/java/...                   Tests
src/test/resources/db/test-migration/  Ausschließlich Testmigrationen
```

The application/API boundary, read-only location view and authenticated SSE infrastructure are implemented. Map definitions import through the configured external path; the persistent game clock is implemented and initializes after map synchronization. Configured PersistentGameRuntime now executes commands, restores inventory/dialogue/shared world snapshots, persists basic quests, includes clock/visible entities in views and publishes committed invalidations consumed by the frontend. Timed/quest events and schedules remain deferred. Carla fallback is now wired through the validated execution boundary as documented below.

## Konventionen

- Alle Endpunkte liegen unter `/api/...`.
- `server.shutdown=graceful` ist aktiv: Laufende Anfragen werden beim Herunterfahren noch fertig bearbeitet.
  Das ist die Voraussetzung für Updates ohne Ausfall (z. B. später in Kubernetes).

Game views now include authoritative game day, ISO date and HH:mm from the persisted clock (E08-01, E08-03). Verify with GameViewClockTest and the backend Maven test suite. No client time extrapolation is needed.

Production runtime integration (E02-05, E05, E06-08, E11-01/E11-04, E12-05):
with APP_WORLD_CONTENT_PATH configured, startup validates optional items, objects,
NPCs, dialogs, recipes and quests alongside world/rooms, then atomically imports
all definitions. V5 adds separate definition, world snapshot, player snapshot and
quest progress tables; V1-V4 are unchanged. Runtime content seeds each item/NPC key
once, including items without an initial tile, and never resets inventories or
respawns collected items. Unsafe key removal and quest objective changes fail.
The persisted engine adapter restores position, inventory, dialogue, shared items,
NPC locations and derived player occupancy under existing world transactions.
Verify GameplayYamlLoaderTest and the PostgreSQL runtime integration suite.
Live enrollment and commands (E02-06, E08-06, E09-03/E09-05/E09-06, E10-02):
POST /api/game/start with a bearer session initializes a player/backpack once and
preserves existing progress on repeated calls. GET remains read-only. With content
configured, time/show quests and the existing engine commands execute against
persisted state. Talking to assignedByNpcKey starts a quest; ordered HAVE_ITEM,
INTERACT_WITH_NPC and ENTER_ROOM objectives advance from accepted server state.
Completed progress is persisted per player. HAND_OVER_ITEM, rewards, quest-triggered
events and schedules remain unsupported; nonempty rewards fail validation. The
example quest has no currency reward, consistent with E18-02. Its return path is
explicitly authored. Changed state/quest progress queues metadata invalidations
for all enrolled players in that world only after successful commit; rejected and
unchanged commands publish nothing. Verify QuestProgressRulesTest,
GameStartControllerTest and LiveGameplayIntegrationTest (Docker required).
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
and never runs in CI; see [AI-EVAL.md](AI-EVAL.md).
The visible context request is also capped at 16,384 UTF-16 code units before calling Carla. The simulated-provider integration test checks changes to both player versions and shared visible state while interpretation is in flight.
