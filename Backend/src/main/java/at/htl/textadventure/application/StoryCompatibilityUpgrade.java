package at.htl.textadventure.application;

import at.htl.textadventure.persistence.*;
import at.htl.textadventure.worlddefinition.*;
import at.htl.textadventure.worlddefinition.importer.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import java.util.*;
import java.util.function.Function;

/** Explicit, archived demo-to-campus upgrade. All other unsafe removals retain the normal rejection. */
@Component
public class StoryCompatibilityUpgrade {
    private static final Set<String> DEMO_TILES=Set.of("main-hall-0-0","main-hall-1-0");
    // Keep archived players and definitions together even when new players spawn elsewhere.
    // Main Hall on the current map (25-21) and on earlier layouts (28-21, 29-24); the first one authored wins.
    private static final List<String> DEMO_RECOVERY_TILES=List.of("main-hall-25-21","main-hall-28-21","main-hall-29-24");
    private final GameplayStore store;private final JdbcTemplate jdbc;private final ObjectMapper json;
    public StoryCompatibilityUpgrade(GameplayStore store,JdbcTemplate jdbc,ObjectMapper json) { this.store=store;this.jdbc=jdbc;this.json=json; }
    public record Prepared(ImportedWorld world,GameplayDefinitions definitions,boolean relocate,String recovery) { }
    public Prepared prepare(ImportedWorld authored,GameplayDefinitions definitions) {
        String world=authored.world().worldKey();
        var archive=jdbc.query("SELECT map_snapshot::text,definitions::text FROM story_compatibility_archive WHERE world_key=?",
                (rs,row) -> new Archive(read(rs.getString(1),ImportedWorld.class),read(rs.getString(2),GameplayDefinitions.class)),world);
        boolean relocate=false;
        var walkable=authored.tiles().stream().filter(TileDefinition::walkable).map(TileDefinition::tileKey).collect(java.util.stream.Collectors.toSet());
        var recovery=DEMO_RECOVERY_TILES.stream().filter(walkable::contains).findFirst().orElse(null);
        if(archive.isEmpty()) {
            if(!world.equals("main-world") || recovery==null) return new Prepared(authored,definitions,false,null);
            var storedKeys=Set.copyOf(jdbc.queryForList("SELECT tile_key FROM tile_definition WHERE world_key=?",String.class,world));
            if(!storedKeys.equals(DEMO_TILES)) return new Prepared(authored,definitions,false,null);
            var old=new Archive(store.map(world),store.content(world));
            jdbc.update("INSERT INTO story_compatibility_archive(world_key,map_snapshot,definitions) VALUES (?,?::jsonb,?::jsonb)",world,write(old.world()),write(old.definitions()));
            archive=List.of(old);relocate=true;
        }
        var old=archive.getFirst();
        if(recovery==null) throw new ContentValidationException("rooms.yaml: archived demo players need Main Hall tile "+DEMO_RECOVERY_TILES.getFirst());
        var rooms=merge(authored.rooms(),old.world().rooms(),RoomDefinition::roomKey);
        var reserved=new ArrayList<TileDefinition>();int index=0;
        for(var tile:old.world().tiles()) reserved.add(new TileDefinition(world,tile.tileKey(),tile.roomKey(),Integer.MIN_VALUE+index++,Integer.MIN_VALUE,0,tile.description(),false));
        var tiles=merge(authored.tiles(),reserved,TileDefinition::tileKey);
        var edges=merge(authored.connections(),old.world().connections(),c -> c.fromTileKey()+":"+c.direction());
        var map=new ImportedWorld(authored.world(),rooms,tiles,edges,authored.gameTime(),authored.entityRefs());
        var legacyNpcs=old.definitions().npcs().stream().map(n -> new NpcDefinition(n.key(),n.name(),n.description(),Optional.of(recovery),n.dialogKey())).toList();
        var legacyObjects=old.definitions().objects().stream().map(o -> new ObjectDefinition(o.key(),o.name(),o.description(),recovery,o.lookText(),o.allowedInteractions(),o.requiredItemKey(),o.openedLookText(),o.behavior())).toList();
        var d=old.definitions();
        var schedules=d.schedules().stream().map(s -> new GameplayDefinitions.DailySchedule(s.key(),s.npcKey(),s.entries().stream()
                .map(e -> new GameplayDefinitions.ScheduleEntry(e.startTime(),e.endTime(),DEMO_TILES.contains(e.tileKey())?recovery:e.tileKey(),e.days(),e.activity())).toList())).toList();
        var combined=new GameplayDefinitions(merge(definitions.items(),d.items(),ItemDefinition::key),merge(definitions.objects(),legacyObjects,ObjectDefinition::key),
                merge(definitions.npcs(),legacyNpcs,NpcDefinition::key),merge(definitions.dialogs(),d.dialogs(),DialogDefinition::key),merge(definitions.recipes(),d.recipes(),RecipeDefinition::key),
                merge(definitions.quests(),d.quests(),GameplayDefinitions.QuestDefinition::key),merge(definitions.events(),d.events(),GameplayDefinitions.EventDefinition::key),
                merge(definitions.schedules(),schedules,GameplayDefinitions.DailySchedule::key),definitions.economy());
        return new Prepared(map,combined,relocate,recovery);
    }
    public void finish(Prepared prepared) { if(prepared.relocate()) store.relocateLegacyTiles(prepared.world().world().worldKey(),DEMO_TILES,prepared.recovery()); }
    private record Archive(ImportedWorld world,GameplayDefinitions definitions) { }
    private <T> List<T> merge(List<T> authored,List<T> archived,Function<T,String> key) {
        var result=new LinkedHashMap<String,T>();authored.forEach(v -> result.put(key.apply(v),v));archived.forEach(v -> result.putIfAbsent(key.apply(v),v));return List.copyOf(result.values());
    }
    private String write(Object value) { try{return json.writeValueAsString(value);}catch(com.fasterxml.jackson.core.JsonProcessingException e){throw new IllegalStateException("Cannot archive compatible saved definitions",e);} }
    private <T> T read(String value,Class<T> type) { try{return json.readValue(value,type);}catch(com.fasterxml.jackson.core.JsonProcessingException e){throw new IllegalStateException("Cannot restore compatible saved definitions",e);} }
}
