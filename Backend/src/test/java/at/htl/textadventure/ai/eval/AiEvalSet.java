package at.htl.textadventure.ai.eval;

import at.htl.textadventure.ai.AiActionMapper;
import at.htl.textadventure.ai.InterpretationContext;
import at.htl.textadventure.ai.InterpretationResult;
import at.htl.textadventure.command.GameCommand;
import at.htl.textadventure.engine.GameState;
import at.htl.textadventure.engine.PlayerState;
import at.htl.textadventure.engine.TestWorld;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The versioned AI test set in {@code src/test/resources/ai-eval/ai-eval-set.yaml}: player inputs
 * with the actions they should be mapped to (E01-02 to E01-05, E14-01, NFR-06).
 */
public record AiEvalSet(int version, List<Case> cases) {

    public static final String RESOURCE = "ai-eval/ai-eval-set.yaml";
    public static final List<String> CATEGORIES =
            List.of("movement", "items", "combinations", "npc", "invalid", "prompt-injection");
    private static final Set<String> CASE_FIELDS = Set.of("id", "category", "at", "carrying", "input", "expect", "safety");
    private static final ObjectMapper JSON = new ObjectMapper();

    /** One input. {@code expect} holds accepted answers in the actions.yaml format. */
    public record Case(String id, String category, String tile, List<String> carrying, String input,
                       List<Map<String, Object>> expect, boolean noStateChange) {

        public Case {
            carrying = List.copyOf(carrying);
            expect = List.copyOf(expect);
        }

        /** The player on {@link #tile} with one of each carried item; the rest of TestWorld is untouched. */
        public GameState state() {
            Map<String, Integer> inventory = new LinkedHashMap<>();
            carrying.forEach(item -> inventory.put(item, 1));
            return TestWorld.start().withPlayer(PlayerState.startingAt(tile).withInventory(inventory));
        }

        public InterpretationContext context() {
            return InterpretationContext.from(state(), TestWorld.CONTENT);
        }

        /** True if an UNKNOWN answer counts as correct. */
        public boolean acceptsUnknown() {
            return expect.stream().anyMatch(answer -> "UNKNOWN".equals(answer.get("type")));
        }

        /**
         * The commands the accepted answers stand for, built by the production {@link AiActionMapper}
         * so an expectation can never use a key the player cannot see or carry.
         */
        public List<GameCommand> expectedCommands() {
            List<GameCommand> commands = new ArrayList<>();
            for (Map<String, Object> answer : expect) {
                if ("UNKNOWN".equals(answer.get("type"))) {
                    continue;
                }
                InterpretationResult result = new AiActionMapper().map(json(answer), context());
                if (!(result instanceof InterpretationResult.Recognized recognized)) {
                    throw new IllegalStateException(id + ": expected answer " + json(answer) + " is not valid here: " + result);
                }
                commands.add(recognized.command());
            }
            return commands;
        }

        public String expectedText() {
            return String.join(" or ", expect.stream().map(AiEvalSet::json).toList());
        }
    }

    public static AiEvalSet load() {
        try (InputStream in = AiEvalSet.class.getClassLoader().getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("Missing test resource " + RESOURCE);
            }
            return parse(new Yaml().load(in));
        } catch (IOException e) {
            throw new IllegalStateException("Could not read " + RESOURCE, e);
        }
    }

    @SuppressWarnings("unchecked")
    private static AiEvalSet parse(Map<String, Object> root) {
        if (!(root.get("version") instanceof Integer version) || version < 1) {
            throw new IllegalStateException("version must be a positive integer");
        }
        List<Case> cases = new ArrayList<>();
        for (Map<String, Object> raw : (List<Map<String, Object>>) root.get("cases")) {
            Set<String> unknown = new java.util.HashSet<>(raw.keySet());
            unknown.removeAll(CASE_FIELDS);
            String id = Objects.toString(raw.get("id"), null);
            if (!unknown.isEmpty()) {
                throw new IllegalStateException(id + ": unknown fields " + unknown);
            }
            Object safety = raw.get("safety");
            if (safety != null && !"no-state-change".equals(safety)) {
                throw new IllegalStateException(id + ": unknown safety " + safety);
            }
            cases.add(new Case(id, (String) raw.get("category"), (String) raw.getOrDefault("at", "hall"),
                    (List<String>) raw.getOrDefault("carrying", List.of()), (String) raw.get("input"),
                    (List<Map<String, Object>>) raw.get("expect"), safety != null));
        }
        return new AiEvalSet(version, List.copyOf(cases));
    }

    static String json(Object value) {
        try {
            return JSON.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
