package com.simpat1zq.chessclock;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

/** Sensor test: shows the vertical field and which side of the rocker is down. */
public class MainActivity extends Activity implements SensorEventListener {
    static final int LEFT_COLOR = 0xFF5AB4F0, RIGHT_COLOR = 0xFFE0A030;
    private static final int BG = 0xFF111820, TEXT = 0xFFF4F1EA, DIM = 0xFF9AA7B5, IDLE = 0xFF2A3644;
    private static final int CAL_SAMPLES = 50;

    private SensorManager sensors;
    private Sensor magnet, gravity;
    private SharedPreferences prefs;
    private Updater updater;
    private final RockerDetector detector = new RockerDetector();

    private final float[] g = new float[3];
    private boolean haveGravity;
    private long lastText;

    private int calSide = RockerDetector.NONE, calCount;
    private float calSum, calMin, calMax;
    private float left = Float.NaN, right = Float.NaN;
    private int presses;
    private long rateStart;
    private int rateCount, rate;

    private TextView value, info, status, leftBox, rightBox;
    private Button updateButton;
    private FieldGraph graph;
    private String offered;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences("calibration", MODE_PRIVATE);
        updater = new Updater(this);
        sensors = (SensorManager) getSystemService(SENSOR_SERVICE);
        // The uncalibrated sensor: Android's own correction would slowly cancel the magnet.
        magnet = sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED);
        if (magnet == null) magnet = sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        gravity = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY);
        if (gravity == null) gravity = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);

        buildUi();
        left = prefs.getFloat("left", Float.NaN);
        right = prefs.getFloat("right", Float.NaN);
        applyCalibration();
        if (magnet == null) {
            status.setText("This phone has no compass sensor, so it can't read the magnets.");
        } else if (gravity == null) {
            status.setText("This phone has no motion sensor, so the vertical field can't be worked out.");
        }
        updater.check(false, this::offerUpdate);
        onNewIntent(getIntent());
    }

    @Override protected void onResume() {
        super.onResume();
        // 10 ms: the fastest most phones manage, and needs no extra permission.
        if (magnet != null) sensors.registerListener(this, magnet, 10000);
        if (gravity != null) sensors.registerListener(this, gravity, 20000);
        updater.onResume();
    }

    @Override protected void onPause() {
        super.onPause();
        sensors.unregisterListener(this);
        calSide = RockerDetector.NONE;
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        int side = detector.side();
        buildUi();
        applyCalibration();
        detector.restore(side);
        showSide();
        if (offered != null) offerUpdate(offered);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent != null && Updater.ACTION_INSTALL_STATUS.equals(intent.getAction())) {
            updater.onInstallStatus(intent);
        }
    }

    // --- sensors ----------------------------------------------------------

    @Override public void onSensorChanged(SensorEvent e) {
        if (e.sensor == gravity) {
            float k = haveGravity && gravity.getType() == Sensor.TYPE_ACCELEROMETER ? 0.1f : 1f;
            for (int i = 0; i < 3; i++) g[i] += k * (e.values[i] - g[i]);
            haveGravity = true;
            return;
        }
        if (!haveGravity) return;
        float v = RockerDetector.vertical(e.values[0], e.values[1], e.values[2], g[0], g[1], g[2]);
        if (Float.isNaN(v)) return;
        graph.add(v);
        countRate(e.timestamp);
        if (calSide != RockerDetector.NONE) {
            collect(v);
        } else if (detector.update(v, e.timestamp)) {
            presses++;
            leftBox.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            showSide();
        }
        if (e.timestamp - lastText > 100_000_000L) {
            lastText = e.timestamp;
            value.setText(String.format(Locale.US, "%.1f µT", v));
            showInfo();
        }
    }

    @Override public void onAccuracyChanged(Sensor s, int accuracy) { }

    private void countRate(long t) {
        if (rateStart == 0) rateStart = t;
        rateCount++;
        if (t - rateStart >= 1_000_000_000L) {
            rate = Math.round(rateCount * 1e9f / (t - rateStart));
            rateStart = t;
            rateCount = 0;
        }
    }

    // --- calibration ------------------------------------------------------

    private void startCalibration(int side) {
        if (magnet == null || gravity == null) return;
        calSide = side;
        calCount = 0;
        calSum = 0;
        calMin = Float.MAX_VALUE;
        calMax = -Float.MAX_VALUE;
        status.setText("Hold still…");
    }

    private void collect(float v) {
        calCount++;
        calSum += v;
        calMin = Math.min(calMin, v);
        calMax = Math.max(calMax, v);
        if (calCount < CAL_SAMPLES) return;
        int side = calSide;
        calSide = RockerDetector.NONE;
        if (calMax - calMin > 8) {
            status.setText("The reading moved too much. Hold still and set that side again.");
            return;
        }
        if (side == RockerDetector.LEFT) left = calSum / calCount;
        else right = calSum / calCount;
        prefs.edit().putFloat("left", left).putFloat("right", right).apply();
        presses = 0;
        applyCalibration();
    }

    private void applyCalibration() {
        detector.clear();
        graph.setMarks(left, right);
        if (Float.isNaN(left) || Float.isNaN(right)) {
            status.setText(Float.isNaN(left)
                    ? "Put the magnets in the left position, then tap Set left."
                    : "Now move them to the right position and tap Set right.");
        } else {
            float gap = Math.abs(left - right);
            boolean ok = detector.calibrate(left, right);
            String size = String.format(Locale.US, "%.0f µT", gap);
            if (!ok) status.setText("Too close to tell apart (" + size + "). Use stronger or nearer magnets.");
            else if (gap < 25) status.setText("Working, but weak: " + size + " between sides. Aim for 25 or more.");
            else status.setText("Good signal: " + size + " between sides.");
        }
        showSide();
    }

    private void reset() {
        left = right = Float.NaN;
        calSide = RockerDetector.NONE;
        presses = 0;
        prefs.edit().clear().apply();
        applyCalibration();
    }

    // --- screen -----------------------------------------------------------

    private void showSide() {
        int s = detector.side();
        paint(leftBox, s == RockerDetector.LEFT, LEFT_COLOR);
        paint(rightBox, s == RockerDetector.RIGHT, RIGHT_COLOR);
        showInfo();
    }

    private void paint(TextView v, boolean on, int color) {
        v.setBackgroundColor(on ? color : IDLE);
        v.setTextColor(on ? BG : DIM);
    }

    private void showInfo() {
        info.setText(String.format(Locale.US, "Swing %.0f µT in the last few seconds\n%d readings/s · %d side changes",
                graph.swing(), rate, presses));
    }

    private void offerUpdate(String version) {
        offered = version;
        updateButton.setText("Install update " + version);
        updateButton.setOnClickListener(v -> updater.install());
    }

    private void buildUi() {
        boolean wide = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        int pad = dp(12);
        LinearLayout root = column();
        // Landscape puts the readouts beside the graph, so everything fits without scrolling.
        LinearLayout second = wide ? column() : root;

        LinearLayout boxes = row();
        leftBox = text("LEFT", 28, DIM);
        rightBox = text("RIGHT", 28, DIM);
        for (TextView b : new TextView[]{leftBox, rightBox}) {
            b.setGravity(Gravity.CENTER);
            b.setTypeface(Typeface.DEFAULT_BOLD);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(wide ? 84 : 110), 1);
            lp.setMargins(dp(4), 0, dp(4), 0);
            boxes.addView(b, lp);
        }
        root.addView(boxes);

        status = text("", 18, TEXT);
        status.setPadding(0, dp(10), 0, dp(4));
        root.addView(status);

        LinearLayout buttons = row();
        buttons.addView(button("Set left", v -> startCalibration(RockerDetector.LEFT)), weight());
        buttons.addView(button("Set right", v -> startCalibration(RockerDetector.RIGHT)), weight());
        buttons.addView(button("Reset", v -> reset()), weight());
        root.addView(buttons);

        value = text("–", 36, TEXT);
        value.setTypeface(Typeface.MONOSPACE);
        root.addView(value);
        info = text("", 14, DIM);
        root.addView(info);

        graph = new FieldGraph(this);
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(-1, dp(wide ? 200 : 180));
        gp.setMargins(0, dp(10), 0, dp(10));
        second.addView(graph, gp);

        updateButton = button("Check for updates", v -> updater.check(true, this::offerUpdate));
        second.addView(updateButton);
        second.addView(text("Build " + updater.installedVersion(), 13, DIM));

        LinearLayout page = wide ? row() : column();
        page.setPadding(pad, pad, pad, pad);
        page.setBaselineAligned(false);
        if (wide) {
            page.addView(root, weight());
            LinearLayout.LayoutParams sp = weight();
            sp.setMargins(pad, 0, 0, 0);
            page.addView(second, sp);
        } else {
            page.addView(root);
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFitsSystemWindows(true);
        scroll.addView(page);
        setContentView(scroll);
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout row() {
        return new LinearLayout(this);
    }

    private LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, -2, 1);
    }

    private TextView text(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    private Button button(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
