package com.cube.memorygames.api.online;

import android.app.Activity;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleEventObserver;
import androidx.lifecycle.LifecycleOwner;

import com.cube.memorygames.api.online.OnlineMessages.DailyBoard;
import com.cube.memorygames.api.online.OnlineMessages.DailyEntry;
import com.cube.memorygames.ui.DialogUi;
import com.memory.brain.training.games.R;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

final class DailyBoardDialog implements LifecycleEventObserver {
    private final Activity activity;
    private final String day;
    private final AlertDialog window;
    private final LinearLayout content;
    private final TextView[] tabs = new TextView[4];
    private final int[] titles = {R.string.daily_rank_total, R.string.daily_rank_memory,
            R.string.daily_rank_schulte, R.string.daily_rank_colors};

    DailyBoardDialog(Activity activity, String day) {
        this.activity = activity;
        this.day = day;
        content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(10), dp(20), dp(4));
        window = DialogUi.builder(activity)
                .setTitle(activity.getString(R.string.daily_rank_title, day))
                .setView(content)
                .setPositiveButton(R.string.back, null)
                .setNeutralButton(R.string.online_retry, null)
                .create();
        window.setOnDismissListener(dialog -> {
            DailyRanking.detach(this);
            if (activity instanceof LifecycleOwner) {
                ((LifecycleOwner) activity).getLifecycle().removeObserver(this);
            }
        });
    }

    void show() {
        window.show();
        if (activity instanceof LifecycleOwner) {
            ((LifecycleOwner) activity).getLifecycle().addObserver(this);
        }
        window.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> load());
        load();
    }

    @Override public void onStateChanged(LifecycleOwner owner, Lifecycle.Event event) {
        if (event == Lifecycle.Event.ON_DESTROY) window.dismiss();
    }

    private void load() {
        content.removeAllViews();
        content.addView(OnlineUi.body(activity, R.string.online_top_loading));
        window.getButton(AlertDialog.BUTTON_NEUTRAL).setVisibility(View.GONE);
        DailyRanking.request(activity, day, this);
    }

    void render(DailyBoard board, int error, boolean pending) {
        if (!window.isShowing() || activity.isFinishing() || activity.isDestroyed()) return;
        content.removeAllViews();
        if (board == null) {
            content.addView(OnlineUi.body(activity, error));
            if (pending) content.addView(OnlineUi.body(activity, R.string.daily_rank_pending));
            window.getButton(AlertDialog.BUTTON_NEUTRAL).setVisibility(View.VISIBLE);
            return;
        }
        LinearLayout navigation = new LinearLayout(activity);
        navigation.setGravity(Gravity.CENTER_VERTICAL);
        content.addView(navigation, MATCH_PARENT, WRAP_CONTENT);
        TextView mine = OnlineUi.body(activity, R.string.daily_rank_unplayed);
        mine.setPadding(0, dp(12), 0, dp(12));
        content.addView(mine, MATCH_PARENT, WRAP_CONTENT);
        ScrollView scroll = new ScrollView(activity);
        LinearLayout rows = new LinearLayout(activity);
        rows.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(rows, MATCH_PARENT, WRAP_CONTENT);
        int height = Math.min(dp(340), activity.getResources().getDisplayMetrics().heightPixels / 3);
        content.addView(scroll, MATCH_PARENT, height);
        DailyEntry[][] lists = {board.total, board.memory, board.schulte, board.colors};
        int[] scores = board.mine == null ? null : new int[]{board.mine.total, board.mine.memory,
                board.mine.schulte, board.mine.colors};
        for (int i = 0; i < tabs.length; i++) {
            int index = i;
            TextView tab = OnlineUi.text(activity, activity.getString(titles[i]), 14,
                    R.color.online_primary, OnlineUi.medium(activity));
            tab.setGravity(Gravity.CENTER);
            tab.setMinHeight(dp(48));
            tab.setFocusable(true);
            tab.setOnClickListener(v -> {
                for (TextView other : tabs) {
                    boolean selected = other == v;
                    other.setSelected(selected);
                    other.setTextColor(OnlineUi.color(activity,
                            selected ? R.color.online_primary : R.color.online_text_secondary));
                    other.setBackground(OnlineUi.roundedBackground(activity,
                            selected ? R.color.online_primary_soft : R.color.online_surface, 12));
                }
                if (scores != null) mine.setText(activity.getString(R.string.daily_rank_mine,
                        scores[index], index == 0 ? 300 : 100));
                rows.removeAllViews();
                for (DailyEntry entry : lists[index]) {
                    if (entry != null) rows.addView(row(entry));
                }
                if (rows.getChildCount() == 0) {
                    rows.addView(OnlineUi.body(activity, R.string.daily_rank_empty));
                }
                scroll.scrollTo(0, 0);
            });
            tabs[i] = tab;
            navigation.addView(tab, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f));
        }
        tabs[0].performClick();
    }

    private View row(DailyEntry entry) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(44));
        TextView rank = OnlineUi.text(activity, String.valueOf(entry.rank), 16,
                entry.rank <= 3 ? R.color.online_primary : R.color.online_text_secondary,
                OnlineUi.bold(activity));
        row.addView(rank, dp(36), WRAP_CONTENT);
        TextView name = OnlineUi.text(activity, entry.nickname, 15, R.color.online_text_primary,
                OnlineUi.regular(activity));
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(name, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f));
        TextView score = OnlineUi.text(activity, String.valueOf(entry.score), 16,
                R.color.online_text_primary, OnlineUi.medium(activity));
        score.setPadding(dp(8), 0, 0, 0);
        row.addView(score, WRAP_CONTENT, WRAP_CONTENT);
        return row;
    }

    private int dp(int value) {
        return OnlineUi.dp(activity, value);
    }
}
