package com.master.music;

import android.animation.TimeInterpolator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Sistema de diseño: colores, tipografías, medidas y movimiento. */
final class Ui {
    static final int BG = 0xFF100E12, SURFACE = 0xFF1B181F, SURFACE_2 = 0xFF26222B;
    static final int INK = 0xFFF5EFE8, MUTED = 0xFF9D95A3, ACCENT = 0xFFFF8059, ON_ACCENT = 0xFF1C0C07;

    static float density, scaled;
    static Typeface body, semi, display;

    /** Muelle amortiguado: llega rápido y asienta con un rebote apenas perceptible. */
    static final TimeInterpolator SPRING = new TimeInterpolator() {
        public float getInterpolation(float t) {
            return t >= 1 ? 1 : (float) (1 - Math.exp(-7.5 * t) * (Math.cos(7 * t) + 0.55 * Math.sin(7 * t)));
        }
    };
    static final TimeInterpolator EASE = new TimeInterpolator() {
        public float getInterpolation(float t) { float u = 1 - t; return 1 - u * u * u; }
    };

    static void init(Context c) {
        density = c.getResources().getDisplayMetrics().density;
        scaled = c.getResources().getDisplayMetrics().scaledDensity;
        if (body == null) {
            body = Typeface.createFromAsset(c.getAssets(), "body.ttf");
            semi = Typeface.createFromAsset(c.getAssets(), "semi.ttf");
            display = Typeface.createFromAsset(c.getAssets(), "display.ttf");
        }
    }

    static int dp(float v) { return Math.round(v * density); }
    static float sp(float v) { return v * scaled; }
    static int alpha(int color, float a) { return color & 0xFFFFFF | (int) (Math.max(0, Math.min(1, a)) * 255) << 24; }

    static int mix(int a, int b, float t) {
        return Color.rgb((int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    static GradientDrawable round(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    static Drawable ripple(int color, float radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x22FFFFFF), color == 0 ? null : round(color, radius),
                round(Color.WHITE, radius));
    }

    static TextView text(Context c, String s, float size, int color, Typeface face) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        t.setTextColor(color);
        t.setTypeface(face);
        t.setIncludeFontPadding(false);
        return t;
    }

    static TextView line(Context c, String s, float size, int color, Typeface face) {
        TextView t = text(c, s, size, color, face);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    static ImageView icon(Context c, int res, int color, float box, float glyph, String label) {
        ImageView v = new ImageView(c);
        v.setImageResource(res);
        v.setColorFilter(color);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int pad = dp((box - glyph) / 2);
        v.setPadding(pad, pad, pad, pad);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(box), dp(box)));
        v.setContentDescription(label);
        return v;
    }

    /** Todo lo tocable se encoge al pulsar y vuelve con muelle. */
    static <T extends View> T press(T v, View.OnClickListener click) {
        v.setOnClickListener(click);
        v.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View view, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN)
                    view.animate().scaleX(0.93f).scaleY(0.93f).setDuration(90).setInterpolator(EASE);
                else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL)
                    view.animate().scaleX(1).scaleY(1).setDuration(420).setInterpolator(SPRING);
                return false;
            }
        });
        return v;
    }

    static void tick(View v) { v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); }

    static TextView pill(Context c, String label, int icon, boolean filled, View.OnClickListener click) {
        TextView t = line(c, label, 14, filled ? ON_ACCENT : INK, semi);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(18), 0, dp(18), 0);
        t.setMinHeight(dp(44));
        t.setBackground(ripple(filled ? ACCENT : SURFACE_2, 22));
        if (icon != 0) {
            Drawable d = c.getResources().getDrawable(icon).mutate();
            d.setTint(filled ? ON_ACCENT : INK);
            d.setBounds(0, 0, dp(18), dp(18));
            t.setCompoundDrawables(d, null, null, null);
            t.setCompoundDrawablePadding(dp(8));
        }
        return press(t, click);
    }
}
