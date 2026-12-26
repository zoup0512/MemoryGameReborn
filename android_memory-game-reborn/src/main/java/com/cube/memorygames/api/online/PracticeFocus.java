package com.cube.memorygames.api.online;

import com.cube.memorygames.model.GameInfo;

/** A lost round that the player can immediately replay in Sprint. */
final class PracticeFocus {
    interface AvailableGame {
        GameInfo find(String gameId);
    }

    final GameInfo game;
    final int gap;

    private PracticeFocus(GameInfo game, int gap) {
        this.game = game;
        this.gap = gap;
    }

    static PracticeFocus choose(OnlineMessages.RoundDesc[] plan, OnlineMessages.RoundScore[] scores,
                                AvailableGame available) {
        if (plan == null || scores == null) return null;
        PracticeFocus best = null;
        for (int i = 0; i < Math.min(plan.length, scores.length); i++) {
            OnlineMessages.RoundScore score = scores[i];
            if (plan[i] == null || plan[i].gameId == null || score == null || score.me < 0
                    || score.opp <= score.me) continue;
            int gap = score.opp - score.me;
            if (best != null && gap <= best.gap) continue;
            GameInfo game = available.find(plan[i].gameId);
            if (game != null) best = new PracticeFocus(game, gap);
        }
        return best;
    }
}
