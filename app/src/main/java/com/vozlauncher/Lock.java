package com.vozlauncher;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.media.AudioManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.telecom.TelecomManager;
import java.util.HashSet;
import java.util.Set;

final class Lock {
    private static final Set<String> SYSTEM = Set.of("android", "com.android.systemui", "com.android.phone",
            "com.android.permissioncontroller", "com.google.android.permissioncontroller",
            "com.android.intentresolver", "com.google.android.gms");
    private static final Set<String> GUARDIANS = Set.of("com.google.android.gms", "com.google.android.gms.supervision",
            "com.google.android.apps.kids.familylinkhelper", "com.google.android.apps.kids.familylink");
    private static final Set<String> allowed = new HashSet<>();
    private static boolean unlocked;
    private static long lockedAt;

    private Lock() {}

    static void lock() {
        unlocked = false;
        allowed.clear();
        lockedAt = SystemClock.elapsedRealtime();
    }

    static void unlock() { unlocked = true; }
    static void allow(String pkg) { allowed.add(pkg); }
    static boolean recent() { return SystemClock.elapsedRealtime() - lockedAt < 800; }

    static boolean active(Context c) {
        Store s = new Store(c);
        return !unlocked && s.hasPin() && !s.normalMode();
    }

    static boolean guardian(Context c, String pkg) {
        return GUARDIANS.contains(pkg) || new Store(c).exceptions().contains(pkg)
                && c.getPackageManager().getLaunchIntentForPackage(pkg) == null;
    }

    static boolean permits(Context c, String pkg) {
        if (pkg.equals(c.getPackageName()) || allowed.contains(pkg) || SYSTEM.contains(pkg)
                || GUARDIANS.contains(pkg) || new Store(c).exceptions().contains(pkg)) return true;
        return c.getSystemService(AudioManager.class).getMode() != AudioManager.MODE_NORMAL
                && pkg.equals(c.getSystemService(TelecomManager.class).getDefaultDialerPackage());
    }

    static boolean hasAccessibility(Context c, String pkg) {
        String on = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return on != null && (":" + on).contains(":" + pkg + "/");
    }

    static boolean isLauncher(Context c, String pkg) {
        for (ResolveInfo r : c.getPackageManager().queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0))
            if (r.activityInfo.packageName.equals(pkg)) return true;
        return false;
    }
}
