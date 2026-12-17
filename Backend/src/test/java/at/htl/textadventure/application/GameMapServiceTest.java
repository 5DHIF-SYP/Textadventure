package at.htl.textadventure.application;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GameMapServiceTest {
    @TempDir Path temp;

    @Test
    void loadsBothFloorDiagramsFromCurrentStoryMap() {
        var service = new GameMapService("../Story/map/Map.md");

        var eg = service.map("eg");
        var og = service.map("og");

        assertThat(eg.floor()).isEqualTo("eg");
        assertThat(eg.content()).contains("00 01 02", "EP31", "EP32", "│WU");
        var rows = eg.content().lines().filter(line -> line.matches("^ {1,2}\\d{1,2}( .*)?$"))
                .mapToInt(line -> Integer.parseInt(line.substring(0, 3).trim())).toArray();
        assertThat(rows).containsExactly(java.util.stream.IntStream.range(0, 37).toArray());
        assertThat(og.floor()).isEqualTo("og");
        assertThat(og.content()).contains("OG32", "EDV5");
    }

    @Test
    void readsEditedFileOnNextRequestAndRejectsBadFloorOrMalformedSection() throws Exception {
        Path map = temp.resolve("Map.md");
        Files.writeString(map, "## Erdgeschoss (EG)\n\n```text\nfirst edit\n```\n"
                + "## Obergeschoss (OG)\n\n```text\nupper\n```\n");
        var service = new GameMapService(map.toString());

        assertThat(service.map("EG").content().stripTrailing()).isEqualTo("first edit");
        Files.writeString(map, "## Erdgeschoss (EG)\n\n```text\nsecond edit\n```\n"
                + "## Obergeschoss (OG)\n\n```text\nupper\n```\n");
        assertThat(service.map("eg").content().stripTrailing()).isEqualTo("second edit");
        assertThatThrownBy(() -> service.map("basement"))
                .isInstanceOf(ResponseStatusException.class);

        Files.writeString(map, "## Erdgeschoss (EG)\n\n```text\nfirst\n```\n"
                + "## Erdgeschoss (EG)\n\n```text\nsecond\n```\n");
        assertThatThrownBy(() -> service.map("eg"))
                .isInstanceOf(ResponseStatusException.class);
    }
}
