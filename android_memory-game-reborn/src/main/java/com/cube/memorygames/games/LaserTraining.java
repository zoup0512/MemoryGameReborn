package com.cube.memorygames.games;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleEventObserver;
import androidx.lifecycle.LifecycleOwner;
import com.cube.memorygames.SoundUtils;
import com.cube.memorygames.ui.DialogUi;
import com.memory.brain.training.games.R;
import java.util.List;

/** Untimed mirror puzzles. Records are independent of Sprint and ranked play. */
public final class LaserTraining extends ViewGroup {
    private static final int[] BEAMS = {0xFFE44542, 0xFF07846F, 0xFF854EA6};
    private static final int MIRROR = 0xFF087CAF;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow = new Path();
    private final SharedPreferences records;
    private final Dialog dialog;
    private final TextView status;
    private LaserPuzzle puzzle;
    private int level;
    private long replayStart;

    public static void show(Activity activity) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        Dialog dialog = new Dialog(activity, R.style.AppDialogTheme);
        DialogUi.setContent(dialog, R.layout.dialog_laser_training);
        FrameLayout slot = dialog.findViewById(R.id.laser_board_slot);
        slot.addView(new LaserTraining(dialog), LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        if (activity instanceof LifecycleOwner) {
            Lifecycle lifecycle = ((LifecycleOwner) activity).getLifecycle();
            LifecycleEventObserver observer = (owner, event) -> {
                if (event == Lifecycle.Event.ON_DESTROY) dialog.dismiss();
            };
            lifecycle.addObserver(observer);
            dialog.setOnDismissListener(d -> lifecycle.removeObserver(observer));
        }
        dialog.show();
    }

    private LaserTraining(Dialog dialog) {
        super(dialog.getContext());
        this.dialog = dialog;
        setWillNotDraw(false);
        paint.setStrokeCap(Paint.Cap.ROUND);
        arrow.moveTo(.24f, 0);
        arrow.lineTo(-.16f, -.21f);
        arrow.lineTo(-.16f, .21f);
        arrow.close();
        records = getContext().getSharedPreferences("laser_training", Context.MODE_PRIVATE);
        status = dialog.findViewById(R.id.laser_status);
        dialog.findViewById(R.id.laser_exit).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.laser_previous).setOnClickListener(v -> load(level - 1));
        dialog.findViewById(R.id.laser_next).setOnClickListener(v -> load(level + 1));
        dialog.findViewById(R.id.laser_reset).setOnClickListener(v -> load(level));
        dialog.findViewById(R.id.laser_replay).setOnClickListener(v -> {
            replayStart = SystemClock.uptimeMillis();
            invalidate();
        });
        load(records.getInt("level", 0));
    }

    private void load(int index) {
        level = Math.max(0, Math.min(index, LaserPuzzle.LEVEL_COUNT - 1));
        puzzle = new LaserPuzzle(level);
        records.edit().putInt("level", level).apply();
        TextView title = dialog.findViewById(R.id.laser_title);
        title.setText(getContext().getString(R.string.laser_title, level + 1, LaserPuzzle.LEVEL_COUNT));
        dialog.findViewById(R.id.laser_previous).setEnabled(level > 0);
        dialog.findViewById(R.id.laser_next).setEnabled(level + 1 < LaserPuzzle.LEVEL_COUNT);
        removeAllViews();
        for (int i = 0; i < puzzle.cells.length; i++) {
            if (puzzle.cells[i] != '.') continue;
            final int position = i;
            View cell = new View(getContext());
            cell.setTag(position);
            cell.setFocusable(true);
            cell.setOnClickListener(v -> {
                if (!puzzle.tap(position)) {
                    if (!puzzle.solved()) status.setText(R.string.laser_limit);
                    return;
                }
                SoundUtils.playSound(getContext(), puzzle.solved() ? SoundUtils.SOUND.WIN : SoundUtils.SOUND.TAP);
                refresh();
            });
            addView(cell);
        }
        refresh();
    }

    private void refresh() {
        replayStart = 0;
        String key = "moves_" + level;
        int best = records.getInt(key, Integer.MAX_VALUE);
        if (puzzle.solved() && puzzle.moves < best) {
            best = puzzle.moves;
            records.edit().putInt(key, best).apply();
        }
        TextView progress = dialog.findViewById(R.id.laser_progress);
        progress.setText(getContext().getString(R.string.laser_progress, puzzle.mirrors, puzzle.mirrorLimit,
                puzzle.hits, puzzle.targets, puzzle.moves));
        TextView record = dialog.findViewById(R.id.laser_record);
        record.setText(getContext().getString(R.string.laser_record, puzzle.optimal,
                best == Integer.MAX_VALUE ? "—" : String.valueOf(best)));
        if (puzzle.solved()) {
            status.setText(puzzle.moves == puzzle.optimal ? R.string.laser_perfect : R.string.laser_solved);
        } else {
            status.setText(R.string.laser_blocked);
        }
        for (int i = 0; i < getChildCount(); i++) {
            View tile = getChildAt(i);
            int position = (int) tile.getTag();
            char cell = puzzle.cells[position];
            int label = cell == '.' ? R.string.laser_empty : cell == '/' ? R.string.laser_up : R.string.laser_down;
            tile.setContentDescription(getContext().getString(R.string.laser_cell, position / puzzle.size,
                    position % puzzle.size, getContext().getString(label)));
            tile.setEnabled(!puzzle.solved());
        }
        invalidate();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int side = MeasureSpec.getSize(widthSpec);
        setMeasuredDimension(side, side);
        int tile = MeasureSpec.makeMeasureSpec(side / puzzle.size, MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).measure(tile, tile);
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int size = puzzle.size;
        for (int i = 0; i < getChildCount(); i++) {
            View tile = getChildAt(i);
            int position = (int) tile.getTag();
            int x = position % size;
            int y = position / size;
            tile.layout(x * getWidth() / size, y * getHeight() / size,
                    (x + 1) * getWidth() / size, (y + 1) * getHeight() / size);
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        int size = puzzle.size;
        float scale = getWidth() / (float) size;
        canvas.save();
        canvas.scale(scale, scale);
        canvas.translate(.5f, .5f);
        for (int i = 0; i < puzzle.cells.length; i++) {
            float x = i % size;
            float y = i / size;
            if (x == 0 || y == 0 || x == size - 1 || y == size - 1) continue;
            paint.setColor(puzzle.cells[i] == '#' ? 0xFF65768A : 0xFFE9F2F8);
            canvas.drawRoundRect(x - .46f, y - .46f, x + .46f, y + .46f, .1f, .1f, paint);
        }
        float distance = replayStart == 0 ? Float.MAX_VALUE : (SystemClock.uptimeMillis() - replayStart) / 205f;
        for (int i = 0; i < puzzle.rays.size(); i++) drawRay(canvas, puzzle.rays.get(i), BEAMS[i], distance);
        for (int i = 0; i < puzzle.cells.length; i++) {
            char cell = puzzle.cells[i];
            float x = i % size;
            float y = i / size;
            if (cell == 'o' && !puzzle.lit[i]) {
                drawTarget(canvas, x, y, 0xFF65768A);
            } else if (cell == '/' || cell == '\\') {
                paint.setColor(MIRROR);
                paint.setStrokeWidth(.12f);
                float offset = cell == '/' ? .32f : -.32f;
                canvas.drawLine(x - .32f, y + offset, x + .32f, y - offset, paint);
            }
        }
        canvas.restore();
    }

    private void drawRay(Canvas canvas, List<Integer> ray, int color, float distance) {
        int size = puzzle.size;
        int start = ray.get(0);
        float x = start % size;
        float y = start / size;
        paint.setColor(color);
        canvas.save();
        canvas.translate(x, y);
        canvas.rotate(90f * LaserPuzzle.SOURCES.indexOf(puzzle.cells[start]));
        canvas.drawPath(arrow, paint);
        canvas.restore();
        paint.setStrokeWidth(.075f);
        int end = ray.get(ray.size() - 1);
        boolean arrived = distance >= ray.size() - 1;
        if (!arrived) postInvalidateOnAnimation();
        for (int i = 1; i < ray.size() && distance > i - 1; i++) {
            int position = ray.get(i);
            float fraction = Math.min(1, distance - (i - 1));
            if (position == end && puzzle.cells[end] != 'o') fraction = Math.min(.56f, fraction);
            float nextX = x + (position % size - x) * fraction;
            float nextY = y + (position / size - y) * fraction;
            canvas.drawLine(x, y, nextX, nextY, paint);
            x = nextX;
            y = nextY;
        }
        if (puzzle.cells[end] == 'o') {
            drawTarget(canvas, end % size, end / size, arrived ? color : 0xFF65768A);
        } else if (arrived) {
            canvas.drawLine(x - .10f, y - .10f, x + .10f, y + .10f, paint);
            canvas.drawLine(x - .10f, y + .10f, x + .10f, y - .10f, paint);
        }
    }

    private void drawTarget(Canvas canvas, float x, float y, int color) {
        paint.setColor(color);
        paint.setStrokeWidth(.08f);
        paint.setStyle(Paint.Style.STROKE);
        canvas.drawCircle(x, y, .25f, paint);
        paint.setStyle(Paint.Style.FILL);
    }
}
