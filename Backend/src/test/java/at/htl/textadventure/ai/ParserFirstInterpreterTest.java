package at.htl.textadventure.ai;

import at.htl.textadventure.command.CommandParser;
import at.htl.textadventure.command.GameCommand;
import at.htl.textadventure.domain.Direction;
import at.htl.textadventure.engine.TestWorld;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ParserFirstInterpreterTest {

    private static final InterpretationContext HALL = InterpretationContext.from(TestWorld.start(), TestWorld.CONTENT);

    private static ParserFirstInterpreter interpreter(AiClient client) {
        return new ParserFirstInterpreter(new CommandParser(), new AiCommandInterpreter(
                client, AiCommandInterpreterTest.INSTRUCTIONS, AiCommandInterpreterTest.SCHEMA));
    }

    @Test
    @DisplayName("E01-01: text the parser understands does not call the AI")
    void parserHitDoesNotCallAi() {
        FakeAiClient client = FakeAiClient.answering("{\"type\":\"MOVE\",\"direction\":\"SOUTH\"}");

        assertEquals(new InterpretationResult.Recognized(new GameCommand.Move(Direction.NORTH)),
                interpreter(client).interpret("go north", HALL));
        assertEquals(new InterpretationResult.Recognized(new GameCommand.Inventory()),
                interpreter(client).interpret("What am I carrying?", HALL));
        assertEquals(0, client.calls());
    }

    @Test
    @DisplayName("E01-01 / E01-02: text the parser does not know goes to the AI")
    void parserMissAsksAi() {
        FakeAiClient client = FakeAiClient.answering("{\"type\":\"INVENTORY\"}");

        assertEquals(new InterpretationResult.Recognized(new GameCommand.Inventory()),
                interpreter(client).interpret("zeig mir meinen Rucksack", HALL));
        assertEquals(1, client.calls());
    }

    @Test
    @DisplayName("E01-06: without AI the parser still works and unknown text stays an unknown command")
    void worksWithoutAi() {
        ParserFirstInterpreter interpreter = interpreter(new DisabledAiClient());

        assertEquals(new InterpretationResult.Recognized(new GameCommand.Look()), interpreter.interpret("look", HALL));
        assertEquals(InterpretationResult.Unclear.withoutQuestion(), interpreter.interpret("zeig mir meinen Rucksack", HALL));
    }
}
