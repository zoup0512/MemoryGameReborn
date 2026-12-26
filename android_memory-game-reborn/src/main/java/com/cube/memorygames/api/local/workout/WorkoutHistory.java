package com.cube.memorygames.api.local.workout;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/** A daily training snapshot. Levels from different games have different scales. */
public final class WorkoutHistory {
    public static final int CATEGORY_COUNT = 6;

    private final Map<String, Game> games = new LinkedHashMap<>();
    private final Calendar today;
    private final String todayKey;

    public WorkoutHistory(Calendar today) {
        this.today = (Calendar) today.clone();
        todayKey = dayKey(0);
    }

    public void register(String id, int category, int goldLevel) {
        games.put(id, new Game(id, category, goldLevel));
    }

    /** Persisted workout rows are ordered from oldest to newest. */
    public void addDay(String date, List<DbLevelInfo> levels) {
        if (date == null || date.compareTo(todayKey) > 0) return;
        for (DbLevelInfo level : levels) {
            Game game = games.get(level.getGameId());
            if (game != null && level.isFinished()) {
                game.levels.put(date, level.getLevel());
            }
        }
    }

    public void setSprintStats(String id, float average, int best) {
        Game game = games.get(id);
        if (game != null) {
            game.sprintAverage = average;
            game.sprintBest = best;
        }
    }

    public List<DbLevelInfo> plan(Random random) {
        List<Game> pool = new ArrayList<>(games.values());
        Collections.shuffle(pool, random);
        String yesterday = dayKey(1);
        // Use sprint results only for games without a workout baseline.
        Game warmUp = takeCategory(pool, game -> game.strength() - game.repeatPenalty(yesterday));
        Game practice = takeCategory(pool, game -> -game.strength() - game.repeatPenalty(yesterday));
        // Reserve a near-record game before picking the least-practiced game.
        Game challenge = takeCategory(pool, game -> game.recordReadiness() - game.repeatPenalty(yesterday));
        Game explore = Collections.min(pool, (left, right) -> Integer.compare(left.exposure(), right.exposure()));
        List<DbLevelInfo> result = new ArrayList<>();
        for (Game game : Arrays.asList(warmUp, practice, explore, challenge)) {
            result.add(new DbLevelInfo(game.id, 0));
        }
        return result;
    }

    private interface Score {
        float value(Game game);
    }

    private static Game takeCategory(List<Game> pool, Score score) {
        Game selected = pool.get(0);
        float best = Float.NEGATIVE_INFINITY;
        for (Game game : pool) {
            if (game.recent() <= 0) continue;
            float value = score.value(game);
            if (value > best) {
                selected = game;
                best = value;
            }
        }
        for (int i = pool.size() - 1; i >= 0; i--) {
            if (pool.get(i).category == selected.category) pool.remove(i);
        }
        return selected;
    }

    public float rating() {
        float total = 0;
        for (Game game : games.values()) {
            if (!game.levels.isEmpty()) total += 2 * game.recent();
        }
        return total;
    }

    public float averageLevel(String gameId) {
        Game game = games.get(gameId);
        if (game == null || game.levels.isEmpty()) return 0;
        float total = 0;
        for (int level : game.levels.values()) total += level;
        return total / game.levels.size();
    }

    public int previousBest(String id) {
        int best = 0;
        for (Map.Entry<String, Integer> entry : games.get(id).levels.entrySet()) {
            if (!entry.getKey().equals(todayKey)) best = Math.max(best, entry.getValue());
        }
        return best;
    }

    public Report report(int days) {
        String start = dayKey(days - 1);
        String previousStart = dayKey(2 * days - 1);
        Report report = new Report();
        for (Game game : games.values()) {
            int currentCount = 0;
            int previousCount = 0;
            float currentSum = 0;
            float previousSum = 0;
            for (Map.Entry<String, Integer> entry : game.levels.entrySet()) {
                if (entry.getKey().compareTo(start) >= 0) {
                    currentCount++;
                    currentSum += entry.getValue();
                } else if (entry.getKey().compareTo(previousStart) >= 0) {
                    previousCount++;
                    previousSum += entry.getValue();
                }
            }
            if (currentCount == 0) continue;
            int category = game.category;
            float current = currentSum / currentCount;
            report.scoreSums[category] += Math.min(1, current / game.goldLevel);
            report.trained[category]++;
            if (previousCount > 0) {
                // Equal game weighting keeps a high-level game from dominating the category.
                report.changes[category] += current / (previousSum / previousCount) - 1;
                report.matched[category]++;
            }
        }
        return report;
    }

    private String dayKey(int daysAgo) {
        Calendar day = (Calendar) today.clone();
        day.add(Calendar.DAY_OF_YEAR, -daysAgo);
        return new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(day.getTime());
    }

    public static final class Report {
        private final float[] scoreSums = new float[CATEGORY_COUNT];
        private final int[] trained = new int[CATEGORY_COUNT];
        private final float[] changes = new float[CATEGORY_COUNT];
        private final int[] matched = new int[CATEGORY_COUNT];

        public float[] scores() {
            float[] result = new float[CATEGORY_COUNT];
            for (int i = 0; i < result.length; i++) {
                result[i] = trained[i] == 0 ? -1 : scoreSums[i] / trained[i];
            }
            return result;
        }

        public Integer changePercent(int category) {
            if (matched[category] == 0) return null;
            return Math.round(100 * changes[category] / matched[category]);
        }
    }

    private static final class Game {
        final String id;
        final int category;
        final int goldLevel;
        final Map<String, Integer> levels = new LinkedHashMap<>();
        float sprintAverage;
        int sprintBest;

        Game(String id, int category, int goldLevel) {
            this.id = id;
            this.category = category;
            this.goldLevel = goldLevel;
        }

        float recent() {
            if (levels.isEmpty()) return sprintAverage;
            int skip = levels.size() - 3;
            float total = 0;
            for (int level : levels.values()) {
                if (skip-- <= 0) total += level;
            }
            return total / Math.min(3, levels.size());
        }

        float strength() {
            return recent() / goldLevel;
        }

        int exposure() {
            return levels.size() + (sprintBest > 0 ? 1 : 0);
        }

        float recordReadiness() {
            int record = levels.isEmpty() ? sprintBest : Collections.max(levels.values());
            return recent() / Math.max(1, record);
        }

        float repeatPenalty(String yesterday) {
            return levels.containsKey(yesterday) ? 0.15f : 0;
        }
    }
}
