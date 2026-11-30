package at.htl.textadventure.ai;

import at.htl.textadventure.command.CommandParser;

import java.util.Objects;

/**
 * Tries the deterministic {@link CommandParser} first and asks the AI only for text the parser
 * does not understand (E01-01). Common commands therefore work without the AI, quickly and for free.
 */
public final class ParserFirstInterpreter implements CommandInterpreter {

    private final CommandParser parser;
    private final CommandInterpreter fallback;

    public ParserFirstInterpreter(CommandParser parser, CommandInterpreter fallback) {
        this.parser = Objects.requireNonNull(parser, "parser must not be null");
        this.fallback = Objects.requireNonNull(fallback, "fallback must not be null");
    }

    @Override
    public InterpretationResult interpret(String playerText, InterpretationContext context) {
        return parser.parse(playerText)
                .<InterpretationResult>map(InterpretationResult.Recognized::new)
                .orElseGet(() -> fallback.interpret(playerText, context));
    }
}
