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
import java.util.Set;

/** What the second screen keeps: its settings, buttons, notes, quest ticks, pins and the ground walked, as text files in one folder; and the guide lists from the APK's assets */
final class ThorStore {
    static final class Button { String name; int act; Button(String name, int act) { this.name = name; this.act = act; } }
    static final class Pin { int kind; float x, z; String name; }
    static final int PIN_MINE = 0, PIN_GRACE = 1, PIN_BOSS = 2, PIN_DEATH = 3, PIN_FOLK = 4;
    static final class Quest { String name, start, warning; final List<String> steps = new ArrayList<>(); final List<Integer> flags = new ArrayList<>(); }
    static final class Region { String name; final List<Boss> bosses = new ArrayList<>(); }
    /** area 0: not known where; rough: only the 256 m square is */
    static final class Boss { int flag, area; float x, z; boolean rough; String name, place; }
    /** Something to collect: its keys, a kind's letter and a number each (a w weapon, a armor, t talisman, x ash of war, s spirit ash, g the rest); any of them will do */
    static final class Thing { String name; String[] keys; }
    static final class Group { String name; final List<Thing> things = new ArrayList<>(); }
    static final class Spot { String name, sub; int area; float x, z; String key() { return "spot\t" + area + "," + (int) x + "," + (int) z; } }
    static final class Spots { String name; final List<Spot> list = new ArrayList<>(); }
    /** A path's stop: a boss (its flag) or a place to come by (0), someone to talk to (-1) */
    static final class Stop { int flag, area; float x, z; boolean rough; String name; }
    static final class Path { String name, note; final List<Stop> stops = new ArrayList<>(); }
    /** Where the map leads: key is a boss's flag (0 for other things), block the map block it is in when that has a frame of its own */
    static final class Lead { int area, flag, block; float x, z, y = Float.NaN;   // y: how high, where the game shows it
        boolean rough; String name; }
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
                at.flags.add(o <= 0 ? 0 : l.charAt(o + 2) == 'i' ? -Integer.parseInt(l.substring(o + 3, l.length() - 1)) : Integer.valueOf(l.substring(o + 2, l.length() - 1)));   // below 0: an item
                at.steps.add(o > 0 ? l.substring(0, o) : l);
            }
        }
        Region r = null;
        for (String l : lines(b)) {
            if (l.charAt(0) == '@') { r = new Region(); r.name = l.substring(1); regions.add(r); continue; }
            String[] p = l.split("\t", -1);
            Boss x = new Boss(); x.flag = Integer.parseInt(p[0]); x.name = p[1]; x.place = p[2]; if (p.length > 6) { x.area = Integer.parseInt(p[3]); x.x = Float.parseFloat(p[4]); x.z = Float.parseFloat(p[5]); x.rough = p[6].equals("1"); } r.bosses.add(x); bossNames.put(x.flag, x.name);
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
    final List<Group> collect = new ArrayList<>(); final List<Spots> places = new ArrayList<>();
    void lists(InputStream p1, InputStream c1) throws IOException {
        Spots s = null; Group g = null;
        for (String l : lines(p1)) {
            if (l.charAt(0) == '@') { s = new Spots(); s.name = l.substring(1); places.add(s); continue; }
            String[] p = l.split("\t", -1); Spot x = new Spot(); x.name = p[0]; x.sub = p[1]; x.area = Integer.parseInt(p[2]); x.x = Float.parseFloat(p[3]); x.z = Float.parseFloat(p[4]); s.list.add(x);
        }
        for (String l : lines(c1)) {
            if (l.charAt(0) == '@') { g = new Group(); g.name = l.substring(1); collect.add(g); continue; }
            int t = l.indexOf('\t'); Thing x = new Thing(); x.name = l.substring(t + 1); x.keys = l.substring(1, t).split(",");
            for (int i = 0; i < x.keys.length; i++) x.keys[i] = l.charAt(0) + x.keys[i];
            g.things.add(x);
        }
    }

    // ---- what each character has had in the bag: once seen it stays ticked, sold or given away ----

    private final HashMap<String, HashSet<String>> had = new HashMap<>();
    private volatile HashSet<String> mine = new HashSet<>(); private volatile String who = "0"; private boolean hadDirty;
    /** What is in the bag now; true when any of it is new, or it is another character's */
    synchronized boolean found(String character, HashSet<String> bag) {
        boolean other = !character.equals(who); HashSet<String> was = had.get(character);
        if (was != null && was.containsAll(bag)) { if (other) { who = character; mine = was; } return other; }
        HashSet<String> now = new HashSet<>(bag); if (was != null) now.addAll(was);   // a new set: the screen may be reading the old one
        had.put(character, now); who = character; mine = now; hadDirty = true;
        return true;
    }
    /** The character being played, known before the bag is; true when it changed */
    synchronized boolean play(String character) {
        played = true; if (character.equals(who)) return false;
        HashSet<String> h = had.get(character); who = character; mine = h == null ? new HashSet<String>() : h; return true;
    }
    private volatile boolean played;
    boolean has(String key) { return mine.contains(key); }
    private String hand(Thing t) { return "item\t" + who + "\t" + t.keys[0]; }
    boolean has(Thing t) { for (String k : t.keys) if (mine.contains(k)) return true; return ticks.contains(hand(t)); }
    synchronized void tick(Thing t) { String k = hand(t); if (!ticks.remove(k)) ticks.add(k); dirty = true; }

    // ---- paths: stops in order, one after the other ----

    final List<Path> paths = new ArrayList<>();
    void ways(InputStream in) throws IOException {
        Path a = null;
        for (String l : lines(in)) {
            if (l.charAt(0) == '=') { String[] p = l.substring(2).split("\t", -1); a = new Path(); a.name = p[0]; a.note = p[1]; paths.add(a); continue; }
            String[] p = l.split("\t", -1); Stop s = new Stop(); s.flag = Integer.parseInt(p[0]); s.name = p[1]; s.area = Integer.parseInt(p[2]); s.x = Float.parseFloat(p[3]); s.z = Float.parseFloat(p[4]); s.rough = p[5].equals("1"); a.stops.add(s);
        }
    }
    private String mark(Path a, int k) { return "path\t" + who + "\t" + a.name + "\t" + k; }
    /** Each stop: a boss when it is beaten, a place once come by or when anything after it is done; both when ticked by hand */
    boolean[] done(Path a, Set<Integer> flags) {
        int n = a.stops.size(); boolean[] d = new boolean[n]; boolean later = false;
        for (int k = n - 1; k >= 0; k--) { int f = a.stops.get(k).flag; d[k] = ticks.contains(mark(a, k)) || f < 0 && !often(a, k) && ticks.contains(met(a.stops.get(k))) || (f > 0 ? flags != null && flags.contains(f) : later); later |= d[k]; }
        return d;
    }
    /** Someone the path comes back to: having met them says nothing of the later visits */
    private static boolean often(Path a, int k) { String n = a.stops.get(k).name; for (int j = 0; j < a.stops.size(); j++) if (j != k && a.stops.get(j).flag < 0 && a.stops.get(j).name.equals(n)) return true; return false; }
    /** The first stop still to do, or -1 */
    int next(Path a, Set<Integer> flags) { boolean[] d = done(a, flags); for (int k = 0; k < d.length; k++) if (!d[k]) return k; return -1; }
    synchronized void tick(Path a, int k, boolean on) { if (on ? ticks.add(mark(a, k)) : ticks.remove(mark(a, k))) dirty = true; }
    /** Taken back by the player: someone counts as not met either */
    synchronized void untick(Path a, int k) { tick(a, k, false); Stop s = a.stops.get(k); if (s.flag < 0 && ticks.remove(met(s))) dirty = true; ticks.remove("point" + met(s).substring(3)); if (here == k) here = -1; }
    boolean ticked(Path a, int k) { return ticks.contains(mark(a, k)); }
    Path following() { String n = get("path", ""); if (!n.isEmpty()) for (Path a : paths) if (a.name.equals(n)) return a; return null; }
    /** Starts a path, or with null leaves the one being followed */
    synchronized void follow(Path a, Set<Integer> flags) {
        put("path", a == null ? "" : a.name); int k = a == null ? -1 : next(a, flags); lead(k < 0 ? null : to(a.stops.get(k)));
    }
    private Lead to(Stop s) {
        Lead l = new Lead(); l.area = s.area; l.x = s.x; l.z = s.z; l.rough = s.rough; Person q = whom(s); if (q != null && q.live) { l.x = q.lx; l.z = q.lz; l.y = q.ly; l.rough = false; } l.flag = s.flag; l.block = block(s.flag); l.name = s.flag < 0 ? "Speak to " + s.name : s.flag > 0 && on("hidebosses", false) ? "A boss" : s.name; return l;
    }
    static final float NEAR = 40;
    private int here = -1, still; private float hereX, hereZ;   // the stop where someone is being talked to: done once the player stood a while, as one does to talk, or walked off
    /** Done with someone: on the path, and their circle goes too */
    synchronized void spoke(Path a, int k, ThorData.Place p) {
        tick(a, k, true); Stop s = a.stops.get(k); if (s.flag >= 0) return;
        if (ticks.add(met(s))) dirty = true;
        for (Person q : people) if (met(q).equals(met(s))) { mark(q, p); return; }
    }
    private static float near(Stop s) { return s.rough ? 130 : NEAR; }
    /** Follows the player along the path: what to say when the way moves on, or null */
    synchronized String along(ThorData.Place p, Set<Integer> flags) {
        Path a = following(); if (a == null || flags == null || !played) return null;
        int k = next(a, flags);
        if (here != k) here = -1;
        else if (here >= 0 && p != null) { Stop s = a.stops.get(k); Person q = whom(s); boolean known = q != null && (q.live || watched(q)); double d = Math.hypot(s.x - p.x, s.z - p.z);
            still = Math.hypot(hereX - p.x, hereZ - p.z) < 1.5 ? still + 1 : 0; hereX = p.x; hereZ = p.z;
            if (s.area != p.area || d > near(s) + (s.rough ? 0 : 20) && !(q != null && q.live && q.far < 60) || (known ? q.by >= 2 : !s.rough && still >= 4 && d < 30)) { spoke(a, k, p); here = -1; k = next(a, flags); } }
        if (p != null && here < 0) for (int i = k; i >= 0 && i < a.stops.size() && a.stops.get(i).flag <= 0; i++) {   // what comes before the next boss: whichever was come by
            Stop s = a.stops.get(i); if (s.area != p.area || Math.hypot(s.x - p.x, s.z - p.z) >= near(s)) continue;
            boolean again = false; for (int j = 0; i > k && j < i; j++) again |= a.stops.get(j).x == s.x && a.stops.get(j).z == s.z; if (again) continue;   // here once more only after what lies between
            if (s.flag == 0) tick(a, i, true); else { if (i > k) tick(a, i - 1, true); here = i; still = 0; hereX = p.x; hereZ = p.z; }
            k = next(a, flags); break;
        }
        if (k < 0) { put("path", ""); lead(null); return "Path finished: " + a.name; }
        Stop s = a.stops.get(k); Lead l = lead, t = to(s);
        if (l != null && l.area == t.area && l.name.equals(t.name) && l.flag == t.flag && (Math.hypot(l.x - s.x, l.z - s.z) < 300)) {   // the same one: they may have walked, or be seen at last
            if (Math.hypot(l.x - t.x, l.z - t.z) > 4 || l.rough != t.rough) lead(t); else l.y = t.y;
            return null;
        }
        lead(t); return "Next: " + lead.name;
    }

    // ---- people: a circle they are somewhere in, not where ----

    static final class Person { String name, sells; int area; float x, z, cx, cz, r; boolean rough, told;
        volatile boolean live, dead; float lx, ly, lz; int by, stay; double far;   // seen in the game: where, how long the player stood by them, how far off
        volatile boolean in, shown;   // the player is in the circle; was in it and is still near
        /** How far the player is, height too where the game shows it; -1 where only the area is known */
        double off(ThorData.Place p) { if (p == null || p.area != area || rough && !live) return -1; double d = Math.hypot((live ? lx : x) - p.x, (live ? lz : z) - p.z); return live ? Math.hypot(d, ly - p.y) : d; }
        /** How much higher they are, 0 when not known */
        float up(ThorData.Place p) { return live && p != null ? ly - p.y : 0; }
        String hint() { return sells.isEmpty() ? "Someone here has a story to tell" : "Someone here sells " + sells; } }
    final List<Person> people = new ArrayList<>();
    void folk(InputStream in) throws IOException {
        for (String l : lines(in)) {
            String[] p = l.split("\t", -1); Person x = new Person(); x.name = p[0]; x.sells = p[1]; x.area = Integer.parseInt(p[2]); x.x = Float.parseFloat(p[3]); x.z = Float.parseFloat(p[4]); x.rough = p[5].equals("1");
            int h = (x.name.hashCode() * 31 + (int) x.x * 17 + (int) x.z) * 0x9E3779B1; double turn = (h >>> 24) / 256.0 * 2 * Math.PI, off = x.rough ? 30 : 40 + (h >>> 16 & 255) / 256.0 * 40;   // always the same, never the middle
            x.cx = x.x + (float) (Math.cos(turn) * off); x.cz = x.z + (float) (Math.sin(turn) * off); x.r = x.rough ? 180 : 110; people.add(x);
        }
    }
    private String met(Person x) { return "met\t" + who + "\t" + x.area + "," + (int) x.x + "," + (int) x.z + "\t" + x.name; }
    private String met(Stop s) { return "met\t" + who + "\t" + s.area + "," + (int) s.x + "," + (int) s.z + "\t" + s.name; }
    /** Someone found: from now on a point on the map, once (one that was removed stays away). Who is only roughly known stands where the player does */
    private void mark(Person q, ThorData.Place p) {
        String k = "point" + met(q).substring(3); if (ticks.contains(k)) return;
        boolean by = p != null && p.area == q.area && Math.hypot(q.x - p.x, q.z - p.z) < 200; if (q.rough && !by && !q.live) return;
        ticks.add(k); dirty = true; float x = q.live ? q.lx : q.rough ? p.x : q.x, z = q.live ? q.lz : q.rough ? p.z : q.z; String n = flat(q.sells.isEmpty() ? q.name : q.name + ", sells " + q.sells);
        for (Pin o : area(q.area).pins) if (o.kind == PIN_FOLK && o.name.equals(n) && Math.hypot(o.x - x, o.z - z) < 200) return;   // another character met them there
        pin(q.area, PIN_FOLK, x, z, n);
    }
    synchronized void found(Person q, ThorData.Place p) { meet(q); mark(q, p); }
    synchronized void meet(Person x) { if (ticks.add(met(x))) dirty = true; }
    /** The circles to show: those walked into and not left far behind, of people not found yet */
    List<Person> around(int area, float x, float z) {
        List<Person> l = new ArrayList<>(); if (!on("people", true)) return l;
        for (Person q : people) if (q.shown && !q.dead && q.area == area && !ticks.contains(met(q))) l.add(q);
        return l;
    }
    /** What to say when one comes near, or null; standing with someone counts as found */
    private Person whom(Stop s) { if (s.flag < 0) { String m = met(s); for (Person q : people) if (met(q).equals(m)) return q; } return null; }
    private float stoodX, stoodZ; private boolean sees; private final Set<String> knows = new HashSet<>();
    static String key(String n) { return n.endsWith("Merchant") ? "Merchant" : n.equals("Irina") ? "Hyetta" : n; }   // those the game does not tell apart
    private static String key(Person q) { return key(q.name); }
    /** The game says who is around: then nobody counts as met without being there */
    private boolean watched(Person q) { return sees && knows.contains(key(q)); }
    /** Who the game has around the player; null when that can't be read */
    synchronized void seen(List<ThorFolk.Near> l, java.util.Collection<String> names, ThorData.Place p) {
        sees = l != null && p != null; if (knows.isEmpty()) knows.addAll(names);
        for (Person q : people) {
            q.live = false; ThorFolk.Near n = null; double best = q.rough ? 260 : 160;
            if (sees && q.area == p.area && Math.hypot(q.x - p.x, q.z - p.z) < 500) for (ThorFolk.Near o : l) if (key(q).equals(o.name)) { double d = Math.hypot(o.x - q.x, o.z - q.z); if (d < best) { best = d; n = o; } }
            if (n == null) {   // not seen by name, but standing where they should be: beside someone who talks, or for a while
                boolean near = sees && !q.rough && q.area == p.area && Math.hypot(q.x - p.x, q.z - p.z) < 40, one = false; q.dead = false;
                if (near) for (ThorFolk.Near o : l) one |= o.name == null && o.id / 1000000 == 523 && !o.dead() && o.d < 4.5 && Math.abs(o.up) < 2.5;
                q.by = 0; q.stay = one || near && Math.hypot(q.x - p.x, q.z - p.z) < 12 && Math.hypot(p.x - stoodX, p.z - stoodZ) < 1.5 ? q.stay + (one ? 2 : 1) : 0; if (q.stay >= 5) q.by = 2;
                continue;
            }
            q.stay = 0;
            q.dead = n.dead(); if (q.dead) { q.by = 0; continue; }
            q.live = true; q.lx = n.x; q.ly = n.y; q.lz = n.z; q.far = n.d; q.by = n.d < 4.5 && Math.abs(n.up) < 2.5 ? q.by + 1 : 0;
            if (Math.hypot(q.lx - q.cx, q.lz - q.cz) > q.r - 12) { float dx = q.cx - q.x, dz = q.cz - q.z; q.r = 110; q.cx = q.lx + dx; q.cz = q.lz + dz; }   // the circle goes along
        }
        if (p != null) { stoodX = p.x; stoodZ = p.z; }
    }
    boolean turned;   // a circle came, went or changed at the last look
    synchronized String passing(ThorData.Place p) {
        if (p == null || !played) return null; String say = null;
        turned = false;
        for (Person q : people) {
            double d = q.area != p.area ? 1e9 : Math.hypot(q.cx - p.x, q.cz - p.z); boolean in = d < q.r, shown = in || q.shown && d < q.r + 150;
            turned |= in != q.in || shown != q.shown; q.in = in; q.shown = shown;
            if (!in || !on("people", true)) continue;
            if (q.live || watched(q) ? q.by >= 2 : !q.rough && Math.hypot(q.x - p.x, q.z - p.z) < 20) { int n = ticks.size(); found(q, p); turned |= ticks.size() != n; continue; }
            if (q.dead || ticks.contains(met(q))) continue;
            if (!q.told) { q.told = true; if (say == null) say = q.hint(); }
        }
        return say;
    }

    // ---- where the map leads ----

    volatile Lead lead;
    synchronized void lead(Lead l) { lead = l; put("leaditem", ""); put("lead", l == null ? "" : l.area + "|" + l.x + "|" + l.z + "|" + (l.rough ? 1 : 0) + "|" + l.flag + "|" + l.block + "|" + l.name); }
    /** The block a boss's own room is in (30020800: 300200), 0 for those under the open sky */
    static int block(int flag) { return flag > 0 && flag < 100000000 ? flag / 1000000 * 10000 + flag / 10000 % 100 * 100 : 0; }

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
        for (String l : file("found.txt")) { int t = l.indexOf('\t'); if (t <= 0) continue; HashSet<String> s = had.get(l.substring(0, t)); if (s == null) had.put(l.substring(0, t), s = new HashSet<>()); s.add(l.substring(t + 1)); }
        String[] p = get("lead", "").split("\\|", 7);
        if (p.length == 7) try {
            Lead l = new Lead(); l.area = Integer.parseInt(p[0]); l.x = Float.parseFloat(p[1]); l.z = Float.parseFloat(p[2]); l.rough = p[3].equals("1"); l.flag = Integer.parseInt(p[4]); l.block = Integer.parseInt(p[5]); l.name = p[6]; lead = l;
        } catch (NumberFormatException e) { /* a line edited by hand */ }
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
            if (hadDirty) {
                List<String> l = new ArrayList<>(); for (String c : had.keySet()) for (String k : had.get(c)) l.add(c + "\t" + k);
                out.put("found.txt", l); hadDirty = false;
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
    void away() { last = -1; fresh = 0; }
    private int fresh, upAt; private final int[] ups = new int[15];   // readings since the character came, and the last three seconds' gains
    /** The gains while something lies dropped, for the settings page: how much, and how far from where the player died */
    volatile String gained = "";
    private final Set<Integer> gains = new HashSet<>();   // what single kills brought: a drop of the same size can be mistaken for one
    /** How far the player is from what was dropped, -1 when that isn't known */
    private double off(ThorData.Place p) {
        if (p == null) return -1; boolean any = false;
        for (java.util.Map.Entry<Integer, Area> a : areas.entrySet()) for (Pin q : a.getValue().pins) if (q.kind == PIN_DEATH) { any = true; if (a.getKey() == p.area) return Math.hypot(q.x - p.x, q.z - p.z); }
        return any ? 1e9 : -1;
    }
    /** In Stormveil Castle, Godrick alive: the gatekeeper takes three tenths of what is dropped there, so seven come back. Or all of it, should he be dead */
    boolean thief;
    private static boolean share(int sum, int dropped) { return Math.abs(sum - dropped * 0.7) < 2; }
    int runes(int hp, int runes) { return runes(hp, runes, null); }
    /** One reading of the character. Returns 1 at a death, 2 when the dropped runes are back (or were never lost), else 0 */
    synchronized int runes(int hp, int runes, ThorData.Place p) {
        if (runes < 0) return 0;
        int dropped = num("dropped", 0);
        if (hp <= 0) {
            if (dead || last < 0) return 0;
            dead = true; deaths++; java.util.Arrays.fill(ups, 0); gained = "";
            int l = Math.max(last, runes); boolean k = gains.contains(l); if (thief) for (int g : gains) k |= share(g, l);
            put("one-kill", k ? 1 : 0); put("thief", thief ? 1 : 0); put("dropped", l);   // an older stain is gone with this death
            return 1;
        }
        if (dead) { dead = false; alive = 10; }
        if (alive > 0) {   // the first two seconds after a respawn only settle the count
            last = runes;
            if (--alive == 0 && dropped > 0 && runes >= dropped) { put("dropped", 0); return 2; }
            return 0;
        }
        // picked up: up by exactly what was dropped, at once or within three seconds. That can only be mistaken for an enemy that gave as much before: then it has to be near where the
        // player died. More than that counts right on the spot alone, where an enemy fell at the same moment
        int up = last < 0 ? 0 : Math.max(0, runes - last); boolean got = false; fresh++;
        ups[upAt = (upAt + 1) % ups.length] = up;
        if (dropped > 0 && up > 0) {
            double d = off(p); boolean kill = num("one-kill", 0) == 1, less = num("thief", 0) == 1; int sum = 0;
            for (int k = 0; k < ups.length && !got; k++) { sum += ups[(upAt - k + ups.length) % ups.length]; got = sum == dropped || less && share(sum, dropped) ? !kill || d < 30
                    : share(sum, dropped) && d >= 0 && d < (gains.contains(sum) ? 8 : 30) ? true   // seven tenths, close to where the player died: the thief's doing, wherever the game says this is
                    : sum > (less ? dropped * 0.7 : dropped) && d >= 0 && d < 8; }
            String[] was = gained.isEmpty() ? new String[0] : gained.split(", then "); StringBuilder g = new StringBuilder(); for (int k = Math.max(0, was.length - 3); k < was.length; k++) g.append(was[k]).append(", then ");
            gained = g + "+" + up + (d < 0 ? "" : d > 9999 ? " (another map)" : " (" + Math.round(d) + " m)");
        }
        if (got) java.util.Arrays.fill(ups, 0);
        if (up > 0 && !got && fresh > 25 && gains.size() < 2000) gains.add(up);   // not the count coming in as the character loads
        last = runes;
        if (got) put("dropped", 0);
        return got ? 2 : 0;
    }
}
