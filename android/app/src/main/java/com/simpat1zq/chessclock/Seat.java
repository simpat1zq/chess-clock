package com.simpat1zq.chessclock;

/**
 * Knows whether the phone is sitting in the clock, and lines the button readings up again when it
 * goes back in a little differently. No Android classes, so it can be unit tested.
 *
 * Three things say the phone was lifted: the field matches neither button, it leans differently, or
 * it trembles the way a hand does. Any one alone can miss a lift.
 */
final class Seat {
    /** OUT: not in the clock, or not known yet. LEARNING: it's in, but the readings moved. IN: ready. */
    static final int OUT = 0, LEARNING = 1, IN = 2;
    static final int NOTHING = 0, LIFTED = 1, CHANGED = 2, LEARNED = 3;

    private static final long MS = 1_000_000L;
    private static final float TREMBLE = 0.03f, LIFT_TILT = 5f, SEAT_TILT = 15f;

    /** The field with each button down, in the phone's own axes, and its vertical part. */
    private final float[][] level = new float[3][3];
    private final float[] vertical = {0, Float.NaN, Float.NaN};
    private boolean haveLevels, haveLean;
    private final float[] lean = new float[3];

    private int state = OUT;
    private final float[] stand = new float[3];
    private boolean haveStand, haveGyro;
    private long lastLoud = Long.MIN_VALUE / 2, loudSince, lastPress = Long.MIN_VALUE / 2;
    private long badField = -1, badTilt = -1, badLean = -1, liftedAt;

    // The steady stretch being watched, and the two readings found so far while learning.
    private long steadySince = -1;
    private float steadyMin, steadyMax;
    private final float[] sum = new float[4];
    private int count;
    private float[] first, second;

    boolean known() { return !Float.isNaN(vertical[1]); }
    int state() { return state; }
    float left() { return vertical[1]; }
    float right() { return vertical[2]; }
    /** While learning: one button has been read and the other is wanted. */
    boolean halfLearned() { return state == LEARNING && second != null; }
    /** When the lift began, on the sensor's clock. */
    long liftedAt() { return liftedAt; }

    /** From the set-up screen, with the phone in the clock. */
    void set(float vLeft, float vRight, float[] left, float[] right, float[] g) {
        vertical[1] = vLeft;
        vertical[2] = vRight;
        System.arraycopy(left, 0, level[1], 0, 3);
        System.arraycopy(right, 0, level[2], 0, 3);
        System.arraycopy(g, 0, lean, 0, 3);
        haveLevels = haveLean = true;
        enter(IN);
    }

    /** Only the vertical readings, from an older version. The rest is learned at the next seating. */
    void setOld(float vLeft, float vRight) {
        vertical[1] = vLeft;
        vertical[2] = vRight;
    }

    String save() {
        if (!haveLevels || !haveLean) return null;
        StringBuilder s = new StringBuilder(vertical[1] + "," + vertical[2]);
        for (float[] a : new float[][]{level[1], level[2], lean}) for (float f : a) s.append(',').append(f);
        return s.toString();
    }

    boolean load(String s) {
        if (s == null) return false;
        String[] p = s.split(",");
        if (p.length != 11) return false;
        float[] f = new float[11];
        try {
            for (int i = 0; i < 11; i++) f[i] = Float.parseFloat(p[i]);
        } catch (NumberFormatException e) {
            return false;
        }
        set(f[0], f[1], new float[]{f[2], f[3], f[4]}, new float[]{f[5], f[6], f[7]}, new float[]{f[8], f[9], f[10]});
        restart();
        return true;
    }

    /** After a break, nothing is known until the readings match again. */
    void restart() { enter(OUT); }

    /** How the clock leans is taken afresh, as when a game starts on another table. */
    void standAgain() {
        haveStand = false;
        badTilt = -1;
    }

    void pressed(long t) { lastPress = t; }

    /** Turning rate, in radians a second. */
    void gyro(float rate, long t) {
        haveGyro = true;
        if (rate < TREMBLE) return;
        if (t - lastLoud > 150 * MS) loudSince = t;
        lastLoud = t;
    }

    private long movingFor(long t) { return t - lastLoud <= 150 * MS ? t - loudSince : 0; }

    private void enter(int s) {
        state = s;
        haveStand = false;
        badField = badTilt = badLean = -1;
        first = second = null;
        steadySince = -1;
    }

    static float angle(float[] a, float[] b) {
        double dot = a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
        double size = Math.sqrt((a[0] * a[0] + a[1] * a[1] + a[2] * a[2])
                * (double) (b[0] * b[0] + b[1] * b[1] + b[2] * b[2]));
        return size < 1e-6 ? 0 : (float) Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, dot / size))));
    }

    private static float distance(float[] a, float[] b) {
        double x = a[0] - b[0], y = a[1] - b[1], z = a[2] - b[2];
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    private float gap() { return distance(level[1], level[2]); }
    private float verticalGap() { return Math.abs(vertical[2] - vertical[1]); }

    private int nearest(float[] b) { return distance(b, level[1]) <= distance(b, level[2]) ? 1 : 2; }

    /** The spare µT leave room for the Earth's field when the clock is turned. */
    private boolean matches(float[] b, float share, float spare) {
        return haveLevels && distance(b, level[nearest(b)]) <= share * gap() + spare;
    }

    /** Feeds one reading: the field, gravity, and the field's vertical part. */
    int update(float[] b, float[] g, float v, long t) {
        if (!known()) return NOTHING;
        return state == IN ? watch(b, g, v, t) : settle(b, g, v, t);
    }

    private int watch(float[] b, float[] g, float v, long t) {
        long quiet = t - lastLoud;
        if (!haveStand && quiet > 200 * MS) {
            System.arraycopy(g, 0, stand, 0, 3);
            haveStand = true;
        }
        badField = matches(b, 0.2f, 50) ? -1 : badField < 0 ? t : badField;
        badTilt = haveStand && angle(stand, g) > LIFT_TILT ? (badTilt < 0 ? t : badTilt) : -1;
        // Hard, quick presses shake the clock too, so trembling only counts between presses.
        boolean held = movingFor(t) >= 700 * MS && t - lastPress >= 700 * MS;
        // Neither does the magnet stopping short in fast play.
        boolean field = badField >= 0 && t - badField >= 350 * MS && t - lastPress >= 500 * MS, tilt = badTilt >= 0 && t - badTilt >= 300 * MS;
        if (field || tilt || held) {
            liftedAt = t;
            if (badField >= 0) liftedAt = Math.min(liftedAt, badField);
            if (badTilt >= 0) liftedAt = Math.min(liftedAt, badTilt);
            if (movingFor(t) > 0) liftedAt = Math.min(liftedAt, loudSince);
            enter(OUT);
            return LIFTED;
        }
        // Follows the phone if knocks shift it slightly in the holder.
        if (haveGyro && quiet > 300 * MS && badField < 0) {
            int s = nearest(b);
            for (int i = 0; i < 3; i++) level[s][i] += 0.01f * (b[i] - level[s][i]);
            vertical[s] += 0.01f * (v - vertical[s]);
        }
        return NOTHING;
    }

    /** Returns the average {x, y, z, vertical} each time the reading has held still for this long. */
    private float[] steady(float[] b, float v, long t, long hold) {
        float room = Math.max(10, 0.03f * verticalGap());
        if (steadySince >= 0 && Math.max(steadyMax, v) - Math.min(steadyMin, v) > room) steadySince = -1;
        if (steadySince < 0) {
            steadySince = t;
            steadyMin = steadyMax = v;
            count = 0;
            java.util.Arrays.fill(sum, 0);
        }
        steadyMin = Math.min(steadyMin, v);
        steadyMax = Math.max(steadyMax, v);
        for (int i = 0; i < 3; i++) sum[i] += b[i];
        sum[3] += v;
        count++;
        if (t - steadySince < hold) return null;
        float[] mean = new float[4];
        for (int i = 0; i < 4; i++) mean[i] = sum[i] / count;
        steadySince = -1;
        return mean;
    }

    private int settle(float[] b, float[] g, float v, long t) {
        boolean wrongLean = haveLean && angle(lean, g) > SEAT_TILT;
        if (state == OUT) {
            if (wrongLean || t - lastLoud < 400 * MS) {
                steadySince = -1;
                return NOTHING;
            }
            float[] mean = steady(b, v, t, 400 * MS);
            if (mean == null) return NOTHING;
            boolean same = matches(mean, 0.12f, 30);
            enter(same ? IN : LEARNING);
            if (!same) first = mean;
            return CHANGED;
        }

        badLean = wrongLean ? (badLean < 0 ? t : badLean) : -1;
        if ((badLean >= 0 && t - badLean > 300 * MS) || movingFor(t) > 1000 * MS) {
            enter(OUT);
            return CHANGED;
        }
        // One button, the other, and back again. A phone that is only being shuffled into place
        // doesn't come back to the same reading, so it isn't mistaken for the buttons.
        float[] mean = steady(b, v, t, 200 * MS);
        if (mean == null) return NOTHING;
        if (second == null) {
            if (Math.abs(mean[3] - first[3]) < Math.max(20, 0.4f * verticalGap())) {
                first = mean;
                return NOTHING;
            }
            second = mean;
            return CHANGED;
        }
        float found = Math.abs(second[3] - first[3]);
        if (Math.abs(mean[3] - second[3]) <= Math.max(15, 0.2f * found)) {
            second = mean;
            return NOTHING;
        }
        if (Math.abs(mean[3] - first[3]) > Math.max(15, 0.2f * found)) {
            first = mean;
            second = null;
            return CHANGED;
        }
        // Which one is left follows from set-up: the right button reads higher, or lower, than the left.
        boolean firstIsLeft = (second[3] > mean[3]) == (vertical[2] > vertical[1]);
        float[] l = firstIsLeft ? mean : second, r = firstIsLeft ? second : mean;
        set(l[3], r[3], l, r, g);
        return LEARNED;
    }
}
