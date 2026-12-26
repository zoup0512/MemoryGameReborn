package com.cube.memorygames.api.local;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class CoinRulesTest {
    @Test public void continuePriceCapsAndRejectsInsufficientFunds() {
        int[] prices = {10, 20, 30, 30, 30, 30, 30};
        for (int used = 0; used < prices.length; used++) {
            int price = prices[used];
            assertEquals(price, CoinRules.continueCost(used));
            assertFalse(CoinRules.canContinue(used, price - 1));
            assertTrue(CoinRules.canContinue(used, price));
        }
        assertFalse(CoinRules.canContinue(-1, 30));
        assertFalse(CoinRules.canContinue(7, 1000));
    }

    @Test public void firstRewardRequiresRealProgressAndRespectsOldRecords() {
        assertFalse(CoinRules.firstClear(0, 1, 1));
        assertFalse(CoinRules.firstClear(0, 4, 4));
        assertTrue(CoinRules.firstClear(1, 1, 2));
        assertFalse(CoinRules.firstClear(2, 1, 3));
    }

    @Test public void trophyRequiresCrossingTheClearedLevelOnce() {
        List<Integer> levels = Arrays.asList(9, 13, 15, 18);
        assertEquals(0, CoinRules.trophyReward(levels, 0, 8, 9));
        assertEquals(20, CoinRules.trophyReward(levels, 0, 9, 10));
        assertEquals(0, CoinRules.trophyReward(levels, 0, 10, 13));
        assertEquals(40, CoinRules.trophyReward(levels, 1, 11, 14));
        assertEquals(60, CoinRules.trophyReward(levels, 2, 15, 16));
        assertEquals(100, CoinRules.trophyReward(levels, 3, 17, 19));
        assertEquals(0, CoinRules.trophyReward(levels, 3, 19, 22));
        assertEquals(0, CoinRules.trophyReward(Arrays.asList(25, 25, 55, 75), 0, 24, 26));
        assertEquals(40, CoinRules.trophyReward(Arrays.asList(25, 25, 55, 75), 1, 24, 26));
        assertEquals(100, CoinRules.trophyReward(Arrays.asList(24, 32, 40, 48), 3, 48, 49));
    }

    @Test public void longRunCreditsEachNewTierEvenWhenOnlySavedAtTheEnd() {
        List<Integer> levels = Arrays.asList(9, 13, 15, 18);
        int total = 0;
        for (int tier = 0; tier < levels.size(); tier++) {
            total += CoinRules.trophyReward(levels, tier, 10, 19);
        }
        assertEquals(200, total);
    }

    @Test public void freeTrialCyclesOnlyAmongRemainingPaidGames() {
        List<String> locked = Arrays.asList("8", "7", "22");
        assertEquals("8", CoinRules.nextTrial(locked, null));
        assertEquals("7", CoinRules.nextTrial(locked, "8"));
        assertEquals("8", CoinRules.nextTrial(locked, "22"));
        assertEquals("8", CoinRules.nextTrial(locked, "16"));
        assertEquals("8", CoinRules.nextTrial(Collections.singletonList("8"), "8"));
        assertNull(CoinRules.nextTrial(Collections.emptyList(), "8"));
    }
}
