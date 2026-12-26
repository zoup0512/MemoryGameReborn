package com.cube.memorygames.ui;

import com.cube.memorygames.logic.GameRandom;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public class Game20QuestionTest {
    @Test public void localAnswersStayBalancedEvenWhenInkAndWordAgree() {
        GameRandom.init(20261226L);
        int matches = 0;
        int sameInk = 0;
        int sameInkMatches = 0;
        for (int i = 0; i < 12000; i++) {
            Game20Question card = Game20Question.next(6, false);
            assertTrue(card.shapeColor >= 0 && card.shapeColor < 6);
            assertEquals(card.word == card.shapeColor, card.matches());
            if (card.matches()) matches++;
            if (card.word == card.ink) {
                sameInk++;
                if (card.matches()) sameInkMatches++;
            }
        }
        assertEquals(0.5, matches / 12000.0, 0.02);
        assertEquals(0.5, (double) sameInkMatches / sameInk, 0.05);
    }

    @Test public void onlineCardsFollowThePreviousClientForTheEntireRound() {
        GameRandom.init(8327L);
        Random legacy = new Random(8327L);
        for (int i = 0; i < 200; i++) {
            int ink = legacy.nextInt(6);
            int word = legacy.nextInt(6);
            boolean mismatch = legacy.nextBoolean() && ink != word;
            Game20Question card = Game20Question.next(6, true);
            assertEquals(ink, card.ink);
            assertEquals(word, card.word);
            assertEquals(mismatch ? ink : word, card.shapeColor);
            assertEquals(!mismatch, card.matches());
            assertEquals(legacy.nextInt(7), card.shape);
        }
    }
}
