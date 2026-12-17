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
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Versioned typed JSON snapshots, never exposed directly over HTTP or to AI. */
@Repository
@Transactional(propagation = Propagation.MANDATORY)
public class GameplayStore {
    private static final String VISIBLE_IDENTITY = """
            LEFT JOIN player_identity i ON i.id = p.player_id
            WHERE (i.id IS NULL OR (i.account_kind <> 'LEGACY' AND i.guest_retired_at IS NULL))
            """;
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
                                Set<String> seededItems, Set<String> seededNpcs, Set<String> openedObjects,Set<String> claimedObjects) {
        public WorldSnapshot(Map<String,Map<String,Integer>> items,Map<String,String> npcs,Set<String> itemsSeeded,Set<String> npcsSeeded,Set<String> opened) { this(items,npcs,itemsSeeded,npcsSeeded,opened,Set.of()); }
        public WorldSnapshot(Map<String,Map<String,Integer>> items,Map<String,String> npcs,Set<String> itemsSeeded,Set<String> npcsSeeded) {
            this(items,npcs,itemsSeeded,npcsSeeded,Set.of());
        }
        public WorldSnapshot { openedObjects = openedObjects == null ? Set.of() : Set.copyOf(openedObjects); claimedObjects=claimedObjects==null?Set.of():Set.copyOf(claimedObjects); }
    }
    public record Backpack(Map<String,Integer> inventory, Map<String,String> dialogNodes, Set<String> receivedDialogGrants, Map<String,String> shownDialogNodes,StoryProgress story) {
        public Backpack(Map<String,Integer> inventory,Map<String,String> nodes,Set<String> grants,Map<String,String> shown) { this(inventory,nodes,grants,shown,StoryProgress.empty()); }
        public Backpack(Map<String,Integer> inventory,Map<String,String> nodes,Set<String> grants) { this(inventory,nodes,grants,Map.of()); }
        public Backpack(Map<String,Integer> inventory,Map<String,String> nodes) { this(inventory,nodes,Set.of()); }
        public Backpack {
            receivedDialogGrants = receivedDialogGrants == null ? Set.of() : Set.copyOf(receivedDialogGrants);
            shownDialogNodes = shownDialogNodes == null ? Map.of() : Map.copyOf(shownDialogNodes);
            story=story==null?StoryProgress.empty():story;
        }
    }
    public record EventProgress(long evaluatedCount, long firedCount) { }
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
        var rooms = jdbc.query("SELECT * FROM room_definition WHERE world_key = ? ORDER BY room_key",
                (rs,row) -> new RoomDefinition(world,rs.getString("room_key"),rs.getString("name"),rs.getString("description")),world);
        var tiles = jdbc.query("SELECT * FROM tile_definition WHERE world_key = ? ORDER BY tile_key",
                (rs,row) -> new TileDefinition(world,rs.getString("tile_key"),rs.getString("room_key"),rs.getInt("x"),rs.getInt("y"),rs.getInt("z"),rs.getString("description"),rs.getBoolean("walkable")),world);
        return new ImportedWorld(definitions.findWorld(world).orElseThrow(),rooms,tiles,imports.connections(world),imports.gameTime(world));
    }
    public void synchronize(ImportedWorld world, GameplayDefinitions next) {
        GameplayYamlLoader.validate(next,world);
        var previous = jdbc.queryForList("SELECT definitions::text FROM gameplay_content WHERE world_key = ?",String.class,world.world().worldKey());
        var tiles=world.tiles().stream().map(TileDefinition::tileKey).collect(Collectors.toSet());
        if (!previous.isEmpty()) retain(read(previous.getFirst(),GameplayDefinitions.class),next,tiles);
        String key = world.world().worldKey();
        jdbc.update("INSERT INTO gameplay_content(world_key,definitions) VALUES (?,?::jsonb) ON CONFLICT(world_key) DO UPDATE SET definitions=EXCLUDED.definitions",key,write(next));
        var snapshots = jdbc.queryForList("SELECT snapshot::text FROM world_game_state WHERE world_key = ?",String.class,key);
        var old = snapshots.isEmpty() ? new WorldSnapshot(Map.of(),Map.of(),Set.of(),Set.of()) : read(snapshots.getFirst(),WorldSnapshot.class);
        var items = new TreeMap<String,Map<String,Integer>>(); old.itemsByTile().forEach((tile,values) -> items.put(tile,new TreeMap<>(values)));
        var npcs = new TreeMap<>(old.npcTileKeys());
        var seededItems = new TreeSet<>(old.seededItems()); var seededNpcs = new TreeSet<>(old.seededNpcs());
        for (var item : next.items()) if (seededItems.add(item.key())) item.initialTileKey().ifPresent(tile -> items.computeIfAbsent(tile,k -> new TreeMap<>()).put(item.key(),1));
        for (var npc : next.npcs()) if (seededNpcs.add(npc.key())) npc.initialTileKey().ifPresent(tile -> npcs.put(npc.key(),tile));
        jdbc.update("INSERT INTO world_game_state(world_key,snapshot) VALUES (?,?::jsonb) ON CONFLICT(world_key) DO UPDATE SET snapshot=EXCLUDED.snapshot",key,write(new WorldSnapshot(items,npcs,seededItems,seededNpcs,old.openedObjects(),old.claimedObjects())));
    }
    public void initialize(PlayerState player) {
        jdbc.update("INSERT INTO player_game_state(player_id,snapshot) VALUES (?,?::jsonb) ON CONFLICT(player_id) DO NOTHING",player.playerId(),write(new Backpack(Map.of(),Map.of())));
    }
    public GameState load(PlayerState player) {
        var backpack = read(jdbc.queryForObject("SELECT snapshot::text FROM player_game_state WHERE player_id = ?",String.class,player.playerId()),Backpack.class);
        var world = world(player.worldKey());
        // Player positions remain visible state; they are never collision obstacles.
        return new GameState(new at.htl.textadventure.engine.PlayerState(player.currentTileKey(),backpack.inventory(),backpack.dialogNodes(),backpack.receivedDialogGrants(),backpack.shownDialogNodes(),backpack.story()),
                new WorldState(world.itemsByTile(),world.npcTileKeys(),Set.of(),world.openedObjects(),world.claimedObjects()));
    }
    public void save(PlayerState previous, GameState before, GameState after) {
        if (!before.player().tileKey().equals(previous.currentTileKey())) throw new IllegalStateException("Mismatched position");
        players.savePosition(previous.playerId(),previous.worldKey(),after.player().tileKey(),previous.version());
        if (jdbc.update("UPDATE player_game_state SET snapshot = ?::jsonb WHERE player_id = ?",write(new Backpack(after.player().inventory(),after.player().dialogNodes(),after.player().receivedDialogGrants(),after.player().shownDialogNodes(),after.player().story())),previous.playerId()) != 1)
            throw new IllegalStateException("Missing saved player snapshot");
        var old = world(previous.worldKey());
        jdbc.update("UPDATE world_game_state SET snapshot = ?::jsonb WHERE world_key = ?",write(new WorldSnapshot(after.world().itemsByTile(),after.world().npcTileKeys(),old.seededItems(),old.seededNpcs(),after.world().openedObjects(),after.world().claimedObjects())),previous.worldKey());
    }
    public Set<UUID> audience(String world) {
        return Set.copyOf(jdbc.queryForList("SELECT p.player_id FROM player_state p " + VISIBLE_IDENTITY
                + " AND p.world_key = ?", UUID.class, world));
    }
    public List<String> visiblePlayerNames(String world,String tile,UUID current) {
        return jdbc.queryForList("SELECT p.display_name FROM player_state p " + VISIBLE_IDENTITY
                + " AND p.world_key=? AND p.current_tile_key=? AND p.player_id<>? ORDER BY p.display_name,p.player_id",
                String.class, world, tile, current);
    }

    public boolean lockActiveIdentity(UUID player) {
        return !jdbc.queryForList("""
                SELECT id FROM player_identity WHERE id = ? AND account_kind <> 'LEGACY' AND guest_retired_at IS NULL
                FOR SHARE
                """, UUID.class, player).isEmpty();
    }

    public List<String> retireGuests(Instant now) {
        jdbc.update("""
                UPDATE player_identity SET guest_retired_at = guest_expires_at
                WHERE guest_expires_at <= ? AND guest_retired_at IS NULL
                """, Timestamp.from(now));
        jdbc.update("""
                DELETE FROM player_session s USING player_identity i
                WHERE s.player_id = i.id AND i.guest_retired_at IS NOT NULL
                """);
        jdbc.update("""
                DELETE FROM player_identity i WHERE (i.guest_retired_at IS NOT NULL OR i.account_kind = 'LEGACY')
                AND NOT EXISTS (SELECT 1 FROM player_state p WHERE p.player_id = i.id)
                """);
        return jdbc.queryForList("""
                SELECT DISTINCT p.world_key FROM player_state p JOIN player_identity i ON i.id = p.player_id
                WHERE i.guest_retired_at IS NOT NULL OR i.account_kind = 'LEGACY' ORDER BY p.world_key
                """, String.class);
    }

    public boolean removeRetiredGuests(String world) {
        // A guest may have picked up the only copy of a shared item. Return the backpack to the room
        // before removing personal progress, in the same world transaction as the removal.
        record RetiredGuest(UUID id, String tile, String backpack) { }
        var guests = jdbc.query("""
                SELECT p.player_id, p.current_tile_key, g.snapshot::text
                FROM player_state p JOIN player_identity i ON i.id = p.player_id
                LEFT JOIN player_game_state g ON g.player_id = p.player_id
                WHERE p.world_key = ? AND (i.guest_retired_at IS NOT NULL OR i.account_kind = 'LEGACY')
                """, (rs, row) -> new RetiredGuest(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3)), world);
        if (guests.isEmpty()) return false;
        if (guests.stream().anyMatch(guest -> guest.backpack() != null)) {
            var before = worldState(world);
            var after = before;
            for (var guest : guests) {
                if (guest.backpack() == null) continue;
                var inventory = read(guest.backpack(), Backpack.class).inventory();
                if (inventory.isEmpty()) continue;
                var items = new TreeMap<>(after.itemsOn(guest.tile()));
                inventory.forEach((key, count) -> items.merge(key, count, Math::addExact));
                after = after.withItemsOn(guest.tile(), items);
            }
            if (!after.equals(before)) saveWorld(world, after);
        }
        for (var guest : guests) {
            jdbc.update("DELETE FROM player_event_inbox WHERE player_id = ?", guest.id());
            jdbc.update("DELETE FROM player_event_progress WHERE player_id = ?", guest.id());
            jdbc.update("DELETE FROM player_quest_progress WHERE player_id = ?", guest.id());
            jdbc.update("DELETE FROM player_game_state WHERE player_id = ?", guest.id());
            jdbc.update("DELETE FROM player_state WHERE player_id = ?", guest.id());
            jdbc.update("DELETE FROM player_identity WHERE id = ?", guest.id());
        }
        return true;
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
    public Map<String,EventProgress> events(UUID player) {
        var result = new TreeMap<String,EventProgress>();
        jdbc.query("SELECT event_key,evaluated_count,fired_count FROM player_event_progress WHERE player_id=?",rs -> {
            result.put(rs.getString(1),new EventProgress(rs.getLong(2),rs.getLong(3)));
        },player);
        return Map.copyOf(result);
    }
    public void saveEvents(UUID player,Map<String,EventProgress> progress) {
        progress.forEach((key,p) -> jdbc.update("INSERT INTO player_event_progress(player_id,event_key,evaluated_count,fired_count) VALUES (?,?,?,?) ON CONFLICT(player_id,event_key) DO UPDATE SET evaluated_count=EXCLUDED.evaluated_count,fired_count=EXCLUDED.fired_count",
                player,key,p.evaluatedCount(),p.firedCount()));
    }
    public WorldState worldState(String world) {
        var saved=world(world); return new WorldState(saved.itemsByTile(),saved.npcTileKeys(),Set.of(),saved.openedObjects(),saved.claimedObjects());
    }
    public void saveWorld(String world,WorldState state) {
        var old=world(world);
        jdbc.update("UPDATE world_game_state SET snapshot=?::jsonb WHERE world_key=?",write(new WorldSnapshot(state.itemsByTile(),state.npcTileKeys(),old.seededItems(),old.seededNpcs(),state.openedObjects(),state.claimedObjects())),world);
    }
    public Set<String> evaluatedWorldEvents(String world) {
        return Set.copyOf(jdbc.queryForList("SELECT event_key FROM world_event_progress WHERE world_key=?",String.class,world));
    }
    public void recordWorldEvent(String world,String event,boolean fired) {
        jdbc.update("INSERT INTO world_event_progress(world_key,event_key,fired) VALUES (?,?,?)",world,event,fired);
    }
    public void announce(String world,String event,String message) {
        jdbc.update("INSERT INTO player_event_inbox(player_id,event_key,message) "
                + "SELECT p.player_id,?,? FROM player_state p JOIN player_game_state s ON s.player_id=p.player_id "
                + VISIBLE_IDENTITY + " AND p.world_key=?", event, message, world);
    }
    public List<String> pendingMessages(UUID player) {
        return jdbc.queryForList("SELECT message FROM player_event_inbox WHERE player_id=? ORDER BY message_id",String.class,player);
    }
    public void clearMessages(UUID player) { jdbc.update("DELETE FROM player_event_inbox WHERE player_id=?",player); }
    public long coinPeriod(String world) { return jdbc.query("SELECT last_coin_period FROM world_story_clock WHERE world_key=?",(rs,row) -> rs.getLong(1),world).stream().findFirst().orElse(0L); }
    public void saveCoinPeriod(String world,long period) {
        jdbc.update("INSERT INTO world_story_clock(world_key,last_coin_period) VALUES (?,?) ON CONFLICT(world_key) DO UPDATE SET last_coin_period=EXCLUDED.last_coin_period",world,period);
    }
    public void relocateLegacyTiles(String world,Set<String> oldTiles,String destination) {
        var moves=new TreeMap<String,String>();oldTiles.forEach(tile -> moves.put(tile,destination));
        relocateTiles(world,moves);
    }
    /**
     * Moves every runtime reference from removed tiles to their replacement: player positions
     * (with a version bump so stale engine writes are detected), ground items (stacks merged) and
     * NPC positions. Inventories, quests, dialogue and event progress hold no tile keys.
     */
    public void relocateTiles(String world,Map<String,String> moves) {
        if(moves.isEmpty()) return;
        moves.forEach((from,to) -> jdbc.update("UPDATE player_state SET current_tile_key=?,version=version+1 WHERE world_key=? AND current_tile_key=?",to,world,from));
        var snapshots=jdbc.queryForList("SELECT snapshot::text FROM world_game_state WHERE world_key = ?",String.class,world);
        if(snapshots.isEmpty()) return;
        var saved=read(snapshots.getFirst(),WorldSnapshot.class);
        var items=new TreeMap<String,Map<String,Integer>>();
        saved.itemsByTile().forEach((tile,values) -> {
            var ground=items.computeIfAbsent(moves.getOrDefault(tile,tile),k -> new TreeMap<>());
            values.forEach((key,count) -> ground.merge(key,count,Math::addExact));
        });
        var npcs=new TreeMap<>(saved.npcTileKeys());npcs.replaceAll((npc,tile) -> moves.getOrDefault(tile,tile));
        jdbc.update("UPDATE world_game_state SET snapshot=?::jsonb WHERE world_key=?",write(new WorldSnapshot(items,npcs,saved.seededItems(),saved.seededNpcs(),saved.openedObjects(),saved.claimedObjects())),world);
    }
    private void retain(GameplayDefinitions old,GameplayDefinitions next,Set<String> tiles) {
        retained(old.items(),next.items(),at.htl.textadventure.worlddefinition.ItemDefinition::key);
        retained(old.objects(),next.objects(),at.htl.textadventure.worlddefinition.ObjectDefinition::key);
        retained(old.npcs(),next.npcs(),at.htl.textadventure.worlddefinition.NpcDefinition::key);
        retained(old.dialogs(),next.dialogs(),at.htl.textadventure.worlddefinition.DialogDefinition::key);
        retained(old.recipes(),next.recipes(),at.htl.textadventure.worlddefinition.RecipeDefinition::key);
        retained(old.quests(),next.quests(),GameplayDefinitions.QuestDefinition::key);
        retained(old.events(),next.events(),GameplayDefinitions.EventDefinition::key);
        retained(old.schedules(),next.schedules(),GameplayDefinitions.DailySchedule::key);
        if(!next.economy().values().entrySet().containsAll(old.economy().values().entrySet())) throw new ContentValidationException("Changing existing currency denominations requires an explicit migration");
        for (var quest : old.quests()) {
            var replacement = next.quests().stream().filter(q -> q.key().equals(quest.key())).findFirst().orElseThrow();
            if (!sameObjectives(replacement,quest) || !replacement.assignedByNpcKey().equals(quest.assignedByNpcKey()) || !replacement.rewards().equals(quest.rewards()) || replacement.eventAssigned()!=quest.eventAssigned())
                throw new ContentValidationException("Quest objective/assignment changes require an explicit progress migration: " + quest.key());
        }
        for (var dialog : old.dialogs()) {
            var replacement = next.dialogs().stream().filter(d -> d.key().equals(dialog.key())).findFirst().orElseThrow();
            retained(dialog.nodes(),replacement.nodes(),at.htl.textadventure.worlddefinition.DialogDefinition.Node::key);
            for (var node : dialog.nodes()) {
                var updated = replacement.node(node.key()).orElseThrow();
                if (!node.giveItems().isEmpty() && !node.giveItems().equals(updated.giveItems())) throw new ContentValidationException("Changing a stable dialogue gift requires an explicit progress migration: " + dialog.key() + "/" + node.key());
                for(int i=0;i<Math.min(node.choices().size(),updated.choices().size());i++) if(!node.choices().get(i).requiredItemKey().equals(updated.choices().get(i).requiredItemKey())) throw new ContentValidationException("Changing stable dialogue conditions requires a progress migration");
                if (updated.choices().size()<node.choices().size() || !node.choices().stream().map(at.htl.textadventure.worlddefinition.DialogDefinition.Choice::nextNodeKey).toList()
                        .equals(updated.choices().subList(0,node.choices().size()).stream().map(at.htl.textadventure.worlddefinition.DialogDefinition.Choice::nextNodeKey).toList()))
                    throw new ContentValidationException("Changing stable dialogue choices requires an explicit progress migration: " + dialog.key() + "/" + node.key());
            }
        }
        for (var event : old.events()) {
            var replacement=next.events().stream().filter(e -> e.key().equals(event.key())).findFirst().orElseThrow();
            if (!sameEventMechanics(event,replacement,tiles)) throw new ContentValidationException("Changing event mechanics requires an explicit progress migration: " + event.key());
        }
    }
    private boolean sameObjectives(GameplayDefinitions.QuestDefinition a,GameplayDefinitions.QuestDefinition b) {
        if(a.objectives().size()!=b.objectives().size()) return false;
        for(int i=0;i<a.objectives().size();i++) {
            var x=a.objectives().get(i); var y=b.objectives().get(i);
            if(!x.key().equals(y.key()) || !x.objectiveType().equals(y.objectiveType()) || !x.targetKey().equals(y.targetKey()) || x.requiredAmount()!=y.requiredAmount() || !x.recipientNpcKey().equals(y.recipientNpcKey())) return false;
        }
        return true;
    }
    // A tile that a map edit removed has been relocated; pointing the action at its replacement is not a mechanics change.
    private boolean sameEventMechanics(GameplayDefinitions.EventDefinition a,GameplayDefinitions.EventDefinition b,Set<String> tiles) {
        if(!Objects.equals(a.nodeKey(),b.nodeKey()) || !a.triggerType().equals(b.triggerType()) || !a.targetKey().equals(b.targetKey()) || a.chancePercent()!=b.chancePercent()
                || a.oncePerSession()!=b.oncePerSession() || a.actions().size()!=b.actions().size()) return false;
        for(int i=0;i<a.actions().size();i++) {
            var x=a.actions().get(i); var y=b.actions().get(i);
            if(!x.type().equals(y.type()) || !Objects.equals(x.itemKey(),y.itemKey()) || x.amount()!=y.amount()
                    || !Objects.equals(x.objectKey(),y.objectKey()) || !(Objects.equals(x.tileKey(),y.tileKey()) || x.tileKey()!=null && !tiles.contains(x.tileKey()))) return false;
        }
        return true;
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
