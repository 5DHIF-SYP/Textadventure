package at.htl.textadventure.application;

import at.htl.textadventure.domain.player.PlayerIdentity;
import at.htl.textadventure.persistence.*;
import at.htl.textadventure.worlddefinition.importer.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Definition-only synchronization; no game execution, automatic session spawn, or resets. */
@Service
public class WorldDefinitionSync {
    private static final Logger LOG = LoggerFactory.getLogger(WorldDefinitionSync.class);
    private final WorldDefinitionRepository definitions;
    private final SharedWorldRepository worlds;
    private final PlayerStateRepository players;
    private final WorldImportRepository imports;
    private final GameplayStore gameplay;
    private final StoryCompatibilityUpgrade compatibility;

    public WorldDefinitionSync(WorldDefinitionRepository definitions, SharedWorldRepository worlds,
                               PlayerStateRepository players, WorldImportRepository imports, GameplayStore gameplay,StoryCompatibilityUpgrade compatibility) {
        this.definitions = definitions;
        this.worlds = worlds;
        this.players = players;
        this.imports = imports;
        this.gameplay = gameplay;
        this.compatibility=compatibility;
    }

    @Transactional
    public void synchronizeGameplay(ImportedWorld content, at.htl.textadventure.worlddefinition.GameplayDefinitions definitions) {
        GameplayYamlLoader.validate(definitions, content);
        imports.lockImport();worlds.lockByKey(content.world().worldKey());
        var prepared=compatibility.prepare(content,definitions);
        GameplayYamlLoader.validate(prepared.definitions(),prepared.world());
        synchronize(prepared.world());
        gameplay.synchronize(prepared.world(), prepared.definitions());
        compatibility.finish(prepared);
    }

    @Transactional
    public void synchronize(ImportedWorld content) {
        WorldContentValidator.validate(content);
        imports.lockImport();
        String key = content.world().worldKey();
        var existingWorlds = imports.worldKeys();
        if (existingWorlds.stream().anyMatch(old -> !old.equals(key))) {
            throw unsafe("world.yaml: worldKey '" + key + "' does not match the existing single world " + existingWorlds);
        }
        // The advisory lock covers initial creation. Existing engines use this row lock.
        worlds.lockByKey(key);
        retained(imports.roomKeys(key), content.rooms().stream().map(RoomDefinition::roomKey).collect(Collectors.toSet()), "room");
        if (imports.gameTime(key).isPresent() && content.gameTime().isEmpty()) {
            throw unsafe("world.yaml: removing previously imported gameTime metadata is not supported");
        }
        // Map edits (Story/map/Map.md -> rooms.yaml) may move, add or drop tiles inside a room that
        // still exists. Runtime state on a dropped tile moves to the nearest tile of the same room,
        // so an existing database keeps every player, item and NPC without a reset.
        var moves = relocations(imports.tiles(key), content.tiles());
        Set<Exit> exits = content.connections().stream().map(edge -> new Exit(edge.fromTileKey(), edge.direction().name())).collect(Collectors.toSet());
        definitions.upsertWorld(content.world());
        content.rooms().forEach(definitions::upsertRoom);
        content.tiles().forEach(definitions::upsertTile);
        gameplay.relocateTiles(key, moves);
        for (var previous : imports.connections(key)) {
            if (!exits.contains(new Exit(previous.fromTileKey(), previous.direction().name()))) {
                imports.deleteConnection(key, previous.fromTileKey(), previous.direction());
            }
        }
        content.connections().forEach(edge -> imports.upsertConnection(key, edge));
        moves.keySet().forEach(tile -> imports.deleteTile(key, tile));
        moves.forEach((from, to) -> LOG.info("content.tile_relocated from={} to={}", from, to));
        content.gameTime().ifPresent(time -> imports.upsertGameTime(key, time));
        worlds.createIfAbsent(key);
    }

    /** Removed tile key -> nearest authored tile of the same room (same floor first, then distance, then key). */
    public static Map<String, String> relocations(List<TileDefinition> stored, List<TileDefinition> authored) {
        var authoredKeys = authored.stream().map(TileDefinition::tileKey).collect(Collectors.toSet());
        var moves = new TreeMap<String, String>();
        for (var old : stored) {
            if (authoredKeys.contains(old.tileKey())) continue;
            var target = authored.stream().filter(tile -> tile.roomKey().equals(old.roomKey()))
                    .min(Comparator.comparing((TileDefinition tile) -> !tile.walkable())
                            .thenComparingInt(tile -> Math.abs(tile.z() - old.z()))
                            .thenComparingInt(tile -> Math.abs(tile.x() - old.x()) + Math.abs(tile.y() - old.y()))
                            .thenComparing(TileDefinition::tileKey))
                    .orElseThrow(() -> unsafe("rooms.yaml: removed tile '" + old.tileKey() + "' has no remaining tile in room '" + old.roomKey() + "'"));
            moves.put(old.tileKey(), target.tileKey());
        }
        return moves;
    }

    /** Explicit future-engine entry point. Identity must already be resolved by trusted backend code. */
    @Transactional
    public PlayerState initializePlayer(String worldKey, PlayerIdentity player) {
        imports.lockImport();
        worlds.lockByKey(worldKey).orElseThrow(() -> new ContentValidationException("World must be imported before initializing a player"));
        var world = definitions.findWorld(worldKey).orElseThrow();
        var spawn = definitions.findTile(worldKey, world.startTileKey())
                .filter(TileDefinition::walkable)
                .orElseThrow(() -> new ContentValidationException("world.yaml: stored spawn is missing or not walkable"));
        return players.createIfAbsent(player.id(), worldKey, player.playerName(), spawn.tileKey());
    }

    private static void retained(Set<String> oldKeys, Set<String> newKeys, String type) {
        var removed = new java.util.TreeSet<>(oldKeys);
        removed.removeAll(newKeys);
        if (!removed.isEmpty()) {
            throw unsafe("rooms.yaml: removed/renamed " + type + " keys " + removed);
        }
    }

    private static ContentValidationException unsafe(String reason) {
        return new ContentValidationException(reason + ". Restore stable keys/definitions or supply an explicitly reviewed migration; no definitions or runtime state were reset.");
    }

    private record Exit(String tile, String direction) { }
}
