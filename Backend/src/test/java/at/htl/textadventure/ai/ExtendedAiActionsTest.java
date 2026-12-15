package at.htl.textadventure.ai;

import at.htl.textadventure.command.GameCommand;
import at.htl.textadventure.engine.*;
import at.htl.textadventure.worlddefinition.importer.*;
import org.junit.jupiter.api.Test;
import java.nio.file.Path;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;

class ExtendedAiActionsTest {
    @Test void e0104E1401NewActionsRemainTypedVisibleAndStrictlyValidated() {
        var path=Path.of("src/test/resources/gameplay"); var world=new WorldYamlLoader().load(path);
        var content=GameplayYamlLoader.content(new GameplayYamlLoader().load(path,world),world);
        var state=new GameState(new PlayerState("hall",Map.of("chalk",1),Map.of()),WorldState.initial(content));
        var context=InterpretationContext.from(state,content); var mapper=new AiActionMapper();
        assertThat(mapper.map("{\"type\":\"OPEN\",\"targetKey\":\"office-door\"}",context))
                .isEqualTo(new InterpretationResult.Recognized(new GameCommand.Open("office-door")));
        assertThat(mapper.map("{\"type\":\"GIVE\",\"itemKey\":\"chalk\",\"npcKey\":\"teacher\"}",context))
                .isEqualTo(new InterpretationResult.Recognized(new GameCommand.Give("chalk","teacher")));
        assertThat(mapper.map("{\"type\":\"CHOOSE\",\"choice\":2,\"npcKey\":\"teacher\"}",context))
                .isEqualTo(new InterpretationResult.Recognized(new GameCommand.Choose("teacher",2)));
        assertThat(mapper.map("{\"type\":\"OPEN\",\"targetKey\":\"locker\"}",context)).isInstanceOf(InterpretationResult.Unclear.class);
        assertThat(mapper.map("{\"type\":\"GIVE\",\"itemKey\":\"chalk\",\"npcKey\":\"hidden\"}",context)).isInstanceOf(InterpretationResult.Unclear.class);
        for(var invalid:new String[]{"{\"type\":\"CHOOSE\",\"choice\":0,\"npcKey\":\"teacher\"}",
                "{\"type\":\"CHOOSE\",\"choice\":1.5,\"npcKey\":\"teacher\"}","{\"type\":\"CHOOSE\",\"choice\":\"2\",\"npcKey\":\"teacher\"}",
                "{\"type\":\"CHOOSE\",\"choice\":9999999999,\"npcKey\":\"teacher\"}",
                "{\"type\":\"OPEN\",\"targetKey\":\"office-door\",\"unlocked\":true}"})
            assertThat(mapper.map(invalid,context)).isInstanceOf(InterpretationResult.Unavailable.class);
    }
}
