package at.htl.textadventure.config;

import at.htl.textadventure.ai.AiProperties;
import at.htl.textadventure.ai.DisabledAiClient;
import at.htl.textadventure.ai.HttpAiClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import at.htl.textadventure.ai.AiClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiConfigurationTest {

    private final AiConfiguration configuration = new AiConfiguration();

    @Test
    @DisplayName("E01-06 / E14-03: without AI_API_KEY the DisabledAiClient is used")
    void withoutKeyTheAiIsDisabled() {
        var client = configuration.aiClient(
                new AiProperties("https://carla.htl-kaindorf.at/api", "kaindorf/Qwen3.5-9B", ""));

        assertInstanceOf(DisabledAiClient.class, client);
        assertFalse(client.isConfigured());
    }

    @Test
    @DisplayName("E14-02 / E14-03: with base URL, model and key the school AI client is used")
    void withKeyTheSchoolAiIsUsed() {
        var client = configuration.aiClient(
                new AiProperties("https://carla.htl-kaindorf.at/api", "kaindorf/Qwen3.5-9B", "test-key-not-real"));

        assertInstanceOf(HttpAiClient.class, client);
        assertTrue(client.isConfigured());
    }

    @Test
    @DisplayName("E14-03: ai.* properties are bound and select the client inside Spring, without a database")
    void propertiesAreBoundInSpring() {
        var runner = new ApplicationContextRunner()
                .withUserConfiguration(AiConfiguration.class)
                .withPropertyValues("ai.base-url=https://carla.htl-kaindorf.at/api", "ai.model=kaindorf/Qwen3.5-9B");

        runner.withPropertyValues("ai.api-key=").run(context ->
                assertInstanceOf(DisabledAiClient.class, context.getBean(AiClient.class)));
        runner.withPropertyValues("ai.api-key=test-key-not-real").run(context -> {
            assertInstanceOf(HttpAiClient.class, context.getBean(AiClient.class));
            assertEquals("kaindorf/Qwen3.5-9B", context.getBean(AiProperties.class).model());
        });
    }
}
