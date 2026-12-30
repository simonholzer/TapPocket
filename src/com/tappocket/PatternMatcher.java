package com.tappocket;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/** Groups knocks into patterns such as "2", "3" or "2+2" (two, short pause, two). Times in ms. */
final class PatternMatcher {
    static final int PAUSE = 600;       // extra time allowed between two groups
    private static final int SETTLE = 110; // knocks are confirmed about 90 ms late

    private volatile int gap = 400;
    private volatile Set<String> active = Collections.emptySet();
    private final List<Integer> groups = new ArrayList<>();
    private long last;

    void setGap(int ms) { gap = ms; }
    void setActive(Set<String> patterns) { active = patterns; }
    void reset() { groups.clear(); }

    /** Returns the pattern so far. */
    String tap(long t) {
        if (!groups.isEmpty() && t - last <= gap) groups.set(groups.size() - 1, groups.get(groups.size() - 1) + 1);
        else groups.add(1);
        last = t;
        return key();
    }

    /** Call with every sample. Returns a pattern when it is complete, else null. */
    String tick(long t) {
        if (groups.isEmpty() || t - last <= gap + SETTLE) return null;
        String k = key();
        if (t - last <= gap + PAUSE + SETTLE)
            for (String p : active) if (p.startsWith(k + "+")) return null; // more may follow
        groups.clear();
        return k;
    }

    private String key() {
        StringBuilder b = new StringBuilder();
        for (int g : groups) b.append(b.length() > 0 ? "+" : "").append(g);
        return b.toString();
    }
}
