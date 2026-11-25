# YAML Game Content

These YAML files are the agreed source format for static game content and rules. They are input data for the backend importer, not LLM output. Stable keys link content across files; the importer should update content by key rather than create duplicates.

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

## World clock format (E08-01–E08-03, E08-05)

`world.yaml` uses `schemaVersion: 2`. Other content file types remain at version 1; a future importer must validate supported versions per file type. Version 2 replaces the old `realSecondsPerGameMinute` field with an exact duration for a full game day:

```yaml
schemaVersion: 2
gameTime:
  startDateTime: '2000-09-01T08:00:00'
  realSecondsPerGameDay: 1200
  scaleVersion: 1
```

`realSecondsPerGameDay: 1200` means **20 real minutes per game day**, or 72 game seconds per real second. This reconciles the former value `realSecondsPerGameMinute: 5`, which meant 120 real minutes per game day. The new field avoids rounding the equivalent fraction `5 / 6` real seconds per game minute. A version-2 importer must reject the legacy field instead of guessing its meaning or silently accepting both fields.

`startDateTime` is the starting date/time in the fictional game calendar, without a timezone offset. It is separate from the real UTC reference instant persisted by the backend. `scaleVersion` identifies a scale configuration and starts at 1; it is independent of the YAML `schemaVersion`. Clock values are server-owned, never supplied by a player or the AI.

The backend clock currently **does not load these YAML files**. Explicit backend configuration takes precedence over backend defaults when initializing a missing clock; the authored values above match those defaults. Existing clocks use their persisted UTC anchor, elapsed game time, starting date/time, scale and scale version. Replaying content must never overwrite those runtime fields. A changed duration with the same scale version is rejected. A higher configured scale version rebases at initialization, preserving time accrued under the old scale through that instant; lower versions and changes to an existing starting date/time are rejected. See [backend clock configuration and verification](../../Backend/README.md) for the implemented contract.

When the importer is implemented, it must first validate and create the shared world, then call `GameClockService.initialize(worldKey)` within the agreed backend integration. It must not upsert clock-table columns directly or reset the reference instant during content synchronization. The mapping and precedence between authored settings and deployment overrides must be agreed before that import pipeline is added; editing this file alone does not change a running world's clock. NPC schedules, event rules and time-dependent access rules remain separate, deferred features.

## Why does only `actions.yaml` have an output schema?

The `outputSchema` in `actions.yaml` describes the **LLM response**. It defines the JSON structure of a recognized action, which fields it requires, and which values are allowed. The backend must validate this response, check keys against the current game state, and only then execute an action. The schema does not execute an action and is not automatically used by the LLM or backend.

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
- The YAML files define content, but do not by themselves implement runtime features such as multiplayer synchronization, persistence/crash recovery, LLM integration, or backend validation.

## Recommended import checks

When the backend imports the YAML content, it should check at least the following:

1. The `schemaVersion` is supported, and required fields have the expected types.
2. Keys are unique within their content types.
3. References point to existing content, such as the starting tile, room connections, NPC dialogs, event triggers, quest objectives, and recipe results.
4. Values are within allowed ranges, such as non-negative item weights, positive quantities, valid directions, and chance percentages between 0 and 100.
5. Connections and schedules are consistent; for example, a referenced tile belongs to the specified room.

Invalid content should be reported during import with the file and key, rather than silently ignored.
