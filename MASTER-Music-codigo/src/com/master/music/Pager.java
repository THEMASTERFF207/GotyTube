package com.master.music;

import android.content.Context;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;

/** Páginas deslizables. Solo mueve translationX, así que no recalcula diseño al arrastrar. */
final class Pager extends ViewGroup {
    interface Listener { void onScroll(float position); void onPage(int page); }

    Listener listener;
    private int page;
    private float position, downX, downY, lastX;
    private boolean dragging;
    private VelocityTracker velocity;
    private android.animation.ValueAnimator animator;
    private final int slop;

    Pager(Context c) {
        super(c);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
    }

    int page() { return page; }

    @Override protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getSize(w), height = MeasureSpec.getSize(h);
        for (int i = 0; i < getChildCount(); i++)
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        setMeasuredDimension(width, height);
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).layout(0, 0, r - l, b - t);
        apply(position);
    }

    private void apply(float p) {
        position = p;
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            float d = i - p;
            v.setVisibility(Math.abs(d) < 1 ? VISIBLE : INVISIBLE);
            v.setTranslationX(d * getWidth());
        }
        if (listener != null) listener.onScroll(p);
    }

    void go(int target) {
        page = Math.max(0, Math.min(getChildCount() - 1, target));
        if (animator != null) animator.cancel();
        animator = android.animation.ValueAnimator.ofFloat(position, page).setDuration(300);
        animator.setInterpolator(Ui.EASE);
        animator.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(android.animation.ValueAnimator a) { apply((Float) a.getAnimatedValue()); }
        });
        animator.start();
        if (listener != null) listener.onPage(page);
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = e.getX();
                downY = e.getY();
                dragging = false;
                break;
            case MotionEvent.ACTION_MOVE:
                float dx = e.getX() - downX, dy = e.getY() - downY;
                if (!dragging && Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.5f) {
                    dragging = true;
                    lastX = e.getX();
                    if (animator != null) animator.cancel();
                    velocity = VelocityTracker.obtain();
                }
                break;
        }
        return dragging;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) return true;
        if (!dragging) {
            onInterceptTouchEvent(e);
            return true;
        }
        velocity.addMovement(e);
        if (action == MotionEvent.ACTION_MOVE) {
            float p = position - (e.getX() - lastX) / Math.max(1, getWidth());
            lastX = e.getX();
            apply(Math.max(0, Math.min(getChildCount() - 1, p)));
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            velocity.computeCurrentVelocity(1000);
            float vx = velocity.getXVelocity();
            int target = Math.round(position);
            if (vx < -Ui.dp(350)) target = (int) Math.floor(position) + 1;
            else if (vx > Ui.dp(350)) target = (int) Math.ceil(position) - 1;
            velocity.recycle();
            velocity = null;
            dragging = false;
            go(target);
        }
        return true;
    }
}
