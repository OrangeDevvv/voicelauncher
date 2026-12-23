package com.vozlauncher;

import android.annotation.SuppressLint;
import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.android.StorageService;

final class Voice {
    interface Listener {
        void onPartial(String text);
        void onResult(List<String> heard);
        void onError(String message);
    }

    private static final int RATE = 16000;
    private static final long NO_SPEECH_MS = 6000, MAX_MS = 12000;
    private static final Handler UI = new Handler(Looper.getMainLooper());

    private static Model model;
    private static String lang = "";
    private static boolean loading;
    private static String loadError;
    private static final List<Runnable> waiting = new ArrayList<>();
    private static Session current;

    private Voice() {}

    static void load(Context c, Runnable done) {
        Context app = c.getApplicationContext();
        String want = Lang.get(app);
        if (ready(app)) { done.run(); return; }
        waiting.add(done);
        if (loading) return;
        loading = true;
        loadError = null;
        StorageService.unpack(app, "model-" + want, "model",
                m -> {
                    Model old = model;
                    model = m;
                    lang = want;
                    if (old != null) { cancel(); old.close(); }
                    if (want.equals(Lang.get(app))) finishLoad();
                    else { loading = false; load(app, () -> { }); }
                },
                e -> { Log.e("VoiceLauncher", "model", e); loadError = String.valueOf(e.getMessage()); finishLoad(); });
    }

    private static void finishLoad() {
        loading = false;
        List<Runnable> w = new ArrayList<>(waiting);
        waiting.clear();
        for (Runnable r : w) r.run();
    }

    static boolean ready(Context c) { return model != null && lang.equals(Lang.get(c)); }
    static String loadError() { return loadError; }
    static boolean listening() { return current != null; }

    static void start(List<String> phrases, Listener l) {
        cancel();
        current = new Session(phrases, l);
        new Thread(current, "voice").start();
    }

    static void finish() { if (current != null) current.stop = true; }

    static void cancel() {
        if (current != null) { current.cancelled = true; current.stop = true; current = null; }
    }

    private static final class Session implements Runnable {
        final List<String> phrases;
        final Listener listener;
        volatile boolean stop, cancelled;
        final Set<String> free = new LinkedHashSet<>(), guided = new LinkedHashSet<>();

        Session(List<String> phrases, Listener l) { this.phrases = phrases; listener = l; }

        void post(Runnable r) { UI.post(() -> { if (!cancelled) r.run(); }); }

        void end(Runnable r) { post(() -> { if (current == this) current = null; r.run(); }); }

        @SuppressLint("MissingPermission")
        @Override public void run() {
            AudioRecord rec = null;
            Recognizer open = null, grammar = null;
            try {
                int min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
                rec = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE,
                        AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, RATE * 2));
                if (rec.getState() != AudioRecord.STATE_INITIALIZED) throw new IllegalStateException("no microphone");
                rec.startRecording();
                if (rec.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) throw new IllegalStateException("microphone busy");
                open = new Recognizer(model, RATE);
                open.setMaxAlternatives(5);
                if (!phrases.isEmpty()) {
                    JSONArray g = new JSONArray();
                    for (String p : phrases) g.put(Matcher.clean(p));
                    g.put("[unk]");
                    grammar = new Recognizer(model, RATE, g.toString());
                    grammar.setWords(true);
                }
                short[] buf = new short[RATE / 10];
                long t0 = SystemClock.elapsedRealtime();
                String last = "";
                while (!stop) {
                    int n = rec.read(buf, 0, buf.length);
                    if (n < 0) throw new IllegalStateException("audio " + n);
                    if (grammar != null && grammar.acceptWaveForm(buf, n)) addGuided(grammar.getResult());
                    boolean ended = open.acceptWaveForm(buf, n);
                    if (ended) {
                        addFree(open.getResult());
                        if (!free.isEmpty()) break;
                    } else {
                        String part = new JSONObject(open.getPartialResult()).optString("partial");
                        if (!part.isEmpty() && !part.equals(last)) {
                            last = part;
                            post(() -> listener.onPartial(part));
                        }
                    }
                    long t = SystemClock.elapsedRealtime() - t0;
                    if (t > MAX_MS || (last.isEmpty() && t > NO_SPEECH_MS)) break;
                }
                if (cancelled) return;
                addFree(open.getFinalResult());
                if (grammar != null) addGuided(grammar.getFinalResult());
                List<String> out = new ArrayList<>(free);
                out.addAll(Math.min(1, out.size()), guided);
                Log.i("VoiceLauncher", "heard=" + out);
                end(() -> listener.onResult(out));
            } catch (Throwable e) {
                Log.e("VoiceLauncher", "listen", e);
                end(() -> listener.onError(String.valueOf(e.getMessage())));
            } finally {
                if (rec != null) rec.release();
                if (open != null) open.close();
                if (grammar != null) grammar.close();
            }
        }

        void addFree(String json) throws JSONException {
            JSONArray a = new JSONObject(json).optJSONArray("alternatives");
            for (int i = 0; a != null && i < a.length(); i++) {
                String t = a.getJSONObject(i).optString("text").trim();
                if (!t.isEmpty()) free.add(t);
            }
        }

        void addGuided(String json) throws JSONException {
            JSONArray a = new JSONObject(json).optJSONArray("result");
            if (a == null) return;
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < a.length(); i++) {
                JSONObject w = a.getJSONObject(i);
                String t = w.getString("word");
                if (t.equals("[unk]") || w.optDouble("conf", 1) < 0.75) continue;
                sb.append(t).append(' ');
            }
            if (sb.length() > 0) guided.add(sb.toString().trim());
        }
    }
}
