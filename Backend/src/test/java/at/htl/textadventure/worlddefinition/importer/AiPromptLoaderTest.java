package at.htl.textadventure.worlddefinition.importer;

import at.htl.textadventure.ai.*;
import at.htl.textadventure.command.GameCommand;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.List;
import static org.assertj.core.api.Assertions.*;

class AiPromptLoaderTest {
    @TempDir Path temp;
    @Test void e1205LoadsAuthoredSchemaAndSupportsTimeAndQuestQueries() {
        var prompt=new AiPromptLoader().load(Path.of("../Story/content-yaml"));
        assertThat(prompt.outputSchema()).contains("TIME","QUESTS");
        var context=new InterpretationContext("tile","description",List.of(),List.of(),List.of(),List.of());
        assertThat(new AiActionMapper().map("{\"type\":\"TIME\"}",context)).isEqualTo(new InterpretationResult.Recognized(new GameCommand.Time()));
        assertThat(new AiActionMapper().map("{\"type\":\"QUESTS\"}",context)).isEqualTo(new InterpretationResult.Recognized(new GameCommand.Quests()));
    }
    @Test void nfr06RejectsMissingAndDuplicateYaml() throws Exception {
        assertThatThrownBy(() -> new AiPromptLoader().load(temp)).isInstanceOf(ContentValidationException.class);
        Files.writeString(temp.resolve("actions.yaml"),"schemaVersion: 1\nschemaVersion: 1");
        assertThatThrownBy(() -> new AiPromptLoader().load(temp)).isInstanceOf(ContentValidationException.class);
    }
    @Test void nfr06CapsVisibleContextBeforeCallingProvider() throws Exception {
        var client=org.mockito.Mockito.mock(AiClient.class);
        org.mockito.Mockito.when(client.isConfigured()).thenReturn(true);
        var prompt=new AiPromptLoader().load(Path.of("../Story/content-yaml"));
        var interpreter=new AiCommandInterpreter(client,prompt.instructions(),prompt.outputSchema());
        var context=new InterpretationContext("tile","x".repeat(AiCommandInterpreter.MAX_CONTEXT_MESSAGE_LENGTH),List.of(),List.of(),List.of(),List.of());
        assertThat(interpreter.interpret("Please inspect around me",context)).isInstanceOf(InterpretationResult.Unavailable.class);
        org.mockito.Mockito.verify(client,org.mockito.Mockito.never()).complete(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.anyString());
    }
}
