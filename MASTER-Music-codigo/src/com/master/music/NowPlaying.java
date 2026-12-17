package com.master.music;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Pantalla "Reproduciendo". Los datos y acciones viven en MainActivity. */
final class NowPlaying extends LinearLayout {
    final ArtView art;
    final LyricsView lyrics;
    final LinearLayout lyricsPanel, lyricsTools, lyricsStatus;
    final TextView album, title, artist, elapsed, total, source, statusText, lyricsPill;
    final ImageView down, more, heart, shuffle, previous, next, repeat, queue, timer, share;
    final PlayButton play;
    final WaveBar wave;
    final FrameLayout stage;
    boolean lyricsMode;

    private final Paint background = new Paint();
    private final MainActivity host;
    private int accent = Ui.ACCENT, shaderColor, shaderHeight;
    private ValueAnimator colorAnimator;
    private float downX, downY, startY;
    private boolean dismissing;
    private final int slop;

    NowPlaying(final MainActivity host, Playback playback) {
        super(host);
        this.host = host;
        Context c = host;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        setOrientation(VERTICAL);
        setWillNotDraw(false);
        setClickable(true);

        LinearLayout bar = row(c);
        down = Ui.icon(c, R.drawable.ic_down, Ui.INK, 48, 24, "Cerrar");
        more = Ui.icon(c, R.drawable.ic_more, Ui.INK, 48, 24, "Más opciones");
        album = Ui.line(c, "", 13, Ui.MUTED, Ui.semi);
        album.setGravity(Gravity.CENTER);
        bar.addView(down);
        bar.addView(album, new LayoutParams(0, -2, 1));
        bar.addView(more);
        addView(bar, side(8, 4));

        stage = new FrameLayout(c);
        art = new ArtView(c) {
            @Override protected void onMeasure(int w, int h) {
                int s = Math.min(MeasureSpec.getSize(w), MeasureSpec.getSize(h));
                setMeasuredDimension(s, s);
            }
        };
        art.radius = 28;
        stage.addView(art, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));

        lyricsPanel = new LinearLayout(c);
        lyricsPanel.setOrientation(VERTICAL);
        FrameLayout words = new FrameLayout(c);
        lyrics = new LyricsView(c, playback);
        words.addView(lyrics, new FrameLayout.LayoutParams(-1, -1));
        lyricsStatus = new LinearLayout(c);
        lyricsStatus.setOrientation(VERTICAL);
        lyricsStatus.setGravity(Gravity.CENTER);
        statusText = Ui.text(c, "", 16, Ui.MUTED, Ui.body);
        statusText.setGravity(Gravity.CENTER);
        statusText.setLineSpacing(0, 1.3f);
        lyricsStatus.addView(statusText);
        words.addView(lyricsStatus, new FrameLayout.LayoutParams(-1, -1));
        lyricsPanel.addView(words, new LayoutParams(-1, 0, 1));
        lyricsTools = row(c);
        source = Ui.line(c, "", 12, Ui.MUTED, Ui.body);
        lyricsTools.addView(source, new LayoutParams(0, -2, 1));
        lyricsTools.addView(Ui.pill(c, "−0,5 s", 0, false, new OnClickListener() { public void onClick(View v) { host.shiftLyrics(-500); } }));
        lyricsTools.addView(gap(c));
        lyricsTools.addView(Ui.pill(c, "+0,5 s", 0, false, new OnClickListener() { public void onClick(View v) { host.shiftLyrics(500); } }));
        lyricsTools.addView(gap(c));
        ImageView edit = Ui.icon(c, R.drawable.ic_edit, Ui.INK, 44, 20, "Buscar otra letra");
        lyricsTools.addView(Ui.press(edit, new OnClickListener() { public void onClick(View v) { host.lyricsOptions(); } }));
        lyricsPanel.addView(lyricsTools);
        lyricsPanel.setVisibility(GONE);
        stage.addView(lyricsPanel, new FrameLayout.LayoutParams(-1, -1));
        LayoutParams sp = new LayoutParams(-1, 0, 1);
        sp.setMargins(Ui.dp(26), Ui.dp(12), Ui.dp(26), Ui.dp(12));
        addView(stage, sp);

        LinearLayout names = row(c);
        LinearLayout column = new LinearLayout(c);
        column.setOrientation(VERTICAL);
        title = Ui.line(c, "", 23, Ui.INK, Ui.display);
        title.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE);
        title.setMarqueeRepeatLimit(-1);
        title.setHorizontalFadingEdgeEnabled(true);
        title.setSelected(true);
        artist = Ui.line(c, "", 15, Ui.MUTED, Ui.body);
        artist.setPadding(0, Ui.dp(4), 0, 0);
        column.addView(title);
        column.addView(artist);
        names.addView(column, new LayoutParams(0, -2, 1));
        heart = Ui.icon(c, R.drawable.ic_heart, Ui.INK, 48, 26, "Favorita");
        names.addView(heart);
        addView(names, side(26, 0));

        wave = new WaveBar(c, playback);
        LayoutParams wp = new LayoutParams(-1, Ui.dp(40));
        wp.setMargins(Ui.dp(18), Ui.dp(8), Ui.dp(18), 0);
        addView(wave, wp);
        LinearLayout times = row(c);
        elapsed = Ui.text(c, "0:00", 12, Ui.MUTED, Ui.semi);
        total = Ui.text(c, "0:00", 12, Ui.MUTED, Ui.semi);
        total.setGravity(Gravity.RIGHT);
        times.addView(elapsed, new LayoutParams(0, -2, 1));
        times.addView(total, new LayoutParams(0, -2, 1));
        addView(times, side(26, 0));

        LinearLayout controls = row(c);
        shuffle = Ui.icon(c, R.drawable.ic_shuffle, Ui.MUTED, 48, 24, "Aleatorio");
        previous = Ui.icon(c, R.drawable.ic_prev, Ui.INK, 56, 30, "Anterior");
        play = new PlayButton(c, true);
        next = Ui.icon(c, R.drawable.ic_next, Ui.INK, 56, 30, "Siguiente");
        repeat = Ui.icon(c, R.drawable.ic_repeat, Ui.MUTED, 48, 24, "Repetir");
        controls.addView(shuffle);
        controls.addView(spring(c));
        controls.addView(previous);
        controls.addView(spring(c));
        controls.addView(play, new LayoutParams(Ui.dp(76), Ui.dp(76)));
        controls.addView(spring(c));
        controls.addView(next);
        controls.addView(spring(c));
        controls.addView(repeat);
        addView(controls, side(14, 8));

        LinearLayout bottom = row(c);
        lyricsPill = Ui.pill(c, "Letra", R.drawable.ic_lyrics, false, new OnClickListener() {
            public void onClick(View v) { host.setLyricsMode(!lyricsMode); }
        });
        queue = Ui.icon(c, R.drawable.ic_queue, Ui.INK, 48, 24, "Cola de reproducción");
        timer = Ui.icon(c, R.drawable.ic_timer, Ui.INK, 48, 22, "Temporizador");
        share = Ui.icon(c, R.drawable.ic_share, Ui.INK, 48, 22, "Compartir");
        bottom.addView(lyricsPill);
        bottom.addView(spring(c));
        bottom.addView(timer);
        bottom.addView(share);
        bottom.addView(queue);
        addView(bottom, side(20, 12));

        Ui.press(down, new OnClickListener() { public void onClick(View v) { host.expand(false); } });
    }

    private static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    private static View gap(Context c) { View v = new View(c); v.setLayoutParams(new LayoutParams(Ui.dp(8), 1)); return v; }
    private static View spring(Context c) { View v = new View(c); v.setLayoutParams(new LayoutParams(0, 1, 1)); return v; }
    private static LayoutParams side(int horizontal, int top) {
        LayoutParams p = new LayoutParams(-1, -2);
        p.setMargins(Ui.dp(horizontal), Ui.dp(top), Ui.dp(horizontal), 0);
        return p;
    }

    void setLyricsStyle(boolean on) {
        lyricsPill.setBackground(Ui.ripple(on ? accent : Ui.SURFACE_2, 22));
        lyricsPill.setTextColor(on ? Ui.ON_ACCENT : Ui.INK);
        lyricsPill.getCompoundDrawables()[0].setTint(on ? Ui.ON_ACCENT : Ui.INK);
    }

    int accent() { return accent; }

    void tint(int color) {
        if (color == accent) return;
        if (colorAnimator != null) colorAnimator.cancel();
        final int from = accent, to = color;
        colorAnimator = ValueAnimator.ofFloat(0, 1).setDuration(500);
        colorAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator a) {
                accent = Ui.mix(from, to, (Float) a.getAnimatedValue());
                wave.color = accent;
                wave.invalidate();
                invalidate();
            }
        });
        colorAnimator.start();
    }

    @Override protected void onDraw(Canvas c) {
        if (shaderColor != accent || shaderHeight != getHeight()) {
            shaderColor = accent;
            shaderHeight = getHeight();
            background.setShader(new LinearGradient(0, 0, 0, shaderHeight,
                    new int[]{Ui.mix(Ui.BG, accent, 0.34f), Ui.mix(Ui.BG, accent, 0.1f), Ui.BG},
                    new float[]{0, 0.55f, 1}, Shader.TileMode.CLAMP));
        }
        c.drawRect(0, 0, getWidth(), getHeight(), background);
    }

    /** Arrastrar hacia abajo cierra, salvo sobre la letra (que tiene su propio desplazamiento). */
    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getRawX();
                downY = e.getRawY();
                dismissing = false;
                break;
            case MotionEvent.ACTION_MOVE:
                boolean onLyrics = lyricsMode && e.getY() > stage.getTop() && e.getY() < stage.getBottom();
                float dy = e.getRawY() - downY;
                if (!onLyrics && dy > slop && dy > Math.abs(e.getRawX() - downX) * 1.4f) {
                    dismissing = true;
                    startY = e.getRawY();
                    host.dragStart();
                }
                break;
        }
        return dismissing;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (!dismissing) {
            if (a == MotionEvent.ACTION_DOWN) {
                downX = e.getRawX();
                downY = e.getRawY();
            } else {
                onInterceptTouchEvent(e);
            }
            return true;
        }
        if (a == MotionEvent.ACTION_MOVE) host.drag(1 - (e.getRawY() - startY) / Math.max(1, getHeight()));
        else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            dismissing = false;
            host.expand(e.getRawY() - startY < getHeight() * 0.18f);
        }
        return true;
    }
}
