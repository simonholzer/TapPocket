package com.tappocket;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioAttributes;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import java.util.List;

/** Keeps listening in the background, but only when the settings call for it. */
public class KnockService extends Service {
    private static final long LINGER = 5 * 60_000; // keep listening after music stops, so it can be resumed
    static final String STOP = "stop", BACKGROUND = "background";

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable refresh = this::refresh;
    private Prefs prefs;
    private Actions actions;
    private AudioManager audio;
    private PowerManager power;
    private PowerManager.WakeLock lock;
    private boolean music, listening, limited;
    private long musicEnd = -LINGER;

    static void sync(Context c) {
        Intent i = new Intent(c, KnockService.class);
        if (new Prefs(c).on()) c.startForegroundService(i); else c.stopService(i);
    }

    static void startInBackground(Context c) {
        c.startForegroundService(new Intent(c, KnockService.class).setAction(BACKGROUND));
    }

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { refresh(); }
    };
    private final AudioManager.AudioPlaybackCallback playback = new AudioManager.AudioPlaybackCallback() {
        @Override public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> l) { music(l); refresh(); }
    };
    private final AudioDeviceCallback devices = new AudioDeviceCallback() {
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] d) { refresh(); }
        @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] d) { refresh(); }
    };

    @Override public void onCreate() {
        prefs = new Prefs(this);
        audio = getSystemService(AudioManager.class);
        power = getSystemService(PowerManager.class);
        lock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "tappocket:listen");
        lock.setReferenceCounted(false);
        actions = new Actions(this);
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(screen, f);
        music(audio.getActivePlaybackConfigurations());
        audio.registerAudioPlaybackCallback(playback, main);
        audio.registerAudioDeviceCallback(devices, main);
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        // From Android 17 on, volume and audio focus only work once the app has been opened after a restart.
        limited = android.os.Build.VERSION.SDK_INT >= 37 && (i == null || BACKGROUND.equals(i.getAction()));
        startForeground(1, notification());
        if (i != null && STOP.equals(i.getAction())) prefs.set("on", false);
        if (!prefs.on()) { stopSelf(); return START_NOT_STICKY; }
        refresh();
        return START_STICKY;
    }

    private void music(List<AudioPlaybackConfiguration> l) {
        boolean now = false;
        for (AudioPlaybackConfiguration a : l) {
            int u = a.getAudioAttributes().getUsage();
            if (u == AudioAttributes.USAGE_MEDIA || u == AudioAttributes.USAGE_UNKNOWN) now = true;
        }
        if (music && !now) musicEnd = SystemClock.elapsedRealtime();
        music = now;
    }

    private void refresh() {
        main.removeCallbacks(refresh);
        boolean want = true;
        if (prefs.when() == Prefs.MUSIC && !music) {
            long left = musicEnd + LINGER - SystemClock.elapsedRealtime();
            want = left > 0;
            if (want) main.postDelayed(refresh, left + 100);
        } else if (prefs.when() == Prefs.HEADPHONES) want = Actions.headphones(audio);
        if (prefs.screenOffOnly() && power.isInteractive()) want = false;
        listening = want;
        // The motion sensor stops when the processor sleeps, so keep it awake while listening.
        if (want) lock.acquire(); else if (lock.isHeld()) lock.release();
        attach();
    }

    /** While the app is open it is always in test mode, so patterns work there regardless of the conditions. */
    private void attach() {
        Engine.get(this).setService(listening || MainActivity.visible ? this::knocked : null);
    }
    private void knocked(String pattern, double strength) {
        String action = prefs.action(pattern);
        if (actions.run(action)) new History(this).add(System.currentTimeMillis(), pattern, action, strength);
    }

    private Notification notification() {
        Context t = Lang.wrap(this);
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("run", t.getString(R.string.channel), NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, KnockService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "run").setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(t.getString(R.string.running))
                .setContentText(limited ? t.getString(R.string.after_boot) : null).setContentIntent(open).setOngoing(true)
                .addAction(new Notification.Action.Builder(null, t.getString(R.string.turn_off), stop).build()).build();
    }

    @Override public void onDestroy() {
        main.removeCallbacks(refresh);
        Engine.get(this).setService(null);
        unregisterReceiver(screen);
        audio.unregisterAudioPlaybackCallback(playback);
        audio.unregisterAudioDeviceCallback(devices);
        actions.close();
        if (lock.isHeld()) lock.release();
    }
    @Override public IBinder onBind(Intent i) { return null; }
}
