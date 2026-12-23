package com.vozlauncher;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

final class Matcher {
    static final double THRESHOLD = 0.68;

    private Matcher() {}

    static String clean(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    static String sound(String s) {
        s = clean(s).replace("ñ", "ny");
        s = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        s = s.replace("ch", "#").replace("sh", "#").replace("ph", "f").replace("h", "").replace("#", "ch");
        s = s.replace("ll", "y").replaceAll("qu(?=[ei])", "k").replace("q", "k");
        s = s.replaceAll("c(?=[eiy])", "s").replaceAll("c(?!h)", "k");
        s = s.replaceAll("g(?=[ei])", "j").replaceAll("gu(?=[ei])", "g");
        s = s.replace("z", "s").replace("v", "b").replace("w", "u").replace("x", "ks");
        s = s.replaceAll("y(?![aeiou])", "i");
        return s.replaceAll("([a-z])\\1+", "$1").trim();
    }

    static double score(String heard, String phrase) {
        String h = sound(heard), p = sound(phrase);
        if (h.isEmpty() || p.isEmpty()) return 0;
        if (h.equals(p)) return 1;
        if ((" " + h + " ").contains(" " + p + " ")) return 0.97;
        String[] w = h.split(" ");
        String target = p.replace(" ", "");
        int n = p.split(" ").length;
        double best = 0;
        for (int i = 0; i < w.length; i++) {
            StringBuilder sb = new StringBuilder();
            for (int j = i; j < w.length && j < i + n + 2; j++) {
                sb.append(w[j]);
                best = Math.max(best, similarity(sb.toString(), target));
            }
        }
        if (target.length() <= 3 && best < 1) return 0;
        return best * 0.96;
    }

    static double similarity(String a, String b) {
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int c = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(prev[j - 1] + c, Math.min(prev[j], cur[j - 1]) + 1);
            }
            int[] t = prev; prev = cur; cur = t;
        }
        return 1.0 - (double) prev[b.length()] / Math.max(a.length(), b.length());
    }

    static int best(List<String> heard, List<List<String>> commands) {
        int best = -1, bestLen = 0;
        double bestScore = 0;
        for (int i = 0; i < commands.size(); i++) {
            for (String phrase : commands.get(i)) {
                for (int k = 0; k < heard.size(); k++) {
                    double s = score(heard.get(k), phrase) - 0.02 * k;
                    int len = phrase.length();
                    if (s >= THRESHOLD && (s > bestScore + 1e-9
                            || (Math.abs(s - bestScore) < 1e-9 && len > bestLen))) {
                        best = i; bestScore = s; bestLen = len;
                    }
                }
            }
        }
        return best;
    }

    static boolean newer(String tag, String current) {
        String[] a = tag.replaceAll("[^0-9.]", "").split("\\."), b = current.split("\\.");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length && !a[i].isEmpty() ? Integer.parseInt(a[i]) : 0;
            int y = i < b.length ? Integer.parseInt(b[i]) : 0;
            if (x != y) return x > y;
        }
        return false;
    }
}
