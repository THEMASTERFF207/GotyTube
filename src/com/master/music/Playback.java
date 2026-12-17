package com.master.music;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.List;

/** Motor de audio: vive en el proceso, lo comparten la interfaz y el servicio. */
public final class Playback implements MediaPlayer.OnPreparedListener, MediaPlayer.OnCompletionListener,
        MediaPlayer.OnErrorListener, AudioManager.OnAudioFocusChangeListener {

    public interface Listener {
        /** Cambió la canción, el estado o la cola. */
        void onPlayback();
        void onPlaybackError(String message);
    }

    private static Playback instance;

    public static synchronized Playback get(Context c) {
        if (instance == null) instance = new Playback(c.getApplicationContext());
        return instance;
    }

    public final PlayQueue<Track> queue = new PlayQueue<Track>();
    private final Context context;
    private final AudioManager audio;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Listener> listeners = new ArrayList<Listener>();
    private MediaPlayer player;
    private boolean prepared, wantPlay, resumeOnFocus, noisyRegistered;
    private int pendingSeek, errors;
    private float volume, target = 1f, duck = 1f;
    private long sleepDeadline;
    public boolean sleepAtEnd;

    private final BroadcastReceiver noisy = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { pause(); }
    };
    private final Runnable sleeper = new Runnable() {
        public void run() { sleepDeadline = 0; pause(); notifyChanged(); }
    };
    private final Runnable fader = new Runnable() {
        public void run() {
            if (player == null) return;
            volume = volume < target ? Math.min(target, volume + 0.1f) : Math.max(target, volume - 0.14f);
            player.setVolume(volume * duck, volume * duck);
            if (volume != target) handler.postDelayed(this, 16);
            else if (target == 0 && !wantPlay && prepared) player.pause();
        }
    };

    private Playback(Context c) {
        context = c;
        audio = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        queue.repeat = Store.get(c).prefs().getInt("repeat", PlayQueue.REPEAT_OFF);
        queue.shuffle = Store.get(c).prefs().getBoolean("shuffle", false);
    }

    public void addListener(Listener l) { if (!listeners.contains(l)) listeners.add(l); }
    public void removeListener(Listener l) { listeners.remove(l); }

    public Track current() { return queue.current(); }
    public boolean isPlaying() { return wantPlay; }
    public int audioSession() { return player == null ? 0 : player.getAudioSessionId(); }

    public long position() {
        if (player != null && prepared) return player.getCurrentPosition();
        return pendingSeek;
    }

    public long duration() {
        Track t = current();
        if (player != null && prepared && player.getDuration() > 0) return player.getDuration();
        return t == null ? 0 : t.duration;
    }

    public void play(List<Track> list, int start) {
        queue.set(list, start);
        open(0, true);
    }

    public void shuffleAll(List<Track> list) {
        if (list.isEmpty()) return;
        setShuffle(true);
        play(list, (int) (Math.random() * list.size()));
    }

    public void jump(int index) {
        queue.index = index;
        open(0, true);
    }

    private void open(int at, boolean start) {
        Track t = current();
        release();
        pendingSeek = at;
        wantPlay = false;
        if (t == null) { stop(); return; }
        if (start && !focus()) start = false;
        wantPlay = start;
        try {
            player = new MediaPlayer();
            player.setAudioStreamType(AudioManager.STREAM_MUSIC);
            player.setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK);
            player.setOnPreparedListener(this);
            player.setOnCompletionListener(this);
            player.setOnErrorListener(this);
            player.setDataSource(context, Library.uri(t.id));
            player.prepareAsync();
        } catch (Exception e) {
            fail();
            return;
        }
        if (start) startService();
        notifyChanged();
    }

    @Override public void onPrepared(MediaPlayer mp) {
        if (mp != player) return;
        prepared = true;
        errors = 0;
        if (pendingSeek > 0) mp.seekTo(pendingSeek);
        if (wantPlay) begin();
        notifyChanged();
    }

    private void begin() {
        volume = 0;
        target = 1;
        player.setVolume(0, 0);
        player.start();
        handler.removeCallbacks(fader);
        handler.post(fader);
        if (!noisyRegistered) {
            context.registerReceiver(noisy, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
            noisyRegistered = true;
        }
    }

    public void toggle() { if (wantPlay) pause(); else resume(); }

    public void resume() {
        resumeOnFocus = false;
        if (current() == null) return;
        if (player == null) { open(pendingSeek, true); return; }
        if (wantPlay || !focus()) return;
        wantPlay = true;
        if (prepared) begin();
        startService();
        notifyChanged();
    }

    public void pause() {
        resumeOnFocus = false;
        if (!wantPlay) return;
        wantPlay = false;
        target = 0;
        handler.removeCallbacks(fader);
        handler.post(fader);
        unregisterNoisy();
        save();
        notifyChanged();
    }

    public void next() {
        if (queue.next(false)) open(0, true);
    }

    public void previous() {
        if (position() > 4000) { seek(0); return; }
        queue.previous();
        open(0, true);
    }

    public void seek(long ms) {
        int at = (int) Math.max(0, Math.min(ms, duration()));
        if (player != null && prepared) player.seekTo(at); else pendingSeek = at;
        notifyChanged();
    }

    public void setShuffle(boolean on) {
        queue.setShuffle(on);
        Store.get(context).prefs().edit().putBoolean("shuffle", on).apply();
        notifyChanged();
    }

    public void cycleRepeat() {
        queue.repeat = (queue.repeat + 1) % 3;
        Store.get(context).prefs().edit().putInt("repeat", queue.repeat).apply();
        notifyChanged();
    }

    public void playNext(Track t) { boolean empty = current() == null; queue.playNext(t); if (empty) open(0, false); else notifyChanged(); }
    public void enqueue(Track t) { boolean empty = current() == null; queue.add(t); if (empty) open(0, false); else notifyChanged(); }

    public void removeAt(int at) {
        boolean playing = wantPlay;
        if (queue.remove(at)) open(0, playing); else notifyChanged();
    }

    public void sleepIn(int minutes) {
        handler.removeCallbacks(sleeper);
        sleepAtEnd = minutes < 0;
        sleepDeadline = minutes > 0 ? SystemClock.uptimeMillis() + minutes * 60000L : 0;
        if (minutes > 0) handler.postAtTime(sleeper, sleepDeadline);
    }

    public long sleepLeft() { return sleepDeadline == 0 ? 0 : Math.max(0, sleepDeadline - SystemClock.uptimeMillis()); }

    @Override public void onCompletion(MediaPlayer mp) {
        if (mp != player) return;
        if (sleepAtEnd) {
            sleepAtEnd = false;
            pendingSeek = 0;
            release();
            wantPlay = false;
            queue.next(true);
            unregisterNoisy();
            notifyChanged();
        } else if (queue.next(true)) {
            open(0, true);
        } else {
            queue.index = 0;
            open(0, false);
            unregisterNoisy();
        }
    }

    @Override public boolean onError(MediaPlayer mp, int what, int extra) {
        if (mp == player) fail();
        return true;
    }

    private void fail() {
        Track t = current();
        release();
        for (Listener l : new ArrayList<Listener>(listeners))
            l.onPlaybackError("No se pudo reproducir " + (t == null ? "el archivo" : t.title));
        // Salta al siguiente, sin entrar en bucle si fallan todos.
        if (++errors < Math.min(5, queue.size()) && wantPlay && queue.next(false)) open(0, true);
        else { wantPlay = false; errors = 0; notifyChanged(); }
    }

    @Override public void onAudioFocusChange(int change) {
        if (change == AudioManager.AUDIOFOCUS_LOSS) pause();
        else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            if (wantPlay) { pause(); resumeOnFocus = true; }
        } else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
            duck = 0.25f;
            if (player != null) player.setVolume(volume * duck, volume * duck);
        } else if (change == AudioManager.AUDIOFOCUS_GAIN) {
            duck = 1f;
            if (player != null) player.setVolume(volume, volume);
            if (resumeOnFocus) resume();
        }
    }

    private boolean focus() {
        duck = 1f;
        return audio.requestAudioFocus(this, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
                == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
    }

    private void unregisterNoisy() {
        if (noisyRegistered) { context.unregisterReceiver(noisy); noisyRegistered = false; }
    }

    private void release() {
        handler.removeCallbacks(fader);
        if (player != null) player.release();
        player = null;
        prepared = false;
    }

    public void stop() {
        release();
        wantPlay = false;
        pendingSeek = 0;
        unregisterNoisy();
        audio.abandonAudioFocus(this);
        notifyChanged();
    }

    private void startService() {
        Intent i = new Intent(context, PlaybackService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) Context.class.getMethod("startForegroundService", Intent.class).invoke(context, i);
            else context.startService(i);
        } catch (Exception ignored) {
            // El sistema puede negar el arranque en segundo plano; el audio sigue igualmente.
        }
    }

    private void notifyChanged() {
        for (Listener l : new ArrayList<Listener>(listeners)) l.onPlayback();
    }

    public void save() {
        Track t = current();
        if (t == null) return;
        List<Long> ids = new ArrayList<Long>();
        int start = Math.max(0, queue.index - 200), end = Math.min(queue.size(), queue.index + 800);
        for (int i = start; i < end; i++) ids.add(queue.items().get(i).id);
        Store.get(context).prefs().edit().putString("queue", Store.join(ids))
                .putInt("queueIndex", queue.index - start).putInt("queuePosition", (int) position()).apply();
    }

    /** Recupera la última cola, en pausa y sin abrir el audio hasta que se pida. */
    public void restore() {
        if (current() != null) return;
        List<Long> ids = Store.ids(Store.get(context).prefs().getString("queue", ""));
        int index = Store.get(context).prefs().getInt("queueIndex", 0);
        if (ids.isEmpty() || index >= ids.size()) return;
        Track t = Library.INSTANCE.byId(ids.get(index));
        if (t == null) return;
        List<Track> list = Library.INSTANCE.resolve(ids);
        boolean shuffle = queue.shuffle;
        queue.shuffle = false;
        queue.set(list, list.indexOf(t));
        queue.shuffle = shuffle;
        pendingSeek = Store.get(context).prefs().getInt("queuePosition", 0);
        notifyChanged();
    }
}
