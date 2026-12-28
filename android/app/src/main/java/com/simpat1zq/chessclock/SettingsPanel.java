package com.simpat1zq.chessclock;

import android.app.Activity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Time control and options. Rebuilt after each change, keeping the scroll position. */
final class SettingsPanel extends LinearLayout {
    interface Host {
        void closeSettings();
        void setUpButtons();
        void record();
        void checkForUpdate();
        String updateLabel();
        boolean gameInProgress();
        long build();
    }

    private static final int[][] PRESETS = {{1, 0}, {2, 1}, {3, 0}, {3, 2}, {5, 0}, {5, 3},
            {10, 0}, {10, 5}, {15, 10}, {30, 0}, {60, 0}, {90, 30}};
    private static final int[] WARN = {0, 10, 20, 30, 60};

    private final Options o;
    private final Host host;
    private final LinearLayout body;

    SettingsPanel(Activity a, Options o, Host host) {
        super(a);
        this.o = o;
        this.host = host;
        setOrientation(VERTICAL);
        setBackgroundColor(Ui.BG);
        setClickable(true);
        int pad = Ui.dp(a, 24);
        LinearLayout head = Ui.row(a);
        head.setPadding(pad, Ui.dp(a, 8), pad, 0);
        head.addView(Ui.text(a, "Settings", 22, Ui.TEXT), Ui.gap(a, 0, 1));
        head.addView(Ui.button(a, "Done", true, v -> host.closeSettings()), Ui.gap(a, -2, 0));
        addView(head);
        body = Ui.column(a);
        body.setPadding(pad, 0, pad, pad);
        ScrollView scroll = new ScrollView(a);
        scroll.addView(body);
        addView(scroll, new LayoutParams(-1, 0, 1));
        build();
    }

    private void changed() {
        o.save();
        build();
    }

    void build() {
        body.removeAllViews();
        title("Time control: " + o.summary());
        if (host.gameInProgress()) note("Changes to the time apply to the next game.");
        for (int r = 0; r < 2; r++) {
            LinearLayout row = Ui.row(getContext());
            for (int i = r * 6; i < r * 6 + 6; i++) {
                int[] p = PRESETS[i];
                boolean on = !o.split && o.leftSec == p[0] * 60 && o.bonusSec == p[1]
                        && (p[1] == 0 || o.mode == Game.INCREMENT);
                row.addView(Ui.button(getContext(), p[0] + " + " + p[1], on, v -> {
                    o.split = false;
                    o.leftSec = o.rightSec = p[0] * 60;
                    o.bonusSec = p[1];
                    o.mode = Game.INCREMENT;
                    changed();
                }), Ui.gap(getContext(), 0, 1));
            }
            body.addView(row);
        }

        if (o.split) {
            time("Left player", true);
            time("Right player", false);
        } else {
            time("Each player", true);
        }
        toggle("Different time for each player", o.split, () -> {
            o.split = !o.split;
            o.rightSec = o.leftSec;
        });

        LinearLayout bonus = line("Extra seconds per move");
        step(bonus, "−5", () -> o.bonusSec = Math.max(0, o.bonusSec - 5));
        step(bonus, "−1", () -> o.bonusSec = Math.max(0, o.bonusSec - 1));
        value(bonus, String.valueOf(o.bonusSec));
        step(bonus, "+1", () -> o.bonusSec = Math.min(180, o.bonusSec + 1));
        step(bonus, "+5", () -> o.bonusSec = Math.min(180, o.bonusSec + 5));
        if (o.bonusSec > 0) {
            LinearLayout kinds = line("How they work");
            String[] names = {"Increment", "Delay", "Bronstein"};
            for (int k = 0; k < 3; k++) {
                int kind = k;
                kinds.addView(Ui.button(getContext(), names[k], o.mode == k, v -> {
                    o.mode = kind;
                    changed();
                }), Ui.gap(getContext(), -2, 0));
            }
            note(o.mode == Game.INCREMENT ? "The seconds are added after every move."
                    : o.mode == Game.DELAY ? "Your clock waits this long before it starts counting each move."
                    : "After each move you get back the time you used, up to this many seconds.");
        }

        title("Options");
        LinearLayout warn = line("Low time warning");
        for (int w : WARN) {
            warn.addView(Ui.button(getContext(), w == 0 ? "Off" : w + " s", o.warnSec == w, v -> {
                o.warnSec = w;
                changed();
            }), Ui.gap(getContext(), -2, 0));
        }
        toggle("Sounds", o.sound, () -> o.sound = !o.sound);
        LinearLayout input = line("Switch clocks with");
        input.addView(Ui.button(getContext(), "Clock buttons", !o.touch, v -> {
            o.touch = false;
            changed();
        }), Ui.gap(getContext(), -2, 0));
        input.addView(Ui.button(getContext(), "Screen taps", o.touch, v -> {
            o.touch = true;
            changed();
        }), Ui.gap(getContext(), -2, 0));
        if (!o.touch) {
            toggle("Pause when the phone is lifted out", o.pauseWhenLifted, () -> o.pauseWhenLifted = !o.pauseWhenLifted);
            LinearLayout setup = line("Clock buttons");
            setup.addView(Ui.button(getContext(), "Set up", false, v -> host.setUpButtons()), Ui.gap(getContext(), -2, 0));
            LinearLayout log = line("Test log, about 5 minutes");
            log.addView(Ui.button(getContext(), "Record", false, v -> host.record()), Ui.gap(getContext(), -2, 0));
        }
        LinearLayout update = line("Version " + host.build());
        update.addView(Ui.button(getContext(), host.updateLabel(), false, v -> host.checkForUpdate()),
                Ui.gap(getContext(), -2, 0));
    }

    private void time(String label, boolean left) {
        LinearLayout l = line(label);
        int sec = left ? o.leftSec : o.rightSec;
        int[] steps = {-600, -60, -10, 0, 10, 60, 600};
        String[] names = {"−10 m", "−1 m", "−10 s", "", "+10 s", "+1 m", "+10 m"};
        for (int i = 0; i < steps.length; i++) {
            int d = steps[i];
            if (d == 0) {
                value(l, sec < 3600 ? sec / 60 + ":" + (sec % 60 < 10 ? "0" : "") + sec % 60 : Game.format(sec * 1000L));
            } else {
                step(l, names[i], () -> {
                    int n = Math.max(10, Math.min(5 * 3600, (left ? o.leftSec : o.rightSec) + d));
                    if (left) o.leftSec = n;
                    else o.rightSec = n;
                    if (!o.split) o.rightSec = o.leftSec;
                });
            }
        }
    }

    private void title(String s) {
        TextView t = Ui.text(getContext(), s, 18, Ui.TEXT);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setPadding(Ui.dp(getContext(), 4), Ui.dp(getContext(), 14), 0, Ui.dp(getContext(), 4));
        body.addView(t);
    }

    private void note(String s) {
        TextView t = Ui.text(getContext(), s, 14, Ui.DIM);
        t.setPadding(Ui.dp(getContext(), 4), 0, 0, Ui.dp(getContext(), 6));
        body.addView(t);
    }

    private LinearLayout line(String label) {
        LinearLayout l = Ui.row(getContext());
        l.addView(Ui.text(getContext(), label, 16, Ui.TEXT), Ui.gap(getContext(), 0, 1));
        body.addView(l);
        return l;
    }

    private void toggle(String label, boolean on, Runnable flip) {
        line(label).addView(Ui.button(getContext(), on ? "On" : "Off", on, v -> {
            flip.run();
            changed();
        }), Ui.gap(getContext(), Ui.dp(getContext(), 84), 0));
    }

    private void step(LinearLayout l, String s, Runnable r) {
        TextView b = Ui.button(getContext(), s, false, v -> {
            r.run();
            changed();
        });
        b.setPadding(Ui.dp(getContext(), 10), 0, Ui.dp(getContext(), 10), 0);
        l.addView(b, Ui.gap(getContext(), -2, 0));
    }

    private void value(LinearLayout l, String s) {
        TextView t = Ui.text(getContext(), s, 20, Ui.TEXT);
        t.setGravity(android.view.Gravity.CENTER);
        l.addView(t, Ui.gap(getContext(), Ui.dp(getContext(), 88), 0));
    }
}
