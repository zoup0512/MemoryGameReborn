package com.cube.memorygames.games;

import com.cube.memorygames.games.GridTrainingRound.Mode;
import com.cube.memorygames.games.GridTrainingRound.Move;
import java.util.Collections;
import java.util.HashSet;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public class GridTrainingRoundTest {
    @Test public void screenMovesUseRowMajorPositionsAndAreReversible() {
        assertEquals(3, Move.RIGHT.destination(0));
        assertEquals(12, Move.LEFT.destination(0));
        assertEquals(9, Move.FLIP_ROWS.destination(5));
        assertEquals(6, Move.FLIP_COLUMNS.destination(5));
        for (int cell = 0; cell < GridTrainingRound.CELL_COUNT; cell++) {
            assertEquals(cell, Move.RIGHT.destination(Move.LEFT.destination(cell)));
            assertEquals(cell, Move.FLIP_ROWS.destination(Move.FLIP_ROWS.destination(cell)));
            assertEquals(cell, Move.FLIP_COLUMNS.destination(Move.FLIP_COLUMNS.destination(cell)));
        }
    }

    @Test public void allExercisesCanBeSolvedAndRepeatedOnTheSameBoard() {
        Random random = new Random(876);
        for (Mode mode : Mode.values()) {
            for (int i = 0; i < 25; i++) {
                GridTrainingRound round = new GridTrainingRound(mode, random);
                assertEquals(4, new HashSet<>(round.answers).size());
                assertTrue(Collections.disjoint(round.targets, round.distractors));
                for (int answer : round.answers) {
                    assertTrue(answer >= 0 && answer < GridTrainingRound.CELL_COUNT);
                    round.tap(answer);
                    round.tap(answer);
                }
                assertTrue(round.complete());
                round.reset();
                assertEquals(0, round.correctCount());
                for (int answer : round.answers) round.tap(answer);
                assertTrue(round.complete());
            }
        }
    }

    @Test public void sequenceRejectsOutOfOrderTapsAndBatchAllowsThem() {
        GridTrainingRound sequence = new GridTrainingRound(Mode.SEQUENCE, new Random(23));
        int second = sequence.targets.get(1);
        sequence.tap(second);
        sequence.tap(sequence.targets.get(0));
        assertEquals(second, sequence.mistake());
        assertEquals(0, sequence.correctCount());
        sequence.reset();
        assertEquals(-1, sequence.mistake());

        GridTrainingRound batch = new GridTrainingRound(Mode.BATCH, new Random(23));
        batch.tap(batch.targets.get(1));
        assertEquals(1, batch.correctCount());
        assertEquals(-1, batch.mistake());
    }
}
