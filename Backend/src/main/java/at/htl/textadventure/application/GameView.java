package at.htl.textadventure.application;

/** Only the current player's visible state and the authoritative game time. */
public record GameView(Location location, Directions directions, GameTime gameTime) {
    public record Location(String name, String description) {
    }

    public record Directions(String north, String east, String south, String west) {
    }

    public record GameTime(int day, String time) {
    }
}
