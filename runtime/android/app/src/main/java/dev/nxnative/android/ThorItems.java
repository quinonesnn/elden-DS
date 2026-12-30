package dev.nxnative.android;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The item map's list: every treasure lying in the world, the sites of grace, the bosses and the world map's named places, read from the user's own game. Positions come from the map files in the game package, contents and pickup flags
 * from the item lot table the running game holds, names from the game's English texts. Of the items only treasures: enemy drops, gifts and shops are not in it. No Android classes
 */
final class ThorItems {
    static final String[] CATS = {"Upgrades", "Weapons", "Armor", "Talismans", "Ashes of War", "Spells", "Items", "Graces", "Bosses", "Places", "NPCs"};
    static final int UPGRADE = 0, WEAPONS = 1, ARMORS = 2, TALISMANS = 3, ASHES = 4, SPELLS = 5, OTHER = 6, GRACE = 7, BOSS = 8, PLACE = 9, PERSON = 10;

    /** area as in ThorData.Place; x, z in that area's metres */
    static final int LIES = 0, DROPPED = 1;
    static final class Item {
        /** lot: the number of what it was read from; wa, wx, wz: the same spot on the world's map, wa 0 when the game gives none */
        int lot, flag, area, cat, wa; float x, z, wx, wz; String name;
        /** Height in its block's metres; NaN when not known */
        float y = Float.NaN;
        /** how: LIES or DROPPED. wares: what a merchant sells, or "" */
        int how; String wares = "";
        /** Beside each name of wares, its shop rows as release:bought:quantity, rows of one name joined by '/', names by ',' */
        String stock = "";
        /** Kept for searching, made at the first search */
        String foldedName; String[] foldedWares;
        /** The picture numbers of what it is, or of what a merchant sells: "12,34" */
        String pics = "";
        /** {kind, id} of those, until the tables that know the pictures are read */
        final List<int[]> things = new ArrayList<>();
        /** What a tick by hand is kept under. A boss's is the one the list of bosses uses */
        String key() { return cat == BOSS ? "boss\t" + flag : cat == GRACE || cat == PLACE ? "mark\t" + cat + ":" + lot : cat == PERSON ? "npc\t" + area + ":" + name : how == DROPPED ? "drop\t" + lot : "loot\t" + lot; }
    }

    /** A treasure with the block it was read from, before its contents are known */
    static final class Found { ThorFormats.Treasure t; int area; float x, y, z; }

    /** The block's number from a map file's name (m60_42_36_00.msb.dcx), or 0 */
    static int block(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (!n.matches("m\\d\\d_\\d\\d_\\d\\d_\\d\\d\\.msb(\\.dcx)?")) return 0;
        return Integer.parseInt(n.substring(1, 3)) << 24 | Integer.parseInt(n.substring(4, 6)) << 16 | Integer.parseInt(n.substring(7, 9)) << 8 | Integer.parseInt(n.substring(10, 12));
    }

    static void add(List<Found> to, int block, List<ThorFormats.Treasure> list) {
        for (ThorFormats.Treasure t : list) {
            ThorData.Place p = ThorData.place(block, t.x, t.y, t.z);
            Found f = new Found(); f.t = t; f.area = p.area; f.x = p.x; f.y = p.y; f.z = p.z; to.add(f);
        }
    }

    static int category(int kind, int id, String name) {
        if (kind == ThorFormats.WEAPON || kind == ThorFormats.CUSTOM) return WEAPONS;
        if (kind == ThorFormats.ARMOR) return ARMORS;
        if (kind == ThorFormats.TALISMAN) return TALISMANS;
        if (kind == ThorFormats.ASH) return ASHES;
        if (name.startsWith("Golden Seed") || name.startsWith("Sacred Tear") || name.startsWith("Scadutree Fragment") || name.startsWith("Revered Spirit Ash")
                || name.startsWith("Memory Stone") || name.startsWith("Talisman Pouch")) return UPGRADE;
        return id >= 4000 && id < 8000 || id >= 2004000 && id < 2008000 ? SPELLS : OTHER;
    }

    /** The finished list. names: by ThorFormats' kinds. A lot goes on in the rows that follow it */
    static List<Item> join(List<Found> found, Map<Integer, ThorFormats.Lot> lots, Map<Integer, Map<Integer, String>> names) {
        List<Item> out = new ArrayList<>();
        HashMap<Integer, Boolean> seen = new HashMap<>();
        for (Found f : found) {
            if (seen.put(f.t.lot, true) != null) continue;   // the same treasure in another version of the block
            Item it = contents(f.t.lot, lots, names, false);
            if (it == null) continue;
            it.area = f.area; it.x = f.x; it.z = f.z; it.y = f.y;
            out.add(it);
        }
        return out;
    }

    /** What a lot gives, going on in the rows that follow it, with its flag; null when nothing. once: only what the game gives a single time (rows with a flag) */
    private static Item contents(int lot, Map<Integer, ThorFormats.Lot> lots, Map<Integer, Map<Integer, String>> names, boolean once) {
        StringBuilder all = new StringBuilder();
        int cat = OTHER, flag = 0;
        List<int[]> things = new ArrayList<>();
        for (int row = lot; row < lot + 8 && lots.containsKey(row); row++) {
            ThorFormats.Lot l = lots.get(row);
            if (once && l.flag <= 0) continue;
            for (int i = 0; i < 8; i++) {
                int id = l.item[i], kind = l.kind[i];
                if (id <= 0 || kind < ThorFormats.GOODS || kind > ThorFormats.CUSTOM) continue;
                String s = named(kind, id, names);
                int c = category(kind, id, s);
                int[] thing = {kind, id};
                if (all.length() == 0) { cat = c; flag = l.flag; things.add(thing); } else { if (all.indexOf(s) >= 0) continue; all.append(", "); if (c < cat) { cat = c; things.add(0, thing); } else things.add(thing); }
                all.append(s);
            }
        }
        if (all.length() == 0) return null;
        Item it = new Item(); it.lot = lot; it.flag = flag; it.cat = cat; it.name = all.toString(); it.things.addAll(things);
        return it;
    }

    private static String named(int kind, int id, Map<Integer, Map<Integer, String>> names) {
        Map<Integer, String> of = names.get(kind);
        // weapons carry their upgrade and affinity in the last digits
        String s = of == null ? null : kind == ThorFormats.WEAPON && !of.containsKey(id) ? of.get(id / 10000 * 10000) : of.get(id);
        return s == null ? "Unnamed item " + id : s;
    }

    /** What enemies drop a single time, where the enemy that has it stands. Drops that come again and again are left out: there are thousands */
    static void drops(List<Item> to, Map<Integer, List<ThorFormats.Person>> at, Map<Integer, ThorFormats.Npc> npcs, Map<Integer, ThorFormats.Lot> enemy,
            Map<Integer, ThorFormats.Lot> map, Map<Integer, Map<Integer, String>> names) {
        java.util.HashSet<Integer> had = new java.util.HashSet<>();   // by flag: one drop, however often its owner is placed
        for (Item i : to) if (i.cat <= OTHER && i.flag > 0) had.add(i.flag);
        for (Map.Entry<Integer, List<ThorFormats.Person>> block : at.entrySet()) for (ThorFormats.Person c : block.getValue()) {
            ThorFormats.Npc n = npcs.get(c.npc);
            if (n == null) continue;
            for (int k = 0; k < 2; k++) {
                int lot = k == 0 ? n.drop : n.gift;
                Map<Integer, ThorFormats.Lot> table = k == 0 ? enemy : map;
                if (lot <= 0 || table == null) continue;
                Item it = contents(lot, table, names, true);
                if (it == null || !had.add(it.flag)) continue;
                ThorData.Place p = ThorData.place(block.getKey(), c.x, c.y, c.z);
                it.how = DROPPED; it.area = p.area; it.x = p.x; it.z = p.z; it.y = p.y; to.add(it);
            }
        }
    }

    /** The pictures of what each entry holds or sells, out of the game's tables: kind to (id to picture) */
    static void pictures(List<Item> list, Map<Integer, Map<Integer, Integer>> of) {
        for (Item i : list) {
            boolean each = i.cat == PERSON;   // a merchant's pictures stand one for one beside the names, 0 where there is none
            java.util.Collection<Integer> out = each ? new ArrayList<Integer>() : new java.util.LinkedHashSet<Integer>();
            for (int[] t : i.things) {
                Map<Integer, Integer> m = of.get(t[0]);
                if (m == null) { if (each) out.add(0); continue; }
                // weapons carry their upgrade and affinity in the last digits
                Integer n = m.containsKey(t[1]) || t[0] != ThorFormats.WEAPON ? m.get(t[1]) : m.get(t[1] / 10000 * 10000);
                if (n != null) out.add(n); else if (each) out.add(0);
                if (!each && out.size() == 16) break;
            }
            StringBuilder b = new StringBuilder();
            for (int n : out) b.append(b.length() == 0 ? "" : ",").append(n);
            i.pics = b.toString();
        }
    }

    /** What a merchant who talks by these scripts sells */
    static String wares(List<int[]> shops, Map<Integer, ThorFormats.Ware> rows, Map<Integer, Map<Integer, String>> names, List<int[]> things, StringBuilder stock) {
        java.util.LinkedHashMap<String, String> out = new java.util.LinkedHashMap<>();
        if (shops != null) for (int[] s : shops) for (int r = s[0]; r <= s[1]; r++) {
            ThorFormats.Ware w = rows.get(r);
            if (w == null) continue;
            String name = named(w.kind, w.item, names), row = w.release + ":" + w.flag + ":" + w.quantity + ":" + w.price, had = out.get(name);
            if (had == null) things.add(new int[] {w.kind, w.item});
            out.put(name, had == null ? row : had + "/" + row);
        }
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, String> e : out.entrySet()) {
            if (b.length() > 0) { b.append(", "); stock.append(','); }
            b.append(e.getKey()); stock.append(e.getValue());
        }
        return b.toString();
    }

    /** A shop's row without a price of its own takes the item's */
    static void price(Map<Integer, ThorFormats.Ware> shops, Map<Integer, Map<Integer, Integer>> own) {
        for (ThorFormats.Ware w : shops.values()) {
            Map<Integer, Integer> m = w.price == ThorFormats.OWN ? own.get(w.kind) : null;
            Integer n = m == null ? null : m.get(w.item);
            if (n != null) w.price = n;
        }
    }
    /** The price of what left() counted: the cheapest row on sale, or of any row when none is */
    static int cost(String rows, java.util.Set<Integer> flags) {
        int best = ThorFormats.OWN; boolean open = false;
        if (rows != null) for (String row : rows.split("/")) {
            String[] p = row.split(":");
            if (p.length < 4) continue;
            int price;
            try { price = Integer.parseInt(p[3]); } catch (NumberFormatException e) { continue; }
            boolean on = left(row, flags) > SOLD;
            if (open && !on) continue;
            if (on && !open || best == ThorFormats.OWN || price >= 0 && (best < 0 || price < best)) best = price;
            open |= on;
        }
        return best;
    }

    static final int LOCKED = -1, SOLD = 0, ENDLESS = Integer.MAX_VALUE;
    /** The flags that hold how many of a limited thing were bought: a number, its highest bit first, as wide as the quantity needs */
    static int width(int quantity) { return 32 - Integer.numberOfLeadingZeros(quantity); }
    /** How many of a thing can be bought now, by the game's flags: LOCKED, SOLD (out), how many, or ENDLESS. Without flags all is for sale */
    static int left(String rows, java.util.Set<Integer> flags) {
        if (flags == null || rows == null || rows.isEmpty()) return ENDLESS;
        int best = LOCKED;
        for (String row : rows.split("/")) {
            String[] p = row.split(":");
            int release, bought, quantity;
            try { release = Integer.parseInt(p[0]); bought = Integer.parseInt(p[1]); quantity = Integer.parseInt(p[2]); }
            catch (RuntimeException e) { return ENDLESS; }
            if (release > 0 && !flags.contains(release)) continue;
            int n = ENDLESS;
            if (quantity > 0 && bought > 0) {
                int gone = 0;
                for (int k = 0; k < width(quantity); k++) gone = gone << 1 | (flags.contains(bought + k) ? 1 : 0);
                n = Math.max(0, quantity - gone);
            }
            best = Math.max(best, n);
        }
        return best;
    }
    /** The flags to read for a merchant's stock: those that put things on sale, and eight from each count of what was bought */
    static List<Integer> stockFlags(List<Item> list) {
        List<Integer> out = new ArrayList<>();
        for (Item i : list) for (String row : i.stock.split("[,/]")) {
            String[] p = row.split(":");
            if (p.length < 3) continue;
            int release = Integer.parseInt(p[0]), bought = Integer.parseInt(p[1]), quantity = Integer.parseInt(p[2]);
            if (release > 0) out.add(release);
            if (bought > 0 && quantity > 0) for (int k = 0; k < 8; k++) out.add(bought + k);
        }
        return out;
    }

    private static Item item(int cat, int id, int flag, ThorData.Place p, float x, float z, String name) {
        Item i = new Item(); i.cat = cat; i.lot = id; i.flag = flag; i.area = p.area; i.x = x; i.z = z; i.y = p.y; i.name = name; return i;
    }

    /** Graces or map points with their names; one without a name, or named like one already listed at the same spot, is left out */
    static void points(List<Item> to, List<ThorFormats.Point> list, Map<Integer, String> names, int cat) {
        for (ThorFormats.Point p : list) {
            String name = names == null ? null : names.get(p.text);
            if (name == null) continue;
            ThorData.Place at = ThorData.place(p.block, p.x, p.y == 0 ? Float.NaN : p.y, p.z);
            boolean twice = false;
            for (Item i : to) if (i.area == at.area && Math.abs(i.x - at.x) < 60 && Math.abs(i.z - at.z) < 60 && i.name.equals(name)) { twice = true; break; }
            if (!twice) to.add(item(cat, p.row, cat == GRACE ? p.flag : 0, at, at.x, at.z, name));
        }
    }

    /** Text as a search sees it: small letters without accents or apostrophes, anything else that is no letter or digit a single space */
    static String fold(String s) {
        String d = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD);
        StringBuilder b = new StringBuilder(d.length());
        for (int k = 0; k < d.length(); k++) {
            char c = d.charAt(k);
            if (Character.isLetterOrDigit(c)) b.append(Character.toLowerCase(c));
            else if (c == '\'' || c == '\u2019' || Character.getType(c) == Character.NON_SPACING_MARK) continue;
            else if (b.length() > 0 && b.charAt(b.length() - 1) != ' ') b.append(' ');
        }
        return b.toString().trim();
    }

    /** Whether every word typed is in the folded text, in any order */
    static boolean hasAll(String text, String[] words) {
        for (String w : words) if (!text.contains(w)) return false;
        return words.length > 0;
    }

    /** Whether the entry's name, or one thing it sells, has all the words */
    static boolean answers(Item i, String[] words) { return answers(i, words, null); }
    static boolean answers(Item i, String[] words, java.util.Set<Integer> flags) {
        if (i.foldedName == null) {
            i.foldedName = fold(i.name);
            String[] sold = i.wares.isEmpty() ? new String[0] : i.wares.split(", ");
            for (int k = 0; k < sold.length; k++) sold[k] = fold(sold[k]);
            i.foldedWares = sold;
        }
        if (hasAll(i.foldedName, words)) return true;
        String[] stock = i.stock.split(",");
        for (int k = 0; k < i.foldedWares.length; k++) if (hasAll(i.foldedWares[k], words) && (flags == null || k >= stock.length || left(stock[k], flags) > SOLD)) return true;
        return false;
    }

    /** The crafting recipes lie in a table of the same type as the merchants' stock. Theirs are the rows below 100000, so a table with none from there on is not the stock */
    static boolean merchants(Map<Integer, ThorFormats.Ware> t) {
        for (int row : t.keySet()) if (row >= 100000) return true;
        return false;
    }

    private static String block(int[] s) { return s[0] + "-" + s[1]; }
    /**
     * A merchant's script can name other merchants' stock too (Kalé's names two travelling merchants'). Of several blocks, one that is the only stock of a
     * differently named character is theirs. The Twin Maidens do sell everyone's
     */
    static List<int[]> own(List<int[]> shops, String name, Map<String, java.util.Set<String>> only) {
        if (shops == null || name.startsWith("Twin Maiden")) return shops;
        List<int[]> out = new ArrayList<>();
        for (int[] s : shops) {
            java.util.Set<String> whose = only.get(block(s));
            if (whose == null || whose.contains(name)) out.add(s);
        }
        return out.isEmpty() ? shops : out;
    }
    /** Block of shop rows to the names of the characters who sell nothing else */
    private static Map<String, java.util.Set<String>> onlyStock(Map<Integer, List<ThorFormats.Person>> at, Map<Integer, ThorFormats.Npc> npcs, Map<Integer, String> names,
            Map<Integer, List<int[]>> talk) {
        Map<String, java.util.Set<String>> out = new HashMap<>();
        for (List<ThorFormats.Person> l : at.values()) for (ThorFormats.Person c : l) {
            ThorFormats.Npc n = npcs.get(c.npc); List<int[]> s = talk.get(c.talk);
            String name = n == null ? null : names.get(n.name);
            if (name == null || s == null || s.isEmpty()) continue;
            boolean one = true; for (int[] r : s) one &= block(r).equals(block(s.get(0)));
            if (!one) continue;
            java.util.Set<String> whose = out.get(block(s.get(0)));
            if (whose == null) out.put(block(s.get(0)), whose = new java.util.HashSet<>());
            whose.add(name);
        }
        return out;
    }

    static boolean sells(String name) { return name.contains("Merchant") || name.startsWith("Twin Maiden"); }

    /** Named characters who talk; one entry for a name at one spot, with what they sell. talk: a script's number to the shops it opens */
    static void people(List<Item> to, Map<Integer, List<ThorFormats.Person>> at, Map<Integer, ThorFormats.Npc> npcs, Map<Integer, String> names, java.util.Set<String> bosses,
            Map<Integer, List<int[]>> talk, Map<Integer, ThorFormats.Ware> rows, Map<Integer, Map<Integer, String>> items) {
        if (names == null) return;
        Map<String, java.util.Set<String>> only = onlyStock(at, npcs, names, talk);
        for (Map.Entry<Integer, List<ThorFormats.Person>> block : at.entrySet()) for (ThorFormats.Person c : block.getValue()) {
            ThorFormats.Npc n = npcs.get(c.npc);
            String name = c.talk <= 0 || n == null || n.name <= 0 ? null : names.get(n.name);
            if (name == null || bosses.contains(name)) continue;
            ThorData.Place p = ThorData.place(block.getKey(), c.x, c.y, c.z);
            List<int[]> things = new ArrayList<>();
            StringBuilder stock = new StringBuilder();
            String wares = rows == null ? "" : wares(own(talk.get(c.talk), name, only), rows, items, things, stock);
            Item twice = null;
            for (Item i : to) if (i.cat == PERSON && i.area == p.area && Math.abs(i.x - p.x) < 60 && Math.abs(i.z - p.z) < 60 && i.name.equals(name)) { twice = i; break; }
            if (twice != null) { if (twice.wares.isEmpty()) { twice.wares = wares; twice.stock = stock.toString(); twice.things.addAll(things); } continue; }
            Item it = item(PERSON, c.npc, 0, p, p.x, p.z, name); it.wares = wares; it.stock = stock.toString(); it.things.addAll(things); to.add(it);
        }
    }

    /** A boss where its character stands; at: block to characters found there */
    static void bosses(List<Item> to, Map<Integer, Map<Integer, float[]>> at, Map<Integer, String> names) {
        java.util.HashSet<Integer> done = new java.util.HashSet<>();
        for (Map.Entry<Integer, Map<Integer, float[]>> block : at.entrySet()) for (Map.Entry<Integer, float[]> c : block.getValue().entrySet()) {
            if (!done.add(c.getKey())) continue;
            ThorData.Place p = ThorData.place(block.getKey(), c.getValue()[0], c.getValue()[1], c.getValue()[2]);
            to.add(item(BOSS, c.getKey(), c.getKey(), p, p.x, p.z, names.get(c.getKey())));
        }
    }

    /** Puts what lies in a block of its own on the world's map too, by the game's table of where those blocks are. One may lie in another of them: followed on */
    static void world(List<Item> items, List<ThorFormats.Conv> convs) {
        for (Item i : items) {
            if (i.area == 60 || i.area == 61) continue;
            int area = i.area; float x = i.x, z = i.z;
            if (area == 62) continue;
            for (int step = 0; step < 4; step++) {
                ThorFormats.Conv near = null; double least = Double.MAX_VALUE;
                for (ThorFormats.Conv c : convs) {
                    if (ThorData.place(c.src, 0, 0, 0).area != area) continue;
                    double d = Math.hypot(x - c.sx, z - c.sz);
                    if (d < least) { least = d; near = c; }
                }
                if (near == null) break;
                ThorData.Place to = ThorData.place(near.dst, near.dx, 0, near.dz);
                x += to.x - near.sx; z += to.z - near.sz; area = to.area;
                if (area == 60 || area == 61) { i.wa = area == 60 && i.area / 10000 == 12 ? 62 : area; i.wx = x; i.wz = z; break; }
            }
        }
    }

    // ---- kept between runs, so the game is read once ----

    static List<String> save(List<Item> items) {
        List<String> out = new ArrayList<>();
        for (Item i : items) out.add(i.lot + "\t" + i.flag + "\t" + i.area + "\t" + i.cat + "\t" + i.x + "\t" + i.z + "\t" + i.wa + "\t" + i.wx + "\t" + i.wz + "\t" + i.how + "\t"
                + i.name.replace('\t', ' ') + "\t" + i.wares.replace('\t', ' ') + "\t" + i.y + "\t" + i.pics + "\t" + i.stock);
        return out;
    }
    static List<Item> load(List<String> lines) {
        List<Item> out = new ArrayList<>();
        for (String l : lines) {
            String[] p = l.split("\t", -1);
            try {
                Item i = new Item(); i.lot = Integer.parseInt(p[0]); i.flag = Integer.parseInt(p[1]); i.area = Integer.parseInt(p[2]); i.cat = Integer.parseInt(p[3]);
                i.x = Float.parseFloat(p[4]); i.z = Float.parseFloat(p[5]); i.wa = Integer.parseInt(p[6]); i.wx = Float.parseFloat(p[7]); i.wz = Float.parseFloat(p[8]);
                i.how = Integer.parseInt(p[9]); i.name = p[10]; i.wares = p[11]; i.y = Float.parseFloat(p[12]); i.pics = p[13]; i.stock = p[14];
                if (i.cat >= 0 && i.cat < CATS.length) out.add(i);
            } catch (RuntimeException e) { /* a line cut short */ }
        }
        return out;
    }

    // ---- the tables in the running game's memory ----

    /** How the search went, for the report */
    static final class Search { long scanned; int regions, names, tables; boolean late; }
    /** The tables wanted; each null until found */
    static final class Tables {
        Map<Integer, ThorFormats.Lot> lots; List<ThorFormats.Point> graces, marks; List<ThorFormats.Conv> convs; Map<Integer, ThorFormats.Npc> npcs; Map<Integer, ThorFormats.Lot> enemy; Map<Integer, ThorFormats.Ware> shops;
        final Map<Integer, Map<Integer, Integer>> pictures = new HashMap<>(), prices = new HashMap<>();
        boolean all() { return lots != null && graces != null && marks != null && convs != null && npcs != null && enemy != null && shops != null && pictures.size() == ThorFormats.EQUIP.length; }
        /** Takes the table of this type at b[h] if it is one wanted; false when there is no table there */
        private boolean take(String type, byte[] b, int h, List<Found> found) {
            try {
                if (type.equals(ThorFormats.LOTS)) { Map<Integer, ThorFormats.Lot> t = ThorFormats.lots(b, h); if (knows(t, found)) { if (lots == null) lots = t; } else if (enemy == null || t.size() > enemy.size()) enemy = t; }
                else if (type.equals(ThorFormats.GRACES)) { List<ThorFormats.Point> t = ThorFormats.graces(b, h); if (graces == null && !t.isEmpty()) graces = t; }
                else if (type.equals(ThorFormats.POINTS)) { List<ThorFormats.Point> t = ThorFormats.marks(b, h); if (marks == null && !t.isEmpty()) marks = t; }
                else if (type.equals(ThorFormats.NPCS)) { Map<Integer, ThorFormats.Npc> t = ThorFormats.npcs(b, h); if (npcs == null && !t.isEmpty()) npcs = t; }
                else if (type.equals(ThorFormats.SHOPS)) { Map<Integer, ThorFormats.Ware> t = ThorFormats.wares(b, h); if (shops == null && merchants(t)) shops = t; }
                else if (type.startsWith("EQUIP_")) {
                    int k = java.util.Arrays.asList(ThorFormats.EQUIP).indexOf(type);   // the tables are in the kinds' order
                    Map<Integer, Integer> t = ThorFormats.pictures(b, h, k); if (!t.isEmpty() && !pictures.containsKey(k + ThorFormats.GOODS)) { pictures.put(k + ThorFormats.GOODS, t); prices.put(k + ThorFormats.GOODS, ThorFormats.prices(b, h, k)); }
                }
                else { List<ThorFormats.Conv> t = ThorFormats.convs(b, h); if (convs == null) convs = t; }
                return true;
            } catch (IOException e) { return false; }   // a number that only looked like one
        }
    }

    /**
     * The tables, looked for in the process's own writable memory: first a type's name, then the table header that points at it. The game has two item lot tables (map
     * lots and enemy lots); the first that knows most of the treasures is taken. A game runtime reserves far more addresses than it uses, so only pages that are
     * there (pagemap: in memory or swapped) are read; without a pagemap all are. Gives up at the deadline
     */
    static Tables tables(String maps, String memory, String pagemap, int page, List<Found> found, long deadline, Search how, ThorData.Log log) throws IOException {
        List<long[]> parts = new ArrayList<>();
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(maps))) {
            for (String l; (l = r.readLine()) != null;) {
                String[] p = l.split("\\s+");
                if (p.length < 2 || !p[1].startsWith("rw") || p.length > 5 && p[5].matches("/dev/(kgsl|mali|dri|nvhost).*")) continue;   // never the GPU's memory
                int dash = p[0].indexOf('-');
                long from = Long.parseUnsignedLong(p[0].substring(0, dash), 16), to = Long.parseUnsignedLong(p[0].substring(dash + 1), 16);
                if (from > 0 && to > from) parts.add(new long[] {from, to});
            }
        }
        how.regions = parts.size();
        String[] types = {ThorFormats.LOTS, ThorFormats.GRACES, ThorFormats.POINTS, ThorFormats.CONVS, ThorFormats.NPCS, ThorFormats.SHOPS,
                ThorFormats.EQUIP[0], ThorFormats.EQUIP[1], ThorFormats.EQUIP[2], ThorFormats.EQUIP[3], ThorFormats.EQUIP[4]};
        byte[] key = "_PARAM".getBytes("US-ASCII");
        Tables out = new Tables();
        int chunk = 1 << 20, keep = 8 << 20;   // a table ends with its name: the header lies before it
        byte[] b = new byte[keep + chunk], there = new byte[chunk / page * 8];
        long told = 0;
        try (RandomAccessFile mem = new RandomAccessFile(memory, "r"); RandomAccessFile pages = pagemap == null ? null : new RandomAccessFile(pagemap, "r")) {
            for (long[] part : parts) {
                int held = 0;
                for (long at = part[0]; at < part[1]; at += chunk) {
                    if (System.currentTimeMillis() > deadline) { how.late = true; return out; }
                    int n = (int) Math.min(chunk, part[1] - at), count = n / page;
                    if (pages != null) try { pages.seek(at / page * 8); pages.readFully(there, 0, count * 8); }
                    catch (IOException e) { held = 0; continue; }
                    for (int from = 0; from < n;) {
                        int to = n;
                        if (pages != null) {   // one run of pages that are there; bit 63 in memory, bit 62 swapped
                            int i = from / page;
                            while (i < count && (there[i * 8 + 7] & 0xC0) == 0) i++;
                            if (i * page > from) held = 0;
                            if (i >= count) break;
                            from = i * page;
                            while (i < count && (there[i * 8 + 7] & 0xC0) != 0) i++;
                            to = i * page;
                        }
                        int len = to - from;
                        try { mem.seek(at + from); mem.readFully(b, held, len); } catch (IOException e) { held = 0; from = to; continue; }
                        from = to;
                        how.scanned += len;
                        if (how.scanned - told >= 256L << 20) { told = how.scanned; log.line("Item map: searching memory, " + (told >> 20) + " MB"); }
                        int end = held + len;
                        for (int i = Math.max(0, held - key.length + 1); i <= end - key.length; i++) {
                            int k = 0; while (k < key.length && b[i + k] == key[k]) k++;
                            if (k < key.length) continue;
                            for (String type : types) {
                                int start = i - type.indexOf("_PARAM");   // where the whole name would begin
                                if (start < 0 || start + type.length() > end || !is(b, start, type)) continue;
                                how.names++;
                                for (int h = start - 0x40 & ~3; h >= 0; h -= 4) {
                                    if (b[h + 0x10] != (byte) (start - h) || ThorFormats.i64(b, h + 0x10) != start - h) continue;
                                    if (out.take(type, b, h, found)) { how.tables++; break; }
                                }
                                if (out.all()) return out;
                            }
                        }
                        held = Math.min(keep, end);
                        System.arraycopy(b, end - held, b, 0, held);
                    }
                }
            }
        }
        return out;
    }

    private static boolean is(byte[] b, int at, String s) { for (int i = 0; i < s.length(); i++) if (b[at + i] != s.charAt(i)) return false; return true; }

    /** Most of the treasures must be known to it */
    private static boolean knows(Map<Integer, ThorFormats.Lot> t, List<Found> found) {
        int n = 0; for (Found f : found) if (t.containsKey(f.t.lot)) n++;
        return n * 2 > found.size();
    }

    /** Reads the map files, texts and talk scripts out of the game package, its update and add-ons; a later one's file replaces an earlier one's */
    static void files(File game, Map<String, Object[]> msbs, Map<String, Object[]> texts, Map<String, Object[]> talks) throws IOException {
        String s = game.getPath(); int cut = s.indexOf(".nup:"); if (cut > 0) game = new File(s.substring(0, cut + 4));
        List<File> files = new ArrayList<>(); files.add(game);
        for (Nup n : Nup.companions(game)) files.add(n.file);
        for (File f : files) {
            Nup n = Nup.open(f);
            for (Nup.Pkg p : n.packages) {
                Nup.Node romfs = n.lookup(p, "romfs");
                if (romfs != null) walk(n, romfs, "", 0, msbs, texts, talks);
            }
        }
    }
    private static void walk(Nup n, Nup.Node dir, String path, int depth, Map<String, Object[]> msbs, Map<String, Object[]> texts, Map<String, Object[]> talks) throws IOException {
        for (Nup.Node c : n.children(dir)) {
            String at = (path + c.name).toLowerCase(Locale.ROOT);
            if (c.dir) { if (depth < 7) walk(n, c, at + "/", depth + 1, msbs, texts, talks); }
            else if (at.contains(".talkesdbnd")) talks.put(at, new Object[] {n, c});
            else if (block(c.name) != 0) msbs.put(c.name.toLowerCase(Locale.ROOT), new Object[] {n, c});
            else if (at.startsWith("msg/engus/") && c.name.startsWith("item") && c.name.contains(".msgbnd")) texts.put(at, new Object[] {n, c});
        }
    }
}
