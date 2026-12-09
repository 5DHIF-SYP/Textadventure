package at.htl.textadventure.config;

import at.htl.textadventure.application.WorldDefinitionSync;
import at.htl.textadventure.worlddefinition.importer.ContentValidationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class WorldContentConfigurationTest {
    @TempDir Path directory;

    @Test
    @DisplayName("E12-05: absent path disables startup import without any implicit source or synchronization")
    void absentPathDisablesImport() {
        var sync = mock(WorldDefinitionSync.class);
        runner(sync).run(context -> {
            assertThat(context.getBean(WorldContentProperties.class).path()).isNull();
            context.getBean(ApplicationRunner.class).run(new DefaultApplicationArguments());
            verifyNoInteractions(sync);
        });
    }

    @Test
    @DisplayName("E12-05: an explicit external path is bound and the real authored slice is passed to synchronization")
    void bindsExternalDirectory() {
        var sync = mock(WorldDefinitionSync.class);
        Path source = Path.of("..", "Story", "content-yaml").toAbsolutePath().normalize();
        runner(sync).withPropertyValues("app.world-content.path=" + source.toString().replace('\\', '/')).run(context -> {
            assertThat(context.getBean(WorldContentProperties.class).path()).isEqualTo(source);
            context.getBean(ApplicationRunner.class).run(new DefaultApplicationArguments());
            verify(sync).synchronizeGameplay(argThat(content -> content.world().worldKey().equals("main-world") && content.tiles().size() == 433), any());
        });
    }

    @Test
    @DisplayName("E11-04/E12-05: configured missing content fails before synchronization, never silently disables import")
    void configuredMissingFilesFail() {
        var sync = mock(WorldDefinitionSync.class);
        runner(sync).withPropertyValues("app.world-content.path=" + directory.toString().replace('\\', '/')).run(context -> {
            assertThatThrownBy(() -> context.getBean(ApplicationRunner.class).run(new DefaultApplicationArguments()))
                    .isInstanceOf(ContentValidationException.class).hasMessageContaining("world.yaml");
            verifyNoInteractions(sync);
        });
    }

    private static ApplicationContextRunner runner(WorldDefinitionSync sync) {
        return new ApplicationContextRunner().withUserConfiguration(WorldContentConfiguration.class)
                .withBean(WorldDefinitionSync.class, () -> sync);
    }
}
