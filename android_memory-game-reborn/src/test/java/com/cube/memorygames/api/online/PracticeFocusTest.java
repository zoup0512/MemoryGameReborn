package com.cube.memorygames.api.online;

import com.cube.memorygames.api.online.OnlineMessages.RoundDesc;
import com.cube.memorygames.api.online.OnlineMessages.RoundScore;
import com.cube.memorygames.model.GameInfo;

import org.junit.Test;

import static org.junit.Assert.*;

public class PracticeFocusTest {
    private static RoundDesc round(String id) {
        RoundDesc round = new RoundDesc();
        round.gameId = id;
        return round;
    }

    private static RoundScore score(int mine, int theirs) {
        RoundScore score = new RoundScore();
        score.me = mine;
        score.opp = theirs;
        return score;
    }

    private static GameInfo available(String id) {
        if (!"19".equals(id) && !"0".equals(id)) return null;
        return new GameInfo(0, id, 0, 0, id);
    }

    @Test public void picksLargestPlayableDeficitAndKeepsTheFirstTie() {
        RoundDesc[] plan = {round("22"), round("0"), round("19"), round("0"), round("unknown")};
        RoundScore[] scores = {score(0, 90), score(20, 34), score(72, 96), score(0, 24), score(4, 100)};
        PracticeFocus focus = PracticeFocus.choose(plan, scores, PracticeFocusTest::available);
        assertNotNull(focus);
        assertEquals("19", focus.game.getId());
        assertEquals(24, focus.gap);
    }

    @Test public void skipsWinsDrawsMissingDataAndUnavailableGames() {
        RoundDesc[] plan = {round("0"), null, round("19"), round("22"), round("0")};
        RoundScore[] scores = {score(10, 0), score(0, 1), score(4, 4), score(0, 99), null, score(0, 1)};
        assertNull(PracticeFocus.choose(plan, scores, PracticeFocusTest::available));
        assertNull(PracticeFocus.choose(null, scores, PracticeFocusTest::available));
        assertNull(PracticeFocus.choose(plan, null, PracticeFocusTest::available));
    }
}
