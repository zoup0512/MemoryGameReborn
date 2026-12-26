package com.cube.memorygames.games;

import org.junit.Test;
import static org.junit.Assert.*;

public class Game23RoundProgressTest {
    @Test public void successOn48DisablesGridWithoutCreating49OrCompletingRound() {
        Harness game = new Harness();
        game.success(true, 47);
        assertEquals(1, game.nextTargets);
        assertEquals(1, game.scoreReports);
        game.success(true, 48);
        assertWaitingAtDeadline(game);
        assertEquals(2, game.scoreReports);
        game.success(true, 48);
        assertEquals(2, game.scoreReports);
        assertWaitingAtDeadline(game);
    }

    @Test public void failureSkipOn48UsesSameBoundaryWithoutAwardingScore() {
        Harness game = new Harness();
        game.failureSkip(true, 47);
        assertEquals(1, game.nextTargets);
        game.failureSkip(true, 48);
        assertWaitingAtDeadline(game);
        assertEquals(0, game.scoreReports);
        game.failureSkip(true, 48);
        assertWaitingAtDeadline(game);
    }

    @Test public void offlineSuccessOn48ImmediatelySettlesOnceWithoutCreating49() {
        Harness success = new Harness();
        success.success(false, 47);
        success.success(false, 48);
        success.success(false, 48);
        assertEquals(1, success.nextTargets);
        assertEquals(2, success.scoreReports);
        assertEquals(1, success.localResults);
        assertEquals(0, success.gridDisables);
        assertTrue(success.progress.isFinished());
        success.progress.reset();
        success.success(false, 1);
        assertEquals(2, success.nextTargets);
    }

    @Test public void resetAllowsNextGameToPlayNormally() {
        Harness game = new Harness();
        game.success(true, 48);
        game.progress.reset();
        assertFalse(game.progress.isFinished());
        game.success(true, 1);
        assertEquals(1, game.nextTargets);
    }

    private static void assertWaitingAtDeadline(Harness game) {
        assertTrue(game.progress.isFinished());
        assertEquals(1, game.nextTargets);
        assertEquals(1, game.gridDisables);
        assertEquals(0, game.localResults);
    }

    /** Executes the production progression policy used by both Activity callbacks. */
    private static final class Harness {
        final Game23RoundProgress progress = new Game23RoundProgress();
        int scoreReports;
        int nextTargets;
        int gridDisables;
        int localResults;

        void success(boolean online, int target) {
            if (progress.isFinished()) return;
            scoreReports++;
            advance(online, target);
        }

        void failureSkip(boolean online, int target) {
            advance(online, target);
        }

        void advance(boolean online, int target) {
            progress.advance(online, target, () -> nextTargets++, () -> gridDisables++,
                    () -> localResults++);
        }
    }
}
