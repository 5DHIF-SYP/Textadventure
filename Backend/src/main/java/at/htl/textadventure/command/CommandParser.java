package at.htl.textadventure.command;

import at.htl.textadventure.domain.Direction;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class CommandParser {

    private static final Pattern PICK_SOMETHING_UP = Pattern.compile("pick (.+) up");
    private static final List<String> ARTICLES = List.of("the ", "a ", "an ", "my ");
    private static final List<String> MOVE_VERBS = List.of("go ", "move ", "walk ", "run ", "head ");
    /** Optional words between the verb and the direction; "to the" also covers "to the left". */
    private static final List<String> MOVE_FILLERS = List.of("to the ", "to ");

    private final List<Rule> rules = List.of(
            new Rule(List.of("look at ", "examine ", "inspect ", "x "), rest -> target(rest).map(GameCommand.LookAt::new)),
            new Rule(List.of("pick up ", "take ", "get ", "grab "), this::pickCommand),
            new Rule(List.of("put down ", "drop "), rest -> target(rest).map(GameCommand.Drop::new)),
            new Rule(List.of("pet "), rest -> target(rest).map(t -> new GameCommand.Interact(t,"PET"))),
            new Rule(List.of("interact with ","tamper with ","manipulate "), rest -> target(rest).map(t -> new GameCommand.Interact(t,"INTERACT"))),
            new Rule(List.of("buy "),this::buyCommand),
            new Rule(List.of("exchange ","trade "),this::exchangeCommand),
            new Rule(List.of("open "), rest -> target(rest).map(GameCommand.Open::new)),
            new Rule(List.of("give ", "hand over "), this::giveCommand),
            new Rule(List.of("answer ", "choose "), this::chooseCommand),
            new Rule(List.of("talk to ", "talk with ", "speak to ", "speak with ", "talk "),
                    rest -> target(rest).map(GameCommand.Talk::new)),
            new Rule(List.of("use "), this::useCommand),
            new Rule(List.of("combine "), this::combineCommand));

    public Optional<GameCommand> parse(String input) {
        if (!CommandText.isValid(input)) {
            return Optional.empty();
        }

        String normalized = input.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ")
                .replaceAll("[.!?]+$", "").trim();
        if (normalized.equals("look")) {
            return Optional.of(new GameCommand.Look());
        }

        return directionFor(normalized)
                .<GameCommand>map(GameCommand.Move::new)
                .or(() -> gameplayCommandFor(normalized));
    }

    /**
     * "n", "north", "go e", "move to the west", "walk left" (E01-03, E02-03). A movement verb may
     * come before any direction word, so "go e" works the same as "e" and "go east".
     */
    private Optional<Direction> directionFor(String input) {
        return directionWord(withoutPrefix(withoutPrefix(input, MOVE_VERBS), MOVE_FILLERS));
    }

    private static String withoutPrefix(String text, List<String> prefixes) {
        for (String prefix : prefixes) {
            if (text.startsWith(prefix)) {
                return text.substring(prefix.length());
            }
        }
        return text;
    }

    private static Optional<Direction> directionWord(String word) {
        return switch (word) {
            case "n", "north", "northward", "northwards", "up" -> Optional.of(Direction.NORTH);
            case "e", "east", "eastward", "eastwards", "right" -> Optional.of(Direction.EAST);
            case "s", "south", "southward", "southwards", "down" -> Optional.of(Direction.SOUTH);
            case "w", "west", "westward", "westwards", "left" -> Optional.of(Direction.WEST);
            default -> Optional.empty();
        };
    }

    /** Commands besides look and movement (E04, E05, E06, E13-11). */
    private Optional<GameCommand> gameplayCommandFor(String input) {
        return switch (input) {
            case "time", "show time", "what time is it" -> Optional.of(new GameCommand.Time());
            case "quests", "show quests", "active quests", "show active quests" -> Optional.of(new GameCommand.Quests());
            case "look around", "l" -> Optional.of(new GameCommand.Look());
            case "inventory", "inv", "i", "backpack", "show inventory", "show backpack",
                 "show my inventory", "show me my inventory", "show my backpack", "show me my backpack",
                 "what am i carrying" ->
                    Optional.of(new GameCommand.Inventory());
            case "help", "commands" -> Optional.of(new GameCommand.Help());
            default -> commandWithTarget(input);
        };
    }

    private Optional<GameCommand> commandWithTarget(String input) {
        Matcher pickUp = PICK_SOMETHING_UP.matcher(input);
        if (pickUp.matches()) {
            return pickCommand(pickUp.group(1));
        }
        // The extra space lets "talk to" match "talk to " with nothing after it.
        String padded = input + " ";
        for (Rule rule : rules) {
            for (String prefix : rule.prefixes()) {
                if (padded.startsWith(prefix)) {
                    return rule.build().apply(padded.substring(prefix.length()));
                }
            }
        }
        return Optional.empty();
    }

    /** "use chalk", "use chalk on blackboard", "use key with door". */
    private Optional<GameCommand> useCommand(String rest) {
        Optional<String[]> parts = splitOnce(rest, " on ", " with ");
        if (parts.isEmpty()) {
            return target(rest).map(item -> new GameCommand.UseItem(item, Optional.empty()));
        }
        Optional<String> item = target(parts.get()[0]);
        Optional<String> on = target(parts.get()[1]);
        if (item.isEmpty() || on.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new GameCommand.UseItem(item.get(), on));
    }

    /** "combine flashlight with battery", "combine flashlight and battery". */
    private Optional<GameCommand> combineCommand(String rest) {
        return splitOnce(rest, " with ", " and ").flatMap(parts -> {
            Optional<String> first = target(parts[0]);
            Optional<String> second = target(parts[1]);
            if (first.isEmpty() || second.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(new GameCommand.CombineItems(first.get(), second.get()));
        });
    }

    private record Quantity(String target,int amount) { }
    private Optional<Quantity> quantity(String raw) {
        String value=raw.trim();var match=Pattern.compile("([1-9][0-9]{0,8}) (.+)").matcher(value);
        if(match.matches()) return target(match.group(2)).map(t -> new Quantity(t,Integer.parseInt(match.group(1))));
        if(value.matches("[0-9].*")) return Optional.empty();
        return target(value).map(t -> new Quantity(t,1));
    }
    private Optional<GameCommand> pickCommand(String raw) { return quantity(raw).map(q -> new GameCommand.PickUp(q.target(),q.amount())); }
    private Optional<GameCommand> buyCommand(String raw) {
        return splitOnce(raw," from ").flatMap(parts -> quantity(parts[0]).flatMap(q -> target(parts[1]).map(n -> new GameCommand.Buy(q.target(),n,q.amount()))));
    }
    private Optional<GameCommand> exchangeCommand(String raw) {
        return splitOnce(raw," with ").flatMap(actor -> splitOnce(actor[0]," for ").flatMap(parts -> quantity(parts[0])
                .flatMap(q -> target(parts[1]).flatMap(t -> target(actor[1]).map(n -> new GameCommand.Exchange(q.target(),t,n,q.amount()))))));
    }
    private Optional<GameCommand> giveCommand(String rest) {
        return splitOnce(rest, " to ").flatMap(parts -> target(parts[0]).flatMap(item ->
                target(parts[1]).map(npc -> new GameCommand.Give(item, npc))));
    }
    private Optional<GameCommand> chooseCommand(String rest) {
        return splitOnce(rest," to "," with ").flatMap(parts -> {
            String number=parts[0].trim();
            if(!number.matches("[1-9][0-9]{0,8}")) return Optional.empty();
            return target(parts[1]).map(npc -> new GameCommand.Choose(npc,Integer.parseInt(number)));
        });
    }

    private static Optional<String[]> splitOnce(String text, String... separators) {
        for (String separator : separators) {
            int index = text.indexOf(separator);
            if (index >= 0) {
                return Optional.of(new String[] {text.substring(0, index), text.substring(index + separator.length())});
            }
        }
        return Optional.empty();
    }

    /** Removes leading articles; "the red chalk" becomes "red chalk", a lone "the" becomes nothing. */
    private static Optional<String> target(String text) {
        String result = text.trim() + " ";
        boolean changed = true;
        while (changed) {
            changed = false;
            for (String article : ARTICLES) {
                if (result.startsWith(article)) {
                    result = result.substring(article.length());
                    changed = true;
                }
            }
        }
        result = result.trim();
        return result.isEmpty() ? Optional.empty() : Optional.of(result);
    }

    private record Rule(List<String> prefixes, Function<String, Optional<GameCommand>> build) {
    }
}
