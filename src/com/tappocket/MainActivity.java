package com.tappocket;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

public class MainActivity extends Activity implements Engine.Listener {
    static boolean visible;

    private Prefs prefs;
    private LinearLayout page;
    private MeterView meter;
    private TextView big, small;
    private Switch power;
    private View battery;
    private History history;
    private TextView recent;
    private View historyButtons;
    private final SharedPreferences.OnSharedPreferenceChangeListener logged = (p, k) -> showHistory();
    // Also reacts to "Turn off" in the notification.
    private final SharedPreferences.OnSharedPreferenceChangeListener changed = (p, k) -> {
        if ("on".equals(k)) power.setChecked(prefs.on());
    };

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        Configuration f = Lang.override(base);
        if (f != null) applyOverrideConfiguration(f);
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
        history = new History(this);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(12), dp(16), dp(32));
        ScrollView scroll = new ScrollView(this);
        // On tablets and in landscape, keep lines readable.
        boolean wide = getResources().getConfiguration().screenWidthDp > 640;
        scroll.addView(page, new FrameLayout.LayoutParams(wide ? dp(640) : -1, -2, Gravity.CENTER_HORIZONTAL));
        scroll.setClipToPadding(false);
        FrameLayout root = new FrameLayout(this);
        root.addView(scroll);
        View shade = new View(this); // keeps the status bar readable while content scrolls below it
        shade.setBackgroundColor(getColor(R.color.bg));
        shade.setAlpha(0.9f);
        root.addView(shade, new FrameLayout.LayoutParams(-1, 0, Gravity.TOP));
        setContentView(root);
        getWindow().setDecorFitsSystemWindows(false); // already the default from Android 15 on
        root.setOnApplyWindowInsetsListener((v, in) -> {
            Insets s = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            scroll.setPadding(s.left, s.top, s.right, s.bottom);
            shade.getLayoutParams().height = s.top;
            shade.requestLayout();
            return WindowInsets.CONSUMED;
        });

        power = newSwitch();
        power.setText(R.string.app_name);
        power.setTextSize(28);
        power.setTypeface(Typeface.DEFAULT_BOLD);
        power.setTextColor(getColor(R.color.text));
        power.setPadding(dp(4), dp(12), dp(4), dp(12));
        power.setChecked(prefs.on());
        power.setOnCheckedChangeListener((v, on) -> {
            if (on == prefs.on()) return;
            prefs.set("on", on);
            if (on && Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
            apply();
            showBattery();
        });
        page.addView(power);

        LinearLayout test = card(R.string.try_it);
        big = text(getString(R.string.tap_back), 22, R.color.text);
        small = text(getString(R.string.bar_hint), 14, R.color.dim);
        test.addView(big);
        test.addView(small);
        TextView limit = text("", 16, R.color.text);
        limit.setPadding(0, dp(16), 0, dp(4));
        test.addView(limit);
        meter = new MeterView(this);
        meter.setContentDescription(getString(R.string.sensitivity));
        meter.setProgress((int) Math.round(TapDetector.position(prefs.limit()) * 100));
        limit.setText(getString(R.string.from_strength, meter.getProgress()));
        meter.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int p, boolean user) {
                limit.setText(getString(R.string.from_strength, p));
                if (!user) return;
                prefs.set("limit", (float) TapDetector.strength(p / 100.0));
                Engine.get(MainActivity.this).reload();
            }
            @Override public void onStartTrackingTouch(SeekBar b) { meter.clear(); }
            @Override public void onStopTrackingTouch(SeekBar b) {}
        });
        test.addView(meter);
        LinearLayout ends = new LinearLayout(this);
        TextView right = text(getString(R.string.less_sensitive), 13, R.color.dim);
        right.setGravity(Gravity.END);
        ends.addView(text(getString(R.string.very_sensitive), 13, R.color.dim), new LinearLayout.LayoutParams(0, -2, 1));
        ends.addView(right, new LinearLayout.LayoutParams(0, -2, 1));
        test.addView(ends);
        slider(test, getString(R.string.gap), 200, 700, 25, prefs.gap(), v -> getString(R.string.gap_value, v), v -> {
            prefs.set("gap", v); Engine.get(this).reload();
        });

        LinearLayout list = card(R.string.what);
        for (String p : Prefs.PATTERNS) row(list, p);
        TextView hint = text(getString(R.string.pattern_hint), 13, R.color.dim);
        hint.setPadding(0, dp(8), 0, 0);
        list.addView(hint);

        LinearLayout log = card(R.string.recent);
        recent = text("", 15, R.color.text);
        recent.setLineSpacing(dp(3), 1);
        log.addView(recent);
        LinearLayout buttons = new LinearLayout(this);
        historyButtons = buttons;
        buttons.setPadding(0, dp(8), 0, 0);
        Button all = button(R.string.show_all), clear = button(R.string.clear);
        all.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle(R.string.history)
                .setItems(history.entries().toArray(new String[0]), null).setPositiveButton(R.string.close, null).show());
        clear.setOnClickListener(v -> new AlertDialog.Builder(this).setMessage(R.string.clear_ask)
                .setPositiveButton(R.string.delete, (d, i) -> { history.clear(); showHistory(); })
                .setNegativeButton(R.string.cancel, null).show());
        buttons.addView(all, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams second = new LinearLayout.LayoutParams(0, -2, 1);
        second.setMarginStart(dp(8));
        buttons.addView(clear, second);
        log.addView(buttons);

        LinearLayout when = card(R.string.when);
        String[] options = getResources().getStringArray(R.array.when_options);
        TextView choice = text(options[prefs.when()], 16, R.color.accent);
        choice.setPadding(0, dp(12), 0, dp(12));
        choice.setMinHeight(dp(48));
        touchable(choice);
        choice.setOnClickListener(v -> choose(getString(R.string.when), options, prefs.when(), i -> {
            prefs.set("when", i); choice.setText(options[i]); apply();
        }));
        when.addView(choice);
        toggle(when, R.string.screen_off, R.string.screen_off_note, "screenOff", prefs.screenOffOnly());
        toggle(when, R.string.vibrate, 0, "vibrate", prefs.vibrate());
        toggle(when, R.string.pause_music, R.string.pause_music_note, "pauseMusic", prefs.pauseMusic());
        toggle(when, R.string.private_speech, R.string.private_speech_note, "privateSpeech", prefs.headphonesOnly());

        LinearLayout language = card(R.string.language);
        String[] names = {getString(R.string.language_system), "English", "Deutsch"};
        int current = Math.max(0, Arrays.asList(Lang.TAGS).indexOf(prefs.language()));
        TextView lang = text(names[current], 16, R.color.accent);
        lang.setPadding(0, dp(12), 0, dp(12));
        lang.setMinHeight(dp(48));
        touchable(lang);
        lang.setOnClickListener(v -> choose(getString(R.string.language), names, current, i -> {
            prefs.set("language", Lang.TAGS[i]);
            recreate(); // resuming also updates the notification
        }));
        language.addView(lang);

        LinearLayout akku = card(R.string.battery_title);
        battery = akku;
        akku.addView(text(getString(R.string.battery_note), 14, R.color.dim));
        Button ok = button(R.string.allow);
        ok.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:" + getPackageName()))));
        LinearLayout.LayoutParams okLp = new LinearLayout.LayoutParams(-1, -2);
        okLp.topMargin = dp(12);
        akku.addView(ok, okLp);
    }

    private void apply() { Engine.get(this).reload(); KnockService.sync(this); }

    private void showHistory() {
        List<String> l = history.entries();
        recent.setText(l.isEmpty() ? getString(R.string.nothing_yet) : String.join("\n\n", l.subList(0, Math.min(5, l.size()))));
        historyButtons.setVisibility(l.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void showBattery() {
        boolean fine = getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName());
        battery.setVisibility(prefs.on() && !fine ? View.VISIBLE : View.GONE);
    }

    @Override protected void onResume() {
        super.onResume();
        visible = true;
        prefs.p.registerOnSharedPreferenceChangeListener(changed);
        power.setChecked(prefs.on());
        history.p.registerOnSharedPreferenceChangeListener(logged);
        showHistory();
        Engine.get(this).setUi(this);
        if (prefs.on()) apply();
        showBattery();
    }
    @Override protected void onPause() {
        visible = false;
        prefs.p.unregisterOnSharedPreferenceChangeListener(changed);
        history.p.unregisterOnSharedPreferenceChangeListener(logged);
        Engine.get(this).setUi(null);
        if (prefs.on()) KnockService.sync(this);
        super.onPause();
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        Engine.get(this).ignore(400); // touching the screen is not knocking
        return super.dispatchTouchEvent(e);
    }

    @Override public void level(double v) { meter.level(v); }
    @Override public void knock(double strength, String soFar) {
        big.setText(Prefs.dots(soFar));
        small.setText(getString(R.string.strength, Math.round(TapDetector.position(strength) * 100)));
    }
    @Override public void pattern(String p, double strength) {
        boolean known = Arrays.asList(Prefs.PATTERNS).contains(p);
        big.setText(Prefs.dots(p));
        small.setText(Prefs.label(p) + "  →  " + (known ? Prefs.name(this, prefs.action(p)) : getString(R.string.no_pattern))
                + (known && !prefs.on() && !prefs.action(p).equals("none") ? " " + getString(R.string.still_off) : ""));
    }

    private void row(LinearLayout parent, String p) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(dp(60));
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.addView(text(Prefs.label(p), 16, R.color.text));
        TextView act = text("", 14, R.color.accent);
        t.addView(act);
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        TextView dots = text(Prefs.dots(p), 14, R.color.dim);
        dots.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        r.addView(dots);
        touchable(r);
        Runnable show = () -> {
            act.setText(Prefs.name(this, prefs.action(p)));
            act.setTextColor(getColor(prefs.action(p).equals("none") ? R.color.dim : R.color.accent));
        };
        show.run();
        r.setOnClickListener(v -> choose(Prefs.label(p), getResources().getStringArray(R.array.actions),
                Arrays.asList(Prefs.ACTIONS).indexOf(prefs.action(p)), i -> {
            prefs.set("do_" + p, Prefs.ACTIONS[i]); show.run(); Engine.get(this).reload();
        }));
        parent.addView(r);
    }

    private void choose(String title, String[] names, int now, IntConsumer done) {
        new AlertDialog.Builder(this).setTitle(title).setSingleChoiceItems(names, now, (d, i) -> { done.accept(i); d.dismiss(); })
                .setNegativeButton(R.string.cancel, null).show();
    }

    private void slider(LinearLayout parent, String name, int min, int max, int step, int now, IntFunction<String> show, IntConsumer set) {
        TextView t = text(name + ": " + show.apply(now), 16, R.color.text);
        t.setPadding(0, dp(16), 0, dp(4));
        SeekBar s = new SeekBar(this);
        s.setContentDescription(name);
        s.setMax((max - min) / step);
        s.setProgress((now - min) / step);
        s.setProgressDrawable(getDrawable(R.drawable.slider_track));
        s.setThumb(getDrawable(R.drawable.slider_thumb));
        s.setProgressTintList(null);
        s.setProgressBackgroundTintList(null);
        s.setThumbTintList(null);
        s.setSplitTrack(false);
        s.setMinHeight(dp(16));
        s.setMaxHeight(dp(16));
        s.setPadding(dp(8), dp(2), dp(8), dp(2));
        s.setMinimumHeight(dp(48));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int p, boolean user) {
                int v = min + p * step;
                t.setText(name + ": " + show.apply(v));
                if (user) set.accept(v);
            }
            @Override public void onStartTrackingTouch(SeekBar b) {}
            @Override public void onStopTrackingTouch(SeekBar b) {}
        });
        parent.addView(t);
        parent.addView(s);
    }

    private void toggle(LinearLayout parent, int name, int note, String key, boolean now) {
        Switch s = newSwitch();
        s.setText(name);
        s.setTextSize(16);
        s.setTextColor(getColor(R.color.text));
        s.setMinHeight(dp(48));
        s.setChecked(now);
        s.setOnCheckedChangeListener((v, on) -> { prefs.set(key, on); if (prefs.on()) apply(); });
        parent.addView(s, new LinearLayout.LayoutParams(-1, -2));
        if (note != 0) parent.addView(text(getString(note), 13, R.color.dim));
    }

    private Switch newSwitch() {
        Switch s = new Switch(this);
        SwitchLook.apply(s);
        s.setSwitchPadding(dp(16));
        return s;
    }
    private Button button(int name) {
        Button b = new Button(this);
        b.setText(name);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTextColor(getColor(R.color.on_tonal));
        b.setBackground(getDrawable(R.drawable.button));
        b.setStateListAnimator(null);
        b.setMinHeight(dp(48));
        b.setMinimumHeight(dp(48));
        return b;
    }
    private void touchable(View v) {
        TypedValue t = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, t, true);
        v.setBackgroundResource(t.resourceId);
    }

    private LinearLayout card(int title) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(18), dp(16), dp(18), dp(16));
        GradientDrawable g = new GradientDrawable();
        g.setColor(getColor(R.color.card));
        g.setCornerRadius(dp(24));
        l.setBackground(g);
        TextView t = text(getString(title), 14, R.color.dim);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setAccessibilityHeading(true);
        t.setPadding(0, 0, 0, dp(8));
        l.addView(t);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(12);
        page.addView(l, lp);
        return l;
    }

    private TextView text(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(getColor(color));
        return t;
    }
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
