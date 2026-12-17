package com.master.music;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.util.LruCache;
import android.util.Size;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Carátulas: caché en memoria, decodificación al tamaño justo y fuera del hilo de interfaz. */
public final class Art {
    public static final int THUMB = 160, LARGE = 800;

    public interface Listener { void onArt(Bitmap bitmap); }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> CACHE =
            new LruCache<String, Bitmap>((int) (Runtime.getRuntime().maxMemory() / 8)) {
                @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
            };
    private static final Set<String> MISSING = Collections.synchronizedSet(new HashSet<String>());
    private static final Map<String, List<Listener>> WAITING = new HashMap<String, List<Listener>>();
    // Pila LIFO: lo último que aparece en pantalla se carga primero.
    private static final ThreadPoolExecutor POOL = new ThreadPoolExecutor(2, 2, 10, TimeUnit.SECONDS,
            new LinkedBlockingDeque<Runnable>() {
                @Override public boolean offer(Runnable r) { return offerFirst(r); }
            });
    static { POOL.allowCoreThreadTimeOut(true); }

    public static void clear() { MISSING.clear(); CACHE.evictAll(); }

    /** Devuelve la imagen si ya está en caché; si no, la carga y avisa al listener. */
    public static Bitmap load(Context context, final Track t, final int size, Listener listener) {
        final String key = t.id + ":" + size;
        Bitmap hit = CACHE.get(key);
        if (hit != null || MISSING.contains(key)) return hit;
        synchronized (WAITING) {
            List<Listener> list = WAITING.get(key);
            if (list != null) { list.add(listener); return null; }
            list = new ArrayList<Listener>(1);
            list.add(listener);
            WAITING.put(key, list);
        }
        final Context app = context.getApplicationContext();
        POOL.execute(new Runnable() {
            public void run() {
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
                final Bitmap b = decode(app, t, size);
                if (b == null) MISSING.add(key); else { b.prepareToDraw(); CACHE.put(key, b); }
                final List<Listener> waiting;
                synchronized (WAITING) { waiting = WAITING.remove(key); }
                if (b != null && waiting != null) MAIN.post(new Runnable() {
                    public void run() { for (Listener l : waiting) l.onArt(b); }
                });
            }
        });
        return null;
    }

    /** Carga síncrona (llamar fuera del hilo principal). */
    static Bitmap decode(Context c, Track t, int size) {
        ContentResolver cr = c.getContentResolver();
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                Bitmap b = (Bitmap) ContentResolver.class.getMethod("loadThumbnail", Uri.class, Size.class,
                        android.os.CancellationSignal.class).invoke(cr, Library.uri(t.id), new Size(size, size), null);
                if (b != null) return b;
            }
        } catch (Exception ignored) {
        } catch (OutOfMemoryError e) { return null; }
        MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        try {
            mmr.setDataSource(c, Library.uri(t.id));
            byte[] data = mmr.getEmbeddedPicture();
            if (data != null) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(data, 0, data.length, o);
                options(o, size);
                Bitmap b = BitmapFactory.decodeByteArray(data, 0, data.length, o);
                if (b != null) return b;
            }
        } catch (Exception ignored) {
        } catch (OutOfMemoryError e) { return null;
        } finally {
            try { mmr.release(); } catch (Exception ignored) {}
        }
        if (Build.VERSION.SDK_INT < 29) {
            Uri albumArt = ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), t.albumId);
            try {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                InputStream in = cr.openInputStream(albumArt);
                BitmapFactory.decodeStream(in, null, o);
                in.close();
                options(o, size);
                in = cr.openInputStream(albumArt);
                Bitmap b = BitmapFactory.decodeStream(in, null, o);
                in.close();
                return b;
            } catch (Exception ignored) {
            } catch (OutOfMemoryError ignored) {}
        }
        return null;
    }

    private static void options(BitmapFactory.Options o, int size) {
        int s = 1;
        while (Math.min(o.outWidth, o.outHeight) / (s * 2) >= size) s *= 2;
        o.inSampleSize = s;
        o.inJustDecodeBounds = false;
        if (size <= THUMB) o.inPreferredConfig = Bitmap.Config.RGB_565;
    }

    /** Color protagonista de una carátula: el tono con más presencia y viveza. */
    public static int dominant(Bitmap bitmap, int fallback) {
        try {
            Bitmap src = bitmap.getConfig() == null || bitmap.getConfig().name().equals("HARDWARE")
                    ? bitmap.copy(Bitmap.Config.ARGB_8888, false) : bitmap;
            Bitmap s = Bitmap.createScaledBitmap(src, 24, 24, true);
            float[] weight = new float[12];
            float[][] sum = new float[12][3];
            float[] hsv = new float[3];
            for (int y = 0; y < 24; y++) for (int x = 0; x < 24; x++) {
                Color.colorToHSV(s.getPixel(x, y), hsv);
                if (hsv[1] < 0.18f || hsv[2] < 0.18f) continue;
                int bin = (int) (hsv[0] / 30) % 12;
                float w = hsv[1] * hsv[2];
                weight[bin] += w;
                for (int i = 0; i < 3; i++) sum[bin][i] += hsv[i] * w;
            }
            int best = 0;
            for (int i = 1; i < 12; i++) if (weight[i] > weight[best]) best = i;
            if (weight[best] < 2) return fallback;
            for (int i = 0; i < 3; i++) hsv[i] = sum[best][i] / weight[best];
            hsv[1] = Math.min(0.75f, Math.max(0.4f, hsv[1]));
            hsv[2] = Math.max(0.75f, hsv[2]);
            return Color.HSVToColor(hsv);
        } catch (Throwable ignored) {
            return fallback;
        }
    }
}
