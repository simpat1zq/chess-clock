package com.simpat1zq.chessclock;

/** The clock's arithmetic. Times are milliseconds. No Android classes, so it can be unit tested. */
final class Game {
    static final int NONE = 0, LEFT = 1, RIGHT = 2;
    /** Bonus kinds: added after each move, waited before counting, or time used given back. */
    static final int INCREMENT = 0, DELAY = 1, BRONSTEIN = 2;

    private final long[] bank = new long[3];
    private final int[] moves = new int[3];
    private long bonus, since, used;
    private int mode, active = NONE, flagged = NONE;
    private boolean running;

    Game(long leftMs, long rightMs, long bonusMs, int mode) {
        bank[LEFT] = leftMs;
        bank[RIGHT] = rightMs;
        bonus = bonusMs;
        this.mode = mode;
    }

    static int other(int side) { return side == LEFT ? RIGHT : side == RIGHT ? LEFT : NONE; }

    int active() { return active; }
    int flagged() { return flagged; }
    int moves(int side) { return moves[side]; }
    boolean running() { return running; }
    boolean started() { return active != NONE; }

    private long usedThisTurn(long now) { return used + (running ? now - since : 0); }

    private long charge(int side, long now) {
        if (side != active) return 0;
        long u = usedThisTurn(now);
        return mode == DELAY ? Math.max(0, u - bonus) : u;
    }

    long remaining(int side, long now) { return Math.max(0, bank[side] - charge(side, now)); }

    /** What is left of the free seconds before this turn starts to count. */
    long delayLeft(long now) {
        return mode == DELAY && active != NONE ? Math.max(0, bonus - usedThisTurn(now)) : 0;
    }

    void start(int first, long now) {
        active = first;
        used = 0;
        since = now;
        running = true;
    }

    /** The player on this side has pressed. Returns false if it wasn't their turn. */
    boolean press(int side, long now) {
        if (side != active || flagged != NONE || checkFlag(now)) return false;
        long spent = usedThisTurn(now);
        bank[side] = remaining(side, now);
        if (mode == INCREMENT) bank[side] += bonus;
        else if (mode == BRONSTEIN) bank[side] += Math.min(spent, bonus);
        moves[side]++;
        active = other(side);
        used = 0;
        since = now;
        return true;
    }

    /** Stops the clock if the running side is out of time. Returns true when it just ran out. */
    boolean checkFlag(long now) {
        if (!running || flagged != NONE || remaining(active, now) > 0) return false;
        pause(now);
        flagged = active;
        return true;
    }

    void pause(long now) {
        if (!running) return;
        used += now - since;
        running = false;
    }

    void resume(long now) {
        if (running || active == NONE || flagged != NONE) return;
        since = now;
        running = true;
    }

    /** Changes a side's time while stopped. Never leaves less than one second. */
    void adjust(int side, long delta, long now) {
        long left = Math.max(1000, remaining(side, now) + delta);
        bank[side] = left + charge(side, now);
        if (flagged == side && delta > 0) flagged = NONE;
    }

    String save() {
        return bank[LEFT] + "," + bank[RIGHT] + "," + moves[LEFT] + "," + moves[RIGHT] + "," + bonus + ","
                + mode + "," + active + "," + flagged + "," + used + "," + since + "," + (running ? 1 : 0);
    }

    /** Returns null if the text isn't a saved game. */
    static Game load(String s) {
        if (s == null) return null;
        String[] p = s.split(",");
        if (p.length != 11) return null;
        try {
            Game g = new Game(Long.parseLong(p[0]), Long.parseLong(p[1]), Long.parseLong(p[4]), Integer.parseInt(p[5]));
            g.moves[LEFT] = Integer.parseInt(p[2]);
            g.moves[RIGHT] = Integer.parseInt(p[3]);
            g.active = Integer.parseInt(p[6]);
            g.flagged = Integer.parseInt(p[7]);
            g.used = Long.parseLong(p[8]);
            g.since = Long.parseLong(p[9]);
            g.running = p[10].equals("1");
            return g;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static String format(long ms) {
        if (ms < 20_000) return ms / 1000 + "." + ms % 1000 / 100;
        long s = (ms + 999) / 1000;
        return s >= 3600 ? String.format(java.util.Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format(java.util.Locale.US, "%d:%02d", s / 60, s % 60);
    }
}
