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
 * The item map's list: every treasure lying in the world, read from the user's own game. Positions come from the map files in the game package, contents and pickup flags
 * from the item lot table the running game holds, names from the game's English texts. Only treasures: enemy drops, gifts and shops are not in it. No Android classes
 */
final class ThorItems {
    static final String[] CATS = {"Upgrades", "Weapons", "Armor", "Talismans", "Ashes of War", "Spells", "Items"};
    static final int UPGRADE = 0, WEAPONS = 1, ARMORS = 2, TALISMANS = 3, ASHES = 4, SPELLS = 5, OTHER = 6;

    /** area as in ThorData.Place; x, z in that area's metres */
    static final class Item { int lot, flag, area, cat; float x, z; String name; }

    /** A treasure with the block it was read from, before its contents are known */
    static final class Found { ThorFormats.Treasure t; int area; float x, z; }

    /** The block's number from a map file's name (m60_42_36_00.msb.dcx), or 0 */
    static int block(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (!n.matches("m\\d\\d_\\d\\d_\\d\\d_\\d\\d\\.msb(\\.dcx)?")) return 0;
        return Integer.parseInt(n.substring(1, 3)) << 24 | Integer.parseInt(n.substring(4, 6)) << 16 | Integer.parseInt(n.substring(7, 9)) << 8 | Integer.parseInt(n.substring(10, 12));
    }

    static void add(List<Found> to, int block, List<ThorFormats.Treasure> list) {
        for (ThorFormats.Treasure t : list) {
            ThorData.Place p = ThorData.place(block, t.x, t.y, t.z);
            Found f = new Found(); f.t = t; f.area = p.area; f.x = p.x; f.z = p.z; to.add(f);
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
            ThorFormats.Lot first = lots.get(f.t.lot);
            if (first == null) continue;
            StringBuilder all = new StringBuilder();
            int cat = OTHER;
            for (int row = f.t.lot; row < f.t.lot + 8 && lots.containsKey(row); row++) {
                ThorFormats.Lot l = lots.get(row);
                for (int i = 0; i < 8; i++) {
                    int id = l.item[i], kind = l.kind[i];
                    if (id <= 0 || kind < ThorFormats.GOODS || kind > ThorFormats.CUSTOM) continue;
                    Map<Integer, String> of = names.get(kind);
                    // weapons carry their upgrade and affinity in the last digits
                    String s = of == null ? null : kind == ThorFormats.WEAPON && !of.containsKey(id) ? of.get(id / 10000 * 10000) : of.get(id);
                    if (s == null) s = "Unnamed item " + id;
                    int c = category(kind, id, s);
                    if (all.length() == 0) cat = c; else { if (all.indexOf(s) >= 0) continue; all.append(", "); if (c < cat) cat = c; }
                    all.append(s);
                }
            }
            if (all.length() == 0) continue;
            Item it = new Item(); it.lot = f.t.lot; it.flag = first.flag; it.area = f.area; it.x = f.x; it.z = f.z; it.cat = cat; it.name = all.toString();
            out.add(it);
        }
        return out;
    }

    // ---- kept between runs, so the game is read once ----

    static List<String> save(List<Item> items) {
        List<String> out = new ArrayList<>();
        for (Item i : items) out.add(i.lot + "\t" + i.flag + "\t" + i.area + "\t" + i.cat + "\t" + i.x + "\t" + i.z + "\t" + i.name.replace('\t', ' '));
        return out;
    }
    static List<Item> load(List<String> lines) {
        List<Item> out = new ArrayList<>();
        for (String l : lines) {
            String[] p = l.split("\t", 7);
            try {
                Item i = new Item(); i.lot = Integer.parseInt(p[0]); i.flag = Integer.parseInt(p[1]); i.area = Integer.parseInt(p[2]); i.cat = Integer.parseInt(p[3]);
                i.x = Float.parseFloat(p[4]); i.z = Float.parseFloat(p[5]); i.name = p[6];
                if (i.cat >= 0 && i.cat < CATS.length) out.add(i);
            } catch (RuntimeException e) { /* a line cut short */ }
        }
        return out;
    }

    // ---- the item lot table in the running game's memory ----

    /** How the search went, for the report */
    static final class Search { long scanned; int regions, names, tables; boolean late; }

    /**
     * The map lots' table, looked for in the process's own writable memory: first the type's name, then the table header that points at it. The game has two tables of this
     * type (map lots and enemy lots); the first that knows most of the treasures is taken. A game runtime reserves far more addresses than it uses, so only pages that are
     * there (pagemap: in memory or swapped) are read; without a pagemap all are. Gives up at the deadline
     */
    static Map<Integer, ThorFormats.Lot> table(String maps, String memory, String pagemap, int page, List<Found> found, long deadline, Search how, ThorData.Log log) throws IOException {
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
        byte[] key = ThorFormats.LOTS.getBytes("US-ASCII");
        int chunk = 1 << 20, keep = 8 << 20;   // a table ends with its name: the header lies before it
        byte[] b = new byte[keep + chunk], there = new byte[chunk / page * 8];
        long told = 0;
        try (RandomAccessFile mem = new RandomAccessFile(memory, "r"); RandomAccessFile pages = pagemap == null ? null : new RandomAccessFile(pagemap, "r")) {
            for (long[] part : parts) {
                int held = 0;
                for (long at = part[0]; at < part[1]; at += chunk) {
                    if (System.currentTimeMillis() > deadline) { how.late = true; return null; }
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
                            how.names++;
                            for (int h = i - 0x40 & ~3; h >= 0; h -= 4) {
                                if (b[h + 0x10] != (byte) (i - h) || ThorFormats.i64(b, h + 0x10) != i - h) continue;
                                try {
                                    Map<Integer, ThorFormats.Lot> t = ThorFormats.lots(b, h);
                                    how.tables++;
                                    if (knows(t, found)) return t;
                                    break;
                                } catch (IOException e) { /* a number that only looked like one */ }
                            }
                        }
                        held = Math.min(keep, end);
                        System.arraycopy(b, end - held, b, 0, held);
                    }
                }
            }
        }
        return null;
    }

    /** Most of the treasures must be known to it */
    private static boolean knows(Map<Integer, ThorFormats.Lot> t, List<Found> found) {
        int n = 0; for (Found f : found) if (t.containsKey(f.t.lot)) n++;
        return n * 2 > found.size();
    }

    /** Reads the map files and texts out of the game package, its update and add-ons; a later one's file replaces an earlier one's */
    static void files(File game, Map<String, Object[]> msbs, Map<String, Object[]> texts) throws IOException {
        String s = game.getPath(); int cut = s.indexOf(".nup:"); if (cut > 0) game = new File(s.substring(0, cut + 4));
        List<File> files = new ArrayList<>(); files.add(game);
        for (Nup n : Nup.companions(game)) files.add(n.file);
        for (File f : files) {
            Nup n = Nup.open(f);
            for (Nup.Pkg p : n.packages) {
                Nup.Node romfs = n.lookup(p, "romfs");
                if (romfs != null) walk(n, romfs, "", 0, msbs, texts);
            }
        }
    }
    private static void walk(Nup n, Nup.Node dir, String path, int depth, Map<String, Object[]> msbs, Map<String, Object[]> texts) throws IOException {
        for (Nup.Node c : n.children(dir)) {
            String at = (path + c.name).toLowerCase(Locale.ROOT);
            if (c.dir) { if (depth < 7) walk(n, c, at + "/", depth + 1, msbs, texts); }
            else if (block(c.name) != 0) msbs.put(c.name.toLowerCase(Locale.ROOT), new Object[] {n, c});
            else if (at.startsWith("msg/engus/") && c.name.startsWith("item") && c.name.contains(".msgbnd")) texts.put(at, new Object[] {n, c});
        }
    }
}
