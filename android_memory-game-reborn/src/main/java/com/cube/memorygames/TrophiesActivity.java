package com.cube.memorygames;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import android.widget.TextView;
import butterknife.BindView;
import butterknife.ButterKnife;
import butterknife.OnClick;
import com.cube.memorygames.model.GameInfo;
import com.memory.brain.training.games.R;

public class TrophiesActivity extends AppCompatActivity {
    @BindView(R.id.recyclerView)
    RecyclerView recyclerView;
    @BindView(R.id.title)
    TextView title;
    private GuidedIntroDialog lesson;

    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView((int) R.layout.activity_trophies);
        ButterKnife.bind((Activity) this);
        Typeface typeface = Typeface.createFromAsset(getAssets(), "Roboto-Light.ttf");
        this.title.setTypeface(typeface);
        if (GuidedIntroDialog.hasBadge(this)) {
            View badge = findViewById(R.id.intro_badge);
            badge.setVisibility(View.VISIBLE);
            badge.setOnClickListener(view -> {
                GameInfo memory = Games.get().getGameBiId(GuidedIntroDialog.MEMORY);
                lesson = new GuidedIntroDialog(this, memory.getId(), () -> {
                    Intent intent = new Intent(this, Games.get().getGameActivity(memory));
                    intent.putExtra(MainMenuActivity.EXTRA_GAME_INFO, memory);
                    MemoryApplicationModel.getInstance().setLastGamePlayed(memory.getId());
                    startActivity(intent);
                    finish();
                });
                lesson.show();
            });
        }
        this.recyclerView.setLayoutManager(new GridLayoutManager((Context) this, 3, RecyclerView.VERTICAL, false));
        this.recyclerView.setAdapter(new TrophiesAdapter(this, typeface));
    }

    @Override
    protected void onDestroy() {
        if (lesson != null) lesson.dismiss();
        super.onDestroy();
    }

    @OnClick({R.id.back})
    public void backClick() {
        finish();
    }
}
