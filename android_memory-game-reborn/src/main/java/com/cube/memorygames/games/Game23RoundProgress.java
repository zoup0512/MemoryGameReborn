package com.cube.memorygames.games;

/** The board ends after 48 targets. Only a network round has a shared deadline. */
final class Game23RoundProgress {
    static final int TARGET_COUNT = 48;
    private boolean finished;

    void advance(boolean online, int resolvedTarget, Runnable nextTarget,
                 Runnable waitForDeadline, Runnable finishLocalBoard) {
        if (finished) return;
        if (resolvedTarget < TARGET_COUNT) {
            nextTarget.run();
            return;
        }
        finished = true;
        if (online) waitForDeadline.run();
        else finishLocalBoard.run();
    }

    boolean isFinished() { return finished; }
    void reset() { finished = false; }
}
