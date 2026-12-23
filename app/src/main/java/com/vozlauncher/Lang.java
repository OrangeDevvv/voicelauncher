package com.vozlauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import java.util.Locale;

final class Lang {
    private static final String[] CODES = {"en", "es"}, NAMES = {"English", "Español"};

    private Lang() {}

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("voz", Context.MODE_PRIVATE); }

    static boolean chosen(Context c) { return prefs(c).contains("lang"); }

    static String get(Context c) { return prefs(c).getString("lang", "en"); }

    static String name(Context c) { return NAMES[get(c).equals("es") ? 1 : 0]; }

    static Context wrap(Context c) {
        Configuration k = new Configuration();
        k.setLocale(new Locale(get(c)));
        return c.createConfigurationContext(k);
    }

    static AlertDialog pick(Activity a, boolean cancelable, Runnable done) {
        return new AlertDialog.Builder(a).setTitle("Language / Idioma").setCancelable(cancelable)
                .setItems(NAMES, (d, i) -> {
                    prefs(a).edit().putString("lang", CODES[i]).commit();
                    done.run();
                }).show();
    }
}
