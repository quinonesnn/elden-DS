package dev.nxnative.android;

import java.io.IOException;
import java.io.RandomAccessFile;

/**
 * Effects switched off for good: the game picks a row of a table for each graphics setting, and even its lowest row may leave an effect on. The switch in those rows is cleared, and the
 * game is made to take the row anew, by asking for another one and back, its own way. Only in this run's memory; nothing of the game's files or save. No Android classes.
 */
final class ThorFx {
    static final class Effect { final String key, name, note; final int field; final int[] at; boolean want; String state = "";
        Effect(String key, int field, int[] at, String name, String note) { this.key = key; this.field = field; this.at = at; this.name = name; this.note = note; } }
    interface Host { void field(int field, int index); void restore(); }
    final Effect[] effects = {
        new Effect("fog", 12, new int[] {0, 28}, "Volumetric fog", "Mist and light shafts. The view gets clearer"),
        new Effect("ssr", 9, new int[] {8}, "Screen reflections", "Reflections in water and wet ground"),
        new Effect("ssao", 2, new int[] {0}, "Ambient occlusion", "Soft shadows in corners"),
        new Effect("blur", 4, new int[] {0, 1}, "Motion blur", ""),
        new Effect("dof", 3, new int[] {0}, "Depth of field", "Blurred backgrounds")};
    private static final int[][] SHAPE = {{0, 8, 0}, {0x28, 2, 8}, {0x32, 7, 0xa}, {0x58, 12, 0x14}, {0x94, 20, 0x20}, {0xf8, 28, 0x34}, {0x184, 12, 0x50}, {0x1c0, 40, 0x5c}, {0x288, 1, 0x84}, {0x290, 28, 0x88}, {0x31c, 1, 0xa4}, {0x321, 3, 0xa5}, {0x330, 36, 0xa8}};   // from, size, to
    private static final long HOLDER = 0xc6bfab0L, KIND = 0x3f3a6c0L;
    private final String path; private final Host host; long base; private RandomAccessFile mem;
    private long table, applied; private byte[] first;
    private int step, field, back, other; private long since; private Effect at; private boolean on;
    String problem = "";

    ThorFx(String path, Host host) { this.path = path; this.host = host; }
    boolean busy() { return step != 0; }
    private byte[] read(long a, int n) throws IOException { if (mem == null) mem = new RandomAccessFile(path, "r"); byte[] b = new byte[n]; mem.seek(a); mem.readFully(b); return b; }
    private void write(long a, int v) throws IOException { try (RandomAccessFile f = new RandomAccessFile(path, "rw")) { f.seek(a); f.write(v); } }
    private static long i64(byte[] b, int o) { long v = 0; for (int i = 7; i >= 0; i--) v = v << 8 | b[o + i] & 255; return v & 0x00FFFFFFFFFFFFFFL; }
    private static int i32(byte[] b, int o) { return b[o] & 255 | (b[o + 1] & 255) << 8 | (b[o + 2] & 255) << 16 | (b[o + 3] & 255) << 24; }
    private static int spot(Effect e, int row, int i) { return SHAPE[e.field][0] + SHAPE[e.field][1] * row + e.at[i]; }

    /** The table, if it is the one known: every switch a yes or no, and the fog's sizes such as they can be */
    private boolean find() throws IOException {
        if (base == 0) return false;
        long o = i64(read(base + HOLDER, 8), 0); if (o < 0x10000 || (o & 7) != 0 || i64(read(o, 8), 0) != base + KIND) return false;
        byte[] h = read(o + 0x139a8 + 64, 16); long t = i64(h, 0), a = i64(h, 8); if (t < 0x10000 || a < 0x10000) return false;
        if (t == table && first != null) { applied = a; return true; }
        byte[] b = read(t, 0x470);
        for (Effect e : effects) for (int r = 0; r < 5; r++) for (int i = 0; i < e.at.length; i++) if ((b[spot(e, r, i)] & 255) > 1) { problem = "Not on this version of the game"; return false; }
        for (int r = 0; r < 5; r++) for (int i = 0; i < 4; i++) { int v = i32(b, SHAPE[12][0] + 36 * r + 12 + 4 * i); if (v < 1 || v > 64) { problem = "Not on this version of the game"; return false; } }
        table = t; applied = a; first = b; problem = ""; return true;
    }
    private void put(Effect e, int row, boolean off) throws IOException { for (int i = 0; i < e.at.length; i++) { int s = spot(e, row, i); write(table + s, off ? 0 : first[s]); } }
    private boolean done(Effect e, byte[] now) { for (int r = 0; r < 5; r++) for (int i = 0; i < e.at.length; i++) { int s = spot(e, r, i); if (now[s] != (e.want ? 0 : first[s])) return false; } return true; }

    /** A few times a second in the world. state: the settings in force, a digit each and more after, as the engine says. True when something was finished */
    boolean tick(String state, long now) {
        boolean ready = state != null && state.matches("(?s)[0-4]{13}[OC].*") && !state.contains("...");
        try {
            if (step == 0) {
                if (!ready || !find()) return false;
                byte[] b = read(table, 0x470), a = read(applied, 0xe8);
                for (Effect e : effects) {
                    int row = state.charAt(e.field) - '0'; boolean plain = false; for (int i = 0; i < e.at.length; i++) plain |= first[spot(e, row, i)] != 0;
                    boolean shows = false; for (int i : e.at) shows |= a[SHAPE[e.field][2] + i] != 0;
                    if (!e.state.startsWith("Did not")) e.state = !plain ? "Already off at your graphics settings" : shows ? "" : "Off now";
                }
                for (Effect e : effects) if (!done(e, b) && !e.state.startsWith("Did not")) {
                    at = e; on = e.want; field = e.field; back = state.charAt(field) - '0'; other = back > 0 ? back - 1 : 1; step = 1; since = now; e.state = "Changing\u2026"; host.field(field, other); return false;
                }
                return false;
            }
            if (now - since < 350) return false;
            boolean there = ready && state.charAt(field) - '0' == (step == 1 ? other : back);
            if (!there) { if (now - since < 8000) return false; return fail("Did not take. Turn it off and on to try again"); }
            if (step == 1) { put(at, back, on); step = 2; since = now; host.field(field, back); return false; }   // the row nobody uses just now, then back to it
            for (int r = 0; r < 5; r++) if (r != back) put(at, r, on);
            at.state = ""; step = 0; return true;
        } catch (IOException | RuntimeException e) { problem = String.valueOf(e); return step != 0 && fail("Did not work here: " + e.getMessage()); }
    }
    private boolean fail(String why) {
        step = 0; at.state = why; at.want = false;
        if (first != null) try { for (int r = 0; r < 5; r++) put(at, r, false); } catch (IOException e) { /* could not be written to begin with */ }
        host.restore(); return true;
    }
    void want(Effect e, boolean off) { e.want = off; if (e.state.startsWith("Did not")) e.state = ""; }
}
