package com.cube.memorygames.api.local.challenge;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class ChallengeScoreTest {
    @Test public void firstChallengeAdvancesToNextVisibleStar() {
        ChallengeScore scale = new ChallengeScore(126);
        assertEquals(63, scale.nextTarget(0));
        assertEquals(0, scale.stars(62));
        assertEquals(1, scale.stars(63));
        assertEquals(94, scale.nextTarget(76));
        assertEquals(2, scale.stars(94));
        assertEquals(126, scale.nextTarget(94));
        assertEquals(3, scale.stars(126));
        assertEquals(3, scale.stars(150));
    }

    @Test public void oldScoresKeepTheirOriginalTruncation() {
        ChallengeScore scale = new ChallengeScore(101);
        assertEquals(50, scale.oneStar);
        assertEquals(75, scale.twoStars);
    }
}
