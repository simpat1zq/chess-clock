package com.simpat1zq.chessclock;

import static org.junit.Assert.*;

import org.junit.Test;

public class HolderWatchTest {
    private static final long MS = 1_000_000L;
    private final float[] upright = {0, 8.9f, 4.1f};

    private static boolean run(HolderWatch w, float pos, float[] g, long from, long to) {
        boolean left = false;
        for (long t = from; t < to; t += 10) left |= w.update(pos, g, t * MS);
        return left;
    }

    @Test public void normalPressesAreNotLeaving() {
        HolderWatch w = new HolderWatch();
        w.setStand(upright);
        long t = 0;
        for (int i = 0; i < 20; i++) {
            assertFalse(run(w, i % 2 == 0 ? -1 : 1, upright, t, t + 300));
            assertFalse(run(w, 0, upright, t + 300, t + 500));
            t += 500;
        }
    }

    @Test public void losingTheMagnetIsLeavingAndComingBackCounts() {
        HolderWatch w = new HolderWatch();
        assertTrue(run(w, -2.4f, upright, 0, 700));
        assertEquals(0, w.offStart());
        assertTrue(w.isOff());
        run(w, 1, upright, 700, 1300);
        assertFalse(w.isOff());
    }

    @Test public void tiltingAwayIsLeaving() {
        HolderWatch w = new HolderWatch();
        w.setStand(upright);
        assertFalse(run(w, 1, new float[]{0.8f, 8.7f, 4.4f}, 0, 2000));
        assertTrue(run(w, 1, new float[]{0, 2, 9.6f}, 2000, 2700));
    }
}
