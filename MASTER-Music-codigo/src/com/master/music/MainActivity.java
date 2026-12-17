package com.master.music;

import android.Manifest;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.RectF;
import android.media.audiofx.AudioEffect;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public final class MainActivity extends Activity implements Playback.Listener {
    private static final int REQ_AUDIO = 1, REQ_NOTIFICATIONS = 2, REQ_LRC = 3;
    private static final String[] TABS = {"Canciones", "Álbumes", "Artistas", "Listas", "Carpetas"};

    /** Fila genérica: canción (track != null) o acceso a un grupo/lista (open != null). */
    private static final class Item {
        String title, subtitle = "", end = "";
        Track track, cover;
        int icon;
        Runnable open, menu;
    }

    private Playback playback;
    private Store store;
    private final Library library = Library.INSTANCE;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private FrameLayout root, overlay, detailHost;
    private LinearLayout home, header, tabsRow, searchBar, permission;
    private HorizontalScrollView tabsScroll;
    private Pager pager;
    private final Adapter[] pages = new Adapter[TABS.length];
    private final ListView[] lists = new ListView[TABS.length];
    private Adapter detail, search;
    private ListView searchList;
    private EditText searchInput;
    private View tabPill;
    private TextView count, toast;
    private NowPlaying now;
    private Hero hero;

    private LinearLayout mini;
    private ArtView miniArt;
    private TextView miniTitle, miniArtist;
    private PlayButton miniPlay;
    private View miniProgress;

    private float progress;
    private ValueAnimator sheetAnimator;
    private int insetTop, insetBottom;
    private boolean visible, dirty, requestedAudio;
    private Track shown, lyricsFor, importFor;
    private Runnable detailReload;

    private final ContentObserver observer = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override public void onChange(boolean self) {
            dirty = true;
            handler.removeCallbacks(rescan);
            if (visible) handler.postDelayed(rescan, 1500);
        }
    };
    private final Runnable rescan = new Runnable() { public void run() { if (hasAudio()) { dirty = false; loadLibrary(); } } };

    private final Runnable ticker = new Runnable() {
        public void run() {
            if (!visible) return;
            updateProgress();
            handler.postDelayed(this, 250);
        }
    };

    // ---------------------------------------------------------------- ciclo de vida

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Ui.init(this);
        playback = Playback.get(this);
        store = Store.get(this);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        build();
        setContentView(root);
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @SuppressWarnings("deprecation")
            public WindowInsets onApplyWindowInsets(View v, WindowInsets in) {
                insetTop = in.getSystemWindowInsetTop();
                insetBottom = in.getSystemWindowInsetBottom();
                home.setPadding(0, insetTop, 0, 0);
                detailHost.setPadding(0, insetTop, 0, 0);
                searchBar.setPadding(Ui.dp(12), insetTop + Ui.dp(8), Ui.dp(12), Ui.dp(8));
                searchList.setPadding(0, insetTop + Ui.dp(72), 0, Ui.dp(90));
                now.setPadding(0, insetTop, 0, insetBottom + Ui.dp(12));
                return in;
            }
        });
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        getContentResolver().registerContentObserver(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, observer);
    }

    @Override protected void onStart() {
        super.onStart();
        visible = true;
        playback.addListener(this);
        if (hasAudio()) {
            if (!library.loaded || dirty) loadLibrary(); else refreshAll();
        }
        updatePermission();
        onPlayback();
        handler.post(ticker);
    }

    @Override protected void onStop() {
        visible = false;
        handler.removeCallbacks(ticker);
        playback.removeListener(this);
        playback.save();
        super.onStop();
    }

    @Override protected void onDestroy() {
        getContentResolver().unregisterContentObserver(observer);
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (Sheet.closeTop(overlay)) return;
        if (now.lyricsMode && progress > 0) setLyricsMode(false);
        else if (progress > 0) expand(false);
        else if (searchBar.getVisibility() == View.VISIBLE) closeSearch();
        else if (detailHost.getChildCount() > 0) closeDetail();
        else if (pager.page() > 0) pager.go(0);
        else moveTaskToBack(true);
    }

    // ---------------------------------------------------------------- permisos (solo al usarlos)

    private String audioPermission() {
        return Build.VERSION.SDK_INT >= 33 ? "android.permission.READ_MEDIA_AUDIO" : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    private boolean hasAudio() {
        return Build.VERSION.SDK_INT < 23 || checkSelfPermission(audioPermission()) == PackageManager.PERMISSION_GRANTED;
    }

    private void askAudio() {
        if (Build.VERSION.SDK_INT < 23) return;
        // Si Android ya no muestra el diálogo, se lleva al usuario a los ajustes de la app.
        if (store.prefs().getBoolean("askedAudio", false) && !shouldShowRequestPermissionRationale(audioPermission())
                && requestedAudio) {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
            return;
        }
        requestedAudio = true;
        store.prefs().edit().putBoolean("askedAudio", true).apply();
        requestPermissions(new String[]{audioPermission()}, REQ_AUDIO);
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        if (code != REQ_AUDIO) return;
        updatePermission();
        if (hasAudio()) loadLibrary();
    }

    private void updatePermission() {
        boolean granted = hasAudio();
        permission.setVisibility(granted ? View.GONE : View.VISIBLE);
        pager.setVisibility(granted ? View.VISIBLE : View.INVISIBLE);
        tabsScroll.setVisibility(granted ? View.VISIBLE : View.GONE);
    }

    private void askNotificationsOnce() {
        if (Build.VERSION.SDK_INT < 33 || !visible || store.prefs().getBoolean("askedNotifications", false)) return;
        store.prefs().edit().putBoolean("askedNotifications", true).apply();
        requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIFICATIONS);
    }

    // ---------------------------------------------------------------- construcción

    private void build() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);

        home = new LinearLayout(this);
        home.setOrientation(LinearLayout.VERTICAL);
        header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Ui.dp(20), Ui.dp(10), Ui.dp(10), Ui.dp(8));
        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.VERTICAL);
        brand.addView(Ui.text(this, "MASTER", 30, Ui.INK, Ui.display));
        count = Ui.text(this, "Tu música", 13, Ui.MUTED, Ui.body);
        count.setPadding(0, Ui.dp(3), 0, 0);
        brand.addView(count);
        header.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        header.addView(Ui.press(Ui.icon(this, R.drawable.ic_search, Ui.INK, 48, 24, "Buscar"),
                new View.OnClickListener() { public void onClick(View v) { openSearch(); } }));
        header.addView(Ui.press(Ui.icon(this, R.drawable.ic_setting, Ui.INK, 48, 24, "Ajustes"),
                new View.OnClickListener() { public void onClick(View v) { settings(); } }));
        home.addView(header);

        tabsScroll = new HorizontalScrollView(this);
        tabsScroll.setHorizontalScrollBarEnabled(false);
        FrameLayout tabsFrame = new FrameLayout(this);
        tabsFrame.setPadding(Ui.dp(14), 0, Ui.dp(14), 0);
        tabPill = new View(this);
        tabPill.setBackground(Ui.round(Ui.ACCENT, 20));
        tabsFrame.addView(tabPill, new FrameLayout.LayoutParams(0, Ui.dp(40)));
        tabsRow = new LinearLayout(this);
        for (int i = 0; i < TABS.length; i++) {
            final int page = i;
            TextView t = Ui.line(this, TABS[i], 14, Ui.MUTED, Ui.semi);
            t.setGravity(Gravity.CENTER);
            t.setPadding(Ui.dp(17), 0, Ui.dp(17), 0);
            tabsRow.addView(Ui.press(t, new View.OnClickListener() { public void onClick(View v) { pager.go(page); } }),
                    new LinearLayout.LayoutParams(-2, Ui.dp(40)));
        }
        tabsFrame.addView(tabsRow, new FrameLayout.LayoutParams(-2, -2));
        tabsScroll.addView(tabsFrame);
        home.addView(tabsScroll);

        FrameLayout content = new FrameLayout(this);
        pager = new Pager(this);
        for (int i = 0; i < TABS.length; i++) {
            pages[i] = new Adapter();
            lists[i] = list(pages[i]);
            pager.addView(lists[i]);
        }
        pager.listener = new Pager.Listener() {
            public void onScroll(float p) { moveTabs(p); }
            public void onPage(int p) {
                View t = tabsRow.getChildAt(p);
                tabsScroll.smoothScrollTo(t.getLeft() - Ui.dp(60), 0);
            }
        };
        tabsRow.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                handler.post(new Runnable() { public void run() { moveTabs(pager.page()); } });
            }
        });
        content.addView(pager);

        permission = new LinearLayout(this);
        permission.setOrientation(LinearLayout.VERTICAL);
        permission.setGravity(Gravity.CENTER);
        permission.setPadding(Ui.dp(36), 0, Ui.dp(36), Ui.dp(48));
        ArtView art = new ArtView(this);
        art.radius = 48;
        permission.addView(art, new LinearLayout.LayoutParams(Ui.dp(168), Ui.dp(168)));
        TextView h = Ui.text(this, "Tu música, aquí", 27, Ui.INK, Ui.display);
        h.setPadding(0, Ui.dp(28), 0, Ui.dp(10));
        permission.addView(h);
        TextView p = Ui.text(this, "Para mostrar tus canciones y sus carátulas necesito permiso para leer el audio de tu teléfono.",
                15, Ui.MUTED, Ui.body);
        p.setGravity(Gravity.CENTER);
        p.setLineSpacing(0, 1.35f);
        permission.addView(p);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, Ui.dp(52));
        bp.topMargin = Ui.dp(26);
        permission.addView(Ui.pill(this, "Permitir acceso a mi música", 0, true,
                new View.OnClickListener() { public void onClick(View v) { askAudio(); } }), bp);
        content.addView(permission);
        home.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(home);

        detailHost = new FrameLayout(this);
        detailHost.setVisibility(View.GONE);
        detailHost.setBackgroundColor(Ui.BG);
        detailHost.setClickable(true);
        root.addView(detailHost);

        buildSearch();
        buildMini();

        now = new NowPlaying(this, playback);
        now.setVisibility(View.INVISIBLE);
        root.addView(now);
        hero = new Hero();
        root.addView(hero);
        wireNowPlaying();

        overlay = new FrameLayout(this);
        root.addView(overlay);
        toast = Ui.text(this, "", 14, Ui.BG, Ui.semi);
        toast.setBackground(Ui.round(Ui.INK, 22));
        toast.setPadding(Ui.dp(20), Ui.dp(13), Ui.dp(20), Ui.dp(13));
        toast.setGravity(Gravity.CENTER);
        toast.setAlpha(0);
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        tp.setMargins(Ui.dp(24), 0, Ui.dp(24), Ui.dp(100));
        root.addView(toast, tp);
    }

    private void moveTabs(float p) {
        int a = (int) Math.floor(p), b = Math.min(TABS.length - 1, a + 1);
        float f = p - a;
        View x = tabsRow.getChildAt(a), y = tabsRow.getChildAt(b);
        if (x.getWidth() == 0) return;
        ViewGroup.LayoutParams lp = tabPill.getLayoutParams();
        int width = Math.round(x.getWidth() + (y.getWidth() - x.getWidth()) * f);
        if (lp.width != width || tabPill.getWidth() != width) {
            lp.width = width;
            tabPill.setLayoutParams(lp);
        }
        tabPill.setTranslationX(x.getLeft() + (y.getLeft() - x.getLeft()) * f);
        for (int i = 0; i < TABS.length; i++)
            ((TextView) tabsRow.getChildAt(i)).setTextColor(Ui.mix(Ui.MUTED, Ui.ON_ACCENT, Math.max(0, 1 - Math.abs(i - p))));
    }

    private ListView list(final Adapter adapter) {
        final ListView l = new ListView(this);
        l.setDivider(null);
        l.setSelector(new android.graphics.drawable.ColorDrawable(0));
        l.setVerticalScrollBarEnabled(true);
        l.setFastScrollEnabled(true);
        l.setClipToPadding(false);
        l.setPadding(0, Ui.dp(8), 0, Ui.dp(92));
        l.setCacheColorHint(0);
        l.setAdapter(adapter);
        l.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View v, int position, long id) {
                int i = position - l.getHeaderViewsCount();
                if (v instanceof Row && ((Row) v).consumeMore()) return;
                if (i >= 0 && i < adapter.items.size()) adapter.click(i);
            }
        });
        l.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            public boolean onItemLongClick(AdapterView<?> parent, View v, int position, long id) {
                int i = position - l.getHeaderViewsCount();
                if (i < 0 || i >= adapter.items.size() || adapter.items.get(i).menu == null) return false;
                adapter.items.get(i).menu.run();
                return true;
            }
        });
        return l;
    }

    private final class Adapter extends BaseAdapter {
        List<Item> items = new ArrayList<Item>();
        List<Track> tracks = new ArrayList<Track>();

        void set(List<Item> list) {
            items = list;
            tracks = new ArrayList<Track>();
            for (Item i : list) if (i.track != null) tracks.add(i.track);
            notifyDataSetChanged();
        }

        void click(int position) {
            Item item = items.get(position);
            if (item.track == null) { item.open.run(); return; }
            int at = 0;
            for (int i = 0; i < position; i++) if (items.get(i).track != null) at++;
            hideKeyboard();
            playback.play(tracks, at);
        }

        public int getCount() { return items.size(); }
        public Object getItem(int i) { return items.get(i); }
        public long getItemId(int i) { return i; }

        public View getView(int position, View recycled, ViewGroup parent) {
            Row row = recycled instanceof Row ? (Row) recycled : new Row(MainActivity.this);
            final Item i = items.get(position);
            Track cur = playback.current();
            boolean current = i.track != null && cur != null && cur.id == i.track.id;
            row.bind(i.title, i.subtitle, i.track != null ? i.track : i.cover, i.icon, i.end, current,
                    playback.isPlaying(), i.menu == null ? null : new Row.OnMore() {
                        public void onMore() { i.menu.run(); }
                    });
            return row;
        }
    }

    // ---------------------------------------------------------------- contenido

    private void loadLibrary() {
        if (!library.loaded) count.setText("Leyendo tu música…");
        library.load(this, new Library.Callback() {
            public void onLoaded() {
                playback.restore();
                refreshAll();
            }
        });
    }

    private Item song(final Track t) {
        Item i = new Item();
        i.track = t;
        i.title = t.title;
        i.subtitle = t.artistLabel();
        i.end = Text.time(t.duration);
        i.menu = new Runnable() { public void run() { trackMenu(t); } };
        return i;
    }

    private List<Item> songs(List<Track> tracks) {
        List<Item> out = new ArrayList<Item>(tracks.size());
        for (Track t : tracks) out.add(song(t));
        return out;
    }

    private static String plural(int n) { return n == 1 ? "1 canción" : n + " canciones"; }

    private List<Item> groups(List<Library.Group> groups, final int icon, boolean showSub) {
        List<Item> out = new ArrayList<Item>(groups.size());
        for (final Library.Group g : groups) {
            Item i = new Item();
            i.title = g.title;
            i.subtitle = showSub && g.subtitle.length() > 0 ? g.subtitle + "  ·  " + plural(g.tracks.size()) : plural(g.tracks.size());
            i.icon = icon;
            i.cover = icon == 0 ? g.tracks.get(0) : null;
            i.open = new Runnable() {
                public void run() { openDetail(g.title, new Source() { public List<Track> tracks() { return g.tracks; } }, null); }
            };
            out.add(i);
        }
        return out;
    }

    private interface Source { List<Track> tracks(); }

    private Item collection(final String title, int icon, final Source source, final Runnable menu) {
        Item i = new Item();
        i.title = title;
        i.subtitle = plural(source.tracks().size());
        i.icon = icon;
        i.menu = menu;
        i.open = new Runnable() { public void run() { openDetail(title, source, menu); } };
        return i;
    }

    private void refreshAll() {
        if (!library.loaded) return;
        count.setText(library.tracks.isEmpty() ? "No hay música en este teléfono todavía" : plural(library.tracks.size()));

        List<Item> all = songs(library.tracks);
        if (!all.isEmpty()) {
            Item shuffle = new Item();
            shuffle.title = "Reproducir en aleatorio";
            shuffle.subtitle = "Toda tu biblioteca";
            shuffle.icon = R.drawable.ic_shuffle;
            shuffle.open = new Runnable() { public void run() { playback.shuffleAll(library.tracks); } };
            all.add(0, shuffle);
        }
        pages[0].set(all);
        pages[1].set(groups(library.albums, 0, true));
        pages[2].set(groups(library.artists, R.drawable.ic_user, false));

        List<Item> mine = new ArrayList<Item>();
        Item create = new Item();
        create.title = "Nueva lista";
        create.subtitle = "Crea tu propia selección";
        create.icon = R.drawable.ic_plus;
        create.open = new Runnable() { public void run() { newPlaylist(null); } };
        mine.add(create);
        mine.add(collection("Favoritas", R.drawable.ic_heart, new Source() {
            public List<Track> tracks() { return library.resolve(store.favorites()); }
        }, null));
        mine.add(collection("Añadidas recientemente", R.drawable.ic_timer, new Source() {
            public List<Track> tracks() {
                List<Track> t = new ArrayList<Track>(library.tracks);
                Collections.sort(t, new Comparator<Track>() {
                    public int compare(Track a, Track b) { return a.added > b.added ? -1 : a.added < b.added ? 1 : 0; }
                });
                return t.subList(0, Math.min(100, t.size()));
            }
        }, null));
        for (final String name : store.playlists.keySet())
            mine.add(collection(name, R.drawable.ic_queue, new Source() {
                public List<Track> tracks() {
                    List<Long> ids = store.playlists.get(name);
                    return ids == null ? new ArrayList<Track>() : library.resolve(ids);
                }
            }, new Runnable() { public void run() { playlistMenu(name); } }));
        pages[3].set(mine);
        pages[4].set(groups(library.folders, R.drawable.ic_folder, false));
        if (detailReload != null) detailReload.run();
        if (searchBar.getVisibility() == View.VISIBLE) filter(searchInput.getText().toString());
        onPlayback();
    }

    // ---------------------------------------------------------------- detalle y búsqueda

    private void openDetail(final String title, final Source source, final Runnable menu) {
        hideKeyboard();
        if (searchBar.getVisibility() == View.VISIBLE) closeSearch();
        detailHost.removeAllViews();
        detail = new Adapter();
        final ListView l = list(detail);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setGravity(Gravity.CENTER_HORIZONTAL);
        head.setPadding(Ui.dp(20), 0, Ui.dp(20), Ui.dp(14));
        final ArtView art = new ArtView(this);
        art.radius = 28;
        head.addView(art, new LinearLayout.LayoutParams(Ui.dp(190), Ui.dp(190)));
        TextView name = Ui.text(this, title, 26, Ui.INK, Ui.display);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, Ui.dp(18), 0, Ui.dp(6));
        head.addView(name);
        final TextView sub = Ui.text(this, "", 14, Ui.MUTED, Ui.body);
        head.addView(sub);
        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER);
        actions.setPadding(0, Ui.dp(18), 0, 0);
        actions.addView(Ui.pill(this, "Reproducir", R.drawable.ic_play, true, new View.OnClickListener() {
            public void onClick(View v) {
                if (detail.tracks.isEmpty()) return;
                playback.setShuffle(false);
                playback.play(detail.tracks, 0);
            }
        }));
        View gap = new View(this);
        actions.addView(gap, new LinearLayout.LayoutParams(Ui.dp(10), 1));
        actions.addView(Ui.pill(this, "Aleatorio", R.drawable.ic_shuffle, false, new View.OnClickListener() {
            public void onClick(View v) { playback.shuffleAll(detail.tracks); }
        }));
        head.addView(actions);
        l.addHeaderView(head, null, false);
        l.setAdapter(detail);
        l.setFastScrollEnabled(false);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        LinearLayout top = new LinearLayout(this);
        top.setPadding(Ui.dp(8), Ui.dp(6), Ui.dp(8), 0);
        top.addView(Ui.press(Ui.icon(this, R.drawable.ic_back, Ui.INK, 48, 24, "Atrás"),
                new View.OnClickListener() { public void onClick(View v) { closeDetail(); } }));
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        if (menu != null) top.addView(Ui.press(Ui.icon(this, R.drawable.ic_more, Ui.INK, 48, 24, "Opciones"),
                new View.OnClickListener() { public void onClick(View v) { menu.run(); } }));
        column.addView(top);
        column.addView(l, new LinearLayout.LayoutParams(-1, 0, 1));
        detailHost.addView(column);
        detailReload = new Runnable() {
            public void run() {
                List<Track> t = source.tracks();
                detail.set(songs(t));
                art.show(t.isEmpty() ? null : t.get(0), Art.LARGE);
                long ms = 0;
                for (Track x : t) ms += x.duration;
                sub.setText(plural(t.size()) + "  ·  " + Text.time(ms));
            }
        };
        detailReload.run();
        detailHost.animate().cancel();
        detailHost.setVisibility(View.VISIBLE);
        detailHost.setTranslationX(root.getWidth() * 0.35f);
        detailHost.setAlpha(0);
        detailHost.animate().translationX(0).alpha(1).setDuration(380).setInterpolator(Ui.EASE).withLayer().withEndAction(null);
    }

    private void closeDetail() {
        detailReload = null;
        detailHost.animate().translationX(root.getWidth() * 0.35f).alpha(0).setDuration(220).setInterpolator(Ui.EASE)
                .withLayer().withEndAction(new Runnable() {
            public void run() {
                detailHost.removeAllViews();
                detailHost.setVisibility(View.GONE);
                detail = null;
            }
        });
    }

    private void buildSearch() {
        search = new Adapter();
        searchList = list(search);
        searchList.setBackgroundColor(Ui.BG);
        searchList.setVisibility(View.GONE);
        searchList.setOnScrollListener(new AbsListView.OnScrollListener() {
            public void onScrollStateChanged(AbsListView v, int s) { if (s == SCROLL_STATE_TOUCH_SCROLL) hideKeyboard(); }
            public void onScroll(AbsListView v, int a, int b, int c) {}
        });
        root.addView(searchList);
        searchBar = new LinearLayout(this);
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        searchBar.setVisibility(View.GONE);
        searchBar.setBackgroundColor(Ui.BG);
        searchBar.addView(Ui.press(Ui.icon(this, R.drawable.ic_back, Ui.INK, 48, 24, "Cerrar búsqueda"),
                new View.OnClickListener() { public void onClick(View v) { closeSearch(); } }));
        searchInput = new EditText(this);
        searchInput.setHint("Canción, artista o álbum");
        searchInput.setSingleLine(true);
        searchInput.setTypeface(Ui.body);
        searchInput.setTextSize(16);
        searchInput.setTextColor(Ui.INK);
        searchInput.setHintTextColor(Ui.MUTED);
        searchInput.setBackground(Ui.round(Ui.SURFACE_2, 24));
        searchInput.setPadding(Ui.dp(18), Ui.dp(12), Ui.dp(18), Ui.dp(12));
        searchInput.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) { filter(s.toString()); }
            public void afterTextChanged(Editable e) {}
        });
        searchBar.addView(searchInput, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(searchBar, new FrameLayout.LayoutParams(-1, -2));
    }

    private void filter(String query) {
        String[] words = Text.normalize(query).split(" ");
        List<Item> out = new ArrayList<Item>();
        for (Track t : library.tracks) {
            boolean match = true;
            for (String w : words) if (!t.key.contains(w)) { match = false; break; }
            if (match) out.add(song(t));
        }
        search.set(out);
    }

    private void openSearch() {
        if (!hasAudio()) { askAudio(); return; }
        searchInput.setText("");
        filter("");
        for (View v : new View[]{searchList, searchBar}) {
            v.animate().cancel();
            v.setVisibility(View.VISIBLE);
            v.setAlpha(0);
            v.animate().alpha(1).setDuration(220).withEndAction(null);
        }
        searchInput.requestFocus();
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(searchInput, 0);
    }

    private void closeSearch() {
        hideKeyboard();
        searchBar.setVisibility(View.GONE);
        searchList.setVisibility(View.GONE);
    }

    private void hideKeyboard() {
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(root.getWindowToken(), 0);
    }

    // ---------------------------------------------------------------- mini reproductor y transición

    private void buildMini() {
        mini = new LinearLayout(this) {
            private float downY, startY;
            private boolean dragging;
            private VelocityTracker velocity;

            @Override public boolean onInterceptTouchEvent(MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { downY = e.getRawY(); dragging = false; }
                else if (e.getActionMasked() == MotionEvent.ACTION_MOVE
                        && downY - e.getRawY() > ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
                    dragging = true;
                    startY = e.getRawY();
                    velocity = VelocityTracker.obtain();
                    dragStart();
                }
                return dragging;
            }

            @Override public boolean onTouchEvent(MotionEvent e) {
                int a = e.getActionMasked();
                if (!dragging) {
                    if (a == MotionEvent.ACTION_DOWN) downY = e.getRawY();
                    else if (a == MotionEvent.ACTION_UP) performClick();
                    else onInterceptTouchEvent(e);
                    return true;
                }
                velocity.addMovement(e);
                if (a == MotionEvent.ACTION_MOVE) drag((startY - e.getRawY()) / Math.max(1, root.getHeight()));
                else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                    velocity.computeCurrentVelocity(1000);
                    dragging = false;
                    expand(progress > 0.25f || velocity.getYVelocity() < -Ui.dp(500));
                    velocity.recycle();
                }
                return true;
            }
        };
        mini.setOrientation(LinearLayout.VERTICAL);
        mini.setBackground(Ui.round(Ui.SURFACE_2, 24));
        mini.setClipToOutline(true);
        mini.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { expand(true); } });
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(10), Ui.dp(9), Ui.dp(6), Ui.dp(7));
        miniArt = new ArtView(this);
        miniArt.radius = 16;
        row.addView(miniArt, new LinearLayout.LayoutParams(Ui.dp(50), Ui.dp(50)));
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(Ui.dp(12), 0, Ui.dp(8), 0);
        miniTitle = Ui.line(this, "", 15, Ui.INK, Ui.semi);
        miniArtist = Ui.line(this, "", 13, Ui.MUTED, Ui.body);
        miniArtist.setPadding(0, Ui.dp(4), 0, 0);
        column.addView(miniTitle);
        column.addView(miniArtist);
        row.addView(column, new LinearLayout.LayoutParams(0, -2, 1));
        miniPlay = new PlayButton(this, false);
        row.addView(Ui.press(miniPlay, new View.OnClickListener() { public void onClick(View v) { playback.toggle(); } }),
                new LinearLayout.LayoutParams(Ui.dp(48), Ui.dp(48)));
        row.addView(Ui.press(Ui.icon(this, R.drawable.ic_next, Ui.INK, 48, 24, "Siguiente"),
                new View.OnClickListener() { public void onClick(View v) { playback.next(); } }));
        mini.addView(row);
        miniProgress = new View(this);
        miniProgress.setBackground(Ui.round(Ui.ACCENT, 2));
        miniProgress.setPivotX(0);
        miniProgress.setScaleX(0);
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-1, Ui.dp(3));
        pp.setMargins(Ui.dp(22), 0, Ui.dp(22), 0);
        mini.addView(miniProgress, pp);
        mini.setVisibility(View.GONE);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        p.setMargins(Ui.dp(10), 0, Ui.dp(10), Ui.dp(10));
        root.addView(mini, p);
    }

    /** Carátula que viaja entre el mini reproductor y la pantalla completa. */
    private final class Hero extends View {
        private final ArtView.Painter painter = new ArtView.Painter();
        private final RectF rect = new RectF();
        private final Rect from = new Rect(), to = new Rect();
        private boolean active;

        Hero() { super(MainActivity.this); }

        void capture() {
            Track t = playback.current();
            active = t != null && !now.lyricsMode && now.art.getWidth() > 0 && miniArt.getWidth() > 0;
            if (!active) return;
            painter.seed = (t.album + t.albumId).hashCode();
            painter.set(now.art.bitmap() != null ? now.art.bitmap() : miniArt.bitmap());
            miniArt.getDrawingRect(from);
            root.offsetDescendantRectToMyCoords(miniArt, from);
            now.art.getDrawingRect(to);
            root.offsetDescendantRectToMyCoords(now.art, to);
        }

        @Override protected void onDraw(Canvas c) {
            if (!active || progress <= 0 || progress >= 1) return;
            float p = progress;
            rect.set(from.left + (to.left - from.left) * p, from.top + (to.top - from.top) * p,
                    from.right + (to.right - from.right) * p, from.bottom + (to.bottom - from.bottom) * p);
            painter.draw(c, rect, Ui.dp(16 + 12 * p));
        }
    }

    void dragStart() {
        if (sheetAnimator != null) sheetAnimator.cancel();
        hideKeyboard();
        now.setVisibility(View.VISIBLE);
        hero.capture();
    }

    void drag(float p) {
        progress = Math.max(0, Math.min(1, p));
        boolean moving = progress > 0 && progress < 1;
        now.setTranslationY((1 - progress) * root.getHeight());
        now.art.setAlpha(moving && hero.active ? 0 : 1);
        miniArt.setAlpha(moving && hero.active ? 0 : 1);
        mini.setAlpha(Math.max(0, 1 - progress * 3));
        hero.invalidate();
        home.setVisibility(progress >= 1 ? View.INVISIBLE : View.VISIBLE);
        if (detailHost.getChildCount() > 0) detailHost.setVisibility(progress >= 1 ? View.INVISIBLE : View.VISIBLE);
        getWindow().getDecorView().setKeepScreenOn(now.lyricsMode && progress >= 1);
    }

    void expand(boolean open) {
        if (playback.current() == null) open = false;
        if (now.getHeight() == 0) {
            // Primera apertura: hay que medir antes de animar.
            now.setVisibility(View.VISIBLE);
            now.setTranslationY(root.getHeight());
        }
        final boolean target = open;
        now.post(new Runnable() {
            public void run() {
                if (sheetAnimator != null) sheetAnimator.cancel();
                if (progress <= 0 || progress >= 1) dragStart();
                sheetAnimator = ValueAnimator.ofFloat(progress, target ? 1 : 0).setDuration(target ? 420 : 320);
                sheetAnimator.setInterpolator(Ui.EASE);
                sheetAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                    public void onAnimationUpdate(ValueAnimator a) { drag((Float) a.getAnimatedValue()); }
                });
                sheetAnimator.addListener(new AnimatorListenerAdapter() {
                    private boolean cancelled;
                    @Override public void onAnimationCancel(Animator a) { cancelled = true; }
                    @Override public void onAnimationEnd(Animator a) {
                        if (cancelled) return;
                        drag(target ? 1 : 0);
                        if (!target) now.setVisibility(View.INVISIBLE);
                        now.wave.invalidate();
                        now.lyrics.invalidate();
                    }
                });
                sheetAnimator.start();
            }
        });
    }

    // ---------------------------------------------------------------- reproductor

    private void wireNowPlaying() {
        Ui.press(now.play, new View.OnClickListener() { public void onClick(View v) { Ui.tick(v); playback.toggle(); } });
        Ui.press(now.next, new View.OnClickListener() { public void onClick(View v) { playback.next(); } });
        Ui.press(now.previous, new View.OnClickListener() { public void onClick(View v) { playback.previous(); } });
        Ui.press(now.shuffle, new View.OnClickListener() {
            public void onClick(View v) {
                playback.setShuffle(!playback.queue.shuffle);
                toast(playback.queue.shuffle ? "Aleatorio activado" : "Aleatorio desactivado");
            }
        });
        Ui.press(now.repeat, new View.OnClickListener() {
            public void onClick(View v) {
                playback.cycleRepeat();
                toast(new String[]{"Sin repetición", "Repetir la cola", "Repetir esta canción"}[playback.queue.repeat]);
            }
        });
        Ui.press(now.heart, new View.OnClickListener() {
            public void onClick(View v) {
                Track t = playback.current();
                if (t == null) return;
                Ui.tick(v);
                store.toggleFavorite(t.id);
                refreshAll();
                now.heart.setScaleX(0.6f);
                now.heart.setScaleY(0.6f);
                now.heart.animate().scaleX(1).scaleY(1).setDuration(520).setInterpolator(Ui.SPRING);
            }
        });
        Ui.press(now.queue, new View.OnClickListener() { public void onClick(View v) { showQueue(); } });
        Ui.press(now.timer, new View.OnClickListener() { public void onClick(View v) { sleepMenu(); } });
        Ui.press(now.share, new View.OnClickListener() {
            public void onClick(View v) { if (playback.current() != null) share(playback.current()); }
        });
        Ui.press(now.more, new View.OnClickListener() {
            public void onClick(View v) { if (playback.current() != null) trackMenu(playback.current()); }
        });
        now.wave.listener = new WaveBar.Listener() {
            public void onPreview(float f) { now.elapsed.setText(Text.time((long) (f * playback.duration()))); }
            public void onSeek(float f) { playback.seek((long) (f * playback.duration())); }
        };
        now.art.onBitmap = new Runnable() {
            public void run() {
                Bitmap b = now.art.bitmap();
                if (b != null) now.tint(Art.dominant(b, Ui.ACCENT));
            }
        };
        now.art.setOnTouchListener(new View.OnTouchListener() {
            private float x, y;
            private boolean swiping;
            public boolean onTouch(View v, MotionEvent e) {
                float dx = e.getRawX() - x;
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        x = e.getRawX();
                        y = e.getRawY();
                        swiping = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (!swiping && Math.abs(dx) > Ui.dp(12) && Math.abs(dx) > Math.abs(e.getRawY() - y)) {
                            swiping = true;
                            v.getParent().requestDisallowInterceptTouchEvent(true);
                        }
                        if (swiping) {
                            v.setTranslationX(dx);
                            v.setRotation(dx / v.getWidth() * 6);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (swiping && Math.abs(dx) > v.getWidth() * 0.25f && e.getActionMasked() == MotionEvent.ACTION_UP)
                            fling(v, dx < 0);
                        else v.animate().translationX(0).rotation(0).setDuration(450).setInterpolator(Ui.SPRING).withEndAction(null);
                        return true;
                }
                return false;
            }
        });
    }

    private void fling(final View v, final boolean forward) {
        final float out = (forward ? -1 : 1) * root.getWidth();
        v.animate().translationX(out).rotation(forward ? -10 : 10).setDuration(170).setInterpolator(Ui.EASE)
                .withEndAction(new Runnable() {
            public void run() {
                if (forward) playback.next();
                else { playback.queue.previous(); playback.jump(playback.queue.index); }
                v.setTranslationX(-out * 0.6f);
                v.setRotation(forward ? 6 : -6);
                v.animate().translationX(0).rotation(0).setDuration(460).setInterpolator(Ui.SPRING).withEndAction(null);
            }
        });
    }

    @Override public void onPlayback() {
        Track t = playback.current();
        boolean playing = playback.isPlaying();
        miniPlay.set(playing, visible);
        now.play.set(playing, visible);
        if (t == null) {
            mini.setVisibility(View.GONE);
            shown = null;
            if (progress > 0) expand(false);
        } else {
            if (mini.getVisibility() != View.VISIBLE) {
                mini.setVisibility(View.VISIBLE);
                mini.setTranslationY(Ui.dp(90));
                mini.animate().translationY(0).setDuration(480).setInterpolator(Ui.SPRING);
            }
            if (shown == null || shown.id != t.id) {
                shown = t;
                miniArt.show(t, Art.THUMB);
                miniTitle.setText(t.title);
                miniArtist.setText(t.artistLabel());
                now.title.setText(t.title);
                now.artist.setText(t.artistLabel());
                now.album.setText(t.album);
                now.art.show(t, Art.LARGE);
                if (now.art.bitmap() == null) now.tint(Ui.ACCENT);
                if (now.lyricsMode) loadLyrics();
                now.title.setAlpha(0);
                now.title.setTranslationY(Ui.dp(10));
                now.title.animate().alpha(1).translationY(0).setDuration(380).setInterpolator(Ui.EASE);
            }
            now.heart.setImageResource(store.isFavorite(t.id) ? R.drawable.ic_heart_on : R.drawable.ic_heart);
            now.heart.setColorFilter(store.isFavorite(t.id) ? Ui.ACCENT : Ui.INK);
        }
        now.shuffle.setColorFilter(playback.queue.shuffle ? Ui.ACCENT : Ui.MUTED);
        now.repeat.setImageResource(playback.queue.repeat == PlayQueue.REPEAT_ONE ? R.drawable.ic_repeat_one : R.drawable.ic_repeat);
        now.repeat.setColorFilter(playback.queue.repeat == PlayQueue.REPEAT_OFF ? Ui.MUTED : Ui.ACCENT);
        for (Adapter a : pages) a.notifyDataSetChanged();
        if (detail != null) detail.notifyDataSetChanged();
        search.notifyDataSetChanged();
        if (playing) askNotificationsOnce();
        updateProgress();
        now.wave.invalidate();
        now.lyrics.invalidate();
    }

    @Override public void onPlaybackError(String message) { toast(message); }

    private void updateProgress() {
        long d = playback.duration(), p = playback.position();
        miniProgress.setScaleX(d > 0 ? Math.min(1f, (float) p / d) : 0);
        if (progress > 0 && !now.wave.dragging()) {
            now.elapsed.setText(Text.time(p));
            now.total.setText(Text.time(d));
        }
    }

    // ---------------------------------------------------------------- letras

    void setLyricsMode(boolean on) {
        now.lyricsMode = on;
        now.setLyricsStyle(on);
        final View in = on ? now.lyricsPanel : now.art, out = on ? now.art : now.lyricsPanel;
        out.animate().cancel();
        in.animate().cancel();
        in.setVisibility(View.VISIBLE);
        in.setAlpha(0);
        in.setScaleX(0.94f);
        in.setScaleY(0.94f);
        in.animate().alpha(1).scaleX(1).scaleY(1).setDuration(360).setInterpolator(Ui.EASE).withEndAction(null);
        out.animate().alpha(0).scaleX(0.94f).scaleY(0.94f).setDuration(200).withEndAction(new Runnable() {
            public void run() { out.setVisibility(out == now.art ? View.INVISIBLE : View.GONE); }
        });
        getWindow().getDecorView().setKeepScreenOn(on && progress >= 1);
        if (on) loadLyrics();
    }

    private String offsetKey(Track t) { return "offset" + t.id; }

    private void status(String message, String action, View.OnClickListener click) {
        now.lyrics.set(null);
        now.lyricsStatus.setVisibility(View.VISIBLE);
        while (now.lyricsStatus.getChildCount() > 1) now.lyricsStatus.removeViewAt(1);
        now.statusText.setText(message);
        if (action != null) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, Ui.dp(44));
            p.topMargin = Ui.dp(18);
            now.lyricsStatus.addView(Ui.pill(this, action, R.drawable.ic_search, false, click), p);
        }
    }

    private void loadLyrics() {
        final Track t = playback.current();
        if (t == null) return;
        lyricsFor = t;
        now.source.setText("");
        status("Buscando la letra…", null, null);
        final boolean online = store.prefs().getBoolean("online", true);
        LyricsRepo.find(this, t, online, new LyricsRepo.Callback() {
            public void onResult(LyricsRepo.Result r, boolean offline) {
                if (lyricsFor != t) return;
                if (r != null) { showLyrics(t, r.raw, r.source); return; }
                if (offline) status("No pude conectar para buscar la letra.\nRevisa tu internet.", "Reintentar",
                        new View.OnClickListener() { public void onClick(View v) { loadLyrics(); } });
                else status(online ? "No encontré la letra de esta canción." : "La búsqueda en internet está desactivada.",
                        "Buscar a mano", new View.OnClickListener() { public void onClick(View v) { searchLyrics(); } });
            }
        });
    }

    private void showLyrics(Track t, String raw, String source) {
        Lrc lrc = Lrc.parse(raw);
        if (lrc.lines.isEmpty()) { status("La letra está vacía.", "Buscar a mano",
                new View.OnClickListener() { public void onClick(View v) { searchLyrics(); } }); return; }
        now.lyricsStatus.setVisibility(View.GONE);
        now.lyrics.offset = store.prefs().getLong(offsetKey(t), 0);
        now.lyrics.set(lrc);
        now.source.setText(source + (lrc.synced ? " · sincronizada" : " · sin tiempos"));
    }

    void shiftLyrics(long by) {
        Track t = playback.current();
        if (t == null) return;
        now.lyrics.offset += by;
        store.prefs().edit().putLong(offsetKey(t), now.lyrics.offset).apply();
        now.lyrics.invalidate();
        // Positivo = la letra aparece antes.
        toast(now.lyrics.offset == 0 ? "Letra sin ajuste" : "Letra " + Math.abs(now.lyrics.offset) / 1000f + " s "
                + (now.lyrics.offset > 0 ? "adelantada" : "retrasada"));
    }

    void lyricsOptions() {
        final Track t = playback.current();
        if (t == null) return;
        sheet("Letra", false)
                .item(R.drawable.ic_search, "Buscar otra en internet", new Runnable() { public void run() { searchLyrics(); } })
                .item(R.drawable.ic_upload, "Cargar archivo .lrc o .txt", new Runnable() {
                    public void run() {
                        importFor = t;
                        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                        try { startActivityForResult(i, REQ_LRC); } catch (Exception e) { toast("No hay selector de archivos"); }
                    }
                })
                .item(R.drawable.ic_delete, "Olvidar la letra guardada", new Runnable() {
                    public void run() {
                        LyricsRepo.forget(MainActivity.this, t);
                        store.prefs().edit().remove(offsetKey(t)).apply();
                        loadLyrics();
                    }
                }).show();
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (code != REQ_LRC || result != RESULT_OK || data == null || importFor == null) return;
        try {
            byte[] bytes = LyricsRepo.read(getContentResolver().openInputStream(data.getData()));
            String raw = new String(bytes, "UTF-8");
            if (raw.indexOf('�') >= 0) raw = new String(bytes, "ISO-8859-1");
            LyricsRepo.save(this, importFor, raw, "Tu archivo");
            if (now.lyricsMode) loadLyrics();
        } catch (Exception e) {
            toast("No pude leer ese archivo");
        }
    }

    private void searchLyrics() {
        final Track t = playback.current();
        if (t == null) return;
        String[] q = Text.query(t.title, t.artist);
        final Sheet s = sheet("Buscar letra", true);
        final EditText input = s.input("Título y artista", (q[1] + " " + q[0]).trim());
        final LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        final Runnable run = new Runnable() {
            public void run() {
                String query = input.getText().toString().trim();
                if (query.length() == 0) return;
                hideKeyboard();
                results.removeAllViews();
                results.addView(Ui.text(MainActivity.this, "Buscando…", 14, Ui.MUTED, Ui.body));
                LyricsRepo.search(query, new LyricsRepo.SearchCallback() {
                    public void onResults(List<LyricsRepo.Candidate> found, boolean offline) {
                        results.removeAllViews();
                        if (found.isEmpty()) {
                            results.addView(Ui.text(MainActivity.this, offline ? "Sin conexión" : "Sin resultados",
                                    14, Ui.MUTED, Ui.body));
                            return;
                        }
                        for (int i = 0; i < Math.min(15, found.size()); i++) {
                            final LyricsRepo.Candidate c = found.get(i);
                            LinearLayout row = new LinearLayout(MainActivity.this);
                            row.setOrientation(LinearLayout.VERTICAL);
                            row.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
                            row.setBackground(Ui.ripple(0, 18));
                            row.addView(Ui.line(MainActivity.this, c.title, 15, Ui.INK, Ui.semi));
                            TextView d = Ui.line(MainActivity.this, c.artist + "  ·  " + Text.time(c.seconds * 1000L) + "  ·  "
                                    + (c.synced.length() > 0 ? "Sincronizada" : "Solo texto"), 13, Ui.MUTED, Ui.body);
                            d.setPadding(0, Ui.dp(4), 0, 0);
                            row.addView(d);
                            results.addView(Ui.press(row, new View.OnClickListener() {
                                public void onClick(View v) {
                                    LyricsRepo.save(MainActivity.this, t, c.raw(), "LRCLIB");
                                    s.close();
                                    if (now.lyricsMode) loadLyrics();
                                }
                            }));
                        }
                    }
                });
            }
        };
        s.add(Ui.pill(this, "Buscar", R.drawable.ic_search, true,
                new View.OnClickListener() { public void onClick(View v) { run.run(); } }), 10);
        s.add(results, 10);
        s.show();
    }

    // ---------------------------------------------------------------- menús

    private Sheet sheet(String title, boolean top) { return new Sheet(overlay, title, top, insetTop); }

    private void toast(String message) {
        toast.setText(message);
        toast.animate().cancel();
        toast.setTranslationY(Ui.dp(14));
        toast.animate().alpha(1).translationY(0).setDuration(240).setInterpolator(Ui.EASE).withEndAction(new Runnable() {
            public void run() { toast.animate().alpha(0).setStartDelay(1700).setDuration(260).withEndAction(null); }
        }).setStartDelay(0);
    }

    private Library.Group find(List<Library.Group> groups, Track t) {
        for (Library.Group g : groups) for (Track x : g.tracks) if (x.id == t.id) return g;
        return null;
    }

    private void goTo(final Library.Group g) {
        if (g == null) return;
        if (progress > 0) expand(false);
        openDetail(g.title, new Source() { public List<Track> tracks() { return g.tracks; } }, null);
    }

    private void trackMenu(final Track t) {
        hideKeyboard();
        final boolean favorite = store.isFavorite(t.id);
        sheet(t.title, false)
                .item(R.drawable.ic_next, "Reproducir a continuación", new Runnable() {
                    public void run() { playback.playNext(t); toast("Sonará a continuación"); }
                })
                .item(R.drawable.ic_queue, "Añadir a la cola", new Runnable() {
                    public void run() { playback.enqueue(t); toast("Añadida a la cola"); }
                })
                .item(favorite ? R.drawable.ic_heart_on : R.drawable.ic_heart, favorite ? "Quitar de favoritas" : "Añadir a favoritas",
                        new Runnable() { public void run() { store.toggleFavorite(t.id); refreshAll(); } })
                .item(R.drawable.ic_plus, "Añadir a una lista", new Runnable() { public void run() { addToPlaylist(t); } })
                .item(R.drawable.ic_album, "Ir al álbum", new Runnable() { public void run() { goTo(find(library.albums, t)); } })
                .item(R.drawable.ic_user, "Ir al artista", new Runnable() { public void run() { goTo(find(library.artists, t)); } })
                .item(R.drawable.ic_share, "Compartir", new Runnable() { public void run() { share(t); } })
                .item(R.drawable.ic_info, "Detalles del archivo", new Runnable() {
                    public void run() {
                        sheet("Detalles", false).note(t.title + "\n" + t.artistLabel() + "\n" + t.album + "\nDuración: "
                                + Text.time(t.duration) + "\n" + t.path).show();
                    }
                }).show();
    }

    private void share(Track t) {
        Intent i = new Intent(Intent.ACTION_SEND).setType("audio/*").putExtra(Intent.EXTRA_STREAM, Library.uri(t.id))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivity(Intent.createChooser(i, "Compartir canción")); }
        catch (Exception e) { toast("No se pudo compartir"); }
    }

    private void addToPlaylist(final Track t) {
        Sheet s = sheet("Añadir a lista", false);
        s.item(R.drawable.ic_plus, "Nueva lista", new Runnable() { public void run() { newPlaylist(t); } });
        for (final String name : store.playlists.keySet())
            s.item(R.drawable.ic_queue, name, new Runnable() {
                public void run() {
                    List<Long> ids = store.playlists.get(name);
                    if (ids.contains(t.id)) { toast("Ya estaba en la lista"); return; }
                    ids.add(t.id);
                    store.savePlaylists();
                    refreshAll();
                    toast("Añadida a " + name);
                }
            });
        s.show();
    }

    private void newPlaylist(final Track first) {
        final Sheet s = sheet("Nueva lista", true);
        final EditText name = s.input("Nombre de la lista", "");
        s.add(Ui.pill(this, "Crear", R.drawable.ic_plus, true, new View.OnClickListener() {
            public void onClick(View v) {
                String n = name.getText().toString().trim();
                if (n.length() == 0) return;
                if (store.playlists.containsKey(n)) { toast("Ya existe una lista con ese nombre"); return; }
                List<Long> ids = new ArrayList<Long>();
                if (first != null) ids.add(first.id);
                store.playlists.put(n, ids);
                store.savePlaylists();
                s.close();
                refreshAll();
            }
        }), 10);
        s.show();
        name.requestFocus();
    }

    private void playlistMenu(final String name) {
        Sheet s = sheet(name, false);
        s.item(R.drawable.ic_delete, "Eliminar lista", new Runnable() {
            public void run() {
                sheet("¿Eliminar \"" + name + "\"?", false).note("Tus canciones no se borran del teléfono.")
                        .item(R.drawable.ic_delete, "Sí, eliminar la lista", new Runnable() {
                            public void run() {
                                store.playlists.remove(name);
                                store.savePlaylists();
                                if (detailHost.getChildCount() > 0) closeDetail();
                                refreshAll();
                            }
                        }).show();
            }
        });
        s.item(R.drawable.ic_close, "Vaciar lista", new Runnable() {
            public void run() {
                List<Long> ids = store.playlists.get(name);
                if (ids != null) ids.clear();
                store.savePlaylists();
                refreshAll();
            }
        });
        s.show();
    }

    private void showQueue() {
        final Sheet s = sheet("A continuación", false);
        final LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        final Runnable[] fill = new Runnable[1];
        fill[0] = new Runnable() {
            public void run() {
                rows.removeAllViews();
                final int current = playback.queue.index;
                int end = Math.min(playback.queue.size(), current + 50);
                for (int i = Math.max(0, current); i < end; i++) {
                    final int at = i;
                    Track t = playback.queue.items().get(i);
                    Row row = new Row(MainActivity.this);
                    row.bind(t.title, t.artistLabel(), t, 0, "", i == current, playback.isPlaying(), null);
                    LinearLayout line = new LinearLayout(MainActivity.this);
                    line.setGravity(Gravity.CENTER_VERTICAL);
                    line.addView(row, new LinearLayout.LayoutParams(0, -2, 1));
                    row.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) { playback.jump(at); fill[0].run(); }
                    });
                    if (i != current) line.addView(Ui.press(Ui.icon(MainActivity.this, R.drawable.ic_close, Ui.MUTED, 44, 18,
                            "Quitar de la cola"), new View.OnClickListener() {
                        public void onClick(View v) { playback.removeAt(at); fill[0].run(); }
                    }));
                    rows.addView(line);
                }
            }
        };
        fill[0].run();
        s.add(rows, 0);
        s.show();
    }

    private void sleepMenu() {
        long left = playback.sleepLeft();
        Sheet s = sheet("Temporizador de apagado", false);
        if (left > 0) s.note("Se detendrá en " + Text.time(left));
        for (final int m : new int[]{15, 30, 45, 60})
            s.item(R.drawable.ic_timer, m + " minutos", new Runnable() {
                public void run() { playback.sleepIn(m); toast("La música se detendrá en " + m + " min"); }
            });
        s.item(R.drawable.ic_note, "Al terminar esta canción", playback.sleepAtEnd, new Runnable() {
            public void run() { playback.sleepIn(-1); toast("Se detendrá al terminar la canción"); }
        });
        s.item(R.drawable.ic_close, "Desactivar", new Runnable() { public void run() { playback.sleepIn(0); } });
        s.show();
    }

    private void settings() {
        final boolean hide = store.prefs().getBoolean("hideChat", true);
        final boolean online = store.prefs().getBoolean("online", true);
        int sort = store.prefs().getInt("sort", 0);
        Sheet s = sheet("Ajustes", false);
        String[] names = {"Ordenar por título", "Ordenar por recién añadidas", "Ordenar por artista"};
        for (int i = 0; i < names.length; i++) {
            final int mode = i;
            s.item(R.drawable.ic_filter, names[i], sort == i, new Runnable() {
                public void run() { store.prefs().edit().putInt("sort", mode).apply(); if (hasAudio()) loadLibrary(); }
            });
        }
        s.item(R.drawable.ic_folder, hide ? "Mostrar audios de chats y grabaciones" : "Ocultar audios de chats y grabaciones",
                new Runnable() {
            public void run() { store.prefs().edit().putBoolean("hideChat", !hide).apply(); if (hasAudio()) loadLibrary(); }
        });
        s.item(R.drawable.ic_lyrics, online ? "Letras por internet: activadas" : "Letras por internet: desactivadas", online,
                new Runnable() {
            public void run() {
                store.prefs().edit().putBoolean("online", !online).apply();
                toast(online ? "Ya no se buscarán letras en internet" : "Letras por internet activadas");
            }
        });
        s.item(R.drawable.ic_eq, "Ecualizador del teléfono", new Runnable() {
            public void run() {
                Intent i = new Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL)
                        .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, playback.audioSession())
                        .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, getPackageName());
                try { startActivityForResult(i, 0); } catch (Exception e) { toast("Este teléfono no trae ecualizador"); }
            }
        });
        s.item(R.drawable.ic_search, "Volver a leer la música", new Runnable() {
            public void run() { if (hasAudio()) { Art.clear(); loadLibrary(); } else askAudio(); }
        });
        s.note("Al buscar una letra se envían el título, artista, álbum y duración a LRCLIB o lyrics.ovh. Nada más sale de tu teléfono.\n\nIconos Iconly (MIT) · Tipografías Figtree y Bricolage Grotesque (OFL)");
        s.show();
    }
}
