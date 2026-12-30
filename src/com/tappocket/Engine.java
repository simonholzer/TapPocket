package com.tappocket;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;

/** Reads the sensor while the service or the open app needs it. Use from the main thread. */
final class Engine implements SensorEventListener {
    interface Listener {
        default void level(double v) {}
        default void knock(double strength, String soFar) {}
        /** strength: the weakest knock of the pattern, in m/s². */
        void pattern(String p, double strength);
    }
    private static Engine instance;
    static Engine get(Context c) {
        if (instance == null) instance = new Engine(c.getApplicationContext());
        return instance;
    }

    private final SensorManager sensors;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Handler worker;
    private final TapDetector detector = new TapDetector();
    private final PatternMatcher matcher = new PatternMatcher();
    private final Prefs prefs;
    private volatile Listener ui, service;
    private volatile long ignoreUntil;
    private boolean running, skipping;
    private long lastLevel;
    private double weakest;

    private Engine(Context c) {
        sensors = c.getSystemService(SensorManager.class);
        prefs = new Prefs(c);
        HandlerThread t = new HandlerThread("knock", android.os.Process.THREAD_PRIORITY_URGENT_DISPLAY);
        t.start();
        worker = new Handler(t.getLooper());
        reload();
    }

    void reload() {
        detector.setLimit(prefs.limit());
        matcher.setGap(prefs.gap());
        matcher.setActive(prefs.active());
    }
    void setUi(Listener l) { ui = l; update(); }
    void setService(Listener l) { service = l; update(); }

    /** Skip own vibration and touches on this app's screen. */
    void ignore(long ms) { ignoreUntil = Math.max(ignoreUntil, SystemClock.elapsedRealtime() + ms); }

    private void update() {
        boolean want = ui != null || service != null;
        if (want == running) return;
        Sensor s = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (want && s != null) {
            worker.post(() -> { detector.reset(); matcher.reset(); });
            running = sensors.registerListener(this, s, 2500, 0, worker);
        } else {
            sensors.unregisterListener(this);
            running = false;
        }
    }

    @Override public void onSensorChanged(SensorEvent e) {
        if (SystemClock.elapsedRealtime() < ignoreUntil) {
            if (!skipping) { skipping = true; detector.reset(); matcher.reset(); }
            return;
        }
        skipping = false;
        double strength = detector.process(e.timestamp, e.values[0], e.values[1], e.values[2]);
        if (strength > 0) {
            String soFar = matcher.tap(detector.tapTime / 1_000_000);
            weakest = soFar.equals("1") ? strength : Math.min(weakest, strength);
            main.post(() -> { if (ui != null) ui.knock(strength, soFar); });
        }
        String p = matcher.tick(e.timestamp / 1_000_000);
        if (p != null) {
            double s = weakest;
            main.post(() -> {
                if (ui != null) ui.pattern(p, s);
                if (service != null) service.pattern(p, s);
            });
        }
        if (ui != null && e.timestamp - lastLevel > 40_000_000L) {
            lastLevel = e.timestamp;
            double l = detector.takeLevel();
            main.post(() -> { if (ui != null) ui.level(l); });
        }
    }
    @Override public void onAccuracyChanged(Sensor s, int a) {}
}
