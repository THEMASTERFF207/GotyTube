package com.master.music;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Cola de reproducción. Lógica pura: orden, aleatorio y repetición. */
public final class PlayQueue<T> {
    public static final int REPEAT_OFF = 0, REPEAT_ALL = 1, REPEAT_ONE = 2;

    private final List<T> items = new ArrayList<T>();
    private List<T> original = new ArrayList<T>();
    private final Random random = new Random();
    public int index = -1, repeat = REPEAT_OFF;
    public boolean shuffle;

    public List<T> items() { return items; }
    public int size() { return items.size(); }
    public T current() { return index >= 0 && index < items.size() ? items.get(index) : null; }

    public void set(List<T> list, int start) {
        items.clear(); items.addAll(list);
        original = new ArrayList<T>(list);
        index = items.isEmpty() ? -1 : Math.max(0, Math.min(start, items.size() - 1));
        if (shuffle) mix();
    }

    private void mix() {
        T cur = current();
        if (cur == null) return;
        items.remove(index);
        Collections.shuffle(items, random);
        items.add(0, cur);
        index = 0;
    }

    public void setShuffle(boolean on) {
        if (on == shuffle) return;
        shuffle = on;
        if (on) { original = new ArrayList<T>(items); mix(); }
        else {
            T cur = current();
            items.clear(); items.addAll(original);
            index = items.indexOf(cur);
            if (index < 0 && !items.isEmpty()) index = 0;
        }
    }

    /** Avanza. auto=true cuando la canción terminó sola. Devuelve false si la cola acabó. */
    public boolean next(boolean auto) {
        if (items.isEmpty()) return false;
        if (auto && repeat == REPEAT_ONE) return true;
        if (index + 1 < items.size()) { index++; return true; }
        if (!auto || repeat == REPEAT_ALL) { index = 0; return true; }
        return false;
    }

    public void previous() {
        if (!items.isEmpty()) index = index > 0 ? index - 1 : items.size() - 1;
    }

    public void playNext(T item) {
        items.add(index + 1, item); original.add(item);
        if (index < 0) index = 0;
    }

    public void add(T item) {
        items.add(item); original.add(item);
        if (index < 0) index = 0;
    }

    /** Quita una posición; devuelve true si era la que sonaba. */
    public boolean remove(int at) {
        if (at < 0 || at >= items.size()) return false;
        T gone = items.remove(at);
        original.remove(gone);
        boolean was = at == index;
        if (at < index) index--;
        if (index >= items.size()) index = items.size() - 1;
        return was;
    }
}
