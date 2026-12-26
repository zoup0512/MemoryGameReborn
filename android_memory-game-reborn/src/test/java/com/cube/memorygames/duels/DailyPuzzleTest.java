package com.cube.memorygames.duels;

import java.util.Arrays;
import java.util.GregorianCalendar;
import java.util.TimeZone;
import org.junit.Test;
import static org.junit.Assert.*;

public class DailyPuzzleTest {
    @Test public void friendCodeRecreatesEveryQuestionEvenOnAnotherDay() {
        String day = "2026-12-26";
        String code = DailyPuzzle.code(day, 236);
        DailyPuzzle.Invite invite = DailyPuzzle.parse(" " + code + " ", "2027-01-01");
        assertNotNull(invite);
        assertEquals(236, invite.score);
        DailyPuzzle first = new DailyPuzzle(day);
        DailyPuzzle replay = new DailyPuzzle(invite.day);
        assertArrayEquals(first.targets, replay.targets);
        assertArrayEquals(first.numbers, replay.numbers);
        assertArrayEquals(first.words, replay.words);
        assertArrayEquals(first.inks, replay.inks);
        assertArrayEquals(first.circles, replay.circles);
        assertFalse(Arrays.equals(first.numbers, new DailyPuzzle("2026-12-27").numbers));
    }

    @Test public void allThreeBoardsRespectTheirLimits() {
        DailyPuzzle puzzle = new DailyPuzzle("2026-12-25");
        int targets = 0;
        for (boolean target : puzzle.targets) if (target) targets++;
        assertEquals(5, targets);
        Arrays.sort(puzzle.numbers);
        assertEquals(16, puzzle.numbers.length);
        for (int i = 0; i < 16; i++) assertEquals(i + 1, puzzle.numbers[i]);
        for (int i = 0; i < 10; i++) {
            assertNotEquals(puzzle.words[i], puzzle.inks[i]);
            assertTrue(puzzle.words[i] == puzzle.circles[i] || puzzle.inks[i] == puzzle.circles[i]);
        }
        assertEquals(75, DailyPuzzle.schultePoints(15, 7000));
        assertEquals(86, DailyPuzzle.schultePoints(16, 6999));
        assertEquals(80, DailyPuzzle.schultePoints(16, -1));
    }

    @Test public void rejectsInvalidDatesScoresAndCopyErrors() {
        String day = "2026-12-26";
        assertNull(DailyPuzzle.parse(DailyPuzzle.code("2026-02-29", 125), day));
        assertNull(DailyPuzzle.parse(DailyPuzzle.code("2026-12-27", 125), day));
        assertNull(DailyPuzzle.parse(DailyPuzzle.code(day, 301), day));
        assertNull(DailyPuzzle.parse(DailyPuzzle.code(day, 100).replace("-100-", "-101-"), day));
        assertNull(DailyPuzzle.parse("old-format", day));
        assertEquals(0, DailyPuzzle.parse(DailyPuzzle.code(day, 0), day).score);
        assertEquals(300, DailyPuzzle.parse(DailyPuzzle.code(day, 300), day).score);
    }

    @Test public void rotatesAtBeijingMidnight() {
        GregorianCalendar utc = new GregorianCalendar(TimeZone.getTimeZone("UTC"));
        utc.clear();
        utc.set(2026, 11, 31, 16, 0);
        assertEquals("2026-12-31", DailyPuzzle.dayAt(utc.getTimeInMillis() - 1));
        assertEquals("2027-01-01", DailyPuzzle.dayAt(utc.getTimeInMillis()));
    }
}
