package at.htl.textadventure.application;

import java.util.List;

/** Additional, player-visible data returned by a command that requests it. */
public sealed interface CommandDetails permits CommandDetails.InventoryResult,
        CommandDetails.ActiveQuests, CommandDetails.GameTimeResult {
    String getKind();

    record InventoryResult(Inventory inventory) implements CommandDetails {
        @Override
        public String getKind() {
            return "inventory";
        }
    }

    record Inventory(List<Item> items, double weightKg, double capacityKg) {
        public Inventory {
            items = List.copyOf(items);
        }
    }

    record Item(String name, int quantity) {
    }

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
