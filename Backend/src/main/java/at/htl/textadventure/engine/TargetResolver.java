package at.htl.textadventure.engine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Finds what the player means: "chalk", "the chalk" or the stable key {@code chalk}.
 *
 * <p>Order: exact key, then exact name, then names that contain all the words.
 * Several equally good matches are reported as ambiguous instead of guessing (E01-07).
 */
public final class TargetResolver {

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

    public static <T> Resolution<T> resolve(String reference, List<Candidate<T>> candidates) {
        Map<String, Candidate<T>> unique = new LinkedHashMap<>();
        for (Candidate<T> candidate : candidates) {
            unique.putIfAbsent(candidate.key(), candidate);
        }

        if (unique.containsKey(reference)) {
            return new Found<>(unique.get(reference).value());
        }

        String wanted = normalize(reference);
        if (wanted.isEmpty()) {
            return new NotFound<>();
        }
        List<Candidate<T>> exact = new ArrayList<>();
        List<Candidate<T>> partial = new ArrayList<>();
        Set<String> wantedWords = Set.of(wanted.split(" "));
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
        return result;
    }
}
