package com.vozlauncher;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.annotation.SuppressLint;
import android.app.ActivityManager;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

public class MacroService extends AccessibilityService {
    private static final long APP_TIMEOUT = 12_000;
    static MacroService instance;
    static boolean guarded;

    private final Handler h = new Handler(Looper.getMainLooper());
    private final Handler guard = new Handler(Looper.getMainLooper()), h2 = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private View pad, bar;
    private WindowManager.LayoutParams padLp, barLp;
    private int run;

    @Override protected void onServiceConnected() { instance = this; wm = getSystemService(WindowManager.class); }
    @Override public boolean onUnbind(Intent i) { abort(); instance = null; guarded = false; return super.onUnbind(i); }
    @Override public void onDestroy() { if (instance == this) instance = null; super.onDestroy(); }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) { check(false); }

    @Override protected void attachBaseContext(Context c) { super.attachBaseContext(Lang.wrap(c)); }

    private void recheck(long ms) {
        guard.removeCallbacksAndMessages(null);
        guard.postDelayed(() -> check(true), ms);
    }

    private void watch() {
        if (!getSystemService(PowerManager.class).isInteractive()
                || getSystemService(KeyguardManager.class).isKeyguardLocked()) return;
        boolean found = false;
        for (AccessibilityWindowInfo w : getWindows()) {
            AccessibilityNodeInfo r = w.getRoot();
            if (r != null && r.getPackageName() != null && Lock.guardian(this, r.getPackageName().toString())) found = true;
        }
        if (found != guarded) Log.i("VoiceLauncher", "guarded=" + found);
        guarded = found;
    }

    private void check(boolean sure) {
        watch();
        if (guarded) return;
        if (!Lock.active(this)) return;
        String bad = null;
        boolean front = false, unknown = false;
        for (AccessibilityWindowInfo w : getWindows()) {
            if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION || w.isInPictureInPictureMode()) continue;
            AccessibilityNodeInfo r = w.getRoot();
            if (r == null || r.getPackageName() == null) { unknown = true; continue; }
            String pkg = r.getPackageName().toString();
            if (Lock.permits(this, pkg)) continue;
            bad = pkg;
            front |= w.isActive() || w.isFocused();
        }
        if (bad == null) { if (unknown && !sure) recheck(300); return; }
        if (!sure && (!front || Lock.recent())) { recheck(700); return; }
        close(bad);
    }

    private void close(String pkg) {
        Log.i("VoiceLauncher", "closed=" + pkg);
        if (!Lock.isLauncher(this, pkg)) new Store(this).addClosed(pkg);
        if (!Ui.isHome(this) || !performGlobalAction(GLOBAL_ACTION_HOME)) GuardService.showMic(this);
        recheck(700);
        if (Lock.isLauncher(this, pkg)) return;
        h2.postDelayed(() -> {
            if (Lock.hasAccessibility(this, pkg)) Log.i("VoiceLauncher", "kept=" + pkg);
            else getSystemService(ActivityManager.class).killBackgroundProcesses(pkg);
        }, 600);
    }

    @Override public void onInterrupt() { }

    static void stopAll() { if (instance != null) instance.abort(); }

    private void abort() {
        run++;
        h.removeCallbacksAndMessages(null);
        if (pad != null) { wm.removeView(pad); pad = null; }
        if (bar != null) { wm.removeView(bar); bar = null; }
    }

    private Point screen() {
        Point p = new Point();
        wm.getDefaultDisplay().getRealSize(p);
        return p;
    }

    private String frontPackage() {
        AccessibilityNodeInfo r = getRootInActiveWindow();
        return r == null || r.getPackageName() == null ? "" : r.getPackageName().toString();
    }

    private void whenOpen(String pkg, int me, Runnable then) {
        long limit = SystemClock.elapsedRealtime() + APP_TIMEOUT;
        h.postDelayed(new Runnable() {
            @Override public void run() {
                if (me != run) return;
                if (frontPackage().equals(pkg) || SystemClock.elapsedRealtime() > limit) then.run();
                else h.postDelayed(this, 150);
            }
        }, 150);
    }

    private Ui.App app(String id) {
        List<Ui.App> l = Ui.resolve(this, List.of(id));
        return l.isEmpty() ? null : l.get(0);
    }

    void play(List<Store.Step> steps, Runnable onBack) {
        abort();
        if (onBack != null) showBar(List.of(barButton(getString(R.string.back_editor), Ui.GREEN, onBack)));
        next(new ArrayList<>(steps), 0, run);
    }

    private void next(List<Store.Step> steps, int i, int me) {
        if (i >= steps.size()) return;
        Store.Step s = steps.get(i);
        Runnable go = () -> next(steps, i + 1, me);
        h.postDelayed(() -> {
            if (me != run) return;
            if (s.app != null) {
                Ui.App a = app(s.app);
                if (a == null || !Ui.launch(this, a)) { fail(getString(R.string.macro_missing_app)); return; }
                whenOpen(a.id.substring(0, a.id.indexOf('/')), me, go);
            } else if (s.dur > 0) {
                if (frontPackage().equals(getPackageName())) { fail(getString(R.string.macro_stopped)); return; }
                gesture(s, 2, me, go);
            } else go.run();
        }, s.delay);
    }

    private void fail(String m) { run++; Toast.makeText(this, m, Toast.LENGTH_LONG).show(); }

    private void gesture(Store.Step s, int tries, int me, Runnable then) {
        Point p = screen();
        float x = clamp(s.x * p.x, p.x), y = clamp(s.y * p.y, p.y);
        Path path = new Path();
        path.moveTo(x, y);
        if (s.isSwipe()) path.lineTo(clamp(s.x2 * p.x, p.x), clamp(s.y2 * p.y, p.y));
        GestureDescription g = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, Math.max(40, Math.min(s.dur, 10_000)))).build();
        boolean sent = dispatchGesture(g, new GestureResultCallback() {
            @Override public void onCompleted(GestureDescription d) { if (me == run) then.run(); }
            @Override public void onCancelled(GestureDescription d) {
                if (me != run) return;
                if (tries > 0) h.postDelayed(() -> { if (me == run) gesture(s, tries - 1, me, then); }, 400);
                else then.run();
            }
        }, h);
        if (!sent) { Log.w("VoiceLauncher", "gesture rejected"); then.run(); }
    }

    private static float clamp(float v, int max) { return Math.max(0, Math.min(v, max - 1)); }

    interface Recorded { void done(List<Store.Step> steps); }

    @SuppressLint("ClickableViewAccessibility")
    void record(String appId, Recorded cb) {
        abort();
        Ui.App a = app(appId);
        if (a == null || !Ui.launch(this, a)) { cb.done(null); return; }
        int me = run;
        List<Store.Step> out = new ArrayList<>();
        TextView info = Ui.text(this, getString(R.string.opening), 17, Ui.WHITE);
        info.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
        List<View> items = new ArrayList<>();
        items.add(info);
        items.add(barButton(getString(R.string.finish), Ui.GREEN, () -> cb.done(out)));
        items.add(barButton(getString(R.string.cancel), Ui.RED, () -> cb.done(null)));
        TextView move = Ui.button(this, getString(R.string.move), Ui.CARD, v -> {
            barLp.gravity = (barLp.gravity & Gravity.TOP) == Gravity.TOP
                    ? Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL : Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            wm.updateViewLayout(bar, barLp);
        });
        items.add(move);
        whenOpen(a.id.substring(0, a.id.indexOf('/')), me, () -> {
            long[] last = {SystemClock.elapsedRealtime()};
            float[] d = new float[2];
            long[] down = new long[1];
            pad = new View(this);
            pad.setOnTouchListener((v, e) -> {
                long now = SystemClock.elapsedRealtime();
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    d[0] = e.getRawX(); d[1] = e.getRawY(); down[0] = now;
                } else if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                    Point p = screen();
                    Store.Step s = new Store.Step();
                    s.delay = Math.min(60_000, Math.max(200, down[0] - last[0]));
                    s.x = d[0] / p.x; s.y = d[1] / p.y;
                    boolean moved = Math.hypot(e.getRawX() - d[0], e.getRawY() - d[1]) > Ui.dp(this, 14);
                    s.x2 = moved ? e.getRawX() / p.x : s.x;
                    s.y2 = moved ? e.getRawY() / p.y : s.y;
                    s.dur = Math.max(40, now - down[0]);
                    out.add(s);
                    info.setText(getString(R.string.recorded, out.size()));
                    touchable(false);
                    h.postDelayed(() -> {
                        if (me != run) return;
                        gesture(s, 2, me, () -> { last[0] = SystemClock.elapsedRealtime(); touchable(true); });
                    }, 120);
                }
                return true;
            });
            padLp = overlay(-1, -1);
            padLp.flags |= WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
            padLp.layoutInDisplayCutoutMode = 1;
            wm.addView(pad, padLp);
            showBar(items);
            info.setText(getString(R.string.recording));
        });
    }

    private void touchable(boolean on) {
        if (pad == null) return;
        int f = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        padLp.flags = on ? padLp.flags & ~f : padLp.flags | f;
        wm.updateViewLayout(pad, padLp);
    }

    private static WindowManager.LayoutParams overlay(int w, int h) {
        return new WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
    }

    private View barButton(String s, int color, Runnable r) {
        return Ui.button(this, s, color, v -> { abort(); r.run(); });
    }

    private void showBar(List<View> items) {
        LinearLayout l = Ui.row(this);
        l.setBackground(Ui.shape(this, 0xEE14213D, 18));
        int p = Ui.dp(this, 6);
        l.setPadding(p, p, p, p);
        for (View v : items) l.addView(v, Ui.lp(this, -2, -2, 0, 3));
        barLp = overlay(-2, -2);
        barLp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        barLp.y = Ui.dp(this, 28);
        bar = l;
        wm.addView(bar, barLp);
    }
}
