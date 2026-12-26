package com.cube.memorygames.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import com.memory.brain.training.games.R;
import java.text.NumberFormat;
import java.util.Arrays;

/** Six workout categories, clockwise from the top. */
public final class WorkoutRadarView extends ViewGroup {
    private static final float COS_30 = (float) Math.cos(Math.PI / 6);
    private static final float[] X = {0, COS_30, COS_30, 0, -COS_30, -COS_30};
    private static final float[] Y = {-1, -0.5f, 0.5f, 1, 0.5f, -0.5f};
    private final TextView[] captions = new TextView[6];
    private final float[] scores = new float[6];
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint series = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path polygon = new Path();
    private final float density = getResources().getDisplayMetrics().density;
    private final int gap = Math.round(8 * density);
    private float radius;
    private int centerX;
    private int centerY;

    public WorkoutRadarView(Context context) {
        this(context, null);
    }

    public WorkoutRadarView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setWillNotDraw(false);
        grid.setColor(ContextCompat.getColor(context, R.color.grid_stroke));
        grid.setStyle(Paint.Style.STROKE);
        grid.setStrokeWidth(density);
        series.setColor(ContextCompat.getColor(context, R.color.workout_progress_filled));
        series.setStrokeWidth(2 * density);
        Arrays.fill(scores, -1);
        for (int i = 0; i < captions.length; i++) {
            TextView caption = new TextView(context);
            caption.setGravity(Gravity.CENTER);
            caption.setTextColor(ContextCompat.getColor(context, R.color.workout_games_title_color));
            caption.setTextSize(12);
            captions[i] = caption;
            addView(caption);
        }
    }

    public void setScores(String[] labels, float[] values) {
        if (labels.length != captions.length || values.length != captions.length) {
            throw new IllegalArgumentException("Expected six workout categories");
        }
        NumberFormat percent = NumberFormat.getPercentInstance();
        String missing = getResources().getString(R.string.workout_radar_missing);
        for (int i = 0; i < captions.length; i++) {
            scores[i] = values[i] >= 0 ? Math.min(1, values[i]) : -1;
            String value = scores[i] < 0 ? "\u2014" : percent.format(scores[i]);
            SpannableStringBuilder text = new SpannableStringBuilder(labels[i]).append('\n');
            int start = text.length();
            text.append(value);
            text.setSpan(new StyleSpan(Typeface.BOLD), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            captions[i].setText(text);
            captions[i].setContentDescription(labels[i] + ", " + (scores[i] < 0 ? missing : value));
        }
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = resolveSize(Math.round(352 * density), widthSpec);
        int available = Math.max(0, width - getPaddingLeft() - getPaddingRight());
        int chartWidth = Math.min(available, Math.round(464 * density));
        int sideWidth = Math.round(chartWidth * 0.29f);
        radius = Math.max(0, (chartWidth / 2f - sideWidth - gap) / COS_30);
        int halfHeight = (int) Math.ceil(radius);
        for (int i = 0; i < captions.length; i++) {
            int labelWidth = X[i] == 0 ? chartWidth : sideWidth;
            captions[i].measure(MeasureSpec.makeMeasureSpec(labelWidth, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            if (X[i] != 0) {
                // Let long translations and large system fonts expand the row vertically.
                halfHeight = Math.max(halfHeight, captions[i].getMeasuredHeight() + gap);
            }
        }
        int height = getPaddingTop() + getPaddingBottom() + captions[0].getMeasuredHeight()
                + captions[3].getMeasuredHeight() + 2 * (halfHeight + gap);
        setMeasuredDimension(width, resolveSize(height, heightSpec));
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        centerX = (getWidth() + getPaddingLeft() - getPaddingRight()) / 2;
        int chartTop = getPaddingTop() + captions[0].getMeasuredHeight() + gap;
        int chartBottom = getHeight() - getPaddingBottom() - captions[3].getMeasuredHeight() - gap;
        centerY = (chartTop + chartBottom) / 2;
        for (int i = 0; i < captions.length; i++) {
            TextView caption = captions[i];
            int width = caption.getMeasuredWidth();
            int height = caption.getMeasuredHeight();
            int x = centerX - width / 2;
            int y = getPaddingTop();
            if (X[i] != 0) {
                int offset = Math.round(COS_30 * radius) + gap;
                x = X[i] > 0 ? centerX + offset : centerX - offset - width;
                y = centerY + Math.round(Y[i] * (centerY - chartTop)) - height / 2;
            } else if (i == 3) {
                y = chartBottom + gap;
            }
            caption.layout(x, y, x + width, y + height);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.save();
        canvas.translate(centerX, centerY);
        for (int ring = 1; ring <= 4; ring++) {
            float distance = radius * ring / 4;
            polygon.rewind();
            polygon.moveTo(0, -distance);
            for (int i = 1; i < scores.length; i++) {
                polygon.lineTo(X[i] * distance, Y[i] * distance);
            }
            polygon.close();
            canvas.drawPath(polygon, grid);
        }
        for (int i = 0; i < scores.length; i++) {
            canvas.drawLine(0, 0, X[i] * radius, Y[i] * radius, grid);
            if (scores[i] < 0) continue;
            float x = X[i] * radius * scores[i];
            float y = Y[i] * radius * scores[i];
            canvas.drawCircle(x, y, 3.5f * density, series);
            int next = (i + 1) % scores.length;
            if (scores[next] >= 0) {
                canvas.drawLine(x, y, X[next] * radius * scores[next], Y[next] * radius * scores[next], series);
            }
        }
        canvas.restore();
    }
}
