package dev.nxnative.android;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/**
 * The characters around the player, read from the game's memory: who, where, how high, alive.
 * Only reads. Where the list lies is found at run time, and nothing is trusted that does not point back at its owner.
 */
final class ThorFolk {
    static final class Near { int id, hp, max; float x, y, z, up; double d; String name; boolean dead() { return max > 0 && hp <= 0; } }

    private static final long WORLD = 0x4623660L; private static final int PLAYER = 0x1EB90, MODULES = 0x190, HP = 0x160;
    final HashMap<Integer, String> names = new HashMap<>(); private final HashMap<Integer, String> kinds = new HashMap<>();   // by number, and by number without its last four digits
    private final String path; private RandomAccessFile mem; long base, size;
    private long world, player; private int list = -1, body = -1, spot = -1, who = 0x60; private long next; private int tries;
    private long[] sets = null;
    private final HashSet<Integer> wrong = new HashSet<>(); private int right, off;
    private float px, py, pz, bx, by, bz; private boolean had; private int area;
    /** How far the search came, for the Stats page */
    volatile String state = "Waiting for your character"; volatile List<Near> near = new ArrayList<>();

    ThorFolk(String path) { this.path = path; }
    void names(List<String> lines) { for (String l : lines) { String[] p = l.split("\t"); if (p.length < 2) continue; String n = ThorStore.key(p[0]); for (String i : p[1].split(",")) names.put(Integer.valueOf(i), n); if (p.length > 2) for (String i : p[2].split(",")) kinds.put(Integer.valueOf(i), n); } }
    /** The list was read and its places follow the player's own */
    boolean sure() { return right >= 1; }

    private byte[] bytes(long a, int n) throws IOException { if (mem == null) mem = new RandomAccessFile(path, "r"); byte[] b = new byte[n]; mem.seek(a); mem.readFully(b); return b; }
    private static int i32(byte[] b, int o) { return b[o] & 255 | (b[o + 1] & 255) << 8 | (b[o + 2] & 255) << 16 | (b[o + 3] & 255) << 24; }
    private static long i64(byte[] b, int o) { return i32(b, o) & 0xFFFFFFFFL | (long) i32(b, o + 4) << 32; }
    private static float f32(byte[] b, int o) { return Float.intBitsToFloat(i32(b, o)); }
    private static long clean(long p) { return p & 0x00FFFFFFFFFFFFFFL; }
    private static boolean points(long p) { return p >= 0x10000 && p < 1L << 48 && (p & 7) == 0; }
    private long pointer(long a) throws IOException { long p = clean(i64(bytes(a, 8), 0)); if (!points(p)) throw new IOException("no object"); return p; }

    /** A character: made by the game's own code, and its data names it as the owner */
    private boolean character(long p) {
        try {
            long v = clean(i64(bytes(p, 8), 0)); if (v < base || v >= base + size) return false;
            return clean(i64(bytes(pointer(pointer(p + MODULES)) + 8, 8), 0)) == p;
        } catch (IOException e) { return false; }
    }

    private void find() throws IOException {
        list = -1; sets = null; int best = 0;
        byte[] b = bytes(world + 0x1D000, 0x4000);
        for (int o = 0; o + 24 <= b.length; o += 8) {   // a list by distance: begin, end, room; 16 bytes each
            long s = clean(i64(b, o)), e = clean(i64(b, o + 8)), r = clean(i64(b, o + 16));
            if (!points(s) || e <= s || r < e || (e - s) % 16 != 0 || (r - s) / 16 > 4096) continue;
            int n = (int) ((e - s) / 16), good = 0; byte[] l; try { l = bytes(s, Math.min(n, 64) * 16); } catch (IOException x) { continue; }
            for (int i = 0; i * 16 < l.length; i++) { long c = clean(i64(l, i * 16)); if (points(c) && character(c)) good++; }
            if (good * 2 > l.length / 16 && good > best) { best = good; list = 0x1D000 + o; }
        }
        if (best > 1) return;
        list = -1; HashSet<Long> seen = new HashSet<>(); ArrayList<Long> f = new ArrayList<>();   // else the sets they are kept in: an object with a pointer to slots of 16 bytes
        byte[] w = bytes(world, 0x1F000);
        for (int o = 0; o < w.length; o += 8) {
            long q = clean(i64(w, o)); if (!points(q) || !seen.add(q) || q == player) continue;
            try {
                byte[] h = bytes(q, 0x40); long v = clean(i64(h, 0)); if (v < base || v >= base + size) continue;
                for (int k = 8; k < 0x40; k += 8) {
                    long t = clean(i64(h, k)); if (!points(t)) continue;
                    byte[] l; try { l = bytes(t, 32 * 16); } catch (IOException x) { continue; }
                    boolean any = false; for (int i = 0; i < 32 && !any; i++) { long c = clean(i64(l, i * 16)); any = points(c) && c != player && character(c); }
                    if (any) { f.add(t); break; }
                }
            } catch (IOException e) { /* not one */ }
        }
        if (!f.isEmpty()) { sets = new long[f.size()]; for (int i = 0; i < sets.length; i++) sets[i] = f.get(i); }
    }

    private List<Long> all() throws IOException {
        ArrayList<Long> r = new ArrayList<>(); HashSet<Long> seen = new HashSet<>(); seen.add(player);
        if (list >= 0) {
            byte[] h = bytes(world + list, 16); long s = clean(i64(h, 0)), e = clean(i64(h, 8)); if (!points(s) || e < s || e - s > 4096 * 16) throw new IOException("list");
            byte[] l = bytes(s, (int) Math.min(e - s, 300 * 16)); for (int i = 0; i + 16 <= l.length; i += 16) { long c = clean(i64(l, i)); if (points(c) && seen.add(c)) r.add(c); }
        } else if (sets != null) for (long t : sets) try { byte[] l = bytes(t, 64 * 16); for (int i = 0; i < l.length; i += 16) { long c = clean(i64(l, i)); if (points(c) && seen.add(c)) r.add(c); } } catch (IOException e) { /* gone */ }
        return r;
    }

    /** The part of a character that moves: names its owner too */
    private long body(long c) throws IOException {
        long m = pointer(c + MODULES);
        if (body >= 0) { long p = pointer(m + body); if (clean(i64(bytes(p + 8, 8), 0)) != c) throw new IOException("body"); return p; }
        for (int k : new int[] {0x68, 0x60, 0x70, 0x58, 0x78, 0x50, 0x80}) try {
            long p = pointer(m + k); byte[] b = bytes(p, 0x140); if (clean(i64(b, 8)) != c) continue;
            int o = spot(b); if (o < 0) continue; body = k; spot = o; return p;
        } catch (IOException e) { /* the next */ }
        throw new IOException("body");
    }
    private int spot(byte[] b) {   // where it is and where it just was: twice almost the same, and no direction
        for (int o = 0x40; o + 32 <= b.length; o += 16) {
            if (wrong.contains(o)) continue; float x = f32(b, o), y = f32(b, o + 4), z = f32(b, o + 8), w = f32(b, o + 12), n = x * x + y * y + z * z;
            if (!(n > 4 && n < 1e10f) || Math.abs(n + w * w - 1) < 0.05f || Math.abs(x) < 1e-3f || Math.abs(z) < 1e-3f) continue;
            if (Math.abs(f32(b, o + 16) - x) + Math.abs(f32(b, o + 20) - y) + Math.abs(f32(b, o + 24) - z) < 4) return o;
        }
        return -1;
    }

    /** Once a second. raw: the player's place as the game has it, p the same on the map */
    void look(ThorData.Place raw, ThorData.Place p, long now) {
        if (base == 0 || raw == null || p == null) { near = new ArrayList<>(); had = false; return; }
        String step = "1 of 4: the world";
        try {
            long w = pointer(base + WORLD), c = pointer(w + PLAYER);
            if (w != world || c != player) { world = w; player = c; list = -1; sets = null; next = 0; tries = 0; had = false; }
            step = "2 of 4: your own character"; if (!character(player)) throw new IOException("owner");
            long me = body(player); byte[] m = bytes(me + spot, 12); float x = f32(m, 0), y = f32(m, 4), z = f32(m, 8);
            if (had && area == raw.area) {   // its steps have to be the player's steps
                double a = Math.hypot(raw.x - px, raw.z - pz), d = Math.hypot(raw.x - px - (x - bx), raw.z - pz - (z - bz));
                if (a > 2.5 && a < 40) { if (d < 1 + a * 0.3) { right = Math.min(right + 1, 9); off = 0; } else if (++off >= 3) { wrong.add(spot); if (wrong.size() > 8) wrong.clear(); body = spot = -1; right = off = 0; had = false; throw new IOException("steps"); } }
                if (a > 2.5) { px = raw.x; pz = raw.z; bx = x; bz = z; }
            } else { had = true; area = raw.area; px = raw.x; pz = raw.z; bx = x; bz = z; }
            step = "3 of 4: the list of characters";
            if (list < 0 && sets == null && now >= next) { find(); next = now + (++tries < 6 ? 4000 : 30000); }
            if (list < 0 && sets == null) throw new IOException("list");
            ArrayList<Near> r = new ArrayList<>(); int seen = 0;
            for (long k : all()) try {
                byte[] h = bytes(k, 0xA0); byte[] b = bytes(body(k) + spot, 12); seen++;
                Near n = new Near(); n.id = i32(h, who);
                if (!names.containsKey(n.id)) for (int o = 0x40; o < 0xA0; o += 4) if (names.containsKey(i32(h, o))) { who = o; n.id = i32(h, o); break; }
                n.name = names.get(n.id); if (n.name == null) n.name = kinds.get(n.id / 10000); float dx = f32(b, 0) - x, dy = f32(b, 4) - y, dz = f32(b, 8) - z; if (!(Math.abs(dx) < 3000 && Math.abs(dy) < 3000 && Math.abs(dz) < 3000)) continue;
                n.x = p.x + dx; n.y = p.y + dy; n.z = p.z + dz; n.up = dy; n.d = Math.sqrt(dx * dx + dz * dz);
                byte[] q = bytes(pointer(pointer(k + MODULES)) + HP, 8); n.hp = i32(q, 0); n.max = i32(q, 4); r.add(n);
            } catch (IOException e) { /* came or went meanwhile */ }
            if (seen == 0 && list >= 0) { if (++empty > 20) { list = -1; empty = 0; } } else empty = 0;
            java.util.Collections.sort(r, new java.util.Comparator<Near>() { @Override public int compare(Near a, Near b) { return (a.name == null) != (b.name == null) ? a.name == null ? 1 : -1 : Double.compare(a.d, b.d); } });
            near = r; state = (sure() ? "Working" : "Walk a few steps to check it") + "   " + where();
        } catch (IOException e) { near = new ArrayList<>(); state = "Stuck at step " + step + "   " + where(); }
    }
    private int empty;
    private String where() { return String.format(Locale.ROOT, "%x %s %x %x %x", list < 0 ? 0 : list, sets == null ? "-" : "s" + sets.length, body & 0xFFF, spot & 0xFFF, who); }

    /** What a look at the memory shows, for when the list is not found: sent back to be understood */
    String report() {
        StringBuilder s = new StringBuilder(state + "\n"); for (Near n : near) s.append(n.id + "\t" + n.name + "\t" + n.d + "\t" + n.up + "\t" + n.hp + "/" + n.max + "\n");
        return s.toString();
    }
}
