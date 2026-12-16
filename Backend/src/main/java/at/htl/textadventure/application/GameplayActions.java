package at.htl.textadventure.application;

import at.htl.textadventure.application.game.GameView;
import at.htl.textadventure.command.GameCommand;
import at.htl.textadventure.domain.QuestProgressRules;
import at.htl.textadventure.engine.*;
import at.htl.textadventure.persistence.GameplayStore;
import at.htl.textadventure.realtime.AfterCommitNotificationPublisher;
import at.htl.textadventure.worlddefinition.*;
import at.htl.textadventure.worlddefinition.GameplayDefinitions.*;
import at.htl.textadventure.worlddefinition.importer.GameplayYamlLoader;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.random.RandomGenerator;

/** Validates the complete transition before writes; runs inside the existing world transaction. */
@Service
@ConditionalOnProperty(name="app.world-content.path")
public class GameplayActions {
    private final GameplayStore store;
    private final AfterCommitNotificationPublisher notifications;
    private final RandomGenerator random;
    public GameplayActions(GameplayStore store, AfterCommitNotificationPublisher notifications) {
        this(store, notifications, new Random());
    }
    @org.springframework.beans.factory.annotation.Autowired
    public GameplayActions(GameplayStore store,AfterCommitNotificationPublisher notifications,RandomGenerator random) { this.store=store;this.notifications=notifications;this.random=random; }
    public record Presentation(CommandDetails details,List<EngineMessage> messages,GameState state) { }
    private static final class Effects {
        GameState state;
        final Set<String> started=new HashSet<>();
        Optional<QuestProgressRules.Delivery> delivery=Optional.empty();
        final List<EngineMessage> messages;
        final Map<String,GameplayStore.EventProgress> decisions;
        Effects(GameState state,List<EngineMessage> messages,Map<String,GameplayStore.EventProgress> decisions) {
            this.state=state;this.messages=new ArrayList<>(messages);this.decisions=new TreeMap<>(decisions);
        }
    }
    public Presentation accepted(at.htl.textadventure.persistence.PlayerState player,GameCommand command,
            GameState before,GameState after,List<EngineMessage> messages,GameView view) {
        var definitions=store.content(player.worldKey());var map=store.map(player.worldKey());var content=GameplayYamlLoader.content(definitions,map);
        boolean query=command instanceof GameCommand.Time || command instanceof GameCommand.Quests || command instanceof GameCommand.Look
                || command instanceof GameCommand.Inventory || command instanceof GameCommand.Help || command instanceof GameCommand.LookAt && before.equals(after);
        String npcRef=command instanceof GameCommand.Talk t?t.npc():command instanceof GameCommand.Choose c?c.npc():null;
        Optional<String> talked=npcRef==null?Optional.empty():resolveNpc(content,before,npcRef);
        String room=content.roomFor(after.player().tileKey()),oldRoom=content.roomFor(before.player().tileKey());
        var previous=store.quests(player.playerId());
        var oldDecisions=query || definitions.events().isEmpty()?Map.<String,GameplayStore.EventProgress>of():store.events(player.playerId());
        var effects=new Effects(after,messages,oldDecisions);
        if(command instanceof GameCommand.Give give) {
            var item=TargetResolver.resolve(give.item(),before.player().inventory().keySet().stream().map(content::item).flatMap(Optional::stream)
                    .map(i -> new TargetResolver.Candidate<>(i.key(),i.name(),i.key())).toList());
            var recipient=resolveNpc(content,before,give.npc());
            if(item instanceof TargetResolver.Found<String> found && recipient.isPresent()) effects.delivery=QuestProgressRules.delivery(definitions.quests(),previous,found.value(),recipient.get(),before.player().inventory());
        }
        if(!query) for(var event:definitions.events()) {
            boolean matches=switch(event.triggerType()) {
                case "ITEM_PICKED_UP" -> command instanceof GameCommand.PickUp && after.player().inventory().getOrDefault(event.targetKey(),0)>before.player().inventory().getOrDefault(event.targetKey(),0);
                case "INTERACT_WITH_NPC" -> talked.filter(event.targetKey()::equals).isPresent();
                case "ENTER_ROOM" -> !oldRoom.equals(room) && event.targetKey().equals(room);
                case "OBJECT_OPENED" -> !before.world().openedObjects().contains(event.targetKey()) && after.world().openedObjects().contains(event.targetKey());
                case "DIALOG_NODE_REACHED" -> talked.flatMap(content::npc).flatMap(NpcDefinition::dialogKey).filter(event.targetKey()::equals).isPresent()
                        && talked.map(n -> after.player().shownDialogNodes().get(n)).filter(event.nodeKey()::equals).isPresent();
                default -> false;
            };
            if(matches) apply(event,effects,content,definitions,previous,talked);
        }
        var progress=query?previous:QuestProgressRules.advance(definitions.quests(),previous,new QuestProgressRules.Evidence(
                effects.state.player().inventory(),!room.equals(oldRoom)?room:"",talked,effects.delivery,
                effects.state.player().story().facts(),effects.state.player().story().interactions(),effects.started));
        boolean changed=!previous.equals(progress);
        for(var quest:definitions.quests()) if(completed(quest.key(),previous,progress)) {
            effects.state=ItemGrants.apply(content,effects.state,quest.rewards());
            for(var reward:quest.rewards()) effects.messages.add(EngineMessage.of("engine.received-item",content.item(reward.itemKey()).orElseThrow().name(),Integer.toString(reward.amount())));
        }
        if(!query) for(var event:definitions.events()) if(event.triggerType().equals("QUEST_COMPLETED") && completed(event.targetKey(),previous,progress)) apply(event,effects,content,definitions,previous,talked);
        // No write occurs above. Rejected grants/transactions leave all progress and decisions intact.
        if(!query) { for(var line:store.pendingMessages(player.playerId())) effects.messages.add(EngineMessage.of("game.event.message",line));store.clearMessages(player.playerId()); }
        if(!oldDecisions.equals(effects.decisions)) store.saveEvents(player.playerId(),effects.decisions);
        if(changed) {
            store.saveQuests(player.playerId(),progress);
            for(var quest:definitions.quests()) if(progress.containsKey(quest.key()) && !progress.get(quest.key()).equals(previous.get(quest.key())))
                effects.messages.add(EngineMessage.of(progress.get(quest.key()).status().equals("COMPLETED")?"game.quest.completed":"game.quest.updated",quest.name()));
        }
        CommandDetails details=null;
        if(command instanceof GameCommand.Time) details=new CommandDetails.GameTimeResult(new CommandDetails.CalendarTime(view.gameTime().date(),view.gameTime().time()));
        else if(command instanceof GameCommand.Quests || changed) details=new CommandDetails.ActiveQuests(definitions.quests().stream()
                .filter(q -> progress.containsKey(q.key()) && progress.get(q.key()).status().equals("ACTIVE"))
                .map(q -> new CommandDetails.Quest(q.name(),q.objectives().stream().filter(o -> !progress.get(q.key()).completedObjectives().contains(o.key())).map(Objective::description).toList())).toList());
        if (changed || !before.equals(effects.state)) {
            var audience = store.audience(player.worldKey());
            if (!audience.isEmpty()) notifications.publishAfterCommit(audience);
        }
        return new Presentation(details,effects.messages,effects.state);
    }
    private boolean completed(String key,Map<String,QuestProgressRules.Progress> before,Map<String,QuestProgressRules.Progress> after) {
        return after.containsKey(key) && after.get(key).status().equals("COMPLETED") && (!before.containsKey(key) || !before.get(key).status().equals("COMPLETED"));
    }
    private Optional<String> resolveNpc(GameContent content,GameState state,String reference) {
        var result=TargetResolver.resolveNpc(reference,state.world().npcsOn(state.player().tileKey()).stream().map(content::npc).flatMap(Optional::stream)
                .map(n -> new TargetResolver.Candidate<>(n.key(),n.name(),n.key())).toList(),
                key -> content.npc(key).isPresent() || content.item(key).isPresent() || content.object(key).isPresent());
        return result instanceof TargetResolver.Found<String> found?Optional.of(found.value()):Optional.empty();
    }
    private void apply(EventDefinition event,Effects effects,GameContent content,GameplayDefinitions definitions,
            Map<String,QuestProgressRules.Progress> progress,Optional<String> talked) {
        var old=effects.decisions.getOrDefault(event.key(),new GameplayStore.EventProgress(0,0));
        if(event.oncePerSession() && old.evaluatedCount()>0) return;
        boolean fires=event.chancePercent()==100 || event.chancePercent()>0 && random.nextDouble(100)<event.chancePercent();
        effects.decisions.put(event.key(),new GameplayStore.EventProgress(Math.addExact(old.evaluatedCount(),1),Math.addExact(old.firedCount(),fires?1:0)));
        if(!fires) return;
        for(var action:event.actions()) switch(action.type()) {
            case "START_QUEST" -> { if(!progress.containsKey(action.objectKey())) effects.started.add(action.objectKey()); }
            case "SHOW_MESSAGE" -> effects.messages.add(EngineMessage.of("game.event.message",action.text()));
            case "GIVE_ITEM" -> {
                effects.state=ItemGrants.apply(content,effects.state,List.of(new ItemGrant(action.itemKey(),action.amount())));
                effects.messages.add(EngineMessage.of("engine.received-item",content.item(action.itemKey()).orElseThrow().name(),Integer.toString(action.amount())));
            }
            case "TAKE_ITEM" -> {
                if(effects.state.player().inventory().getOrDefault(action.itemKey(),0)<action.amount()) throw new ItemGrants.Rejected(RejectionCode.NOT_CARRIED);
                boolean questDelivery=definitions.quests().stream().flatMap(q -> q.objectives().stream()).anyMatch(o -> o.objectiveType().equals("HAND_OVER_ITEM") && o.targetKey().equals(action.itemKey()));
                if(questDelivery) {
                    var delivery=talked.flatMap(n -> QuestProgressRules.delivery(definitions.quests(),progress,action.itemKey(),n,effects.state.player().inventory()));
                    if(delivery.isEmpty() || delivery.get().amount()!=action.amount()) throw new ItemGrants.Rejected(RejectionCode.QUEST_NOT_READY);
                    effects.delivery=delivery;
                }
                var inventory=new TreeMap<>(effects.state.player().inventory());int left=inventory.get(action.itemKey())-action.amount();
                if(left==0)inventory.remove(action.itemKey());else inventory.put(action.itemKey(),left);
                effects.state=effects.state.withPlayer(effects.state.player().withInventory(inventory));
                effects.messages.add(EngineMessage.of("engine.give",content.item(action.itemKey()).orElseThrow().name(),talked.flatMap(content::npc).map(NpcDefinition::name).orElse("NPC"),Integer.toString(action.amount())));
            }
            case "OPEN_OBJECT" -> effects.state=effects.state.withWorld(effects.state.world().withOpenedObject(action.objectKey()));
            case "SPAWN_ITEM" -> {
                var items=new TreeMap<>(effects.state.world().itemsOn(action.tileKey()));items.merge(action.itemKey(),action.amount(),Math::addExact);
                effects.state=effects.state.withWorld(effects.state.world().withItemsOn(action.tileKey(),items));
            }
            default -> throw new IllegalStateException("Unvalidated event action");
        }
    }
}
