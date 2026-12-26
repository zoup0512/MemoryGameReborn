package com.cube.memorygames.logic;

import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public class GridRandomTest {
    @Test public void localBoardsUseEveryCellIncludingTheBottomRight() {
        GameRandom.init(82345L);
        for (int size : new int[]{9, 16, 25, 36, 49}) {
            int[] hits = new int[size];
            for (int i = 0; i < size * 1000; i++) {
                hits[GameRandom.nextGridIndex(size, false)]++;
            }
            for (int count : hits) assertEquals(1000, count, 150);
        }
    }

    @Test public void onlineBoardsKeepLegacySeededDraws() {
        GameRandom.init(151L);
        Random legacy = new Random(151L);
        for (int i = 0; i < 500; i++) {
            int size = i % 2 == 0 ? 9 : 25;
            assertEquals(legacy.nextInt(size - 1), GameRandom.nextGridIndex(size, true));
        }
    }
}
