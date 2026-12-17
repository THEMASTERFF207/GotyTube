package com.master.music;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;

/** Lee la letra incrustada en el archivo: ID3v2 (USLT/SYLT) y FLAC (Vorbis comment). */
public final class Tags {
    private static final int LIMIT = 6 * 1024 * 1024;
    private Tags() {}

    public static String lyrics(InputStream stream) {
        try {
            DataInputStream in = new DataInputStream(stream);
            byte[] head = new byte[4];
            in.readFully(head);
            if (head[0] == 'I' && head[1] == 'D' && head[2] == '3') return id3(in, head[3] & 255);
            if (head[0] == 'f' && head[1] == 'L' && head[2] == 'a' && head[3] == 'C') return flac(in);
        } catch (IOException ignored) {
        } catch (RuntimeException ignored) {
        }
        return null;
    }

    private static String id3(DataInputStream in, int version) throws IOException {
        if (version < 3 || version > 4) return null;
        in.readUnsignedByte();
        int flags = in.readUnsignedByte();
        int size = syncsafe(in.readInt());
        if (size <= 0 || size > LIMIT) return null;
        byte[] tag = new byte[size];
        in.readFully(tag);
        if ((flags & 0x80) != 0 && version == 3) tag = unsync(tag);
        int p = 0;
        if ((flags & 0x40) != 0) p = version == 4 ? syncsafe(int32(tag, 0)) : int32(tag, 0) + 4;
        String plain = null;
        while (p >= 0 && p + 10 <= tag.length && tag[p] != 0) {
            String id = new String(tag, p, 4, Charset.forName("ISO-8859-1"));
            int n = version == 4 ? syncsafe(int32(tag, p + 4)) : int32(tag, p + 4);
            p += 10;
            if (n <= 0 || n > tag.length - p) break;
            if (id.equals("USLT") && n > 4) {
                int enc = tag[p], at = skipString(tag, p + 4, p + n, enc);
                plain = decode(tag, at, p + n - at, enc);
            } else if (id.equals("SYLT") && n > 6 && tag[p + 4] == 2) {
                String synced = sylt(tag, p, p + n);
                if (synced != null) return synced;
            }
            p += n;
        }
        return plain != null && plain.trim().length() > 0 ? plain : null;
    }

    private static String sylt(byte[] t, int start, int end) {
        int enc = t[start], p = skipString(t, start + 6, end, enc);
        StringBuilder out = new StringBuilder();
        while (p < end) {
            int next = skipString(t, p, end, enc);
            if (next + 4 > end) break;
            String text = decode(t, p, next - p, enc).replace("\u0000", "").trim();
            int ms = int32(t, next);
            out.append('[').append(ms / 60000).append(':').append(ms / 1000 % 60 / 10).append(ms / 1000 % 10)
               .append('.').append(ms % 1000 / 100).append(ms % 100 / 10).append(']').append(text).append('\n');
            p = next + 4;
        }
        return out.length() > 0 ? out.toString() : null;
    }

    private static String flac(DataInputStream in) throws IOException {
        while (true) {
            int header = in.readInt();
            int type = header >>> 24 & 127, n = header & 0xFFFFFF;
            if (type == 4 && n <= LIMIT) {
                byte[] b = new byte[n];
                in.readFully(b);
                int p = 4 + le(b, 0);
                int count = le(b, p);
                p += 4;
                for (int i = 0; i < count; i++) {
                    int len = le(b, p);
                    p += 4;
                    String c = new String(b, p, len, Charset.forName("UTF-8"));
                    p += len;
                    int eq = c.indexOf('=');
                    if (eq < 0) continue;
                    String k = c.substring(0, eq);
                    if (k.equalsIgnoreCase("LYRICS") || k.equalsIgnoreCase("SYNCEDLYRICS")
                            || k.equalsIgnoreCase("UNSYNCEDLYRICS")) return c.substring(eq + 1);
                }
                return null;
            }
            if (header < 0) return null;
            for (int left = n; left > 0; ) {
                int skipped = in.skipBytes(left);
                if (skipped <= 0) return null;
                left -= skipped;
            }
        }
    }

    private static int skipString(byte[] b, int p, int end, int enc) {
        if (enc == 1 || enc == 2) {
            for (; p + 1 < end; p += 2) if (b[p] == 0 && b[p + 1] == 0) return p + 2;
        } else {
            for (; p < end; p++) if (b[p] == 0) return p + 1;
        }
        return end;
    }

    private static String decode(byte[] b, int off, int len, int enc) {
        String cs = enc == 1 ? "UTF-16" : enc == 2 ? "UTF-16BE" : enc == 3 ? "UTF-8" : "ISO-8859-1";
        return new String(b, off, Math.max(0, len), Charset.forName(cs)).replace("\u0000", "");
    }

    private static byte[] unsync(byte[] b) {
        byte[] out = new byte[b.length];
        int n = 0;
        for (int i = 0; i < b.length; i++) {
            out[n++] = b[i];
            if (b[i] == (byte) 0xFF && i + 1 < b.length && b[i + 1] == 0) i++;
        }
        byte[] r = new byte[n];
        System.arraycopy(out, 0, r, 0, n);
        return r;
    }

    private static int syncsafe(int v) {
        return (v & 0x7F) | (v >> 1 & 0x3F80) | (v >> 2 & 0x1FC000) | (v >> 3 & 0x0FE00000);
    }
    private static int int32(byte[] b, int p) {
        return (b[p] & 255) << 24 | (b[p + 1] & 255) << 16 | (b[p + 2] & 255) << 8 | (b[p + 3] & 255);
    }
    private static int le(byte[] b, int p) {
        return (b[p] & 255) | (b[p + 1] & 255) << 8 | (b[p + 2] & 255) << 16 | (b[p + 3] & 255) << 24;
    }
}
