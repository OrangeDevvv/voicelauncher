package com.vozlauncher;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;

public class ConfigActivity extends Base {
    private Store store;
    private LinearLayout list;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        LinearLayout root = Ui.page(this, getString(R.string.settings));
        root.setFitsSystemWindows(true);
        ScrollView s = new ScrollView(this);
        list = Ui.column(this);
        s.addView(list);
        root.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
        FrameLayout f = new FrameLayout(this);
        f.setFitsSystemWindows(true);
        f.addView(root);
        root.setFitsSystemWindows(false);
        setContentView(f);
    }

    @Override protected void onResume() { super.onResume(); refresh(); }

    private void refresh() {
        list.removeAllViews();
        section(getString(R.string.commands));
        List<Store.Command> cmds = store.commands();
        if (cmds.isEmpty()) list.addView(Ui.text(this, getString(R.string.commands_empty), 17, Ui.GREY));
        for (Store.Command c : cmds) addCommand(c);
        list.addView(Ui.button(this, getString(R.string.new_command), Ui.GREEN,
                v -> startActivity(new Intent(this, EditActivity.class))), Ui.lp(this, -1, -2, 0, 5));

        section(getString(R.string.setup));
        setup(getString(R.string.mic_perm), getString(R.string.mic_perm_sub),
                checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED, () -> {
                    if (shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
                            || !getPreferences(0).getBoolean("asked", false)) {
                        getPreferences(0).edit().putBoolean("asked", true).apply();
                        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
                    } else go(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg()));
                });
        setup(getString(R.string.home), getString(R.string.home_sub), Ui.isHome(this), this::chooseHome);
        setup(getString(R.string.overlay), getString(R.string.overlay_sub), Settings.canDrawOverlays(this),
                () -> go(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg())));
        setup(getString(R.string.battery), getString(R.string.battery_sub),
                getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName()), this::battery);

        setup(getString(R.string.access), getString(R.string.access_sub), MacroService.instance != null, () -> macroHelp(this));
        setup(getString(R.string.updates), getString(R.string.updates_sub), getPackageManager().canRequestPackageInstalls(),
                () -> go(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pkg())));

        section(getString(R.string.mic_button));
        LinearLayout sides = Ui.row(this);
        int[] names = {R.string.left, R.string.center, R.string.right};
        for (int i = 0; i < 3; i++) {
            int side = i - 1;
            LinearLayout.LayoutParams lp = Ui.lp(this, 0, -2, 0, 5);
            lp.weight = 1;
            sides.addView(Ui.button(this, getString(names[i]), store.micSide() == side ? Ui.GREEN : Ui.CARD, v -> {
                store.setMicSide(side);
                refresh();
            }), lp);
        }
        list.addView(sides);

        section(getString(R.string.exceptions));
        list.addView(Ui.text(this, getString(R.string.exceptions_sub), 15, Ui.GREY));
        for (String p : store.exceptions()) exception(p, true);
        for (String p : store.closed()) if (!store.exceptions().contains(p)) exception(p, false);

        section(getString(R.string.wallpaper));
        boolean has = Wallpaper.file(this).exists();
        list.addView(Ui.button(this, has ? getString(R.string.wallpaper_change) : getString(R.string.wallpaper_pick), Ui.GREEN, v -> pickImage()),
                Ui.lp(this, -1, -2, 0, 5));
        if (has) list.addView(Ui.button(this, getString(R.string.wallpaper_remove), Ui.CARD, v -> {
            Wallpaper.file(this).delete();
            refresh();
        }), Ui.lp(this, -1, -2, 0, 5));

        section(getString(R.string.language));
        list.addView(Ui.button(this, Lang.name(this), Ui.CARD, v -> Lang.pick(this, true, this::recreate)), Ui.lp(this, -1, -2, 0, 5));

        section(getString(R.string.other));
        list.addView(Ui.button(this, getString(R.string.check_updates, Updater.version(this)), Ui.CARD, v -> Updater.checkNow(this)), Ui.lp(this, -1, -2, 0, 5));
        list.addView(Ui.button(this, getString(R.string.change_pin), Ui.CARD, v -> MainActivity.newPin(this, store,
                () -> Toast.makeText(this, getString(R.string.pin_changed), Toast.LENGTH_SHORT).show())), Ui.lp(this, -1, -2, 0, 5));
        list.addView(Ui.button(this, getString(R.string.any_app), Ui.CARD, v -> anyApp()), Ui.lp(this, -1, -2, 0, 5));
        list.addView(Ui.button(this, getString(R.string.android_settings), Ui.CARD,
                v -> go(new Intent(Settings.ACTION_SETTINGS))), Ui.lp(this, -1, -2, 0, 5));
        list.addView(Ui.button(this, getString(R.string.change_launcher), Ui.CARD,
                v -> go(new Intent(Settings.ACTION_HOME_SETTINGS))), Ui.lp(this, -1, -2, 0, 5));
    }

    private void section(String s) {
        TextView t = Ui.text(this, s, 20, Ui.YELLOW);
        t.setPadding(Ui.dp(this, 5), Ui.dp(this, 22), 0, Ui.dp(this, 6));
        list.addView(t);
    }

    private LinearLayout card(String title, String sub) {
        LinearLayout r = Ui.row(this);
        r.setBackground(Ui.shape(this, Ui.CARD, 14));
        int p = Ui.dp(this, 14);
        r.setPadding(p, p, p, p);
        LinearLayout c = Ui.column(this);
        c.addView(Ui.text(this, title, 19, Ui.WHITE));
        c.addView(Ui.text(this, sub, 15, Ui.GREY));
        r.addView(c, new LinearLayout.LayoutParams(0, -2, 1));
        list.addView(r, Ui.lp(this, -1, -2, 0, 5));
        return r;
    }

    private void exception(String pkg, boolean on) {
        String label = pkg;
        try { label = getPackageManager().getApplicationInfo(pkg, 0).loadLabel(getPackageManager()).toString(); }
        catch (PackageManager.NameNotFoundException ignored) { }
        card(label, pkg).addView(Ui.button(this, getString(on ? R.string.remove : R.string.allow), on ? Ui.RED : Ui.GREEN, v -> {
            store.except(pkg, !on);
            refresh();
        }));
    }

    private void addCommand(Store.Command c) {
        List<String> names = new ArrayList<>();
        for (Ui.App a : Ui.resolve(this, c.apps)) names.add(a.label);
        if (c.isMacro()) names.add(getString(R.string.steps_n, c.steps.size()));
        String apps = names.isEmpty() ? getString(R.string.none_installed) : String.join(", ", names);
        LinearLayout r = card(c.name, getString(R.string.say, String.join(" / ", c.phrases))
                + "\n" + getString(c.isMacro() ? R.string.is_macro : c.apps.size() > 1 ? R.string.is_folder : R.string.is_app, apps));
        View.OnClickListener edit = v -> startActivity(new Intent(this, EditActivity.class).putExtra("id", c.id));
        r.setOnClickListener(edit);
        if (c.isMacro()) r.addView(Ui.button(this, getString(R.string.play), Ui.CARD, v -> {
            if (MacroService.instance == null) macroHelp(this);
            else MacroService.instance.play(c.steps, null);
        }), Ui.lp(this, -2, -2, 0, 4));
        r.addView(Ui.button(this, getString(R.string.edit), Ui.GREEN, edit), Ui.lp(this, -2, -2, 0, 4));
        r.addView(Ui.button(this, getString(R.string.delete), Ui.RED, v -> new AlertDialog.Builder(this)
                .setTitle(getString(R.string.delete_q, c.name))
                .setMessage(getString(R.string.delete_note))
                .setPositiveButton(getString(R.string.delete), (d, w) -> { store.delete(c.id); refresh(); })
                .setNegativeButton(getString(R.string.cancel), null).show()), Ui.lp(this, -2, -2, 0, 4));
    }

    private void setup(String title, String sub, boolean ok, Runnable fix) {
        LinearLayout r = card(title, sub);
        if (ok) r.addView(Ui.text(this, getString(R.string.done), 17, 0xFF7BE0B0));
        else r.addView(Ui.button(this, getString(R.string.turn_on), Ui.RED, v -> fix.run()));
    }

    private void pickImage() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("image/*"), 3);
        } catch (RuntimeException e) { Toast.makeText(this, getString(R.string.no_picker), Toast.LENGTH_LONG).show(); }
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != 3 || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        new Thread(() -> {
            String msg = getString(R.string.wallpaper_ok);
            try { Wallpaper.importFrom(getApplicationContext(), uri); }
            catch (Exception | OutOfMemoryError e) { android.util.Log.e("VoiceLauncher", "wallpaper", e); msg = getString(R.string.wallpaper_bad); }
            String m = msg;
            runOnUiThread(() -> { Toast.makeText(this, m, Toast.LENGTH_LONG).show(); if (!isDestroyed()) refresh(); });
        }).start();
    }

    static void macroHelp(Activity a) {
        new AlertDialog.Builder(a).setTitle(a.getString(R.string.access_title))
                .setMessage(a.getString(R.string.access_help))
                .setPositiveButton(a.getString(R.string.access), (d, w) -> open(a, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .setNeutralButton(a.getString(R.string.app_info), (d, w) -> open(a, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + a.getPackageName()))))
                .setNegativeButton(a.getString(R.string.cancel), null).show();
    }

    private static void open(Activity a, Intent i) {
        try { a.startActivity(i); }
        catch (RuntimeException e) { Toast.makeText(a, a.getString(R.string.unavailable), Toast.LENGTH_LONG).show(); }
    }

    private Uri pkg() { return Uri.parse("package:" + getPackageName()); }

    private void go(Intent i) {
        try { startActivity(i); }
        catch (RuntimeException e) {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            catch (RuntimeException e2) { Toast.makeText(this, getString(R.string.unavailable), Toast.LENGTH_LONG).show(); }
        }
    }

    private void chooseHome() {
        if (Build.VERSION.SDK_INT >= 29) {
            RoleManager rm = getSystemService(RoleManager.class);
            if (rm.isRoleAvailable(RoleManager.ROLE_HOME) && !getPreferences(0).getBoolean("askedHome", false)) {
                getPreferences(0).edit().putBoolean("askedHome", true).apply();
                try { startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), 2); return; }
                catch (RuntimeException ignored) { }
            }
        }
        go(new Intent(Settings.ACTION_HOME_SETTINGS));
    }

    @SuppressLint("BatteryLife")
    private void battery() {
        try { startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg())); }
        catch (RuntimeException e) { go(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); }
    }

    private void anyApp() {
        List<Ui.App> apps = Ui.installed(this);
        String[] names = new String[apps.size()];
        for (int i = 0; i < names.length; i++) names[i] = apps.get(i).label;
        new AlertDialog.Builder(this).setTitle(getString(R.string.open_app))
                .setItems(names, (d, i) -> Ui.launch(this, apps.get(i))).show();
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { refresh(); }
}
