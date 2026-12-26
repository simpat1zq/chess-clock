package com.simpat1zq.chessclock;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Scrolling plot of the last few seconds of the vertical field. */
final class FieldGraph extends View {
    private final float[] data = new float[400];
    private int head, count;
    private float left = Float.NaN, right = Float.NaN;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mark = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;

    FieldGraph(Context c) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
        line.setColor(0xFFF4F1EA);
        line.setStrokeWidth(2 * dp);
        mark.setStrokeWidth(1.5f * dp);
        mark.setTextSize(12 * dp);
        setBackgroundColor(0xFF1F2A37);
    }

    void add(float v) {
        data[head] = v;
        head = (head + 1) % data.length;
        if (count < data.length) count++;
        postInvalidateOnAnimation();
    }

    /** Highest minus lowest reading on the graph. */
    float swing() {
        if (count == 0) return 0;
        float lo = data[0], hi = data[0];
        for (int i = 1; i < count; i++) {
            lo = Math.min(lo, data[i]);
            hi = Math.max(hi, data[i]);
        }
        return hi - lo;
    }

    void setMarks(float l, float r) {
        left = l;
        right = r;
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (count < 2) return;
        float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
        for (int i = 0; i < count; i++) {
            lo = Math.min(lo, data[i]);
            hi = Math.max(hi, data[i]);
        }
        if (!Float.isNaN(left)) { lo = Math.min(lo, left); hi = Math.max(hi, left); }
        if (!Float.isNaN(right)) { lo = Math.min(lo, right); hi = Math.max(hi, right); }
        // Never zoom in past 20 µT, so sensor noise doesn't look like a signal.
        float mid = (lo + hi) / 2, half = Math.max((hi - lo) / 2, 10) * 1.15f;
        drawMark(c, left, "Left", 0xFF5AB4F0, mid, half);
        drawMark(c, right, "Right", 0xFFE0A030, mid, half);
        float px = 0, py = 0;
        for (int i = 0; i < count; i++) {
            float v = data[(head - count + i + data.length) % data.length];
            float x = getWidth() * (float) i / (data.length - 1), y = y(v, mid, half);
            if (i > 0) c.drawLine(px, py, x, y, line);
            px = x;
            py = y;
        }
    }

    private void drawMark(Canvas c, float v, String label, int color, float mid, float half) {
        if (Float.isNaN(v)) return;
        mark.setColor(color);
        float y = y(v, mid, half);
        c.drawLine(0, y, getWidth(), y, mark);
        c.drawText(label, 6 * dp, y < 18 * dp ? y + 14 * dp : y - 4 * dp, mark);
    }

    private float y(float v, float mid, float half) {
        return getHeight() / 2f - (v - mid) / half * getHeight() / 2f;
    }
}
