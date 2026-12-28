package dev.nxnative.android;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;

/** What the second screen keeps: its settings, buttons, notes, quest ticks, pins and the ground walked, as text files in one folder; and the guide lists from the APK's assets */
final class ThorStore {
    static final class Button { String name; int act; Button(String name, int act) { this.name = name; this.act = act; } }
    static final class Pin { int kind; float x, z; String name; }
    static final int PIN_MINE = 0, PIN_GRACE = 1, PIN_BOSS = 2, PIN_DEATH = 3;
    static final class Quest { String name, start, warning; final List<String> steps = new ArrayList<>(); final List<Integer> flags = new ArrayList<>(); }
    static final class Region { String name; final List<Boss> bosses = new ArrayList<>(); }
    static final class Boss { int flag; String name, place; }
    /** One area's ground: 32 m cells walked near, pins, and how the user's picture lies on it (metres to picture: scale, then offsets) */
    static final class Area { final HashSet<Long> cells = new HashSet<>(); final List<Pin> pins = new ArrayList<>(); float scale, dx, dz; boolean dirty; }

    final File dir;
    final Properties set = new Properties();
    final List<Button> buttons = new ArrayList<>();
    final List<String> notes = new ArrayList<>();
    final HashSet<String> ticks = new HashSet<>();
    final HashMap<Integer, Area> areas = new HashMap<>();
    final List<Quest> quests = new ArrayList<>();
    final List<Region> regions = new ArrayList<>();
    final HashMap<Integer, String> items = new HashMap<>(), bossNames = new HashMap<>();
    int[] graces = new int[0];
    private boolean dirty;

    ThorStore(File dir) { this.dir = dir; dir.mkdirs(); }

    static List<String> lines(InputStream in) throws IOException {
        List<String> out = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"))) { String l; while ((l = r.readLine()) != null) if (!l.isEmpty() && l.charAt(0) != '#') out.add(l); }
        return out;
    }
    private List<String> file(String name) {
        File f = new File(dir, name);
        if (f.isFile()) try { return lines(new FileInputStream(f)); } catch (IOException e) { /* as new */ }
        return new ArrayList<>();
    }
    void write(String name, List<String> l) throws IOException {   // whole or not at all
        File t = new File(dir, name + ".tmp"), f = new File(dir, name);
        try (FileOutputStream o = new FileOutputStream(t)) { for (String s : l) o.write((s + "\n").getBytes("UTF-8")); o.getFD().sync(); }
        if (!t.renameTo(f)) throw new IOException("cannot replace " + f);
    }
    private static String flat(String s) { return s.replace('\t', ' ').replace('\n', ' '); }

    /** Each item's picture number in the game */
    final java.util.HashMap<Integer, Integer> icons = new java.util.HashMap<>();

    void guide(InputStream q, InputStream b, InputStream g, InputStream i, InputStream p1, InputStream w1) throws IOException {
        Quest at = null;
        for (String l : lines(q)) {
            if (l.startsWith("= ")) {
                String[] p = l.substring(2).split(" \\| ");
                at = new Quest(); at.name = p[0]; at.start = p[1]; at.warning = p[2].equals("-") ? "" : p[2]; quests.add(at);
            } else if (at != null) {
                int o = l.lastIndexOf(" [");
                at.flags.add(o > 0 ? Integer.valueOf(l.substring(o + 2, l.length() - 1)) : 0);
                at.steps.add(o > 0 ? l.substring(0, o) : l);
            }
        }
        Region r = null;
        for (String l : lines(b)) {
            if (l.charAt(0) == '@') { r = new Region(); r.name = l.substring(1); regions.add(r); continue; }
            String[] p = l.split("\t", -1);
            Boss x = new Boss(); x.flag = Integer.parseInt(p[0]); x.name = p[1]; x.place = p[2]; r.bosses.add(x); bossNames.put(x.flag, x.name);
        }
        List<String> gl = lines(g); graces = new int[gl.size()];
        for (int k = 0; k < graces.length; k++) graces[k] = Integer.parseInt(gl.get(k));
        for (String l : lines(i)) { int t = l.indexOf('\t'); items.put(Integer.valueOf(l.substring(0, t)), l.substring(t + 1)); }
        for (String l : lines(p1)) { int t = l.indexOf('\t'); icons.put(Integer.valueOf(l.substring(0, t)), Integer.valueOf(l.substring(t + 1))); }
        for (String l : lines(w1)) {
            String[] p = l.split("\t");
            if (p[0].equals("spell")) { if (p[2].equals("1")) prayers.add(Integer.valueOf(p[1])); else sorceries.add(Integer.valueOf(p[1])); continue; }
            Weapon x = new Weapon(); x.icon = Integer.parseInt(p[1]); x.kind = Integer.parseInt(p[2]); x.name = p[3]; weapons.put(Integer.valueOf(p[0]), x);
        }
    }
    static final class Weapon { int icon, kind; String name; }
    static final int STAFF = 57, SEAL = 61;
    /** By their number without the upgrade and the affinity; those of the expansion are not in the list */
    final java.util.HashMap<Integer, Weapon> weapons = new java.util.HashMap<>(); final java.util.HashSet<Integer> prayers = new java.util.HashSet<>(), sorceries = new java.util.HashSet<>();
    Weapon weapon(int id) { return weapons.get(id / 10000); }
    /** Which hand casts this spell: 2 right, 1 left, 0 neither. A weapon not in the list may be a staff or a seal, and is taken when no known one is there */
    int caster(int spell, int left, int right) {
        int want = prayers.contains(spell) ? SEAL : sorceries.contains(spell) ? STAFF : 0;
        for (int pass = 0; pass < 2; pass++) for (int hand = 2; hand >= 1; hand--) {
            int id = hand == 2 ? right : left; if (id <= 0) continue; Weapon w = weapon(id);
            if (pass == 0 ? w != null && (w.kind == want || want == 0 && (w.kind == STAFF || w.kind == SEAL)) : w == null) return hand;
        }
        return 0;
    }

    void load() {
        for (String l : file("settings.txt")) { int e = l.indexOf('='); if (e > 0) set.setProperty(l.substring(0, e), l.substring(e + 1)); }
        for (String l : file("buttons.txt")) {
            int t = l.indexOf('\t');
            try { int a = Integer.parseInt(l.substring(0, t)); if (a >= 0 && a < ThorPanel.ACTS.length) buttons.add(new Button(l.substring(t + 1), a)); } catch (RuntimeException e) { /* a line edited by hand */ }
        }
        if (buttons.isEmpty()) for (int a : ThorPanel.FIRST) buttons.add(new Button("", a));
        notes.addAll(file("notes.txt")); ticks.addAll(file("quests.txt"));
    }

    String get(String k, String or) { return set.getProperty(k, or); }
    int num(String k, int or) { try { return Integer.parseInt(set.getProperty(k)); } catch (RuntimeException e) { return or; } }
    boolean on(String k, boolean or) { return "1".equals(set.getProperty(k, or ? "1" : "0")); }
    synchronized void put(String k, Object v) { set.setProperty(k, String.valueOf(v)); dirty = true; }
    synchronized void touch() { dirty = true; }

    /** Another picture or another key for each tick: the quest's name and the step's number */
    static String key(Quest q, int step) { return q.name + "\t" + step; }

    synchronized Area area(int id) {
        Area a = areas.get(id);
        if (a != null) return a;
        a = new Area();
        for (String l : file("map-" + id + ".txt")) {
            String[] p = l.split("\t", -1);
            try {
                if (p[0].equals("c")) for (int k = 1; k < p.length; k++) a.cells.add(Long.valueOf(p[k]));
                else if (p[0].equals("p")) { Pin n = new Pin(); n.kind = Integer.parseInt(p[1]); n.x = Float.parseFloat(p[2]); n.z = Float.parseFloat(p[3]); n.name = p[4]; a.pins.add(n); }
                else if (p[0].equals("i")) { a.scale = Float.parseFloat(p[1]); a.dx = Float.parseFloat(p[2]); a.dz = Float.parseFloat(p[3]); }
            } catch (RuntimeException e) { /* a line edited by hand */ }
        }
        areas.put(id, a);
        return a;
    }
    static long cell(int cx, int cz) { return (long) cx << 32 | cz & 0xFFFFFFFFL; }

    /** The ground around a place is known from now on; true when any of it is new */
    synchronized boolean walk(ThorData.Place p) {
        Area a = area(p.area);
        int cx = (int) Math.floor(p.x / 32), cz = (int) Math.floor(p.z / 32);
        boolean any = false;
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) any |= a.cells.add(cell(cx + x, cz + z));
        a.dirty |= any;
        return any;
    }
    synchronized void pin(int area, int kind, float x, float z, String name) {
        Area a = area(area);
        if (kind == PIN_DEATH) for (int i = a.pins.size() - 1; i >= 0; i--) if (a.pins.get(i).kind == PIN_DEATH) a.pins.remove(i);
        Pin p = new Pin(); p.kind = kind; p.x = x; p.z = z; p.name = flat(name); a.pins.add(p); a.dirty = true;
    }
    synchronized void unpin(int area, Pin p) { Area a = area(area); a.pins.remove(p); a.dirty = true; }
    /** An area turned out to lie at an offset of the world's frame: what was kept for it moves there */
    synchronized void move(int from, int to, float dx, float dz) {
        Area a = area(from), b = area(to);
        for (Long c : a.cells) b.cells.add(cell((int) Math.floor(((int) (c >> 32) * 32 + 16 + dx) / 32), (int) Math.floor(((int) (long) c * 32 + 16 + dz) / 32)));
        for (Pin p : a.pins) { p.x += dx; p.z += dz; b.pins.add(p); }
        if (a.cells.isEmpty() && a.pins.isEmpty()) return;
        a.cells.clear(); a.pins.clear(); a.dirty = b.dirty = true;
    }
    synchronized void clearDeath() { for (Area a : areas.values()) for (int i = a.pins.size() - 1; i >= 0; i--) if (a.pins.get(i).kind == PIN_DEATH) { a.pins.remove(i); a.dirty = true; } }

    /** Writes what changed; called from the data thread every few seconds and when the game's screen goes. The lists are taken under the lock, the files written outside it */
    void save() throws IOException {
        HashMap<String, List<String>> out = new HashMap<>();
        synchronized (this) {
            if (dirty) {
                List<String> l = new ArrayList<>();
                for (String k : set.stringPropertyNames()) l.add(k + "=" + flat(set.getProperty(k)));
                out.put("settings.txt", l);
                l = new ArrayList<>(); for (Button b : buttons) l.add(b.act + "\t" + flat(b.name));
                out.put("buttons.txt", l);
                out.put("notes.txt", new ArrayList<>(notes)); out.put("quests.txt", new ArrayList<>(ticks));
                dirty = false;
            }
            for (Integer id : areas.keySet()) {
                Area a = areas.get(id);
                if (!a.dirty) continue;
                List<String> l = new ArrayList<>();
                if (a.scale != 0) l.add("i\t" + a.scale + "\t" + a.dx + "\t" + a.dz);
                for (Pin p : a.pins) l.add("p\t" + p.kind + "\t" + p.x + "\t" + p.z + "\t" + p.name);
                StringBuilder s = new StringBuilder("c"); int n = 0;
                for (Long c : a.cells) { s.append('\t').append(c); if (++n % 200 == 0) { l.add(s.toString()); s = new StringBuilder("c"); } }
                if (s.length() > 1) l.add(s.toString());
                out.put("map-" + id + ".txt", l); a.dirty = false;
            }
        }
        synchronized (out) { for (String name : out.keySet()) write(name, out.get(name)); }
    }

    // ---- runes: what a death left behind ----

    private int last = -1, alive;
    private boolean dead;
    int deaths;
    /** No character (a load, the title screen): the next reading starts afresh */
    void away() { last = -1; }
    /** One reading of the character. Returns 1 at a death, 2 when the dropped runes are back (or were never lost), else 0 */
    int runes(int hp, int runes) {
        if (runes < 0) return 0;
        int dropped = num("dropped", 0);
        if (hp <= 0) {
            if (dead || last < 0) return 0;
            dead = true; deaths++;
            put("dropped", Math.max(last, runes));   // an older stain is gone with this death
            return 1;
        }
        if (dead) { dead = false; alive = 10; }
        if (alive > 0) {   // the first two seconds after a respawn only settle the count
            last = runes;
            if (--alive == 0 && dropped > 0 && runes >= dropped) { put("dropped", 0); return 2; }
            return 0;
        }
        boolean got = dropped > 0 && last >= 0 && runes - last >= dropped;
        last = runes;
        if (got) put("dropped", 0);
        return got ? 2 : 0;
    }
}
