package com.cube.memorygames.ui;

import android.content.Context;
import android.graphics.drawable.Drawable;
import androidx.annotation.NonNull;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import butterknife.BindView;
import butterknife.ButterKnife;
import com.memory.brain.training.games.R;
import com.wenchao.cardstack.CardStack;
import java.util.Arrays;
import java.util.List;

public class Game20Grid extends FrameLayout implements GameGrid {
    private static final int[] COLOR_NAMES = {
            R.string.game20_color0, R.string.game20_color1, R.string.game20_color2,
            R.string.game20_color3, R.string.game20_color4, R.string.game20_color5
    };
    static final int DIRECTION_BOTTOM_LEFT = 2;
    static final int DIRECTION_BOTTOM_RIGHT = 3;
    static final int DIRECTION_TOP_LEFT = 0;
    static final int DIRECTION_TOP_RIGHT = 1;
    @BindView(R.id.container)
    CardStack cardStack;
    private CardsDataAdapter cardsDataAdapter;
    private Game20Question answeredQuestion;
    private boolean reviewingMistake;
    @BindView(R.id.correct)
    ImageView correct;
    private GridEventsListener gridEventsListener;
    @BindView(R.id.incorrect)
    ImageView incorrect;

    public static class CardsDataAdapter extends ArrayAdapter<Game20Question> {
        private final List<Game20Question> games = Arrays.asList(new Game20Question[10000]);
        private final int[] colors;
        private final boolean online;

        CardsDataAdapter(Context context, boolean online) {
            super(context, 0);
            this.online = online;
            this.colors = context.getResources().getIntArray(R.array.game20_colors);
            addAll(this.games);
        }

        Game20Question getGame(int position) {
            Game20Question question = games.get(position);
            if (question == null) {
                question = Game20Question.next(colors.length, online);
                games.set(position, question);
            }
            return question;
        }

        void replaceTopCard(CardStack stack) {
            int position = stack.getCurrIndex();
            games.set(position, null);
            getView(position, stack.getTopView(), stack);
        }

        public View getView(int position, View contentView, @NonNull ViewGroup parent) {
            TextView colorValue = contentView.findViewById(R.id.colorValue);
            Game16FigureView figureView = contentView.findViewById(R.id.figureView);
            Game20Question question = getGame(position);
            colorValue.setTextColor(colors[question.ink]);
            colorValue.setText(COLOR_NAMES[question.word]);
            figureView.setElement(new Element(colors[question.shapeColor], question.shape));
            return contentView;
        }
    }

    public Game20Grid(Context context) {
        this(context, false);
    }

    public Game20Grid(Context context, boolean online) {
        super(context);
        init(online);
    }

    public Game20Grid(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(false);
    }

    public Game20Grid(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(false);
    }

    private void init(boolean online) {
        ButterKnife.bind((Object) this, LayoutInflater.from(getContext()).inflate(R.layout.view_game20, this, true));
        this.cardStack.setContentResource(R.layout.game20_item);
        this.cardStack.setStackMargin(getResources().getDimensionPixelSize(R.dimen.card_stack_margin));
        this.cardStack.setCanSwipe(false);
        this.cardsDataAdapter = new CardsDataAdapter(getContext(), online);
        this.cardStack.setAdapter(this.cardsDataAdapter);
    }

    private void successHighlight(ImageView view) {
        view.setBackgroundResource(R.drawable.background_game11_press);
        if (view == this.correct) {
            view.setImageResource(R.drawable.ic_game12_tick_white);
        } else {
            view.setImageResource(R.drawable.ic_game12_cancel_white);
        }
    }

    private void failHighlight(ImageView view) {
        view.setBackgroundResource(R.drawable.background_game11_wrong);
        if (view == this.correct) {
            view.setImageResource(R.drawable.ic_game12_tick_white);
        } else {
            view.setImageResource(R.drawable.ic_game12_cancel_white);
        }
    }

    public void startLevel() {
        if (reviewingMistake) {
            cardsDataAdapter.replaceTopCard(cardStack);
            reviewingMistake = false;
        }
        this.correct.setBackgroundResource(R.drawable.background_game11_white);
        this.correct.setImageResource(R.drawable.ic_game12_tick);
        this.incorrect.setBackgroundResource(R.drawable.background_game11_white);
        this.incorrect.setImageResource(R.drawable.ic_game12_cancel);
    }

    public String showMistakeReview() {
        reviewingMistake = true;
        int message = answeredQuestion.matches() ? R.string.game20_review_match : R.string.game20_review_mismatch;
        return getResources().getString(message, getResources().getString(COLOR_NAMES[answeredQuestion.word]),
                getResources().getString(COLOR_NAMES[answeredQuestion.shapeColor]));
    }

    private void answer(View view) {
        Game20Question question = cardsDataAdapter.getGame(cardStack.getCurrIndex());
        // CardStack advances its index only when the discard animation ends.
        if (question == answeredQuestion || gridEventsListener == null) {
            return;
        }
        answeredQuestion = question;
        boolean selectedMatch = view == correct;
        if (selectedMatch == question.matches()) {
            successHighlight((ImageView) view);
            gridEventsListener.onSuccessCellClicked(0);
            cardStack.discardTop(selectedMatch ? DIRECTION_TOP_RIGHT : DIRECTION_TOP_LEFT);
            return;
        }

        failHighlight((ImageView) view);
        gridEventsListener.onFailCellClicked();
        if (!reviewingMistake) {
            int direction = selectedMatch ? DIRECTION_BOTTOM_RIGHT : DIRECTION_BOTTOM_LEFT;
            postDelayed(() -> cardStack.discardTop(direction), 400);
        }
    }

    public void setGridEventsListener(GridEventsListener gridEventsListener) {
        this.gridEventsListener = gridEventsListener;
    }

    public void hideChallengeCells() {
        this.correct.setVisibility(8);
        this.incorrect.setVisibility(8);
    }

    public void showChallengeCells() {
    }

    public void disableAllCells() {
        this.correct.setOnClickListener(null);
        this.incorrect.setOnClickListener(null);
    }

    public void enableAllCells() {
        this.correct.setVisibility(0);
        this.incorrect.setVisibility(0);
        this.correct.setOnClickListener(this::answer);
        this.incorrect.setOnClickListener(this::answer);
    }

    public int getCurrentSuccessCellsClicked() {
        return 0;
    }

    public int getSuccessCells() {
        return 0;
    }

    public void buildGrid() {
    }

    public void animateCells() {
    }

    public void clearWrongCells() {
    }

    public void rotateGrid(int angle, int duration, View thumb, RotationCompletedListener rotationCompletedListener) {
    }

    public int addSuccessCell() {
        return 0;
    }

    public void enableSuccessCells() {
    }

    public void hideAllCells() {
    }

    public void setDrawableIdsToUse(List<Integer> list) {
    }

    public void setDrawablesToUse(List<Drawable> list) {
    }

    public void setUserEachDrawableOnlyOnce(boolean userEachDrawableOnlyOnce) {
    }

    public void changeSuccessDrawable(int drawableResId) {
    }

    public void setCellTypes(int type) {
    }

    public void animateFinishCells() {
    }
}
