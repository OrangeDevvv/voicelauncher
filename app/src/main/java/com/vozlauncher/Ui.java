package com.vozlauncher;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.text.Collator;
import java.util.*;

final class Ui {
    static final int BG = 0xFF14213D, CARD = 0xFF223459, RED = 0xFFE63946, YELLOW = 0xFFFFB703,
            GREEN = 0xFF2A9D8F, WHITE = 0xFFFFFFFF, GREY = 0xFFB8C4DE;

    static final class App { String id, label; Drawable icon; }

    private Ui() {}

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static Drawable shape(Context c, int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radiusDp));
        return new RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), d, null);
    }

    static TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        return t;
    }

    static Button button(Context c, String s, int color, View.OnClickListener l) {
        Button b = new Button(c);
        b.setText(s); b.setAllCaps(false); b.setTextSize(17); b.setTextColor(WHITE);
        b.setBackground(shape(c, color, 14));
        b.setPadding(dp(c, 18), dp(c, 10), dp(c, 18), dp(c, 10));
        b.setStateListAnimator(null);
        b.setOnClickListener(l);
        return b;
    }

    static LinearLayout.LayoutParams lp(Context c, int w, int h, float weight, int margin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h, weight);
        int m = dp(c, margin);
        p.setMargins(m, m, m, m);
        return p;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout page(Activity a, String title) {
        LinearLayout root = column(a);
        root.setPadding(dp(a, 20), dp(a, 14), dp(a, 20), dp(a, 10));
        LinearLayout top = row(a);
        top.addView(button(a, a.getString(R.string.back), CARD, v -> a.onBackPressed()));
        TextView t = text(a, title, 24, WHITE);
        t.setPadding(dp(a, 18), 0, 0, 0);
        top.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(top);
        return root;
    }

    static List<App> installed(Context c) {
        PackageManager pm = c.getPackageManager();
        List<App> out = new ArrayList<>();
        for (ResolveInfo r : pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            if (r.activityInfo.packageName.equals(c.getPackageName())) continue;
            App a = new App();
            a.id = new ComponentName(r.activityInfo.packageName, r.activityInfo.name).flattenToString();
            a.label = r.loadLabel(pm).toString();
            a.icon = r.loadIcon(pm);
            out.add(a);
        }
        Collator col = Collator.getInstance(c.getResources().getConfiguration().getLocales().get(0));
        out.sort((x, y) -> col.compare(x.label, y.label));
        return out;
    }

    static List<App> resolve(Context c, List<String> ids) {
        List<App> all = installed(c), out = new ArrayList<>();
        for (String id : ids) {
            App hit = null;
            String pkg = id.substring(0, id.indexOf('/') + 1);
            for (App a : all) {
                if (a.id.equals(id)) { hit = a; break; }
                if (hit == null && a.id.startsWith(pkg)) hit = a;
            }
            if (hit != null && !out.contains(hit)) out.add(hit);
        }
        return out;
    }

    static boolean isHome(Context c) {
        ResolveInfo r = c.getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        return r != null && r.activityInfo.packageName.equals(c.getPackageName());
    }

    static boolean launch(Context c, App a) {
        try {
            Lock.allow(a.id.substring(0, a.id.indexOf('/')));
            c.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(ComponentName.unflattenFromString(a.id))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
            return true;
        } catch (RuntimeException e) { return false; }
    }
}
