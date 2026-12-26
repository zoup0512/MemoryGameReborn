package com.cube.memorygames.games;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import com.cube.memorygames.games.GridTrainingRound.Mode;
import com.cube.memorygames.games.GridTrainingRound.Move;
import com.cube.memorygames.ui.DialogUi;
import com.memory.brain.training.games.R;
import java.util.Random;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static com.cube.memorygames.games.GridTrainingRound.CELL_COUNT;
import static com.cube.memorygames.games.GridTrainingRound.SIDE;
import static com.cube.memorygames.games.GridTrainingRound.TARGET_COUNT;
import static com.cube.memorygames.ui.DialogUi.dp;

/** Short, replayable drills. Practice never changes Sprint scores or consumes lives. */
public final class GridTraining extends Dialog {
    private static final String DOT = "\u25cf";
    private static final String CROSS = "\u00d7";
    private static final String CHECK = "\u2713";
    private final Handler timer = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private final boolean rotating;
    private final TextView title;
    private final TextView hint;
    private final LinearLayout board;
    private final TextView[] tiles = new TextView[CELL_COUNT];
    private final LinearLayout actions;
    private GridTrainingRound round;
    private boolean accepting;
    private long deadline;

    public static void show(Activity activity, boolean rotating) {
        if (!activity.isFinishing() && !activity.isDestroyed()) {
            new GridTraining(activity, rotating).show();
        }
    }

    private GridTraining(Activity activity, boolean rotating) {
        super(activity, R.style.AppDialogTheme);
        this.rotating = rotating;
        Context context = getContext();
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        title = new TextView(context, null, 0, R.style.AppDialogTitle);
        hint = new TextView(context, null, 0, R.style.AppDialogBody);
        title.setGravity(Gravity.CENTER);
        hint.setGravity(Gravity.CENTER);
        hint.setMinLines(2);
        hint.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        board = createBoard(context);
        actions = new LinearLayout(context);
        actions.setOrientation(LinearLayout.VERTICAL);
        content.addView(title, MATCH_PARENT, WRAP_CONTENT);
        content.addView(hint, MATCH_PARENT, WRAP_CONTENT);
        content.addView(board, MATCH_PARENT, WRAP_CONTENT);
        content.addView(actions, MATCH_PARENT, WRAP_CONTENT);
        DialogUi.setContent(this, content);
        menu();
    }

    private LinearLayout createBoard(Context context) {
        LinearLayout square = new LinearLayout(context) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                int side = MeasureSpec.getSize(widthSpec);
                super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(side, MeasureSpec.EXACTLY));
            }
        };
        square.setOrientation(LinearLayout.VERTICAL);
        square.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        int gap = dp(context, 2);
        for (int row = 0; row < SIDE; row++) {
            LinearLayout strip = new LinearLayout(context);
            square.addView(strip, new LinearLayout.LayoutParams(MATCH_PARENT, 0, 1));
            for (int column = 0; column < SIDE; column++) {
                int position = row * SIDE + column;
                TextView tile = new TextView(context);
                tile.setGravity(Gravity.CENTER);
                tile.setTextSize(21);
                tile.setOnClickListener(view -> tap(position));
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, MATCH_PARENT, 1);
                params.setMargins(gap, gap, gap, gap);
                strip.addView(tile, params);
                tiles[position] = tile;
            }
        }
        return square;
    }

    private void button(int label, int style, Runnable action) {
        Button button = new Button(getContext(), null, 0, style);
        button.setText(label);
        button.setOnClickListener(view -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
        params.topMargin = dp(getContext(), 8);
        actions.addView(button, params);
    }

    private void menu() {
        stopPlayback();
        title.setText(R.string.grid_training);
        board.setVisibility(View.GONE);
        hint.setVisibility(View.GONE);
        actions.removeAllViews();
        if (rotating) {
            exercise(Mode.TURNS, R.string.gt_turns, R.string.gt_turns_hint);
            exercise(Mode.MIRROR, R.string.gt_mirror, R.string.gt_mirror_hint);
            exercise(Mode.PREDICT, R.string.gt_predict, R.string.gt_predict_hint);
        } else {
            exercise(Mode.SEQUENCE, R.string.gt_sequence, R.string.gt_sequence_hint);
            exercise(Mode.BATCH, R.string.gt_batch, R.string.gt_batch_hint);
            exercise(Mode.DISTRACTORS, R.string.gt_distractors, R.string.gt_distractors_hint);
            exercise(Mode.TIMED, R.string.gt_timed, R.string.gt_timed_hint);
        }
        button(R.string.gt_close, R.style.AppDialogTextButton, this::dismiss);
    }

    private void exercise(Mode mode, int name, int rules) {
        button(name, R.style.AppDialogSecondaryButton, () -> {
            title.setText(name);
            hint.setText(rules);
            hint.setVisibility(View.VISIBLE);
            board.setVisibility(View.VISIBLE);
            clearTiles();
            actions.removeAllViews();
            button(R.string.start, R.style.AppDialogPrimaryButton, () -> start(mode));
            button(R.string.gt_modes, R.style.AppDialogTextButton, this::menu);
        });
    }

    private void start(Mode mode) {
        round = new GridTrainingRound(mode, random);
        play(false);
    }

    private void play(boolean replay) {
        stopPlayback();
        if (!replay) round.reset();
        actions.removeAllViews();
        button(R.string.gt_modes, R.style.AppDialogTextButton, this::menu);
        hint.setText(round.mode == Mode.PREDICT ? direction(round.moves[0]) : R.string.gt_watch);
        clearTiles();
        timer.postDelayed(() -> flash(0, replay), 400);
    }

    private void flash(int from, boolean replay) {
        int count = TARGET_COUNT;
        if (round.mode == Mode.SEQUENCE) count = 1;
        if (round.mode == Mode.BATCH) count = 2;
        int end = from + count;
        for (int i = from; i < end; i++) {
            paint(round.targets.get(i), DOT, R.color.dialog_primary);
        }
        if (round.mode == Mode.DISTRACTORS) {
            for (int position : round.distractors) paint(position, CROSS, R.color.dialog_danger);
        }
        int duration = 400 + count * 300;
        timer.postDelayed(() -> {
            if (!replay || round.moves.length == 0) clearTiles();
            if (end < TARGET_COUNT) {
                timer.postDelayed(() -> flash(end, replay), 160);
            } else if (round.mode == Mode.PREDICT && !replay) {
                recall();
            } else {
                transform(0, replay);
            }
        }, replay ? duration * 2L : duration);
    }

    private int direction(Move move) {
        switch (move) {
            case RIGHT: return R.string.gt_right;
            case LEFT: return R.string.gt_left;
            case FLIP_ROWS: return R.string.gt_rows;
            case FLIP_COLUMNS: return R.string.gt_columns;
            default: throw new AssertionError(move);
        }
    }

    private void transform(int index, boolean replay) {
        if (index == round.moves.length) {
            if (replay) {
                review();
            } else {
                recall();
            }
            return;
        }
        Move move = round.moves[index];
        hint.setText(direction(move));
        if (move == Move.FLIP_ROWS) {
            board.animate().scaleY(-1);
        } else if (move == Move.FLIP_COLUMNS) {
            board.animate().scaleX(-1);
        } else {
            board.animate().rotationBy(move == Move.RIGHT ? 90 : -90);
        }
        board.animate().setDuration(replay ? 1100 : 650).withEndAction(() ->
                timer.postDelayed(() -> transform(index + 1, replay), 220)).start();
    }

    private void recall() {
        stopPlayback();
        accepting = true;
        if (round.mode == Mode.TIMED) {
            deadline = SystemClock.elapsedRealtime() + 4000;
            tick();
        } else {
            showProgress();
        }
    }

    private void showProgress() {
        int label = round.mode == Mode.SEQUENCE ? R.string.gt_tap_sequence : R.string.gt_tap;
        String progress = getContext().getString(label, round.correctCount());
        if (round.mode == Mode.PREDICT) {
            progress = getContext().getString(direction(round.moves[0])) + "\n" + progress;
        }
        hint.setText(progress);
    }

    private void tick() {
        long remaining = deadline - SystemClock.elapsedRealtime();
        if (remaining <= 0) {
            review();
            return;
        }
        long seconds = (remaining + 999) / 1000;
        hint.setText(getContext().getString(R.string.gt_remaining, round.correctCount(), seconds));
        timer.postDelayed(this::tick, remaining - (seconds - 1) * 1000);
    }

    private void tap(int position) {
        if (!accepting) return;
        if (round.mode == Mode.TIMED && SystemClock.elapsedRealtime() >= deadline) {
            review();
            return;
        }
        round.tap(position);
        if (round.complete() || round.mistake() >= 0) {
            review();
            return;
        }
        paint(position, CHECK, R.color.dialog_primary);
        if (round.mode == Mode.TIMED) {
            timer.removeCallbacksAndMessages(null);
            tick();
        } else {
            showProgress();
        }
    }

    private void review() {
        stopPlayback();
        clearTiles();
        boolean sequence = round.mode == Mode.SEQUENCE;
        for (int i = 0; i < TARGET_COUNT; i++) {
            int position = round.answers.get(i);
            String mark = round.correct(position) ? CHECK : "\u25cb";
            if (sequence) mark = String.valueOf(i + 1);
            if (position == round.mistake()) {
                paint(position, CROSS + mark, R.color.dialog_danger);
            } else {
                int color = round.correct(position) ? R.color.dialog_primary : R.color.dialog_text_secondary;
                paint(position, mark, color);
            }
        }
        if (round.complete()) {
            hint.setText(R.string.gt_correct);
        } else if (round.mistake() < 0) {
            hint.setText(getContext().getString(R.string.gt_timeout, round.correctCount()));
        } else {
            if (!round.answers.contains(round.mistake())) {
                paint(round.mistake(), CROSS, R.color.dialog_danger);
            }
            int message = sequence ? R.string.gt_review_sequence : R.string.gt_review;
            hint.setText(getContext().getString(message, round.correctCount()));
        }
        actions.removeAllViews();
        if (!round.complete()) button(R.string.gt_retry, R.style.AppDialogPrimaryButton, () -> play(false));
        int style = round.complete() ? R.style.AppDialogPrimaryButton : R.style.AppDialogSecondaryButton;
        button(R.string.gt_new, style, () -> start(round.mode));
        button(R.string.gt_replay, R.style.AppDialogSecondaryButton, () -> play(true));
        button(R.string.gt_modes, R.style.AppDialogTextButton, this::menu);
    }

    private void clearTiles() {
        for (int position = 0; position < CELL_COUNT; position++) {
            paint(position, "", R.color.memory_background_grid);
        }
    }

    private void paint(int position, String text, int color) {
        TextView tile = tiles[position];
        GradientDrawable background = new GradientDrawable();
        background.setCornerRadius(dp(getContext(), 8));
        background.setColor(ContextCompat.getColor(getContext(), color));
        tile.setBackground(background);
        tile.setTextColor(Color.WHITE);
        tile.setText(text);
        tile.setContentDescription(getContext().getString(R.string.gt_cell,
                position / SIDE + 1, position % SIDE + 1, text));
    }

    private void stopPlayback() {
        accepting = false;
        timer.removeCallbacksAndMessages(null);
        board.animate().cancel();
        board.setRotation(0);
        board.setScaleX(1);
        board.setScaleY(1);
    }

    @Override protected void onStop() {
        stopPlayback();
        super.onStop();
    }
}
