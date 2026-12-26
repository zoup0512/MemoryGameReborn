package com.cube.memorygames.games;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class Game23OrderTest {
    @Test public void allOrdersVisitEachTileExactlyOnceOnOddAndEvenBoards() {
        for (Game23Order order : Game23Order.values()) {
            for (int size = 3; size <= 7; size++) {
                int count = size * size;
                boolean[] visited = new boolean[count + 1];
                for (int i = 0; i < count; i++) {
                    int value = order.targetAt(i, count);
                    assertTrue(value >= 1 && value <= count);
                    assertFalse(visited[value]);
                    visited[value] = true;
                }
            }
        }
    }

    @Test public void alternatingCountsOddsUpAndEvensDown() {
        int[] targets = {1, 8, 3, 6, 5, 4, 7, 2, 9};
        for (int i = 0; i < targets.length; i++) {
            assertEquals(targets[i], Game23Order.ALTERNATING.targetAt(i, targets.length));
        }
        assertEquals(16, Game23Order.ALTERNATING.targetAt(1, 16));
        assertEquals(2, Game23Order.ALTERNATING.targetAt(15, 16));
    }
}
