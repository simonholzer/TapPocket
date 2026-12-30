package com.tappocket;

import android.graphics.*;
import android.view.*;
import android.widget.ScrollView;
import java.io.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowLooper;

/** Draws the images for the README. Not run with the tests: needs an x86-64 or Mac Java. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "en-rUS-w360dp-h780dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class Screenshots {
    @Test public void light() throws Exception { Assume.assumeTrue("light".equals(System.getProperty("shot"))); draw(""); }
    @Test @Config(qualifiers = "+night") public void dark() throws Exception { Assume.assumeTrue("dark".equals(System.getProperty("shot"))); draw("-dark"); }
    void draw(String suffix) throws Exception {
        Prefs p = new Prefs(RuntimeEnvironment.getApplication());
        p.set("on", true); p.set("do_2+2", "play"); p.set("do_4", "battery");
        History h = new History(RuntimeEnvironment.getApplication());
        long t = 1798650000000L;
        h.add(t, "2", "next", TapDetector.strength(0.61)); h.add(t + 754_000, "3", "time", TapDetector.strength(0.58)); h.add(t + 1_322_000, "2", "next", TapDetector.strength(0.66));
        h.add(t + 2_005_000, "2+2", "play", TapDetector.strength(0.63));
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        for (int i = 0; i < 3; i++) { a.level(9); }
        a.knock(9, "2"); a.pattern("2", 9);
        ShadowLooper.idleMainLooper();
        ScrollView s = (ScrollView) ((ViewGroup) ((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0)).getChildAt(0);
        int w = 945, ht = 2047;
        s.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ht, View.MeasureSpec.EXACTLY));
        s.layout(0, 0, w, ht);
        save(a, s, w, ht, 0, "screenshot-1" + suffix);
        View recent = UiTest.find(s, "Recently triggered");
        save(a, s, w, ht, ((View) recent.getParent()).getTop() - 40, "screenshot-2" + suffix);
        save(a, s, w, s.getChildAt(0).getHeight(), 0, "../test/robo/target/full" + suffix);
    }
    static void save(MainActivity a, ScrollView s, int w, int h, int top, String name) throws Exception {
        View page = s.getChildAt(0);
        top = Math.max(0, Math.min(top, page.getHeight() - h));
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(a.getColor(R.color.bg)); c.translate(0, -top); page.draw(c);
        try (OutputStream o = new FileOutputStream("../../docs/" + name + ".png")) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
}
