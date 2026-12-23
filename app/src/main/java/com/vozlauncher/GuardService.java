package com.vozlauncher;

import android.app.*;
import android.content.*;
import android.os.IBinder;
import android.util.Log;

public class GuardService extends Service {
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (new Store(c).normalMode()) return;
            Lock.lock();
            MacroService.stopAll();
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction()) && !MacroService.guarded) showMic(c);
        }
    };

    @Override protected void attachBaseContext(Context c) { super.attachBaseContext(Lang.wrap(c)); }

    static void start(Context c) {
        try { c.startForegroundService(new Intent(c, GuardService.class)); }
        catch (RuntimeException e) { Log.w("VoiceLauncher", "service", e); }
    }

    static void showMic(Context c) {
        try {
            c.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .setClass(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) { Log.w("VoiceLauncher", "home", e); }
    }

    @Override public void onCreate() {
        super.onCreate();
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("guard", getString(R.string.active), NotificationManager.IMPORTANCE_MIN));
        startForeground(1, new Notification.Builder(this, "guard")
                .setSmallIcon(R.drawable.ic_mic).setContentTitle(getString(R.string.active)).build());
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(screen, f);
    }

    @Override public int onStartCommand(Intent i, int flags, int id) { return START_STICKY; }
    @Override public void onDestroy() { unregisterReceiver(screen); super.onDestroy(); }
    @Override public IBinder onBind(Intent i) { return null; }
}
