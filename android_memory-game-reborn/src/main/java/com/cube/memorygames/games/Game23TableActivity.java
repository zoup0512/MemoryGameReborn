package com.cube.memorygames.games;

import android.app.Dialog;
import android.os.Handler;
import android.os.SystemClock;
import android.view.View;
import android.widget.RelativeLayout.LayoutParams;
import com.cube.memorygames.Games;
import com.cube.memorygames.SoundUtils;
import com.cube.memorygames.api.local.LocalDataManager;
import com.cube.memorygames.logic.GameFlowState;
import com.cube.memorygames.logic.GameFlowStateTimer;
import com.cube.memorygames.logic.GameProgression3;
import com.cube.memorygames.logic.GameRandom;
import com.cube.memorygames.ui.DialogUi;
import com.cube.memorygames.ui.ElementGame14;
import com.cube.memorygames.ui.Game23Grid;
import com.cube.memorygames.ui.Game23Colors;
import com.cube.memorygames.ui.TrophyDialog;
import com.memory.brain.training.games.R;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class Game23TableActivity extends Game1MemoryGridActivity {
    private static final long BOARD_TIME_MS = 50_000L;
    private List<ElementGame14> elements;
    private final Game23RoundProgress roundProgress = new Game23RoundProgress();
    private long gameTime = BOARD_TIME_MS;
    private long startedTime;
    private boolean frozen;
    private boolean inBackground;
    private int mistakes;
    private Dialog completionDialog;
    private final Handler timerHandler = new Handler();
    private final Runnable timerRunnable = new Runnable() {
        public void run() {
            if (startedTime == 0 || isFinishing() || isDestroyed()) return;
            long time = remainingMs();
            if (time > 0) {
                progressBar.setProgress((int) (time / 10));
                timerHandler.postDelayed(this, Math.min(50L, time));
                return;
            }
            stopClock();
            showTimeout(true);
        }
    };

    protected class StatGameFlowState implements GameFlowState {
        protected StatGameFlowState() {
        }

        public void applyState() {
            Game23TableActivity.this.grid.hideChallengeCells();
            Game23TableActivity.this.grid.enableAllCells();
            Game23TableActivity.this.timerContainer.setVisibility(8);
        }

        public int getDuration() {
            return 0;
        }
    }

    protected boolean isEnableLevelTimer() {
        return false;
    }

    protected void createProgression() {
        this.progression = new GameProgression3();
        // The base activity recreates a new board without restoring its pause dialog.
        pausedTime = 0;
    }

    private long remainingMs() {
        return Math.max(0L, gameTime - (SystemClock.elapsedRealtime() - startedTime));
    }

    @Override protected void showPause() {
        if (isOnlineGame || startedTime == 0) return;
        gameTime = remainingMs();
        timerHandler.removeCallbacks(timerRunnable);
        startedTime = 0;
        frozen = true;
    }

    @Override protected void hidePause() {
        if (!frozen || inBackground || pausedTime != 0) return;
        frozen = false;
        startedTime = SystemClock.elapsedRealtime();
        timerHandler.post(timerRunnable);
    }

    @Override protected void onPause() {
        inBackground = true;
        showPause();
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        inBackground = false;
        hidePause();
    }

    @Override public void onBackPressed() {
        if (!isOnlineGame) stopClock();
        super.onBackPressed();
    }

    @Override protected void onDestroy() {
        timerHandler.removeCallbacks(timerRunnable);
        if (completionDialog != null) completionDialog.dismiss();
        super.onDestroy();
    }

    protected void startLevel() {
        displayLevelNumber();
        if (this.elements == null) {
            this.elements = generateElements();
        }
        final Game23Grid game23Grid = new Game23Grid(this);
        game23Grid.setElements(this.elements, this.progression.getLevelNumber());
        game23Grid.setGridEventsListener(this);
        game23Grid.hideChallengeCells();
        this.grid = game23Grid;
        // Pin the grid to the container's measured size. MATCH_PARENT plus
        // CENTER_IN_PARENT let this canvas view lay out taller than the
        // visible area on 18:9 screens, pushing the last rows under the
        // navigation bar (device finding 2026-10-11).
        this.gridContainer.post(new Runnable() {
            public void run() {
                if (isFinishing() || isDestroyed() || grid != game23Grid || game23Grid.getParent() != null) {
                    return;
                }
                int w = Game23TableActivity.this.gridContainer.getWidth();
                int h = Game23TableActivity.this.gridContainer.getHeight();
                LayoutParams params = new LayoutParams(w > 0 ? w : -1, h > 0 ? h : -1);
                params.addRule(13, -1);
                Game23TableActivity.this.gridContainer.addView(game23Grid, 0, params);
            }
        });
        if (!isPartyWaiting() && this.startedTime <= 0) {
            this.progressBar.setVisibility(0);
            if (isOnlineGame) {
                gameTime = com.cube.memorygames.api.online.OnlineSession.get().roundDurationMs(this, 45000L);
            }
            progressBar.setMax((int) ((isOnlineGame ? gameTime : BOARD_TIME_MS) / 10));
            startedTime = SystemClock.elapsedRealtime();
            if (inBackground && !isOnlineGame) showPause();
            else timerHandler.post(timerRunnable);
        }
        this.stateTimer.start();
    }

    @Override protected void onPartyClockStart() {
        this.startedTime = SystemClock.elapsedRealtime();
        this.gameTime = com.cube.memorygames.api.online.PartySession.get().remaining();
        this.progressBar.setVisibility(0);
        this.progressBar.setMax((int) (gameTime / 10));
        this.timerHandler.post(this.timerRunnable);
    }

    protected void exitFromPauseClicked() {
        stopClock();
    }

    protected void retryFromPauseClicked() {
        stopClock();
    }

    private void stopClock() {
        this.progressBar.setVisibility(4);
        this.frozen = false;
        this.startedTime = 0;
        this.timerHandler.removeCallbacks(this.timerRunnable);
    }

    private List<ElementGame14> generateElements() {
        int i;
        List<Integer> numbers = getNumbers(1, 48);
        List<ElementGame14> result = new ArrayList();
        for (i = 0; i < 48; i++) {
            ElementGame14 elementGame14 = new ElementGame14();
            elementGame14.number = ((Integer) numbers.get(i)).intValue();
            result.add(elementGame14);
        }
        GameRandom.shuffle(result);
        int[] palette = Game23Colors.shuffledPalette();
        i = 0;
        while (i < result.size()) {
            ElementGame14 elementGame14 = (ElementGame14) result.get(i);
            elementGame14.color = Game23Colors.colorForNumber(elementGame14.number, palette);
            i++;
        }
        Collections.sort(result, new Comparator<ElementGame14>() {
            public int compare(ElementGame14 t1, ElementGame14 t2) {
                return t1.number - t2.number;
            }
        });
        GameRandom.shuffle(result);
        return result;
    }

    private List<Integer> getNumbers(int minNumber, int maxNumber) {
        List<Integer> numbers = new ArrayList();
        for (int i = minNumber; i <= maxNumber; i++) {
            numbers.add(Integer.valueOf(i));
        }
        GameRandom.shuffle(numbers);
        return numbers;
    }

    protected void createGameFlowStates() {
        List<GameFlowState> states = new ArrayList();
        states.add(new StatGameFlowState());
        this.stateTimer = new GameFlowStateTimer(states);
    }

    @Override
    protected void startNextLevel() {
        if (isChallenge) {
            super.startNextLevel();
            return;
        }
        // Success and the base failure/skip callback both arrive here. Keep both
        // round timers alive: an early round_complete would shorten the AI window.
        roundProgress.advance(this.isOnlineGame, this.progression.getLevelNumber(),
                () -> super.startNextLevel(), this::waitForDeadline, this::finishLocalBoard);
    }

    private void waitForDeadline() {
        grid.disableAllCells();
        timerView.setVisibility(View.GONE);
        textLevelReady.setText(R.string.game23_wait);
        timerContainer.setVisibility(View.VISIBLE);
    }

    private void finishLocalBoard() {
        stopClock();
        grid.disableAllCells();
        panelPause.setVisibility(View.INVISIBLE);
        // Sprint history stores the next target, and awards trophies for endLevel - 1.
        int completed = Game23RoundProgress.TARGET_COUNT;
        gameSession.endLevel = isWorkout ? completed : completed + 1;
        super.saveGameSession();
        String recordKey = isWorkout ? "workout" : "sprint";
        String summary = Game23Training.resultSummary(this, recordKey, BOARD_TIME_MS - gameTime, mistakes);
        SoundUtils.playSound(this, SoundUtils.SOUND.WIN);
        Integer cup = isWorkout ? null : getNewCup(gameInfo, completed, maxLevel);
        if (cup != null) {
            maxLevel = completed;
            completionDialog = new TrophyDialog(this, Games.get().getTrophyImages(gameInfo).get(cup),
                    Games.get().getTrophyStrings().get(cup), d -> showCompletion(summary))
                    .setAchievementLevel(completed);
            completionDialog.show();
        } else {
            showCompletion(summary);
        }
    }

    @Override protected void saveGameSession() {
        // A completed board is already persisted before its replay action becomes available.
        if (!roundProgress.isFinished()) super.saveGameSession();
    }

    private void showCompletion(String summary) {
        if (isFinishing() || isDestroyed()) return;
        completionDialog = DialogUi.builder(this)
                .setTitle(R.string.game23_complete)
                .setMessage(summary)
                .setPositiveButton(R.string.game23_new_board, (dialog, which) -> {
                    panelPause.setVisibility(View.VISIBLE);
                    retryGame();
                })
                .setNegativeButton(R.string.dialog_result_menu, (dialog, which) -> openMainMenu())
                .setOnCancelListener(dialog -> openMainMenu())
                .create();
        completionDialog.setCanceledOnTouchOutside(false);
        completionDialog.show();
    }

    private boolean canAnswer() {
        if (roundProgress.isFinished() || startedTime == 0) return false;
        // Input can reach the UI thread between the deadline and the final timer tick.
        if (!isOnlineGame && remainingMs() == 0) {
            stopClock();
            showTimeout(true);
            return false;
        }
        return true;
    }

    public void onSuccessCellClicked(int lastAddedCellClicked) {
        if (!canAnswer()) return;
        if (!isOnlineGame && progression.getLevelNumber() == Game23RoundProgress.TARGET_COUNT) {
            gameTime = remainingMs();
        }
        giveStars();
        this.userScore += getLevelScore(this.progression.getLevelNumber());
        updateOnlineScore();
        this.textLevelReady.setText("");
        startNextLevel();
    }

    protected int giveStars() {
        int newStars;
        if (this.isChallenge || this.isOnlineGame || this.isWorkout) {
            newStars = 0;
        } else if (this.progression.getLevelNumber() % 3 == 0) {
            newStars = 1;
        } else {
            newStars = 0;
        }
        if (newStars > 0) {
            this.gameSession.moneyEarned += newStars;
            this.localDataManager.addCoinsTransaction(LocalDataManager.TYPE_GAME_EARNED, newStars);
        }
        return newStars;
    }

    public void onFailCellClicked() {
        if (!canAnswer()) return;
        if (!this.isOnlineGame) {
            mistakes++;
            gameTime = remainingMs();
            stopClock();
        }
        super.onFailCellClicked();
    }

    public void retryGame() {
        stopClock();
        this.elements = generateElements();
        gameTime = BOARD_TIME_MS;
        mistakes = 0;
        super.retryGame();
        roundProgress.reset();
    }
}
