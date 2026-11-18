package at.htl.textadventure.command;

public sealed interface GameCommand permits GameCommand.Look, GameCommand.Move {

    record Look() implements GameCommand {
    }

    record Move(Direction direction) implements GameCommand {
    }
}
