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
public class UiTest {
    Application app = RuntimeEnvironment.getApplication();
    static void idle() { ShadowLooper.idleMainLooper(); }

    void shot(Activity a, String name) throws Exception {
        View v = ((ViewGroup) ((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0)).getChildAt(0);
        View page = ((ViewGroup) v).getChildAt(0);
        int w = 945;
        page.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, 0));
        page.layout(0, 0, w, page.getMeasuredHeight());
        assertTrue(name, page.getMeasuredHeight() > w);
        fits(page);
    }
    /** Nothing may stick out of its parent sideways. */
    static void fits(View v) {
        if (!(v instanceof ViewGroup)) return;
        for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            View k = ((ViewGroup) v).getChildAt(i);
            assertTrue(k.toString(), k.getLeft() >= 0 && k.getRight() <= v.getWidth());
            fits(k);
        }
    }

    void ui(String name) throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        idle();
        a.level(5); a.knock(5, "2"); a.pattern("2", 40);
        shot(a, name);
    }
    @Test public void screenLight() throws Exception { ui("light"); }
    @Test @Config(qualifiers = "+night") public void screenDark() throws Exception { ui("dark"); }

    @Test public void choosingAnAction() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        View row = find(a.getWindow().getDecorView(), "2× · Pause · 2×");
        ((View) row.getParent().getParent()).performClick();
        AlertDialog d = ShadowAlertDialog.getLatestAlertDialog();
        shadowOf(d).clickOnItem(6); idle();
        assertEquals("battery", new Prefs(app).action("2+2"));
        assertNotNull(find(a.getWindow().getDecorView(), "Akkustand vorlesen"));
    }
    @Test public void historyShowsNewestAndClears() {
        History h = new History(app);
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        View root = a.getWindow().getDecorView();
        assertNotNull(find(root, "Noch nichts ausgelöst."));
        for (int i = 0; i < 120; i++) h.add(1_000_000L * i, "2+2", "next", TapDetector.strength(i % 100 / 100.0));
        idle();
        assertNull(find(root, "Noch nichts ausgelöst."));
        assertEquals(100, h.entries().size());
        assertTrue(h.entries().get(0), h.entries().get(0).endsWith("2× · Pause · 2×  →  Nächstes Lied  (Stärke 19)"));
        find(root, "Alle anzeigen").performClick();
        assertEquals(100, shadowOf(ShadowAlertDialog.getLatestAlertDialog()).getItems().length);
        find(root, "Leeren").performClick();
        ShadowAlertDialog.getLatestAlertDialog().getButton(DialogInterface.BUTTON_POSITIVE).performClick(); idle();
        assertNotNull(find(root, "Noch nichts ausgelöst."));
    }
    @Test @Config(qualifiers = "en-rUS") public void followsThePhoneLanguage() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertNotNull(find(a.getWindow().getDecorView(), "Next song"));
        shot(a, "en");
    }
    @Test @Config(qualifiers = "fr") public void otherLanguagesGetEnglish() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertNotNull(find(a.getWindow().getDecorView(), "Next song"));
    }
    @Test public void languageCanBeChosen() {
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        View root = c.get().getWindow().getDecorView();
        assertNotNull(find(root, "Nächstes Lied"));
        find(root, "Systemsprache").performClick();
        shadowOf(ShadowAlertDialog.getLatestAlertDialog()).clickOnItem(1); idle();
        assertEquals("en", new Prefs(app).language());
        View now = Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView();
        assertNotNull(find(now, "Next song"));
        assertNull(find(now, "Nächstes Lied"));
    }
    @Test public void sliderSetsTheLimitAndOldValuesAreKept() {
        app.getSharedPreferences("settings", 0).edit().putInt("sensitivity", 1).commit();
        app.getSharedPreferences("history", 0).edit().putString("log", "1000;2;next;50").commit();
        assertEquals(24.1, new Prefs(app).limit(), 0.1);
        assertTrue(new History(app).entries().get(0).contains("(Stärke 47)"));
        assertTrue(new History(app).entries().get(0).contains("(Stärke 47)"));
        app.getSharedPreferences("history", 0).edit().clear().putString("log2", "1000;2;next;56").commit();
        assertTrue(new History(app).entries().get(0).contains("(Stärke 47)"));
        new Prefs(app).set("limit", 0.15f);
        assertEquals("below the new range", TapDetector.MIN, new Prefs(app).limit(), 0.001);
        new Prefs(app).set("limit", 24.1f);
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertNotNull(find(a.getWindow().getDecorView(), "Empfindlichkeit: reagiert ab Stärke 85"));
        SeekBar s = (SeekBar) ((ViewGroup) find(a.getWindow().getDecorView(), "Empfindlichkeit: reagiert ab Stärke 85").getParent()).getChildAt(4);
        shadowOf(s).getOnSeekBarChangeListener().onProgressChanged(s, 100, true);
        assertEquals(TapDetector.MAX, new Prefs(app).limit(), 0.01);
    }
    @Test public void switchStartsService() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        ((Switch) find(a.getWindow().getDecorView(), "TapPocket")).setChecked(true); idle();
        assertTrue(new Prefs(app).on());
        assertEquals(KnockService.class.getName(), shadowOf(app).getNextStartedService().getComponent().getClassName());
    }
    static View find(View v, String t) {
        if (v instanceof TextView && ((TextView) v).getText().toString().equals(t)) return v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            View r = find(((ViewGroup) v).getChildAt(i), t); if (r != null) return r;
        }
        return null;
    }

}
