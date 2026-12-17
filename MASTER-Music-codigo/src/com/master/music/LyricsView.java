package com.master.music;

import android.content.Context;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.OverScroller;

/** Letra en tiempo real: la línea activa se ilumina y el texto se desliza solo. Toca una línea para saltar. */
final class LyricsView extends View {
    private final TextPaint paint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
    private final Playback playback;
    private final OverScroller scroller;
    private final int slop;
    private Lrc lrc;
    private StaticLayout[] layouts;
    private float[] tops, glow;
    private float scroll, total, downY, lastY;
    private long userUntil, lastFrame;
    private boolean dragging, snap;
    private VelocityTracker velocity;
    long offset;

    LyricsView(Context c, Playback playback) {
        super(c);
        this.playback = playback;
        scroller = new OverScroller(c);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        paint.setTypeface(Ui.display);
        paint.setColor(Ui.INK);
    }

    void set(Lrc value) {
        lrc = value;
        layouts = null;
        scroll = 0;
        userUntil = 0;
        snap = true;
        scroller.forceFinished(true);
        invalidate();
    }

    private void build() {
        int n = lrc.lines.size(), width = Math.max(1, getWidth() - Ui.dp(28));
        paint.setTextSize(Ui.sp(lrc.synced ? 25 : 19));
        layouts = new StaticLayout[n];
        tops = new float[n];
        glow = new float[n];
        float y = 0;
        for (int i = 0; i < n; i++) {
            String s = lrc.lines.get(i).text;
            if (s.length() == 0) s = lrc.synced ? "•  •  •" : " ";
            layouts[i] = new StaticLayout(s, paint, width, Layout.Alignment.ALIGN_NORMAL, 1.08f, 0, false);
            tops[i] = y;
            y += layouts[i].getHeight() + Ui.dp(lrc.synced ? 22 : 8);
        }
        total = y;
    }

    private float min() { return lrc.synced ? -getHeight() * 0.4f : 0; }
    private float max() { return Math.max(min(), total - getHeight() * (lrc.synced ? 0.4f : 0.7f)); }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { layouts = null; snap = true; }

    @Override protected void onDraw(Canvas c) {
        if (lrc == null || lrc.lines.isEmpty() || getWidth() == 0) return;
        if (layouts == null) build();
        long now = SystemClock.uptimeMillis();
        float dt = lastFrame == 0 ? 0.016f : Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;
        int active = lrc.indexAt(playback.position() + offset + 120);
        boolean animating = false;
        if (scroller.computeScrollOffset()) {
            scroll = scroller.getCurrY();
            animating = true;
        } else if (lrc.synced && !dragging && now > userUntil) {
            int at = Math.max(0, active);
            float target = tops[at] + layouts[at].getHeight() / 2f - getHeight() * 0.4f;
            if (snap) { scroll = target; snap = false; }
            else if (Math.abs(target - scroll) > 0.5f) {
                scroll += (target - scroll) * (float) (1 - Math.exp(-dt * 7));
                animating = true;
            }
        }
        float fade = Ui.dp(56), h = getHeight();
        for (int i = 0; i < layouts.length; i++) {
            float goal = i == active ? 1 : 0;
            if (Math.abs(goal - glow[i]) > 0.01f) {
                glow[i] += (goal - glow[i]) * (float) (1 - Math.exp(-dt * 10));
                animating = true;
            } else glow[i] = goal;
            float y = tops[i] - scroll, lh = layouts[i].getHeight();
            if (y + lh < 0 || y > h) continue;
            float base = !lrc.synced ? 0.92f : i < active ? 0.26f : 0.4f;
            float edge = Math.max(0, Math.min(1, Math.min((y + lh) / fade, (h - y) / fade)));
            paint.setAlpha((int) (255 * (base + (1 - base) * glow[i]) * edge));
            c.save();
            c.translate(Ui.dp(6), y);
            if (lrc.synced) {
                float s = 0.93f + 0.07f * glow[i];
                c.scale(s, s, 0, lh / 2);
            }
            layouts[i].draw(c);
            c.restore();
        }
        if (!isShown()) return;
        if (animating) postInvalidateOnAnimation();
        else if (lrc.synced && playback.isPlaying()) { lastFrame = 0; postInvalidateDelayed(60); }
        else lastFrame = 0;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (lrc == null || layouts == null) return false;
        getParent().requestDisallowInterceptTouchEvent(true);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragging = false;
                scroller.forceFinished(true);
                downY = lastY = e.getY();
                velocity = VelocityTracker.obtain();
                velocity.addMovement(e);
                break;
            case MotionEvent.ACTION_MOVE:
                if (velocity == null) break;
                velocity.addMovement(e);
                if (!dragging && Math.abs(e.getY() - downY) > slop) { dragging = true; lastY = e.getY(); }
                if (dragging) {
                    scroll = Math.max(min(), Math.min(max(), scroll + lastY - e.getY()));
                    lastY = e.getY();
                    userUntil = SystemClock.uptimeMillis() + 3500;
                    invalidate();
                }
                break;
            case MotionEvent.ACTION_UP:
                if (velocity == null) break;
                if (dragging) {
                    velocity.computeCurrentVelocity(1000);
                    scroller.fling(0, (int) scroll, 0, (int) -velocity.getYVelocity(), 0, 0, (int) min(), (int) max());
                    userUntil = SystemClock.uptimeMillis() + 3500;
                } else if (lrc.synced) {
                    float y = e.getY() + scroll;
                    for (int i = 0; i < tops.length; i++)
                        if (y >= tops[i] - Ui.dp(11) && y < tops[i] + layouts[i].getHeight() + Ui.dp(11)) {
                            userUntil = 0;
                            playback.seek(Math.max(0, lrc.lines.get(i).time - offset));
                            Ui.tick(this);
                            break;
                        }
                }
                // fall through
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                if (velocity != null) velocity.recycle();
                velocity = null;
                invalidate();
                break;
        }
        return true;
    }
}
