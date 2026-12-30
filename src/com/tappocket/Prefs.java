package com.tappocket;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** All settings, and the lists of patterns and actions. */
final class Prefs {
    static final String[] PATTERNS = {"2", "3", "4", "2+1", "1+2", "2+2", "2+3", "3+2"};
    static final String[] ACTIONS = {"none", "next", "prev", "play", "time", "date", "battery", "up", "down", "torch"};
    static final int MUSIC = 0, HEADPHONES = 1, ALWAYS = 2;

    final SharedPreferences p;
    Prefs(Context c) {
        p = c.getSharedPreferences("settings", Context.MODE_PRIVATE);
        if (p.contains("sensitivity")) // up to version 1.1: 1..100 on a shorter scale
            p.edit().putFloat("limit", (float) oldScale(1 - p.getInt("sensitivity", 60) / 100.0)).remove("sensitivity").apply();
    }
    static double oldScale(double position) { return 0.6 * Math.pow(25 / 0.6, position); }

    boolean on() { return p.getBoolean("on", false); }
    /** Weakest knock that counts, in m/s², so that it stays right if the slider ever changes. */
    float limit() { return Math.max((float) TapDetector.MIN, p.getFloat("limit", (float) TapDetector.DEFAULT)); }
    int gap() { return p.getInt("gap", 400); }
    int when() { return p.getInt("when", MUSIC); }
    boolean screenOffOnly() { return p.getBoolean("screenOff", true); }
    boolean vibrate() { return p.getBoolean("vibrate", true); }
    boolean headphonesOnly() { return p.getBoolean("privateSpeech", false); }
    String language() { return p.getString("language", ""); }
    boolean pauseMusic() { return p.getBoolean("pauseMusic", true); }
    String action(String pattern) {
        return p.getString("do_" + pattern, pattern.equals("2") ? "next" : pattern.equals("3") ? "time" : "none");
    }
    Set<String> active() {
        Set<String> s = new HashSet<>();
        for (String k : PATTERNS) if (!action(k).equals("none")) s.add(k);
        return s;
    }
    void set(String key, Object v) {
        SharedPreferences.Editor e = p.edit();
        if (v instanceof Boolean) e.putBoolean(key, (Boolean) v);
        else if (v instanceof Float) e.putFloat(key, (Float) v);
        else if (v instanceof Integer) e.putInt(key, (Integer) v);
        else e.putString(key, (String) v);
        e.apply();
    }
    static String name(Context c, String action) {
        return c.getResources().getStringArray(R.array.actions)[Math.max(0, Arrays.asList(ACTIONS).indexOf(action))];
    }
    /** "2+2" -> "2× · Pause · 2×" */
    static String label(String pattern) { return pattern.replace("+", "× · Pause · ") + "×"; }
    static String dots(String pattern) {
        StringBuilder b = new StringBuilder();
        for (char c : pattern.toCharArray()) b.append(c == '+' ? "   " : "●".repeat(c - '0'));
        return b.toString();
    }
}
