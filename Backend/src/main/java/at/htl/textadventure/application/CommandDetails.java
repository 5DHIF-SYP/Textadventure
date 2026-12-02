package at.htl.textadventure.application;

import java.util.List;

/** Additional, player-visible data returned by a command that requests it. */
public sealed interface CommandDetails permits CommandDetails.ActiveQuests, CommandDetails.GameTimeResult {
    String getKind();

    record ActiveQuests(List<Quest> quests) implements CommandDetails {
        public ActiveQuests {
            quests = List.copyOf(quests);
        }

        @Override
        public String getKind() {
            return "active-quests";
        }
    }

    record Quest(String title, List<String> objectives) {
        public Quest {
            objectives = List.copyOf(objectives);
        }
    }

    record GameTimeResult(CalendarTime gameTime) implements CommandDetails {
        @Override
        public String getKind() {
            return "game-time";
        }
    }

    record CalendarTime(String date, String time) {
    }
}
