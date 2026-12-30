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
    /** A grace or a named point of the world map: where it lies in its block's metres, the flag that lights or reveals it, and its name's number */
    static final class Point { int row, flag, block, text; float x, y, z; }
    /** How a block with a frame of its own lies in another's: a place of it, and the same place there */
    static final class Conv { int src, dst; float sx, sz, dx, dz; }
    /** A character placed in a block; talk is 0 for one with nothing to say */
    static final class Person { int npc, talk; float x, y, z; }
    /** A kind of character: its name's number, and the lots it drops from the enemies' table and from the map's */
    static final class Npc { int name, drop, gift; }
    /** A shop's row: what is sold, and the flag counting how much of it is gone (0: no end of it) */
    /** flag: where the game keeps how many were bought; release: the flag that puts it on sale, 0 from the start; quantity: how many there are, below 1 without end */
    static final class Ware { int item, kind, flag, release, quantity, price = -1; }
    /** A price in runes is 0 or more; OWN: the item's own, from its table; TRADE: paid in something else */
    static final int OWN = -1, TRADE = -2;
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

    /** Where the entries of one of an MSB's lists begin */
    private static long[] list(byte[] b, String wanted) throws IOException {
        if (!magic(b, "MSB ")) throw new IOException("not an MSB");
        long at = i32(b, 8);
        for (int n = 0; at > 0 && n < 8; n++) {
            int count = i32(b, at + 4);
            if (count < 1 || count > 200000) throw new IOException("an MSB list of odd length");
            long[] entries = new long[count - 1];
            for (int i = 0; i < entries.length; i++) entries[i] = i64(b, at + 16 + 8L * i);
            if (wide(b, i64(b, at + 8)).equals(wanted)) return entries;
            at = i64(b, at + 16 + 8L * entries.length);
        }
        throw new IOException("an MSB without " + wanted);
    }

    /** The treasures of a map block, at the positions of the parts that hold them, in the block's own metres */
    static List<Treasure> treasures(byte[] b) throws IOException {
        long[] events = list(b, "EVENT_PARAM_ST"), parts = list(b, "PARTS_PARAM_ST");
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

    /** Where the characters with these entity numbers stand (a boss's is its defeat flag): number to x, y, z. Placed characters first, the unused ones only for the rest */
    static Map<Integer, float[]> characters(byte[] b, java.util.Set<Integer> wanted) throws IOException {
        long[] parts = list(b, "PARTS_PARAM_ST");
        Map<Integer, float[]> out = new HashMap<>();
        for (int type : new int[] {2, 10}) for (long p : parts) {   // 2: enemy, 10: unused enemy
            if (i32(b, p + 0x0C) != type) continue;
            long data = i64(b, p + 0x60);
            if (data <= 0) continue;
            int entity = i32(b, p + data);
            if (wanted.contains(entity) && !out.containsKey(entity)) out.put(entity, new float[] {f32(b, p + 0x20), f32(b, p + 0x24), f32(b, p + 0x28)});
        }
        return out;
    }

    /** The characters of a block. Where one is placed at more than one point of a quest, each place is listed */
    static List<Person> people(byte[] b) throws IOException {
        List<Person> out = new ArrayList<>();
        for (long p : list(b, "PARTS_PARAM_ST")) {
            if (i32(b, p + 0x0C) != 2) continue;
            long data = i64(b, p + 0x68);
            if (data <= 0) continue;
            int npc = i32(b, p + data + 0x0C), talk = i32(b, p + data + 0x10);
            if (npc <= 0) continue;
            Person c = new Person(); c.npc = npc; c.talk = Math.max(0, talk); c.x = f32(b, p + 0x20); c.y = f32(b, p + 0x24); c.z = f32(b, p + 0x28);
            out.add(c);
        }
        return out;
    }

    // ---- PARAM: the item lot table ----

    static final String LOTS = "ITEMLOT_PARAM_ST", GRACES = "BONFIRE_WARP_PARAM_ST", POINTS = "WORLD_MAP_POINT_PARAM_ST", CONVS = "WORLD_MAP_LEGACY_CONV_PARAM_ST", NPCS = "NPC_PARAM_ST", SHOPS = "SHOP_LINEUP_PARAM";

    static Map<Integer, Npc> npcs(byte[] b, int from) throws IOException {
        Map<Integer, Npc> out = new HashMap<>();
        for (Map.Entry<Integer, Integer> e : rows(b, from, NPCS, 0x38).entrySet()) {
            int d = e.getValue();
            Npc n = new Npc(); n.name = i32(b, d + 0x0C); n.drop = i32(b, d + 0x30); n.gift = i32(b, d + 0x34);
            out.put(e.getKey(), n);
        }
        return out;
    }

    static Map<Integer, Ware> wares(byte[] b, int from) throws IOException {
        int[] kinds = {WEAPON, ARMOR, TALISMAN, GOODS, ASH};   // the shop's own numbering
        Map<Integer, Ware> out = new java.util.TreeMap<>();
        for (Map.Entry<Integer, Integer> e : rows(b, from, SHOPS, 0x34).entrySet()) {
            int d = e.getValue(), kind = b[d + 0x17] & 255, item = i32(b, d);
            if (kind >= kinds.length || item <= 0) continue;
            Ware w = new Ware(); w.item = item; w.kind = kinds[kind]; w.flag = Math.max(0, i32(b, d + 0x0C)); w.release = Math.max(0, i32(b, d + 0x10)); w.quantity = (short) i16(b, d + 0x14);
            w.price = i32(b, d + 0x08) > 0 || b[d + 0x18] != 0 ? TRADE : Math.max(OWN, i32(b, d + 0x04)); out.put(e.getKey(), w);
        }
        return out;
    }

    /**
     * The shops a talk script opens, as {first row, last row}. Opening one takes two whole numbers, each a little program of its own: 0x82, the number, 0xA1. So two of
     * those one after the other, in order, not far apart and with rows of the shop table between them, are taken as a shop. The numbers are the ends of a block: the last is
     * usually no row of its own
     */
    static List<int[]> shops(byte[] esd, java.util.Set<Integer> rows) throws IOException {
        List<int[]> out = new ArrayList<>();
        for (int o = 0; o + 12 <= esd.length; o++) {
            if ((esd[o] & 255) != 0x82 || (esd[o + 5] & 255) != 0xA1 || (esd[o + 6] & 255) != 0x82 || (esd[o + 11] & 255) != 0xA1) continue;
            int a = i32(esd, o + 1), z = i32(esd, o + 7);
            if (a < 100000 || z < a || z - a >= 1000) continue;
            for (int r = a; r <= z; r++) if (rows.contains(r)) { out.add(new int[] {a, z}); break; }
        }
        return out;
    }

    /** The rows of the parameter table of this type that begins at b[from]: each row's number to where its data lies */
    static Map<Integer, Integer> rows(byte[] b, int from, String type, int bytes) throws IOException {
        need(b, from, 0x40);
        int rows = i16(b, from + 0x0A), format = b[from + 0x2D] & 255;
        if (rows < 1 || (format & 0x84) != 0x84) throw new IOException("a parameter table of another layout");   // named by offset, 64-bit rows
        long name = from + i64(b, from + 0x10);
        need(b, name, type.length() + 1);
        for (int i = 0; i < type.length(); i++) if (b[(int) name + i] != type.charAt(i)) throw new IOException("another table");
        Map<Integer, Integer> out = new java.util.LinkedHashMap<>();
        for (int r = 0; r < rows; r++) {
            long row = from + 0x40 + 24L * r;
            int id = i32(b, row);
            long d = from + i64(b, row + 8);
            need(b, d, bytes);
            out.put(id, (int) d);
        }
        return out;
    }

    /** The tables that say which picture an item has, in the order of the kinds GOODS to ASH, and where in a row the picture's number is */
    static final String[] EQUIP = {"EQUIP_PARAM_GOODS_ST", "EQUIP_PARAM_WEAPON_ST", "EQUIP_PARAM_PROTECTOR_ST", "EQUIP_PARAM_ACCESSORY_ST", "EQUIP_PARAM_GEM_ST"};
    private static final int[] PICTURE_AT = {0x30, 0xBE, 0xA6, 0x26, 0x04};

    /** Each item's picture number, of one of those tables */
    static Map<Integer, Integer> pictures(byte[] b, int from, int table) throws IOException {
        Map<Integer, Integer> out = new HashMap<>();
        for (Map.Entry<Integer, Integer> e : rows(b, from, EQUIP[table], PICTURE_AT[table] + 2).entrySet()) {
            int n = i16(b, e.getValue() + PICTURE_AT[table]) & 0xFFFF;
            if (n > 0) out.put(e.getKey(), n);
        }
        return out;
    }

    private static final int[] PRICE_AT = {0x10, -1, 0x1C, 0x14, -1};   // weapons' and ashes' tables name none

    /** Each item's own price, where its table has one */
    static Map<Integer, Integer> prices(byte[] b, int from, int table) throws IOException {
        Map<Integer, Integer> out = new HashMap<>();
        if (PRICE_AT[table] < 0) return out;
        for (Map.Entry<Integer, Integer> e : rows(b, from, EQUIP[table], PRICE_AT[table] + 4).entrySet()) {
            int n = i32(b, e.getValue() + PRICE_AT[table]);
            if (n >= 0) out.put(e.getKey(), n);
        }
        return out;
    }

    static Map<Integer, Lot> lots(byte[] b, int from) throws IOException {
        Map<Integer, Lot> out = new HashMap<>();
        for (Map.Entry<Integer, Integer> e : rows(b, from, LOTS, 0x92).entrySet()) {
            int d = e.getValue();
            Lot l = new Lot();
            for (int i = 0; i < 8; i++) { l.item[i] = i32(b, d + 4 * i); l.kind[i] = i32(b, d + 0x20 + 4 * i); }
            l.flag = i32(b, d + 0x80);
            if (l.flag <= 0) l.flag = i32(b, d + 0x60);
            out.put(e.getKey(), l);
        }
        return out;
    }

    private static int block(byte[] b, int area, int x, int z) throws IOException { need(b, z, 1); return (b[area] & 255) << 24 | (b[x] & 255) << 16 | (b[z] & 255) << 8; }

    /** The sites of grace and the world map's points have the same fields, at the same places */
    private static List<Point> points(byte[] b, int from, String type, int bytes, int flag) throws IOException {
        List<Point> out = new ArrayList<>();
        for (Map.Entry<Integer, Integer> e : rows(b, from, type, bytes).entrySet()) {
            int d = e.getValue();
            Point p = new Point(); p.row = e.getKey(); p.flag = i32(b, d + flag); p.block = block(b, d + 0x20, d + 0x21, d + 0x22);
            p.x = f32(b, d + 0x24); p.y = f32(b, d + 0x28); p.z = f32(b, d + 0x2C); p.text = i32(b, d + 0x30);
            if (p.text > 0 && p.block >>> 24 >= 10) out.add(p);
        }
        return out;
    }
    static List<Point> graces(byte[] b, int from) throws IOException { return points(b, from, GRACES, 0x3C, 0x04); }
    static List<Point> marks(byte[] b, int from) throws IOException { return points(b, from, POINTS, 0x3C, 0x04); }

    static List<Conv> convs(byte[] b, int from) throws IOException {
        List<Conv> out = new ArrayList<>();
        for (int d : rows(b, from, CONVS, 0x24).values()) {
            Conv c = new Conv(); c.src = block(b, d + 0x04, d + 0x05, d + 0x06); c.dst = block(b, d + 0x14, d + 0x15, d + 0x16);
            c.sx = f32(b, d + 0x08); c.sz = f32(b, d + 0x10); c.dx = f32(b, d + 0x18); c.dz = f32(b, d + 0x20);
            out.add(c);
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
