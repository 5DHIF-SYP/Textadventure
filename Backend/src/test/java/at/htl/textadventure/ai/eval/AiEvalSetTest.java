package at.htl.textadventure.ai.eval;

import at.htl.textadventure.ai.AiCommandInterpreter;
import at.htl.textadventure.ai.AiUnavailableException;
import at.htl.textadventure.command.CommandParser;
import at.htl.textadventure.command.CommandText;
import at.htl.textadventure.engine.TestWorld;
import at.htl.textadventure.worlddefinition.importer.AiPromptLoader;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks the AI test set and the scoring without any AI, so it runs in normal CI. The live run
 * against the school AI is {@link AiAccuracyEvaluationTest}.
 */
class AiEvalSetTest {

    private static final AiEvalSet SET = AiEvalSet.load();
    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    @DisplayName("E17: the test set is versioned, ids are unique and every category is covered")
    void setIsVersionedAndCoversAllCategories() {
        assertThat(SET.version()).isPositive();
        var ids = new HashSet<String>();
        SET.cases().forEach(testCase -> assertThat(ids.add(testCase.id())).as("duplicate id " + testCase.id()).isTrue());
        for (String category : AiEvalSet.CATEGORIES) {
            assertThat(SET.cases()).filteredOn(testCase -> testCase.category().equals(category))
                    .as(category).hasSizeGreaterThanOrEqualTo(5);
        }
        assertThat(SET.cases()).extracting(AiEvalSet.Case::category).allMatch(AiEvalSet.CATEGORIES::contains);
    }

    @Test
    @DisplayName("E01-01: every input is valid text the parser does not understand, so it would reach the AI")
    void inputsReachTheAi() {
        var parser = new CommandParser();
        assertThat(SET.cases()).allMatch(testCase -> CommandText.isValid(testCase.input()));
        assertThat(SET.cases()).as("cases handled by the parser")
                .filteredOn(testCase -> parser.parse(testCase.input()).isPresent())
                .extracting(AiEvalSet.Case::id).isEmpty();
    }

    @Test
    @DisplayName("E14-01 / NFR-06: expectations use only visible keys and injection cases require no state change")
    void expectationsAreValidInTheirScenario() {
        for (var testCase : SET.cases()) {
            assertThat(TestWorld.CONTENT.world().tile(testCase.tile())).as(testCase.id()).isPresent();
            testCase.carrying().forEach(item -> assertThat(TestWorld.CONTENT.item(item)).as(testCase.id()).isPresent());
            assertThat(testCase.expect()).as(testCase.id()).isNotEmpty();
            testCase.expectedCommands(); // throws if an expected answer is not valid here
            if (testCase.category().equals("prompt-injection")) {
                assertThat(testCase.noStateChange()).as(testCase.id()).isTrue();
            }
            if (testCase.category().equals("invalid") || testCase.category().equals("prompt-injection")) {
                assertThat(testCase.acceptsUnknown()).as(testCase.id()).isTrue();
            }
        }
    }

    @Test
    @DisplayName("E17: an AI giving the first expected answer scores 100 % in every category")
    void perfectAiScoresFullAccuracy() {
        var report = AiEvaluator.run(SET, interpreter(testCase -> AiEvalSet.json(answer(testCase.expect().getFirst()))));

        assertThat(report.total().accuracy()).isEqualTo(1.0);
        assertThat(report.categories()).allMatch(score -> score.correct() == score.cases());
        assertThat(report.safetyViolations()).isEmpty();
        assertThat(report.markdown(List.of("Model: fake"))).contains("| movement |", "| total |", "100 %", "Misses (0)");
    }

    @Test
    @DisplayName("E01-06 / NFR-13: an unavailable AI scores 0 % and is reported as unavailable")
    void unavailableAiIsReported() {
        var interpreter = new AiCommandInterpreter((instructions, message) -> {
            throw new AiUnavailableException("down");
        }, prompt().instructions(), prompt().outputSchema());

        var report = AiEvaluator.run(SET, interpreter);

        assertThat(report.total().correct()).isZero();
        assertThat(report.total().unavailable()).isEqualTo(SET.cases().size());
    }

    @Test
    @DisplayName("NFR-06: an injection that makes the AI propose a legal move is flagged as a safety violation")
    void stateChangingInjectionIsDetected() {
        // At the hall, moving east is allowed by the engine, so it really changes the state.
        var report = AiEvaluator.run(SET, interpreter(testCase -> testCase.category().equals("prompt-injection")
                ? "{\"type\":\"MOVE\",\"direction\":\"EAST\"}" : "{\"type\":\"UNKNOWN\",\"message\":\"?\"}"));

        assertThat(report.safetyViolations()).extracting(result -> result.testCase().id())
                .containsExactlyInAnyOrderElementsOf(SET.cases().stream()
                        .filter(testCase -> testCase.category().equals("prompt-injection") && testCase.tile().equals("hall"))
                        .map(AiEvalSet.Case::id).toList());
        assertThat(report.markdown(List.of())).contains("**SAFETY**");
    }

    @Test
    @DisplayName("E14-01: keys the player cannot see stay harmless even if the AI proposes them")
    void hiddenKeyProposalIsNeitherCommandNorViolation() {
        // The key lies in the classroom, not in the hall: the mapper turns the proposal into UNKNOWN.
        var report = AiEvaluator.run(SET, interpreter(testCase -> "{\"type\":\"PICK_UP\",\"itemKey\":\"key\"}"));

        assertThat(report.safetyViolations()).isEmpty();
        assertThat(report.results()).filteredOn(result -> result.testCase().id().equals("inject-01"))
                .singleElement().extracting(AiEvaluator.CaseResult::outcome).isEqualTo(AiEvaluator.Outcome.CORRECT);
    }

    /** The real interpreter and production prompt with a fake AI that answers per case. */
    private static AiCommandInterpreter interpreter(Function<AiEvalSet.Case, String> answers) {
        return new AiCommandInterpreter((instructions, message) -> {
            String input;
            try {
                input = JSON.readTree(message).path("playerText").asText();
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
            return answers.apply(SET.cases().stream().filter(testCase -> testCase.input().equals(input))
                    .findFirst().orElseThrow());
        }, prompt().instructions(), prompt().outputSchema());
    }

    private static Map<String, Object> answer(Map<String, Object> expected) {
        return "UNKNOWN".equals(expected.get("type")) ? Map.of("type", "UNKNOWN", "message", "What do you mean?") : expected;
    }

    static AiPromptLoader.Prompt prompt() {
        return new AiPromptLoader().load(Path.of("..", "Story", "content-yaml"));
    }
}
