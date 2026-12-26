package com.simpat1zq.chessclock;

/**
 * Notices that the phone has left the clock: the magnet no longer reads like either button,
 * or the phone has tilted away from how it stood. No Android classes, so it can be unit tested.
 */
final class HolderWatch {
    private static final float MAX_TILT = 12f;
    private static final long FIELD_NS = 600_000_000L, TILT_NS = 600_000_000L, BACK_NS = 500_000_000L;

    private final float[] stand = new float[3];
    private boolean haveStand, off;
    private long badField = -1, badTilt = -1, goodSince = -1, offStart;

    /** Remembers how the phone stands now. */
    void setStand(float[] g) {
        System.arraycopy(g, 0, stand, 0, 3);
        haveStand = true;
    }

    void forgetStand() { haveStand = false; }

    void reset() {
        off = false;
        badField = badTilt = goodSince = -1;
    }

    boolean isOff() { return off; }

    /** When the reading first looked wrong, on the sensor's own clock. */
    long offStart() { return offStart; }

    static boolean nearAButton(float pos) {
        float a = Math.abs(pos);
        return a > 0.35f && a < 1.7f;
    }

    static float angle(float[] a, float[] b) {
        double dot = a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
        double size = Math.sqrt((a[0] * a[0] + a[1] * a[1] + a[2] * a[2])
                * (double) (b[0] * b[0] + b[1] * b[1] + b[2] * b[2]));
        return size < 1e-6 ? 0 : (float) Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, dot / size))));
    }

    /** pos is -1 at the left button's reading and +1 at the right's. Returns true when it has just left. */
    boolean update(float pos, float[] g, long t) {
        boolean field = !nearAButton(pos), tilt = haveStand && angle(stand, g) > MAX_TILT;
        badField = field ? (badField < 0 ? t : badField) : -1;
        badTilt = tilt ? (badTilt < 0 ? t : badTilt) : -1;
        if (off) {
            if (field || tilt) goodSince = -1;
            else if (goodSince < 0) goodSince = t;
            else if (t - goodSince >= BACK_NS) reset();
            return false;
        }
        if ((field && t - badField >= FIELD_NS) || (tilt && t - badTilt >= TILT_NS)) {
            offStart = Math.min(field ? badField : t, tilt ? badTilt : t);
            off = true;
            goodSince = -1;
            return true;
        }
        return false;
    }
}
