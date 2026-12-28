package dev.nxnative.android;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The three of the game's formats the item map needs: a map block's file (MSB: where its treasures lie), the item lot table (PARAM: what a treasure gives, and the event
 * flag set once it is taken) and the item names (BND4 of FMG). Layouts as the modding tools describe the PC game's (SoulsFormats). Every offset is checked; a file of
 * another shape gives an IOException. No Android classes
 */
final class ThorFormats {
    static final class Treasure { int lot; float x, y, z; }
    static final class Lot { final int[] item = new int[8], kind = new int[8]; int flag; }
    static final int GOODS = 1, WEAPON = 2, ARMOR = 3, TALISMAN = 4, ASH = 5, CUSTOM = 6;

    private static void need(byte[] b, long at, long n) throws IOException { if (at < 0 || n < 0 || at > b.length - n) throw new IOException("a file of another layout"); }
    private static int i16(byte[] b, long o) throws IOException { need(b, o, 2); int i = (int) o; return b[i] & 255 | (b[i + 1] & 255) << 8; }
    static int i32(byte[] b, long o) throws IOException { need(b, o, 4); return i16(b, o) | i16(b, o + 2) << 16; }
    static long i64(byte[] b, long o) throws IOException { return i32(b, o) & 0xFFFFFFFFL | (long) i32(b, o + 4) << 32; }
    private static float f32(byte[] b, long o) throws IOException { return Float.intBitsToFloat(i32(b, o)); }
    private static String wide(byte[] b, long o) throws IOException {
        StringBuilder s = new StringBuilder();
        for (int c; (c = i16(b, o)) != 0 && s.length() < 4000; o += 2) s.append((char) c);
        return s.toString();
    }
    private static boolean magic(byte[] b, String m) { if (b.length < m.length()) return false; for (int i = 0; i < m.length(); i++) if (b[i] != m.charAt(i)) return false; return true; }

    // ---- MSB: lists of models, events, regions, routes, layers and parts, one after another ----

    /** The treasures of a map block, at the positions of the parts that hold them, in the block's own metres */
    static List<Treasure> treasures(byte[] b) throws IOException {
        if (!magic(b, "MSB ")) throw new IOException("not an MSB");
        long at = i32(b, 8);
        long[] events = null, parts = null;
        for (int n = 0; at > 0 && n < 8; n++) {
            int count = i32(b, at + 4);
            if (count < 1 || count > 200000) throw new IOException("an MSB list of odd length");
            String name = wide(b, i64(b, at + 8));
            long[] entries = new long[count - 1];
            for (int i = 0; i < entries.length; i++) entries[i] = i64(b, at + 16 + 8L * i);
            if (name.equals("EVENT_PARAM_ST")) events = entries;
            if (name.equals("PARTS_PARAM_ST")) parts = entries;
            at = i64(b, at + 16 + 8L * entries.length);
        }
        if (events == null || parts == null) throw new IOException("an MSB without events or parts");
        List<Treasure> out = new ArrayList<>();
        for (long e : events) {
            if (i32(b, e + 0x0C) != 4) continue;   // 4: treasure
            long data = e + i64(b, e + 0x20);
            int part = i32(b, data + 0x08), lot = i32(b, data + 0x10);
            if (part < 0 || part >= parts.length || lot <= 0) continue;
            Treasure t = new Treasure(); t.lot = lot;
            t.x = f32(b, parts[part] + 0x20); t.y = f32(b, parts[part] + 0x24); t.z = f32(b, parts[part] + 0x28);
            out.add(t);
        }
        return out;
    }

    // ---- PARAM: the item lot table ----

    static final String LOTS = "ITEMLOT_PARAM_ST";
    private static final int LOT_BYTES = 0x92;

    /** The rows of an item lot table that begins at b[from] */
    static Map<Integer, Lot> lots(byte[] b, int from) throws IOException {
        need(b, from, 0x40);
        int rows = i16(b, from + 0x0A), format = b[from + 0x2D] & 255;
        if (rows < 1 || (format & 0x84) != 0x84) throw new IOException("a parameter table of another layout");   // named by offset, 64-bit rows
        long name = from + i64(b, from + 0x10);
        need(b, name, LOTS.length());
        for (int i = 0; i < LOTS.length(); i++) if (b[(int) name + i] != LOTS.charAt(i)) throw new IOException("another table");
        Map<Integer, Lot> out = new HashMap<>();
        for (int r = 0; r < rows; r++) {
            long row = from + 0x40 + 24L * r;
            int id = i32(b, row);
            long d = from + i64(b, row + 8);
            need(b, d, LOT_BYTES);
            Lot l = new Lot();
            for (int i = 0; i < 8; i++) { l.item[i] = i32(b, d + 4 * i); l.kind[i] = i32(b, d + 0x20 + 4 * i); }
            l.flag = i32(b, d + 0x80);
            if (l.flag <= 0) l.flag = i32(b, d + 0x60);
            out.put(id, l);
        }
        return out;
    }

    // ---- item names ----

    /** The files of a BND4 archive by the last part of their names */
    static Map<String, byte[]> bundle(byte[] b) throws IOException {
        if (!magic(b, "BND4")) throw new IOException("not a BND4");
        int n = i32(b, 0x0C), step = (int) i64(b, 0x20), format = b[0x31] & 255;
        boolean unicode = b[0x30] != 0;
        if (b[0x0A] != 0) format = Integer.reverse(format) >>> 24;
        Map<String, byte[]> out = new HashMap<>();
        for (int i = 0; i < n; i++) {
            long p = 0x40 + (long) i * step + 8;
            long size = i64(b, p); p += 8;
            if ((format & 0x20) != 0) p += 8;
            long at;
            if ((format & 0x10) != 0) { at = i64(b, p); p += 8; } else { at = i32(b, p) & 0xFFFFFFFFL; p += 4; }
            if ((format & 0x02) != 0) p += 4;
            long q = i32(b, p) & 0xFFFFFFFFL;
            String name;
            if (unicode) name = wide(b, q);
            else { StringBuilder s = new StringBuilder(); for (need(b, q, 1); q < b.length && b[(int) q] != 0; q++) s.append((char) (b[(int) q] & 255)); name = s.toString(); }
            need(b, at, size);
            byte[] f = new byte[(int) size];
            System.arraycopy(b, (int) at, f, 0, f.length);
            out.put(name.substring(Math.max(name.lastIndexOf('\\'), name.lastIndexOf('/')) + 1), f);
        }
        return out;
    }

    /** Adds an FMG's texts by their numbers */
    static void texts(byte[] b, Map<Integer, String> to) throws IOException {
        need(b, 0, 0x28);
        if (b[1] != 0 || b[2] != 2) throw new IOException("an FMG of another version");
        int groups = i32(b, 0x0C), strings = i32(b, 0x10);
        long offsets = i64(b, 0x18);
        for (int g = 0; g < groups; g++) {
            long at = 0x28 + 16L * g;
            int index = i32(b, at), first = i32(b, at + 4), last = i32(b, at + 8);
            for (int k = 0; k <= last - first; k++) {
                if (index + k < 0 || index + k >= strings) throw new IOException("an FMG with a bad group");
                long o = i64(b, offsets + 8L * (index + k));
                if (o <= 0) continue;
                String s = wide(b, o);
                if (!s.isEmpty() && !s.equals("[ERROR]")) to.put(first + k, s);
            }
        }
    }
}
