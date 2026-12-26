package com.cube.memorygames.ui;

import com.cube.memorygames.ui.Game15Grid.GameType;
import com.cube.memorygames.ui.Game15Grid.Side;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class Game15DirectionTest {
    @Test public void reversingControlsOnlyChangesTheRequestedDirection() {
        Side[] opposite = {Side.RIGHT, Side.LEFT, Side.DOWN, Side.UP};
        for (Side movement : Side.values()) {
            for (Side heading : Side.values()) {
                assertEquals(movement, GameType.TYPE_MOVING.requiredSwipe(movement, heading, false));
                assertEquals(heading, GameType.TYPE_ORIENTATION.requiredSwipe(movement, heading, false));
                assertEquals(opposite[movement.ordinal()],
                        GameType.TYPE_MOVING.requiredSwipe(movement, heading, true));
                assertEquals(opposite[heading.ordinal()],
                        GameType.TYPE_ORIENTATION.requiredSwipe(movement, heading, true));
            }
        }
    }
}
