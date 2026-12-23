package com.vozlauncher;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Base {
    private Store store;
    private FrameLayout root;
    private ImageView wallpaper;
    private long wallpaperTime;
    private View home, folder;
    private ImageButton mic;
    private TextView status;
    private ObjectAnimator pulse;
    private AlertDialog dialog;
    private boolean startWhenReady;
    private int side;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);
        root.setFitsSystemWindows(true);
        setContentView(root);
        wallpaper = new ImageView(this);
        wallpaper.setScaleType(ImageView.ScaleType.CENTER_CROP);
        wallpaper.setColorFilter(0x59000000);
        root.addView(wallpaper, new FrameLayout.LayoutParams(-1, -1));
        buildHome();
        if (Lang.chosen(this)) Voice.load(this, this::modelLoaded);
        GuardService.start(this);
        intentMode(getIntent());
    }

    private void intentMode(Intent i) {
        if (i.hasCategory(Intent.CATEGORY_LAUNCHER)) store.setNormalMode(false);
    }

    private void showWallpaper() {
        long t = Wallpaper.file(this).lastModified();
        if (t == wallpaperTime) return;
        wallpaperTime = t;
        wallpaper.setImageBitmap(t == 0 ? null : Wallpaper.load(this));
    }

    @Override protected void onResume() {
        super.onResume();
        showWallpaper();
        if (side != store.micSide()) {
            pulse.cancel();
            root.removeView(home);
            buildHome();
        }
        if (store.normalMode() && !openNormalHome()) store.setNormalMode(false);
        if (store.normalMode()) return;
        Lock.lock();
        if (!Lang.chosen(this)) { if (dialog == null) dialog = Lang.pick(this, false, this::recreate); return; }
        Updater.check(this);
    }

    private boolean openNormalHome() {
        android.content.pm.ResolveInfo pick = null;
        for (android.content.pm.ResolveInfo r : getPackageManager().queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(getPackageName()) || pkg.equals("com.android.settings") || !r.activityInfo.exported) continue;
            if (pick == null) pick = r;
        }
        if (pick != null) try {
            startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .setClassName(pick.activityInfo.packageName, pick.activityInfo.name)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (RuntimeException ignored) { }
        Toast.makeText(this, getString(R.string.no_launcher), Toast.LENGTH_LONG).show();
        return false;
    }

    boolean idle() { return hasWindowFocus() && (dialog == null || !dialog.isShowing()) && folder == null && !Voice.listening(); }

    private void goNormal() {
        store.setNormalMode(true);
        if (openNormalHome())
            Toast.makeText(this, getString(R.string.normal_on), Toast.LENGTH_LONG).show();
        else store.setNormalMode(false);
    }

    private void buildHome() {
        FrameLayout h = new FrameLayout(this);
        LinearLayout col = Ui.column(this);
        col.setGravity(Gravity.CENTER);
        android.util.DisplayMetrics m = getResources().getDisplayMetrics();
        int size = Math.min(Ui.dp(this, 380), (int) (Math.min(m.widthPixels, m.heightPixels) * 0.48));
        mic = new ImageButton(this);
        mic.setImageResource(R.drawable.ic_mic);
        mic.setScaleType(ImageView.ScaleType.FIT_CENTER);
        mic.setPadding(size / 5, size / 5, size / 5, size / 5);
        mic.setContentDescription(getString(R.string.microphone));
        mic.setBackground(Ui.shape(this, Ui.RED, 1000));
        mic.setOnClickListener(v -> micTapped());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        lp.bottomMargin = size / 8;
        col.addView(mic, lp);
        status = Ui.text(this, getString(R.string.hint), 28, Ui.WHITE);
        status.setGravity(Gravity.CENTER);
        status.setMinLines(2);
        status.setShadowLayer(Ui.dp(this, 5), 0, 0, 0xFF000000);
        status.setPadding(Ui.dp(this, 24), 0, Ui.dp(this, 24), 0);
        col.addView(status, new LinearLayout.LayoutParams(-1, -2));
        col.setClipChildren(false);
        col.setPadding(0, 0, 0, Ui.dp(this, 56));
        side = store.micSide();
        int width = side == 0 ? -1 : Math.max(size + Ui.dp(this, 48), (int) (m.widthPixels * 0.45));
        h.addView(col, new FrameLayout.LayoutParams(width, -1,
                side < 0 ? Gravity.LEFT : side > 0 ? Gravity.RIGHT : Gravity.CENTER_HORIZONTAL));

        ImageButton lock = new ImageButton(this);
        lock.setImageResource(R.drawable.ic_lock);
        lock.setScaleType(ImageView.ScaleType.FIT_CENTER);
        lock.setAlpha(0.6f);
        lock.setContentDescription(getString(R.string.settings));
        lock.setBackground(Ui.shape(this, Ui.CARD, 100));
        int pad = Ui.dp(this, 13);
        lock.setPadding(pad, pad, pad, pad);
        lock.setOnClickListener(v -> askPin());
        FrameLayout.LayoutParams k = new FrameLayout.LayoutParams(Ui.dp(this, 50), Ui.dp(this, 50),
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        k.bottomMargin = Ui.dp(this, 14);
        h.addView(lock, k);

        pulse = ObjectAnimator.ofPropertyValuesHolder(mic,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.1f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.1f));
        pulse.setDuration(500);
        pulse.setRepeatCount(ValueAnimator.INFINITE);
        pulse.setRepeatMode(ValueAnimator.REVERSE);
        home = h;
        root.addView(h, new FrameLayout.LayoutParams(-1, -1));
    }

    @Override public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        String s = status.getText().toString();
        boolean on = Voice.listening();
        pulse.cancel();
        root.removeView(home);
        buildHome();
        status.setText(s);
        if (on) listeningLook();
        if (folder != null) { home.setVisibility(View.GONE); }
    }

    private void micTapped() {
        if (Voice.listening()) { Voice.finish(); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
            return;
        }
        if (!Voice.ready(this)) {
            startWhenReady = true;
            status.setText(getString(R.string.preparing));
            Voice.load(this, this::modelLoaded);
            return;
        }
        listen();
    }

    private void modelLoaded() {
        if (isDestroyed()) return;
        if (!Voice.ready(this)) { status.setText(getString(R.string.voice_failed, Voice.loadError())); return; }
        if (startWhenReady) { startWhenReady = false; listen(); }
    }

    private void listen() {
        List<Store.Command> cmds = store.commands();
        List<String> phrases = new ArrayList<>();
        for (Store.Command c : cmds) phrases.addAll(c.phrases);
        listeningLook();
        status.setText(getString(R.string.listening));
        Voice.start(phrases, new Voice.Listener() {
            @Override public void onPartial(String t) { status.setText(t); }
            @Override public void onResult(List<String> heard) { idleLook(); handle(heard, cmds); }
            @Override public void onError(String m) { idleLook(); status.setText(getString(R.string.mic_error, m)); }
        });
    }

    private void handle(List<String> heard, List<Store.Command> cmds) {
        if (heard.isEmpty()) { status.setText(getString(R.string.not_heard)); return; }
        if (cmds.isEmpty()) { status.setText(getString(R.string.no_commands, heard.get(0))); return; }
        List<List<String>> phrases = new ArrayList<>();
        for (Store.Command c : cmds) phrases.add(c.phrases);
        int i = Matcher.best(heard, phrases);
        if (i < 0) { status.setText(getString(R.string.no_match, heard.get(0))); return; }
        open(cmds.get(i));
    }

    private void open(Store.Command c) {
        if (c.isMacro()) {
            if (MacroService.instance == null) { status.setText(getString(R.string.macros_off)); return; }
            status.setText(c.name);
            MacroService.instance.play(c.steps, null);
            return;
        }
        List<Ui.App> apps = Ui.resolve(this, c.apps);
        if (apps.isEmpty()) { status.setText(getString(R.string.no_apps, c.name)); return; }
        status.setText(c.name);
        if (c.apps.size() == 1) launch(apps.get(0));
        else showFolder(c.name, apps);
    }

    private void launch(Ui.App a) {
        if (!Ui.launch(this, a)) Toast.makeText(this, getString(R.string.cannot_open, a.label), Toast.LENGTH_LONG).show();
    }

    private void listeningLook() {
        mic.setBackground(Ui.shape(this, Ui.GREEN, 1000));
        pulse.start();
    }

    private void idleLook() {
        pulse.cancel();
        mic.setScaleX(1); mic.setScaleY(1);
        mic.setBackground(Ui.shape(this, Ui.RED, 1000));
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) micTapped();
        else status.setText(getString(R.string.mic_needed));
    }

    private void showFolder(String name, List<Ui.App> apps) {
        closeFolder();
        LinearLayout col = Ui.column(this);
        int p = Ui.dp(this, 20);
        col.setPadding(p, p, p, p);
        LinearLayout top = Ui.row(this);
        ImageButton back = new ImageButton(this);
        back.setImageResource(R.drawable.ic_mic);
        back.setScaleType(ImageView.ScaleType.FIT_CENTER);
        back.setPadding(p, p, p, p);
        back.setContentDescription(getString(R.string.back_mic));
        back.setBackground(Ui.shape(this, Ui.RED, 100));
        back.setOnClickListener(v -> reset());
        top.addView(back, new LinearLayout.LayoutParams(Ui.dp(this, 88), Ui.dp(this, 88)));
        TextView t = Ui.text(this, name, 34, Ui.WHITE);
        t.setPadding(p, 0, 0, 0);
        top.addView(t);
        col.addView(top);

        GridView g = new GridView(this);
        g.setNumColumns(GridView.AUTO_FIT);
        g.setColumnWidth(Ui.dp(this, 170));
        g.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        g.setVerticalSpacing(p);
        g.setPadding(0, p, 0, 0);
        g.setAdapter(new ArrayAdapter<Ui.App>(this, 0, apps) {
            @Override public View getView(int i, View old, android.view.ViewGroup parent) {
                LinearLayout cell = Ui.column(MainActivity.this);
                cell.setGravity(Gravity.CENTER);
                ImageView iv = new ImageView(MainActivity.this);
                iv.setImageDrawable(getItem(i).icon);
                cell.addView(iv, new LinearLayout.LayoutParams(Ui.dp(MainActivity.this, 116), Ui.dp(MainActivity.this, 116)));
                TextView l = Ui.text(MainActivity.this, getItem(i).label, 20, Ui.WHITE);
                l.setGravity(Gravity.CENTER);
                l.setMaxLines(2);
                cell.addView(l);
                return cell;
            }
        });
        g.setOnItemClickListener((a, v, i, id) -> launch(apps.get(i)));
        col.addView(g, new LinearLayout.LayoutParams(-1, 0, 1));
        folder = col;
        home.setVisibility(View.GONE);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));
    }

    private void closeFolder() {
        if (folder != null) { root.removeView(folder); folder = null; }
        home.setVisibility(View.VISIBLE);
    }

    private void reset() {
        startWhenReady = false;
        Voice.cancel();
        idleLook();
        closeFolder();
        if (dialog != null) { dialog.dismiss(); dialog = null; }
        status.setText(getString(R.string.hint));
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); MacroService.stopAll(); reset(); intentMode(i); }
    @Override protected void onStop() { super.onStop(); reset(); }

    @Override protected void onPause() {
        super.onPause();
        if (Voice.listening()) { Voice.cancel(); idleLook(); status.setText(getString(R.string.hint)); }
    }

    @Override public void onBackPressed() { reset(); }

    private void askPin() {
        reset();
        if (store.hasPin()) {
            long wait = store.lockedSeconds();
            if (wait > 0) { status.setText(getString(R.string.wait_seconds, wait)); return; }
            dialog = pinDialog(this, getString(R.string.enter_pin), getString(R.string.settings),
                    pin -> unlock(pin, () -> startActivity(new Intent(this, ConfigActivity.class))),
                    getString(R.string.normal_screen), pin -> unlock(pin, this::goNormal));
        } else dialog = newPin(this, store, () -> {
            Lock.unlock();
            startActivity(new Intent(this, ConfigActivity.class));
        });
    }

    private String unlock(String pin, Runnable then) {
        if (pin.isEmpty()) return getString(R.string.type_pin);
        if (store.lockedSeconds() > 0) return getString(R.string.too_many);
        if (!store.checkPin(pin)) return store.lockedSeconds() > 0 ? getString(R.string.too_many) : getString(R.string.wrong_pin);
        Lock.unlock();
        then.run();
        return null;
    }

    interface PinCheck { String check(String pin); }

    static AlertDialog newPin(Activity a, Store s, Runnable done) {
        String[] first = {null};
        AlertDialog[] d = {null};
        d[0] = pinDialog(a, a.getString(R.string.create_pin), a.getString(R.string.ok), pin -> {
            if (first[0] == null) {
                if (pin.length() < 4) return a.getString(R.string.pin_short);
                first[0] = pin;
                d[0].setTitle(a.getString(R.string.repeat_pin));
                return "";
            }
            if (!first[0].equals(pin)) {
                first[0] = null;
                d[0].setTitle(a.getString(R.string.create_pin));
                return a.getString(R.string.pin_mismatch);
            }
            s.setPin(pin);
            done.run();
            return null;
        }, null, null);
        return d[0];
    }

    static AlertDialog pinDialog(Activity a, String title, String okText, PinCheck check,
            String altText, PinCheck alt) {
        EditText e = new EditText(a);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(8)});
        e.setTextSize(28);
        e.setGravity(Gravity.CENTER);
        FrameLayout f = new FrameLayout(a);
        int p = Ui.dp(a, 24);
        f.setPadding(p, p / 2, p, 0);
        f.addView(e);
        AlertDialog.Builder b = new AlertDialog.Builder(a).setTitle(title).setView(f)
                .setPositiveButton(okText, null).setNegativeButton(a.getString(R.string.cancel), null);
        if (alt != null) b.setNeutralButton(altText, null);
        AlertDialog d = b.create();
        d.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        d.show();
        java.util.function.Consumer<PinCheck> run = chk -> {
            String err = chk.check(e.getText().toString());
            if (err == null) { d.dismiss(); return; }
            e.setText("");
            e.setError(err.isEmpty() ? null : err);
        };
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> run.accept(check));
        if (alt != null) d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> run.accept(alt));
        e.setOnEditorActionListener((v, id, ev) -> { if (ev == null || ev.getAction() == 0) run.accept(check); return true; });
        e.requestFocus();
        return d;
    }
}
