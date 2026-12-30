package com.tappocket;

/** Finds single knocks in accelerometer data. Plain Java, so it can be tested without a phone. */
final class TapDetector {
    /** Strength range of the slider, in m/s² after filtering. Wide, because phones differ a lot. */
    static final double MIN = 0.4, MAX = 50, DEFAULT = 2.7;
    private static final double RC = 1 / (2 * Math.PI * 25); // 25 Hz high-pass: removes gravity and steps
    private static final double PEAK_S = 0.030, END_S = 0.090;

    private volatile double base = DEFAULT;
    private final double[] in = new double[3], s1 = new double[3], s2 = new double[3];
    private long last, start, t0;
    private boolean inTap;
    private double noise, noiseBefore, peakZ, peakXY, tail;

    /** Loudest value since the last call to takeLevel(); drives the meter. */
    private double level;
    long tapTime;

    /** Strength for a slider position 0..1 (logarithmic), and back. */
    static double strength(double position) { return MIN * Math.pow(MAX / MIN, position); }
    static double position(double v) {
        return Math.max(0, Math.min(1, Math.log(Math.max(v, 1e-6) / MIN) / Math.log(MAX / MIN)));
    }

    /** Weakest knock that counts, in m/s². */
    void setLimit(double v) { base = v; }
    void reset() { last = 0; }
    double takeLevel() { double l = level; level = 0; return l; }

    /** Returns the strength of a knock once it is confirmed (about 90 ms after it), else 0. */
    double process(long t, double x, double y, double z) {
        double[] v = {x, y, z};
        double dt = (t - last) / 1e9;
        if (last == 0 || dt > 0.2 || dt <= 0) { // first sample or a gap: start over
            last = start = t; inTap = false; noise = 0.05; level = 0;
            for (int i = 0; i < 3; i++) { in[i] = v[i]; s1[i] = s2[i] = 0; }
            return 0;
        }
        last = t;
        double a = RC / (RC + dt);
        for (int i = 0; i < 3; i++) {
            double n1 = a * (s1[i] + v[i] - in[i]);
            s2[i] = a * (s2[i] + n1 - s1[i]);
            s1[i] = n1; in[i] = v[i];
        }
        if (t - start < 300_000_000L) return 0;
        double az = Math.abs(s2[2]), xy = Math.hypot(s2[0], s2[1]), all = Math.hypot(az, xy);
        level = Math.max(level, az);

        double limit = Math.max(base, 5 * noise);
        if (!inTap && az > limit) {
            inTap = true; t0 = t; peakZ = peakXY = tail = 0; noiseBefore = noise;
        }
        // Restless movement raises the limit; one short knock barely does.
        noise += (Math.min(all, 4 * noise + 0.1) - noise) * Math.min(1, dt / 0.4);
        if (!inTap) return 0;

        double age = (t - t0) / 1e9;
        if (age <= PEAK_S) { peakZ = Math.max(peakZ, az); peakXY = Math.max(peakXY, xy); return 0; }
        if (age < END_S) { if (age > 0.05) tail = Math.max(tail, all); return 0; }
        inTap = false;
        // A knock on the back pushes mainly front-to-back and is over quickly.
        if (peakZ < 0.6 * peakXY || tail > 0.6 * peakZ) return 0;
        noise = noiseBefore;
        tapTime = t0;
        return peakZ;
    }
}
