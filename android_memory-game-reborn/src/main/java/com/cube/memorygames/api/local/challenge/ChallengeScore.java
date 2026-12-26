package com.cube.memorygames.api.local.challenge;

/** One scale for the live score, the result and previously saved challenges. */
public final class ChallengeScore {
    public final int oneStar;
    public final int twoStars;
    public final int threeStars;

    public ChallengeScore(int goal) {
        oneStar = goal / 2;
        twoStars = (int) (goal * 3L / 4);
        threeStars = goal;
    }

    public int stars(int score) {
        if (score >= threeStars) return 3;
        if (score >= twoStars) return 2;
        if (score >= oneStar) return 1;
        return 0;
    }

    public int nextTarget(int score) {
        if (score < oneStar) return oneStar;
        if (score < twoStars) return twoStars;
        return threeStars;
    }
}
