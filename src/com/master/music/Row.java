package com.master.music;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;

/** Fila de lista dibujada en un solo View: sin jerarquías, el desplazamiento va a tope de fluidez. */
final class Row extends View {
    interface OnMore { void onMore(); }

    private final ArtView.Painter art = new ArtView.Painter();
    private final TextPaint title = new TextPaint(Paint.ANTI_ALIAS_FLAG), sub = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF(), bar = new RectF();
    private final Drawable more;
    private Drawable glyph;
    private String a = "", b = "", ea, eb, trailing = "";
    private Track track;
    private boolean current, playing, downOnMore;
    private OnMore onMore;

    Row(Context c) {
        super(c);
        title.setTypeface(Ui.semi);
        title.setTextSize(Ui.sp(15.5f));
        sub.setTypeface(Ui.body);
        sub.setTextSize(Ui.sp(13));
        sub.setColor(Ui.MUTED);
        more = c.getResources().getDrawable(R.drawable.ic_more).mutate();
        more.setTint(Ui.MUTED);
    }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), Math.max(Ui.dp(68), (int) (Ui.sp(15.5f) + Ui.sp(13)) + Ui.dp(34)));
    }

    void bind(String primary, String secondary, Track artTrack, int icon, String end,
              boolean isCurrent, boolean isPlaying, OnMore menu) {
        a = primary;
        b = secondary;
        ea = eb = null;
        trailing = end;
        current = isCurrent;
        playing = isPlaying;
        onMore = menu;
        glyph = null;
        if (icon != 0) {
            glyph = getResources().getDrawable(icon).mutate();
            glyph.setTint(Ui.ACCENT);
        }
        final Track t = icon != 0 ? null : artTrack;
        track = t;
        art.set(null);
        if (t != null) {
            art.seed = (t.album + t.albumId).hashCode();
            art.set(Art.load(getContext(), t, Art.THUMB, new Art.Listener() {
                public void onArt(Bitmap bitmap) {
                    if (track == t) { art.set(bitmap); invalidate(); }
                }
            }));
        }
        setContentDescription(primary + ", " + secondary);
        invalidate();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN)
            downOnMore = onMore != null && e.getX() > getWidth() - Ui.dp(56);
        return super.onTouchEvent(e);
    }

    /** El ListView gestiona el toque; aquí se sabe si cayó sobre "más opciones". */
    boolean consumeMore() {
        if (!downOnMore || onMore == null) return false;
        downOnMore = false;
        onMore.onMore();
        return true;
    }

    @Override protected void drawableStateChanged() {
        super.drawableStateChanged();
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (current || isPressed()) {
            paint.setColor(current ? Ui.alpha(Ui.ACCENT, 0.11f) : 0x14FFFFFF);
            rect.set(Ui.dp(8), Ui.dp(2), w - Ui.dp(8), h - Ui.dp(2));
            c.drawRoundRect(rect, Ui.dp(18), Ui.dp(18), paint);
        }
        float side = Ui.dp(52), left = Ui.dp(18), top = (h - side) / 2;
        rect.set(left, top, left + side, top + side);
        if (glyph != null) {
            paint.setColor(Ui.SURFACE_2);
            c.drawRoundRect(rect, Ui.dp(14), Ui.dp(14), paint);
            int pad = Ui.dp(14);
            glyph.setBounds((int) rect.left + pad, (int) rect.top + pad, (int) rect.right - pad, (int) rect.bottom - pad);
            glyph.draw(c);
        } else {
            art.draw(c, rect, Ui.dp(14));
        }
        if (current) {
            paint.setColor(0x99000000);
            c.drawRoundRect(rect, Ui.dp(14), Ui.dp(14), paint);
            paint.setColor(Ui.ACCENT);
            long now = android.os.SystemClock.uptimeMillis();
            for (int i = 0; i < 3; i++) {
                double level = playing ? 0.55 + 0.45 * Math.sin(now / (130.0 + i * 37) + i * 2) : 0.3;
                float x = rect.centerX() + (i - 1) * Ui.dp(7), bh = (float) (Ui.dp(5) + level * Ui.dp(14));
                bar.set(x - Ui.dp(2), rect.centerY() + Ui.dp(9) - bh, x + Ui.dp(2), rect.centerY() + Ui.dp(9));
                c.drawRoundRect(bar, Ui.dp(2), Ui.dp(2), paint);
            }
            if (playing) postInvalidateDelayed(50);
        }
        float x = left + side + Ui.dp(14);
        float end = w - (onMore != null ? Ui.dp(56) : Ui.dp(20));
        if (trailing.length() > 0) {
            float tw = sub.measureText(trailing);
            c.drawText(trailing, end - tw, h / 2f + Ui.sp(5), sub);
            end -= tw + Ui.dp(12);
        }
        float max = Math.max(0, end - x);
        if (ea == null) ea = TextUtils.ellipsize(a, title, max, TextUtils.TruncateAt.END).toString();
        if (eb == null) eb = TextUtils.ellipsize(b, sub, max, TextUtils.TruncateAt.END).toString();
        title.setColor(current ? Ui.ACCENT : Ui.INK);
        c.drawText(ea, x, h / 2f - Ui.dp(3), title);
        c.drawText(eb, x, h / 2f + Ui.sp(13) + Ui.dp(3), sub);
        if (onMore != null) {
            more.setBounds(w - Ui.dp(44), h / 2 - Ui.dp(11), w - Ui.dp(22), h / 2 + Ui.dp(11));
            more.draw(c);
        }
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { ea = eb = null; }
}
