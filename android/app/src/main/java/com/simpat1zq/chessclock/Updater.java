package com.simpat1zq.chessclock;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Finds newer builds on the GitHub release and passes them to Android's installer. */
final class Updater {
    static final String ACTION_INSTALL_STATUS = "com.simpat1zq.chessclock.INSTALL_STATUS";
    private static final String BASE =
            "https://github.com/simpat1zq/chess-clock/releases/download/android/";

    interface Found { void onUpdate(String versionName); }

    private final Activity activity;
    private boolean waitingForPermission;
    private boolean installing;

    Updater(Activity activity) { this.activity = activity; }

    long installedVersion() {
        try {
            android.content.pm.PackageInfo p =
                    activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? p.getLongVersionCode() : p.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    void check(boolean userAsked, Found found) {
        new Thread(() -> {
            try {
                HttpURLConnection c = open(BASE + "chess-clock.json?t=" + System.currentTimeMillis());
                String text;
                try (InputStream in = c.getInputStream()) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    copy(in, out);
                    text = out.toString("UTF-8");
                } finally {
                    c.disconnect();
                }
                JSONObject json = new JSONObject(text);
                String name = json.getString("versionName");
                if (json.getLong("versionCode") > installedVersion()) {
                    activity.runOnUiThread(() -> found.onUpdate(name));
                } else if (userAsked) {
                    toast("You have the latest version.");
                }
            } catch (Exception e) {
                if (userAsked) toast("Couldn't check for updates: " + e.getMessage());
            }
        }).start();
    }

    void install() {
        if (installing) return;
        if (!activity.getPackageManager().canRequestPackageInstalls()) {
            waitingForPermission = true;
            toast("Allow installs from this app, then come back.");
            activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + activity.getPackageName())));
            return;
        }
        installing = true;
        toast("Downloading update…");
        new Thread(() -> {
            PackageInstaller installer = activity.getPackageManager().getPackageInstaller();
            int id = -1;
            try {
                PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                        PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                params.setAppPackageName(activity.getPackageName());
                id = installer.createSession(params);
                try (PackageInstaller.Session session = installer.openSession(id)) {
                    HttpURLConnection c = open(BASE + "chess-clock.apk?t=" + System.currentTimeMillis());
                    try (InputStream in = c.getInputStream();
                         OutputStream out = session.openWrite("update.apk", 0, -1)) {
                        copy(in, out);
                        session.fsync(out);
                    } finally {
                        c.disconnect();
                    }
                    Intent status = new Intent(activity, MainActivity.class)
                            .setAction(ACTION_INSTALL_STATUS);
                    int flags = PendingIntent.FLAG_UPDATE_CURRENT
                            | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                    session.commit(PendingIntent.getActivity(activity, 1, status, flags)
                            .getIntentSender());
                }
            } catch (Exception e) {
                if (id != -1) {
                    try { installer.abandonSession(id); } catch (Exception ignored) { }
                }
                toast("Update failed: " + e.getMessage());
            } finally {
                activity.runOnUiThread(() -> installing = false);
            }
        }).start();
    }

    /** Continues an install that was waiting for the "allow installs" setting. */
    void onResume() {
        if (waitingForPermission && activity.getPackageManager().canRequestPackageInstalls()) {
            waitingForPermission = false;
            install();
        }
    }

    @SuppressWarnings("deprecation")
    void onInstallStatus(Intent intent) {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) activity.startActivity(confirm);
        } else if (status != PackageInstaller.STATUS_SUCCESS) {
            toast("Update not installed: "
                    + intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
        }
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(30000);
        c.setUseCaches(false);
        if (c.getResponseCode() != 200) {
            int code = c.getResponseCode();
            c.disconnect();
            throw new IOException("GitHub answered " + code);
        }
        return c;
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
    }

    private void toast(String msg) {
        activity.runOnUiThread(() -> Toast.makeText(activity, msg, Toast.LENGTH_LONG).show());
    }
}
