package com.cube.memorygames.games;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;
import com.cube.memorygames.SoundUtils;
import com.cube.memorygames.ui.DialogUi;
import com.cube.memorygames.ui.Game23Colors;
import com.memory.brain.training.games.R;
import java.util.ArrayList;
import java.util.Collections;

/** A self-paced drill with separate records for each board size and tap order. */
public final class Game23Training extends DialogFragment {
    private static final String TAG = "game23_training";
    private TextView title;
    private TextView status;
    private View options;
    private Spinner sizeSelector;
    private Spinner orderSelector;
    private GridLayout board;
    private Button play;
    private Button secondary;
    private int side;
    private Game23Order order;
    private ArrayList<Integer> tiles;
    private int[] palette;
    private int found;
    private int mistakes;
    private long elapsed;
    private long started;

    public static void show(FragmentActivity activity) {
        FragmentManager manager = activity.getSupportFragmentManager();
        if (!manager.isStateSaved() && manager.findFragmentByTag(TAG) == null) {
            new Game23Training().showNow(manager, TAG);
        }
    }

    @Override public Dialog onCreateDialog(Bundle state) {
        Dialog dialog = new Dialog(requireContext(), R.style.AppDialogTheme);
        DialogUi.setContent(dialog, R.layout.game23_training);
        title = dialog.findViewById(R.id.game23_title);
        status = dialog.findViewById(R.id.game23_status);
        options = dialog.findViewById(R.id.game23_options);
        sizeSelector = dialog.findViewById(R.id.game23_size);
        orderSelector = dialog.findViewById(R.id.game23_order);
        board = dialog.findViewById(R.id.game23_board);
        play = dialog.findViewById(R.id.game23_play);
        secondary = dialog.findViewById(R.id.game23_secondary);
        board.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            int width = right - left;
            if (width > 0 && width != bottom - top) {
                ViewGroup.LayoutParams params = v.getLayoutParams();
                params.height = width;
                v.setLayoutParams(params);
            }
        });
        play.setOnClickListener(v -> newBoard());
        secondary.setOnClickListener(v -> {
            if (tiles == null) dismiss();
            else selectDrill();
        });
        selectDrill();
        if (state != null && state.containsKey("tiles")) {
            tiles = state.getIntegerArrayList("tiles");
            palette = state.getIntArray("palette");
            side = state.getInt("side");
            order = Game23Order.valueOf(state.getString("order"));
            found = state.getInt("found");
            mistakes = state.getInt("mistakes");
            elapsed = state.getLong("elapsed");
            sizeSelector.setSelection(side - 3);
            orderSelector.setSelection(order.ordinal());
            showBoard();
        }
        return dialog;
    }

    @Override public void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (tiles == null) return;
        out.putIntegerArrayList("tiles", tiles);
        out.putIntArray("palette", palette);
        out.putInt("side", side);
        out.putString("order", order.name());
        out.putInt("found", found);
        out.putInt("mistakes", mistakes);
        out.putLong("elapsed", elapsedMs());
    }

    @Override public void onResume() {
        super.onResume();
        if (tiles != null && found < tiles.size()) started = SystemClock.elapsedRealtime();
    }

    @Override public void onPause() {
        elapsed = elapsedMs();
        started = 0;
        super.onPause();
    }

    private long elapsedMs() {
        return started == 0 ? elapsed : elapsed + SystemClock.elapsedRealtime() - started;
    }

    private void selectDrill() {
        tiles = null;
        started = 0;
        title.setText(R.string.game23_training);
        status.setText(R.string.game23_help);
        options.setVisibility(View.VISIBLE);
        board.setVisibility(View.GONE);
        play.setVisibility(View.VISIBLE);
        play.setText(R.string.start);
        secondary.setText(R.string.dg_cancel);
    }

    private void newBoard() {
        side = sizeSelector.getSelectedItemPosition() + 3;
        order = Game23Order.values()[orderSelector.getSelectedItemPosition()];
        tiles = new ArrayList<>();
        for (int number = 1; number <= side * side; number++) tiles.add(number);
        Collections.shuffle(tiles);
        palette = Game23Colors.shuffledPalette();
        found = 0;
        mistakes = 0;
        elapsed = 0;
        showBoard();
        started = SystemClock.elapsedRealtime();
    }

    private void showBoard() {
        options.setVisibility(View.GONE);
        secondary.setText(R.string.game23_change);
        if (found == tiles.size()) {
            showResult();
            return;
        }
        play.setVisibility(View.GONE);
        board.removeAllViews();
        board.setColumnCount(side);
        board.setRowCount(side);
        board.setVisibility(View.VISIBLE);
        boolean[] hidden = new boolean[tiles.size() + 1];
        for (int i = 0; i < found; i++) hidden[order.targetAt(i, tiles.size())] = true;
        for (int i = 0; i < tiles.size(); i++) {
            int number = tiles.get(i);
            TextView tile = new TextView(board.getContext());
            tile.setGravity(Gravity.CENTER);
            tile.setText(String.valueOf(number));
            tile.setTextSize(side >= 6 ? 16 : 22);
            int color = Game23Colors.colorForNumber(number, palette);
            tile.setTextColor(Game23Colors.textColor(color));
            tile.setBackgroundColor(color);
            tile.setSoundEffectsEnabled(false);
            tile.setOnClickListener(v -> tap(v, number));
            if (hidden[number]) tile.setVisibility(View.INVISIBLE);
            GridLayout.LayoutParams params = new GridLayout.LayoutParams(
                    GridLayout.spec(i / side, 1f), GridLayout.spec(i % side, 1f));
            params.width = 0;
            params.height = 0;
            int gap = DialogUi.dp(requireContext(), 1);
            params.setMargins(gap, gap, gap, gap);
            board.addView(tile, params);
        }
        updateTarget();
    }

    private void tap(View tile, int number) {
        if (started == 0 || !tile.isShown()) return;
        if (number == order.targetAt(found, tiles.size())) {
            tile.setVisibility(View.INVISIBLE);
            if (++found == tiles.size()) {
                elapsed = elapsedMs();
                started = 0;
                SoundUtils.playSound(requireContext(), SoundUtils.SOUND.WIN);
                showResult();
                return;
            }
            SoundUtils.playSound(requireContext(), SoundUtils.SOUND.TAP);
        } else {
            mistakes++;
            tile.setAlpha(0.35f);
            tile.animate().alpha(1f).setDuration(250).start();
            SoundUtils.playSound(requireContext(), SoundUtils.SOUND.WRONG);
        }
        updateTarget();
    }

    private void updateTarget() {
        title.setText(getString(R.string.game23_target, order.targetAt(found, tiles.size())));
        status.setText(getString(R.string.game23_progress, found, tiles.size(), mistakes));
    }

    private void showResult() {
        board.setVisibility(View.GONE);
        title.setText(R.string.game23_complete);
        status.setText(resultSummary(requireContext(), side + "_" + order.name(), elapsed, mistakes));
        play.setVisibility(View.VISIBLE);
        play.setText(R.string.game23_new_board);
    }

    static String resultSummary(Context context, String key, long elapsedMs, int mistakes) {
        SharedPreferences records = context.getSharedPreferences("schulte_times", Context.MODE_PRIVATE);
        long best = records.getLong(key, Long.MAX_VALUE);
        if (elapsedMs < best) {
            best = elapsedMs;
            records.edit().putLong(key, best).apply();
        }
        return context.getString(R.string.game23_summary, elapsedMs / 1000d, mistakes, best / 1000d);
    }
}
