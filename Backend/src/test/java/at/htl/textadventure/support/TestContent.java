package at.htl.textadventure.support;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/** Fixed test-only YAML; never used as production content or packaged in app.jar. */
public final class TestContent {
    private TestContent() { }

    public static Path gameplay() {
        try {
            return Path.of(Objects.requireNonNull(TestContent.class.getResource("/content/gameplay/world.yaml"),
                    "Missing gameplay test fixture").toURI()).getParent();
        } catch (URISyntaxException invalid) {
            throw new IllegalStateException("Invalid gameplay test fixture URI", invalid);
        }
    }

    public static void copyWorldTo(Path directory) throws IOException {
        for (String file : new String[]{"world.yaml", "rooms.yaml"}) {
            Files.copy(gameplay().resolve(file), directory.resolve(file));
        }
    }
}
