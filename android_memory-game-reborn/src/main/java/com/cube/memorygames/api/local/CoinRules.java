package com.cube.memorygames.api.local;

import java.util.List;

public final class CoinRules {
    public static final int MAX_CONTINUES = 7;
    static final int FIRST_CLEAR = 10;
    public static final int DAILY_WORKOUT = 20;
    private static final int[] TROPHY_COINS = {20, 40, 60, 100};

    private CoinRules() { }

    public static int continueCost(int used) {
        return 10 * (1 + Math.min(2, Math.max(0, used)));
    }

    public static boolean canContinue(int used, int balance) {
        return used >= 0 && used < MAX_CONTINUES && balance >= continueCost(used);
    }

    static boolean firstClear(int priorBest, int startLevel, int endLevel) {
        return priorBest <= 1 && endLevel > Math.max(1, startLevel);
    }

    static int trophyReward(List<Integer> levels, int tier, int priorBest, int endLevel) {
        int target = levels.get(tier);
        // Saved levels count the current puzzle. A trophy requires finishing it.
        if (priorBest > target || endLevel <= target) return 0;
        // 248 has two cups at level 25 and only awards the higher one.
        if (tier + 1 < levels.size() && levels.get(tier + 1) == target) return 0;
        return TROPHY_COINS[tier];
    }

    static String nextTrial(List<String> locked, String previous) {
        if (locked.isEmpty()) return null;
        int previousIndex = locked.indexOf(previous);
        return locked.get((previousIndex + 1) % locked.size());
    }
}
