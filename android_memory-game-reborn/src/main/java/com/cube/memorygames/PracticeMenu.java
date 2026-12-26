package com.cube.memorygames;

import android.view.View;
import android.widget.TextView;

import com.cube.memorygames.games.Game23Training;
import com.cube.memorygames.games.GridTraining;
import com.cube.memorygames.games.LaserTraining;
import com.cube.memorygames.games.SwitchTraining;
import com.cube.memorygames.model.GameInfo;
import com.memory.brain.training.games.R;

final class PracticeMenu {
    private PracticeMenu() { }

    static void attach(StartGameActivity activity, GameInfo game) {
        TextView entry = activity.findViewById(R.id.practice_menu);
        String id = game.getId();
        switch (id) {
            case "0":
            case "1":
                entry.setText(R.string.grid_training);
                entry.setOnClickListener(v -> GridTraining.show(activity, "1".equals(id)));
                break;
            case "14":
            case "19":
                entry.setText(R.string.switch_training);
                entry.setOnClickListener(v -> SwitchTraining.show(activity, "14".equals(id)));
                break;
            case "21":
                entry.setText(R.string.laser_training);
                entry.setOnClickListener(v -> LaserTraining.show(activity));
                break;
            case "22":
                entry.setText(R.string.game23_training);
                entry.setOnClickListener(v -> Game23Training.show(activity));
                break;
            default:
                return;
        }
        entry.setVisibility(View.VISIBLE);
    }
}
