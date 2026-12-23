package com.vozlauncher;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.*;
import java.util.*;

public class EditActivity extends Base {
    private Store store;
    private Store.Command cmd;
    private EditText name, phrases;
    private Button record;
    private TextView heard, count;
    private LinearLayout appList, appsBox, macroBox, stepList;
    private RadioButton macroMode;
    private final List<Store.Step> steps = new ArrayList<>();
    private final Set<String> chosen = new LinkedHashSet<>();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        String id = getIntent().getStringExtra("id");
        cmd = id == null ? null : store.find(id);
        boolean isNew = cmd == null;
        if (isNew) cmd = new Store.Command();

        LinearLayout page = Ui.page(this, getString(isNew ? R.string.new_command : R.string.edit_command));
        ((LinearLayout) page.getChildAt(0)).addView(Ui.button(this, getString(R.string.save), Ui.GREEN, v -> save()));
        ScrollView scroll = new ScrollView(this);
        LinearLayout c = Ui.column(this);
        page.setFocusableInTouchMode(true);
        scroll.addView(c);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        FrameLayout f = new FrameLayout(this);
        f.setFitsSystemWindows(true);
        f.addView(page);
        setContentView(f);

        label(c, getString(R.string.name));
        name = field(getString(R.string.name_hint), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        name.setText(cmd.name);
        c.addView(name);

        label(c, getString(R.string.phrases));
        phrases = field(getString(R.string.phrases_hint), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        phrases.setMinLines(2);
        phrases.setText(String.join("\n", cmd.phrases));
        c.addView(phrases);
        record = Ui.button(this, "", Ui.RED, v -> record());
        c.addView(record, Ui.lp(this, -2, -2, 0, 5));
        heard = Ui.text(this, getString(R.string.voice_tip), 15, Ui.GREY);
        c.addView(heard);
        idle();

        label(c, getString(R.string.action));
        RadioGroup mode = new RadioGroup(this);
        RadioButton appsMode = radio(getString(R.string.mode_apps));
        macroMode = radio(getString(R.string.mode_macro));
        mode.addView(appsMode);
        mode.addView(macroMode);
        c.addView(mode);
        appsBox = Ui.column(this);
        macroBox = Ui.column(this);
        c.addView(appsBox);
        c.addView(macroBox);
        steps.addAll(cmd.steps);
        buildMacroBox();
        mode.setOnCheckedChangeListener((g, x) -> showMode());
        mode.check(cmd.isMacro() ? macroMode.getId() : appsMode.getId());
        showMode();

        count = label(appsBox, "");
        EditText search = field(getString(R.string.search), InputType.TYPE_CLASS_TEXT);
        appsBox.addView(search);
        appList = Ui.column(this);
        appsBox.addView(appList);

        List<Ui.App> all = Ui.installed(this);
        for (Ui.App a : Ui.resolve(this, cmd.apps)) chosen.add(a.id);
        all.sort(Comparator.comparing(a -> !chosen.contains(a.id)));
        for (Ui.App a : all) {
            CheckBox cb = new CheckBox(this);
            cb.setText(a.label);
            cb.setTextSize(18);
            cb.setTextColor(Ui.WHITE);
            int s = Ui.dp(this, 40);
            a.icon.setBounds(0, 0, s, s);
            cb.setCompoundDrawablesRelative(a.icon, null, null, null);
            cb.setCompoundDrawablePadding(Ui.dp(this, 14));
            cb.setPadding(Ui.dp(this, 10), Ui.dp(this, 9), 0, Ui.dp(this, 9));
            cb.setChecked(chosen.contains(a.id));
            cb.setOnCheckedChangeListener((v, on) -> {
                if (on) chosen.add(a.id); else chosen.remove(a.id);
                showCount();
            });
            appList.addView(cb, new LinearLayout.LayoutParams(-1, -2));
        }
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable e) {
                String q = Matcher.sound(e.toString());
                for (int i = 0; i < appList.getChildCount(); i++) {
                    TextView t = (TextView) appList.getChildAt(i);
                    t.setVisibility(Matcher.sound(t.getText().toString()).contains(q) ? View.VISIBLE : View.GONE);
                }
            }
        });
        showCount();
        Voice.load(this, () -> { });
    }

    private RadioButton radio(String s) {
        RadioButton r = new RadioButton(this);
        r.setId(View.generateViewId());
        r.setText(s);
        r.setTextSize(18);
        r.setTextColor(Ui.WHITE);
        r.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), 0, Ui.dp(this, 8));
        return r;
    }

    private void showMode() {
        boolean m = macroMode.isChecked();
        macroBox.setVisibility(m ? View.VISIBLE : View.GONE);
        appsBox.setVisibility(m ? View.GONE : View.VISIBLE);
    }

    private void buildMacroBox() {
        label(macroBox, getString(R.string.steps));
        stepList = Ui.column(this);
        macroBox.addView(stepList);
        LinearLayout r1 = Ui.row(this), r2 = Ui.row(this);
        r1.addView(Ui.button(this, getString(R.string.record_taps), Ui.RED, v -> recordSteps()), Ui.lp(this, 0, -2, 1, 5));
        r1.addView(Ui.button(this, getString(R.string.play_macro), Ui.GREEN, v -> playSteps()), Ui.lp(this, 0, -2, 1, 5));
        r2.addView(Ui.button(this, getString(R.string.open_app), Ui.CARD, v -> pickApp(id -> { addApp(id); showSteps(); })), Ui.lp(this, 0, -2, 1, 5));
        r2.addView(Ui.button(this, getString(R.string.wait_1), Ui.CARD, v -> {
            Store.Step s = new Store.Step();
            s.delay = 1000;
            steps.add(s);
            showSteps();
        }), Ui.lp(this, 0, -2, 1, 5));
        macroBox.addView(r1);
        macroBox.addView(r2);
        macroBox.addView(Ui.text(this, getString(R.string.macro_tip), 15, Ui.GREY));
        showSteps();
    }

    private void addApp(String id) {
        Store.Step s = new Store.Step();
        s.app = id;
        steps.add(s);
    }

    private void showSteps() {
        stepList.removeAllViews();
        if (steps.isEmpty()) stepList.addView(Ui.text(this, getString(R.string.no_steps), 17, Ui.GREY));
        for (int i = 0; i < steps.size(); i++) {
            int at = i;
            Store.Step s = steps.get(i);
            String what;
            if (s.app != null) {
                List<Ui.App> a = Ui.resolve(this, Collections.singletonList(s.app));
                what = getString(R.string.step_open, a.isEmpty() ? "?" : a.get(0).label);
            } else if (s.dur == 0) what = getString(R.string.step_wait);
            else what = getString(s.isSwipe() ? R.string.step_swipe : s.dur >= 500 ? R.string.step_hold : R.string.step_tap,
                    Math.round(s.x * 100), Math.round(s.y * 100));
            LinearLayout r = Ui.row(this);
            r.setBackground(Ui.shape(this, Ui.CARD, 12));
            r.setPadding(Ui.dp(this, 12), Ui.dp(this, 3), Ui.dp(this, 6), Ui.dp(this, 3));
            r.addView(Ui.text(this, (i + 1) + ". " + what, 17, Ui.WHITE), new LinearLayout.LayoutParams(0, -2, 1));
            r.addView(small(getString(R.string.delay, s.delay / 1000f), v -> editDelay(s)));
            if (i > 0) r.addView(small(getString(R.string.up), v -> { Collections.swap(steps, at, at - 1); showSteps(); }));
            r.addView(small(getString(R.string.delete), v -> { steps.remove(at); showSteps(); }));
            stepList.addView(r, Ui.lp(this, -1, -2, 0, 3));
        }
    }

    private Button small(String s, View.OnClickListener l) {
        Button b = Ui.button(this, s, 0x33FFFFFF, l);
        b.setTextSize(15);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        LinearLayout.LayoutParams p = Ui.lp(this, -2, -2, 0, 3);
        b.setLayoutParams(p);
        return b;
    }

    private void editDelay(Store.Step s) {
        EditText e = field(getString(R.string.seconds), InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setText(String.format(Locale.ROOT, "%.1f", s.delay / 1000f));
        new android.app.AlertDialog.Builder(this).setTitle(getString(R.string.delay_title)).setView(e)
                .setPositiveButton(getString(R.string.ok), (d, w) -> {
                    try { s.delay = Math.round(Math.min(60, Double.parseDouble(e.getText().toString().replace(',', '.'))) * 1000); }
                    catch (NumberFormatException x) { toast(getString(R.string.bad_number)); }
                    showSteps();
                }).setNegativeButton(getString(R.string.cancel), null).show();
    }

    private void pickApp(java.util.function.Consumer<String> then) {
        List<Ui.App> apps = Ui.installed(this);
        String[] names = new String[apps.size()];
        for (int i = 0; i < names.length; i++) names[i] = apps.get(i).label;
        new android.app.AlertDialog.Builder(this).setTitle(getString(R.string.choose_app))
                .setItems(names, (d, i) -> then.accept(apps.get(i).id)).show();
    }

    private boolean macrosReady() {
        View f = getCurrentFocus();
        if (f != null) f.clearFocus();
        ((View) appsBox.getParent().getParent().getParent()).requestFocus();
        if (MacroService.instance != null) return true;
        ConfigActivity.macroHelp(this);
        return false;
    }

    private void recordSteps() {
        if (!macrosReady()) return;
        pickApp(id -> MacroService.instance.record(id, got -> {
            if (got != null) { addApp(id); steps.addAll(got); }
            showSteps();
            comeBack();
        }));
    }

    private void playSteps() {
        if (steps.isEmpty()) { toast(getString(R.string.steps_first)); return; }
        if (macrosReady()) MacroService.instance.play(steps, this::comeBack);
    }

    private void comeBack() {
        for (android.app.ActivityManager.AppTask t : getSystemService(android.app.ActivityManager.class).getAppTasks())
            if (t.getTaskInfo().taskId == getTaskId()) { t.moveToFront(); return; }
    }

    private void showCount() {
        int n = chosen.size();
        count.setText(n == 0 ? getString(R.string.apps_none) : n == 1 ? getString(R.string.apps_one) : getString(R.string.apps_many, n));
    }

    private TextView label(LinearLayout c, String s) {
        TextView t = Ui.text(this, s, 17, Ui.YELLOW);
        t.setPadding(0, Ui.dp(this, 20), 0, Ui.dp(this, 4));
        c.addView(t);
        return t;
    }

    private EditText field(String hint, int type) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(type);
        e.setTextSize(19);
        e.setTextColor(Ui.WHITE);
        e.setHintTextColor(0xFF7F8DAD);
        return e;
    }

    private void idle() { record.setText(getString(R.string.add_voice)); }

    private void record() {
        if (Voice.listening()) { Voice.finish(); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
            return;
        }
        if (!Voice.ready(this)) { heard.setText(getString(R.string.voice_wait)); Voice.load(this, () -> { }); return; }
        record.setText(getString(R.string.listening_tap));
        Voice.start(Collections.emptyList(), new Voice.Listener() {
            @Override public void onPartial(String t) { heard.setText(t); }
            @Override public void onResult(List<String> r) {
                idle();
                if (r.isEmpty()) { heard.setText(getString(R.string.not_heard)); return; }
                String t = r.get(0);
                if (lines().contains(t)) { heard.setText(getString(R.string.already, t)); return; }
                String now = phrases.getText().toString().trim();
                phrases.setText(now.isEmpty() ? t : now + "\n" + t);
                heard.setText(getString(R.string.added, t));
            }
            @Override public void onError(String m) { idle(); heard.setText(getString(R.string.mic_error, m)); }
        });
    }

    private List<String> lines() {
        Set<String> out = new LinkedHashSet<>();
        for (String l : phrases.getText().toString().split("\n")) {
            String t = Matcher.clean(l);
            if (!t.isEmpty()) out.add(t);
        }
        return new ArrayList<>(out);
    }

    private void save() {
        List<String> ph = lines();
        String n = name.getText().toString().trim();
        if (ph.isEmpty() && !n.isEmpty() && !Matcher.clean(n).isEmpty()) ph.add(Matcher.clean(n));
        if (ph.isEmpty()) { toast(getString(R.string.need_phrase)); return; }
        boolean macro = macroMode.isChecked();
        if (macro && steps.isEmpty()) { toast(getString(R.string.need_steps)); return; }
        if (!macro && chosen.isEmpty()) { toast(getString(R.string.need_app)); return; }
        for (Store.Command o : store.commands()) {
            if (o.id.equals(cmd.id)) continue;
            for (String p : o.phrases) for (String q : ph)
                if (Matcher.sound(p).equals(Matcher.sound(q))) { toast(getString(R.string.used, q, o.name)); return; }
        }
        cmd.name = n.isEmpty() ? ph.get(0).substring(0, 1).toUpperCase(Locale.ROOT) + ph.get(0).substring(1) : n;
        cmd.phrases = ph;
        cmd.apps = macro ? new ArrayList<>() : new ArrayList<>(chosen);
        cmd.steps = macro ? new ArrayList<>(steps) : new ArrayList<>();
        store.save(cmd);
        finish();
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) {
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) record();
        else heard.setText(getString(R.string.mic_needed));
    }

    @Override protected void onPause() { super.onPause(); if (Voice.listening()) { Voice.cancel(); idle(); } }
}
