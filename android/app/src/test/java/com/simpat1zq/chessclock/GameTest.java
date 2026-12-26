package com.simpat1zq.chessclock;

import static org.junit.Assert.*;

import org.junit.Test;

public class GameTest {
    private static Game game(int bonusSec, int mode) {
        Game g = new Game(60_000, 60_000, bonusSec * 1000L, mode);
        g.start(Game.LEFT, 1000);
        return g;
    }

    @Test public void incrementIsAddedAfterTheMove() {
        Game g = game(3, Game.INCREMENT);
        assertEquals(50_000, g.remaining(Game.LEFT, 11_000));
        assertTrue(g.press(Game.LEFT, 11_000));
        assertEquals(53_000, g.remaining(Game.LEFT, 90_000));
        assertEquals(Game.RIGHT, g.active());
        assertEquals(1, g.moves(Game.LEFT));
    }

    @Test public void delayWaitsAndIsNeverSavedUp() {
        Game g = game(5, Game.DELAY);
        assertEquals(60_000, g.remaining(Game.LEFT, 5000));
        assertEquals(1000, g.delayLeft(5000));
        assertEquals(58_000, g.remaining(Game.LEFT, 8000));
        g.press(Game.LEFT, 8000);
        assertEquals(58_000, g.remaining(Game.LEFT, 8000));
        assertEquals(5000, g.delayLeft(8000));
    }

    @Test public void bronsteinGivesBackOnlyWhatWasUsed() {
        Game g = game(5, Game.BRONSTEIN);
        g.press(Game.LEFT, 3000);
        assertEquals(60_000, g.remaining(Game.LEFT, 3000));
        g.press(Game.RIGHT, 13_000);
        assertEquals(55_000, g.remaining(Game.RIGHT, 13_000));
    }

    @Test public void theWrongPlayersPressDoesNothing() {
        Game g = game(3, Game.INCREMENT);
        assertFalse(g.press(Game.RIGHT, 5000));
        assertEquals(Game.LEFT, g.active());
        assertEquals(0, g.moves(Game.RIGHT));
    }

    @Test public void pausingStopsTimeAndTheDelay() {
        Game g = game(5, Game.DELAY);
        g.pause(4000);
        assertEquals(2000, g.delayLeft(500_000));
        g.resume(500_000);
        assertEquals(59_000, g.remaining(Game.LEFT, 503_000));
    }

    @Test public void runningOutEndsTheGameEvenIfPressedLate() {
        Game g = game(3, Game.INCREMENT);
        assertFalse(g.checkFlag(60_999));
        assertFalse(g.press(Game.LEFT, 61_000));
        assertEquals(Game.LEFT, g.flagged());
        assertEquals(0, g.remaining(Game.LEFT, 99_000));
        assertFalse(g.running());
        g.adjust(Game.LEFT, 10_000, 99_000);
        assertEquals(Game.NONE, g.flagged());
        assertEquals(10_000, g.remaining(Game.LEFT, 99_000));
    }

    @Test public void adjustingMidTurnChangesWhatIsShown() {
        Game g = game(0, Game.INCREMENT);
        g.pause(11_000);
        g.adjust(Game.LEFT, 60_000, 12_000);
        assertEquals(110_000, g.remaining(Game.LEFT, 12_000));
        g.adjust(Game.LEFT, -999_000, 12_000);
        assertEquals(1000, g.remaining(Game.LEFT, 12_000));
    }

    @Test public void savingKeepsTheGame() {
        Game g = game(3, Game.BRONSTEIN);
        g.press(Game.LEFT, 9000);
        g.pause(12_000);
        Game h = Game.load(g.save());
        assertEquals(g.save(), h.save());
        assertEquals(57_000, h.remaining(Game.RIGHT, 1));
        assertNull(Game.load("junk"));
        assertNull(Game.load(null));
    }

    @Test public void timesReadLikeAClock() {
        assertEquals("5:00", Game.format(300_000));
        assertEquals("5:00", Game.format(299_001));
        assertEquals("4:59", Game.format(299_000));
        assertEquals("0:20", Game.format(20_000));
        assertEquals("19.9", Game.format(19_999));
        assertEquals("0.0", Game.format(0));
        assertEquals("1:30:00", Game.format(5_400_000));
    }
}
