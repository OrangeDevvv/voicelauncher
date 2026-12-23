package com.vozlauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class Store {
    static final class Step {
        String app;
        long delay;
        float x, y, x2, y2;
        long dur;

        boolean isSwipe() { return x != x2 || y != y2; }

        JSONObject json() throws JSONException {
            return new JSONObject().putOpt("app", app).put("delay", delay).put("dur", dur)
                    .put("x", (double) x).put("y", (double) y).put("x2", (double) x2).put("y2", (double) y2);
        }

        static Step from(JSONObject o) throws JSONException {
            Step s = new Step();
            s.app = o.has("app") ? o.getString("app") : null;
            s.delay = o.getLong("delay"); s.dur = o.getLong("dur");
            s.x = (float) o.getDouble("x"); s.y = (float) o.getDouble("y");
            s.x2 = (float) o.getDouble("x2"); s.y2 = (float) o.getDouble("y2");
            return s;
        }
    }

    static final class Command {
        String id = UUID.randomUUID().toString();
        String name = "";
        List<String> phrases = new ArrayList<>();
        List<String> apps = new ArrayList<>();
        List<Step> steps = new ArrayList<>();

        boolean isMacro() { return !steps.isEmpty(); }
    }

    private final SharedPreferences p;

    Store(Context c) { p = c.getSharedPreferences("voz", Context.MODE_PRIVATE); }

    List<Command> commands() {
        List<Command> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(p.getString("commands", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Command c = new Command();
                c.id = o.getString("id");
                c.name = o.getString("name");
                c.phrases = list(o.getJSONArray("phrases"));
                c.apps = list(o.getJSONArray("apps"));
                JSONArray st = o.optJSONArray("steps");
                for (int k = 0; st != null && k < st.length(); k++) c.steps.add(Step.from(st.getJSONObject(k)));
                out.add(c);
            }
        } catch (JSONException e) { throw new IllegalStateException(e); }
        return out;
    }

    private static List<String> list(JSONArray a) throws JSONException {
        List<String> l = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) l.add(a.getString(i));
        return l;
    }

    Command find(String id) {
        for (Command c : commands()) if (c.id.equals(id)) return c;
        return null;
    }

    void save(Command c) {
        List<Command> all = commands();
        int at = -1;
        for (int i = 0; i < all.size(); i++) if (all.get(i).id.equals(c.id)) at = i;
        if (at >= 0) all.set(at, c); else all.add(c);
        write(all);
    }

    void delete(String id) {
        List<Command> all = commands();
        all.removeIf(c -> c.id.equals(id));
        write(all);
    }

    private void write(List<Command> all) {
        try {
            JSONArray a = new JSONArray();
            for (Command c : all) {
                JSONArray st = new JSONArray();
                for (Step s : c.steps) st.put(s.json());
                a.put(new JSONObject().put("id", c.id).put("name", c.name)
                    .put("phrases", new JSONArray(c.phrases)).put("apps", new JSONArray(c.apps)).put("steps", st));
            }
            p.edit().putString("commands", a.toString()).commit();
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }

    boolean normalMode() { return p.getBoolean("normal", false); }
    void setNormalMode(boolean on) { p.edit().putBoolean("normal", on).commit(); }

    int micSide() { return p.getInt("side", 0); }
    void setMicSide(int side) { p.edit().putInt("side", side).commit(); }

    Set<String> exceptions() { return new TreeSet<>(p.getStringSet("exceptions", Set.of())); }

    void except(String pkg, boolean on) {
        Set<String> s = exceptions();
        if (on) s.add(pkg); else s.remove(pkg);
        p.edit().putStringSet("exceptions", s).commit();
    }

    List<String> closed() {
        String s = p.getString("closed", "");
        return s.isEmpty() ? new ArrayList<>() : new ArrayList<>(List.of(s.split(",")));
    }

    void addClosed(String pkg) {
        List<String> l = closed();
        if (!l.isEmpty() && l.get(0).equals(pkg)) return;
        l.remove(pkg);
        l.add(0, pkg);
        p.edit().putString("closed", String.join(",", l.subList(0, Math.min(l.size(), 6)))).apply();
    }

    boolean hasPin() { return p.contains("pin"); }

    void setPin(String pin) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        p.edit().putString("salt", b64(salt)).putString("pin", b64(hash(pin, salt)))
                .remove("fails").remove("until").commit();
    }

    boolean checkPin(String pin) {
        boolean ok = MessageDigest.isEqual(Base64.decode(p.getString("pin", ""), Base64.NO_WRAP),
                hash(pin, Base64.decode(p.getString("salt", ""), Base64.NO_WRAP)));
        int fails = ok ? 0 : p.getInt("fails", 0) + 1;
        SharedPreferences.Editor e = p.edit().putInt("fails", fails);
        if (fails >= 5) e.putInt("fails", 0).putLong("until", System.currentTimeMillis() + 30_000);
        e.commit();
        return ok;
    }

    long lockedSeconds() {
        long left = p.getLong("until", 0) - System.currentTimeMillis();
        return left <= 0 || left > 30_000 ? 0 : (left + 999) / 1000;
    }

    private static String b64(byte[] b) { return Base64.encodeToString(b, Base64.NO_WRAP); }

    private static byte[] hash(String pin, byte[] salt) {
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(new PBEKeySpec(pin.toCharArray(), salt, 20_000, 256)).getEncoded();
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
}
