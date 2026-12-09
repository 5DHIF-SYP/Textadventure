package at.htl.textadventure.application;

import at.htl.textadventure.domain.player.PlayerIdentity;
import at.htl.textadventure.persistence.*;
import at.htl.textadventure.worlddefinition.importer.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.stream.Collectors;

/** Definition-only synchronization; no game execution, automatic session spawn, or resets. */
@Service
public class WorldDefinitionSync {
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
        retained(imports.tileKeys(key), content.tiles().stream().map(TileDefinition::tileKey).collect(Collectors.toSet()), "tile");
        Set<Exit> exits = content.connections().stream().map(edge -> new Exit(edge.fromTileKey(), edge.direction().name())).collect(Collectors.toSet());
        for (var previous : imports.connections(key)) {
            if (!exits.contains(new Exit(previous.fromTileKey(), previous.direction().name()))) {
                throw unsafe("rooms.yaml: removed/renamed exit '" + previous.fromTileKey() + "' " + previous.direction());
            }
        }
        if (imports.gameTime(key).isPresent() && content.gameTime().isEmpty()) {
            throw unsafe("world.yaml: removing previously imported gameTime metadata is not supported");
        }
        definitions.upsertWorld(content.world());
        content.rooms().forEach(definitions::upsertRoom);
        content.tiles().forEach(definitions::upsertTile);
        content.connections().forEach(edge -> imports.upsertConnection(key, edge));
        content.gameTime().ifPresent(time -> imports.upsertGameTime(key, time));
        worlds.createIfAbsent(key);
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
