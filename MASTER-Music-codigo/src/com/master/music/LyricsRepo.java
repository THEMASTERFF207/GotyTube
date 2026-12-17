package com.master.music;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Orden de búsqueda: elegida/guardada → incrustada en el archivo → LRCLIB (exacta y por búsqueda)
 * → lyrics.ovh (solo texto).
 */
public final class LyricsRepo {
    public static final class Result {
        public final String raw, source;
        Result(String raw, String source) { this.raw = raw; this.source = source; }
    }

    public static final class Candidate {
        public final String title, artist, synced, plain;
        public final int seconds;
        Candidate(JSONObject o) {
            title = text(o, "trackName"); artist = text(o, "artistName");
            synced = text(o, "syncedLyrics"); plain = text(o, "plainLyrics");
            seconds = (int) o.optDouble("duration", 0);
        }
        public String raw() { return synced.length() > 0 ? synced : plain; }
    }

    public interface Callback { void onResult(Result result, boolean offline); }
    public interface SearchCallback { void onResults(List<Candidate> results, boolean offline); }

    private static final ExecutorService POOL = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static String text(JSONObject o, String key) {
        return o.isNull(key) ? "" : o.optString(key, "").trim();
    }

    private static File file(Context c, Track t) {
        File dir = new File(c.getFilesDir(), "lyrics");
        dir.mkdirs();
        return new File(dir, t.id + "_" + Integer.toHexString((t.title + "|" + t.duration).hashCode()) + ".lrc");
    }

    public static void save(Context c, Track t, String raw, String source) {
        try {
            FileOutputStream out = new FileOutputStream(file(c, t));
            out.write((source + "\n" + raw).getBytes("UTF-8"));
            out.close();
        } catch (IOException ignored) {}
    }

    public static void forget(Context c, Track t) { file(c, t).delete(); }

    private static Result cached(Context c, Track t) {
        try {
            File f = file(c, t);
            if (!f.exists()) return null;
            String all = new String(read(new FileInputStream(f)), "UTF-8");
            int nl = all.indexOf('\n');
            return nl < 0 ? null : new Result(all.substring(nl + 1), all.substring(0, nl));
        } catch (IOException e) {
            return null;
        }
    }

    public static void find(Context context, final Track t, final boolean online, final Callback callback) {
        final Context c = context.getApplicationContext();
        POOL.execute(new Runnable() {
            public void run() {
                Result found = cached(c, t);
                boolean offline = false;
                if (found == null) {
                    String embedded = null;
                    try {
                        InputStream in = c.getContentResolver().openInputStream(Library.uri(t.id));
                        if (in != null) { embedded = Tags.lyrics(in); in.close(); }
                    } catch (Exception ignored) {}
                    if (embedded != null && Lrc.parse(embedded).synced) found = new Result(embedded, "Incluida en el archivo");
                    if (found == null && online) {
                        try {
                            Result web = fetch(t);
                            if (web != null && (Lrc.parse(web.raw).synced || embedded == null)) {
                                found = web;
                                save(c, t, web.raw, web.source);
                            }
                        } catch (Exception e) {
                            offline = true;
                        }
                    }
                    if (found == null && embedded != null) found = new Result(embedded, "Incluida en el archivo");
                }
                final Result result = found;
                final boolean off = offline;
                MAIN.post(new Runnable() { public void run() { callback.onResult(result, off); } });
            }
        });
    }

    private static Result fetch(Track t) throws Exception {
        String[] q = Text.query(t.title, t.artist);
        String artist = q[0], title = q[1];
        if (title.length() == 0) return null;
        int seconds = (int) (t.duration / 1000);
        String plain = null;
        if (artist.length() > 0 && seconds > 0) {
            String url = "https://lrclib.net/api/get?artist_name=" + Uri.encode(artist) + "&track_name=" + Uri.encode(title)
                    + "&duration=" + seconds;
            if (!t.album.equals("Álbum desconocido")) url += "&album_name=" + Uri.encode(t.album);
            String body = http(url);
            if (body != null) {
                Candidate c = new Candidate(new JSONObject(body));
                if (c.synced.length() > 0) return new Result(c.synced, "LRCLIB");
                if (c.plain.length() > 0) plain = c.plain;
            }
        }
        Candidate best = null;
        int bestDiff = Integer.MAX_VALUE;
        for (Candidate c : lrclib("track_name=" + Uri.encode(title) + (artist.length() > 0 ? "&artist_name=" + Uri.encode(artist) : ""))) {
            // Solo se acepta si título y artista coinciden: mejor sin letra que con la letra de otra canción.
            if (!Text.similar(c.title, title) || artist.length() > 0 && !Text.similar(c.artist, artist)) continue;
            int diff = seconds > 0 && c.seconds > 0 ? Math.abs(c.seconds - seconds) : 1000;
            if (c.synced.length() > 0 && diff <= 4 && diff < bestDiff) { best = c; bestDiff = diff; }
            if (plain == null && c.plain.length() > 0 && (artist.length() > 0 || diff <= 4)) plain = c.plain;
        }
        if (best != null) return new Result(best.synced, "LRCLIB");
        if (plain != null) return new Result(plain, "LRCLIB");
        if (artist.length() > 0) {
            try {
                String body = http("https://api.lyrics.ovh/v1/" + Uri.encode(artist) + "/" + Uri.encode(title));
                if (body != null) {
                    String s = text(new JSONObject(body), "lyrics");
                    if (s.length() > 0) return new Result(s, "lyrics.ovh");
                }
            } catch (Exception ignored) {
                // Fuente de respaldo: si no responde, simplemente no hay letra.
            }
        }
        return null;
    }

    private static List<Candidate> lrclib(String params) throws Exception {
        List<Candidate> out = new ArrayList<Candidate>();
        String body = http("https://lrclib.net/api/search?" + params);
        if (body == null) return out;
        JSONArray a = new JSONArray(body);
        for (int i = 0; i < a.length(); i++) {
            Candidate c = new Candidate(a.getJSONObject(i));
            if (c.raw().length() > 0) out.add(c);
        }
        return out;
    }

    public static void search(final String query, final SearchCallback callback) {
        POOL.execute(new Runnable() {
            public void run() {
                List<Candidate> found = new ArrayList<Candidate>();
                boolean offline = false;
                try { found = lrclib("q=" + Uri.encode(query)); } catch (Exception e) { offline = true; }
                final List<Candidate> list = found;
                final boolean off = offline;
                MAIN.post(new Runnable() { public void run() { callback.onResults(list, off); } });
            }
        });
    }

    /** null = no encontrada (404); excepción = sin conexión o fallo del servidor. */
    private static String http(String url) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(8000);
        h.setReadTimeout(12000);
        h.setRequestProperty("User-Agent", "MASTER Music/1.0 (Android)");
        try {
            int code = h.getResponseCode();
            if (code == 404 || code == 400) return null;
            if (code != 200) throw new IOException("HTTP " + code);
            return new String(read(h.getInputStream()), "UTF-8");
        } finally {
            h.disconnect();
        }
    }

    public static byte[] read(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) {
                out.write(b, 0, n);
                if (out.size() > 2000000) throw new IOException("Demasiado grande");
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }
}
