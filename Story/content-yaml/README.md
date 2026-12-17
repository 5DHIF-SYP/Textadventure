# YAML Game Content

Current startup scope: the world/rooms importer described below is now combined
transactionally with optional v1 items, objects, NPCs, dialogs, recipes and quests.
See [live backend contract](../../Backend/README.md#live-gameplay-integration).
These files are no longer all proposals. actions.yaml now provides validated production AI instructions/schema. events.yaml and schedules.yaml remain unexecuted proposals; scheduleKey is metadata only.
Quests require assignedByNpcKey and nonempty ordered objectives using HAVE_ITEM,
INTERACT_WITH_NPC or ENTER_ROOM, with stable objective keys, descriptions,
targetKey and positive requiredAmount (talk/room require 1). rewards must be [].
Changing assignment/objectives after import requires an explicit progress migration.
The sample credit reward was removed because E18-02 excludes currency.
The release Docker image now copies all YAML files; loaders read only the
explicitly supported documents. Player enrollment is POST /api/game/start, never GET.

These YAML files are the agreed source format for static game content and rules. They are input data for the backend importer, not LLM output. Stable keys link content across files; the importer should update content by key rather than create duplicates.

## World and rooms import scope

The backend's `WorldYamlLoader` supports world **schemaVersion: 2** (plus explicit legacy v1 support) and room **schemaVersion: 1** only (`E12-05`, partial). `WorldDefinitionSync` synchronizes that validated slice transactionally at startup when `APP_WORLD_CONTENT_PATH` is configured. Separate gameplay and AI loaders now read their explicitly supported files; actions.yaml is used when AI is configured.

- World requires `worldKey`, `name`, string `description`, and `startTileKey`. Optional `notes` is a list of strings. Optional `gameTime` requires a quoted ISO local `startDateTime` and a positive finite numeric `realSecondsPerGameDay` and positive integer `scaleVersion` in world v2. V2 rejects `realSecondsPerGameMinute` and mixed fields. Legacy world v1 accepts only the minute field and converts it exactly to day seconds (1440 times the value), with metadata scale version 1. Origins must have microsecond precision. This remains metadata, not effective runtime clock configuration.
- Each room requires `key`, `name`, string `description`, nonempty `tiles`, and a `connections` list (possibly empty). Each tile requires `key`, 32-bit integer `x/y/z`, and string `description`; `walkable` defaults to `true` and must be a YAML boolean if supplied. Coordinates are world-relative and unique across rooms. `TODO` text is accepted.
- Room/tile keys must be unique within the world. Keys/names cannot be blank, padded or contain control characters. Unknown fields and duplicate YAML mapping fields fail. Runtime fields such as player positions or dynamic `blocked` status are not accepted.
- A connection requires `fromTileKey`, uppercase `NORTH/EAST/SOUTH/WEST`, and `toTileKey`. Its source must belong to the declaring room; the target may belong to another room. Self-loops, missing tiles and duplicate source/direction exits fail. Connections explicitly define adjacency: the importer does not infer geometry or create reverse exits.
- `doorKey` must be omitted or null; non-null values fail until the door/key model is agreed. Reserved room `objectKeys`, `npcKeys`, `eventKeys` must be omitted or empty; nonempty lists fail rather than imply unsupported reference validation.
- The spawn must exist and be walkable. Each document must be UTF-8, at most 1 MiB, and contain exactly one YAML mapping. Invalid input identifies the file and field/key; no partial import occurs.

The current spawn is Main Hall, `main-hall-25-21`, marked with `@` at x=25, y=21 in
[`../map/Map.md`](../map/Map.md). The EG/OG stair landings (EG x=30, y=20 and
OG x=31, y=2) are marked with `==` as a portal on both floors. Main Hall OG
(`og-main-hall-32-2`) lies directly east of the upper landing and is marked with
the OG `@`; the map opens there on the upper floor. The ASCII file currently documents the shared
grid conventions and drives the displayed map; runtime world geometry is still
imported from this `rooms.yaml` file. Existing enrolled players keep their saved
positions when the spawn definition changes.

The authored world now matches the implemented 20-minute-day defaults exactly: `realSecondsPerGameDay: 1200`, `scaleVersion: 1`, and `startDateTime: "2000-09-01T08:00:00"`. Other YAML files retain schema 1. Imported hints are stored in definition metadata; runtime origin/rate/version come from backend configuration and persisted anchors. The content runner commits the world before the clock runner initializes it. Editing YAML alone never changes or resets a runtime clock; higher configured versions rebase through `GameClockService`, preserving elapsed time. See [the clock contract](../../Backend/README.md#persistent-game-clock).

Synchronization preserves runtime state and rejects removed/renamed world or room identities; removal of previously imported time metadata also fails. Restore the stable keys or request an explicitly reviewed migration, even for currently unreferenced definitions. Tiles and exits follow `Story/map/Map.md`: a dropped tile moves its players, ground items and NPCs to the nearest tile of the same room, and dropped exits are deleted, so map edits need no database reset. Text, valid coordinates (including swaps), walkability, associations, spawn and exit targets can change atomically. Initial shared-world creation occurs only when absent. Player creation is a separate trusted backend operation that preserves existing player progress; there is no automatic session/GET spawn or anonymous demo player.

For local Maven/IDE/JAR startup, set `APP_WORLD_CONTENT_PATH` to this directory (absolute path recommended). No configured path means import is disabled; a configured missing/invalid source fails startup. Component and root Compose mount this directory read-only; the combined release Dockerfile copies only these two files into `/app/content` and sets its default path. No duplicate content source is added under Backend. Restart the backend to import authored updates; there is no live file watcher. See [loading arrangements and sync contracts](../../Backend/README.md#external-content-and-startup).

Verification: from `Backend/`, run `.\mvnw.cmd -B verify` (`./mvnw` on Linux/macOS), with Docker running. Target `WorldYamlLoaderTest` for pure validation; `WorldDefinitionSyncIntegrationTest` and `WorldContentStartupIntegrationTest` cover PostgreSQL imports, rollback, unsafe removals, restarts and preservation of player/session state. This does not implement inventory, items, objects, NPCs, dialogue, recipes, quests, events, schedules, AI or a complete gameplay runtime. The backend clock service is implemented; HTTP time delivery remains separate.

## What does each file contain?

| File             | Content                                                        | Related requirements                             |
| ---------------- | -------------------------------------------------------------- | ------------------------------------------------ |
| `world.yaml`     | World name, starting tile, and game time                       | World, starting position, and central game clock |
| `rooms.yaml`     | Rooms, tiles, and directional connections                      | Rooms, tile-based movement, and doors            |
| `items.yaml`     | Item descriptions, weight, stack rules, and starting locations | Inventory, items, and weight                     |
| `objects.yaml`   | Objects in rooms, properties, and inspection text              | Look-at and object interactions                  |
| `npcs.yaml`      | NPCs and references to dialogs and schedules                   | NPCs and characters                              |
| `dialogs.yaml`   | Dialog nodes and response choices                              | Conversations and dialog flows                   |
| `schedules.yaml` | Days, times, and NPC locations                                 | Time-dependent NPC behavior                      |
| `events.yaml`    | Triggers, conditions, and event actions                        | Fixed and random events                          |
| `quests.yaml`    | Quest objectives and rewards                                   | Quest system                                     |
| `recipes.yaml`   | Combination inputs and results                                 | Item and object combinations                     |
| `actions.yaml`   | Allowed LLM actions and the response format                    | AI interpretation and handoff to game logic      |

## Why does only `actions.yaml` have an output schema?

The `outputSchema` in `actions.yaml` describes the **LLM response**. It defines the JSON structure of a recognized action, which fields it requires, and which values are allowed. The backend must validate this response, check keys against the current game state, and only then execute an action. The configured interpreter includes this schema in its prompt; AiActionMapper independently enforces the supported typed action fields. The schema itself never executes an action.

The other files describe **game content**, not LLM responses. A JSON Schema for their data would not be an additional LLM output format. The backend importer should read the YAML files and validate content, for example by checking required fields, data types, allowed enum values, and referenced keys. This catches invalid content before it is loaded into the game.

## Responsibilities

- The LLM interprets a player message and returns exactly one structured action.
- The LLM does not decide whether an action is allowed in the current game state and does not change game state.
- The backend checks, among other things, that referenced items, objects, NPCs, or quests exist and are available to the player.
- The game logic executes a valid action and generates the response for the player.
- YAML files contain content and rules; they are neither the database schema nor the live game state.
- The matching `content-json/` files are not the source of truth; keep and use the YAML content.

## Current validation status

- The YAML files are syntactically valid.
- `TODO` descriptions are intentional placeholders for the story team to replace with final story content; they are not missing coding work.
- Example references are defined: `chalk` is used by the event and quest examples, and `working-flashlight` is the result of the flashlight recipe.
- Published compatibility item keys `flashlight`, `battery`, `chalk` and
  `working-flashlight`, plus recipe `charged-flashlight`, are retained alongside
  the newer story content. These keys may be referenced by existing saves; adding
  story content must not implicitly remove them. Removal needs an explicit
  saved-state migration, not an importer bypass or database reset.
- The YAML files define content, but do not by themselves implement runtime features such as multiplayer synchronization, persistence/crash recovery, LLM integration, or backend validation.

`AuthoredContentTest` validates the real supported authored slice and checks
published item/recipe key retention (`E12-05`, `E11-01`). Backend regression
scenarios use separate test-only fixtures under
`Backend/src/test/resources/content/gameplay/`; those files are excluded from the
runtime JAR and are never a production content fallback. Production still imports
only the explicitly configured `Story/content-yaml` source.

## Recommended import checks

When the backend imports the YAML content, it should check at least the following:

1. The `schemaVersion` is supported, and required fields have the expected types.
2. Keys are unique within their content types.
3. References point to existing content, such as the starting tile, room connections, NPC dialogs, event triggers, quest objectives, and recipe results.
4. Values are within allowed ranges, such as non-negative item weights, positive quantities, valid directions, and chance percentages between 0 and 100.
5. Connections and schedules are consistent; for example, a referenced tile belongs to the specified room.

Invalid content should be reported during import with the file and key, rather than silently ignored.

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
