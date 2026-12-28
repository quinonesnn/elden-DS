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
        File dir = new File(args[0]); File mem = new File(dir, "mem"), maps = new File(dir, "maps");
        try (RandomAccessFile f = new RandomAccessFile(mem, "rw")) { f.setLength(0x20000); f.seek(0x3000); f.write(table); }
        try (PrintWriter w = new PrintWriter(maps)) { w.println("00001000-00020000 rw-p 00000000 00:00 0"); }
        ThorData.Log quiet = new ThorData.Log() { public void line(String s) {} };
        long later = System.currentTimeMillis() + 60000;
        ThorItems.Search how = new ThorItems.Search();
        check(ThorItems.table(maps.getPath(), mem.getPath(), null, 4096, found, later, how, quiet) != null && how.tables == 1, "the table found by scanning memory");
        File there = new File(dir, "pagemap");   // the table's page (3) is there, all others only reserved
        try (RandomAccessFile f = new RandomAccessFile(there, "rw")) { f.setLength(0); f.setLength(0x20 * 8); f.seek(3 * 8 + 7); f.write(0x80); }
        how = new ThorItems.Search();
        check(ThorItems.table(maps.getPath(), mem.getPath(), there.getPath(), 4096, found, later, how, quiet) != null && how.scanned == 4096, "only the pages in use are read");
        how = new ThorItems.Search();
        check(ThorItems.table(maps.getPath(), mem.getPath(), null, 4096, found, 0, how, quiet) == null && how.late, "gives up at the deadline");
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
