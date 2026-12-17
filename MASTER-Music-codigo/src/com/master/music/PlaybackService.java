package com.master.music;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/** Mantiene la música viva en segundo plano: notificación, pantalla de bloqueo y auriculares. */
public final class PlaybackService extends Service implements Playback.Listener {
    private static final String CHANNEL = "playback";
    private static final int ID = 1;
    private Playback playback;
    private MediaSession session;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Bitmap art;
    private long artId = -1;
    private boolean foreground, stopped;

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        playback = Playback.get(this);
        createChannel();
        session = new MediaSession(this, "MASTER Music");
        session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { playback.resume(); }
            @Override public void onPause() { playback.pause(); }
            @Override public void onSkipToNext() { playback.next(); }
            @Override public void onSkipToPrevious() { playback.previous(); }
            @Override public void onSeekTo(long pos) { playback.seek(pos); }
            @Override public void onStop() { quit(); }
        });
        session.setSessionActivity(open());
        session.setActive(true);
        playback.addListener(this);
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        try {
            Class<?> type = Class.forName("android.app.NotificationChannel");
            Object channel = type.getConstructor(String.class, CharSequence.class, int.class)
                    .newInstance(CHANNEL, "Reproducción", 2 /* IMPORTANCE_LOW */);
            type.getMethod("setShowBadge", boolean.class).invoke(channel, false);
            NotificationManager.class.getMethod("createNotificationChannel", type)
                    .invoke(getSystemService(Context.NOTIFICATION_SERVICE), channel);
        } catch (Exception ignored) {}
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        stopped = false;
        show(true);
        if ("toggle".equals(action)) playback.toggle();
        else if ("next".equals(action)) playback.next();
        else if ("previous".equals(action)) playback.previous();
        else if ("stop".equals(action)) quit();
        else onPlayback();
        if (playback.current() == null) quit();
        return START_NOT_STICKY;
    }

    private void quit() {
        playback.pause();
        playback.save();
        stopForeground(true);
        ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(ID);
        foreground = false;
        stopped = true;
        stopSelf();
    }

    private PendingIntent open() {
        Intent i = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private PendingIntent action(String name) {
        Intent i = new Intent(this, PlaybackService.class).setAction(name);
        return PendingIntent.getService(this, name.hashCode(), i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    @SuppressWarnings("deprecation")
    private void show(boolean mustForeground) {
        if (stopped) return;
        Track t = playback.current();
        boolean playing = playback.isPlaying();
        Notification.Builder b = null;
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                b = Notification.Builder.class.getConstructor(Context.class, String.class).newInstance(this, CHANNEL);
            } catch (Exception ignored) {}
        }
        if (b == null) b = new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_note)
                .setContentTitle(t == null ? "MASTER Music" : t.title)
                .setContentText(t == null ? "" : t.artistLabel())
                .setContentIntent(open())
                .setDeleteIntent(action("stop"))
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setCategory(Notification.CATEGORY_TRANSPORT)
                .setShowWhen(false)
                .setOnlyAlertOnce(true)
                .setOngoing(playing)
                .addAction(R.drawable.ic_prev, "Anterior", action("previous"))
                .addAction(playing ? R.drawable.ic_pause : R.drawable.ic_play, playing ? "Pausar" : "Reproducir", action("toggle"))
                .addAction(R.drawable.ic_next, "Siguiente", action("next"))
                .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0, 1, 2));
        if (art != null) b.setLargeIcon(art);
        Notification n = b.build();
        if (playing || mustForeground) {
            try { startForeground(ID, n); foreground = true; } catch (RuntimeException ignored) {}
        } else {
            if (foreground) { stopForeground(false); foreground = false; }
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(ID, n);
        }
    }

    @Override public void onPlayback() {
        final Track t = playback.current();
        if (t == null) return;
        if (t.id != artId) {
            artId = t.id;
            art = null;
            new Thread("notification-art") {
                @Override public void run() {
                    final Bitmap b = Art.decode(PlaybackService.this, t, 512);
                    main.post(new Runnable() {
                        public void run() { if (session != null && artId == t.id && b != null) { art = b; publish(t); show(false); } }
                    });
                }
            }.start();
        }
        publish(t);
        show(false);
    }

    private void publish(Track t) {
        MediaMetadata.Builder m = new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, t.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, t.artistLabel())
                .putString(MediaMetadata.METADATA_KEY_ALBUM, t.album)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, playback.duration());
        if (art != null) m.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art);
        session.setMetadata(m.build());
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                        | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS
                        | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_STOP)
                .setState(playback.isPlaying() ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
                        playback.position(), playback.isPlaying() ? 1f : 0f)
                .build());
    }

    @Override public void onPlaybackError(String message) {}

    @Override public void onTaskRemoved(Intent root) {
        if (!playback.isPlaying()) quit();
    }

    @Override public void onDestroy() {
        playback.removeListener(this);
        session.setActive(false);
        session.release();
        session = null;
        super.onDestroy();
    }
}
