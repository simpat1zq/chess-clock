package com.simpat1zq.chessclock;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Walks the player through a set of movements while the readings are recorded. */
final class RecordPanel extends LinearLayout {
    interface Host { void closeRecorder(); void beep(); }

    /** Tag for the log, seconds, and what to do. */
    private static final Object[][] STEPS = {
            {"still_left", 6, "Press the LEFT button down, then take your hands off."},
            {"still_right", 6, "Press the RIGHT button down, then take your hands off."},
            {"press_normal", 15, "Press the buttons at a normal pace, as in a real game."},
            {"press_fast", 15, "Press the buttons as fast and as hard as you ever would."},
            {"bump_table", 15, "Bump and lean on the table. Rest your hands on the clock. Don't press the buttons."},
            {"turn_clock", 15, "Turn the whole clock around on the table, at least one full circle. Leave the phone in."},
            {"move_clock", 15, "Pick up the whole clock and set it down somewhere else, again and again. Leave the phone in."},
            {"tip_clock", 15, "Pick up the whole clock and tip it forward, back and to each side. Hold on to the phone if it's loose."},
            {"lift_left", 20, "Press LEFT down first. Then lift the phone out and put it back, again and again. Pause a second each time."},
            {"lift_right", 20, "Press RIGHT down first. Then lift the phone out and put it back, again and again. Pause a second each time."},
            {"hand", 10, "Take the phone out and hold it as you would to use it, away from the clock."},
            {"table", 8, "Lay the phone flat on the table, away from the clock."},
            {"back_left", 6, "Put the phone back in the clock. Press LEFT down, then take your hands off."},
            {"back_right", 6, "Press RIGHT down, then take your hands off."},
    };

    private final Activity activity;
    private final Host host;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final TextView title, what, count;
    private final LinearLayout keys;
    private Recorder recorder;
    private int step;
    private boolean busy, done;
    private Uri saved;

    RecordPanel(Activity a, String about, Host host) {
        super(a);
        activity = a;
        this.host = host;
        setOrientation(VERTICAL);
        setBackgroundColor(Ui.BG);
        setClickable(true);
        int pad = Ui.dp(a, 24);
        setPadding(pad, Ui.dp(a, 12), pad, Ui.dp(a, 14));
        title = Ui.text(a, "", 16, Ui.DIM);
        addView(title);
        what = Ui.text(a, "", 24, Ui.TEXT);
        what.setPadding(0, Ui.dp(a, 6), 0, 0);
        addView(what);
        count = Ui.text(a, "", 72, Ui.TEXT);
        count.setGravity(Gravity.CENTER);
        addView(count, new LayoutParams(-1, 0, 1));
        keys = Ui.row(a);
        keys.setGravity(Gravity.CENTER);
        addView(keys);
        try {
            recorder = new Recorder(a, about);
            recorder.start();
            show();
        } catch (IOException e) {
            title.setText("Couldn't start recording");
            what.setText(String.valueOf(e.getMessage()));
            key("Close", true, host::closeRecorder);
        }
    }

    private void key(String s, boolean strong, Runnable r) {
        keys.addView(Ui.button(getContext(), s, strong, v -> r.run()), Ui.gap(getContext(), -2, 0));
    }

    private void show() {
        keys.removeAllViews();
        count.setText("");
        title.setText("Step " + (step + 1) + " of " + STEPS.length + ", " + STEPS[step][1] + " seconds");
        what.setText((String) STEPS[step][2]);
        key("Go", true, () -> countIn(3));
        if (step > 0) key("Redo the last one", false, () -> {
            step--;
            recorder.mark("redo," + STEPS[step][0]);
            show();
        });
        key("Skip", false, this::next);
        key(step == 0 ? "Close" : "Stop and save", false, step == 0 ? this::close : this::finish);
    }

    private void countIn(int n) {
        keys.removeAllViews();
        busy = true;
        if (n > 0) {
            count.setTextColor(Ui.DIM);
            count.setText("Ready… " + n);
            handler.postDelayed(() -> countIn(n - 1), 1000);
            return;
        }
        recorder.mark("begin," + STEPS[step][0]);
        run((Integer) STEPS[step][1]);
    }

    private void run(int left) {
        if (left > 0) {
            count.setTextColor(Ui.TEXT);
            count.setText(String.valueOf(left));
            handler.postDelayed(() -> run(left - 1), 1000);
            return;
        }
        recorder.mark("end," + STEPS[step][0]);
        busy = false;
        // Only after the step, since the speaker's own magnet can show up in the readings.
        host.beep();
        next();
    }

    private void next() {
        if (++step < STEPS.length) show();
        else finish();
    }

    private void finish() {
        done = true;
        keys.removeAllViews();
        count.setText("");
        boolean good = recorder.finish();
        try {
            if (good) saved = save();
        } catch (IOException | RuntimeException e) {
            good = false;
        }
        title.setText(good ? "Finished" : "Couldn't save the log");
        what.setText(!good ? "The phone may be out of space. Close this and try again."
                : "Saved to your Downloads folder as chess-clock-log.zip. It holds only sensor readings and your phone's model.");
        if (saved != null) key("Share", true, () -> activity.startActivity(Intent.createChooser(
                new Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM, saved)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share the log")));
        key("Done", false, this::close);
    }

    private Uri save() throws IOException {
        if (Build.VERSION.SDK_INT < 29) throw new IOException("needs Android 10");
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, "chess-clock-log.zip");
        v.put(MediaStore.MediaColumns.MIME_TYPE, "application/zip");
        v.put(MediaStore.MediaColumns.RELATIVE_PATH, "Download");
        Uri uri = activity.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
        if (uri == null) throw new IOException("no Downloads folder");
        try (InputStream in = new FileInputStream(recorder.file);
             OutputStream out = activity.getContentResolver().openOutputStream(uri)) {
            if (out == null) throw new IOException("can't write");
            byte[] b = new byte[65536];
            int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
        }
        return uri;
    }

    /** The app is leaving the screen. A step that was running has to be done again. */
    void hold() {
        if (recorder == null || done) return;
        recorder.stop();
        if (busy) {
            handler.removeCallbacksAndMessages(null);
            recorder.mark("cancel," + STEPS[step][0]);
            busy = false;
            show();
        }
    }

    void carryOn() { if (recorder != null && !done) recorder.start(); }

    void close() {
        handler.removeCallbacksAndMessages(null);
        if (recorder != null && !done) recorder.finish();
        done = true;
        host.closeRecorder();
    }
}
