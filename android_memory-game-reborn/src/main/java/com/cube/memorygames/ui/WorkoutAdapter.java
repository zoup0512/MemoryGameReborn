package com.cube.memorygames.ui;

import android.animation.ValueAnimator;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.preference.PreferenceManager;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RadioGroup;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView.Adapter;
import androidx.recyclerview.widget.RecyclerView.ViewHolder;
import butterknife.BindView;
import butterknife.BindViews;
import butterknife.ButterKnife;
import com.cube.memorygames.MainMenuActivity;
import com.cube.memorygames.MemoryApplicationModel;
import com.cube.memorygames.StartGameActivity;
import com.cube.memorygames.WorkoutProgressView;
import com.cube.memorygames.api.local.CoinRules;
import com.cube.memorygames.api.local.LocalDataManager;
import com.cube.memorygames.api.local.workout.DayInfo;
import com.cube.memorygames.api.local.workout.LevelInfo;
import com.cube.memorygames.api.local.workout.WorkoutHistory;
import com.memory.brain.training.games.R;
import java.util.List;

public class WorkoutAdapter extends Adapter<WorkoutAdapter.UserViewHolder> {
    private static final String PREF_LAST_RATING = "prefLastRating";
    private static final int[] LEVELS = {50, 100, 200, 400, 600, 800, 1000, 1200, 5000};
    private static final int[] ROLES = {R.string.workout_warmup, R.string.workout_practice,
            R.string.workout_explore, R.string.workout_challenge};
    private final MainMenuActivity activity;
    private final LocalDataManager dataManager = MemoryApplicationModel.getInstance().getLocalDataManager();
    private final Typeface typeface;
    private int period = 7;

    class UserViewHolder extends ViewHolder {
        @BindViews({R.id.game1, R.id.game2, R.id.game3, R.id.game4})
        List<WorkoutGameView> gameViews;
        @BindViews({R.id.week1, R.id.week2, R.id.week3, R.id.week4, R.id.week5, R.id.week6, R.id.week7})
        List<WorkoutWeekView> weekViews;
        @BindView(R.id.workout_progress_title) TextView title;
        @BindView(R.id.workout_progress_details) TextView summary;
        @BindView(R.id.workout_week_title) TextView weekTitle;
        @BindView(R.id.workout_info_button) View workoutInfoButton;
        @BindView(R.id.workout_current_iq) TextView currentIq;
        @BindView(R.id.workout_iq_rank) TextView iqRank;
        @BindView(R.id.workout_iq_to_next_level) TextView iqToNextLevel;
        @BindView(R.id.workoutProgressView) WorkoutProgressView workoutProgressView;
        @BindView(R.id.workout_periods) RadioGroup periods;
        @BindView(R.id.workout_radar) WorkoutRadarView radar;
        @BindView(R.id.workout_comparison) TextView comparison;
        private ValueAnimator ratingAnimation;
        private WorkoutHistory history;

        UserViewHolder(View itemView) {
            super(itemView);
            ButterKnife.bind(this, itemView);
            workoutInfoButton.setOnClickListener(v -> new WorkoutHelpDialog(activity).show());
            periods.check(period == 7 ? R.id.workout_seven_days : R.id.workout_thirty_days);
            periods.setOnCheckedChangeListener((group, id) -> {
                period = id == R.id.workout_thirty_days ? 30 : 7;
                if (history != null) showReport();
            });
        }

        void populateGames() {
            List<LevelInfo> games = dataManager.getWorkoutGames();
            history = dataManager.getWorkoutHistory();
            int completed = 0;
            int records = 0;
            for (int i = 0; i < gameViews.size(); i++) {
                WorkoutGameView card = gameViews.get(i);
                card.setVisibility(i < games.size() ? View.VISIBLE : View.GONE);
                if (i >= games.size()) continue;
                LevelInfo level = games.get(i);
                int previousBest = history.previousBest(level.getGameInfo().getId());
                boolean record = previousBest > 0 && level.getLevel() > previousBest;
                if (record) records++;
                card.setLevelInfo(level, ROLES[i], record);
                if (level.isFinished()) {
                    completed++;
                    card.setOnClickListener(null);
                    card.setClickable(false);
                } else {
                    card.setOnClickListener(v -> {
                        Intent intent = new Intent(activity, StartGameActivity.class);
                        intent.putExtra(StartGameActivity.EXTRA_WORKOUT, true);
                        intent.putExtra(MainMenuActivity.EXTRA_GAME_INFO, level.getGameInfo());
                        activity.startActivity(intent);
                        activity.overridePendingTransition(R.anim.slide_to_left, R.anim.no_change);
                    });
                }
            }
            title.setText(activity.getString(R.string.workout_today, completed));
            if (completed == gameViews.size()) {
                summary.setText(activity.getString(R.string.workout_done, records, CoinRules.DAILY_WORKOUT));
            } else {
                summary.setText(activity.getString(R.string.workout_reward_hint, CoinRules.DAILY_WORKOUT));
            }

            List<DayInfo> week = dataManager.getCurrentWeekGames();
            int days = 0;
            for (int i = 0; i < weekViews.size(); i++) {
                DayInfo day = week.get(i);
                weekViews.get(i).setDayInfo(day);
                if (day.getNumberOfCompletedGames() == gameViews.size()) days++;
            }
            weekTitle.setText(activity.getString(R.string.workout_week_summary, days));
            showReport();
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
            int rating = (int) history.rating();
            animateRating(prefs.getInt(PREF_LAST_RATING, 0), rating);
            prefs.edit().putInt(PREF_LAST_RATING, rating).apply();
        }

        private void showReport() {
            WorkoutHistory.Report report = history.report(period);
            String[] labels = activity.getResources().getStringArray(R.array.workout_axes);
            radar.setScores(labels, report.scores());
            StringBuilder changes = new StringBuilder();
            for (int i = 0; i < labels.length; i++) {
                Integer percent = report.changePercent(i);
                if (percent == null) continue;
                if (changes.length() > 0) changes.append("    ");
                changes.append(activity.getString(R.string.workout_change, labels[i], percent));
            }
            comparison.setText(changes.length() == 0
                    ? activity.getString(R.string.workout_no_comparison, period)
                    : activity.getString(R.string.workout_comparison_text, period, changes));
        }

        private void animateRating(int from, int to) {
            if (ratingAnimation != null) ratingAnimation.cancel();
            applyRating(from);
            if (from == to) return;
            ratingAnimation = ValueAnimator.ofInt(from, to);
            ratingAnimation.addUpdateListener(animation -> applyRating((Integer) animation.getAnimatedValue()));
            ratingAnimation.setDuration(Math.min(900, Math.abs(to - from) * 20L));
            ratingAnimation.start();
        }

        private void applyRating(int rating) {
            int rank = 0;
            while (rank < LEVELS.length - 1 && rating >= LEVELS[rank]) rank++;
            int base = rank == 0 ? 0 : LEVELS[rank - 1];
            workoutProgressView.setMax(LEVELS[rank] - base);
            workoutProgressView.setProgress(Math.min(LEVELS[rank], rating) - base);
            iqRank.setText(activity.getString(R.string.iq_level_text, String.valueOf(rank + 1)));
            currentIq.setText(String.valueOf(rating));
            int remaining = Math.max(0, LEVELS[rank] - rating);
            iqToNextLevel.setText(activity.getString(R.string.workout_sp_to_next_level, String.valueOf(remaining)));
        }
    }

    public WorkoutAdapter(MainMenuActivity activity) {
        this.activity = activity;
        typeface = Typeface.createFromAsset(activity.getAssets(), "Roboto-Light.ttf");
    }

    @Override
    public UserViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        UserViewHolder holder = new UserViewHolder(
                LayoutInflater.from(parent.getContext()).inflate(R.layout.item_workout, parent, false));
        for (WorkoutGameView card : holder.gameViews) card.setTypeface(typeface);
        for (WorkoutWeekView day : holder.weekViews) day.setTypeface(typeface);
        return holder;
    }

    @Override
    public void onBindViewHolder(UserViewHolder holder, int position) {
        holder.populateGames();
    }

    @Override
    public int getItemCount() {
        return 1;
    }
}
