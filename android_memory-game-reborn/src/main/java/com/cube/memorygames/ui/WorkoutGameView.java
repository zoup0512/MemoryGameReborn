package com.cube.memorygames.ui;

import android.content.Context;
import android.graphics.Typeface;
import androidx.annotation.AttrRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import butterknife.BindView;
import butterknife.ButterKnife;
import com.cube.memorygames.Games;
import com.cube.memorygames.api.local.workout.LevelInfo;
import com.cube.memorygames.model.GameInfo;
import com.memory.brain.training.games.R;
import com.squareup.picasso.Picasso;

public class WorkoutGameView extends FrameLayout {
    @BindView(R.id.categoryColorView)
    View categoryColorView;
    @BindView(R.id.finishedLayout)
    View finishedLayout;
    @BindView(R.id.gameImage)
    ImageView gameImage;
    @BindView(R.id.gameName)
    TextView gameName;
    @BindView(R.id.workout_role)
    TextView role;

    public WorkoutGameView(@NonNull Context context) {
        super(context);
        init();
    }

    public WorkoutGameView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public WorkoutGameView(@NonNull Context context, @Nullable AttributeSet attrs, @AttrRes int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        inflate(getContext(), R.layout.view_game_workout, this);
        ButterKnife.bind((View) this);
    }


    public void setLevelInfo(LevelInfo levelInfo, int roleId, boolean record) {
        GameInfo game = levelInfo.getGameInfo();
        gameName.setText(game.getGameNameRes());
        Picasso.with(getContext()).load(game.getGameImageRes()).into(gameImage);
        categoryColorView.setBackgroundColor(ContextCompat.getColor(
                getContext(), Games.get().getCategoryInfo(game).getColorResId()));
        finishedLayout.setVisibility(levelInfo.isFinished() ? VISIBLE : GONE);
        if (levelInfo.isFinished()) {
            int label = record ? R.string.workout_record_level : R.string.workout_finished_level;
            role.setText(getResources().getString(label, levelInfo.getLevel()));
        } else {
            role.setText(roleId);
        }
    }

    public void setTypeface(Typeface typeface) {
        this.gameName.setTypeface(typeface);
    }
}
