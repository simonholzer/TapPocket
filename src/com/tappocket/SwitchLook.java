package com.tappocket;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.widget.Switch;

/** Material 3 switch: 52x32 dp track, handle grows from 16 to 24 dp while it moves. */
final class SwitchLook {
    static void apply(Switch s) {
        Part track = new Part(s.getContext(), null);
        s.setTrackDrawable(track);
        s.setThumbDrawable(new Part(s.getContext(), track));
        // Phone makers tint these, which made them hard to see in dark mode.
        s.setTrackTintList(null);
        s.setThumbTintList(null);
        s.setSwitchMinWidth((int) (52 * track.d));
        s.setThumbTextPadding(0);
        s.setShowText(false);
        s.setSplitTrack(false);
    }

    private static final class Part extends Drawable {
        final float d;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Context c;
        private final Part track; // null: this is the track itself
        private boolean on;

        Part(Context c, Part track) { this.c = c; this.track = track; d = c.getResources().getDisplayMetrics().density; }

        // Android makes a switch at least two handles wide, so claim half the track; draw() positions the circle.
        @Override public int getIntrinsicWidth() { return (int) ((track == null ? 52 : 26) * d); }
        @Override public int getIntrinsicHeight() { return (int) (32 * d); }

        @Override public void draw(Canvas canvas) {
            if (track == null) {
                float l = getBounds().left, r = getBounds().right, y = getBounds().exactCenterY(), h = 16 * d;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(c.getColor(on ? R.color.accent : R.color.off));
                canvas.drawRoundRect(l, y - h, r, y + h, h, h, paint);
                if (on) return;
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2 * d);
                paint.setColor(c.getColor(R.color.outline));
                canvas.drawRoundRect(l + d, y - h + d, r - d, y + h - d, h - d, h - d, paint);
            } else {
                float left = track.getBounds().left, room = track.getBounds().width() - getBounds().width();
                float moved = room <= 0 ? 0 : Math.max(0, Math.min(1, (getBounds().left - left) / room));
                paint.setColor(c.getColor(on ? R.color.on_accent : R.color.outline));
                canvas.drawCircle(left + (16 + 20 * moved) * d, track.getBounds().exactCenterY(), (8 + 4 * moved) * d, paint);
            }
        }
        @Override public boolean isStateful() { return true; }
        @Override protected boolean onStateChange(int[] states) {
            boolean now = false;
            for (int s : states) if (s == android.R.attr.state_checked) now = true;
            if (now == on) return false;
            on = now;
            invalidateSelf();
            return true;
        }
        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(ColorFilter f) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
