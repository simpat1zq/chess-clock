package com.simpat1zq.chessclock;

import static org.junit.Assert.*;

import org.junit.Test;

public class RockerDetectorTest {
    private static final long MS = 1_000_000L;

    @Test public void turningTheClockDoesNotChangeTheVerticalField() {
        // Phone leaning back 60 degrees; world field turned through a full circle.
        double t = Math.toRadians(60);
        for (int a = 0; a < 360; a += 15) {
            double e = 22 * Math.cos(Math.toRadians(a)), n = 22 * Math.sin(Math.toRadians(a)), u = -43;
            float my = (float) (n * Math.cos(t) + u * Math.sin(t));
            float mz = (float) (-n * Math.sin(t) + u * Math.cos(t));
            float gy = (float) (9.81 * Math.sin(t)), gz = (float) (9.81 * Math.cos(t));
            assertEquals(-43f, RockerDetector.vertical((float) e, my, mz, 0, gy, gz), 0.01f);
        }
    }

    @Test public void rejectsWeakCalibration() {
        RockerDetector d = new RockerDetector();
        assertFalse(d.calibrate(10, 15));
        assertFalse(d.update(10, 0));
        assertTrue(d.calibrate(10, -30));
    }

    @Test public void switchesOnlyAfterHoldAndOnlyOnce() {
        RockerDetector d = new RockerDetector();
        d.calibrate(40, -40);
        assertFalse(d.update(38, 0));
        assertTrue(d.update(38, 30 * MS));
        assertEquals(0, d.changedAt());
        assertEquals(RockerDetector.LEFT, d.side());
        assertFalse(d.update(38, 60 * MS));
        // A 10 ms glitch is ignored.
        assertFalse(d.update(-40, 70 * MS));
        assertFalse(d.update(-40, 80 * MS));
        assertFalse(d.update(38, 90 * MS));
        assertFalse(d.update(-40, 100 * MS));
        assertTrue(d.update(-40, 130 * MS));
        assertEquals(RockerDetector.RIGHT, d.side());
    }

    @Test public void middleKeepsTheLastSide() {
        RockerDetector d = new RockerDetector();
        d.calibrate(40, -40);
        d.update(40, 0);
        d.update(40, 30 * MS);
        assertFalse(d.update(0, 60 * MS));
        assertFalse(d.update(0, 900 * MS));
        assertEquals(RockerDetector.LEFT, d.side());
    }
}
