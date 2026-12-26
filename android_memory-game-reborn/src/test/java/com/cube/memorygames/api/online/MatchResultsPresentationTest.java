package com.cube.memorygames.api.online;

import org.junit.Test;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import static org.junit.Assert.*;

public class MatchResultsPresentationTest {
    private String source() throws Exception {
        return new String(Files.readAllBytes(Paths.get(
                "src/main/java/com/cube/memorygames/api/online/OnlineMatchActivity.java")), StandardCharsets.UTF_8);
    }

    @Test public void settlementImmediatelyIncludesRoundResultsWithoutConfirmation() throws Exception {
        String source = source();
        int start = source.indexOf("private void showSettlementUi(");
        int end = source.indexOf("// ---------------------------------------------------------- VS header", start);
        String settlement = source.substring(start, end);
        int results = settlement.indexOf("this.roundResults.addView(buildResultsBoard(end)");
        int show = settlement.indexOf("showScrollableBoard(this.card, ViewGroup.LayoutParams.MATCH_PARENT)");
        assertTrue(results >= 0);
        assertTrue(show > results);
        assertTrue(settlement.indexOf("this.roundResults.removeAllViews()") < results);
        assertTrue(settlement.indexOf("setOnClickListener") > show);
        assertFalse(source.contains("okButton"));
        assertTrue(settlement.contains("R.string.online_ranked_again, session.getServerEntryFee()"));
        assertTrue(settlement.contains("end.coinDelta"));
        assertTrue(settlement.contains("end.eloDelta"));
    }

    @Test public void practiceAndSoloActionsCannotEnterTheRankedQueue() throws Exception {
        String source = source();
        int start = source.indexOf("if (OnlineSession.MODE_PRACTICE.equals(end.mode))");
        int ranked = source.indexOf("else if (OnlineSession.MODE_RANKED.equals(end.mode))", start);
        String practice = source.substring(start, ranked);
        assertTrue(practice.contains("repeatPractice(tier)"));
        assertTrue(practice.contains("chooseDifficulty()"));
        assertFalse(practice.contains("startMatchmaking()"));
        String actions = source.substring(source.indexOf("private void repeatPractice("),
                source.indexOf("private void updateModeChip("));
        assertTrue(actions.contains("sendBotMatchRequest(tier)"));
        assertTrue(actions.contains("canPlaySprint(focus.game)"));
        assertTrue(actions.contains("getGameActivity(focus.game)"));
        assertFalse(actions.contains("EXTRA_ONLINE_GAME"));
        assertFalse(actions.contains("startMatchmaking()"));
    }

    @Test public void matchCompletionStillAutomaticallyOpensSettlementAndPreservesReturnGuard() throws Exception {
        String source = source();
        int start = source.indexOf("public void onMatchEnd(");
        int end = source.indexOf("public void onRoomCreated(", start);
        assertTrue(source.substring(start, end).contains("showSettlementUi(end)"));
        start = source.indexOf("protected void onActivityResult(");
        end = source.indexOf("public void onStateChanged(", start);
        String returning = source.substring(start, end);
        assertTrue(returning.contains("getMatchId() == null"));
    }
}
