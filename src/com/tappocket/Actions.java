package com.tappocket;

import android.content.Context;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.text.format.DateFormat;
import android.util.Log;
import android.view.KeyEvent;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Carries out what a pattern is set to do. */
final class Actions {
    private final Context c;
    private final Prefs prefs;
    private final AudioManager audio;
    private final CameraManager camera;
    private final AudioAttributes voice = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
    private AudioFocusRequest focus; // held while speaking; other apps pause or get quieter
    private int spoken;
    private boolean resume;
    private TextToSpeech tts;
    private boolean ttsReady, torch;
    private String waiting;
    private final CameraManager.TorchCallback torchState = new CameraManager.TorchCallback() {
        @Override public void onTorchModeChanged(String id, boolean on) { if (id.equals(torchId())) torch = on; }
    };

    Actions(Context c) {
        this.c = c;
        prefs = new Prefs(c);
        audio = c.getSystemService(AudioManager.class);
        camera = c.getSystemService(CameraManager.class);
        camera.registerTorchCallback(torchState, new Handler(Looper.getMainLooper()));
        tts = new TextToSpeech(c, status -> new Handler(Looper.getMainLooper()).post(() -> ready(status)));
    }

    private void ready(int status) {
        if (tts == null || status != TextToSpeech.SUCCESS) { Log.w("tappocket", "speech unavailable: " + status); return; }
        tts.setAudioAttributes(voice);
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) {}
            @Override public void onDone(String id) { finished(id); }
            @Override public void onError(String id) { finished(id); }
        });
        ttsReady = true;
        if (waiting != null) { String w = waiting; waiting = null; speak(w); }
    }

    void close() {
        camera.unregisterTorchCallback(torchState);
        release();
        if (tts != null) { tts.shutdown(); tts = null; }
    }

    /** Returns false if nothing was done. */
    boolean run(String action) {
        if (action.equals("none") || audio.getMode() != AudioManager.MODE_NORMAL) return false; // not during calls
        if (prefs.vibrate()) {
            Engine.get(c).ignore(350);
            c.getSystemService(Vibrator.class).vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE),
                    new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
        }
        Context t = Lang.wrap(c);
        String time = time(t, LocalDateTime.now(), DateFormat.is24HourFormat(c));
        switch (action) {
            case "next": key(KeyEvent.KEYCODE_MEDIA_NEXT); break;
            case "prev": key(KeyEvent.KEYCODE_MEDIA_PREVIOUS); break;
            case "play": key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE); break;
            case "time": speak(time); break;
            case "date": speak(time + ", " + LocalDateTime.now().format(
                    DateTimeFormatter.ofPattern(t.getString(R.string.date_spoken), Lang.locale(t)))); break;
            case "battery":
                speak(t.getString(R.string.say_battery, c.getSystemService(BatteryManager.class)
                        .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY))); break;
            case "up": audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0); break;
            case "down": audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0); break;
            case "torch":
                try { String id = torchId(); if (id != null) camera.setTorchMode(id, !torch); }
                catch (Exception e) { Log.w("tappocket", "torch", e); }
        }
        return true;
    }

    /** Wording that speech engines read out naturally. */
    static String time(Context t, LocalDateTime now, boolean h24) {
        int h = now.getHour(), m = now.getMinute();
        if (Lang.locale(t) == Locale.GERMANY) return "Es ist " + (h == 1 ? "ein" : h) + " Uhr" + (m == 0 ? "" : " " + m);
        return "It's " + now.format(DateTimeFormatter.ofPattern(h24 ? "H:mm" : "h:mm a", Locale.US));
    }

    private void key(int code) {
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
    }

    private void speak(String text) {
        if (prefs.headphonesOnly() && !headphones(audio)) return;
        if (!ttsReady) { waiting = text; return; }
        boolean pause = prefs.pauseMusic();
        int gain = pause ? AudioManager.AUDIOFOCUS_GAIN_TRANSIENT : AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK;
        if (focus != null && focus.getFocusGain() != gain) release();
        if (focus == null) focus = new AudioFocusRequest.Builder(gain).setAudioAttributes(voice).build();
        // Android 17 may refuse this after a restart of the phone; then press pause and play instead.
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED && pause && audio.isMusicActive()) {
            key(KeyEvent.KEYCODE_MEDIA_PAUSE);
            resume = true;
        }
        String id = "say" + ++spoken;
        tts.stop();
        tts.setLanguage(Lang.locale(Lang.wrap(c)));
        if (pause) tts.playSilentUtterance(400, TextToSpeech.QUEUE_ADD, "silence"); // let the music fade out first
        if (tts.speak(text, TextToSpeech.QUEUE_ADD, null, id) != TextToSpeech.SUCCESS) release();
    }
    /** Lets the music continue, unless a newer announcement has started meanwhile. */
    private void finished(String id) {
        new Handler(Looper.getMainLooper()).post(() -> { if (id.equals("say" + spoken)) release(); });
    }
    private void release() {
        if (focus != null) audio.abandonAudioFocusRequest(focus);
        focus = null;
        if (resume) key(KeyEvent.KEYCODE_MEDIA_PLAY);
        resume = false;
    }

    static boolean headphones(AudioManager a) {
        for (AudioDeviceInfo d : a.getDevices(AudioManager.GET_DEVICES_OUTPUTS))
            switch (d.getType()) {
                case AudioDeviceInfo.TYPE_WIRED_HEADPHONES: case AudioDeviceInfo.TYPE_WIRED_HEADSET:
                case AudioDeviceInfo.TYPE_USB_HEADSET: case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
                case AudioDeviceInfo.TYPE_BLE_HEADSET: case AudioDeviceInfo.TYPE_HEARING_AID: return true;
            }
        return false;
    }

    private String torchId() {
        try {
            for (String id : camera.getCameraIdList())
                if (Boolean.TRUE.equals(camera.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE))) return id;
        } catch (Exception e) { Log.w("tappocket", "torch", e); }
        return null;
    }
}
