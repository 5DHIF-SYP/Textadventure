package at.htl.textadventure.worlddefinition.importer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.nio.file.*;
import static org.assertj.core.api.Assertions.*;

class ExtendedContentValidationTest {
    @TempDir Path directory;
    private void copy() throws Exception {
        try(var files=Files.list(Path.of("src/test/resources/gameplay"))) {
            for(var file:files.toList()) Files.copy(file,directory.resolve(file.getFileName()));
        }
    }
    private void change(String file,String before,String after) throws Exception {
        var target=directory.resolve(file+".yaml");
        Files.writeString(target,Files.readString(target).replace(before,after));
    }
    @ParameterizedTest
    @ValueSource(strings={"unknown-door","unrelated-door","door-key","verb","gift-reference","gift-amount","reward-currency",
            "recipient","amount","chance-negative","chance-infinite","chance-string","event-target","event-action","event-action-field",
            "duplicate-event","schedule-overlap","schedule-overnight-overlap","schedule-target","schedule-room","schedule-days","schedule-interval","time-format","time-repeat","time-personal-grant"})
    void e1205Nfr06RejectsInvalidOrUnsupportedMechanicsBeforeImport(String scenario) throws Exception {
        copy();
        switch(scenario) {
            case "unknown-door" -> change("rooms","doorKey: office-door","doorKey: absent");
            case "unrelated-door" -> change("rooms","doorKey: office-door","doorKey: locker");
            case "door-key" -> change("objects","requiredItemKey: key","requiredItemKey: absent");
            case "verb" -> change("objects","[EXAMINE, OPEN, USE]","[EXAMINE, TELEPORT]");
            case "gift-reference" -> change("dialogs","itemKey: key","itemKey: absent");
            case "gift-amount" -> change("dialogs","amount: 1","amount: 0");
            case "reward-currency" -> change("quests","type: ITEM","type: CREDITS");
            case "recipient" -> change("quests","objectiveType: HAND_OVER_ITEM,","objectiveType: HAND_OVER_ITEM, recipientNpcKey: absent,");
            case "amount" -> change("quests","requiredAmount: 1","requiredAmount: 2");
            case "chance-negative" -> change("events","chancePercent: 100","chancePercent: -1");
            case "chance-infinite" -> change("events","chancePercent: 100","chancePercent: .inf");
            case "chance-string" -> change("events","chancePercent: 100","chancePercent: '100'");
            case "event-target" -> change("events","itemKey: chalk","itemKey: absent");
            case "event-action" -> change("events","type: SHOW_MESSAGE","type: EXECUTE_SQL");
            case "event-action-field" -> change("events","text: Chalk signal.","text: Chalk signal., sql: arbitrary");
            case "duplicate-event" -> change("events","key: completed","key: chalk-found");
            case "schedule-overlap" -> change("schedules","startTime: '09:00'","startTime: '09:00'");
            case "schedule-overnight-overlap" -> change("schedules","- {startTime: '09:00', endTime: '10:00', tileKey: yard, roomKey: yard-room}",
                    "- {startTime: '22:00', endTime: '02:00', tileKey: yard}\n  - {startTime: '01:00', endTime: '08:00', tileKey: hall}");
            case "schedule-target" -> change("schedules","tileKey: yard","tileKey: absent");
            case "schedule-room" -> change("schedules","roomKey: yard-room","roomKey: hall-room");
            case "schedule-days" -> change("schedules","startTime: '09:00'","dayOfWeek: [MONDAY], startTime: '09:00'");
            case "schedule-interval" -> change("schedules","endTime: '10:00'","endTime: '09:00'");
            case "time-format" -> change("events","2000-09-01T08:02:00","not-a-date");
            case "time-repeat" -> change("events","oncePerSession: true","oncePerSession: false");
            case "time-personal-grant" -> change("events","type: SPAWN_ITEM, config: {itemKey: battery, amount: 1, tileKey: yard}","type: GIVE_ITEM, config: {itemKey: battery, amount: 1}");
        }
        if(scenario.equals("schedule-overlap")) Files.writeString(directory.resolve("schedules.yaml"),"  - {startTime: '09:30', endTime: '11:00', tileKey: hall}\n",StandardOpenOption.APPEND);
        assertThatThrownBy(() -> new GameplayYamlLoader().load(directory,new WorldYamlLoader().load(directory)))
                .isInstanceOf(IllegalArgumentException.class);
    }
    @Test void e1205ExistingExamplesRemainValidAndOnlySchemaTwoDailyRoutinesExecute() throws Exception {
        copy();
        var defs=new GameplayYamlLoader().load(directory,new WorldYamlLoader().load(directory));
        assertThat(defs.events()).hasSize(5); assertThat(defs.schedules()).hasSize(1);
        var legacy=Path.of("../Story/content-yaml");
        assertThat(new GameplayYamlLoader().load(legacy,new WorldYamlLoader().load(legacy)).schedules()).isEmpty();
    }
}
