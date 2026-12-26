package com.cube.memorygames.games;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** A practice board uses row-major positions, independent of the online random stream. */
final class GridTrainingRound {
    static final int SIDE = 4;
    static final int CELL_COUNT = SIDE * SIDE;
    static final int TARGET_COUNT = 4;

    enum Mode { SEQUENCE, BATCH, DISTRACTORS, TIMED, TURNS, MIRROR, PREDICT }

    enum Move {
        RIGHT, LEFT, FLIP_ROWS, FLIP_COLUMNS;

        int destination(int position) {
            int row = position / SIDE;
            int column = position % SIDE;
            int last = SIDE - 1;
            switch (this) {
                case RIGHT: return column * SIDE + last - row;
                case LEFT: return (last - column) * SIDE + row;
                case FLIP_ROWS: return (last - row) * SIDE + column;
                case FLIP_COLUMNS: return row * SIDE + last - column;
                default: throw new AssertionError(this);
            }
        }
    }

    final Mode mode;
    final List<Integer> targets;
    final List<Integer> distractors;
    final List<Integer> answers = new ArrayList<>();
    final Move[] moves;
    private final List<Integer> hits = new ArrayList<>();
    private int miss = -1;

    GridTrainingRound(Mode mode, Random random) {
        this.mode = mode;
        moves = chooseMoves(mode, random);
        List<Integer> cells = new ArrayList<>();
        for (int position = 0; position < CELL_COUNT; position++) cells.add(position);
        Collections.shuffle(cells, random);
        targets = cells.subList(0, TARGET_COUNT);
        distractors = cells.subList(TARGET_COUNT, TARGET_COUNT + 3);
        for (int position : targets) {
            for (Move move : moves) position = move.destination(position);
            answers.add(position);
        }
    }

    private static Move[] chooseMoves(Mode mode, Random random) {
        if (mode == Mode.MIRROR) {
            return new Move[]{random.nextBoolean() ? Move.FLIP_ROWS : Move.FLIP_COLUMNS};
        }
        Move turn = random.nextBoolean() ? Move.RIGHT : Move.LEFT;
        if (mode == Mode.PREDICT) return new Move[]{turn};
        if (mode == Mode.TURNS) {
            return random.nextBoolean() ? new Move[]{turn, turn} : new Move[]{turn, turn, turn};
        }
        return new Move[0];
    }

    void reset() {
        hits.clear();
        miss = -1;
    }

    void tap(int position) {
        if (miss >= 0 || complete() || hits.contains(position)) return;
        int index = answers.indexOf(position);
        if (index < 0 || (mode == Mode.SEQUENCE && index != hits.size())) {
            miss = position;
        } else {
            hits.add(position);
        }
    }

    boolean complete() { return hits.size() == TARGET_COUNT; }
    int correctCount() { return hits.size(); }
    int mistake() { return miss; }
    boolean correct(int position) { return hits.contains(position); }
}
