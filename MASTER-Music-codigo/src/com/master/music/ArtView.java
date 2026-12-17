package com.master.music;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** Carátula redondeada. Sin imagen, dibuja un "vinilo" generativo propio de cada álbum. */
class ArtView extends View {
    private final Painter painter = new Painter();
    private final RectF rect = new RectF();
    private Track track;
    private int size = Art.THUMB;
    float radius = 14;
    Runnable onBitmap;

    ArtView(Context c) { super(c); }

    Bitmap bitmap() { return painter.bitmap; }
    Track track() { return track; }

    void show(final Track t, int wanted) {
        if (t == track && wanted == size) return;
        track = t;
        size = wanted;
        painter.seed = t == null ? 0 : (t.album + t.albumId).hashCode();
        painter.set(null);
        animate().cancel();
        if (t != null) {
            Bitmap hit = Art.load(getContext(), t, wanted, new Art.Listener() {
                public void onArt(Bitmap b) {
                    if (track != t) return;
                    painter.set(b);
                    fadeIn();
                    if (onBitmap != null) onBitmap.run();
                }
            });
            painter.set(hit);
        }
        painter.fade = 1;
        invalidate();
        if (painter.bitmap != null && onBitmap != null) onBitmap.run();
    }

    private void fadeIn() {
        ValueAnimator a = ValueAnimator.ofFloat(0, 1).setDuration(240);
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator v) { painter.fade = (Float) v.getAnimatedValue(); invalidate(); }
        });
        a.start();
    }

    @Override protected void onDraw(Canvas canvas) {
        rect.set(0, 0, getWidth(), getHeight());
        painter.draw(canvas, rect, Ui.dp(radius));
    }

    /** Dibujo reutilizable por las filas y por la transición del reproductor. */
    static final class Painter {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint placeholder = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix matrix = new Matrix();
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF local = new RectF();
        private BitmapShader shader;
        Bitmap bitmap;
        int seed;
        float fade = 1;
        private int gradientSeed;
        private float gradientSize = -1;

        void set(Bitmap b) {
            if (b == bitmap) return;
            bitmap = b;
            shader = b == null ? null : new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        }

        void draw(Canvas canvas, RectF r, float radius) {
            if (shader == null || fade < 1) drawPlaceholder(canvas, r, radius);
            if (shader == null) return;
            float s = Math.max(r.width() / bitmap.getWidth(), r.height() / bitmap.getHeight());
            matrix.setScale(s, s);
            matrix.postTranslate(r.centerX() - bitmap.getWidth() * s / 2, r.centerY() - bitmap.getHeight() * s / 2);
            shader.setLocalMatrix(matrix);
            paint.setShader(shader);
            paint.setAlpha((int) (fade * 255));
            canvas.drawRoundRect(r, radius, radius, paint);
        }

        private void drawPlaceholder(Canvas canvas, RectF r, float radius) {
            float w = r.width();
            float hue = Math.abs(seed % 360);
            if (gradientSeed != seed || gradientSize != w) {
                gradientSeed = seed;
                gradientSize = w;
                placeholder.setShader(new LinearGradient(0, 0, w, w,
                        Color.HSVToColor(new float[]{hue, 0.42f, 0.46f}),
                        Color.HSVToColor(new float[]{(hue + 46) % 360, 0.55f, 0.2f}), Shader.TileMode.CLAMP));
            }
            canvas.save();
            canvas.translate(r.left, r.top);
            placeholder.setStyle(Paint.Style.FILL);
            placeholder.setAlpha(255);
            local.set(0, 0, w, r.height());
            canvas.drawRoundRect(local, radius, radius, placeholder);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(Math.max(1, w / 150));
            line.setColor(0x30FFFFFF);
            float cx = w * (0.38f + Math.abs(seed / 360 % 25) / 100f), cy = w * 0.56f;
            for (int i = 1; i <= 4; i++) canvas.drawCircle(cx, cy, w * 0.075f * i, line);
            line.setStyle(Paint.Style.FILL);
            line.setColor(0x99FFF3EA);
            canvas.drawCircle(cx, cy, w * 0.04f, line);
            canvas.restore();
        }
    }
}
