package at.htl.textadventure.config;

import at.htl.textadventure.ai.AiClient;
import at.htl.textadventure.ai.AiProperties;
import at.htl.textadventure.ai.DisabledAiClient;
import at.htl.textadventure.ai.HttpAiClient;
import at.htl.textadventure.ai.CommandInterpreter;
import at.htl.textadventure.ai.AiCommandInterpreter;
import at.htl.textadventure.ai.InterpretationResult;
import at.htl.textadventure.worlddefinition.importer.AiPromptLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Chooses the AI client (E14-03): the school AI if {@code AI_BASE_URL}, {@code AI_MODEL} and
 * {@code AI_API_KEY} are all set, otherwise {@link DisabledAiClient}, so the game runs without AI.
 */
@Configuration
@EnableConfigurationProperties({AiProperties.class, WorldContentProperties.class})
public class AiConfiguration {

    private static final Logger log = LoggerFactory.getLogger(AiConfiguration.class);

    @Bean
    public AiClient aiClient(AiProperties properties) {
        if (!properties.isComplete()) {
            log.info("No AI configured (AI_API_KEY, AI_BASE_URL or AI_MODEL missing); running without AI");
            return new DisabledAiClient();
        }
        // Only URL and model, never the key.
        log.info("AI client: {} with model {}", properties.baseUrl(), properties.model());
        return HttpAiClient.create(properties);
    }

    @Bean
    public CommandInterpreter commandInterpreter(AiClient client,WorldContentProperties content) {
        if(!client.isConfigured() || content.path()==null)
            return (text,context) -> InterpretationResult.Unclear.withoutQuestion();
        var prompt=new AiPromptLoader().load(content.path());
        return new AiCommandInterpreter(client,prompt.instructions(),prompt.outputSchema());
    }
}
