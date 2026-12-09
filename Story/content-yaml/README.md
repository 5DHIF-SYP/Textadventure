# YAML game content

These external files are the runtime source of authored content. Plot and character
notes elsewhere in `Story/` may be unfinished or propose excluded mechanics; they
are not executable rules. Keep story text here, and keep gameplay rules on the
backend (`E12-05`, `NFR-08`). Existing TODO descriptions are story-team placeholders.

## Import and adding story content

Set `APP_WORLD_CONTENT_PATH` to this directory and restart the backend to validate
and import. No path disables the gameplay runtime; an invalid configured source
fails startup. Files are UTF-8, at most 1 MiB each, with one YAML mapping, no duplicate
mapping keys, no custom tags/aliases and strict field/type checks. No file watcher
or implicit classpath copy is used. Import validates all supported files before
one world-locked transaction; invalid additions cannot partially update a world.

`world.yaml` and `rooms.yaml` are required. Items, objects, NPCs, dialogs, recipes,
quests, events and schedules are optional. `actions.yaml` supplies the production
AI response contract when AI is configured; it never grants permissions or executes
rules. Root Compose mounts this directory read-only; the release backend image also
copies all YAML files. No schema migration is needed for new content definitions.

Use stable keys, define references first, add new definitions, then restart/import.
New items and NPCs seed once per key, including items with no initial ground spawn.
Import never respawns collected items or resets inventories, opened objects, gifts,
quest progress, event decisions, or the clock. Names/descriptions, quest objective
text and event messages can change safely. Removing/renaming stable identities,
changing quest assignment/objective mechanics/rewards, changing a stable dialogue
node's existing gifts/routes, or changing event mechanics requires an explicit progress migration.
For new story behavior add a new quest/node/event key. Do not edit published SQL
migrations or delete a database volume to update the story.

## World, rooms and connections

`world.yaml` schema 2 requires `worldKey`, `name`, string `description`, and
`startTileKey`. Optional `gameTime` has quoted ISO `startDateTime`, positive numeric
`realSecondsPerGameDay`, and positive integer `scaleVersion`. Legacy world schema 1
accepts `realSecondsPerGameMinute` and converts it to day seconds. Imported time is
definition metadata: runtime anchors/configuration govern actual time, including
preserved downtime and explicit versioned scale changes. Current examples and the
backend default are exactly 1200 real seconds per game day.

`rooms.yaml` schema 1 has a `rooms` list. Each room needs `key`, `name`, string
`description`, nonempty `tiles` and `connections` (which can be empty). Tiles need
`key`, integer `x/y/z`, description and optional boolean `walkable` (default true).
Coordinates are world-relative and unique. The spawn must be walkable.

Connections need `fromTileKey`, uppercase `NORTH/EAST/SOUTH/WEST`, and `toTileKey`.
The source belongs to the declaring room. Connections define one-tile adjacency;
reverse exits are never inferred. Duplicate exits, self-loops and missing targets
fail. Removed world/room/tile/exit keys are rejected even when currently unreferenced.
Reserved room `objectKeys`, `npcKeys`, `eventKeys` remain omitted/empty: use each
entity's own location/trigger instead of duplicating associations.

Optional `doorKey` references an object allowing `OPEN` on one endpoint of the
connection. Both directions can reference the same object; persisted open state is
shared. Opening/moving through a keyed door checks the carried item, without
consuming it. Locked destination descriptions are hidden until access is allowed.
Example connection and object:

```yaml
# rooms.yaml, within a room's connections:
- {fromTileKey: hall, direction: EAST, toTileKey: office, doorKey: office-door}
# objects.yaml, within objects:
- key: office-door
  name: Office Door
  description: A closed office door.
  tileKey: hall
  movable: false
  interactable: true
  allowedInteractions: [EXAMINE, OPEN, USE]
  properties:
    requiredItemKey: office-key
    lookText: The door is shut.
    openedLookText: The door is open.
```

## Items, objects and recipes (schema 1)

- Items define `key`, `name`, `description`, numeric nonnegative `weight`, boolean
  `stackable`, positive `maxStack` (1 when nonstackable), and optional
  `initialTileKey`/`initialRoomKey`. Existing `itemType`/`tags` are metadata.
- Objects are fixed (`movable: false`), define `tileKey`, boolean `interactable`,
  and optional `roomKey`. `allowedInteractions` may contain `EXAMINE`, `USE`, `OPEN`.
  Without an explicit list, interactable objects allow EXAMINE/USE; others allow
  EXAMINE only. Noninteractable objects cannot allow USE/OPEN. `properties` supports
  `lookText`, `openedLookText`, `requiredItemKey` (requires OPEN), and null/omitted
  `asciiArtKey`. Existing `objectType` is metadata. Objects cannot be taken.
- Recipes define `key`, `name`, distinct `inputItemKeys`, optional `targetObjectKey`
  and `resultItemKey`, boolean `consumeInputs`, and optional boolean `opensTarget`.
  Exact input/target signatures must be unique. Opening a target requires an OPEN
  object and is once-only; repeating it does not consume ingredients. Recipes may
  consume/replace/create items and change object state atomically. Weight/stack
  limits apply to the final inventory, with no partial consumption on failure.
  An exact recipe takes precedence over generic key use on that object, preserving
  its authored input consumption/results. Direct OPEN still follows the object's
  allowed verbs and required-item condition.

## NPCs and dialogue (schema 1)

NPCs define `key`, `name`, `description`, optional `initialTileKey`/`initialRoomKey`
and `dialogKey`. Dialogue has `key`, matching `npcKey`, and ordered `nodes`; the
first node starts the conversation. Nodes define `key`, `text`, `choices` with
`text` and optional `nextNodeKey`. Existing talk behavior follows the first
continuing choice on the next talk command. Alternatively, `answer <number> to <npc>`
(or `choose <number> with <npc>`) selects one of the numbered choices from the last
shown node. Only a visible NPC can be answered. Null nextNodeKey ends/resets the
conversation. The last shown node survives reconnect/restart; invalid options have
no effect. Existing choice indexes/routes must be preserved, but choices and new
nodes can be appended. A gift-free node can receive its first gift; previously
claimed gift definitions require a migration before changing.

A node may add `giveItems: [{itemKey: office-key, amount: 1}]`. Gifts are once per
NPC/node/player, not once per process or connection. Dropping an item does not
reset its gift marker. A full backpack rejects the conversation without advancing
or losing its gifts. NPCs can assign quests through `assignedByNpcKey`; players/AI
cannot start arbitrary quests directly.

Quest-critical items that every player must obtain can be granted by an NPC dialog
node. Such grants are private to each player's backpack and happen once per player;
they do not respawn or duplicate a shared world item. Keep an authored initial tile
for items that are intentionally unique shared-world pickups.

## Quests (schema 1)

Quests need `key`, `name`, `assignedByNpcKey`, ordered nonempty `objectives` and a
`rewards` list (possibly empty). Objective keys remain stable. Each objective has
`key`, `description`, `objectiveType`, `targetKey` and positive `requiredAmount`.

| Objective | Target | Completion |
|---|---|---|
| `HAVE_ITEM` | Item key | Player possesses the required amount |
| `HAND_OVER_ITEM` | Item key | `give <item> to <npc>` consumes the whole required amount for this current objective |
| `INTERACT_WITH_NPC` | NPC key | Accepted conversation with that NPC; amount must be 1 |
| `ENTER_ROOM` | Room key | Actual accepted movement into that room; amount must be 1 |

Handover's optional `recipientNpcKey` defaults to the assigning NPC. The quest
must already be active, this must be its current objective, and the recipient
must be visible. One delivery applies to only one eligible quest, in authored
order. `HAVE_ITEM` records a milestone; dropping the item later does not undo it.
New assignment can satisfy current possession/conversation objectives immediately.
Read-only queries never advance objectives. No row means NOT_STARTED; ACTIVE and
COMPLETED progress persists per player. Completed quests never restart.

Only item rewards are supported: `rewards: [{type: ITEM, itemKey: badge, amount: 1}]`.
They are granted once on completion. If a reward will not fit, the triggering
command is rejected atomically; make room and retry. Currency rewards are rejected
under E18-02. The existing chalk sample still uses a conversation return objective;
these additions do not rewrite the storyline.

## Events (schema 1)

Each entry in `events` has stable `key`, optional `name`/`description`, `triggerType`,
`triggerConfig`, numeric `chancePercent` (0–100), boolean `oncePerSession`, and a
nonempty `actions` list. Supported triggers/config fields:

| Trigger | `triggerConfig` |
|---|---|
| `ITEM_PICKED_UP` | `{itemKey: chalk}` |
| `INTERACT_WITH_NPC` | `{npcKey: teacher-01}` |
| `ENTER_ROOM` | `{roomKey: classroom}` |
| `OBJECT_OPENED` | `{objectKey: locker}` |
| `QUEST_COMPLETED` | `{questKey: find-chalk}` |
| `GAME_TIME` | `{atDateTime: '2000-09-01T10:00:00'}` |

Actions contain `type` and `config`:

- `SHOW_MESSAGE`: `{text: 'The bell rings.'}`
- `GIVE_ITEM`: `{itemKey: chalk, amount: 1}` (triggering player's inventory)
- `OPEN_OBJECT`: `{objectKey: locker}` (shared open state)
- `SPAWN_ITEM`: `{itemKey: chalk, amount: 1, tileKey: classroom-0-0}` (shared ground items)

The backend resolves all keys and validates action fields; scripts, arbitrary
state patches and unsupported action types fail. Events do not recursively trigger
events or start quests. Probabilities use an injectable random source; 0 never
fires and 100 always fires. Command-event decisions/effect counters persist per
player. The legacy name `oncePerSession` means once per persistent player identity
across reconnects/restarts; even a missed roll is recorded. False evaluates once
per matching accepted action. Rejected actions and queries never evaluate events.

GAME_TIME requires `oncePerSession: true` and instead evaluates once per world.
It is an absolute one-off trigger; use a new key for another occurrence. It allows
SHOW_MESSAGE, OPEN_OBJECT and SPAWN_ITEM, not personal GIVE_ITEM. The independent
world timeline catches up due events in timestamp/key order after downtime, and
persists decisions/effects in one transaction. Announcements are queued for
currently enrolled players and delivered with their next accepted non-query
command. Views and time/quest queries remain read-only. Timed messages are not
streamed as SSE gameplay payloads. Recurring schedules/event chains and extensive
random-event systems remain deferred (E18-07).

## Simple daily schedules (schema 2)

The existing schema-1 weekday example stays inactive metadata (`E18-07`). To author
a supported simple routine, use schema 2 without weekday/date selectors:

```yaml
schemaVersion: 2
schedules:
- key: teacher-daily
  npcKey: teacher-01
  entries:
  - startTime: '08:00'
    endTime: '12:00'
    roomKey: school-office
    tileKey: office-0-0
```

Each NPC has at most one daily routine. `npcKey` identifies its owner; an optional
NPC `scheduleKey` is legacy authoring metadata, not an activation flag. Entries need
quoted ISO local start/end times and a walkable tile; optional roomKey must match.
Intervals are half-open, may cross midnight, cannot be empty or overlap. Gaps use
the NPC's walkable initial tile. The backend derives the current location from the
persisted authoritative clock, including after downtime, and persists/publishes
changes on an independent server tick. It never advances game time per command.
See [timeline configuration](../../Backend/README.md#game-logic-and-evolving-content).

## Verify before publishing content

From `Backend/`, with JDK 21 and Docker running, run `.\mvnw.cmd -B verify`
(`./mvnw -B verify` on Linux/macOS). Loader tests cover malformed YAML, bad types,
missing references, unsupported mechanics and overlapping schedules. Production
PostgreSQL tests cover safe additions/text updates, unsafe removals, item/quest
effects, shared doors, event rollback/restart and V5-to-V6 upgrade preservation.
`src/test/resources/gameplay` is a test-only mechanics example, not a second story
source. See [backend contracts](../../Backend/README.md) and the
[root project guide](../../README.md).
