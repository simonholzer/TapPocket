package com.tappocket;

import android.content.Context;
import android.content.SharedPreferences;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** The last triggered actions, newest first. One line each: time;pattern;action;strength in m/s² */
final class History {
    private static final int KEEP = 100;
    final SharedPreferences p;
    private final Context c;
    History(Context c) {
        this.c = c;
        p = c.getSharedPreferences("history", Context.MODE_PRIVATE);
        // Older versions stored positions on the slider scale of that time.
        if (p.contains("log")) convert("log", 0.6, 25);
        if (p.contains("log2")) convert("log2", 0.15, 50);
    }
    private void convert(String key, double min, double max) {
        StringBuilder b = new StringBuilder();
        for (String l : p.getString(key, "").split("\n")) {
            int i = l.lastIndexOf(';');
            if (i > 0) b.append(l, 0, i + 1).append(min * Math.pow(max / min, Integer.parseInt(l.substring(i + 1)) / 100.0)).append('\n');
        }
        p.edit().putString("log3", b + p.getString("log3", "")).remove(key).apply();
    }

    void add(long time, String pattern, String action, double strength) {
        List<String> l = lines();
        l.add(0, time + ";" + pattern + ";" + action + ";" + strength);
        p.edit().putString("log3", String.join("\n", l.subList(0, Math.min(KEEP, l.size())))).apply();
    }
    void clear() { p.edit().clear().apply(); }

    private List<String> lines() {
        List<String> l = new ArrayList<>();
        for (String s : p.getString("log3", "").split("\n")) if (!s.isEmpty()) l.add(s);
        return l;
    }
    /** Entries ready to show. */
    List<String> entries() {
        SimpleDateFormat f = new SimpleDateFormat(c.getString(R.string.date_log), Lang.locale(c));
        List<String> out = new ArrayList<>();
        for (String s : lines()) {
            String[] x = s.split(";");
            out.add(f.format(new Date(Long.parseLong(x[0]))) + "\n" + Prefs.label(x[1]) + "  →  " + Prefs.name(c, x[2])
                    + "  " + c.getString(R.string.entry_strength, "" + Math.round(100 * TapDetector.position(Double.parseDouble(x[3])))));
        }
        return out;
    }
}
