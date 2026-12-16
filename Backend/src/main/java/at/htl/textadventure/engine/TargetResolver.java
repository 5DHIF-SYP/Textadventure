package at.htl.textadventure.engine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Finds what the player means: "chalk", "the chalk" or the stable key {@code chalk}.
 *
 * <p>Order: exact key, then exact name, then names that contain all the words.
 * A reference that is the stable key of anything in the game is only matched by exact key, so it
 * never resolves to something else with a similar name.
 * Several equally good matches are reported as ambiguous instead of guessing (E01-07).
 */
public final class TargetResolver {
    private static final Pattern NPC_TITLE = Pattern.compile("(?i)^(?:mr|mrs|ms|miss|dr|prof)\\.?\\s+");

    private TargetResolver() {
    }

    public record Candidate<T>(String key, String name, T value) {
    }

    @SuppressWarnings("unused") // T keeps Found<T> type-safe in switch statements
    public sealed interface Resolution<T> permits Found, Ambiguous, NotFound {
    }

    public record Found<T>(T value) implements Resolution<T> {
    }

    public record Ambiguous<T>(List<String> names) implements Resolution<T> {
    }

    public record NotFound<T>() implements Resolution<T> {
    }

    /** Like {@link #resolve(String, List, Predicate)} without the check for stable keys elsewhere in the game. */
    public static <T> Resolution<T> resolve(String reference, List<Candidate<T>> candidates) {
        return resolve(reference, candidates, key -> false);
    }

    public static <T> Resolution<T> resolveNpc(String reference, List<Candidate<T>> candidates,
                                              Predicate<String> isStableKey) {
        var result = resolve(reference, candidates, isStableKey);
        if (!(result instanceof NotFound<?>) || isStableKey.test(reference)) return result;
        var title = NPC_TITLE.matcher(reference);
        return title.lookingAt() ? resolve(reference.substring(title.end()), candidates, isStableKey) : result;
    }

    public static <T> Resolution<T> resolve(String reference, List<Candidate<T>> candidates,
                                            Predicate<String> isStableKey) {
        Map<String, Candidate<T>> unique = new LinkedHashMap<>();
        for (Candidate<T> candidate : candidates) {
            unique.putIfAbsent(candidate.key(), candidate);
        }

        if (unique.containsKey(reference)) {
            return new Found<>(unique.get(reference).value());
        }
        if (isStableKey.test(reference)) {
            return new NotFound<>();
        }

        String wanted = normalize(reference);
        if (wanted.isEmpty()) {
            return new NotFound<>();
        }
        List<Candidate<T>> exact = new ArrayList<>();
        List<Candidate<T>> partial = new ArrayList<>();
        Set<String> wantedWords = new HashSet<>(Arrays.asList(wanted.split(" ")));
        for (Candidate<T> candidate : unique.values()) {
            String name = normalize(candidate.name());
            if (name.equals(wanted) || normalize(candidate.key()).equals(wanted)) {
                exact.add(candidate);
            } else if (new HashSet<>(Arrays.asList(name.split(" "))).containsAll(wantedWords)) {
                partial.add(candidate);
            }
        }
        return pick(exact.isEmpty() ? partial : exact);
    }

    private static <T> Resolution<T> pick(List<Candidate<T>> matches) {
        if (matches.isEmpty()) {
            return new NotFound<>();
        }
        if (matches.size() == 1) {
            return new Found<>(matches.getFirst().value());
        }
        return new Ambiguous<>(matches.stream().map(Candidate::name).toList());
    }

    /** Lower case, hyphens to spaces, single spaces, without leading "the", "a", "an". */
    static String normalize(String text) {
        String result = text.toLowerCase(Locale.ROOT).replace('-', ' ').replaceAll("\\s+", " ").trim();
        for (String article : List.of("the ", "a ", "an ")) {
            if (result.startsWith(article)) {
                result = result.substring(article.length());
            }
        }
        return java.util.Arrays.stream(result.split(" ")).map(w -> w.length()>3 && w.endsWith("s") && !w.endsWith("ss") ? w.substring(0,w.length()-1) : w).collect(java.util.stream.Collectors.joining(" "));
    }
}
