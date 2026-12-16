package at.htl.textadventure.engine;

import at.htl.textadventure.command.*;
import at.htl.textadventure.ai.*;
import at.htl.textadventure.config.StoryIntegrationProperties;
import at.htl.textadventure.worlddefinition.GameContent;
import at.htl.textadventure.worlddefinition.importer.*;
import org.junit.jupiter.api.Test;
import java.nio.file.Path;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class SchoolStoryRulesTest {
    private final GameContent content=load();
    private static GameContent load(){var path=Path.of("../Story/content-yaml");var world=WorldStoryBindings.apply(new WorldYamlLoader().load(path),StoryIntegrationProperties.defaults());return GameplayYamlLoader.content(new GameplayYamlLoader().load(path,world),world);}
    private GameState start(Map<String,Integer> inventory){return new GameState(new PlayerState("cafe-31-19",inventory,Map.of()),WorldState.initial(content));}
    private void rejected(Runnable action){assertThatThrownBy(action::run).isInstanceOf(ItemGrants.Rejected.class);}

    @Test void e0406E1004ContainerRequiresItsToolAndCanBeClaimedByOnlyOnePlayer() {
        var engine=new DefaultGameEngine(content);var empty=start(Map.of()).withPlayer(PlayerState.startingAt("l-wl-38-3"));
        var command=new GameCommand.UseItem("repaired-ladder",Optional.of("top-shelf"));
        assertThat(engine.execute(new EngineRequest(empty,command))).isInstanceOf(EngineResult.Rejected.class);
        var ready=empty.withPlayer(empty.player().withInventory(Map.of("repaired-ladder",1)));
        var claimed=((EngineResult.Accepted)engine.execute(new EngineRequest(ready,command))).updatedState();
        assertThat(claimed.player().inventory()).containsEntry("answer-key",1);assertThat(claimed.world().claimedObjects()).containsExactly("top-shelf");
        var other=ready.withWorld(claimed.world());
        assertThat(engine.execute(new EngineRequest(other,command))).isInstanceOf(EngineResult.Rejected.class);
        assertThat(other.player().inventory()).doesNotContainKey("answer-key");assertThat(ready.world().claimedObjects()).isEmpty();
    }
    @Test void e0602ConditionalAnswersAreHiddenAndRecheckedAfterInventoryChanges() {
        var engine=new DefaultGameEngine(content);var state=start(Map.of("musical-tickets",1)).withPlayer(new PlayerState("l-lr-19-19",Map.of("musical-tickets",1),Map.of()));
        var shown=(EngineResult.Accepted)engine.execute(new EngineRequest(state,new GameCommand.Talk("teacher-lr")));
        assertThat(shown.messages().toString()).doesNotContain("2: Return the bunker key");
        var offered=((EngineResult.Accepted)engine.execute(new EngineRequest(shown.updatedState(),new GameCommand.Choose("teacher-lr",1)))).updatedState();
        var missing=offered.withPlayer(offered.player().withInventory(Map.of()));
        assertThat(((EngineResult.Rejected)engine.execute(new EngineRequest(missing,new GameCommand.Choose("teacher-lr",1)))).code()).isEqualTo(RejectionCode.NOT_CARRIED);
        var repeated = (EngineResult.Accepted) engine.execute(new EngineRequest(missing, new GameCommand.Talk("teacher-lr")));
        assertThat(repeated.updatedState().player().shownDialogNodes()).containsEntry("teacher-lr", "key-ask");
        assertThat(repeated.messages().toString()).contains("2: Leave").doesNotContain("Give him the musical tickets");
        assertThat(((EngineResult.Accepted) engine.execute(new EngineRequest(repeated.updatedState(),
                new GameCommand.Choose("teacher-lr", 2)))).updatedState().player().shownDialogNodes()).isEmpty();
    }

    @Test void e0602RepeatingTalkWithRosieKeepsHerMenuAndAllowsAnotherConversation() {
        var engine = new DefaultGameEngine(content);
        var talk = new GameCommand.Talk("Rosie");
        var first = (EngineResult.Accepted) engine.execute(new EngineRequest(start(Map.of()), talk));
        var repeated = (EngineResult.Accepted) engine.execute(new EngineRequest(first.updatedState(), talk));
        assertThat(repeated.messages()).isEqualTo(first.messages());
        var buy = (EngineResult.Accepted) engine.execute(new EngineRequest(repeated.updatedState(), new GameCommand.Choose("Rosie", 2)));
        assertThat(buy.updatedState().player().shownDialogNodes()).containsEntry("staff-rosie", "buy");
        var menu = (EngineResult.Accepted) engine.execute(new EngineRequest(buy.updatedState(), new GameCommand.Choose("Rosie", 1)));
        var leave = (EngineResult.Accepted) engine.execute(new EngineRequest(menu.updatedState(), new GameCommand.Choose("Rosie", 4)));
        assertThat(engine.execute(new EngineRequest(leave.updatedState(), talk)).messages()).isEqualTo(first.messages());
    }

    @Test void e0506E1802E1803TradesUseApprovedRatesTaxChangeAndAtomicStackChecks() {
        var original=start(Map.of("coin",24));
        var purchased=EconomyRules.buy(content,original,"staff-rosie","musical-tickets",2);
        assertThat(purchased.player().inventory()).containsExactlyEntriesOf(Map.of("musical-tickets",2));
        assertThat(original.player().inventory()).containsExactlyEntriesOf(Map.of("coin",24));
        var change=EconomyRules.buy(content,start(Map.of("dixi-sticker",2)),"staff-rosie","musical-tickets",1);
        assertThat(change.player().inventory()).isEqualTo(Map.of("musical-tickets",1,"lumbus-sticker",8));
        rejected(() -> EconomyRules.buy(content,start(Map.of("coin",11)),"staff-rosie","musical-tickets",1));
        rejected(() -> EconomyRules.buy(content,start(Map.of("coin",36)),"staff-rosie","musical-tickets",3));
        rejected(() -> EconomyRules.buy(content,original,"teacher-lr","musical-tickets",1));
        var exchanged=EconomyRules.exchange(content,start(Map.of("coin",10)),"staff-rosie","coin","dixi-sticker",10);
        assertThat(exchanged.player().inventory()).containsExactlyEntriesOf(Map.of("dixi-sticker",1));
        rejected(() -> EconomyRules.exchange(content,start(Map.of("coin",9)),"staff-rosie","coin","dixi-sticker",9));
        rejected(() -> EconomyRules.exchange(content,start(Map.of("dixi-sticker",1,"lumbus-sticker",995)),"staff-rosie","dixi-sticker","lumbus-sticker",1));
    }
    @Test void e0103Nfr06QuantitiesAndNewActionsParseWithoutGuessingIncompleteRequests() {
        var parser=new CommandParser();
        assertThat(parser.parse("take 24 coins")).contains(new GameCommand.PickUp("coins",24));
        assertThat(parser.parse("pick 2 coins up")).contains(new GameCommand.PickUp("coins",2));
        assertThat(parser.parse("buy 2 tickets from Rosie")).contains(new GameCommand.Buy("tickets","rosie",2));
        assertThat(parser.parse("exchange 10 coins for DS with Rosie")).contains(new GameCommand.Exchange("coins","ds","rosie",10));
        assertThat(parser.parse("pet the cat")).contains(new GameCommand.Interact("cat","PET"));
        for(var invalid:List.of("take 0 coins","take 99999999999 coins","buy tickets","exchange coins for DS","pet","interact with"))assertThat(parser.parse(invalid)).as(invalid).isEmpty();
    }
    @Test void e1401OnlyVisibleShopOffersEnterAiContextAndTypedActionsStillValidateFields() {
        var visible=InterpretationContext.from(start(Map.of("coin",10)),content);
        assertThat(visible.shopItems()).extracting(InterpretationContext.Entity::key).containsExactly("coin","dixi-sticker","lumbus-sticker","musical-tickets");
        assertThat(visible.isKnown("answer-key")).isFalse();
        var absent=InterpretationContext.from(start(Map.of()).withPlayer(PlayerState.startingAt("main-hall-29-24")),content);
        assertThat(absent.shopItems()).isEmpty();
        var mapper=new AiActionMapper();
        assertThat(mapper.map("{\"type\":\"EXCHANGE\",\"itemKey\":\"coin\",\"targetKey\":\"dixi-sticker\",\"npcKey\":\"staff-rosie\",\"amount\":10}",visible)).isEqualTo(new InterpretationResult.Recognized(new GameCommand.Exchange("coin","dixi-sticker","staff-rosie",10)));
        assertThat(mapper.map("{\"type\":\"BUY\",\"itemKey\":\"musical-tickets\",\"npcKey\":\"staff-rosie\",\"amount\":2}",visible)).isEqualTo(new InterpretationResult.Recognized(new GameCommand.Buy("musical-tickets","staff-rosie",2)));
        assertThat(mapper.map("{\"type\":\"BUY\",\"itemKey\":\"musical-tickets\",\"npcKey\":\"staff-rosie\",\"amount\":0}",visible)).isInstanceOf(InterpretationResult.Unavailable.class);
        assertThat(mapper.map("{\"type\":\"BUY\",\"itemKey\":\"answer-key\",\"npcKey\":\"staff-rosie\"}",visible)).isInstanceOf(InterpretationResult.Unclear.class);
    }
}
