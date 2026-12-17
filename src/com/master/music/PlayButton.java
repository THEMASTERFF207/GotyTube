package com.master.music;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.CornerPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Botón que deforma el triángulo en las dos barras de pausa; el fondo cambia de círculo a cuadrado suave. */
final class PlayButton extends View {
    private static final float[][] PLAY = {{0.08f, 0, 0.54f, 0.25f, 0.54f, 0.75f, 0.08f, 1},
            {0.5f, 0.23f, 1, 0.5f, 1, 0.5f, 0.5f, 0.77f}};
    private static final float[][] PAUSE = {{0.08f, 0, 0.38f, 0, 0.38f, 1, 0.08f, 1},
            {0.66f, 0, 0.96f, 0, 0.96f, 1, 0.66f, 1}};
    private final Paint back = new Paint(Paint.ANTI_ALIAS_FLAG), fore = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final android.graphics.RectF box = new android.graphics.RectF();
    private final boolean filled;
    private float morph;
    private boolean playing;
    private ValueAnimator animator;

    PlayButton(Context c, boolean filled) {
        super(c);
        this.filled = filled;
        back.setColor(Ui.INK);
        fore.setColor(filled ? Ui.BG : Ui.INK);
        fore.setPathEffect(new CornerPathEffect(Ui.dp(filled ? 3 : 2)));
        setContentDescription("Reproducir");
    }

    void set(boolean value, boolean animate) {
        if (value == playing) return;
        playing = value;
        setContentDescription(value ? "Pausar" : "Reproducir");
        if (animator != null) animator.cancel();
        if (!animate) { morph = value ? 1 : 0; invalidate(); return; }
        animator = ValueAnimator.ofFloat(morph, value ? 1 : 0).setDuration(380);
        animator.setInterpolator(Ui.SPRING);
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator a) { morph = (Float) a.getAnimatedValue(); invalidate(); }
        });
        animator.start();
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float radius = Math.min(w, h) * (0.5f - 0.17f * Math.max(0, Math.min(1, morph)));
        box.set(0, 0, w, h);
        if (filled) c.drawRoundRect(box, radius, radius, back);
        float size = Math.min(w, h) * (filled ? 0.32f : 0.4f);
        float ox = (w - size) / 2, oy = (h - size) / 2;
        for (int part = 0; part < 2; part++) {
            path.rewind();
            for (int i = 0; i < 8; i += 2) {
                float x = ox + size * (PLAY[part][i] + (PAUSE[part][i] - PLAY[part][i]) * morph);
                float y = oy + size * (PLAY[part][i + 1] + (PAUSE[part][i + 1] - PLAY[part][i + 1]) * morph);
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            path.close();
            c.drawPath(path, fore);
        }
    }
}
