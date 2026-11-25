package at.htl.textadventure.engine;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.text.MessageFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EngineMessagesTest {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\d+)}");

    @Test
    @DisplayName("E13-02 / NFR-10: every engine text exists in messages.properties with the right placeholders")
    void everyEngineMessageKeyHasEnglishText() throws IOException {
        Properties messages = load();

        for (Map.Entry<String, Integer> entry : MessageKeys.all().entrySet()) {
            String text = messages.getProperty(entry.getKey());
            assertTrue(text != null && !text.isBlank(), "Missing text for message key " + entry.getKey());
            assertEquals(entry.getValue().intValue(), highestPlaceholder(text) + 1,
                    "Wrong number of placeholders in " + entry.getKey());
            // MessageFormat treats a single apostrophe as a quote and would swallow text.
            assertFalse(text.contains("'"), "Do not use apostrophes in " + entry.getKey());

            Object[] args = new Object[entry.getValue()];
            for (int i = 0; i < args.length; i++) {
                args[i] = "ARG" + i;
            }
            String rendered = new MessageFormat(text, Locale.ENGLISH).format(args);
            for (Object arg : args) {
                assertTrue(rendered.contains((String) arg), entry.getKey() + " does not show " + arg);
            }
        }
    }

    private static int highestPlaceholder(String text) {
        int highest = -1;
        Matcher matcher = PLACEHOLDER.matcher(text);
        while (matcher.find()) {
            highest = Math.max(highest, Integer.parseInt(matcher.group(1)));
        }
        return highest;
    }

    private Properties load() throws IOException {
        var messages = new Properties();
        try (InputStream in = getClass().getResourceAsStream("/messages.properties")) {
            assertNotNull(in, "messages.properties must be on the classpath");
            messages.load(in);
        }
        return messages;
    }
}
