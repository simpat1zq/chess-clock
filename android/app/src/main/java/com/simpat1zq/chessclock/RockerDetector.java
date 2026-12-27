package com.simpat1zq.chessclock;

/**
 * Decides which side of the rocker is down from the vertical magnetic field.
 * No Android classes here, so it can be unit tested.
 */
final class RockerDetector {
    static final int NONE = 0, LEFT = 1, RIGHT = 2;

    /** Smallest left/right difference (µT) that is worth trusting. */
    static final float MIN_GAP = 10f;
    /** A weak signal must hold on the new side this long before it counts. */
    static final long HOLD_NS = 25_000_000L;
    /** Above this difference noise can't look like a press, so two readings in a row are enough. */
    private static final float STRONG_GAP = 100f;
    /** Fraction of the half-gap around the midpoint that changes nothing. */
    private static final float DEAD_ZONE = 0.3f;

    private float left, right;
    private boolean calibrated;
    private int side = NONE, candidate = NONE;
    private long candidateSince, changedAt;

    /** Part of the field along gravity: unchanged when the clock is turned on the table. */
    static float vertical(float mx, float my, float mz, float gx, float gy, float gz) {
        double g = Math.sqrt(gx * gx + gy * gy + gz * gz);
        if (g < 1e-3) return Float.NaN;
        return (float) ((mx * gx + my * gy + mz * gz) / g);
    }

    /** Returns false, and stays uncalibrated, if the two sides are too alike. */
    boolean calibrate(float leftValue, float rightValue) {
        side = candidate = NONE;
        left = leftValue;
        right = rightValue;
        calibrated = Math.abs(left - right) >= MIN_GAP;
        return calibrated;
    }

    void clear() {
        calibrated = false;
        side = candidate = NONE;
    }

    boolean isCalibrated() { return calibrated; }

    int side() { return side; }

    /** When the last press was first seen, on the sensor's clock. */
    long changedAt() { return changedAt; }

    /** Forgets which side is down, as when the phone leaves the clock. */
    void forgetSide() { side = candidate = NONE; }

    /** Follows small shifts of the readings without losing which side is down. */
    void move(float leftValue, float rightValue) {
        left = leftValue;
        right = rightValue;
    }

    /** -1 at the left reading, +1 at the right reading. */
    float position(float v) { return (v - (left + right) / 2f) / ((right - left) / 2f); }

    /** Feeds one reading. Returns true when the pressed side changed. */
    boolean update(float v, long timeNs) {
        if (!calibrated || Float.isNaN(v)) return false;
        float pos = position(v);
        // Far outside both readings, the phone isn't in the clock, so it isn't a press.
        int now = Math.abs(pos) > 1.7f ? NONE : pos < -DEAD_ZONE ? LEFT : pos > DEAD_ZONE ? RIGHT : NONE;
        if (now == NONE || now == side) {
            candidate = NONE;
            return false;
        }
        if (now != candidate) {
            candidate = now;
            candidateSince = timeNs;
            return false;
        }
        if (Math.abs(left - right) < STRONG_GAP && timeNs - candidateSince < HOLD_NS) return false;
        side = now;
        changedAt = candidateSince;
        candidate = NONE;
        return true;
    }
}
