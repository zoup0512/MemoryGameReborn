package com.cube.memorygames.games;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import com.cube.memorygames.SoundUtils;
import com.cube.memorygames.ui.DialogUi;
import com.cube.memorygames.ui.Element;
import com.cube.memorygames.ui.Game15Grid;
import com.cube.memorygames.ui.Game15Grid.GameType;
import com.cube.memorygames.ui.Game15Grid.Side;
import com.cube.memorygames.ui.Game16FigureView;
import com.cube.memorygames.ui.GridEventsListener;
import com.memory.brain.training.games.R;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** A local streak with a different instruction on every turn. */
public final class SwitchTraining extends Dialog implements GridEventsListener {
    private static final int[] COLOR_NAMES = {
            R.string.game20_color0, R.string.game20_color1, R.string.game20_color2,
            R.string.game20_color3, R.string.game20_color4, R.string.game20_color5
    };
    private static final int[] COLOR_RULES = {
            R.string.switch_word, R.string.switch_ink, R.string.switch_background
    };
    private static final int[] PLANE_RULES = {
            R.string.switch_nose, R.string.switch_flight,
            R.string.switch_reverse_nose, R.string.switch_reverse_flight
    };
    private final Random random = new Random();
    private final List<Integer> palette = Arrays.asList(0, 1, 2, 3, 4, 5);
    private final int[] colors;
    private final SharedPreferences records;
    private final String recordKey;
    private final TextView score;
    private final TextView instruction;
    private final TextView feedback;
    private final FrameLayout board;
    private final LinearLayout options;
    private final Button replay;
    private final Game15Grid planes;
    private final Runnable advance = () -> {
        if (isShowing()) next();
    };
    private int streak;
    private int best;
    private int rule;
    private boolean accepting;
    private boolean matches;
    private String answerHint;

    public static void show(Activity activity, boolean planes) {
        new SwitchTraining(activity, planes).show();
    }

    private SwitchTraining(Activity activity, boolean usePlanes) {
        super(activity, R.style.AppDialogTheme);
        DialogUi.setContent(this, R.layout.dialog_switch_training);
        records = activity.getSharedPreferences("switch_training", Context.MODE_PRIVATE);
        recordKey = usePlanes ? "planes" : "colors";
        best = records.getInt(recordKey, 0);
        colors = activity.getResources().getIntArray(R.array.game20_colors);
        score = findViewById(R.id.switch_score);
        instruction = findViewById(R.id.switch_rule);
        feedback = findViewById(R.id.switch_feedback);
        board = findViewById(R.id.switch_board);
        options = findViewById(R.id.switch_options);
        replay = findViewById(R.id.switch_retry);
        replay.setOnClickListener(v -> restart());
        findViewById(R.id.switch_back).setOnClickListener(v -> dismiss());
        if (usePlanes) {
            findViewById(R.id.switch_colors).setVisibility(View.GONE);
            planes = new Game15Grid(activity);
            board.addView(planes);
            planes.setGridEventsListener(this);
            addDirection(Side.LEFT, R.string.switch_left);
            addDirection(Side.UP, R.string.switch_up);
            addDirection(Side.DOWN, R.string.switch_down);
            addDirection(Side.RIGHT, R.string.switch_right);
        } else {
            planes = null;
            button(R.string.switch_differs).setOnClickListener(v -> answer(!matches));
            button(R.string.switch_matches).setOnClickListener(v -> answer(matches));
        }
    }

    private Button button(int label) {
        Button button = (Button) getLayoutInflater().inflate(R.layout.switch_answer, options, false);
        button.setText(label);
        options.addView(button);
        return button;
    }

    private void addDirection(Side direction, int label) {
        Button button = button(label);
        button.setContentDescription(getContext().getText(label));
        button.setText(direction.arrow);
        button.setTextSize(24);
        button.setOnClickListener(v -> answer(direction == planes.getExpectedSwipe()));
    }

    @Override protected void onStart() {
        super.onStart();
        restart();
    }

    @Override protected void onStop() {
        accepting = false;
        board.removeCallbacks(advance);
        if (planes != null) planes.disableAllCells();
        super.onStop();
    }

    private void restart() {
        streak = 0;
        rule = -1;
        replay.setVisibility(View.GONE);
        options.setVisibility(View.VISIBLE);
        updateScore();
        next();
    }

    private void updateScore() {
        score.setText(getContext().getString(R.string.switch_streak, streak, best));
    }

    private void next() {
        int[] rules = planes == null ? COLOR_RULES : PLANE_RULES;
        int previous = rule;
        do {
            rule = random.nextInt(rules.length);
        } while (rule == previous);
        instruction.setText(rules[rule]);
        feedback.setTextColor(ContextCompat.getColor(getContext(), R.color.dialog_text_secondary));
        feedback.setText(R.string.switch_goal);
        if (planes == null) {
            showColors();
        } else {
            GameType type = rule == 0 || rule == 2 ? GameType.TYPE_ORIENTATION : GameType.TYPE_MOVING;
            Side movement = Side.randomSide();
            Side heading;
            do {
                heading = Side.randomSide();
            } while (heading == movement);
            planes.setGameParams(type, movement, heading, null, false, rule >= 2);
            planes.enableAllCells();
            answerHint = planes.answerHint();
        }
        accepting = true;
    }

    private void showColors() {
        // Three distinct cues; choose the answer before choosing a distractor.
        Collections.shuffle(palette, random);
        int target = palette.get(rule);
        matches = random.nextBoolean();
        int dot = matches ? target : palette.get((rule + 1 + random.nextInt(2)) % 3);
        TextView word = findViewById(R.id.switch_word_label);
        word.setText(COLOR_NAMES[palette.get(0)]);
        word.setTextColor(colors[palette.get(1)]);
        GradientDrawable background = (GradientDrawable) board.getBackground().mutate();
        background.setColor(colors[palette.get(2)]);
        Game16FigureView figure = findViewById(R.id.switch_dot);
        figure.setElement(new Element(colors[dot], 5));
        Context context = getContext();
        answerHint = context.getString(R.string.switch_color_hint, context.getString(COLOR_NAMES[dot]),
                context.getString(COLOR_NAMES[target]),
                context.getString(matches ? R.string.switch_matches : R.string.switch_differs));
    }

    @Override public void onFailCellClicked() {
        answer(false);
    }

    @Override public void onSuccessCellClicked(int index) {
        answer(true);
    }

    private void answer(boolean correct) {
        if (!accepting) return;
        accepting = false;
        if (planes != null) planes.disableAllCells();
        if (!correct) {
            SoundUtils.playSound(getContext(), SoundUtils.SOUND.WRONG);
            feedback.setTextColor(ContextCompat.getColor(getContext(), R.color.dialog_danger));
            feedback.setText(answerHint);
            options.setVisibility(View.GONE);
            replay.setVisibility(View.VISIBLE);
            return;
        }
        streak++;
        if (streak > best) {
            best = streak;
            records.edit().putInt(recordKey, best).apply();
        }
        updateScore();
        SoundUtils.playSound(getContext(), SoundUtils.SOUND.TAP);
        feedback.setTextColor(ContextCompat.getColor(getContext(), R.color.dialog_primary));
        feedback.setText(R.string.switch_correct);
        board.postDelayed(advance, 350);
    }
}
