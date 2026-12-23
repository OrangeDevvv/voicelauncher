package com.vozlauncher;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONArray;
import org.json.JSONObject;

public class Updater extends BroadcastReceiver {
    private static final String LATEST = "https://api.github.com/repos/OrangeDevvv/voicelauncher/releases/latest";
    private static final long INTERVAL = 10 * 60_000;
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static boolean busy;
    private static long last = -INTERVAL;
    private static File ready;
    private static WeakReference<MainActivity> screen = new WeakReference<>(null);

    static String version(Context c) { return info(c).versionName; }

    private static PackageInfo info(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0); }
        catch (PackageManager.NameNotFoundException e) { throw new IllegalStateException(e); }
    }

    static void check(MainActivity a) {
        screen = new WeakReference<>(a);
        if (!a.getPackageManager().canRequestPackageInstalls()) return;
        if (ready != null) { UI.postDelayed(Updater::offer, 500); return; }
        if (busy || SystemClock.elapsedRealtime() - last < INTERVAL) return;
        fetch(a.getApplicationContext(), false);
    }

    static void checkNow(Activity a) {
        if (busy) return;
        Toast.makeText(a, a.getString(R.string.checking), Toast.LENGTH_SHORT).show();
        fetch(a, true);
    }

    private static void offer() {
        MainActivity a = screen.get();
        if (ready == null || a == null || a.isDestroyed() || !a.idle()) return;
        File f = ready;
        ready = null;
        install(a.getApplicationContext(), f, false);
    }

    private static void fetch(Context c, boolean manual) {
        busy = true;
        last = SystemClock.elapsedRealtime();
        Context app = c.getApplicationContext();
        new Thread(() -> {
            File f = null;
            int message = R.string.up_to_date;
            try { f = download(app, manual ? () -> toast(c, R.string.downloading) : () -> { }); }
            catch (Exception e) { Log.w("VoiceLauncher", "update", e); message = R.string.update_failed; }
            File got = f;
            int m = message;
            UI.post(() -> {
                busy = false;
                if (got == null) { if (manual) toast(c, m); }
                else if (manual) install(app, got, true);
                else { ready = got; offer(); }
            });
        }, "update").start();
    }

    private static void toast(Context c, int text) {
        UI.post(() -> Toast.makeText(c, c.getString(text), Toast.LENGTH_LONG).show());
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(15_000);
        h.setReadTimeout(30_000);
        h.setRequestProperty("User-Agent", "VoiceLauncher");
        return h;
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] b = new byte[65536];
        for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
    }

    private static File download(Context c, Runnable started) throws Exception {
        HttpURLConnection h = open(LATEST);
        if (h.getResponseCode() == 404) return null;
        ByteArrayOutputStream text = new ByteArrayOutputStream();
        try (InputStream in = h.getInputStream()) { copy(in, text); }
        JSONObject release = new JSONObject(text.toString("UTF-8"));
        if (!Matcher.newer(release.getString("tag_name"), version(c))) return null;
        JSONArray assets = release.getJSONArray("assets");
        for (int i = 0; i < assets.length(); i++) {
            JSONObject a = assets.getJSONObject(i);
            if (!a.getString("name").endsWith(".apk")) continue;
            File f = new File(c.getCacheDir(), "update.apk");
            if (f.length() == a.getLong("size") && valid(c, f)) return f;
            started.run();
            try (InputStream in = open(a.getString("browser_download_url")).getInputStream();
                 OutputStream out = new FileOutputStream(f)) { copy(in, out); }
            if (f.length() == a.getLong("size") && valid(c, f)) return f;
            f.delete();
            throw new IOException("invalid package");
        }
        return null;
    }

    private static boolean valid(Context c, File f) {
        PackageInfo p = c.getPackageManager().getPackageArchiveInfo(f.getPath(), 0);
        return p != null && p.packageName.equals(c.getPackageName())
                && p.getLongVersionCode() > info(c).getLongVersionCode();
    }

    private static void install(Context c, File f, boolean manual) {
        new Thread(() -> {
            try {
                PackageInstaller pi = c.getPackageManager().getPackageInstaller();
                for (PackageInstaller.SessionInfo s : pi.getMySessions()) pi.abandonSession(s.getSessionId());
                PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(
                        PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                p.setAppPackageName(c.getPackageName());
                int id = pi.createSession(p);
                try (PackageInstaller.Session s = pi.openSession(id)) {
                    try (InputStream in = new FileInputStream(f); OutputStream out = s.openWrite("apk", 0, f.length())) {
                        copy(in, out);
                        s.fsync(out);
                    }
                    int flags = PendingIntent.FLAG_UPDATE_CURRENT
                            | (android.os.Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                    s.commit(PendingIntent.getBroadcast(c, 1, new Intent(c, Updater.class), flags).getIntentSender());
                }
            } catch (Exception e) {
                Log.w("VoiceLauncher", "install", e);
                if (manual) toast(c, R.string.update_failed);
            }
        }, "install").start();
    }

    @Override public void onReceive(Context c, Intent i) {
        int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status != PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Log.i("VoiceLauncher", "install status " + status);
            return;
        }
        Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
        if (confirm == null) return;
        android.content.ComponentName t = confirm.resolveActivity(c.getPackageManager());
        Lock.allow(t != null ? t.getPackageName() : "com.google.android.packageinstaller");
        c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
}
