package com.tappocket;

import java.util.*;

/** Simulated sensor data; real pockets still have to be tried on the phone. */
public class DetectorTest {
    static final int HZ = 400;
    interface Motion { double[] at(double t); }

    static List<String> run(double secs, double limit, Set<String> active, Motion m, double[][] taps, long seed) {
        TapDetector d = new TapDetector(); d.setLimit(limit);
        PatternMatcher p = new PatternMatcher(); p.setActive(active);
        Random r = new Random(seed);
        List<String> out = new ArrayList<>();
        for (int i = 0; i < secs * HZ; i++) {
            double t = (double) i / HZ;
            double[] a = m.at(t);
            for (double[] k : taps) { // {time, strength}: damped 70 Hz ringing
                double s = t - k[0];
                if (s >= 0 && s < 0.1) {
                    double w = k[1] * Math.exp(-s / 0.010) * Math.cos(2 * Math.PI * 70 * s);
                    a[2] += w; a[0] += 0.25 * w; a[1] += 0.2 * w;
                }
            }
            for (int j = 0; j < 3; j++) a[j] += r.nextGaussian() * 0.03;
            long ns = 1_000_000_000L + (long) (t * 1e9);
            if (d.process(ns, a[0], a[1], a[2]) > 0) p.tap(d.tapTime / 1_000_000);
            String k = p.tick(ns / 1_000_000);
            if (k != null) out.add(k);
        }
        return out;
    }

    static double[][] taps(double strength, double... at) {
        double[][] r = new double[at.length][];
        for (int i = 0; i < at.length; i++) r[i] = new double[]{at[i], strength};
        return r;
    }
    static Motion still = t -> new double[]{0, 0, 9.81};
    static Motion walk = t -> { // steps at 1.9 Hz with a heel impact each
        double ph = (t * 1.9) % 1 / 1.9, hit = 9 * Math.exp(-ph / 0.04) * Math.sin(2 * Math.PI * 12 * ph);
        return new double[]{2 * Math.sin(12 * t) + 0.5 * hit, 9.5 + hit, 2 + 2 * Math.sin(6 * t) + 0.5 * hit};
    };
    static Motion shake = t -> new double[]{15 * Math.sin(40 * t), 5, 15 * Math.sin(37 * t)};

    static void eq(String name, Object want, Object got) {
        if (!want.equals(got)) throw new AssertionError(name + ": want " + want + ", got " + got);
        System.out.println("ok  " + name + " " + got);
    }

    public static void main(String[] x) {
        Set<String> all = new HashSet<>(Arrays.asList("2", "3", "4", "1+2", "2+1", "2+2", "2+3", "3+2"));
        Set<String> few = new HashSet<>(Arrays.asList("2", "3"));
        double[] pat2 = {2, 2.25}, pat3 = {2, 2.25, 2.5}, pat22 = {2, 2.25, 2.95, 3.2};
        eq("2x", List.of("2"), run(6, 2.7, few, still, taps(9, pat2), 1));
        eq("3x", List.of("3"), run(6, 2.7, few, still, taps(9, pat3), 2));
        eq("4x", List.of("4"), run(6, 2.7, all, still, taps(9, 2, 2.2, 2.4, 2.6), 2));
        eq("2+2", List.of("2+2"), run(6, 2.7, all, still, taps(9, pat22), 3));
        eq("1+2", List.of("1+2"), run(6, 2.7, all, still, taps(9, 2, 2.7, 2.95), 3));
        eq("3+2", List.of("3+2"), run(6, 2.7, all, still, taps(9, 2, 2.25, 2.5, 3.2, 3.45), 3));
        eq("2x with all patterns on", List.of("2"), run(6, 2.7, all, still, taps(9, pat2), 4));
        eq("two separate 2x", List.of("2", "2"), run(9, 2.7, all, still, taps(9, 2, 2.25, 5, 5.25), 4));
        eq("2x while walking", List.of("2"), run(6, 2.7, few, walk, taps(14, 2.33, 2.6), 5));
        eq("walking alone", List.of(), run(120, 2.7, few, walk, taps(0), 6));
        eq("walking alone, most sensitive", List.of(), run(120, TapDetector.MIN, few, walk, taps(0), 6).stream().filter(few::contains).toList());
        eq("shaking alone", List.of(), run(60, 2.7, few, shake, taps(0), 7).stream().filter(few::contains).toList());
        eq("lying still, most sensitive", List.of(), run(120, TapDetector.MIN, few, still, taps(0), 8));
        eq("weak knock, low sensitivity", List.of(), run(6, 8.7, few, still, taps(4, pat2), 9));
        eq("hard knock, lowest sensitivity", List.of(), run(6, TapDetector.MAX, few, still, taps(25, pat2), 9));
        eq("very hard knock, very low sensitivity", List.of("2"), run(6, 30, few, still, taps(70, pat2), 9));
        eq("faint knock, most sensitive", List.of("2"), run(6, TapDetector.MIN, few, still, taps(1.2, pat2), 9));
        eq("weak knock, high sensitivity", List.of("2"), run(6, 0.94, few, still, taps(4, pat2), 9));
    }
}
