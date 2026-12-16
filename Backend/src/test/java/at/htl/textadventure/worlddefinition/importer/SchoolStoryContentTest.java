package at.htl.textadventure.worlddefinition.importer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.nio.file.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
class SchoolStoryContentTest {
    @TempDir Path temp;
    @Test void e1205OnlyTheKnownRetiredDemoExitIsIgnoredInTheCampus() throws Exception {
        var source=Path.of("../Story/content-yaml");
        Files.copy(source.resolve("world.yaml"),temp.resolve("world.yaml"));
        var rooms=Files.readString(source.resolve("rooms.yaml")).replace("\r\n","\n");
        String old="fromTileKey: main-hall-1-0\n    direction: WEST\n    toTileKey: main-hall-0-0";
        assertThat(rooms).contains(old);
        Files.writeString(temp.resolve("rooms.yaml"),rooms.replace(old,old.replace("direction: WEST","direction: EAST")));
        assertThatThrownBy(() -> new WorldYamlLoader().load(temp)).isInstanceOf(ContentValidationException.class).hasMessageContaining("fromTileKey");
    }
    @ParameterizedTest
    @ValueSource(strings={"choice","container","quantity","hint","source","weekday","reference"})
    void e1205RejectsInvalidFinalStoryMechanicsBeforeAnyImport(String scenario) throws Exception {
        var path=Path.of("../Story/content-yaml");
        try(var files=Files.list(path)){for(var file:files.filter(p -> p.toString().endsWith(".yaml")).toList())Files.copy(file,temp.resolve(file.getFileName()));}
        String file,before,after;
        switch(scenario) {
            case "choice" -> {file="dialogs";before="hasItem: bunker-key";after="hasItem: missing";}
            case "container" -> {file="objects";before="containsItemKey: answer-key";after="containsItemKey: missing";}
            case "quantity" -> {file="recipes";before="resultQuantity: 1";after="resultQuantity: 0";}
            case "hint" -> {file="objects";before="untilObjectiveKey: find-answer-key-room";after="untilObjectiveKey: missing";}
            case "source" -> {file="objects";before="spawnsItemKey: coin";after="spawnsItemKey: missing";}
            case "weekday" -> {file="schedules";before="MONDAY";after="FUNDAY";}
            case "reference" -> {file="quests";before="targetKey: answer-key-room-lock";after="targetKey: missing-lock";}
            default -> throw new AssertionError(scenario);
        }
        var target=temp.resolve(file+".yaml");var text=Files.readString(target);assertThat(text).contains(before);Files.writeString(target,text.replace(before,after));
        assertThatThrownBy(() -> new GameplayYamlLoader().load(temp,new WorldYamlLoader().load(temp))).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void e1205FinalAuthoredContentLoadsWithoutChangingAnySource() throws Exception {
        var path=Path.of("../Story/content-yaml"); var source=new TreeMap<String,String>();
        try(var files=Files.list(path)) { for(var file:files.filter(p -> p.toString().endsWith(".yaml")).toList()) source.put(file.getFileName().toString(),Files.readString(file)); }
        var world=WorldStoryBindings.apply(new WorldYamlLoader().load(path),at.htl.textadventure.config.StoryIntegrationProperties.defaults());
        var definitions=new GameplayYamlLoader().load(path,world);
        assertThat(world.tiles()).hasSizeGreaterThanOrEqualTo(433);assertThat(world.rooms()).hasSizeGreaterThanOrEqualTo(145);
        assertThat(world.world().startTileKey()).isEqualTo("eg-hallway-29-20");
        var map=Files.readString(Path.of("../Story/map/Map.md"));
        var eg=map.split("## Erdgeschoss \\(EG\\)",2)[1].split("```text",2)[1].split("```",2)[0];
        var og=map.split("## Obergeschoss \\(OG\\)",2)[1].split("```text",2)[1].split("```",2)[0];
        var xHeader=eg.lines().filter(line -> line.contains("00 01 02 03")).findFirst().orElseThrow();
        var startRow=eg.lines().filter(line -> line.matches("^\\s*20\\s{2,}.*")).findFirst().orElseThrow();
        assertThat(startRow.charAt(xHeader.indexOf("00")+29*3)).isEqualTo('@');
        assertThat((eg+og).chars().filter(character -> character=='@').count()).isEqualTo(1);
        assertThat(world.rooms().stream().filter(room -> room.roomKey().equals("wv")).findFirst())
                .hasValueSatisfying(room -> {
                    assertThat(room.name()).isEqualTo("WU");
                    assertThat(room.description()).isEqualTo("WU - WU");
                });
        assertThat(world.tiles()).anyMatch(tile -> tile.tileKey().equals("wv-39-22") && tile.roomKey().equals("wv"));
        assertThat(definitions.npcs()).hasSizeGreaterThanOrEqualTo(9);assertThat(definitions.quests()).hasSizeGreaterThanOrEqualTo(1);assertThat(definitions.schedules()).hasSizeGreaterThanOrEqualTo(9);
        for(var entry:source.entrySet()) assertThat(Files.readString(path.resolve(entry.getKey()))).isEqualTo(entry.getValue());
        var seen=new HashSet<String>(); var queue=new ArrayDeque<String>(); queue.add(world.world().startTileKey());
        while(!queue.isEmpty()) { var tile=queue.remove(); if(!seen.add(tile)) continue;world.connections().stream().filter(c -> c.fromTileKey().equals(tile)).forEach(c -> queue.add(c.toTileKey())); }
        assertThat(seen).contains("og14-30-1","l-wl-38-3","bunker-44-2","cafe-31-19");
    }
}
