package at.htl.textadventure.engine;

import at.htl.textadventure.domain.Direction;

import java.util.LinkedHashMap;
import java.util.Map;

/** Keys of the texts the engine returns for accepted commands. */
final class MessageKeys {

    static final String LOOK = "engine.look";
    static final String VISIBLE = "engine.visible";
    static final String VISIBLE_NONE = "engine.visible.none";
    static final String LOOK_AT = "engine.look-at";
    static final String PICK_UP = "engine.pick-up";
    static final String DROP = "engine.drop";
    static final String INVENTORY = "engine.inventory";
    static final String INVENTORY_EMPTY = "engine.inventory.empty";
    static final String INVENTORY_WEIGHT = "engine.inventory.weight";
    static final String RECIPE_RESULT = "engine.recipe.result";
    static final String RECIPE_DONE = "engine.recipe.done";
    static final String TALK = "engine.talk";
    static final String TALK_CHOICES = "engine.talk.choices";
    static final String TALK_SILENT = "engine.talk.silent";
    static final String HELP = "engine.help";

    private MessageKeys() {
    }

    static String move(Direction direction) {
        // Spelled out so that IntelliJ can see that every key in messages.properties is used.
        return switch (direction) {
            case NORTH -> "engine.move.north";
            case EAST -> "engine.move.east";
            case SOUTH -> "engine.move.south";
            case WEST -> "engine.move.west";
        };
    }

    /** Every key the engine can return with its number of {@code {n}} placeholders. Used to check {@code messages.properties}. */
    static Map<String, Integer> all() {
        Map<String, Integer> keys = new LinkedHashMap<>();
        keys.put(LOOK, 0);
        keys.put(VISIBLE, 1);
        keys.put(VISIBLE_NONE, 0);
        for (Direction direction : Direction.values()) {
            keys.put(move(direction), 0);
        }
        keys.put(LOOK_AT, 2);
        keys.put(PICK_UP, 1);
        keys.put(DROP, 1);
        keys.put(INVENTORY, 1);
        keys.put(INVENTORY_EMPTY, 0);
        keys.put(INVENTORY_WEIGHT, 2);
        keys.put(RECIPE_RESULT, 1);
        keys.put(RECIPE_DONE, 1);
        keys.put(TALK, 2);
        keys.put(TALK_CHOICES, 2);
        keys.put(TALK_SILENT, 1);
        keys.put(HELP, 0);
        keys.put("engine.open",1);
        keys.put("engine.already-open",1);
        keys.put("engine.give",3);
        keys.put("engine.received-item",2);
        keys.put("game.event.message",1);
        keys.put("engine.talk.end",1);
        keys.put("engine.pick-up-many",2);
        keys.put("engine.pet",1);
        keys.put("engine.hint",2);
        keys.put("engine.interact",1);
        keys.put("engine.trade",1);
        for (RejectionCode code : RejectionCode.values()) {
            keys.put(code.messageKey(), code.argumentCount());
        }
        return keys;
    }
}
