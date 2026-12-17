import com.master.music.*;
import java.io.*;
import java.util.*;

public class Tests {
    static int ok;
    static void eq(Object got, Object want) {
        if (want == null ? got != null : !want.equals(got)) throw new AssertionError("esperado " + want + " y salió " + got);
        ok++;
    }
    static byte[] frame(String id, byte[] body) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(id.getBytes()); new DataOutputStream(o).writeInt(body.length); o.write(0); o.write(0); o.write(body);
        return o.toByteArray();
    }
    public static void main(String[] args) throws Exception {
        Lrc l = Lrc.parse("[ar:x]\r\n[00:12.50]Hola\n[00:05]Antes\n[01:00.123][02:00.1]Coro");
        eq(l.synced, true); eq(l.lines.size(), 4); eq(l.lines.get(0).text, "Antes"); eq(l.lines.get(1).time, 12500L);
        eq(l.lines.get(2).time, 60123L); eq(l.lines.get(3).time, 120100L);
        eq(l.indexAt(0), -1); eq(l.indexAt(12500), 1); eq(l.indexAt(999999), 3);
        eq(Lrc.parse("[offset:500]\n[00:10.00]a").lines.get(0).time, 9500L);
        eq(Lrc.parse("[00:01.00]<00:01.00>uno <00:01.50>dos").lines.get(0).text, "uno dos");
        Lrc p = Lrc.parse("\nuno\n\ndos\n"); eq(p.synced, false); eq(p.lines.size(), 3);

        eq(Arrays.toString(Text.query("01. Queen - Bohemian Rhapsody (Official Video) [HD]", "<unknown>")), "[Queen, Bohemian Rhapsody]");
        eq(Arrays.toString(Text.query("Despacito ft. Daddy Yankee", "Luis Fonsi - Topic")), "[Luis Fonsi, Despacito]");
        eq(Arrays.toString(Text.query("y2mate.com - shakira_antologia_128kbps.mp3", "Shakira")), "[Shakira, shakira antologia]");
        eq(Text.similar("Corazón", "corazon (remix)"), true); eq(Text.similar("Amor", "Amorfoda"), false);
        eq(Text.time(3723000), "1:02:03"); eq(Text.time(65000), "1:05");

        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(3); body.write("spa".getBytes()); body.write(0); body.write("[00:01.00]Canción".getBytes("UTF-8"));
        byte[] f = frame("USLT", body.toByteArray());
        ByteArrayOutputStream tag = new ByteArrayOutputStream();
        tag.write(new byte[]{'I','D','3',3,0,0,0,0,0,(byte) f.length}); tag.write(f);
        eq(Tags.lyrics(new ByteArrayInputStream(tag.toByteArray())), "[00:01.00]Canción");
        eq(Tags.lyrics(new ByteArrayInputStream(new byte[]{1,2,3,4,5})), null);
        Random r = new Random(7);
        for (int i = 0; i < 20000; i++) {
            byte[] junk = new byte[r.nextInt(200) + 4]; r.nextBytes(junk);
            byte[] head = i % 2 == 0 ? new byte[]{'I','D','3',(byte) (3 + i % 4 / 2),0,0,0,0,0,100} : new byte[]{'f','L','a','C',4,0,0,100};
            System.arraycopy(head, 0, junk, 0, Math.min(head.length, junk.length));
            Tags.lyrics(new ByteArrayInputStream(junk));
        }
        ok++;

        PlayQueue<Integer> q = new PlayQueue<Integer>();
        q.set(Arrays.asList(1, 2, 3), 2); eq(q.next(true), false); eq(q.next(false), true); eq(q.current(), 1);
        q.previous(); eq(q.current(), 3);
        q.setShuffle(true); eq(q.current(), 3); eq(q.index, 0); q.setShuffle(false); eq(q.items(), Arrays.asList(1, 2, 3)); eq(q.current(), 3);
        q.repeat = PlayQueue.REPEAT_ONE; eq(q.next(true), true); eq(q.current(), 3);
        eq(q.remove(0), false); eq(q.current(), 3); eq(q.remove(1), true); eq(q.current(), 2);
        q.remove(0); eq(q.current(), null); eq(q.next(false), false); q.playNext(9); eq(q.current(), 9);
        System.out.println("OK: " + ok + " comprobaciones");
    }
}
