package com.cube.memorygames.duels;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleEventObserver;
import androidx.lifecycle.LifecycleOwner;
import com.cube.memorygames.api.online.DailyRanking;
import com.cube.memorygames.ui.DialogUi;
import com.memory.brain.training.games.R;

/** A short same-board challenge. Uses its own clock and random sequence, separate from PK. */
public final class DailyDuels implements LifecycleEventObserver {
    private static final int[] COLOR_NAMES = {
            R.string.game20_color0, R.string.game20_color1, R.string.game20_color2,
            R.string.game20_color3, R.string.game20_color4, R.string.game20_color5
    };
    private final Activity activity;
    private final Dialog dialog;
    private final LinearLayout content;
    private final Handler timer = new Handler(Looper.getMainLooper());
    private final TextView[] cells = new TextView[16];
    private DailyPuzzle puzzle;
    private DailyPuzzle.Invite invite;
    private String player;
    private int memory;
    private int schulte;
    private int colors;
    private int attempts;
    private long deadline;

    public static void show(Activity activity) {
        DailyRanking.prepare(activity, () -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            DailyDuels duels = new DailyDuels(activity);
            duels.menu();
            duels.dialog.show();
        });
    }

    private DailyDuels(Activity activity) {
        this.activity = activity;
        content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        dialog = new Dialog(activity);
        DialogUi.setContent(dialog, content);
        if (activity instanceof LifecycleOwner) {
            ((LifecycleOwner) activity).getLifecycle().addObserver(this);
        }
        dialog.setOnDismissListener(d -> {
            timer.removeCallbacksAndMessages(null);
            if (activity instanceof LifecycleOwner) {
                ((LifecycleOwner) activity).getLifecycle().removeObserver(this);
            }
        });
    }

    @Override public void onStateChanged(LifecycleOwner owner, Lifecycle.Event event) {
        if (event == Lifecycle.Event.ON_DESTROY) dialog.dismiss();
    }

    private static String today() {
        return DailyPuzzle.dayAt(System.currentTimeMillis());
    }

    private void menu() {
        page(R.string.daily_duels_title);
        String day = today();
        body(activity.getString(R.string.duel_day, day));
        int total = DailyRanking.firstTotal(activity, day);
        boolean played = total >= 0;
        if (played) {
            title(activity.getString(R.string.duel_first, total));
            share(day, total);
        } else {
            body(activity.getString(R.string.duel_rules));
        }
        action(played ? R.string.duel_practice : R.string.duel_play, true, () -> start(null));
        action(R.string.duel_rankings, false, () -> DailyRanking.show(activity, today()));
        action(R.string.duel_join, false, this::enterCode);
        action(android.R.string.cancel, false, dialog::dismiss);
    }

    private void enterCode() {
        page(R.string.duel_join);
        body(activity.getString(R.string.duel_code_hint));
        EditText field = new EditText(activity);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setSingleLine(true);
        field.setHint(R.string.duel_code);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)});
        field.setTextColor(color(R.color.dialog_text));
        field.setMinHeight(dp(48));
        content.addView(field);
        action(R.string.duel_check, true, () -> {
            DailyPuzzle.Invite parsed = DailyPuzzle.parse(field.getText().toString(), today());
            if (parsed == null) {
                field.setError(activity.getString(R.string.duel_invalid));
                return;
            }
            page(R.string.duel_join);
            body(activity.getString(R.string.duel_friend, parsed.day, parsed.score));
            if (parsed.day.equals(today())) body(activity.getString(R.string.duel_rules));
            action(R.string.duel_play, true, () -> start(parsed));
            action(R.string.back, false, this::menu);
        });
        action(R.string.back, false, this::menu);
    }

    private void start(DailyPuzzle.Invite opponent) {
        invite = opponent;
        player = DailyRanking.playerKey(activity);
        puzzle = new DailyPuzzle(invite == null ? today() : invite.day);
        memory = schulte = colors = 0;
        page(R.string.game_name_1);
        body(activity.getString(R.string.duel_memory_rules));
        action(R.string.start, true, this::memorize);
    }

    private void memorize() {
        page(R.string.game_name_1);
        TextView hint = body(activity.getString(R.string.duel_memorize));
        board();
        for (int i = 0; i < cells.length; i++) {
            if (puzzle.targets[i]) paint(cells[i], R.color.dialog_primary, "");
        }
        timer.postDelayed(() -> {
            hint.setText(R.string.duel_recall);
            for (int i = 0; i < cells.length; i++) {
                final int index = i;
                paint(cells[i], R.color.dialog_disabled_surface, "");
                cells[i].setOnClickListener(v -> selectMemory(index));
            }
        }, 1800);
    }

    private void selectMemory(int index) {
        TextView cell = cells[index];
        cell.setEnabled(false);
        boolean hit = puzzle.targets[index];
        paint(cell, hit ? R.color.dialog_primary : R.color.dialog_danger, hit ? "✓" : "×");
        if (hit) memory += 20;
        if (++attempts < DailyPuzzle.MEMORY_TARGETS) return;
        for (int i = 0; i < cells.length; i++) {
            if (cells[i].isEnabled() && puzzle.targets[i]) {
                paint(cells[i], R.color.dialog_text_secondary, "○");
            }
            cells[i].setEnabled(false);
        }
        body(activity.getString(R.string.duel_memory_result, memory, memory / 20));
        action(R.string.duel_to_schulte, true, () -> {
            page(R.string.game_name_23);
            body(activity.getString(R.string.duel_numbers_rules));
            action(R.string.start, true, this::numbers);
        });
    }

    private void numbers() {
        page(R.string.game_name_23);
        TextView clock = body("");
        board();
        for (int i = 0; i < cells.length; i++) {
            int number = puzzle.numbers[i];
            TextView cell = cells[i];
            cell.setText(String.valueOf(number));
            cell.setContentDescription(null);
            cell.setOnClickListener(v -> {
                if (expired()) return;
                if (number != attempts + 1) {
                    cell.setTextColor(color(R.color.dialog_danger));
                    timer.postDelayed(() -> cell.setTextColor(color(R.color.dialog_text)), 220);
                    return;
                }
                cell.setEnabled(false);
                paint(cell, R.color.dialog_primary, "✓");
                if (++attempts == cells.length) finishNumbers();
            });
        }
        countdown(clock, 20, R.string.duel_numbers_clock, this::finishNumbers);
    }

    private void finishNumbers() {
        schulte = DailyPuzzle.schultePoints(attempts, deadline - SystemClock.elapsedRealtime());
        page(R.string.game_name_20);
        body(activity.getString(R.string.duel_numbers_result, schulte, attempts));
        body(activity.getString(R.string.duel_colors_rules));
        action(R.string.start, true, this::compareColors);
    }

    private void compareColors() {
        page(R.string.game_name_20);
        attempts = 0;
        TextView clock = body("");
        int[] palette = activity.getResources().getIntArray(R.array.game20_colors);
        TextView word = title("");
        word.setGravity(Gravity.CENTER);
        word.setTextSize(30);
        TextView circle = title("●");
        circle.setGravity(Gravity.CENTER);
        circle.setTextSize(62);
        Runnable next = () -> {
            word.setText(COLOR_NAMES[puzzle.words[attempts]]);
            word.setTextColor(palette[puzzle.inks[attempts]]);
            circle.setTextColor(palette[puzzle.circles[attempts]]);
            circle.setContentDescription(activity.getString(COLOR_NAMES[puzzle.circles[attempts]]));
        };
        next.run();
        LinearLayout row = row();
        for (boolean same : new boolean[]{false, true}) {
            Button button = button(same ? R.string.duel_yes : R.string.duel_no, false);
            row.addView(button, weighted(LinearLayout.LayoutParams.WRAP_CONTENT));
            button.setOnClickListener(v -> {
                if (expired() || attempts >= DailyPuzzle.COLOR_QUESTIONS) return;
                boolean match = puzzle.words[attempts] == puzzle.circles[attempts];
                if (match == same) colors += 10;
                button.setTextColor(color(match == same ? R.color.dialog_primary : R.color.dialog_danger));
                timer.postDelayed(() -> button.setTextColor(color(R.color.dialog_primary)), 150);
                if (++attempts == DailyPuzzle.COLOR_QUESTIONS) finish();
                else next.run();
            });
        }
        countdown(clock, 15, R.string.duel_colors_clock, this::finish);
    }

    private boolean expired() {
        return SystemClock.elapsedRealtime() >= deadline;
    }

    private void countdown(TextView label, int seconds, int format, Runnable end) {
        deadline = SystemClock.elapsedRealtime() + seconds * 1000L;
        timer.post(new Runnable() {
            @Override public void run() {
                long remaining = deadline - SystemClock.elapsedRealtime();
                if (remaining <= 0) {
                    end.run();
                } else {
                    label.setText(activity.getString(format, attempts + 1, (remaining + 999) / 1000));
                    timer.postDelayed(this, 100);
                }
            }
        });
    }

    private void finish() {
        int total = memory + schulte + colors;
        boolean first = puzzle.day.equals(today()) && player.equals(DailyRanking.playerKey(activity))
                && DailyRanking.firstTotal(activity, puzzle.day) < 0;
        if (first) {
            DailyRanking.submit(activity, puzzle.day, memory, schulte, colors);
        }
        page(first ? R.string.duel_official : R.string.duel_practice_result);
        title(activity.getString(R.string.duel_total, total));
        body(activity.getString(R.string.duel_details, memory, schulte, colors));
        if (invite != null) {
            int gap = total - invite.score;
            int result = gap > 0 ? R.string.duel_ahead : gap < 0 ? R.string.duel_behind : R.string.duel_tie;
            body(activity.getString(result, invite.score, Math.abs(gap)));
        }
        share(puzzle.day, total);
        if (puzzle.day.equals(today())) {
            action(R.string.duel_rankings, false, () -> DailyRanking.show(activity, puzzle.day));
        }
        action(R.string.back, false, this::menu);
    }

    private void share(String day, int total) {
        String code = DailyPuzzle.code(day, total);
        TextView text = body(code);
        text.setTypeface(Typeface.MONOSPACE);
        text.setGravity(Gravity.CENTER);
        action(R.string.duel_copy, false,
                () -> DialogUi.copy(activity, activity.getString(R.string.duel_code), code));
    }

    private void page(int title) {
        timer.removeCallbacksAndMessages(null);
        content.removeAllViews();
        if (content.getParent() instanceof ScrollView) {
            ((ScrollView) content.getParent()).scrollTo(0, 0);
        }
        title(activity.getString(title));
    }

    private void board() {
        attempts = 0;
        int side = Math.min(dp(420), activity.getResources().getDisplayMetrics().widthPixels - dp(32)) - dp(48);
        for (int i = 0; i < 4; i++) {
            LinearLayout row = row();
            for (int j = 0; j < 4; j++) {
                TextView cell = new TextView(activity);
                cell.setTextSize(20);
                cell.setGravity(Gravity.CENTER);
                cell.setTypeface(Typeface.DEFAULT_BOLD);
                cell.setContentDescription(activity.getString(R.string.duel_cell, i + 1, j + 1));
                paint(cell, R.color.dialog_disabled_surface, "");
                row.addView(cell, weighted(Math.max(dp(44), side / 4 - dp(4))));
                cells[4 * i + j] = cell;
            }
        }
    }

    private void paint(TextView cell, int background, String symbol) {
        GradientDrawable tile = new GradientDrawable();
        tile.setColor(color(background));
        tile.setCornerRadius(dp(8));
        cell.setBackground(tile);
        cell.setTextColor(background == R.color.dialog_disabled_surface ? color(R.color.dialog_text) : Color.WHITE);
        cell.setText(symbol);
    }

    private LinearLayout.LayoutParams weighted(int height) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, height, 1);
        params.setMargins(dp(2), dp(2), dp(2), dp(2));
        return params;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(activity);
        content.addView(row, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        return row;
    }

    private TextView title(String value) {
        TextView label = new TextView(activity, null, 0, R.style.AppDialogTitle);
        label.setText(value);
        content.addView(label);
        return label;
    }

    private TextView body(String value) {
        TextView label = new TextView(activity, null, 0, R.style.AppDialogBody);
        label.setPadding(0, dp(8), 0, dp(8));
        label.setText(value);
        content.addView(label);
        return label;
    }

    private Button button(int text, boolean primary) {
        Button button = new Button(activity, null, 0,
                primary ? R.style.AppDialogPrimaryButton : R.style.AppDialogSecondaryButton);
        button.setText(text);
        button.setAllCaps(false);
        return button;
    }

    private void action(int text, boolean primary, Runnable callback) {
        Button button = button(text, primary);
        button.setOnClickListener(v -> callback.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(8);
        content.addView(button, params);
    }

    private int color(int resource) {
        return ContextCompat.getColor(activity, resource);
    }

    private int dp(int n) {
        return DialogUi.dp(activity, n);
    }
}
