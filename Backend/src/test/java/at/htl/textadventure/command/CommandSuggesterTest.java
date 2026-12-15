package at.htl.textadventure.command;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandSuggesterTest {

    private final CommandSuggester suggester = new CommandSuggester(new CommandParser());

    @ParameterizedTest
    @CsvSource({
            "tkae chalk, take chalk",
            "opne door, open door",
            "gvie chalk to teacher, give chalk to teacher",
            "go nrth, go north",
            "so east, go east",
            "lok, look",
            "inventroy, inventory",
            "tlak to teacher, talk to teacher",
            "Combin flashlight with battery., combine flashlight with battery"})
    @DisplayName("E01-05: suggests the corrected command for a typo")
    void suggestsCorrectedCommand(String text, String expected) {
        var suggestion = suggester.suggest(text);

        assertEquals(Optional.of(new CommandSuggester.DidYouMean(expected)), suggestion);
        assertTrue(new CommandParser().parse(expected).isPresent());
    }

    @ParameterizedTest
    @CsvSource({
            "give chalk, command.usage.give",
            "go somewhere, command.usage.go",
            "open, command.usage.open",
            "talk, command.usage.talk",
            "combine chalk, command.usage.combine",
            "answer yes to teacher, command.usage.answer"})
    @DisplayName("E01-05: explains how a known verb is used when its form is wrong")
    void explainsVerbUsage(String text, String expectedKey) {
        assertEquals(Optional.of(new CommandSuggester.Usage(expectedKey)), suggester.suggest(text));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "I fly to the moon", "fly to the moon", "xyzzy", "sing a song"})
    @DisplayName("E01-06: gives no suggestion when nothing is close, so the generic hint is used")
    void noSuggestionForUnrelatedText(String text) {
        assertTrue(suggester.suggest(text).isEmpty());
    }

    @Test
    @DisplayName("NFR-06: overlong text gets no suggestion")
    void overlongTextHasNoSuggestion() {
        assertTrue(suggester.suggest("tkae " + "x".repeat(1000)).isEmpty());
    }

    @Test
    @DisplayName("a swap of two neighbouring letters counts as one typo")
    void transpositionIsOneEdit() {
        assertEquals(1, CommandSuggester.distance("tkae", "take"));
        assertEquals(1, CommandSuggester.distance("nrth", "north"));
        assertEquals(0, CommandSuggester.distance("go", "go"));
    }
}
