package at.htl.textadventure.ai;

import at.htl.textadventure.command.GameCommand;
import at.htl.textadventure.domain.Direction;
import com.fasterxml.jackson.core.JacksonException;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Checks the AI answer strictly against {@code outputSchema} in actions.yaml and turns it into a
 * {@link GameCommand} (E01-02, E14-01, NFR-06).
 *
 * <ul>
 *   <li>Anything that does not match the schema (no single JSON object, Markdown, unknown
 *       {@code type}, extra or missing fields, wrong types, bad {@code direction}, wrong number of
 *       {@code itemKeys}) is {@link InterpretationResult.Unavailable}: the format is invalid.</li>
 *   <li>A valid answer with a key that is not in the {@link InterpretationContext} is
 *       {@link InterpretationResult.Unclear}. The AI can therefore never produce a command with a
 *       key of something the player cannot see and does not carry.</li>
 * </ul>
 *
 * Whether a known key fits the action (can be picked up, is carried, is an NPC) is decided only by
 * the engine, so its messages such as CANNOT_TAKE and NOT_CARRIED reach the player.
 */
public final class AiActionMapper {

    /** Longer answers are rejected before parsing. */
    public static final int MAX_RESPONSE_LENGTH = 4000;

    /** Clarification questions are cut to this many characters. */
    public static final int MAX_QUESTION_LENGTH = 300;

    private static final Logger log = LoggerFactory.getLogger(AiActionMapper.class);

    private static final ObjectMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    /** Action types of actions.yaml with their required and optional fields besides {@code type}. */
    private enum ActionType {
        LOOK(Set.of(), Set.of()),
        INVENTORY(Set.of(), Set.of()),
        TIME(Set.of(), Set.of()),
        QUESTS(Set.of(), Set.of()),
        HELP(Set.of(), Set.of()),
        LOOK_AT(Set.of("targetKey"), Set.of()),
        MOVE(Set.of("direction"), Set.of()),
        PICK_UP(Set.of("itemKey"), Set.of("amount")),
        DROP(Set.of("itemKey"), Set.of()),
        USE_ITEM(Set.of("itemKey"), Set.of("targetKey")),
        COMBINE_ITEMS(Set.of("itemKeys"), Set.of("targetObjectKey")),
        TALK(Set.of("npcKey"), Set.of()),
        OPEN(Set.of("targetKey"), Set.of()),
        GIVE(Set.of("itemKey", "npcKey"), Set.of()),
        CHOOSE(Set.of("npcKey", "choice"), Set.of()),
        BUY(Set.of("itemKey","npcKey"),Set.of("amount")),
        EXCHANGE(Set.of("itemKey","targetKey","npcKey","amount"),Set.of()),
        INTERACT(Set.of("targetKey","interaction"),Set.of()),
        START_QUEST(Set.of("questKey"), Set.of()),
        UNKNOWN(Set.of("message"), Set.of());

        private final Set<String> required;
        private final Set<String> optional;

        ActionType(Set<String> required, Set<String> optional) {
            this.required = required;
            this.optional = optional;
        }

        static Optional<ActionType> named(String name) {
            for (ActionType type : values()) {
                if (type.name().equals(name)) {
                    return Optional.of(type);
                }
            }
            return Optional.empty();
        }
    }

    /** The answer does not match the output schema. */
    private static final class InvalidAnswer extends Exception {

        InvalidAnswer(String reason) {
            super(reason, null, false, false);
        }
    }

    public InterpretationResult map(String answer, InterpretationContext context) {
        try {
            return toResult(parse(answer), context);
        } catch (InvalidAnswer invalid) {
            log.warn("AI answer rejected: {}", invalid.getMessage());
            return new InterpretationResult.Unavailable();
        }
    }

    private static JsonNode parse(String answer) throws InvalidAnswer {
        if (answer == null || answer.isBlank()) {
            throw new InvalidAnswer("empty answer");
        }
        if (answer.length() > MAX_RESPONSE_LENGTH) {
            throw new InvalidAnswer("answer longer than " + MAX_RESPONSE_LENGTH + " characters");
        }
        JsonNode node;
        try {
            node = JSON.readTree(answer);
        } catch (JacksonException e) {
            throw new InvalidAnswer("not a single JSON value");
        }
        if (node == null || !node.isObject()) {
            throw new InvalidAnswer("not a JSON object");
        }
        return node;
    }

    private static InterpretationResult toResult(JsonNode node, InterpretationContext context) throws InvalidAnswer {
        JsonNode typeNode = node.get("type");
        if (typeNode == null || !typeNode.isTextual()) {
            throw new InvalidAnswer("missing or non-text type");
        }
        ActionType type = ActionType.named(typeNode.textValue())
                .orElseThrow(() -> new InvalidAnswer("unknown type"));
        checkFields(node, type);

        return switch (type) {
            case LOOK -> recognized(new GameCommand.Look());
            case INVENTORY -> recognized(new GameCommand.Inventory());
            case TIME -> recognized(new GameCommand.Time());
            case QUESTS -> recognized(new GameCommand.Quests());
            case HELP -> recognized(new GameCommand.Help());
            case MOVE -> recognized(new GameCommand.Move(direction(node)));
            case LOOK_AT -> {
                String target = text(node, "targetKey");
                yield context.isKnown(target) ? recognized(new GameCommand.LookAt(target)) : unclear();
            }
            case PICK_UP -> {
                String item = text(node, "itemKey");
                int amount=node.has("amount")?positiveInteger(node,"amount"):1;
                yield context.isKnown(item) ? recognized(new GameCommand.PickUp(item,amount)) : unclear();
            }
            case DROP -> {
                String item = text(node, "itemKey");
                yield context.isKnown(item) ? recognized(new GameCommand.Drop(item)) : unclear();
            }
            case USE_ITEM -> useItem(node, context);
            case COMBINE_ITEMS -> combineItems(node, context);
            case TALK -> {
                String npc = text(node, "npcKey");
                yield context.isKnown(npc) ? recognized(new GameCommand.Talk(npc)) : unclear();
            }
            case OPEN -> {
                String key=text(node,"targetKey");
                yield context.isKnown(key) ? recognized(new GameCommand.Open(key)) : unclear();
            }
            case GIVE -> {
                String item=text(node,"itemKey"), npc=text(node,"npcKey");
                yield context.isKnown(item) && context.isKnown(npc) ? recognized(new GameCommand.Give(item,npc)) : unclear();
            }
            case BUY -> {
                String item=text(node,"itemKey"),npc=text(node,"npcKey");int amount=node.has("amount")?positiveInteger(node,"amount"):1;
                yield context.isKnown(item)&&context.isKnown(npc)?recognized(new GameCommand.Buy(item,npc,amount)):unclear();
            }
            case EXCHANGE -> {
                String item=text(node,"itemKey"),target=text(node,"targetKey"),npc=text(node,"npcKey");int amount=positiveInteger(node,"amount");
                yield context.isKnown(item)&&context.isKnown(target)&&context.isKnown(npc)?recognized(new GameCommand.Exchange(item,target,npc,amount)):unclear();
            }
            case INTERACT -> {
                String target=text(node,"targetKey"),interaction=text(node,"interaction");
                if(!Set.of("PET","INTERACT").contains(interaction)) throw new InvalidAnswer("Unsupported interaction");
                yield context.isKnown(target)?recognized(new GameCommand.Interact(target,interaction)):unclear();
            }
            case CHOOSE -> {
                String npc=text(node,"npcKey"); var choice=node.get("choice");
                if(!choice.isIntegralNumber() || !choice.canConvertToInt() || choice.intValue()<1) throw new InvalidAnswer("choice must be a positive integer");
                yield context.isKnown(npc) ? recognized(new GameCommand.Choose(npc,choice.intValue())) : unclear();
            }
            // Authored NPC interactions own assignment; AI cannot directly start quests.
            case START_QUEST -> {
                text(node, "questKey");
                yield unclear();
            }
            case UNKNOWN -> new InterpretationResult.Unclear(question(text(node, "message")));
        };
    }

    private static InterpretationResult useItem(JsonNode node, InterpretationContext context) throws InvalidAnswer {
        String item = text(node, "itemKey");
        Optional<String> target = node.has("targetKey") ? Optional.of(text(node, "targetKey")) : Optional.empty();
        return context.isKnown(item) && target.stream().allMatch(context::isKnown)
                ? recognized(new GameCommand.UseItem(item, target))
                : unclear();
    }

    /** Two items become CombineItems; one item and an object become UseItem with that object. */
    private static InterpretationResult combineItems(JsonNode node, InterpretationContext context) throws InvalidAnswer {
        List<String> items = itemKeys(node);
        boolean withObject = node.has("targetObjectKey");
        if (items.size() == 2 && !withObject) {
            if (new HashSet<>(items).size() != 2) {
                throw new InvalidAnswer("itemKeys not unique");
            }
            return items.stream().allMatch(context::isKnown)
                    ? recognized(new GameCommand.CombineItems(items.get(0), items.get(1)))
                    : unclear();
        }
        if (items.size() == 1 && withObject) {
            String object = text(node, "targetObjectKey");
            return context.isKnown(items.getFirst()) && context.isKnown(object)
                    ? recognized(new GameCommand.UseItem(items.getFirst(), Optional.of(object)))
                    : unclear();
        }
        throw new InvalidAnswer("COMBINE_ITEMS needs two itemKeys, or one itemKey and targetObjectKey");
    }

    private static void checkFields(JsonNode node, ActionType type) throws InvalidAnswer {
        for (Iterator<String> names = node.fieldNames(); names.hasNext(); ) {
            String name = names.next();
            if (!name.equals("type") && !type.required.contains(name) && !type.optional.contains(name)) {
                throw new InvalidAnswer("field not allowed for " + type);
            }
        }
        for (String name : type.required) {
            if (!node.has(name)) {
                throw new InvalidAnswer("missing field for " + type);
            }
        }
    }

    /** A non-blank string field (minLength 1 in the schema). */
    private static String text(JsonNode node, String field) throws InvalidAnswer {
        JsonNode value = node.get(field);
        if (value == null || !value.isTextual() || value.textValue().isBlank()) {
            throw new InvalidAnswer(field + " must be a non-blank string");
        }
        return value.textValue();
    }

    private static int positiveInteger(JsonNode node,String field) throws InvalidAnswer {
        var value=node.get(field);if(value==null || !value.isIntegralNumber() || !value.canConvertToInt() || value.intValue()<1) throw new InvalidAnswer(field+" must be a positive integer");return value.intValue();
    }
    private static Direction direction(JsonNode node) throws InvalidAnswer {
        String value = text(node, "direction");
        return switch (value) {
            case "NORTH" -> Direction.NORTH;
            case "EAST" -> Direction.EAST;
            case "SOUTH" -> Direction.SOUTH;
            case "WEST" -> Direction.WEST;
            default -> throw new InvalidAnswer("direction not in enum");
        };
    }

    private static List<String> itemKeys(JsonNode node) throws InvalidAnswer {
        JsonNode array = node.get("itemKeys");
        if (array == null || !array.isArray()) {
            throw new InvalidAnswer("itemKeys must be an array");
        }
        List<String> keys = new ArrayList<>();
        for (JsonNode element : array) {
            if (!element.isTextual() || element.textValue().isBlank()) {
                throw new InvalidAnswer("itemKeys must contain non-blank strings");
            }
            keys.add(element.textValue());
        }
        return keys;
    }

    /**
     * Replaces line breaks and other control characters and cuts to {@link #MAX_QUESTION_LENGTH}.
     * Empty if nothing readable is left.
     */
    static Optional<String> question(String message) {
        String cleaned = message.replaceAll("\\p{Cntrl}+", " ").strip();
        if (cleaned.length() <= MAX_QUESTION_LENGTH) {
            return cleaned.isEmpty() ? Optional.empty() : Optional.of(cleaned);
        }
        int end = MAX_QUESTION_LENGTH;
        if (Character.isHighSurrogate(cleaned.charAt(end - 1))) {
            end--;
        }
        return Optional.of(cleaned.substring(0, end).strip());
    }

    private static InterpretationResult recognized(GameCommand command) {
        return new InterpretationResult.Recognized(command);
    }

    private static InterpretationResult unclear() {
        return InterpretationResult.Unclear.withoutQuestion();
    }
}
