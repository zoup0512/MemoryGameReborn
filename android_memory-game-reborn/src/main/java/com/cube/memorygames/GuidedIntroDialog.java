package com.cube.memorygames;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.preference.PreferenceManager;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatDialog;
import androidx.core.content.ContextCompat;
import com.cube.memorygames.ui.DialogUi;
import com.cube.memorygames.ui.Element;
import com.cube.memorygames.ui.Game15Grid;
import com.cube.memorygames.ui.Game16FigureView;
import com.cube.memorygames.ui.GridEventsListener;
import com.memory.brain.training.games.R;

/** Short, untimed examples. Only the regular game writes scores and earns coins. */
final class GuidedIntroDialog extends AppCompatDialog {
    static final String MEMORY = "0";
    private static final String PLANES = "14";
    private static final String COLORS = "19";
    private static final String PENDING = "guided_intro_pending";
    private static final String BADGE = "guided_intro_badge";
    private static final String SEEN = "guided_lesson_seen_";

    private final SharedPreferences preferences;
    private final String gameId;
    private final Runnable onPlay;
    private final TextView title;
    private final TextView instruction;
    private final FrameLayout board;
    private final View choices;
    private final Button advance;
    private final Button skip;
    private int found;
    private int misses;
    private int firstTry;
    private boolean missedQuestion;
    private Game15Grid planes;

    static boolean shouldWelcome(Activity activity) {
        Intent intent = activity.getIntent();
        return !intent.getBooleanExtra(MainMenuActivity.EXTRA_ONLINE, false)
                && !intent.hasExtra(MainMenuActivity.EXTRA_CHALLENGE_GAME_INFO)
                && !intent.hasExtra(MainMenuActivity.EXTRA_SHOW_SECRET_GAME)
                && PreferenceManager.getDefaultSharedPreferences(activity).getBoolean(PENDING, false);
    }

    static boolean supports(String gameId) {
        return MEMORY.equals(gameId) || PLANES.equals(gameId) || COLORS.equals(gameId);
    }

    static boolean hasSeen(Context context, String gameId) {
        return PreferenceManager.getDefaultSharedPreferences(context).getBoolean(SEEN + gameId, false);
    }

    static boolean hasBadge(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context).getBoolean(BADGE, false);
    }

    // A null gameId is the welcome sequence. Standalone lessons lead into a sprint.
    GuidedIntroDialog(Activity activity, String gameId, Runnable onPlay) {
        super(activity, R.style.AppDialogTheme);
        this.preferences = PreferenceManager.getDefaultSharedPreferences(activity);
        this.gameId = gameId;
        this.onPlay = onPlay;
        DialogUi.setContent(this, R.layout.dialog_guided_intro);
        title = findViewById(R.id.lesson_title);
        instruction = findViewById(R.id.lesson_instruction);
        board = findViewById(R.id.lesson_board);
        choices = findViewById(R.id.lesson_choices);
        advance = findViewById(R.id.lesson_continue);
        skip = findViewById(R.id.lesson_skip);
        skip.setOnClickListener(view -> cancel());
        setOnCancelListener(dialog -> markSeen());
        if (PLANES.equals(gameId)) {
            showPlanes(false);
        } else if (COLORS.equals(gameId)) {
            showColors(false);
        } else {
            showMemory(true);
        }
    }

    private void markSeen() {
        if (gameId == null) {
            preferences.edit().remove(PENDING).apply();
        } else {
            preferences.edit().putBoolean(SEEN + gameId, true).apply();
        }
    }

    private void showMemory(boolean preview) {
        found = 0;
        title.setText(R.string.game_name_1);
        instruction.setText(preview ? R.string.lesson_memory_watch : R.string.lesson_memory_find);
        advance.setText(preview ? R.string.lesson_memory_hide : R.string.lesson_memory_peek);
        advance.setOnClickListener(view -> showMemory(!preview));
        board.removeAllViews();
        GridLayout grid = new GridLayout(getContext());
        grid.setColumnCount(3);
        int gap = DialogUi.dp(getContext(), 3);
        int size = DialogUi.dp(getContext(), 58);
        for (int index = 0; index < 9; index++) {
            boolean target = index == 1 || index == 6;
            boolean highlighted = preview && target;
            TextView tile = new TextView(getContext());
            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = size;
            params.height = size;
            params.setMargins(gap, gap, gap, gap);
            tile.setContentDescription(getContext().getString(
                    highlighted ? R.string.lesson_cell_on : R.string.lesson_cell, index / 3 + 1, index % 3 + 1));
            tile.setGravity(Gravity.CENTER);
            tile.setTextSize(24);
            tile.setTextColor(ContextCompat.getColor(getContext(), android.R.color.white));
            paintTile(tile, highlighted ? R.color.dialog_primary : R.color.dialog_disabled_surface);
            if (!preview) tile.setOnClickListener(view -> selectTile(tile, target));
            grid.addView(tile, params);
        }
        board.addView(grid, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
    }

    private void paintTile(TextView tile, int color) {
        GradientDrawable tileBackground = new GradientDrawable();
        tileBackground.setCornerRadius(DialogUi.dp(getContext(), 8));
        tileBackground.setColor(ContextCompat.getColor(getContext(), color));
        tile.setBackground(tileBackground);
    }

    private void selectTile(TextView tile, boolean target) {
        tile.setEnabled(false);
        tile.setText(target ? "\u2713" : "\u00d7");
        paintTile(tile, target ? R.color.dialog_primary : R.color.dialog_danger);
        if (!target) {
            misses++;
            instruction.setText(R.string.lesson_memory_miss);
        } else if (++found < 2) {
            instruction.setText(R.string.lesson_memory_last);
        } else {
            preferences.edit().putBoolean(BADGE, true).putBoolean(SEEN + MEMORY, true).apply();
            showMedal();
            title.setText(R.string.lesson_medal);
            instruction.setText(R.string.lesson_medal_earned);
            if (gameId == null) {
                advance.setText(R.string.lesson_next_colors);
                advance.setOnClickListener(view -> showColors(false));
            } else {
                offerPlay();
            }
        }
    }

    private void showColors(boolean second) {
        title.setText(R.string.game_name_20);
        instruction.setText(second ? R.string.lesson_colors_next : R.string.lesson_colors);
        board.removeAllViews();
        getLayoutInflater().inflate(R.layout.lesson_colors, board, true);
        Game16FigureView circle = board.findViewById(R.id.lesson_circle);
        int color = second ? R.color.game20_color4 : R.color.game20_color1;
        circle.setElement(new Element(ContextCompat.getColor(getContext(), color), 5));
        circle.setContentDescription(getContext().getString(second ? R.string.game20_color4 : R.string.game20_color1));
        choices.setVisibility(View.VISIBLE);
        advance.setVisibility(View.GONE);
        View.OnClickListener answer = view -> {
            boolean same = view.getId() == R.id.lesson_yes;
            if (same == second) {
                missedQuestion = true;
                instruction.setText(second ? R.string.lesson_colors_blue : R.string.lesson_colors_red);
                return;
            }
            recordAnswer();
            if (second) {
                preferences.edit().putBoolean(SEEN + COLORS, true).apply();
                showResults();
            } else {
                showColors(true);
            }
        };
        choices.findViewById(R.id.lesson_yes).setOnClickListener(answer);
        choices.findViewById(R.id.lesson_no).setOnClickListener(answer);
    }

    private void showPlanes(boolean moving) {
        title.setText(R.string.game_name_15);
        instruction.setText(moving ? R.string.lesson_plane_green : R.string.lesson_plane_yellow);
        advance.setVisibility(View.GONE);
        board.removeAllViews();
        planes = new Game15Grid(getContext());
        planes.setBackgroundResource(R.color.memory_background);
        planes.setOnTouchListener((view, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                view.getParent().requestDisallowInterceptTouchEvent(true);
            }
            return false;
        });
        planes.setGridEventsListener(new GridEventsListener() {
            @Override public void onFailCellClicked() {
                missedQuestion = true;
                showPlanes(moving);
                instruction.setText(moving ? R.string.lesson_plane_left : R.string.lesson_plane_right);
            }

            @Override public void onSuccessCellClicked(int index) {
                recordAnswer();
                if (moving) {
                    showResults();
                } else {
                    showPlanes(true);
                }
            }
        });
        planes.setGameParams(moving ? Game15Grid.GameType.TYPE_MOVING : Game15Grid.GameType.TYPE_ORIENTATION,
                Game15Grid.Side.LEFT, Game15Grid.Side.RIGHT, null, false);
        planes.enableAllCells();
        board.addView(planes, ViewGroup.LayoutParams.MATCH_PARENT, DialogUi.dp(getContext(), 208));
    }

    private void recordAnswer() {
        if (!missedQuestion) firstTry++;
        missedQuestion = false;
    }

    private void showMedal() {
        board.removeAllViews();
        ImageView medal = new ImageView(getContext());
        medal.setImageResource(R.drawable.ic_reward);
        int side = DialogUi.dp(getContext(), 80);
        board.addView(medal, new FrameLayout.LayoutParams(side, side, Gravity.CENTER));
    }

    private void showResults() {
        markSeen();
        choices.setVisibility(View.GONE);
        advance.setVisibility(View.VISIBLE);
        showMedal();
        title.setText(R.string.lesson_ready);
        if (gameId == null) {
            instruction.setText(getContext().getString(R.string.lesson_report, misses, firstTry));
        } else {
            instruction.setText(getContext().getString(R.string.lesson_points, firstTry));
        }
        offerPlay();
    }

    private void offerPlay() {
        advance.setText(gameId == null ? R.string.dg_workout_open : R.string.play);
        skip.setText(gameId == null ? R.string.lesson_browse : R.string.lesson_back);
        advance.setOnClickListener(view -> {
            dismiss();
            onPlay.run();
        });
    }

    @Override
    protected void onStop() {
        if (planes != null) planes.disableAllCells();
        super.onStop();
    }
}
