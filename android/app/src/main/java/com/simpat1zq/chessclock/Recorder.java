package com.simpat1zq.chessclock;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Writes every motion and magnetic reading to a zipped text file, off the main thread. */
final class Recorder implements SensorEventListener {
    private static final int[] TYPES = {Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED, Sensor.TYPE_MAGNETIC_FIELD,
            Sensor.TYPE_GRAVITY, Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GYROSCOPE};
    private static final String[] NAMES = {"MU", "MC", "GR", "AC", "GY"};

    final File file;
    private final SensorManager sensors;
    private final HandlerThread thread = new HandlerThread("recorder");
    private final ZipOutputStream zip;
    private final BufferedWriter out;
    private boolean closed;
    private int lines;

    Recorder(Context c, String about) throws IOException {
        sensors = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
        file = new File(c.getCacheDir(), "chess-clock-log.zip");
        zip = new ZipOutputStream(new FileOutputStream(file));
        zip.putNextEntry(new ZipEntry("chess-clock-log.csv"));
        out = new BufferedWriter(new OutputStreamWriter(zip, StandardCharsets.US_ASCII), 1 << 16);
        thread.start();
        line("# phone " + Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE);
        line("# " + about);
        for (int i = 0; i < TYPES.length; i++) {
            Sensor s = sensors.getDefaultSensor(TYPES[i]);
            line("# " + NAMES[i] + (s == null ? " missing" : " " + s.getName() + " by " + s.getVendor()
                    + ", range " + s.getMaximumRange() + ", step " + s.getResolution()
                    + ", fastest " + s.getMinDelay() + " us"));
        }
        line("# microseconds,kind,values");
    }

    void start() {
        Handler h = new Handler(thread.getLooper());
        for (int type : TYPES) {
            Sensor s = sensors.getDefaultSensor(type);
            if (s != null) sensors.registerListener(this, s, 5000, h);
        }
    }

    void stop() { sensors.unregisterListener(this); }

    /** A step beginning, ending or being redone, on the same clock as the readings. */
    void mark(String what) { line(SystemClock.elapsedRealtimeNanos() / 1000 + ",STEP," + what); }

    int lines() { return lines; }

    private synchronized void line(String s) {
        if (closed) return;
        try {
            out.write(s);
            out.write('\n');
            lines++;
        } catch (IOException e) {
            closed = true; // Such as full storage. finish() reports it.
        }
    }

    /** Returns false if the file couldn't be written. */
    synchronized boolean finish() {
        stop();
        thread.quitSafely();
        boolean good = !closed;
        closed = true;
        try {
            out.flush();
            zip.closeEntry();
            zip.close();
        } catch (IOException e) {
            good = false;
        }
        return good;
    }

    @Override public void onSensorChanged(SensorEvent e) {
        for (int i = 0; i < TYPES.length; i++) {
            if (e.sensor.getType() != TYPES[i]) continue;
            StringBuilder s = new StringBuilder(64).append(e.timestamp / 1000).append(',').append(NAMES[i]);
            // Four decimals are finer than any of these sensors.
            for (float v : e.values) s.append(',').append(Math.round(v * 10000) / 10000f);
            line(s.toString());
        }
    }

    @Override public void onAccuracyChanged(Sensor s, int accuracy) { }
}
