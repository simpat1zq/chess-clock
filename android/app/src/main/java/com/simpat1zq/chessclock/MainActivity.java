package com.simpat1zq.chessclock;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The chess clock. The printed clock's buttons move a magnet, which the phone's compass sensor reads. */
public class MainActivity extends Activity
        implements SensorEventListener, SettingsPanel.Host, ButtonsPanel.Host, RecordPanel.Host {
    private static final int READY = 0, RUNNING = 1, PAUSED = 2, OVER = 3;
    /** A press after the lift began, or just before, was the lifting and not a move. */
    private static final long LIFT_MS = 300;

    private SensorManager sensors;
    private Sensor magnet, gravity, gyro;
    private SharedPreferences calibration, saved;
    private Options options;
    private Updater updater;
    private String offered;
    /** Plays without holding up the app. ToneGenerator froze it on every press, which lost fast ones. */
    private SoundPool sounds;
    private int pressSound, lowSound, outSound;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final RockerDetector detector = new RockerDetector();
    private final Seat seat = new Seat();
    private final float[] g = new float[3];
    private boolean haveGravity;

    private Game game;
    private int state = READY;
    private boolean lifted, adjusting;
    private String undoGame;
    private int undoState;
    private long undoAt = Long.MIN_VALUE / 2;
    private final boolean[] warned = new boolean[3];

    private FrameLayout root;
    private ClockView clock;
    private TextView message;
    private LinearLayout bar, adjustBar;
    private SettingsPanel settings;
    private ButtonsPanel buttons;
    private RecordPanel recorder;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams p = getWindow().getAttributes();
            p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(p);
        }
        calibration = getSharedPreferences("calibration", MODE_PRIVATE);
        saved = getSharedPreferences("game", MODE_PRIVATE);
        options = new Options(getSharedPreferences("options", MODE_PRIVATE));
        updater = new Updater(this);
        sounds = new SoundPool.Builder().setMaxStreams(3).setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
        pressSound = sounds.load(this, R.raw.press, 1);
        lowSound = sounds.load(this, R.raw.low_time, 1);
        outSound = sounds.load(this, R.raw.out_of_time, 1);
        sensors = (SensorManager) getSystemService(SENSOR_SERVICE);
        // The uncalibrated sensor: Android's own correction would slowly cancel the magnet.
        magnet = sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED);
        if (magnet == null) magnet = sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        gravity = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY);
        if (gravity == null) gravity = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        gyro = sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        float left = calibration.getFloat("left", Float.NaN), right = calibration.getFloat("right", Float.NaN);
        if (!seat.load(calibration.getString("levels", null)) && !Float.isNaN(left) && !Float.isNaN(right)) {
            seat.setOld(left, right);
        }
        if (seat.known()) detector.calibrate(seat.left(), seat.right());

        game = Game.load(saved.getString("game", null));
        if (game != null && game.started()) state = game.flagged() != Game.NONE ? OVER : PAUSED;
        else game = options.newGame();

        buildScreen();
        refresh();
        updater.check(false, this::offerUpdate);
        onNewIntent(getIntent());
    }

    @Override protected void onResume() {
        super.onResume();
        // 5 ms: the fastest Android allows without an extra permission. Many phones manage 10.
        if (magnet != null) sensors.registerListener(this, magnet, 5000);
        if (gravity != null) sensors.registerListener(this, gravity, 20000);
        if (gyro != null) sensors.registerListener(this, gyro, 10000);
        if (recorder != null) recorder.carryOn();
        updater.onResume();
    }

    @Override protected void onPause() {
        super.onPause();
        sensors.unregisterListener(this);
        if (recorder != null) recorder.hold();
        saveLevels();
        detector.forgetSide();
        seat.restart();
        // A call or another app stops the clock, and closing the app keeps the game.
        if (state == RUNNING) pause(false);
        save();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        sounds.release();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent != null && Updater.ACTION_INSTALL_STATUS.equals(intent.getAction())) {
            updater.onInstallStatus(intent);
        }
    }

    @SuppressWarnings("deprecation")
    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (recorder != null) recorder.close();
        else if (buttons != null) closeButtons();
        else if (settings != null) closeSettings();
        else if (state == RUNNING) pause(false);
        else super.onBackPressed();
    }

    private static long now() { return SystemClock.elapsedRealtime(); }

    private boolean usesButtons() { return !options.touch; }

    // --- sensors ----------------------------------------------------------

    @Override public void onSensorChanged(SensorEvent e) {
        if (recorder != null) return;
        if (gravity != null && e.sensor.getType() == gravity.getType()) {
            float k = haveGravity && gravity.getType() == Sensor.TYPE_ACCELEROMETER ? 0.1f : 1f;
            for (int i = 0; i < 3; i++) g[i] += k * (e.values[i] - g[i]);
            haveGravity = true;
            return;
        }
        if (gyro != null && e.sensor.getType() == Sensor.TYPE_GYROSCOPE) {
            float x = e.values[0], y = e.values[1], z = e.values[2];
            seat.gyro((float) Math.sqrt(x * x + y * y + z * z), e.timestamp);
            return;
        }
        if (!haveGravity) return;
        float v = RockerDetector.vertical(e.values[0], e.values[1], e.values[2], g[0], g[1], g[2]);
        if (Float.isNaN(v)) return;
        if (buttons != null) {
            buttons.reading(v, e.values, e.timestamp);
            return;
        }
        if (!usesButtons() || !detector.isCalibrated()) return;
        // With the option off, a running game ignores lifting altogether.
        if (options.pauseWhenLifted || state != RUNNING) {
            switch (seat.update(e.values, g, v, e.timestamp)) {
                case Seat.LIFTED:
                    leftTheClock((e.timestamp - seat.liftedAt()) / 1_000_000L);
                    return;
                case Seat.LEARNED:
                    saveLevels();
                    detector.calibrate(seat.left(), seat.right());
                    refresh();
                    return;
                case Seat.CHANGED:
                    detector.forgetSide();
                    refresh();
                    return;
                default:
            }
            if (seat.state() != Seat.IN) return;
            detector.move(seat.left(), seat.right());
        }
        int before = detector.side();
        if (!detector.update(v, e.timestamp)) return;
        seat.pressed(e.timestamp);
        int side = detector.side();
        // The first reading after a break only says how the buttons stand.
        if (before != Game.NONE || (state == RUNNING && game.active() == side)) pressed(side, pressTime());
        else refresh();
    }

    /** When the button moved, even if the app only got to it a moment later. */
    private long pressTime() {
        long now = now(), t = detector.changedAt() / 1_000_000L;
        return t > now - 1000 && t <= now ? t : now;
    }

    @Override public void onAccuracyChanged(Sensor s, int accuracy) { }

    private void saveLevels() {
        String s = seat.save();
        if (s != null) calibration.edit().putString("levels", s).apply();
    }

    private void leftTheClock(long msAgo) {
        detector.forgetSide();
        if (options.pauseWhenLifted && (state == RUNNING || state == OVER)) {
            if (undoGame != null && undoAt >= now() - msAgo - LIFT_MS) {
                Game g = Game.load(undoGame);
                if (g != null) {
                    game = g;
                    state = undoState;
                }
            }
            undoGame = null;
            if (state == RUNNING) pause(true);
        }
        refresh();
    }

    // --- the game ---------------------------------------------------------

    /** The player on this side pressed their button, or tapped their half. */
    private void pressed(int side, long now) {
        if (settings != null) return;
        if (state == READY || state == RUNNING) {
            undoGame = game.save();
            undoState = state;
            undoAt = now;
        }
        if (state == READY) {
            begin(Game.other(side), now);
        } else if (state == RUNNING) {
            if (game.press(side, now)) {
                click();
                showTimes(); // Only the times change. Rebuilding the controls here would cost time.
            } else if (game.flagged() != Game.NONE) {
                over();
            }
        } else {
            refresh();
        }
    }

    private void begin(int first, long now) {
        game.start(first, now);
        warned[Game.LEFT] = warned[Game.RIGHT] = false;
        seat.standAgain();
        state = RUNNING;
        click();
        refresh();
        tick();
    }

    private void startTapped() {
        if (detector.side() == Game.NONE) notInClock();
        else {
            undoGame = null;
            begin(Game.other(detector.side()), now());
        }
    }

    private void pause(boolean becauseLifted) {
        game.pause(now());
        state = PAUSED;
        lifted = becauseLifted;
        save();
        refresh();
    }

    private void resume() {
        if (usesButtons()) {
            int side = detector.side();
            if (side == Game.NONE) {
                notInClock();
                return;
            }
            // The buttons decide: the player whose button is up is the one to move.
            if (game.active() == side) game.press(side, now());
            seat.standAgain();
        }
        undoGame = null;
        lifted = adjusting = false;
        state = RUNNING;
        game.resume(now());
        refresh();
        tick();
    }

    private void over() {
        state = OVER;
        play(outSound);
        save();
        refresh();
    }

    private void newGame() {
        game = options.newGame();
        state = READY;
        lifted = adjusting = false;
        undoGame = null;
        save();
        refresh();
    }

    private void adjust(int side, long delta) {
        game.adjust(side, delta, now());
        warned[side] = false;
        if (state == OVER && game.flagged() == Game.NONE) state = PAUSED;
        refresh();
    }

    private void save() { saved.edit().putString("game", game.save()).apply(); }

    private final Runnable ticker = this::tick;

    private void tick() {
        handler.removeCallbacks(ticker);
        if (state != RUNNING) return;
        long now = now();
        if (game.checkFlag(now)) {
            over();
            return;
        }
        int side = game.active();
        if (options.warnSec > 0 && !warned[side] && game.remaining(side, now) <= options.warnSec * 1000L) {
            warned[side] = true;
            play(lowSound);
        }
        showTimes();
        handler.postDelayed(ticker, 50);
    }

    private void click() {
        clock.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        play(pressSound);
    }

    private void play(int sound) {
        if (options.sound) sounds.play(sound, 1, 1, 1, 0, 1);
    }

    // --- screen -----------------------------------------------------------

    private void buildScreen() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);
        clock = new ClockView(this, side -> { if (options.touch) pressed(side, now()); });
        root.addView(clock, new FrameLayout.LayoutParams(-1, -1));
        message = Ui.text(this, "", 16, Ui.TEXT);
        message.setBackgroundColor(Ui.BG);
        message.setPadding(Ui.dp(this, 18), Ui.dp(this, 8), Ui.dp(this, 18), Ui.dp(this, 8));
        root.addView(message, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        adjustBar = Ui.row(this);
        for (int side = Game.LEFT; side <= Game.RIGHT; side++) {
            int s = side;
            LinearLayout half = Ui.row(this);
            half.setGravity(Gravity.CENTER);
            long[] d = {-60_000, -10_000, 10_000, 60_000};
            String[] n = {"−1 m", "−10 s", "+10 s", "+1 m"};
            for (int i = 0; i < 4; i++) {
                long by = d[i];
                TextView key = Ui.button(this, n[i], false, v -> adjust(s, by));
                key.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
                half.addView(key, Ui.gap(this, -2, 0));
            }
            adjustBar.addView(half, new LinearLayout.LayoutParams(0, -2, 1));
        }
        FrameLayout.LayoutParams ap = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        ap.bottomMargin = Ui.dp(this, 78);
        root.addView(adjustBar, ap);
        bar = Ui.row(this);
        bar.setPadding(Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4));
        // Its own dark backing keeps the red button visible over a red side.
        android.graphics.drawable.GradientDrawable back = new android.graphics.drawable.GradientDrawable();
        back.setColor(Ui.BG);
        back.setCornerRadius(Ui.dp(this, 18));
        bar.setBackground(back);
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        bp.bottomMargin = Ui.dp(this, 10);
        root.addView(bar, bp);
        setContentView(root);
    }

    private void showTimes() {
        int lit = game.active();
        // While stopped, the buttons say who runs next.
        if (state != RUNNING && state != OVER && usesButtons() && detector.side() != Game.NONE) {
            lit = Game.other(detector.side());
        }
        clock.show(game, lit, options.warnSec * 1000L, now(), adjustBar.getVisibility() == View.VISIBLE);
    }

    private void say(String s) {
        message.setText(s);
        message.setVisibility(s.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void notInClock() {
        say("Put the phone back in the clock. If it's already there, set up the buttons again.");
    }

    private void key(String s, boolean strong, Runnable r) {
        bar.addView(Ui.button(this, s, strong, v -> r.run()), Ui.gap(this, -2, 0));
    }

    private static String name(int side) { return side == Game.LEFT ? "Left" : "Right"; }

    private void refresh() {
        bar.removeAllViews();
        adjustBar.setVisibility(adjusting && (state == PAUSED || state == OVER) ? View.VISIBLE : View.GONE);
        int side = usesButtons() ? detector.side() : Game.NONE;
        boolean setUp = options.touch || detector.isCalibrated();
        if (state == RUNNING) {
            say("");
            key("Pause", false, () -> pause(false));
        } else if (state == READY) {
            if (!setUp) {
                say("Set up the clock buttons to begin.");
                key("Set up buttons", true, this::setUpButtons);
            } else if (options.touch) {
                say("Tap your side to start the other player's clock.");
            } else if (side == Game.NONE) {
                say(seat.state() == Seat.LEARNING ? learnText() : "Put the phone in the clock.");
                key("Set up buttons", false, this::setUpButtons);
            } else {
                String up = name(Game.other(side));
                say("Tap Start for " + up + " to move first, or press " + up + "'s button for " + name(side) + ".");
                key("Start", true, this::startTapped);
            }
            key("Settings: " + options.summary(), false, this::openSettings);
            if (offered != null) key("Update", false, updater::install);
        } else {
            if (state == OVER) {
                say(name(game.flagged()) + " ran out of time");
            } else if (usesButtons() && seat.state() == Seat.LEARNING) {
                say("Paused. " + learnText());
            } else if (usesButtons() && side == Game.NONE) {
                say(lifted ? "Paused. The phone was lifted out." : "Paused. Put the phone in the clock.");
            } else {
                int next = side == Game.NONE ? game.active() : Game.other(side);
                say("Paused. " + name(next) + " is next to move.");
            }
            if (state == PAUSED) {
                // No Resume until the buttons can be read, so a game can't restart blind.
                if (options.touch || side != Game.NONE) key("Resume", true, this::resume);
                else key("Set up buttons", false, this::setUpButtons);
            }
            key("Adjust time", false, () -> {
                adjusting = !adjusting;
                refresh();
            });
            key("New game", state == OVER, this::newGame);
            key("Settings", false, this::openSettings);
        }
        showTimes();
    }

    private String learnText() {
        return seat.halfLearned() ? "Good. Now press the other button."
                : "Press each button once, slowly, so the app can line them up.";
    }

    private void openSettings() {
        settings = new SettingsPanel(this, options, this);
        root.addView(settings, new FrameLayout.LayoutParams(-1, -1));
    }

    @Override public void closeSettings() {
        root.removeView(settings);
        settings = null;
        if (state == READY) newGame();
        else refresh();
    }

    @Override public void setUpButtons() {
        if (settings != null) closeSettings();
        buttons = new ButtonsPanel(this, this);
        if (magnet == null) buttons.fail("This phone has no compass sensor, so it can't read the buttons.");
        else if (gravity == null) buttons.fail("This phone has no motion sensor, so it can't read the buttons.");
        root.addView(buttons, new FrameLayout.LayoutParams(-1, -1));
    }

    @Override public void record() {
        closeSettings();
        recorder = new RecordPanel(this, "app " + updater.installedVersion() + ", buttons " + seat.save(), this);
        root.addView(recorder, new FrameLayout.LayoutParams(-1, -1));
    }

    @Override public void closeRecorder() {
        root.removeView(recorder);
        recorder = null;
        detector.forgetSide();
        seat.restart();
        refresh();
    }

    @Override public void beep() { play(lowSound); }

    @Override public void learned(float[] left, float[] right) {
        seat.set(left[3], right[3], left, right, g);
        saveLevels();
        detector.calibrate(left[3], right[3]);
    }

    @Override public void closeButtons() {
        root.removeView(buttons);
        buttons = null;
        refresh();
    }

    // --- updates ----------------------------------------------------------

    private void offerUpdate(String version) {
        offered = version;
        if (settings != null) settings.build();
        else if (state == READY) refresh(); // Elsewhere it would wipe a message, and shows nothing new.
    }

    @Override public void checkForUpdate() {
        if (offered != null) updater.install();
        else updater.check(true, this::offerUpdate);
    }

    @Override public String updateLabel() { return offered == null ? "Check for updates" : "Install " + offered; }

    @Override public boolean gameInProgress() { return state != READY; }

    @Override public long build() { return updater.installedVersion(); }
}
