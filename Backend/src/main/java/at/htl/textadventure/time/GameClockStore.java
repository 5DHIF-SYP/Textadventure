package at.htl.textadventure.time;

import java.util.List;
import java.util.Optional;

/** Agreed persistence port. All writes require the existing shared-world transaction/lock. */
public interface GameClockStore {
    List<String> findWorldKeys();

    Optional<GameClockAnchor> find(String worldKey);

    void insert(GameClockAnchor anchor);

    /** Updates only the anchor/scale, preserving the calendar origin and checking the old version. */
    void replace(GameClockAnchor anchor, long expectedScaleVersion);
}
