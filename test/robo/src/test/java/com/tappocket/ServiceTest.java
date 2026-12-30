package com.tappocket;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.media.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.time.LocalDateTime;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "de-w360dp-h780dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.LEGACY)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class ServiceTest {
    Application app = RuntimeEnvironment.getApplication();
    static void idle() { ShadowLooper.idleMainLooper(); }

    boolean listening() throws Exception {
        idle();
        java.lang.reflect.Field f = Engine.class.getDeclaredField("service"); f.setAccessible(true);
        return f.get(Engine.get(app)) != null;
    }
    @Test public void serviceListensOnlyWhenWanted() throws Exception {
        Prefs p = new Prefs(app);
        ShadowPowerManager pw = shadowOf(app.getSystemService(PowerManager.class));
        MainActivity.visible = false;
        p.set("on", true); p.set("when", Prefs.ALWAYS);
        pw.turnScreenOn(true);
        ServiceController<KnockService> s = Robolectric.buildService(KnockService.class, new Intent()).create().startCommand(0, 1);
        assertFalse("screen on", listening());
        pw.turnScreenOn(false); app.sendBroadcast(new Intent(Intent.ACTION_SCREEN_OFF));
        assertTrue("screen off", listening());
        assertTrue(ShadowPowerManager.getLatestWakeLock().isHeld());
        java.lang.reflect.Field f = Engine.class.getDeclaredField("service"); f.setAccessible(true);
        Engine.Listener l = (Engine.Listener) f.get(Engine.get(app));
        l.pattern("2", 40); l.pattern("4", 40); // 4 is not assigned, so only one entry
        assertEquals(1, new History(app).entries().size());
        p.set("when", Prefs.HEADPHONES); s.startCommand(0, 2);
        assertFalse("no headphones", listening());
        assertFalse(ShadowPowerManager.getLatestWakeLock().isHeld());
        p.set("when", Prefs.MUSIC); s.startCommand(0, 3);
        assertFalse("no music", listening());
        AudioAttributes media = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build();
        ShadowAudioManager am = shadowOf(app.getSystemService(AudioManager.class));
        am.setActivePlaybackConfigurationsFor(java.util.List.of(media), true);
        assertTrue("music", listening());
        am.setActivePlaybackConfigurationsFor(java.util.List.of(), true);
        assertTrue("just stopped", listening());
        ShadowLooper.idleMainLooper(6, java.util.concurrent.TimeUnit.MINUTES);
        assertFalse("stopped for long", listening());
        s.withIntent(new Intent().setAction(KnockService.STOP)).startCommand(0, 4);
        assertFalse(p.on());
        s.destroy();
    }
    @Test public void musicPausesWhileSpeaking() {
        Actions a = new Actions(app);
        ShadowTextToSpeech t = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance());
        t.getOnInitListener().onInit(android.speech.tts.TextToSpeech.SUCCESS); idle();
        ShadowAudioManager am = shadowOf(app.getSystemService(AudioManager.class));
        a.run("next");
        assertNull("no pause for silent actions", am.getLastAudioFocusRequest());
        a.run("time");
        AudioFocusRequest first = am.getLastAudioFocusRequest().audioFocusRequest;
        assertEquals(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT, first.getFocusGain());
        idle();
        assertTrue(t.getLastSpokenText(), t.getLastSpokenText().startsWith("Es ist"));
        assertSame("released after speaking", first, am.getLastAbandonedAudioFocusRequest());
        new Prefs(app).set("pauseMusic", false);
        a.run("battery");
        assertEquals(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
                am.getLastAudioFocusRequest().audioFocusRequest.getFocusGain());
        a.close();
    }
    @Test public void pausesWithKeysIfFocusIsRefused() {
        Actions a = new Actions(app);
        ShadowTextToSpeech t = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance());
        t.getOnInitListener().onInit(android.speech.tts.TextToSpeech.SUCCESS); idle();
        ShadowAudioManager am = shadowOf(app.getSystemService(AudioManager.class));
        am.setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_FAILED);
        am.setIsMusicActive(true);
        a.run("time"); idle();
        java.util.List<Integer> keys = new java.util.ArrayList<>();
        for (KeyEvent e : am.getDispatchedMediaKeyEvents()) if (e.getAction() == KeyEvent.ACTION_DOWN) keys.add(e.getKeyCode());
        assertEquals(java.util.List.of(KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY), keys);
        a.close();
    }
    @Test public void actions() {
        Actions a = new Actions(app); idle();
        ShadowAudioManager am = shadowOf(app.getSystemService(AudioManager.class));
        a.run("next");
        assertEquals(KeyEvent.KEYCODE_MEDIA_NEXT, am.getDispatchedMediaKeyEvents().get(0).getKeyCode());
        assertEquals(2, am.getDispatchedMediaKeyEvents().size());
        for (String x : Prefs.ACTIONS) a.run(x);
        assertEquals("Es ist 14 Uhr 5", Actions.time(app, LocalDateTime.of(2026, 1, 1, 14, 5), true));
        assertEquals("Es ist ein Uhr", Actions.time(app, LocalDateTime.of(2026, 1, 1, 1, 0), true));
        new Prefs(app).set("language", "en");
        assertEquals("It's 2:05 PM", Actions.time(Lang.wrap(app), LocalDateTime.of(2026, 1, 1, 14, 5), false));
        assertEquals("It's 14:05", Actions.time(Lang.wrap(app), LocalDateTime.of(2026, 1, 1, 14, 5), true));
        for (String x : Prefs.ACTIONS) a.run(x);
        a.close();
    }
}
