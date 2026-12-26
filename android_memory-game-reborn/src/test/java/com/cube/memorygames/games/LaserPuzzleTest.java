package com.cube.memorygames.games;

import org.junit.Test;
import static org.junit.Assert.*;

public class LaserPuzzleTest {
    @Test public void everyLevelHasTheAdvertisedOptimalSolution() {
        for (int level = 0; level < LaserPuzzle.LEVEL_COUNT; level++) {
            LaserPuzzle puzzle = new LaserPuzzle(level);
            assertFalse(puzzle.solved());
            assertEquals(puzzle.targets, puzzle.rays.size());
            assertEquals("level " + (level + 1), puzzle.optimal,
                    bestMoves(puzzle, 0, puzzle.mirrorLimit, 0));
        }
    }

    // Enumerate each layout once. A slash costs one tap and a backslash costs two.
    private int bestMoves(LaserPuzzle puzzle, int start, int remaining, int moves) {
        puzzle.trace();
        if (puzzle.solved()) return moves;
        int best = Integer.MAX_VALUE;
        if (remaining == 0) return best;
        for (int i = start; i < puzzle.cells.length; i++) {
            if (puzzle.cells[i] != '.') continue;
            puzzle.cells[i] = '/';
            best = Math.min(best, bestMoves(puzzle, i + 1, remaining - 1, moves + 1));
            puzzle.cells[i] = '\\';
            best = Math.min(best, bestMoves(puzzle, i + 1, remaining - 1, moves + 2));
            puzzle.cells[i] = '.';
        }
        return best;
    }

    @Test public void placementIsCappedWhileTurningAndRemovingRemainAvailable() {
        LaserPuzzle puzzle = new LaserPuzzle(1);
        assertTrue(puzzle.tap(11));
        assertFalse(puzzle.tap(12));
        assertEquals(1, puzzle.moves);
        assertTrue(puzzle.tap(11));
        assertTrue(puzzle.tap(11));
        assertEquals(0, puzzle.mirrors);
        assertTrue(puzzle.tap(12));
        assertTrue(puzzle.tap(12));
        assertTrue(puzzle.solved());
        assertFalse(puzzle.tap(12));
        assertEquals(5, puzzle.moves);
    }

    @Test public void turningAMirrorCanUnlightATargetAndBothMustBeLitTogether() {
        LaserPuzzle puzzle = new LaserPuzzle(2);
        puzzle.tap(8);
        assertEquals(1, puzzle.hits);
        puzzle.tap(8);
        assertEquals(0, puzzle.hits);
        puzzle.tap(16);
        assertFalse(puzzle.solved());
        puzzle.tap(8);
        puzzle.tap(8);
        assertTrue(puzzle.solved());
    }
}
