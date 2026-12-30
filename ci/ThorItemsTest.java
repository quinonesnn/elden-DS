package dev.nxnative.android;

import java.io.*;
import java.nio.*;
import java.util.*;

/** Checks the item map's parsers on files built here to the layouts they expect (not on the game's own files) */
public class ThorItemsTest {
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); System.out.println("ok  " + what); }
    static ByteBuffer le(int n) { return ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN); }
    static void wide(ByteBuffer b, int at, String s) { for (int i = 0; i < s.length(); i++) b.putChar(at + 2 * i, s.charAt(i)); }

    static byte[] msb() {
        ByteBuffer b = le(0x400); b.put(new byte[] {'M', 'S', 'B', ' '}); b.putInt(4, 1); b.putInt(8, 0x10);
        // events: one treasure entry at 0x100
        b.putInt(0x14, 2); b.putLong(0x18, 0x80); b.putLong(0x20, 0x100); b.putLong(0x28, 0x40); wide(b, 0x80, "EVENT_PARAM_ST");
        b.putInt(0x44, 2); b.putLong(0x48, 0xA0); b.putLong(0x50, 0x200); b.putLong(0x58, 0); wide(b, 0xA0, "PARTS_PARAM_ST");
        b.putInt(0x10C, 4); b.putLong(0x120, 0x40);
        b.putInt(0x148, 0); b.putInt(0x150, 5000);
        b.putFloat(0x220, 10f); b.putFloat(0x224, 20f); b.putFloat(0x228, 30f);
        b.putInt(0x20C, 2); b.putLong(0x260, 0x80); b.putInt(0x280, 1042360800);
        b.putLong(0x268, 0x90); b.putInt(0x29C, 523000000); b.putInt(0x2A0, 1000);
        return b.array();
    }
    static byte[] param(int[][] rows) {   // {id, item, kind, flag}
        int data = 0x40 + 24 * rows.length, name = data + 0x98 * rows.length;
        ByteBuffer b = le(name + 32);
        b.putShort(0x0A, (short) rows.length); b.put(0x2D, (byte) 0x85); b.putLong(0x10, name);
        for (int i = 0; i < rows.length; i++) {
            int d = data + 0x98 * i;
            b.putInt(0x40 + 24 * i, rows[i][0]); b.putLong(0x48 + 24 * i, d);
            b.putInt(d, rows[i][1]); b.putInt(d + 0x20, rows[i][2]); b.putInt(d + 0x80, rows[i][3]);
        }
        for (int i = 0; i < ThorFormats.LOTS.length(); i++) b.put(name + i, (byte) ThorFormats.LOTS.charAt(i));
        return b.array();
    }
    static byte[] table2(String type, int size, int id, int[] ints, float[] xz, int[] block) {
        int data = 0x40 + 24, name = data + size;
        ByteBuffer b = le(name + 48);
        b.putShort(0x0A, (short) 1); b.put(0x2D, (byte) 0x85); b.putLong(0x10, name);
        b.putInt(0x40, id); b.putLong(0x48, data);
        for (int i = 0; i < ints.length; i += 2) b.putInt(data + ints[i], ints[i + 1]);
        b.put(data + 0x20, (byte) block[0]); b.put(data + 0x21, (byte) block[1]); b.put(data + 0x22, (byte) block[2]);
        b.putFloat(data + 0x24, xz[0]); b.putFloat(data + 0x2C, xz[1]);
        for (int i = 0; i < type.length(); i++) b.put(name + i, (byte) type.charAt(i));
        return b.array();
    }
    static Map<Integer, Map<Integer, String>> names(int good, String a, int weapon, String b) {
        Map<Integer, String> g = new HashMap<>(), w = new HashMap<>(); g.put(good, a); w.put(weapon, b);
        Map<Integer, Map<Integer, String>> out = new HashMap<>(); out.put(ThorFormats.GOODS, g); out.put(ThorFormats.WEAPON, w); return out;
    }
    static Map<Integer, ThorFormats.Ware> shopRows() throws IOException {
        int data = 0x40 + 48, name = data + 2 * 0x34;
        ByteBuffer b = le(name + 48);
        b.putShort(0x0A, (short) 2); b.put(0x2D, (byte) 0x85); b.putLong(0x10, name);
        for (int i = 0; i < 2; i++) { b.putInt(0x40 + 24 * i, 100000 + i); b.putLong(0x48 + 24 * i, data + 0x34 * i); }
        b.putInt(data, 10010); b.put(data + 0x17, (byte) 3); b.putInt(data + 0x34, 1000000); b.put(data + 0x34 + 0x17, (byte) 0);
        for (int i = 0; i < ThorFormats.SHOPS.length(); i++) b.put(name + i, (byte) ThorFormats.SHOPS.charAt(i));
        try (RandomAccessFile f = new RandomAccessFile(new File(dirs, "shop"), "rw")) { f.setLength(0x2000); f.seek(0x1100); f.write(b.array()); }
        try (PrintWriter w = new PrintWriter(new File(dirs, "shopmaps"))) { w.println("00001000-00002000 rw-p 00000000 00:00 0"); }
        check(ThorItems.tables(new File(dirs, "shopmaps").getPath(), new File(dirs, "shop").getPath(), null, 4096, new ArrayList<ThorItems.Found>(), System.currentTimeMillis() + 60000, new ThorItems.Search(), new ThorData.Log() { public void line(String s) {} }).shops != null, "the shop table found by its shorter name");
        return ThorFormats.wares(b.array(), 0);
    }
    static byte[] equip(String type, int size, int id, int at, int picture) {
        int data = 0x40 + 24, name = data + size;
        ByteBuffer b = le(name + 48);
        b.putShort(0x0A, (short) 1); b.put(0x2D, (byte) 0x85); b.putLong(0x10, name); b.putInt(0x40, id); b.putLong(0x48, data); b.putShort(data + at, (short) picture);
        for (int i = 0; i < type.length(); i++) b.put(name + i, (byte) type.charAt(i));
        return b.array();
    }
    static File dirs;
    static byte[] conv() {   // block m10_00 at (4, 6) is world tile (40, 30) at (100, 200)
        byte[] out = table2(ThorFormats.CONVS, 0x30, 1, new int[0], new float[] {0, 0}, new int[] {0, 0, 0});
        ByteBuffer b = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN);
        int d = 0x40 + 24;
        for (int i = 0; i < 0x30; i++) b.put(d + i, (byte) 0);
        b.put(d + 4, (byte) 10); b.putFloat(d + 8, 4); b.putFloat(d + 0x10, 6);
        b.put(d + 0x14, (byte) 60); b.put(d + 0x15, (byte) 40); b.put(d + 0x16, (byte) 30); b.putFloat(d + 0x18, 100); b.putFloat(d + 0x20, 200);
        return out;
    }
    static byte[] fmg(int id, String text) {
        ByteBuffer b = le(0x40 + 2 * text.length() + 2);
        b.put(2, (byte) 2); b.putInt(0x0C, 1); b.putInt(0x10, 1); b.putLong(0x18, 0x38);
        b.putInt(0x28, 0); b.putInt(0x2C, id); b.putInt(0x30, id); b.putLong(0x38, 0x40); wide(b, 0x40, text);
        return b.array();
    }

    public static void main(String[] args) throws Exception {
        List<ThorFormats.Treasure> t = ThorFormats.treasures(msb());
        check(t.size() == 1 && t.get(0).lot == 5000 && t.get(0).x == 10 && t.get(0).z == 30, "a treasure and its position from an MSB");
        int block = ThorItems.block("m60_42_36_00.msb.dcx");
        check(block == (60 << 24 | 42 << 16 | 36 << 8), "block from a file name");
        check(ThorItems.block("readme.txt") == 0, "another file is no block");
        List<ThorItems.Found> found = new ArrayList<>(); ThorItems.add(found, block, t);
        check(found.get(0).area == 60 && found.get(0).x == 10 + 42 * 256 && found.get(0).z == 30 + 36 * 256, "the same world metres as the player's position");

        byte[] table = param(new int[][] {{5000, 10010, ThorFormats.GOODS, 1042367000}, {5001, 1000007, ThorFormats.WEAPON, 1042367001}});
        Map<Integer, ThorFormats.Lot> lots = ThorFormats.lots(table, 0);
        check(lots.size() == 2 && lots.get(5000).flag == 1042367000, "lots and pickup flags from a table");

        // found in a "memory" file, at an offset, as in the game
        File dir = new File(args[0]); dirs = dir; File mem = new File(dir, "mem"), maps = new File(dir, "maps");
        try (RandomAccessFile f = new RandomAccessFile(mem, "rw")) { f.setLength(0x20000); f.seek(0x3000); f.write(table); }
        try (PrintWriter w = new PrintWriter(maps)) { w.println("00001000-00020000 rw-p 00000000 00:00 0"); }
        ThorData.Log quiet = new ThorData.Log() { public void line(String s) {} };
        long later = System.currentTimeMillis() + 60000;
        ThorItems.Search how = new ThorItems.Search();
        check(ThorItems.tables(maps.getPath(), mem.getPath(), null, 4096, found, later, how, quiet).lots != null && how.tables == 1, "the loot table found by scanning memory");
        File there = new File(dir, "pagemap");   // the table's page (3) is there, all others only reserved
        try (RandomAccessFile f = new RandomAccessFile(there, "rw")) { f.setLength(0); f.setLength(0x20 * 8); f.seek(3 * 8 + 7); f.write(0x80); }
        how = new ThorItems.Search();
        check(ThorItems.tables(maps.getPath(), mem.getPath(), there.getPath(), 4096, found, later, how, quiet).lots != null && how.scanned == 4096, "only the pages in use are read");
        how = new ThorItems.Search();
        check(ThorItems.tables(maps.getPath(), mem.getPath(), null, 4096, found, 0, how, quiet).lots == null && how.late, "gives up at the deadline");

        // graces, map points and where the blocks lie, found together with the loot
        byte[] graces = table2(ThorFormats.GRACES, 0xEC, 100, new int[] {0x04, 71000, 0x30, 900}, new float[] {10, 20}, new int[] {10, 0, 0});
        byte[] points = table2(ThorFormats.POINTS, 0x100, 200, new int[] {0x04, 62000, 0x30, 901}, new float[] {1, 2}, new int[] {60, 42, 36});
        byte[] conv = conv();
        try (RandomAccessFile f = new RandomAccessFile(mem, "rw")) { f.seek(0x5000); f.write(graces); f.seek(0x7000); f.write(points); f.seek(0x9000); f.write(conv); }
        ThorItems.Tables t4 = ThorItems.tables(maps.getPath(), mem.getPath(), null, 4096, found, later, new ThorItems.Search(), quiet);
        check(t4.lots != null && t4.graces != null && t4.marks != null && t4.convs != null && !t4.all(), "four tables in one pass, the fifth still wanted");
        Map<Integer, String> places = new HashMap<>(); places.put(900, "A Grace"); places.put(901, "A Church");
        List<ThorItems.Item> more = new ArrayList<>();
        ThorItems.points(more, t4.graces, places, ThorItems.GRACE);
        ThorItems.points(more, t4.marks, places, ThorItems.PLACE);
        check(more.size() == 2 && more.get(0).flag == 71000 && more.get(0).area == 100000 && more.get(1).x == 1 + 42 * 256, "graces and places with names and positions");
        ThorItems.world(more, t4.convs);
        check(more.get(0).wa == 60 && more.get(0).wx == 10 + (100 + 40 * 256) - 4 && more.get(0).wz == 20 + (200 + 30 * 256) - 6, "a dungeon's spot on the world's map");
        Set<Integer> wanted = new HashSet<>(); wanted.add(1042360800);
        Map<Integer, float[]> foe = ThorFormats.characters(msb(), wanted);
        check(foe.size() == 1 && foe.get(1042360800)[2] == 30, "a boss's position from an MSB");
        Map<Integer, Map<Integer, float[]>> at = new HashMap<>(); at.put(block, foe);
        Map<Integer, String> bossNames = new HashMap<>(); bossNames.put(1042360800, "Tree Sentinel");
        ThorItems.bosses(more, at, bossNames);
        check(more.get(2).cat == ThorItems.BOSS && more.get(2).key().equals("boss\t1042360800"), "a boss shares its tick with the list of bosses");
        // characters who talk, named through their kind
        byte[] npcs = table2(ThorFormats.NPCS, 0x2E0, 523000000, new int[] {0x0C, 903, 0x30, 7000}, new float[] {0, 0}, new int[] {0, 0, 0});
        try (RandomAccessFile f = new RandomAccessFile(mem, "rw")) { f.seek(0xB000); f.write(npcs); }
        Map<Integer, ThorFormats.Npc> kinds = ThorItems.tables(maps.getPath(), mem.getPath(), null, 4096, found, later, new ThorItems.Search(), quiet).npcs;
        check(kinds != null && kinds.get(523000000).name == 903 && kinds.get(523000000).drop == 7000, "a character's name number and drop");
        List<ThorFormats.Person> who = ThorFormats.people(msb());
        check(who.size() == 1 && who.get(0).npc == 523000000 && who.get(0).z == 30, "a character who talks, from an MSB");
        Map<Integer, List<ThorFormats.Person>> folk = new HashMap<>(); folk.put(block, who);
        Map<Integer, String> npcText = new HashMap<>(); npcText.put(903, "Merchant Kale");
        List<ThorItems.Item> met = new ArrayList<>(); Map<Integer, ThorFormats.Ware> wares = shopRows();
        byte[] esd = {5, (byte) 0x82, -96, -122, 1, 0, (byte) 0xA1, (byte) 0x82, -95, -122, 1, 0, (byte) 0xA1, 9};   // shop 100000 to 100001
        List<int[]> opened = ThorFormats.shops(esd, wares.keySet());
        check(opened.size() == 1 && opened.get(0)[0] == 100000 && opened.get(0)[1] == 100001, "a shop opened by a talk script");
        byte[] round = esd.clone(); round[8] = -72;   // ends at 100024, which is no row
        check(ThorFormats.shops(round, wares.keySet()).size() == 1 && ThorFormats.shops(round, new HashSet<Integer>()).isEmpty(), "a block of shop rows whose last number is none");
        Map<Integer, ThorFormats.Ware> recipes = new HashMap<>(); recipes.put(30000, new ThorFormats.Ware()); recipes.put(37100, new ThorFormats.Ware());
        check(!ThorItems.merchants(recipes) && ThorItems.merchants(wares), "the crafting recipes are not taken for a shop");
        List<int[]> three = java.util.Arrays.asList(new int[] {100500, 100524}, new int[] {100625, 100649}, new int[] {100650, 100674});
        Map<String, java.util.Set<String>> only = new HashMap<>();
        only.put("100625-100649", java.util.Collections.singleton("Nomadic Merchant")); only.put("100650-100674", java.util.Collections.singleton("Isolated Merchant"));
        check(ThorItems.own(three, "Merchant Kal\u00e9", only).size() == 1 && ThorItems.own(three, "Twin Maiden Husks", only).size() == 3, "other merchants' blocks are left out");
        java.util.Set<Integer> on = new HashSet<>(java.util.Arrays.asList(500, 701));
        check(ThorItems.left("0:600:1", on) == 1 && ThorItems.left("0:701:1", on) == ThorItems.SOLD && ThorItems.left("400:600:1", on) == ThorItems.LOCKED
                && ThorItems.left("500:0:-1", on) == ThorItems.ENDLESS && ThorItems.left("400:0:-1/0:701:1", on) == ThorItems.SOLD && ThorItems.left("0:701:3", new HashSet<>(java.util.Arrays.asList(701))) == 2 && ThorItems.left("0:700:3", on) == 1
                && ThorItems.left("400:600:1", null) == ThorItems.ENDLESS, "stock by the game's flags: locked, sold out, how many left");
        check(ThorItems.cost("0:600:1:200", on) == 200 && ThorItems.cost("400:0:-1:50/0:0:-1:80", on) == 80 && ThorItems.cost("0:701:1:300", on) == 300 && ThorItems.cost("0:0:-1", on) == ThorFormats.OWN,
                "the price of what is on sale");
        Map<Integer, ThorFormats.Ware> unpriced = new HashMap<>(); ThorFormats.Ware w = new ThorFormats.Ware(); w.kind = ThorFormats.GOODS; w.item = 5; unpriced.put(100000, w);
        Map<Integer, Map<Integer, Integer>> own = new HashMap<>(); own.put(ThorFormats.GOODS, java.util.Collections.singletonMap(5, 40));
        ThorItems.price(unpriced, own); check(w.price == 40, "a row without a price takes the item's");
        Map<Integer, List<int[]>> talk = new HashMap<>(); talk.put(1000, opened);
        ThorItems.people(met, folk, kinds, npcText, new HashSet<String>(), talk, wares, names(10010, "Golden Seed", 1000000, "Dagger"));
        check(met.size() == 1 && met.get(0).cat == ThorItems.PERSON && ThorItems.sells(met.get(0).name), "an NPC with a name, and a merchant");
        check(met.get(0).wares.equals("Golden Seed, Dagger") && ThorItems.load(ThorItems.save(met)).get(0).wares.equals(met.get(0).wares), "what a merchant sells, kept");

        Map<Integer, ThorFormats.Lot> enemy = ThorFormats.lots(param(new int[][] {{7000, 1000000, ThorFormats.WEAPON, 1042367100}}), 0);
        List<ThorItems.Item> dropped = new ArrayList<>();
        ThorItems.drops(dropped, folk, kinds, enemy, lots, names(10010, "Golden Seed", 1000000, "Dagger"));
        check(dropped.size() == 1 && dropped.get(0).how == ThorItems.DROPPED && dropped.get(0).name.equals("Dagger") && dropped.get(0).key().equals("drop\t7000"), "a drop where its owner stands");
        check(ThorItems.load(ThorItems.save(dropped)).get(0).y == dropped.get(0).y && !Float.isNaN(dropped.get(0).y), "its height, kept");
        Map<Integer, Map<Integer, Integer>> pictures = new HashMap<>(); Map<Integer, Integer> blades = new HashMap<>(); blades.put(1000000, 77); pictures.put(ThorFormats.WEAPON, blades);
        ThorItems.pictures(dropped, pictures);
        check(ThorFormats.pictures(equip(ThorFormats.EQUIP[1], 0x298, 1000000, 0xBE, 77), 0, 1).get(1000000) == 77, "a picture number from the weapons' table");
        ThorItems.Item kale = new ThorItems.Item(); kale.name = "Merchant Kal\u00e9"; kale.wares = "Crafting Kit, Godrick's Great-Rune";
        check(ThorItems.answers(kale, new String[] {"kale"}) && ThorItems.answers(kale, ThorItems.fold("Kal\u00e9 merch").split(" ")), "a search without the accent, in any order");
        check(ThorItems.answers(kale, ThorItems.fold("godricks great rune").split(" ")) && !ThorItems.answers(kale, ThorItems.fold("crafting rune").split(" ")) && !ThorItems.answers(kale, new String[0]),
                "apostrophes and hyphens, one ware at a time");
        check(dropped.get(0).pics.equals("77") && ThorItems.load(ThorItems.save(dropped)).get(0).pics.equals("77"), "a drop's picture number, kept");
        check(ThorItems.load(ThorItems.save(more)).get(0).wx == more.get(0).wx, "world positions kept");
        Map<Integer, String> goods = new HashMap<>(), weapons = new HashMap<>();
        ThorFormats.texts(fmg(10010, "Golden Seed"), goods); ThorFormats.texts(fmg(1000000, "Dagger"), weapons);
        Map<Integer, Map<Integer, String>> names = new HashMap<>(); names.put(1, goods); names.put(2, weapons);
        List<ThorItems.Item> items = ThorItems.join(found, lots, names);
        check(items.size() == 1 && items.get(0).name.equals("Golden Seed, Dagger") && items.get(0).cat == ThorItems.UPGRADE && items.get(0).flag == 1042367000, "names, the following row, category");
        List<ThorItems.Item> again = ThorItems.load(ThorItems.save(items));
        check(again.size() == 1 && again.get(0).name.equals(items.get(0).name) && again.get(0).x == items.get(0).x, "kept and read back");

        boolean threw = false; try { ThorFormats.treasures(new byte[] {'M', 'S', 'B', ' ', 1, 0, 0, 0, 16, 0, 0, 0}); } catch (IOException e) { threw = true; }
        check(threw, "a cut file is refused");

        // the panel draws the map with items and filters without failing
        ThorStore store = new ThorStore(new File(dir, "store"));
        check(store.area(60) != null, "store");
    }
}
