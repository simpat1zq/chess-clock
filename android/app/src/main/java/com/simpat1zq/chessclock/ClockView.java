package com.simpat1zq.chessclock;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

/** The two big times, one on each half of the screen. */
final class ClockView extends View {
    interface Tap { void onTap(int side); }

    private final Paint fill = new Paint(), digits = new Paint(Paint.ANTI_ALIAS_FLAG),
            small = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final long[] time = new long[3];
    private final int[] moves = new int[3];
    private int lit, flagged;
    private long warnMs, delay;
    private boolean running, shrink;
    private final Tap tap;

    ClockView(Context c, Tap tap) {
        super(c);
        this.tap = tap;
        digits.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        digits.setFontFeatureSettings("tnum");
        digits.setTextAlign(Paint.Align.CENTER);
        small.setTextAlign(Paint.Align.CENTER);
        small.setTextSize(Ui.dp(c, 16));
    }

    /** lit is the side whose clock runs, or will run next. */
    void show(Game g, int lit, long warnMs, long now, boolean small) {
        for (int s = Game.LEFT; s <= Game.RIGHT; s++) {
            time[s] = g.remaining(s, now);
            moves[s] = g.moves(s);
        }
        this.lit = lit;
        this.warnMs = warnMs;
        shrink = small;
        flagged = g.flagged();
        running = g.running();
        delay = g.delayLeft(now);
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        half(c, Game.LEFT, 0);
        half(c, Game.RIGHT, getWidth() / 2f);
        fill.setColor(Ui.BG);
        float t = Ui.dp(getContext(), 2);
        c.drawRect(getWidth() / 2f - t, 0, getWidth() / 2f + t, getHeight(), fill);
    }

    private void half(Canvas c, int side, float x) {
        float w = getWidth() / 2f, h = getHeight(), mid = x + w / 2;
        boolean on = side == lit, low = time[side] <= warnMs;
        int back = flagged == side ? Ui.RED : !on ? Ui.PANEL : low ? Ui.RED : running ? Ui.CREAM : 0xFFB9AF9E;
        int front = flagged == side || (on && low) ? 0xFFFFFFFF : on ? Ui.INK : low ? 0xFFE98A74 : Ui.DIM;
        fill.setColor(back);
        c.drawRect(x, 0, x + w, h, fill);
        String s = Game.format(time[side]);
        // Sized by its shape, not its value, so the digits don't jitter.
        String widest = s.replaceAll("[0-9]", "0");
        digits.setTextSize(100);
        float size = Math.min(100 * w * 0.86f / digits.measureText(widest), h * (shrink ? 0.36f : 0.5f));
        digits.setTextSize(size);
        digits.setColor(front);
        c.drawText(s, mid, h * (shrink ? 0.4f : 0.46f) + size * 0.36f, digits);
        small.setColor(front);
        String note = flagged == side ? "Out of time"
                : on && delay > 0 && running ? "Delay " + (delay + 999) / 1000
                : moves[side] == 1 ? "1 move" : moves[side] + " moves";
        c.drawText(note, mid, h * 0.17f, small);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        // Counts as soon as the finger lands, like a real button.
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            tap.onTap(e.getX() < getWidth() / 2f ? Game.LEFT : Game.RIGHT);
            return true;
        }
        return super.onTouchEvent(e);
    }
}
