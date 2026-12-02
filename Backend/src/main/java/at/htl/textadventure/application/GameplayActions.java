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
    public GameplayActions(GameplayStore store,AfterCommitNotificationPublisher notifications) {
        this.store=store; this.notifications=notifications;
    }
    public record Presentation(CommandDetails details,List<EngineMessage> messages) { }
    public Presentation accepted(at.htl.textadventure.persistence.PlayerState player, GameCommand command,
            GameState before,GameState after,List<EngineMessage> messages,
            at.htl.textadventure.application.game.GameView view) {
        var definitions=store.content(player.worldKey());
        Optional<String> talked=Optional.empty();
        if(command instanceof GameCommand.Talk talk) {
            var candidates=definitions.npcs().stream().filter(n -> before.world().npcsOn(before.player().tileKey()).contains(n.key()))
                    .map(n -> new TargetResolver.Candidate<>(n.key(),n.name(),n.key())).toList();
            if(TargetResolver.resolve(talk.npc(),candidates) instanceof TargetResolver.Found<String> found) talked=Optional.of(found.value());
        }
        String room=store.map(player.worldKey()).tiles().stream().filter(t -> t.tileKey().equals(after.player().tileKey())).findFirst().orElseThrow().roomKey();
        var old=store.quests(player.playerId());
        var progress=QuestProgressRules.advance(definitions.quests(),old,after.player().inventory(),room,talked);
        var lines=new ArrayList<>(messages);
        boolean changed=!old.equals(progress);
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
        return new Presentation(details,lines);
    }
}
