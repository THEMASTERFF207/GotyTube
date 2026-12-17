package com.master.music;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Utilidades de texto puras (sin Android) para búsqueda y coincidencia de letras. */
public final class Text {
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern NOISE = Pattern.compile(
            "(?i)[\\(\\[\\{][^\\)\\]\\}]*(official|oficial|video|v[ií]deo|audio|lyric|letra|visualizer|hd|hq|4k|1080p|720p|remaster|kbps|full|feat|ft\\.|prod)[^\\)\\]\\}]*[\\)\\]\\}]");
    private static final Pattern SITE = Pattern.compile("(?i)^\\s*(y2mate\\.com|yt1s\\.com|snaptube|tubidy)\\s*[-_]\\s*|[-_ ]*(\\d{2,3}\\s?kbps)\\s*$");
    private static final Pattern EXT = Pattern.compile("(?i)\\.(mp3|m4a|flac|ogg|opus|wav|aac|wma)$");
    private static final Pattern NUMBER = Pattern.compile("^\\s*\\d{1,3}\\s*[\\.\\-_\\)]\\s+");
    private static final Pattern FEAT = Pattern.compile("(?i)\\s+(feat\\.?|ft\\.?|featuring)\\s+.*$");

    private Text() {}

    public static String normalize(String s) {
        if (s == null) return "";
        String n = MARKS.matcher(Normalizer.normalize(s, Normalizer.Form.NFD)).replaceAll("");
        return n.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    /** Devuelve {artista, título} limpios para buscar en internet. */
    public static String[] query(String title, String artist) {
        String t = EXT.matcher(title == null ? "" : title).replaceAll("");
        String a = artist == null ? "" : artist.trim();
        if (a.equalsIgnoreCase("<unknown>")) a = "";
        t = SITE.matcher(t).replaceAll("");
        if (t.indexOf(' ') < 0) t = t.replace('_', ' ');
        t = NUMBER.matcher(t).replaceAll("");
        t = NOISE.matcher(t).replaceAll(" ");
        int dash = t.indexOf(" - ");
        if (dash > 0) {
            String left = t.substring(0, dash).trim(), right = t.substring(dash + 3).trim();
            if (a.length() == 0) { a = left; t = right; }
            else if (normalize(left).equals(normalize(a))) t = right;
        }
        t = FEAT.matcher(t).replaceAll("");
        a = FEAT.matcher(a).replaceAll("");
        a = a.replaceAll("(?i)\\s*-\\s*topic$|vevo$", "");
        return new String[]{a.trim(), t.replaceAll("\\s+", " ").trim()};
    }

    /** ¿Dos títulos o artistas se refieren a lo mismo? */
    public static boolean similar(String a, String b) {
        String x = normalize(a), y = normalize(b);
        if (x.length() == 0 || y.length() == 0) return false;
        if (x.equals(y)) return true;
        String s = x.length() < y.length() ? x : y, l = s == x ? y : x;
        return (" " + l + " ").contains(" " + s + " ");
    }

    public static String time(long ms) {
        long s = Math.max(0, ms) / 1000, h = s / 3600, m = s / 60 % 60;
        s %= 60;
        String ss = s < 10 ? "0" + s : "" + s;
        return h > 0 ? h + ":" + (m < 10 ? "0" : "") + m + ":" + ss : m + ":" + ss;
    }
}
