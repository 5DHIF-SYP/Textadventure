package at.htl.textadventure.ai;

import at.htl.textadventure.command.GameCommand;
import at.htl.textadventure.domain.Direction;
import at.htl.textadventure.engine.TestWorld;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Talks to the real school AI. Runs only if {@code AI_API_KEY} is set, so it is skipped in CI.
 * No Spring context, so no PostgreSQL is needed. Prints every raw AI answer.
 *
 * <pre>AI_API_KEY=... ./mvnw test -Dtest=AiInterpreterLiveTest</pre>
 */
@EnabledIfEnvironmentVariable(named = "AI_API_KEY", matches = ".+")
class AiInterpreterLiveTest {

    private static final Path ACTIONS_YAML = Path.of("..", "Story", "content-yaml", "actions.yaml");

    private static AiCommandInterpreter interpreter;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void connect() throws IOException {
        Map<String, Object> actions;
        try (Reader reader = Files.newBufferedReader(ACTIONS_YAML)) {
            actions = new Yaml().load(reader);
        }
        List<String> rules = (List<String>) ((Map<String, Object>) actions.get("llm")).get("instructions");
        String schema = new ObjectMapper().writeValueAsString(actions.get("outputSchema"));

        HttpAiClient client = HttpAiClient.create(new AiProperties(
                env("AI_BASE_URL", "https://carla.htl-kaindorf.at/api"),
                env("AI_MODEL", "kaindorf/Qwen3.5-9B"),
                System.getenv("AI_API_KEY")));
        AiClient printing = (instructions, userMessage) -> {
            String raw = client.rawContent(instructions, userMessage);
            System.out.println("Raw AI answer:\n" + raw + "\n");
            return HttpAiClient.clean(raw);
        };
        interpreter = new AiCommandInterpreter(printing, String.join("\n", rules), schema);
    }

    static Stream<Arguments> inputs() {
        return Stream.of(
                Arguments.of("zeig mir meinen Rucksack", new GameCommand.Inventory()),
                Arguments.of("geh nach Norden", new GameCommand.Move(Direction.NORTH)),
                Arguments.of("schau dich um", new GameCommand.Look()),
                Arguments.of("nimm die Taschenlampe", new GameCommand.PickUp("flashlight")));
    }

    @ParameterizedTest
    @MethodSource("inputs")
    @DisplayName("E01-02 / E01-03 / E14-02: the school AI maps German phrases to commands (live)")
    void schoolAiMapsInput(String text, GameCommand expected) {
        System.out.println("Input: " + text);
        InterpretationResult result = interpreter.interpret(
                text, InterpretationContext.from(TestWorld.start(), TestWorld.CONTENT));

        assertEquals(new InterpretationResult.Recognized(expected), result);
    }

    private static String env(String name, String fallback) {
        return Optional.ofNullable(System.getenv(name)).filter(value -> !value.isBlank()).orElse(fallback);
    }
}
