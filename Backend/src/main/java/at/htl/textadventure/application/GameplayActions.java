package at.htl.textadventure.application;

import at.htl.textadventure.command.GameCommand;
import at.htl.textadventure.domain.QuestProgressRules;
import at.htl.textadventure.engine.*;
import at.htl.textadventure.persistence.*;
import at.htl.textadventure.realtime.AfterCommitNotificationPublisher;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.stream.Collectors;

/** Runs only inside the command's world transaction, after successful engine validation. */
@Service
@ConditionalOnProperty(name="app.world-content.path")
public class GameplayActions {
    private final GameplayStore store;
    private final AfterCommitNotificationPublisher notifications;
    private final java.util.random.RandomGenerator random;
    public GameplayActions(GameplayStore store,AfterCommitNotificationPublisher notifications) {
        this(store,notifications,java.util.random.RandomGenerator.getDefault());
    }
    @org.springframework.beans.factory.annotation.Autowired
    public GameplayActions(GameplayStore store,AfterCommitNotificationPublisher notifications,java.util.random.RandomGenerator random) {
        this.store=store; this.notifications=notifications; this.random=random;
    }
    public record Presentation(CommandDetails details,List<EngineMessage> messages,GameState state) { }
    public Presentation accepted(at.htl.textadventure.persistence.PlayerState player, GameCommand command,
            GameState before,GameState after,List<EngineMessage> messages,
            at.htl.textadventure.application.game.GameView view) {
        var definitions=store.content(player.worldKey());
        var content=at.htl.textadventure.worlddefinition.importer.GameplayYamlLoader.content(definitions,store.map(player.worldKey()));
        boolean query=command instanceof GameCommand.Time || command instanceof GameCommand.Quests
                || command instanceof GameCommand.Look || command instanceof GameCommand.LookAt
                || command instanceof GameCommand.Inventory || command instanceof GameCommand.Help;
        Optional<String> talked=Optional.empty();
        String npcReference=command instanceof GameCommand.Talk talk ? talk.npc() : command instanceof GameCommand.Choose choice ? choice.npc() : null;
        if(npcReference!=null) {
            var candidates=definitions.npcs().stream().filter(n -> before.world().npcsOn(before.player().tileKey()).contains(n.key()))
                    .map(n -> new TargetResolver.Candidate<>(n.key(),n.name(),n.key())).toList();
            if(TargetResolver.resolve(npcReference,candidates) instanceof TargetResolver.Found<String> found) talked=Optional.of(found.value());
        }
        var map=store.map(player.worldKey());
        String afterTile=after.player().tileKey();
        String room=map.tiles().stream().filter(t -> t.tileKey().equals(afterTile)).findFirst().orElseThrow().roomKey();
        String oldRoom=map.tiles().stream().filter(t -> t.tileKey().equals(before.player().tileKey())).findFirst().orElseThrow().roomKey();
        var old=store.quests(player.playerId());
        Optional<QuestProgressRules.Delivery> delivery=Optional.empty();
        if(command instanceof GameCommand.Give give) {
            var item=TargetResolver.resolve(give.item(),content.items().stream().filter(i -> before.player().inventory().containsKey(i.key()))
                    .map(i -> new TargetResolver.Candidate<>(i.key(),i.name(),i.key())).toList());
            var npc=TargetResolver.resolve(give.npc(),definitions.npcs().stream().filter(n -> before.world().npcsOn(before.player().tileKey()).contains(n.key()))
                    .map(n -> new TargetResolver.Candidate<>(n.key(),n.name(),n.key())).toList());
            if(item instanceof TargetResolver.Found<String> i && npc instanceof TargetResolver.Found<String> n)
                delivery=QuestProgressRules.delivery(definitions.quests(),old,i.value(),n.value(),before.player().inventory());
        }
        var progress=query ? old : QuestProgressRules.advance(definitions.quests(),old,after.player().inventory(),
                !oldRoom.equals(room) ? room : "",talked,delivery);
        var lines=new ArrayList<>(messages);
        var engineAfter=after;
        boolean changed=!old.equals(progress);
        // Compute and validate every reward/action before the first write. A full backpack rejects
        // the entire command, leaving objective progress, inventory, and event decisions unchanged.
        for(var q:definitions.quests()) {
            var current=progress.get(q.key()); var previous=old.get(q.key());
            if(current!=null && current.status().equals("COMPLETED") && (previous==null || !previous.status().equals("COMPLETED"))) {
                after=ItemGrants.apply(content,after,q.rewards());
                for(var reward:q.rewards()) lines.add(EngineMessage.of("engine.received-item",content.item(reward.itemKey()).orElseThrow().name(),Integer.toString(reward.amount())));
            }
        }
        var decisions=query || definitions.events().isEmpty() ? Map.<String,GameplayStore.EventProgress>of() : store.events(player.playerId());
        var nextDecisions=new TreeMap<>(decisions);
        for(var event: query ? List.<at.htl.textadventure.worlddefinition.GameplayDefinitions.EventDefinition>of() : definitions.events()) {
            boolean matches=switch(event.triggerType()) {
                case "ITEM_PICKED_UP" -> command instanceof GameCommand.PickUp && engineAfter.player().inventory().getOrDefault(event.targetKey(),0)>before.player().inventory().getOrDefault(event.targetKey(),0);
                case "INTERACT_WITH_NPC" -> talked.filter(event.targetKey()::equals).isPresent();
                case "ENTER_ROOM" -> !oldRoom.equals(room) && event.targetKey().equals(room);
                case "OBJECT_OPENED" -> !before.world().openedObjects().contains(event.targetKey()) && engineAfter.world().openedObjects().contains(event.targetKey());
                case "QUEST_COMPLETED" -> progress.containsKey(event.targetKey()) && progress.get(event.targetKey()).status().equals("COMPLETED")
                        && (!old.containsKey(event.targetKey()) || !old.get(event.targetKey()).status().equals("COMPLETED"));
                default -> false;
            };
            var previous=decisions.getOrDefault(event.key(),new GameplayStore.EventProgress(0,0));
            if(!matches || (event.oncePerSession() && previous.evaluatedCount()>0)) continue;
            boolean fires=event.chancePercent()==100 || event.chancePercent()>0 && random.nextDouble(100)<event.chancePercent();
            nextDecisions.put(event.key(),new GameplayStore.EventProgress(Math.addExact(previous.evaluatedCount(),1),Math.addExact(previous.firedCount(),fires ? 1 : 0)));
            if(fires) for(var action:event.actions()) {
                switch(action.type()) {
                    case "SHOW_MESSAGE" -> lines.add(EngineMessage.of("game.event.message",action.text()));
                    case "GIVE_ITEM" -> {
                        after=ItemGrants.apply(content,after,List.of(new at.htl.textadventure.worlddefinition.GameplayDefinitions.ItemGrant(action.itemKey(),action.amount())));
                        lines.add(EngineMessage.of("engine.received-item",content.item(action.itemKey()).orElseThrow().name(),Integer.toString(action.amount())));
                    }
                    case "OPEN_OBJECT" -> after=after.withWorld(after.world().withOpenedObject(action.objectKey()));
                    case "SPAWN_ITEM" -> {
                        var items=new TreeMap<>(after.world().itemsOn(action.tileKey()));
                        items.merge(action.itemKey(),action.amount(),Math::addExact);
                        after=after.withWorld(after.world().withItemsOn(action.tileKey(),items));
                    }
                    default -> throw new IllegalStateException("Unvalidated event action");
                }
            }
        }
        if(!query) for(var message:store.pendingMessages(player.playerId())) lines.add(EngineMessage.of("game.event.message",message));
        if(!query) store.clearMessages(player.playerId());
        if(!decisions.equals(nextDecisions)) store.saveEvents(player.playerId(),nextDecisions);
        if(changed) {
            store.saveQuests(player.playerId(),progress);
            for(var q:definitions.quests()) {
                var previous=old.get(q.key()); var current=progress.get(q.key());
                if(current!=null && !current.equals(previous)) lines.add(EngineMessage.of(
                        current.status().equals("COMPLETED") ? "game.quest.completed" : "game.quest.updated",q.name()));
            }
        }
        CommandDetails details=null;
        if(command instanceof GameCommand.Time) {
            details=new CommandDetails.GameTimeResult(new CommandDetails.CalendarTime(view.gameTime().date(),view.gameTime().time()));
        } else if(command instanceof GameCommand.Quests || changed) {
            details=new CommandDetails.ActiveQuests(definitions.quests().stream()
                    .filter(q -> progress.containsKey(q.key()) && progress.get(q.key()).status().equals("ACTIVE"))
                    .map(q -> new CommandDetails.Quest(q.name(),q.objectives().stream()
                            .filter(o -> !progress.get(q.key()).completedObjectives().contains(o.key()))
                            .map(o -> o.description()).collect(Collectors.toList()))).toList());
        }
        if(changed || !before.equals(after)) notifications.publishAfterCommit(store.audience(player.worldKey()));
        return new Presentation(details,lines,after);
    }
}
