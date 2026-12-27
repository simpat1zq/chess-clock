package com.simpat1zq.chessclock;

import static org.junit.Assert.*;

import org.junit.Test;

public class SeatTest {
    private static final long MS = 1_000_000L;
    private static final float[] UP = {0, 0.9f, 0.42f};
    private long t;

    private static float[] along(float v) { return new float[]{0, v * 0.9f, v * 0.42f}; }

    private int feed(Seat s, float v, float shake, long ms) {
        int last = Seat.NOTHING;
        for (long end = t + ms * MS; t < end; t += 10 * MS) {
            s.gyro(shake, t);
            int e = s.update(along(v), UP, v, t);
            if (e != Seat.NOTHING) last = e;
        }
        return last;
    }

    private static Seat seat(float left, float right) {
        Seat s = new Seat();
        s.set(left, right, along(left), along(right), UP);
        return s;
    }

    @Test public void hardFastPlayIsNotALift() {
        Seat s = seat(700, 1700);
        for (int i = 0; i < 60; i++) {
            assertEquals(Seat.NOTHING, feed(s, 1200, 0.3f, 40));
            s.pressed(t);
            assertEquals(Seat.NOTHING, feed(s, i % 2 == 0 ? 700 : 1700, 0.1f, 160));
        }
    }

    @Test public void aBumpedTableIsNotALift() {
        Seat s = seat(700, 1700);
        for (int i = 0; i < 10; i++) {
            assertEquals(Seat.NOTHING, feed(s, 700, 0.2f, 400));
            assertEquals(Seat.NOTHING, feed(s, 700, 0.004f, 400));
        }
    }

    @Test public void aReadingBetweenTheOldLooseLimitsIsALift() {
        Seat s = seat(700, 1700);
        assertEquals(Seat.LIFTED, feed(s, 380, 0.004f, 400));
    }

    @Test public void shufflingThePhoneIntoPlaceIsNotLearned() {
        Seat s = seat(700, 1700);
        s.restart();
        feed(s, 2300, 0.004f, 900);
        assertEquals(Seat.LEARNING, s.state());
        feed(s, 1500, 0.004f, 400);
        feed(s, 2000, 0.004f, 400);
        assertEquals(Seat.LEARNING, s.state());
    }

    @Test public void learnsWithTheRightSideLower() {
        Seat s = seat(500, -500);
        s.restart();
        feed(s, 100, 0.004f, 900);
        feed(s, -800, 0.004f, 400);
        assertTrue(s.halfLearned());
        assertEquals(Seat.LEARNED, feed(s, 100, 0.004f, 400));
        assertEquals(100, s.left(), 2);
        assertEquals(-800, s.right(), 2);
    }

    @Test public void followsSmallShiftsAndIsSaved() {
        Seat s = seat(700, 1700);
        feed(s, 780, 0.004f, 5000);
        assertEquals(780, s.left(), 5);
        assertEquals(1700, s.right(), 1);
        Seat u = new Seat();
        assertTrue(u.load(s.save()));
        assertEquals(s.save(), u.save());
        assertEquals(Seat.OUT, u.state());
        assertFalse(u.load("junk"));
    }
}
