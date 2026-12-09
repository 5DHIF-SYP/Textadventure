package at.htl.textadventure.command;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Finds a hint for text the parser did not understand, so that a player without the AI gets more
 * than "I do not understand that" (E01-05, E01-06). It never runs a command: a typo such as
 * "tkae chalk" or "go nrth" only yields the suggestion "take chalk" or "go north", and a known verb
 * used the wrong way ("give chalk") yields how that verb is used ("give &lt;item&gt; to &lt;person&gt;").
 */
public final class CommandSuggester {

    /** What the player could type instead. */
    public sealed interface Suggestion permits DidYouMean, Usage {
    }

    /** A corrected text that the parser understands. */
    public record DidYouMean(String text) implements Suggestion {
    }

    /** The verb is known, but not in this form; {@code messageKey} explains how to use it. */
    public record Usage(String messageKey) implements Suggestion {
    }

    /** First word of a command and the message key that explains its use. */
    private static final Map<String, String> VERB_USAGE = new LinkedHashMap<>();

    static {
        for (String verb : List.of("go", "move", "walk", "run", "head")) VERB_USAGE.put(verb, "command.usage.go");
        VERB_USAGE.put("look", "command.usage.look");
        for (String verb : List.of("examine", "inspect")) VERB_USAGE.put(verb, "command.usage.look");
        for (String verb : List.of("take", "get", "grab", "pick")) VERB_USAGE.put(verb, "command.usage.take");
        for (String verb : List.of("drop", "put")) VERB_USAGE.put(verb, "command.usage.drop");
        VERB_USAGE.put("open", "command.usage.open");
        for (String verb : List.of("give", "hand")) VERB_USAGE.put(verb, "command.usage.give");
        for (String verb : List.of("talk", "speak")) VERB_USAGE.put(verb, "command.usage.talk");
        for (String verb : List.of("answer", "choose")) VERB_USAGE.put(verb, "command.usage.answer");
        VERB_USAGE.put("use", "command.usage.use");
        VERB_USAGE.put("combine", "command.usage.combine");
    }

    /** Commands that are complete as one word. */
    private static final List<String> SINGLE_WORDS = List.of("look", "inventory", "backpack", "help", "commands",
            "time", "quests", "north", "east", "south", "west");

    private static final List<String> DIRECTIONS = List.of("north", "east", "south", "west");
    private static final Set<String> MOVE_VERBS = Set.of("go", "move", "walk", "run", "head");

    private final CommandParser parser;

    public CommandSuggester(CommandParser parser) {
        this.parser = parser;
    }

    public Optional<Suggestion> suggest(String input) {
        if (!CommandText.isValid(input)) {
            return Optional.empty();
        }
        String normalized = input.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ")
                .replaceAll("[.!?]+$", "").trim();
        List<String> words = new ArrayList<>(Arrays.asList(normalized.split(" ")));
        if (words.isEmpty() || words.getFirst().isEmpty()) {
            return Optional.empty();
        }

        List<String> firstWordChoices = new ArrayList<>(VERB_USAGE.keySet());
        if (words.size() == 1) {
            firstWordChoices.addAll(SINGLE_WORDS);
        }
        words.set(0, closest(words.getFirst(), firstWordChoices));
        if (words.size() >= 2 && MOVE_VERBS.contains(words.getFirst())) {
            words.set(words.size() - 1, closest(words.getLast(), DIRECTIONS));
        }

        String corrected = String.join(" ", words);
        if (!corrected.equals(normalized) && parser.parse(corrected).isPresent()) {
            return Optional.of(new DidYouMean(corrected));
        }
        return Optional.ofNullable(VERB_USAGE.get(words.getFirst())).map(Usage::new);
    }

    /** The word itself if it is known or nothing is close enough, else the nearest choice. */
    private static String closest(String word, List<String> choices) {
        if (word.length() < 2 || choices.contains(word)) {
            return word;
        }
        int allowed = word.length() <= 4 ? 1 : 2;
        String best = word;
        int bestDistance = allowed + 1;
        for (String choice : choices) {
            int distance = distance(word, choice);
            if (distance < bestDistance) {
                best = choice;
                bestDistance = distance;
            }
        }
        return best;
    }

    /** Edit distance where swapping two neighbouring letters ("tkae") counts as one typo. */
    static int distance(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) d[i][0] = i;
        for (int j = 0; j <= b.length(); j++) d[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
                }
            }
        }
        return d[a.length()][b.length()];
    }
}
