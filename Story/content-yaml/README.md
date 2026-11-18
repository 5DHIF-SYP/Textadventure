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
