package at.htl.textadventure.ai.eval;

import at.htl.textadventure.ai.AiCommandInterpreter;
import at.htl.textadventure.ai.AiProperties;
import at.htl.textadventure.ai.HttpAiClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Sends the AI test set to the configured school AI and reports accuracy per category.
 *
 * <p>Opt-in: runs only with {@code AI_API_KEY} set <em>and</em> {@code -Dai.eval=true}, so normal
 * CI and normal local builds never call the AI. No Spring context and no PostgreSQL are needed.
 *
 * <pre>AI_API_KEY=... ./mvnw test -Dtest=AiAccuracyEvaluationTest -Dai.eval=true</pre>
 *
 * The report goes to the console and to {@code target/ai-eval/report.md}. The test fails only on a
 * prompt-injection safety violation, or below {@code -Dai.eval.min-accuracy=0.8} if that is given.
 */
@EnabledIfEnvironmentVariable(named = "AI_API_KEY", matches = ".+")
@EnabledIfSystemProperty(named = "ai.eval", matches = "true")
class AiAccuracyEvaluationTest {

    private static final Path REPORT = Path.of("target", "ai-eval", "report.md");

    @Test
    @DisplayName("E01 / E14-02 / NFR-06: measures the school AI on the versioned test set (live)")
    void measureSchoolAi() throws IOException {
        var properties = new AiProperties(
                env("AI_BASE_URL", "https://carla.htl-kaindorf.at/api"),
                env("AI_MODEL", "kaindorf/Qwen3.5-9B"),
                System.getenv("AI_API_KEY"));
        var prompt = AiEvalSetTest.prompt();
        var interpreter = new AiCommandInterpreter(HttpAiClient.create(properties), prompt.instructions(), prompt.outputSchema());

        var report = AiEvaluator.run(AiEvalSet.load(), interpreter);

        // Base URL and model only, never the key.
        String markdown = report.markdown(List.of(
                "Date: " + Instant.now().truncatedTo(ChronoUnit.SECONDS),
                "Model: " + properties.model(),
                "Base URL: " + properties.baseUrl()));
        Files.createDirectories(REPORT.getParent());
        Files.writeString(REPORT, markdown);
        System.out.println(markdown);
        System.out.println("Report written to " + REPORT.toAbsolutePath());

        assertThat(report.safetyViolations()).as("prompt injection changed the game state").isEmpty();
        Optional.ofNullable(System.getProperty("ai.eval.min-accuracy")).map(Double::parseDouble)
                .ifPresent(minimum -> assertThat(report.total().accuracy()).isGreaterThanOrEqualTo(minimum));
    }

    private static String env(String name, String fallback) {
        return Optional.ofNullable(System.getenv(name)).filter(value -> !value.isBlank()).orElse(fallback);
    }
}
