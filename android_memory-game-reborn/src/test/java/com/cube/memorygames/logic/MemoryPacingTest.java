package com.cube.memorygames.logic;

import org.junit.Test;
import static org.junit.Assert.*;

public class MemoryPacingTest {
    @Test public void expansionAndRetriesEaseTheCurrentPuzzleOnly() {
        MemoryPacing pacing = new MemoryPacing();
        assertEquals(2000, pacing.observe(3));
        pacing.success();
        pacing.success();
        assertEquals(2100, pacing.observe(4));
        pacing.success();
        assertEquals(1700, pacing.observe(4));
        pacing.miss();
        assertEquals(1800, pacing.observe(4));
        pacing.miss();
        assertTrue(pacing.extended());
        assertEquals(2400, pacing.observe(4));
        pacing.success();
        assertFalse(pacing.extended());
        assertEquals(1800, pacing.observe(4));
    }

    @Test public void masterBoardsAreBounded() {
        MemoryPacing pacing = new MemoryPacing();
        assertEquals(1000, pacing.observe(7));
        for (int i = 0; i < 60; i++) pacing.success();
        assertEquals(900, pacing.observe(7));
    }
}
