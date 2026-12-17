package com.master.music;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** La música del dispositivo, leída del índice del sistema (MediaStore). */
public final class Library {
    public static final class Group {
        public final String title, subtitle;
        public final List<Track> tracks = new ArrayList<Track>();
        Group(String title, String subtitle) { this.title = title; this.subtitle = subtitle; }
    }

    public interface Callback { void onLoaded(); }

    public static final Library INSTANCE = new Library();
    public List<Track> tracks = new ArrayList<Track>();
    public List<Group> albums = new ArrayList<Group>(), artists = new ArrayList<Group>(), folders = new ArrayList<Group>();
    public boolean loaded;
    private Map<Long, Track> byId = new HashMap<Long, Track>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private int generation;

    public static Uri uri(long id) {
        return ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id);
    }

    public Track byId(long id) { return byId.get(id); }

    public List<Track> resolve(List<Long> ids) {
        List<Track> out = new ArrayList<Track>();
        for (Long id : ids) { Track t = byId.get(id); if (t != null) out.add(t); }
        return out;
    }

    public void load(final Context context, final Callback done) {
        final Context app = context.getApplicationContext();
        final boolean hideChat = Store.get(app).prefs().getBoolean("hideChat", true);
        final int sort = Store.get(app).prefs().getInt("sort", 0);
        final int mine = ++generation;
        new Thread("library") {
            @Override public void run() {
                final List<Track> list = query(app.getContentResolver(), hideChat);
                sort(list, sort);
                final List<Group> al = group(list, 0), ar = group(list, 1), fo = group(list, 2);
                final Map<Long, Track> map = new HashMap<Long, Track>(list.size() * 2);
                for (Track t : list) map.put(t.id, t);
                main.post(new Runnable() {
                    public void run() {
                        if (mine != generation) return;
                        tracks = list; albums = al; artists = ar; folders = fo; byId = map; loaded = true;
                        done.onLoaded();
                    }
                });
            }
        }.start();
    }

    private static List<Track> query(ContentResolver cr, boolean hideChat) {
        List<Track> out = new ArrayList<Track>();
        String[] cols = {"_id", "title", "artist", "album", "album_id", "duration", "_data", "date_added", "track"};
        Cursor c = null;
        try {
            c = cr.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cols, "is_music!=0", null, null);
            while (c != null && c.moveToNext()) {
                long duration = c.getLong(5);
                String path = c.getString(6);
                if (duration > 0 && duration < 20000) continue;
                if (hideChat && path != null && (path.contains("/WhatsApp") || path.contains("/Recordings/")
                        || path.contains("/Call") && path.contains("Record"))) continue;
                out.add(new Track(c.getLong(0), clean(c.getString(1), "Sin título"), clean(c.getString(2), ""),
                        clean(c.getString(3), "Álbum desconocido"), c.getLong(4), duration, path, c.getLong(7), c.getInt(8)));
            }
        } catch (RuntimeException ignored) {
            // Permiso revocado o proveedor no disponible: biblioteca vacía.
        } finally {
            if (c != null) c.close();
        }
        return out;
    }

    private static String clean(String s, String fallback) {
        return s == null || s.trim().length() == 0 || s.equals("<unknown>") ? fallback : s.trim();
    }

    private static void sort(List<Track> list, final int mode) {
        final Collator col = Collator.getInstance();
        col.setStrength(Collator.PRIMARY);
        Collections.sort(list, new Comparator<Track>() {
            public int compare(Track a, Track b) {
                if (mode == 1) return a.added > b.added ? -1 : a.added < b.added ? 1 : 0;
                if (mode == 2) { int r = col.compare(a.artist, b.artist); if (r != 0) return r; }
                return col.compare(a.title, b.title);
            }
        });
    }

    private static List<Group> group(List<Track> list, final int by) {
        Map<String, Group> map = new LinkedHashMap<String, Group>();
        for (Track t : list) {
            String key = by == 0 ? String.valueOf(t.albumId) : by == 1 ? t.artistLabel() : t.folder;
            Group g = map.get(key);
            if (g == null) {
                String title = by == 0 ? t.album : by == 1 ? t.artistLabel() : t.folder.substring(t.folder.lastIndexOf('/') + 1);
                map.put(key, g = new Group(title.length() == 0 ? "/" : title, by == 0 ? t.artistLabel() : by == 2 ? t.folder : ""));
            }
            g.tracks.add(t);
        }
        List<Group> out = new ArrayList<Group>(map.values());
        final Collator col = Collator.getInstance();
        Collections.sort(out, new Comparator<Group>() {
            public int compare(Group a, Group b) { return col.compare(a.title, b.title); }
        });
        if (by == 0) for (Group g : out) Collections.sort(g.tracks, new Comparator<Track>() {
            public int compare(Track a, Track b) { return a.number - b.number; }
        });
        return out;
    }
}
