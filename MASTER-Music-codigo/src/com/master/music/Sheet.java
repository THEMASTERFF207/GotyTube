package com.master.music;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Hoja emergente redondeada. Con campo de texto se ancla arriba para que el teclado no la tape. */
final class Sheet {
    private final FrameLayout host, layer;
    final LinearLayout body;
    private final View scrim;
    private final ScrollView panel;
    private final boolean top;
    private final Context c;
    private boolean closed;

    Sheet(FrameLayout host, String title, boolean top, int insetTop) {
        this.host = host;
        this.top = top;
        c = host.getContext();
        layer = new FrameLayout(c);
        scrim = new View(c);
        scrim.setBackgroundColor(0xB3000000);
        scrim.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { close(); } });
        layer.addView(scrim);
        body = new LinearLayout(c);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(16));
        TextView head = Ui.line(c, title, 19, Ui.INK, Ui.display);
        head.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(12));
        body.addView(head);
        panel = new ScrollView(c) {
            @Override protected void onMeasure(int w, int h) {
                super.onMeasure(w, MeasureSpec.makeMeasureSpec((int) (MeasureSpec.getSize(h) * 0.82f), MeasureSpec.AT_MOST));
            }
        };
        panel.setBackground(Ui.round(Ui.SURFACE, 28));
        panel.setClipToOutline(true);
        panel.setClickable(true);
        panel.addView(body);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -2, top ? Gravity.TOP : Gravity.BOTTOM);
        p.setMargins(Ui.dp(10), top ? insetTop + Ui.dp(10) : Ui.dp(40), Ui.dp(10), Ui.dp(10));
        layer.addView(panel, p);
    }

    Sheet item(int icon, String label, final Runnable action) { return item(icon, label, false, action); }

    Sheet item(int icon, String label, boolean selected, final Runnable action) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(52));
        row.setBackground(Ui.ripple(selected ? Ui.alpha(Ui.ACCENT, 0.12f) : 0, 18));
        int color = selected ? Ui.ACCENT : Ui.INK;
        ImageView i = Ui.icon(c, icon, color, 46, 22, null);
        row.addView(i);
        row.addView(Ui.line(c, label, 15, color, Ui.semi), new LinearLayout.LayoutParams(0, -2, 1));
        body.addView(Ui.press(row, new View.OnClickListener() {
            public void onClick(View v) { close(); action.run(); }
        }));
        return this;
    }

    Sheet note(String s) {
        TextView t = Ui.text(c, s, 13, Ui.MUTED, Ui.body);
        t.setLineSpacing(0, 1.3f);
        t.setPadding(Ui.dp(12), Ui.dp(8), Ui.dp(12), Ui.dp(8));
        body.addView(t);
        return this;
    }

    EditText input(String hint, String value) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setText(value);
        e.setSelection(e.length());
        e.setSingleLine(true);
        e.setTypeface(Ui.body);
        e.setTextSize(16);
        e.setTextColor(Ui.INK);
        e.setHintTextColor(Ui.MUTED);
        e.setBackground(Ui.round(Ui.SURFACE_2, 18));
        e.setPadding(Ui.dp(18), Ui.dp(14), Ui.dp(18), Ui.dp(14));
        body.addView(e);
        return e;
    }

    void add(View v, int margin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = Ui.dp(margin);
        body.addView(v, p);
    }

    Sheet show() {
        host.addView(layer, new ViewGroup.LayoutParams(-1, -1));
        layer.setTag(this);
        scrim.setAlpha(0);
        scrim.animate().alpha(1).setDuration(220);
        panel.setTranslationY(Ui.dp(top ? -60 : 160));
        panel.setAlpha(0);
        panel.animate().translationY(0).alpha(1).setDuration(420).setInterpolator(Ui.SPRING);
        return this;
    }

    void close() {
        if (closed) return;
        closed = true;
        layer.setTag(null);
        InputMethodManager k = (InputMethodManager) c.getSystemService(Context.INPUT_METHOD_SERVICE);
        k.hideSoftInputFromWindow(layer.getWindowToken(), 0);
        scrim.animate().alpha(0).setDuration(180);
        panel.animate().translationY(Ui.dp(top ? -50 : 120)).alpha(0).setDuration(180).setInterpolator(Ui.EASE)
                .withEndAction(new Runnable() { public void run() { host.removeView(layer); } });
    }

    static boolean closeTop(FrameLayout host) {
        for (int i = host.getChildCount() - 1; i >= 0; i--) {
            Object tag = host.getChildAt(i).getTag();
            if (tag instanceof Sheet) { ((Sheet) tag).close(); return true; }
        }
        return false;
    }
}
