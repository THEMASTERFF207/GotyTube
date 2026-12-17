package com.master.music;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Letra, sincronizada (formato LRC) o en texto plano. */
public final class Lrc {
    public static final class Line {
        public final long time; public final String text;
        public Line(long time, String text) { this.time = time; this.text = text; }
    }

    private static final Pattern STAMP = Pattern.compile("\\[(\\d{1,3}):(\\d{1,2})(?:[\\.:](\\d{1,3}))?\\]");
    private static final Pattern WORD = Pattern.compile("<\\d{1,3}:\\d{1,2}(?:[\\.:]\\d{1,3})?>");
    private static final Pattern META = Pattern.compile("^\\[[a-zA-Z#]+:.*\\]$");
    private static final Pattern OFFSET = Pattern.compile("\\[offset:\\s*([+-]?\\d+)\\s*\\]");

    public final List<Line> lines;
    public final boolean synced;

    private Lrc(List<Line> lines, boolean synced) { this.lines = lines; this.synced = synced; }

    public static Lrc parse(String raw) {
        List<Line> timed = new ArrayList<Line>(), plain = new ArrayList<Line>();
        if (raw == null) return new Lrc(plain, false);
        long offset = 0;
        Matcher om = OFFSET.matcher(raw);
        if (om.find()) try { offset = Long.parseLong(om.group(1).replace("+", "")); } catch (NumberFormatException ignored) {}
        for (String row : raw.replace("﻿", "").split("\r\n|\r|\n")) {
            String s = row.trim();
            Matcher m = STAMP.matcher(s);
            List<Long> stamps = new ArrayList<Long>();
            int end = 0;
            while (m.find() && m.start() == end) {
                String f = m.group(3);
                long ms = f == null ? 0 : Long.parseLong(f) * (f.length() == 1 ? 100 : f.length() == 2 ? 10 : 1);
                stamps.add(Long.parseLong(m.group(1)) * 60000 + Long.parseLong(m.group(2)) * 1000 + ms);
                end = m.end();
            }
            if (stamps.isEmpty()) {
                if (!META.matcher(s).matches()) plain.add(new Line(-1, s));
            } else {
                String text = WORD.matcher(s.substring(end)).replaceAll("").trim();
                for (long t : stamps) timed.add(new Line(Math.max(0, t - offset), text));
            }
        }
        if (!timed.isEmpty()) {
            Collections.sort(timed, new Comparator<Line>() {
                public int compare(Line a, Line b) { return a.time < b.time ? -1 : a.time > b.time ? 1 : 0; }
            });
            return new Lrc(timed, true);
        }
        while (!plain.isEmpty() && plain.get(0).text.length() == 0) plain.remove(0);
        while (!plain.isEmpty() && plain.get(plain.size() - 1).text.length() == 0) plain.remove(plain.size() - 1);
        return new Lrc(plain, false);
    }

    /** Índice de la línea activa en ese instante, o -1 antes de la primera. */
    public int indexAt(long ms) {
        if (!synced) return -1;
        int lo = 0, hi = lines.size() - 1, found = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (lines.get(mid).time <= ms) { found = mid; lo = mid + 1; } else hi = mid - 1;
        }
        return found;
    }
}
