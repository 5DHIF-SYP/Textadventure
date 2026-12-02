package at.htl.textadventure.persistence;

import at.htl.textadventure.domain.Direction;
import at.htl.textadventure.engine.*;
import at.htl.textadventure.worlddefinition.GameplayDefinitions;
import at.htl.textadventure.worlddefinition.importer.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Versioned typed JSON snapshots, never exposed directly over HTTP or to AI. */
@Repository
@Transactional(propagation = Propagation.MANDATORY)
public class GameplayStore {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final PlayerStateRepository players;
    private final WorldDefinitionRepository definitions;
    private final WorldImportRepository imports;
    public GameplayStore(JdbcTemplate jdbc, ObjectMapper json, PlayerStateRepository players,
                         WorldDefinitionRepository definitions, WorldImportRepository imports) {
        this.jdbc=jdbc; this.json=json; this.players=players; this.definitions=definitions; this.imports=imports;
    }
    public record WorldSnapshot(Map<String,Map<String,Integer>> itemsByTile, Map<String,String> npcTileKeys,
                                Set<String> seededItems, Set<String> seededNpcs) { }
    public record Backpack(Map<String,Integer> inventory, Map<String,String> dialogNodes) { }
    public GameplayDefinitions content(String world) {
        return read(jdbc.queryForObject("SELECT definitions::text FROM gameplay_content WHERE world_key = ?",String.class,world), GameplayDefinitions.class);
    }
    public String availableWorld() {
        var worlds=jdbc.queryForList("SELECT world_key FROM gameplay_content ORDER BY world_key",String.class);
        if(worlds.size()!=1) throw new at.htl.textadventure.application.game.GameBoundaryException(
                at.htl.textadventure.application.game.GameBoundaryException.Reason.WORLD_UNAVAILABLE);
        return worlds.getFirst();
    }
    public ImportedWorld map(String world) {
        var rooms = jdbc.queryForList("SELECT room_key FROM room_definition WHERE world_key = ? ORDER BY room_key",String.class,world)
                .stream().map(key -> definitions.findRoom(world,key).orElseThrow()).toList();
        var tiles = jdbc.queryForList("SELECT tile_key FROM tile_definition WHERE world_key = ? ORDER BY tile_key",String.class,world)
                .stream().map(key -> definitions.findTile(world,key).orElseThrow()).toList();
        return new ImportedWorld(definitions.findWorld(world).orElseThrow(),rooms,tiles,imports.connections(world),imports.gameTime(world));
    }
    public void synchronize(ImportedWorld world, GameplayDefinitions next) {
        GameplayYamlLoader.validate(next,world);
        var previous = jdbc.queryForList("SELECT definitions::text FROM gameplay_content WHERE world_key = ?",String.class,world.world().worldKey());
        if (!previous.isEmpty()) retain(read(previous.getFirst(),GameplayDefinitions.class),next);
        String key = world.world().worldKey();
        jdbc.update("INSERT INTO gameplay_content(world_key,definitions) VALUES (?,?::jsonb) ON CONFLICT(world_key) DO UPDATE SET definitions=EXCLUDED.definitions",key,write(next));
        var snapshots = jdbc.queryForList("SELECT snapshot::text FROM world_game_state WHERE world_key = ?",String.class,key);
        var old = snapshots.isEmpty() ? new WorldSnapshot(Map.of(),Map.of(),Set.of(),Set.of()) : read(snapshots.getFirst(),WorldSnapshot.class);
        var items = new TreeMap<String,Map<String,Integer>>(); old.itemsByTile().forEach((tile,values) -> items.put(tile,new TreeMap<>(values)));
        var npcs = new TreeMap<>(old.npcTileKeys());
        var seededItems = new TreeSet<>(old.seededItems()); var seededNpcs = new TreeSet<>(old.seededNpcs());
        for (var item : next.items()) if (seededItems.add(item.key())) item.initialTileKey().ifPresent(tile -> items.computeIfAbsent(tile,k -> new TreeMap<>()).put(item.key(),1));
        for (var npc : next.npcs()) if (seededNpcs.add(npc.key())) npc.initialTileKey().ifPresent(tile -> npcs.put(npc.key(),tile));
        jdbc.update("INSERT INTO world_game_state(world_key,snapshot) VALUES (?,?::jsonb) ON CONFLICT(world_key) DO UPDATE SET snapshot=EXCLUDED.snapshot",key,write(new WorldSnapshot(items,npcs,seededItems,seededNpcs)));
    }
    public void initialize(PlayerState player) {
        jdbc.update("INSERT INTO player_game_state(player_id,snapshot) VALUES (?,?::jsonb) ON CONFLICT(player_id) DO NOTHING",player.playerId(),write(new Backpack(Map.of(),Map.of())));
    }
    public GameState load(PlayerState player) {
        var backpack = read(jdbc.queryForObject("SELECT snapshot::text FROM player_game_state WHERE player_id = ?",String.class,player.playerId()),Backpack.class);
        var world = world(player.worldKey());
        var occupied = Set.copyOf(jdbc.queryForList("SELECT current_tile_key FROM player_state WHERE world_key = ? AND player_id <> ?",String.class,player.worldKey(),player.playerId()));
        return new GameState(new at.htl.textadventure.engine.PlayerState(player.currentTileKey(),backpack.inventory(),backpack.dialogNodes()),
                new WorldState(world.itemsByTile(),world.npcTileKeys(),occupied));
    }
    public void save(PlayerState previous, GameState before, GameState after) {
        if (!before.player().tileKey().equals(previous.currentTileKey())) throw new IllegalStateException("Mismatched position");
        players.savePosition(previous.playerId(),previous.worldKey(),after.player().tileKey(),previous.version());
        if (jdbc.update("UPDATE player_game_state SET snapshot = ?::jsonb WHERE player_id = ?",write(new Backpack(after.player().inventory(),after.player().dialogNodes())),previous.playerId()) != 1)
            throw new IllegalStateException("Missing saved player snapshot");
        var old = world(previous.worldKey());
        jdbc.update("UPDATE world_game_state SET snapshot = ?::jsonb WHERE world_key = ?",write(new WorldSnapshot(after.world().itemsByTile(),after.world().npcTileKeys(),old.seededItems(),old.seededNpcs())),previous.worldKey());
    }
    public Set<UUID> audience(String world) {
        return Set.copyOf(jdbc.queryForList("SELECT player_id FROM player_state WHERE world_key = ?",UUID.class,world));
    }
    public List<String> visiblePlayerNames(String world,String tile,UUID current) {
        return jdbc.queryForList("SELECT display_name FROM player_state WHERE world_key=? AND current_tile_key=? AND player_id<>? ORDER BY display_name,player_id",String.class,world,tile,current);
    }
    public Map<String,at.htl.textadventure.domain.QuestProgressRules.Progress> quests(UUID player) {
        var result=new TreeMap<String,at.htl.textadventure.domain.QuestProgressRules.Progress>();
        jdbc.query("SELECT quest_key,status,completed_objectives::text FROM player_quest_progress WHERE player_id = ? ORDER BY quest_key",rs -> {
            var values=read(rs.getString(3),String[].class);
            result.put(rs.getString(1),new at.htl.textadventure.domain.QuestProgressRules.Progress(rs.getString(2),Set.of(values)));
        },player);
        return Map.copyOf(result);
    }
    public void saveQuests(UUID player,Map<String,at.htl.textadventure.domain.QuestProgressRules.Progress> progress) {
        progress.forEach((key,p) -> jdbc.update("INSERT INTO player_quest_progress(player_id,quest_key,status,completed_objectives) VALUES (?,?,?,?::jsonb) ON CONFLICT(player_id,quest_key) DO UPDATE SET status=EXCLUDED.status,completed_objectives=EXCLUDED.completed_objectives",player,key,p.status(),write(new TreeSet<>(p.completedObjectives()))));
    }
    private WorldSnapshot world(String world) {
        return read(jdbc.queryForObject("SELECT snapshot::text FROM world_game_state WHERE world_key = ?",String.class,world),WorldSnapshot.class);
    }
    private void retain(GameplayDefinitions old,GameplayDefinitions next) {
        retained(old.items(),next.items(),at.htl.textadventure.worlddefinition.ItemDefinition::key);
        retained(old.objects(),next.objects(),at.htl.textadventure.worlddefinition.ObjectDefinition::key);
        retained(old.npcs(),next.npcs(),at.htl.textadventure.worlddefinition.NpcDefinition::key);
        retained(old.dialogs(),next.dialogs(),at.htl.textadventure.worlddefinition.DialogDefinition::key);
        retained(old.recipes(),next.recipes(),at.htl.textadventure.worlddefinition.RecipeDefinition::key);
        retained(old.quests(),next.quests(),GameplayDefinitions.QuestDefinition::key);
        for (var quest : old.quests()) {
            var replacement = next.quests().stream().filter(q -> q.key().equals(quest.key())).findFirst().orElseThrow();
            if (!replacement.objectives().equals(quest.objectives()) || !replacement.assignedByNpcKey().equals(quest.assignedByNpcKey()))
                throw new ContentValidationException("Quest objective/assignment changes require an explicit progress migration: " + quest.key());
        }
        for (var dialog : old.dialogs()) {
            var replacement = next.dialogs().stream().filter(d -> d.key().equals(dialog.key())).findFirst().orElseThrow();
            retained(dialog.nodes(),replacement.nodes(),at.htl.textadventure.worlddefinition.DialogDefinition.Node::key);
        }
    }
    private <T> void retained(List<T> old,List<T> next,Function<T,String> key) {
        var keys = next.stream().map(key).collect(Collectors.toSet());
        if (old.stream().map(key).anyMatch(k -> !keys.contains(k))) throw new ContentValidationException("Removed/renamed gameplay identities require an explicit migration");
    }
    private String write(Object value) {
        try { return json.writeValueAsString(value); } catch (JsonProcessingException e) { throw new IllegalStateException("Cannot encode saved game",e); }
    }
    private <T> T read(String value,Class<T> type) {
        try { return json.readValue(value,type); } catch (JsonProcessingException e) { throw new IllegalStateException("Cannot restore saved game",e); }
    }
}
