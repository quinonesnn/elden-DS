package dev.nxnative.android;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.RandomAccessFile;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;

/**
 * Reads the running game for the second screen, Elden Ring Tarnished Edition 1.0.1 only. This class only reads (ThorGear alone writes, and only which spell or item is chosen). Reads go through /proc/self/mem, so an
 * address that is gone gives an error instead of a crash. Used from ThorScreen's data thread alone.
 * <p>
 * Status and runes use the profile's cheat table offsets. Position, progress and items have no known offsets in this build: they are found by the shape the same structures have
 * in the PC game (documented by Eldenmuni and EROverlay, both MIT, and The Grand Archives' table), near where the PC game has them, and used only when the shape fits.
 */
final class ThorData {
    static final String TITLE = "0400F5802371E000";
    private static final long PLAYER = 0x4623660L, GAME = 0x4617DE8L;
    static final int NONE = Integer.MIN_VALUE;

    static final class Status {
        int hp, maxHp, fp, maxFp, stamina, maxStamina, runes = -1;
        boolean same(Status o) {
            return o != null && hp == o.hp && maxHp == o.maxHp && fp == o.fp && maxFp == o.maxFp && stamina == o.stamina && maxStamina == o.maxStamina && runes == o.runes;
        }
    }
    /** A place: area 60 / 61 is the open world (one frame of metres for all its tiles), 62 the ground below it in the same frame (ThorJoin), any other area a map block of its own; block: the game's own area */
    static final class Place { int area, block; float x, y, z; }

    interface Log { void line(String s); }

    private final String path;
    private final Log log;
    private RandomAccessFile mem;
    private boolean failed;
    long base, size;

    ThorData(String path, Log log) { this.path = path; this.log = log; }

    // ---- where main is ----

    /** Takes main's base and size from a game log's line; false when the line is another one */
    boolean take(String line) {
        int at = line.indexOf("main: base 0x"), sz = line.indexOf(" size 0x", at);
        if (at < 0 || sz < 0) return false;
        long b = hex(line, at + 13), s = hex(line, sz + 8);
        if (b == 0 || s == 0) return false;
        base = b; size = s;
        return true;
    }
    private static long hex(String s, int at) {
        int e = at;
        while (e < s.length() && Character.digit(s.charAt(e), 16) >= 0) e++;
        return e == at || e - at > 15 ? 0 : Long.parseLong(s.substring(at, e), 16);
    }

    /** Looks for the base in this run's log: the newest of the title's logs, and only one written since the process started */
    boolean findBase(File dir, long since) {
        if (base != 0) return true;
        File newest = null;
        File[] all = dir.listFiles();
        if (all == null) return false;
        for (File f : all) {
            String n = f.getName();
            if (!n.startsWith(TITLE + "-") || !n.endsWith(".log") || f.lastModified() < since) continue;
            if (newest == null || n.compareTo(newest.getName()) > 0) newest = f;
        }
        if (newest == null) return false;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(newest), "UTF-8"))) {
            String l;
            for (int i = 0; i < 4000 && (l = r.readLine()) != null; i++) if (take(l)) return true;
        } catch (IOException e) { /* tried again at the next tick */ }
        return false;
    }

    // ---- reading ----

    private byte[] bytes(long address, int n) throws IOException {
        if (mem == null) mem = new RandomAccessFile(path, "r");
        byte[] b = new byte[n];
        mem.seek(address);
        mem.readFully(b);
        return b;
    }
    private static int i32(byte[] b, int o) { return b[o] & 255 | (b[o + 1] & 255) << 8 | (b[o + 2] & 255) << 16 | (b[o + 3] & 255) << 24; }
    private static long i64(byte[] b, int o) { return i32(b, o) & 0xFFFFFFFFL | (long) i32(b, o + 4) << 32; }
    private static float f32(byte[] b, int o) { return Float.intBitsToFloat(i32(b, o)); }
    private static long clean(long p) { return p & 0x00FFFFFFFFFFFFFFL; }   // Android's top-byte tag off
    private static boolean points(long p) { p = clean(p); return p >= 0x10000 && p < 1L << 48 && (p & 7) == 0; }
    private int word(long a) throws IOException { return i32(bytes(a, 4), 0); }
    private long pointer(long a) throws IOException {
        long p = clean(i64(bytes(a, 8), 0));
        if (p < 0x10000 || p >= 1L << 48) throw new IOException("no object");
        return p;
    }

    boolean blocked() { return failed; }
    void close() { if (mem != null) try { mem.close(); } catch (IOException e) { /* gone anyway */ } mem = null; }

    // ---- status ----

    private static boolean pair(int now, int max) { return max > 0 && max < 100000 && now >= 0 && now <= max; }

    /** The status, or null with no character in the world (title screen, loading) or values that make no sense */
    Status status() {
        if (base == 0 || failed) return null;
        Status s = new Status();
        try {
            byte[] b = bytes(pointer(pointer(pointer(pointer(base + PLAYER) + 0x1EB90) + 0x190)) + 0x160, 0x24);
            s.hp = i32(b, 0); s.maxHp = i32(b, 4); s.fp = i32(b, 0x10); s.maxFp = i32(b, 0x14);
            s.stamina = Math.max(0, i32(b, 0x1C)); s.maxStamina = i32(b, 0x20);   // stamina may go below zero
        } catch (java.io.FileNotFoundException e) {
            failed = true;   // this build may not read its own memory: the buttons still work
            return null;
        } catch (IOException e) { return null; }
        if (!pair(s.hp, s.maxHp) || !pair(s.fp, s.maxFp) || !pair(s.stamina, s.maxStamina)) return null;
        try {
            int r = word(pointer(pointer(base + GAME) + 8) + 0x6C);
            if (r >= 0 && r <= 999999999) s.runes = r;
        } catch (IOException e) { /* left unknown */ }
        return s;
    }

    // ---- position: a vector with the map ID 16 bytes after it, in the player object (PC: +0x6C0 and +0x6D0) ----

    private static final int P_FROM = 0x200, P_LEN = 0x1000;
    private int posAt = NONE;
    private long posTry;

    private static boolean map(int id) {
        int a = id >>> 24, x = id >> 16 & 255, z = id >> 8 & 255, l = id & 255;
        if (a == 60 || a == 61) {
            int lod = l % 10;
            return lod < 3 && l < 40 && x >> 0 >= 30 >> lod && x <= 64 >> lod && z >= 27 >> lod && z <= 64 >> lod;
        }
        return a >= 10 && a < 60 && x < 100 && z < 10 && l < 20;
    }
    private static boolean metres(float v, float max) { return !Float.isNaN(v) && Math.abs(v) <= max && (v == 0 || Math.abs(v) > 1e-6f); }
    private static boolean vector(byte[] b, int o, int id) {
        float x = f32(b, o), y = f32(b, o + 4), z = f32(b, o + 8), side = id >>> 24 >= 60 ? 600 : 4000;
        return metres(x, side) && metres(y, 4000) && metres(z, side) && x != 0 && z != 0;
    }

    static Place place(int id, float x, float y, float z) {
        Place p = new Place();
        int a = id >>> 24;
        p.x = x; p.y = y; p.z = z;
        if (a == 60 || a == 61) {   // tiles of 256 m (512 and 1024 for the larger ones), their middle the origin
            float tile = 256 << (id & 255) % 10, shift = tile / 2 - 128;
            p.area = a; p.x += (id >> 16 & 255) * tile + shift; p.z += (id >> 8 & 255) * tile + shift;
        } else p.area = a * 10000 + (id >> 16 & 255) * 100 + (id >> 8 & 255);
        p.block = p.area;
        return p;
    }

    Place place(long now) {
        if (base == 0 || failed) return null;
        try {
            long player = pointer(pointer(base + PLAYER) + 0x1EB90);
            if (posAt == NONE) {
                if (now < posTry) return null;
                posTry = now + 3000;
                byte[] b = bytes(player + P_FROM, P_LEN);
                int best = NONE, n = 0;
                for (int o = 0; o + 20 <= P_LEN; o += 8) {
                    int id = i32(b, o + 16);
                    if (!map(id) || !vector(b, o, id)) continue;
                    n++;
                    if (best == NONE || Math.abs(o + P_FROM - 0x6C0) < Math.abs(best - 0x6C0)) best = o + P_FROM;
                }
                if (best == NONE) { dump("position", player, P_FROM, P_LEN); return null; }
                posAt = best;
                log.line(String.format(Locale.ROOT, "position at player+%#x (%d candidates)", posAt, n));
            }
            byte[] b = bytes(player + posAt, 20);
            int id = i32(b, 16);
            return map(id) && vector(b, 0, id) ? place(id, f32(b, 0), f32(b, 4), f32(b, 8)) : null;
        } catch (IOException e) { return null; }
    }
    boolean positionFound() { return posAt != NONE; }

    // ---- event flags: a manager with 1000 flags a group and 125 bytes each, its groups in a red-black tree ----

    private long flagSlot, flagTry, flagMan;
    private int flagCount;
    private HashMap<Integer, Long> groups;

    private boolean manager(long m) {
        try {
            byte[] b = bytes(m + 0x18, 0x30);
            return i32(b, 4) == 1000 && i32(b, 8) == 125 && i32(b, 12) > 50 && i32(b, 12) < 100000 && points(i64(b, 0x10));
        } catch (IOException e) { return false; }
    }

    private void findFlags() throws IOException {
        // near the two known statics first, then the rest of main's data
        long[][] parts = {{PLAYER - 0x80000, PLAYER + 0x80000}, {0x3000000, size}};
        for (long[] p : parts) {
            for (long at = Math.max(0, p[0]) & ~0xFFFFL; at < Math.min(p[1], size); at += 0x10000) {
                byte[] b;
                try { b = bytes(base + at, (int) Math.min(0x10000, size - at)); } catch (IOException e) { continue; }
                for (int o = 0; o + 8 <= b.length; o += 8) {
                    long v = i64(b, o);
                    if (v == 0 || !points(v)) continue;
                    v = clean(v);
                    if (v >= base && v < base + size || !manager(v)) continue;
                    HashMap<Integer, Long> g = groups(v);
                    if (g.size() < 60 || !g.containsKey(76)) continue;
                    flagSlot = base + at + o; flagMan = v; groups = g;
                    log.line(String.format(Locale.ROOT, "event flags at main+%#x (%d groups)", at + o, g.size()));
                    return;
                }
            }
        }
    }

    /** Every group's bytes. The nodes are walked by all three of their links, so the order the library keeps them in does not matter */
    private HashMap<Integer, Long> groups(long m) throws IOException {
        HashMap<Integer, Long> out = new HashMap<>();
        byte[] h = bytes(m, 0x60);
        long pool = clean(i64(h, 0x28));
        HashSet<Long> seen = new HashSet<>();
        ArrayDeque<Long> todo = new ArrayDeque<>();
        for (int o = 0x30; o <= 0x48; o += 8) if (points(i64(h, o)) && seen.add(clean(i64(h, o)))) todo.add(clean(i64(h, o)));
        boolean first = true;
        int left = 30000;
        while (!todo.isEmpty() && left-- > 0) {
            long n = todo.remove();
            byte[] b;
            try { b = bytes(n, 0x38); } catch (IOException e) { continue; }
            int key = i32(b, 0x20), mode = i32(b, 0x28);
            boolean node = key >= 0 && key < 10000000 && (b[0x18] & 255) <= 1 && (mode == 1 && i32(b, 0x30) >= 0 && i32(b, 0x30) < 100000 || mode == 2 && clean(i64(b, 0x30)) > 0x10000);
            if (node) out.put(key, mode == 1 ? pool + i32(b, 0x30) * 125L : clean(i64(b, 0x30)));
            if (node || seen.size() < 8) for (int o = 0; o < 24; o += 8) if (points(i64(b, o)) && seen.add(clean(i64(b, o)))) todo.add(clean(i64(b, o)));
        }
        flagCount = i32(h, 0x24);
        return out;
    }

    /** Which of the flags are set, or null while the game's flags are not found */
    HashSet<Integer> flags(int[] wanted, long now) {
        if (base == 0 || failed) return null;
        try {
            if (groups == null) {
                if (now < flagTry) return null;
                flagTry = now + 15000;
                findFlags();
                if (groups == null) { log.line("event flags: not found"); return null; }
            }
            long m = pointer(flagSlot);
            if (!manager(m)) return null;
            if (m != flagMan || word(m + 0x24) != flagCount) { groups = groups(m); flagMan = m; }
            HashMap<Integer, byte[]> cache = new HashMap<>();
            HashSet<Integer> on = new HashSet<>();
            for (int f : wanted) {
                Long at = groups.get(f / 1000);
                if (at == null) continue;
                byte[] b = cache.get(f / 1000);
                if (b == null) cache.put(f / 1000, b = bytes(at, 125));
                int i = f % 1000;
                if ((b[i >> 3] >> (7 - (i & 7)) & 1) != 0) on.add(f);
            }
            return on;
        } catch (IOException e) { return null; }
    }
    boolean flagsFound() { return groups != null; }

    // ---- quick items, pouch and inventory, in the player's game data (PC: +0x650 for ten quick items and six pouch slots, here +0x658; inventory +0xB10) ----

    private int slotsAt = NONE, invAt = NONE;
    private long invPointer = NONE, slotsTry, invTry;

    private static boolean goods(int v) { int k = v >>> 28; return (k == 4 || k == 0xB) && (v & 0x0FFFFFFF) > 0 && (v & 0x0FFFFFFF) < 3000000; }
    private static boolean slot(int v) { return v == -1 || v == 0 || goods(v); }
    private static int fits(byte[] b, int o) {   // how many of 16 slots hold an item, -1 when one holds something else
        int n = 0;
        for (int i = 0; i < 16; i++) { int v = i32(b, o + 4 * i); if (!slot(v)) return -1; if (goods(v)) n++; }
        return n;
    }

    /**
     * The list's true start: empty slots look like the empty rings before it, so the shape alone may begin too early. The same items lie again as {handle, place} 0x110 before the
     * list, twice as far apart, so both fit together at one place only; the chosen one's place lies 0x78 before it
     */
    private static boolean exact(byte[] b, int o) {
        if (o < 0x110 || o + 64 > b.length || fits(b, o) < 1) return false;
        int at = i32(b, o - 0x78), good = 0, bad = 0; if (at < -1 || at > 9) return false;
        for (int i = 0; i < 16; i++) { int v = i32(b, o + 4 * i), h = i32(b, o - 0x110 + 8 * i); if (goods(v)) { if (h >>> 28 == 0xB && ThorGear.same(h & 0x0FFFFFFF, v & 0x0FFFFFFF)) good++; else bad++; } else if (h >>> 28 == 0xB) bad++; }
        return good > 0 && good > 2 * bad;
    }
    private boolean slotsSure;
    /** The IDs of ten quick items and six pouch slots (0 for an empty one), or null */
    int[] slots(long now) {
        if (base == 0 || failed) return null;
        try {
            long g = pointer(pointer(base + GAME) + 8);
            if (!slotsSure && (now >= slotsTry || slotsAt != NONE && now >= slotsTry - 3000)) {
                byte[] b = bytes(g + 0x300, 0x900);
                for (int k = -2; k * 4 < b.length && !slotsSure; k++) { int o = k == -2 ? 0x358 : k == -1 ? 0x350 : k * 4; if (exact(b, o)) { slotsAt = o + 0x300; slotsSure = true; log.line(String.format(Locale.ROOT, "quick items at player data+%#x, certain", slotsAt)); } }
                if (slotsAt != NONE) slotsTry = now + 5000;
            }
            if (slotsAt == NONE) {
                if (now < slotsTry) return null;
                slotsTry = now + 5000;
                byte[] b = bytes(g + 0x400, 0x800);
                int best = NONE, most = 1;
                if (fits(b, 0x250) >= 1) best = 0x650;
                else for (int o = 0; o + 64 <= b.length; o += 4) { int n = fits(b, o); if (n > most) { most = n; best = o + 0x400; } }
                if (best == NONE) { dump("items", g, 0x400, 0x800); return null; }
                slotsAt = best;
                log.line(String.format(Locale.ROOT, "quick items at player data+%#x", slotsAt));
            }
            byte[] b = bytes(g + slotsAt, 64);
            if (fits(b, 0) < 0) return null;
            int[] out = new int[16];
            for (int i = 0; i < 16; i++) { int v = i32(b, 4 * i); out[i] = goods(v) ? v & 0x0FFFFFFF : 0; }
            return out;
        } catch (IOException e) { return null; }
    }

    private static boolean entry(byte[] b, int o) {   // {handle, item ID, count, ...}: the same number under two kinds
        int h = i32(b, o), id = i32(b, o + 4), n = i32(b, o + 8);
        return h >>> 28 == 0xB && id >>> 28 == 4 && (h & 0x0FFFFFFF) == (id & 0x0FFFFFFF) && goods(id) && n > 0 && n <= 9999;
    }
    private static int firstEntry(byte[] b) {
        for (int o = 0; o + 60 <= b.length; o += 4) if (entry(b, o) && (entry(b, o + 24) || o + 84 <= b.length && entry(b, o + 48))) return o;
        return -1;
    }

    /** How many of each item the player carries, or null */
    HashMap<Integer, Integer> counts(long now) {
        if (base == 0 || failed) return null;
        try {
            long g = pointer(pointer(base + GAME) + 8);
            if (invAt == NONE) {
                if (now < invTry) return null;
                invTry = now + 5000;
                byte[] b = bytes(g + 0x300, 0x1800);
                int o = firstEntry(b);
                if (o >= 0) { invAt = 0x300 + o; invPointer = NONE; }
                else for (int p = 0; p + 8 <= b.length && invAt == NONE; p += 8) {
                    if (!points(i64(b, p))) continue;
                    try {
                        int i = firstEntry(bytes(clean(i64(b, p)), 0x600));
                        if (i >= 0) { invPointer = 0x300 + p; invAt = i; }
                    } catch (IOException e) { /* the next one */ }
                }
                if (invAt == NONE) { log.line("inventory: not found"); return null; }
                log.line(String.format(Locale.ROOT, "inventory at player data+%#x", invPointer == NONE ? invAt : invPointer));
            }
            long at = (invPointer == NONE ? g : pointer(g + invPointer)) + invAt;
            HashMap<Integer, Integer> out = new HashMap<>();
            for (int part = 0; part < 21; part++) {
                byte[] b;
                try { b = bytes(at + part * 3072L, 3072); } catch (IOException e) { break; }
                for (int o = 0; o < 3072; o += 24) if (entry(b, o)) {
                    int id = i32(b, o + 4) & 0x0FFFFFFF; Integer was = out.get(id);
                    out.put(id, (was == null ? 0 : was) + i32(b, o + 8));
                }
            }
            return out.isEmpty() ? null : out;
        } catch (IOException e) { return null; }
    }
    // ---- everything carried: lists of {handle, item ID, count, ...}, 24 bytes each; and the chest's, in an object of its own ----

    private long bagOf; private final java.util.ArrayList<Long> lists = new java.util.ArrayList<>(); private long bagTry; private int bagTurns;
    String bagWords = "not yet";
    private static final int[] KIND = {0, 1, 2, 4, 8};   // an ID's kind by its handle's, from 8: weapon, armor, talisman, goods, ash of war
    private static boolean held(byte[] b, int o) {
        int h = i32(b, o), id = i32(b, o + 4), n = i32(b, o + 8), k = (h >>> 28) - 8, v = id & 0x0FFFFFFF;
        if (k < 0 || k > 4 || id >>> 28 != KIND[k] || n <= 0 || n > 9999 || v == 0) return false;
        if (k == 2 || k == 3) return (h & 0x0FFFFFFF) == v && v < 10000000;   // these have no object of their own: the handle is the number
        return n < 1000 && (h & 0x0FFFFFFF) != 0 && v >= 10000 && v < 100000000;
    }
    private static boolean none(byte[] b, int o) { int h = i32(b, o), id = i32(b, o + 4); return (h == 0 || h == -1) && (id == 0 || id == -1); }
    /** Where a list begins in these bytes, or -1: two things held in a row, then back over what is before them */
    private static int listIn(byte[] b) {
        for (int o = 0; o + 48 <= b.length; o += 4) if (held(b, o) && held(b, o + 24)) { while (o >= 24 && (held(b, o - 24) || none(b, o - 24))) o -= 24; return o; }
        return -1;
    }
    private void addList(long at) { if (!lists.contains(at)) lists.add(at); }
    private void findLists(long g) throws IOException {
        lists.clear();
        byte[] b = bytes(g + 0x300, 0x1800);
        int in = listIn(b); if (in >= 0) addList(g + 0x300 + in);
        HashSet<Long> seen = new HashSet<>();
        for (int p = 0; p + 8 <= b.length; p += 8) {
            long v = i64(b, p); if (!points(v) || !seen.add(clean(v))) continue; v = clean(v);
            if (v >= base && v < base + size) continue;
            byte[] c; try { c = bytes(v, 0x600); } catch (IOException e) { continue; }
            int i = listIn(c); if (i >= 0) { addList(v + i); continue; }
            long type = clean(i64(c, 0)); if (type < base || type >= base + size) continue;   // an object of the game's: the chest is one, with its lists behind it
            for (int q = 8; q < 0xA0; q += 8) {
                long w = i64(c, q); if (!points(w) || !seen.add(clean(w))) continue; w = clean(w);
                if (w >= base && w < base + size) continue;
                try { int k = listIn(bytes(w, 0x600)); if (k >= 0) addList(w + k); } catch (IOException e) { /* the next one */ }
            }
        }
        bagOf = g;
        log.line(String.format(Locale.ROOT, "bag: %d lists", lists.size()));
    }
    /** What a collection's list calls this: a letter and a number, without upgrades and affinities */
    static String key(int id) {
        int v = id & 0x0FFFFFFF;
        switch (id >>> 28) {
            case 0: return "w" + v / 10000; case 1: return "a" + v; case 2: return "t" + v; case 8: return "x" + v;
            default: return v >= 200000 && v < 300000 ? "s" + v / 1000 * 1000 : "g" + v;
        }
    }
    private HashSet<String> bagWas = new HashSet<>();
    /** Everything carried or in the chest that was there at the last reading too, or null */
    HashSet<String> bag(long now) {
        if (base == 0 || failed) return null;
        try {
            long g = pointer(pointer(base + GAME) + 8);
            if (g != bagOf || lists.isEmpty() || bagTurns++ % 6 == 5) { if (now < bagTry) return null; bagTry = now + 9000; if (g != bagOf) bagWas.clear(); findLists(g); }
            HashSet<String> out = new HashSet<>();
            for (long at : lists) {
                boolean on = true;
                for (int part = 0; part < 21 && on; part++) {
                    byte[] b; try { b = bytes(at + part * 3072L, 3072); } catch (IOException e) { break; }
                    for (int o = 0; o < 3072 && on; o += 24) if (held(b, o)) out.add(key(i32(b, o + 4))); else on = none(b, o);   // another shape: the list is over
                }
            }
            bagWords = lists.isEmpty() ? "not found" : out.size() + " kinds in " + lists.size() + (lists.size() == 1 ? " list" : " lists");
            HashSet<String> both = new HashSet<>(out); both.retainAll(bagWas); bagWas = out;
            return both.isEmpty() ? null : both;
        } catch (IOException e) { return null; }
    }
    /** A mark for the character being played, made from the name (PC: 16 letters at +0x9C); "0" when there is none */
    String character() {
        try {
            byte[] b = bytes(pointer(pointer(base + GAME) + 8) + 0x9C, 32); int h = 7, n = 0;
            for (; n < 16; n++) { int c = b[2 * n] & 255 | (b[2 * n + 1] & 255) << 8; if (c == 0) break; if (c < 32 || c >= 0xD800 && c < 0xF900 || c >= 0xFFF0) return "0"; h = h * 31 + c; }
            return n == 0 ? "0" : Integer.toHexString(h);
        } catch (IOException e) { return "0"; }
    }
    int listAt() { return slotsAt; }
    boolean itemsFound() { return slotsAt != NONE; }

    // ---- what a next version needs when a shape was not recognized: the raw words, once, in the game's log ----

    private final HashSet<String> dumped = new HashSet<>();
    private void dump(String what, long at, int from, int len) throws IOException {
        if (!dumped.add(what)) return;
        byte[] b = bytes(at + from, len);
        log.line(what + ": not recognized, words follow");
        for (int o = 0; o < len; o += 32) {
            StringBuilder s = new StringBuilder(String.format(Locale.ROOT, "%s +%04x", what, from + o));
            boolean any = false;
            for (int k = 0; k < 32; k += 4) { int v = i32(b, o + k); any |= v != 0; s.append(String.format(Locale.ROOT, " %08x", v)); }
            if (any) log.line(s.toString());
        }
    }
}
