package com.tappocket;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.widget.SeekBar;

/** Slider whose track shows the current knock strength; its handle is where a knock starts to count. */
final class MeterView extends SeekBar {
    private double value;

    MeterView(Context c) {
        super(c);
        int d = Math.round(getResources().getDisplayMetrics().density);
        setMax(100);
        setProgressDrawable(new Track());
        setThumb(c.getDrawable(R.drawable.slider_thumb));
        setProgressTintList(null);
        setProgressBackgroundTintList(null);
        setThumbTintList(null);
        setSplitTrack(false);
        setMinHeight(16 * d);
        setMaxHeight(16 * d);
        setPadding(8 * d, 2 * d, 8 * d, 2 * d);
        setMinimumHeight(48 * d);
    }
    void level(double v) { value = Math.max(TapDetector.position(v), value * 0.88); invalidate(); }
    void clear() { value = 0; invalidate(); }

    private final class Track extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        @Override public void draw(Canvas c) {
            float l = getBounds().left, w = getBounds().width(), t = getBounds().top, b = getBounds().bottom, r = (b - t) / 2;
            paint.setColor(getContext().getColor(R.color.track));
            c.drawRoundRect(l, t, l + w, b, r, r, paint);
            paint.setColor(getContext().getColor(value * 100 >= getProgress() ? R.color.accent : R.color.outline));
            if (value > 0.01) c.drawRoundRect(l, t, l + Math.max(2 * r, (float) value * w), b, r, r, paint);
        }
        @Override public int getIntrinsicHeight() { return Math.round(16 * getResources().getDisplayMetrics().density); }
        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(ColorFilter f) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
