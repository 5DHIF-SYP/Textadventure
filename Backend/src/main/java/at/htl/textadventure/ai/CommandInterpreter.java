package at.htl.textadventure.ai;

/** Turns player text into a typed command candidate. The engine still validates every command. */
public interface CommandInterpreter {

    InterpretationResult interpret(String playerText, InterpretationContext context);
}
