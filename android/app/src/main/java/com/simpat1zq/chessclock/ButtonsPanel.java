package com.simpat1zq.chessclock;

import android.content.Context;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/** Learns what the magnet reads with each button down. */
final class ButtonsPanel extends LinearLayout {
    interface Host {
        /** Each is {x, y, z, vertical}. */
        void learned(float[] left, float[] right);
        void closeButtons();
    }

    /** How long a button must hold still. */
    private static final long STILL_NS = 500_000_000L;

    private final Host host;
    private final FieldGraph graph;
    private final TextView step, detail, next;
    /** 0: waiting for a tap. 1: reading left. 2: waiting for right. 3: done. */
    private int stage;
    private float left, sum, min, max;
    private float[] leftField;
    private final float[] field = new float[3];
    private int count;
    private long lastText, since;
    /** For the speed test once both buttons are known. */
    private final RockerDetector test = new RockerDetector();
    private int presses, readings;
    private long lastPress, fastest, rateStart, rate;

    ButtonsPanel(Context c, Host host) {
        super(c);
        this.host = host;
        setOrientation(VERTICAL);
        setBackgroundColor(Ui.BG);
        setClickable(true);
        int pad = Ui.dp(c, 24);
        setPadding(pad, Ui.dp(c, 8), pad, Ui.dp(c, 16));
        LinearLayout head = Ui.row(c);
        head.addView(Ui.text(c, "Set up the clock buttons", 22, Ui.TEXT), Ui.gap(c, 0, 1));
        head.addView(Ui.button(c, "Close", false, v -> host.closeButtons()), Ui.gap(c, -2, 0));
        addView(head);
        step = Ui.text(c, "", 20, Ui.TEXT);
        step.setPadding(Ui.dp(c, 4), Ui.dp(c, 6), 0, 0);
        addView(step);
        detail = Ui.text(c, "", 14, Ui.DIM);
        detail.setPadding(Ui.dp(c, 4), Ui.dp(c, 4), 0, Ui.dp(c, 6));
        addView(detail);
        graph = new FieldGraph(c);
        addView(graph, new LayoutParams(-1, 0, 1));
        next = Ui.button(c, "", true, v -> tapped());
        LayoutParams np = Ui.gap(c, -2, 0);
        np.topMargin = Ui.dp(c, 12);
        addView(next, np);
        restart("Put the phone in the clock first.");
    }

    void fail(String why) {
        step.setText(why);
        detail.setText("You can still use the app with screen taps. Choose that in Settings.");
        next.setVisibility(GONE);
    }

    private void restart(String why) {
        stage = 0;
        graph.setMarks(Float.NaN, Float.NaN);
        step.setText("1. Press the LEFT button all the way down.");
        detail.setText(why);
        next.setText("Left is down");
    }

    private void tapped() {
        if (stage == 3) {
            host.closeButtons();
            return;
        }
        if (stage != 0) {
            restart("Starting over.");
            return;
        }
        stage = 1;
        clear();
        step.setText("Hold still…");
        next.setText("Start over");
    }

    private void speedTest(float v, long t) {
        if (rateStart == 0) rateStart = t;
        readings++;
        if (t - rateStart >= 1_000_000_000L) {
            rate = Math.round(readings * 1e9 / (t - rateStart));
            rateStart = t;
            readings = 0;
        }
        int before = test.side();
        if (!test.update(v, t) || before == Game.NONE) return;
        presses++;
        long gap = (test.changedAt() - lastPress) / 1_000_000L;
        if (lastPress != 0 && (fastest == 0 || gap < fastest)) fastest = gap;
        lastPress = test.changedAt();
        step.setText("Ready. Press fast to test: " + presses + (presses == 1 ? " press" : " presses"));
        detail.setText((fastest == 0 ? "" : "Fastest " + fastest + " ms apart · ")
                + (rate == 0 ? "" : rate + " readings a second"));
    }

    private void clear() {
        count = 0;
        sum = 0;
        java.util.Arrays.fill(field, 0);
        min = Float.MAX_VALUE;
        max = -Float.MAX_VALUE;
    }

    void reading(float v, float[] b, long t) {
        graph.add(v);
        if (t - lastText > 200_000_000L && (stage == 1 || stage == 2)) {
            lastText = t;
            detail.setText(String.format(Locale.US, "Reading %.0f µT", v));
        }
        if (stage == 3) {
            speedTest(v, t);
            return;
        }
        if (stage != 1 && stage != 2) return;
        // A button that barely moves the reading, or is still moving, doesn't count yet.
        float gap = Math.abs(v - left);
        if (stage == 2 && gap < 2 * RockerDetector.MIN_GAP) {
            clear();
            return;
        }
        if (count++ == 0) since = t;
        sum += v;
        for (int i = 0; i < 3; i++) field[i] += b[i];
        min = Math.min(min, v);
        max = Math.max(max, v);
        if (max - min > (stage == 1 ? 15 : Math.max(8, gap * 0.05f))) {
            clear();
            return;
        }
        if (t - since < STILL_NS) return;
        float mean = sum / count;
        float[] all = {field[0] / count, field[1] / count, field[2] / count, mean};
        clear();
        if (stage == 1) {
            left = mean;
            leftField = all;
            stage = 2;
            graph.setMarks(left, Float.NaN);
            step.setText("2. Now press the RIGHT button all the way down.");
        } else {
            stage = 3;
            graph.setMarks(left, mean);
            step.setText("The buttons are ready.");
            detail.setText(String.format(Locale.US, "They're %.0f µT apart. Aim for 25 or more.", Math.abs(mean - left)));
            test.calibrate(left, mean);
            presses = readings = 0;
            lastPress = fastest = rateStart = rate = 0;
            next.setText("Done");
            host.learned(leftField, all);
        }
    }
}
