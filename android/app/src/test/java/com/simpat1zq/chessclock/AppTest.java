package com.simpat1zq.chessclock;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorManager;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.SensorEventBuilder;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowSensor;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.TimeUnit;

/** Plays the whole app with a made-up magnet: 700 µT with the left button down, 1700 with the right. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w780dp-h360dp-land-xhdpi")
public class AppTest {
    private static final float LEFT = 700, RIGHT = 1700, GONE = 40;
    private Sensor magnet, gravity, gyro;
    private ActivityController<MainActivity> app;
    private float lean = 65, shake = 0.004f;

    @Before public void phone() {
        SensorManager m = (SensorManager) RuntimeEnvironment.getApplication().getSystemService(Context.SENSOR_SERVICE);
        magnet = ShadowSensor.newInstance(Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED);
        gravity = ShadowSensor.newInstance(Sensor.TYPE_GRAVITY);
        shadowOf(m).addSensor(magnet);
        shadowOf(m).addSensor(gravity);
        gyro = ShadowSensor.newInstance(Sensor.TYPE_GYROSCOPE);
        shadowOf(m).addSensor(gyro);
        app = Robolectric.buildActivity(MainActivity.class).setup();
    }

    /** Holds the magnet at this vertical field for a while, at 100 readings a second. */
    private void field(float v, int ms) {
        SensorManager m = (SensorManager) app.get().getSystemService(Context.SENSOR_SERVICE);
        double t = Math.toRadians(lean);
        float gy = (float) Math.sin(t), gz = (float) Math.cos(t);
        for (int i = 0; i < ms / 10; i++) {
            ShadowLooper.idleMainLooper(10, TimeUnit.MILLISECONDS);
            long ns = android.os.SystemClock.elapsedRealtimeNanos();
            shadowOf(m).sendSensorEventToListeners(event(gravity, ns, 0, 9.81f * gy, 9.81f * gz));
            shadowOf(m).sendSensorEventToListeners(event(gyro, ns, shake, 0, 0));
            shadowOf(m).sendSensorEventToListeners(event(magnet, ns, 0, v * gy, v * gz, 0, 0, 0));
        }
    }

    private static SensorEvent event(Sensor s, long ns, float... v) {
        return SensorEventBuilder.newBuilder().setSensor(s).setValues(v).setTimestamp(ns).build();
    }

    private static TextView find(View v, String s) {
        if (v.getVisibility() != View.VISIBLE) return null;
        if (v instanceof TextView && ((TextView) v).getText().toString().startsWith(s)) return (TextView) v;
        if (v instanceof ViewGroup) {
            // The top layer first.
            for (int i = ((ViewGroup) v).getChildCount() - 1; i >= 0; i--) {
                TextView t = find(((ViewGroup) v).getChildAt(i), s);
                if (t != null) return t;
            }
        }
        return null;
    }

    private View screen() { return app.get().getWindow().getDecorView(); }
    private boolean shows(String s) { return find(screen(), s) != null; }

    private void tap(String s) {
        TextView t = find(screen(), s);
        assertNotNull("No button " + s, t);
        t.performClick();
        ShadowLooper.idleMainLooper();
    }

    private Game game() {
        try {
            java.lang.reflect.Field f = MainActivity.class.getDeclaredField("game");
            f.setAccessible(true);
            return (Game) f.get(app.get());
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private long left(int side) { return game().remaining(side, android.os.SystemClock.elapsedRealtime()); }

    private void shot(String name) throws Exception {
        String dir = System.getenv("SHOTS");
        if (dir == null) return;
        ShadowLooper.idleMainLooper();
        View v = screen();
        v.measure(View.MeasureSpec.makeMeasureSpec(1560, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, 1560, 720);
        Bitmap b = Bitmap.createBitmap(1560, 720, Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".jpg"))) {
            b.compress(Bitmap.CompressFormat.JPEG, 70, out);
        }
    }

    private void setUp() {
        tap("Set up buttons");
        field(LEFT, 100);
        tap("Left is down");
        field(LEFT, 700);
        assertTrue(shows("2. Now press the RIGHT"));
        field(1100, 60);
        field(RIGHT, 800);
        assertTrue(shows("The buttons are ready"));
    }

    @Test public void playsAGameWithTheButtons() throws Exception {
        shot("1-first-run");
        setUp();
        shot("2-set-up");
        tap("Done");
        field(RIGHT, 200);
        assertTrue(shows("Tap Start for Left"));
        shot("3-ready");
        tap("Start");
        field(RIGHT, 2000);
        assertEquals(Game.LEFT, game().active());
        assertEquals(298_000, left(Game.LEFT), 100);
        field(1200, 40);
        field(LEFT, 3000);
        assertEquals(Game.RIGHT, game().active());
        assertEquals(1, game().moves(Game.LEFT));
        assertEquals(301_000, left(Game.LEFT), 250);
        shot("4-running");
        tap("Pause");
        long frozen = left(Game.RIGHT);
        field(LEFT, 5000);
        assertEquals(frozen, left(Game.RIGHT));
        tap("Adjust time");
        tap("+1 m");
        shot("5-adjust");
        tap("Resume");
        field(LEFT, 1000);
        assertTrue(game().running());
    }

    @Test public void liftingThePhonePausesWithoutCountingAMove() throws Exception {
        setUp();
        tap("Done");
        field(RIGHT, 200);
        tap("Start");
        field(RIGHT, 3000);
        // On the way out the field falls through the left button's reading.
        shake = 0.2f;
        field(1100, 50);
        field(LEFT, 120);
        field(GONE, 1000);
        assertTrue(shows("Paused. The phone was lifted out."));
        assertEquals(Game.LEFT, game().active());
        assertEquals(0, game().moves(Game.LEFT));
        shot("6-lifted");
        assertFalse(shows("Resume"));
        shake = 0.004f;
        field(RIGHT, 1000);
        assertTrue(shows("Paused. Left is next to move."));
        tap("Resume");
        assertTrue(game().running());
        assertEquals(Game.LEFT, game().active());
        field(RIGHT, 500);
        lean = 55;
        field(RIGHT, 600);
        assertFalse(game().running());
    }

    @Test public void noticesALiftThatReadsLikeAButton() {
        setUp();
        tap("Done");
        field(RIGHT, 200);
        tap("Start");
        field(LEFT, 1000);
        assertEquals(1, game().moves(Game.RIGHT) + game().moves(Game.LEFT));
        // Held upright in the hand, with almost the left button's reading.
        shake = 0.08f;
        field(LEFT - 60, 1500);
        assertTrue(shows("Paused. The phone was lifted out."));
        assertEquals(1, game().moves(Game.LEFT));
        // As long as it's in the hand, it can't be taken for seated.
        field(LEFT, 3000);
        assertFalse(shows("Resume"));
    }

    @Test public void linesTheButtonsUpAgainAfterReseating() throws Exception {
        setUp();
        tap("Done");
        field(RIGHT, 200);
        tap("Start");
        field(RIGHT, 1000);
        shake = 0.1f;
        field(GONE, 1000);
        assertFalse(game().running());
        // Back in, but a few millimeters off, so both readings have moved.
        shake = 0.004f;
        field(2200, 1000);
        assertTrue(shows("Paused. Press each button once"));
        assertFalse(shows("Resume"));
        shot("12-line-up");
        field(1000, 500);
        assertTrue(shows("Paused. Good. Now press the other button."));
        field(2200, 500);
        assertTrue(shows("Paused. Left is next to move."));
        tap("Resume");
        field(2200, 500);
        field(1000, 300);
        assertTrue(game().running());
        assertEquals(1, game().moves(Game.LEFT));
        assertEquals(Game.RIGHT, game().active());
    }

    @Test public void cantStartUntilTheReadingsMatch() {
        setUp();
        tap("Done");
        app.pause();
        app.resume();
        field(1300, 1000);
        assertTrue(shows("Press each button once"));
        assertFalse(shows("Start"));
        field(300, 400);
        assertFalse(game().started());
        field(1300, 600);
        assertTrue(shows("Tap Start for Left"));
        assertFalse(game().started());
    }

    @Test public void countsEveryFastPress() throws Exception {
        setUp();
        for (int i = 0; i < 6; i++) field(i % 2 == 0 ? LEFT : RIGHT, 60);
        assertTrue(shows("Ready. Press fast to test: 5 presses") || shows("Ready. Press fast to test: 6 presses"));
        shot("11-speed-test");
        tap("Done");
        field(RIGHT, 300);
        tap("Start");
        field(RIGHT, 200);
        // 14 presses a second, with the magnet only just making it past the middle of each side.
        for (int i = 0; i < 40; i++) {
            field(1200, 20);
            field(i % 2 == 0 ? 980 : 1420, 50);
        }
        assertTrue(game().running());
        assertEquals(20, game().moves(Game.LEFT));
        assertEquals(20, game().moves(Game.RIGHT));
    }

    @Test public void recordsALogOfEveryStep() throws Exception {
        tap("Settings: 5 + 3");
        tap("Record");
        shot("13-record");
        for (int i = 1; i <= 14; i++) {
            assertTrue("Step " + i, shows("Step " + i + " of 14"));
            tap("Go");
            field(LEFT, 3000);
            if (i == 9) shot("14-recording");
            for (int s = 0; s < 21 && !shows("Go") && !shows("Done"); s++) field(LEFT, 1000);
        }
        assertTrue(shows("Done"));
        shot("15-recorded");
        File f = new File(app.get().getCacheDir(), "chess-clock-log.zip");
        int begins = 0, ends = 0, fields = 0, turns = 0;
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f);
             java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(
                     z.getInputStream(z.getEntry("chess-clock-log.csv"))))) {
            for (String l; (l = r.readLine()) != null; ) {
                if (l.contains(",STEP,begin,")) begins++;
                if (l.contains(",STEP,end,")) ends++;
                if (l.contains(",MU,")) {
                    fields++;
                    assertEquals(l, 8, l.split(",").length);
                }
                if (l.contains(",GY,")) turns++;
            }
        }
        assertEquals(14, begins);
        assertEquals(14, ends);
        assertTrue("readings " + fields, fields > 17_000 && turns == fields);
        tap("Done");
        assertTrue(shows("Settings: 5 + 3"));
    }

    @Test public void aButtonPressStartsTheGame() {
        setUp();
        tap("Done");
        field(RIGHT, 300);
        assertFalse(game().started());
        field(LEFT, 200);
        assertTrue(game().running());
        assertEquals(Game.RIGHT, game().active());
    }

    @Test public void worksWithTapsAndRunsOut() throws Exception {
        tap("Settings: 5 + 3");
        tap("Screen taps");
        tap("1 + 0");
        shot("7-settings");
        ScrollView s = scroll(screen());
        s.scrollTo(0, 100000);
        shot("8-settings-end");
        tap("Done");
        touch(300);
        assertEquals(Game.RIGHT, game().active());
        ShadowLooper.idleMainLooper(48, TimeUnit.SECONDS);
        shot("9-low");
        ShadowLooper.idleMainLooper(13, TimeUnit.SECONDS);
        assertEquals(Game.RIGHT, game().flagged());
        assertTrue(shows("Right ran out of time"));
        shot("10-over");
        tap("New game");
        assertFalse(game().started());
        assertEquals(60_000, left(Game.RIGHT));
    }

    @Test public void closingTheAppKeepsTheGamePaused() {
        tap("Settings: 5 + 3");
        tap("Screen taps");
        tap("Done");
        touch(1200);
        ShadowLooper.idleMainLooper(10, TimeUnit.SECONDS);
        app.pause().stop().destroy();
        app = Robolectric.buildActivity(MainActivity.class).setup();
        assertTrue(shows("Paused. Left is next to move."));
        assertEquals(290_000, left(Game.LEFT), 100);
    }

    private static ScrollView scroll(View v) {
        if (v instanceof ScrollView) return (ScrollView) v;
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                ScrollView s = scroll(((ViewGroup) v).getChildAt(i));
                if (s != null) return s;
            }
        }
        return null;
    }

    private void touch(float x) {
        MotionEvent e = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, x, 200, 0);
        screen().dispatchTouchEvent(e);
        ShadowLooper.idleMainLooper();
    }
}
