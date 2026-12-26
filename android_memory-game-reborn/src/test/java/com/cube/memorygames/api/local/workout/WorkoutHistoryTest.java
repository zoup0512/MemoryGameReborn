package com.cube.memorygames.api.local.workout;

import org.junit.Test;
import java.util.Arrays;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.*;

public class WorkoutHistoryTest {
    private final WorkoutHistory history = new WorkoutHistory(
            new GregorianCalendar(2026, Calendar.MARCH, 7));

    @Test public void coldStartUsesFourDistinctCategories() {
        for (int i = 0; i < 23; i++) {
            history.register(String.valueOf(i), i % 6, 10);
        }
        Random random = new Random(24);
        for (int day = 0; day < 50; day++) {
            Set<Integer> categories = new HashSet<>();
            for (DbLevelInfo game : history.plan(random)) {
                assertFalse(game.isFinished());
                assertTrue(categories.add(Integer.parseInt(game.getGameId()) % 6));
            }
            assertEquals(4, categories.size());
        }
    }

    @Test public void ranksByPersonalPerformanceAndGameSpecificTargets() {
        history.register("strong", 0, 10);
        history.register("weak", 1, 50);
        history.register("nearBest", 2, 40);
        history.register("unseen", 3, 15);
        history.register("belowBest", 4, 30);
        history.addDay("2026-03-01", Arrays.asList(
                new DbLevelInfo("strong", 9),
                new DbLevelInfo("weak", 10),
                new DbLevelInfo("nearBest", 20)));
        history.setSprintStats("weak", 50, 50);
        history.setSprintStats("belowBest", 18, 29);
        List<DbLevelInfo> plan = history.plan(new Random(0));
        assertEquals("strong", plan.get(0).getGameId());
        assertEquals("weak", plan.get(1).getGameId());
        assertEquals("unseen", plan.get(2).getGameId());
        assertEquals("nearBest", plan.get(3).getGameId());
    }

    @Test public void reportPairsOnlyMatchingGamesAcrossAdjacentCalendarWindows() {
        history.register("a", 0, 20);
        history.register("b", 0, 80);
        history.register("c", 1, 10);
        history.addDay("2026-02-21", Arrays.asList(new DbLevelInfo("a", 5)));
        history.addDay("2026-02-22", Arrays.asList(new DbLevelInfo("a", 10)));
        history.addDay("2026-02-28", Arrays.asList(new DbLevelInfo("c", 4)));
        history.addDay("2026-03-01", Arrays.asList(
                new DbLevelInfo("a", 10), new DbLevelInfo("b", 80), new DbLevelInfo("c", 0)));
        history.addDay("2026-03-07", Arrays.asList(new DbLevelInfo("a", 20)));
        history.addDay("2026-03-08", Arrays.asList(new DbLevelInfo("a", 100)));
        WorkoutHistory.Report report = history.report(7);
        assertEquals(0.875f, report.scores()[0], 0.001f);
        assertEquals(Integer.valueOf(50), report.changePercent(0));
        assertEquals(-1f, report.scores()[1], 0.001f);
        assertNull(report.changePercent(1));
        assertNull(history.report(30).changePercent(0));
        assertEquals(10, history.previousBest("a"));
    }

    @Test public void ratingRetainsLastThreePositiveLevelsAndIgnoresSprintFallback() {
        history.register("a", 0, 20);
        history.register("b", 1, 50);
        history.setSprintStats("b", 10, 20);
        int[] levels = {2, 4, 8, 0, 12};
        for (int i = 0; i < levels.length; i++) {
            history.addDay("2026-03-0" + (i + 1), Arrays.asList(new DbLevelInfo("a", levels[i])));
        }
        assertEquals(16f, history.rating(), 0.001f);
        assertEquals(6.5f, history.averageLevel("a"), 0.001f);
        assertEquals(0f, history.averageLevel("b"), 0.001f);
    }
}
