package com.master.music;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

/** Barra de progreso orgánica: ondula mientras suena y se calma en pausa o al arrastrar. */
final class WaveBar extends View {
    interface Listener { void onSeek(float fraction); void onPreview(float fraction); }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF thumb = new RectF();
    private final Playback playback;
    private float amplitude, drag = -1;
    int color = Ui.ACCENT;
    Listener listener;

    WaveBar(Context c, Playback playback) {
        super(c);
        this.playback = playback;
        paint.setStrokeCap(Paint.Cap.ROUND);
        setContentDescription("Posición de la canción");
    }

    @Override protected void onDraw(Canvas c) {
        long duration = playback.duration();
        float f = drag >= 0 ? drag : duration > 0 ? (float) playback.position() / duration : 0;
        f = Math.max(0, Math.min(1, f));
        float pad = Ui.dp(8), w = getWidth() - pad * 2, mid = getHeight() / 2f, x = pad + w * f;
        boolean moving = playback.isPlaying() && drag < 0;
        amplitude += ((moving ? Ui.dp(3.2f) : 0) - amplitude) * 0.15f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Ui.dp(4));
        paint.setColor(0x33FFFFFF);
        c.drawLine(Math.min(x + Ui.dp(9), pad + w), mid, pad + w, mid, paint);
        paint.setColor(color);
        path.rewind();
        float phase = SystemClock.uptimeMillis() % 1600 / 1600f * 6.2832f, step = Ui.dp(3);
        path.moveTo(pad, mid);
        for (float px = pad; px <= x; px += step) {
            float ramp = Math.min(1, Math.min(px - pad, x - px) / Ui.dp(18));
            path.lineTo(px, mid + (float) Math.sin((px - pad) / Ui.dp(30) * 6.2832 - phase) * amplitude * ramp);
        }
        path.lineTo(x, mid);
        c.drawPath(path, paint);
        paint.setStyle(Paint.Style.FILL);
        float half = Ui.dp(drag >= 0 ? 6 : 4), tall = Ui.dp(drag >= 0 ? 13 : 10);
        thumb.set(x - half, mid - tall, x + half, mid + tall);
        c.drawRoundRect(thumb, half, half, paint);
        if (isShown() && (playback.isPlaying() || amplitude > 0.3f)) postInvalidateDelayed(32);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        float f = Math.max(0, Math.min(1, (e.getX() - Ui.dp(8)) / Math.max(1, getWidth() - Ui.dp(16))));
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                // fall through
            case MotionEvent.ACTION_MOVE:
                drag = f;
                if (listener != null) listener.onPreview(f);
                break;
            case MotionEvent.ACTION_UP:
                drag = -1;
                if (listener != null) listener.onSeek(f);
                break;
            case MotionEvent.ACTION_CANCEL:
                drag = -1;
                break;
        }
        invalidate();
        return true;
    }

    boolean dragging() { return drag >= 0; }
}
