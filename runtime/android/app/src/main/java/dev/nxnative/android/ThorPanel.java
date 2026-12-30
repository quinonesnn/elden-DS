package dev.nxnative.android;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/**
 * The second screen's pages, drawn and touched without Android views: ThorScreen owns the window and does what a button asks (Host). Laid out in units of a 1080th of
 * the display's shorter side, so any second display works. Each draw rebuilds the list of what can be touched. Text is typed on a keyboard of its own: the window never
 * takes the key focus, so the gamepad stays with the game.
 */
final class ThorPanel {
    /** The game's own map (ThorScreen reads its tiles in the background) */
    interface Art { boolean ready(); Bitmap tile(int key, boolean all); String state(); }
    Art art;
    /** The game's own bars and rune pictures, once read; null: the plain ones */
    ThorHudArt hud; ThorGear.Now gear; boolean holding; String gearState = "", limits = "", spirits = ""; String[] gearWords, tryWords; boolean finding; int found;
    private boolean wheel() { return store.on("wheel", true); }
    private boolean arts() { return hud != null && hud.ready && store.on("gamebars", true); }
    private boolean real() { return arts() && hud.bars(); }
    private final HashMap<Integer, Bitmap> itemPics = new HashMap<>();
    /** The game's own picture of an item, or null */
    private Bitmap itemPic(int id) { return art(id > 0 ? store.icons.get(id) : null); }
    /** Dungeons and castles are all closed to Torrent; the open worlds and the underground go by the game's own mark */
    static boolean rides(int block) { int a = block >= 10000 ? block / 10000 : block; return a == 60 || a == 61 || a == 62 || a == 12; }
    private Bitmap art(Integer n) { return art(n, false); }
    private Bitmap art(Integer n, boolean grey) {
        if (n == null || n == 0 || !arts()) return null;
        int key = grey ? -n : n; if (itemPics.containsKey(key)) return itemPics.get(key);
        if (itemPics.size() > 40) itemPics.clear();
        ThorHudArt.Pic p = hud.item(n);
        if (p != null && grey) for (int i = 0; i < p.p.length; i++) { int q = p.p[i], v = ((q >> 16 & 255) * 3 + (q >> 8 & 255) * 6 + (q & 255)) / 10 * 5 / 8; p.p[i] = (q >>> 24) * 5 / 8 << 24 | v << 16 | v << 8 | v; }
        Bitmap b = p == null ? null : Bitmap.createBitmap(p.p, p.w, p.h, Bitmap.Config.ARGB_8888);
        itemPics.put(key, b); return b;
    }
    interface Host { void act(int action); void use(int box, int place); void select(int box, int place); void rest(int box); void release(); void learn(); void graphics(int preset); void fps(int cap); void frameGen(boolean on); void redraw(); void pickImage();
        void test(boolean costs); void option(int i); void driver(boolean asterwake); void threads(boolean on); void lighter(); void cool(int i); void coolTest(); void coolFirst(int answer); void effect(int i); }
    ThorFx fx;
    boolean ask;   // the one question of the first start, in place of the pages
    ThorSpeed speed; ThorCool cool; String heat = ""; boolean driverOn, driverNow, threadsOn; String driverInfo = "";

    static final String[] ACTS = {"Map", "Menu", "First item", "First spell", "Pouch up", "Pouch right", "Pouch down", "Pouch left", "First item + use", "Use item",
            "Next item", "Next spell", "Right weapon", "Left weapon", "Two-hand right", "Two-hand left", "Crouch", "Lock on", "Skill", "Jump"};
    static final int[] FIRST = {0, 1, 2, 4, 5, 3, 7, 6, 16};
    static final int POUCH = 4;
    private static final int[][] ORDERS = {{0, 1, 2, 3}, {0, 1, 3, 2}, {0, 2, 1, 3}, {0, 2, 3, 1}, {0, 3, 1, 2}, {0, 3, 2, 1}};   // the pouch slot of up, right, down, left
    static final String[] THEMES = {"Gold", "Moon", "Scarlet", "Forest", "Ash", "High contrast"};
    // background, card, pressed card, line, accent, text, soft text
    private static final int[][] COLORS = {
        {0xFF0D0B08, 0xFF17130D, 0xFF4A3D1F, 0xFF4B3D24, 0xFFE0C07A, 0xFFF1EADB, 0xFFB9AE98},
        {0xFF080B12, 0xFF121826, 0xFF22365C, 0xFF28344C, 0xFF8FB8F2, 0xFFE8EEFA, 0xFF93A0B8},
        {0xFF110808, 0xFF1F1111, 0xFF5A2420, 0xFF43282A, 0xFFE8806C, 0xFFF7E8E4, 0xFFB89A95},
        {0xFF080D09, 0xFF121B14, 0xFF27482D, 0xFF2A3A2D, 0xFF93CC8B, 0xFFE9F3E7, 0xFF98AA97},
        {0xFF0D0D0D, 0xFF1A1A1A, 0xFF444444, 0xFF363636, 0xFFDADADA, 0xFFF2F2F2, 0xFFA2A2A2},
        {0xFF000000, 0xFF000000, 0xFF665500, 0xFFFFFFFF, 0xFFFFE14D, 0xFFFFFFFF, 0xFFE0E0E0}};
    List<ThorItems.Item> items = java.util.Collections.emptyList();
    String lootState = "";
    private ThorItems.Item chosenItem;
    private boolean lootOpen;
    private static final int[] LOOT_COLORS = {0xFFFFD75E, 0xFFFF6B5E, 0xFF8FB0D9, 0xFF5FD3C4, 0xFFB9A1FF, 0xFF58A6FF, 0xFF8FD17A, 0xFFE6C35C, 0xFFD0342C, 0xFFE8DCC0, 0xFF6FD6A8};
    /** All shown but the plain items, which are many */
    private static final int SHOWN = 0x7BF;
    private String query = "";
    private static final int HP = 0xFFB23A32, FP = 0xFF3F72B8, ST = 0xFF4E9350, DEATH = 0xFFE7E7E7, GRACE = 0xFFE6C35C, MINE = 0xFF5FB3E8;
    static final int HOME = 0, MAP = 1, QUESTS = 2, SETTINGS = 3, NOTES = 4, STATS = 5;
    private static final String[] TABS = {"Home", "Map", "Quests", "Settings", "Notes", "Stats"};

    final ThorStore store; final Host host;
    // what the data thread last read (set on the UI thread)
    ThorData.Status status; ThorData.Place place; HashSet<Integer> flags; int[] slots; HashMap<Integer, Integer> counts;
    float heading; boolean moved;
    String message = "", perf = "", session = "", notice = "", graphicsInfo = "", check = "";
    long noticeUntil;
    int graphics = -1, cap; boolean frameGen, frameGenThere, dim;
    Bitmap picture;

    int tab;
    private boolean editing, speedPage; private int view;   // of the lists: 0 quests, 1 bosses, 2 items, 3 places, 4 paths
    private int edited = -1, openQuest = -1, openRegion = -1, openGroup = -1, openSpots = -1, openPath = -1;
    final float[] scroll = new float[6]; private float reach;
    private float typed0; private String typed; private int typing;   // 1 a button's name, 2 a note, 3 a search of the map; the target in noteAt / edited
    private int noteAt; private boolean caps = true;
    private float mapX, mapZ, zoom = 0.5f; private boolean follow = true; private int mapArea; private ThorStore.Pin chosen;
    private int fitStep; private float[] fitA; private float fitScale, fitX, fitY;   // placing the user's picture: 0 off, 1 the first place, 2 the second

    private static final class Zone { float l, t, r, b; int id, arg; }
    private final List<Zone> zones = new ArrayList<>();
    private Zone down; private float downX, downY, lastX, lastY, pinch; private boolean dragged;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG), image = new Paint(2);
    private final RectF box = new RectF();
    private float u = 1, w, h, big = 1; private int[] c = COLORS[0];
    private Canvas g;

    ThorPanel(ThorStore store, Host host) { this.store = store; this.host = host; tab = 0; }

    void size(int width, int height) { u = Math.max(0.1f, Math.min(width, height) / 1080f); w = width / u; h = height / u; }

    void say(String s, long now) { notice = s; noticeUntil = now + 6000; }

    // ---- drawing helpers ----

    /** Room kept for the frame at the sides, where a page starts under its title, and the tabs' height */
    private static final int M = 54, TOP = 108, TABS_TALL = 116, FOOT = 24;
    private static final int RED = 0xFFF08A7C;
    Typeface title = Typeface.DEFAULT_BOLD, body = Typeface.DEFAULT;   // the bundled ones, once ThorScreen has loaded them
    final ThorStats stats = new ThorStats(); final ThorStock stock = new ThorStock(); ThorPress press;
    private boolean plain, keys, measuring; private int edge;
    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Bitmap paper; private int paperTheme = -1; private final HashMap<Long, Bitmap> marks = new HashMap<>();

    static int mix(int a, int b, float k) {
        int r = 0xFF;
        for (int s = 16; s >= 0; s -= 8) r = r << 8 | Math.round((a >> s & 255) * k + (b >> s & 255) * (1 - k));
        return r;
    }
    private void rect(float l, float t, float r, float b, float round, int color) {
        fill.setColor(color); box.set(l, t, r, b);
        if (round > 0) g.drawRoundRect(box, round, round, fill); else g.drawRect(box, fill);
    }
    /** A box with an edge; ornate: the thin second line inside */
    private void card(float l, float t, float r, float b, int line, int inside, boolean ornate) {
        rect(l, t, r, b, 0, line); rect(l + 2, t + 2, r - 2, b - 2, 0, inside);
        if (ornate && !plain) { rect(l + 7, t + 7, r - 7, b - 7, 0, c[3]); rect(l + 8.5f, t + 8.5f, r - 8.5f, b - 8.5f, 0, inside); }
    }

    /** The page's ground and frame, drawn into one picture per theme and size: every redraw then costs one copy */
    private void ground(int theme) {
        int pw = Math.max(1, Math.round(w * u)), ph = Math.max(1, Math.round(h * u));
        if (paper == null || paperTheme != theme || paper.getWidth() != pw || paper.getHeight() != ph) {
            marks.clear(); paperTheme = theme;
            paper = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888);
            Canvas k = new Canvas(paper);
            k.drawColor(c[0]); k.scale(u, u);
            if (!plain) {
                fill.setColor(0xFFFFFFFF);
                fill.setShader(new RadialGradient(w / 2, h * 0.3f, Math.max(w, h) * 0.62f, mix(c[4], c[0], 0.085f), c[0], Shader.TileMode.CLAMP));
                box.set(0, 0, w, h); k.drawRect(box, fill); fill.setShader(null);
            }
            pen.setStyle(Paint.Style.STROKE);
            for (int i = 0; i < (plain ? 1 : 2); i++) {   // scooped corners
                float a = i == 0 ? 12 : 20, s = i == 0 ? 42 : 52, m = i == 0 ? 30 : 38;
                Path p = new Path();
                p.moveTo(s, a); p.lineTo(w - s, a); p.quadTo(w - s + 2, s - 2, w - a, s); p.lineTo(w - a, h - s); p.quadTo(w - s + 2, h - s + 2, w - s, h - a);
                p.lineTo(s, h - a); p.quadTo(s - 2, h - s + 2, a, h - s); p.lineTo(a, s); p.quadTo(s - 2, s - 2, s, a); p.close();
                pen.setStrokeWidth(i == 0 ? 2.2f : 1.5f); pen.setColor(i == 0 ? edge : c[3]); k.drawPath(p, pen);
            }
            fill.setColor(c[4]);
            float[][] d = {{22, 22, 6, 6}, {w - 22, 22, 6, 6}, {22, h - 22, 6, 6}, {w - 22, h - 22, 6, 6}, {w / 2, 12, 10, 8}, {w / 2 - 36, 12, 5, 4}, {w / 2 + 36, 12, 5, 4}};
            for (float[] q : d) { Path p = new Path(); p.moveTo(q[0], q[1] - q[3]); p.lineTo(q[0] + q[2], q[1]); p.lineTo(q[0], q[1] + q[3]); p.lineTo(q[0] - q[2], q[1]); p.close(); k.drawPath(p, fill); }
        }
        box.set(0, 0, pw, ph); g.drawBitmap(paper, null, box, image);
    }

    private static final int BARE = 0, SLOT = 1, DISC = 2, DISC_ON = 3, SOLID = 4;
    /** An icon in the middle of x, y; kept as a picture too. SLOT: in a square with a glow, DISC: in a round button, SOLID: filled */
    private void icon(int which, float x, float y, float size, int color, int kind, int glow) {
        int px = Math.max(4, Math.round(size * u));
        long key = ((long) color << 32) ^ ((long) glow << 14) ^ ((long) px << 40) ^ (which + 1) << 4 ^ kind;
        Bitmap b = marks.get(key);
        if (b == null) {
            if (marks.size() > 160) marks.clear();
            b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            Canvas k = new Canvas(b); k.scale(px / 100f, px / 100f);
            float in = 100;
            if (kind == SLOT) {
                fill.setColor(edge); box.set(0, 0, 100, 100); k.drawRect(box, fill);
                fill.setColor(plain ? c[0] : 0xFFFFFFFF); if (!plain) fill.setShader(new RadialGradient(50, 50, 62, glow, mix(c[0], 0xFF000000, 0.7f), Shader.TileMode.CLAMP));
                box.set(2, 2, 98, 98); k.drawRect(box, fill); fill.setShader(null); in = 62;
            } else if (kind == DISC || kind == DISC_ON) {
                fill.setColor(kind == DISC_ON ? c[4] : edge); k.drawCircle(50, 50, 50, fill);
                fill.setColor(kind == DISC_ON ? mix(c[4], c[1], 0.18f) : c[1]); k.drawCircle(50, 50, 47.5f, fill); in = 54;
            }
            if (which >= 0) {
            float f = in / 24, off = (100 - in) / 2;
            k.save(); k.translate(off, off); k.scale(f, f);
            Paint p = kind == SOLID ? fill : pen;
            p.setColor(color); pen.setStyle(Paint.Style.STROKE); pen.setStrokeWidth(plain ? 2 : 1.6f); pen.setStrokeCap(Paint.Cap.ROUND); pen.setStrokeJoin(Paint.Join.ROUND);
            k.drawPath(ThorIcons.path(which), p); k.restore();
            }
            marks.put(key, b);
        }
        float l = Math.round((x - size / 2) * u) / u, t = Math.round((y - size / 2) * u) / u;
        box.set(l, t, l + px / u, t + px / u); g.drawBitmap(b, null, box, image);
    }

    private void face(float size, boolean bold) {
        boolean t = bold && !keys;
        text.setTypeface(plain ? bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT : t ? title : body);
        text.setTextSize(size * big * (plain ? 1 : t ? 0.92f : 1.13f));   // the text face is small for its size
    }
    private float write(String s, float x, float y, float size, int color, int align, boolean bold, float max) {
        face(size, bold); text.setColor(color);
        text.setTextAlign(align == 0 ? Paint.Align.LEFT : align == 1 ? Paint.Align.CENTER : Paint.Align.RIGHT);
        float wide = text.measureText(s);
        if (max > 0 && wide > max) {
            float fit = Math.max(0.78f, max / wide);
            face(size * fit, bold); wide = text.measureText(s);
            while (wide > max && s.length() > 2) { s = s.substring(0, s.length() - 2).trim() + "\u2026"; wide = text.measureText(s); }
        }
        g.drawText(s, x, y, text);
        return wide;
    }
    /** Text over several lines; returns the y below it */
    private float wrap(String s, float x, float y, float size, int color, float max, boolean show) {
        String line = "";
        for (String word : s.split(" ")) {
            String t = line.isEmpty() ? word : line + " " + word;
            face(size, false);
            if (!line.isEmpty() && text.measureText(t) > max) { if (show) write(line, x, y, size, color, 0, false, 0); y += size * big * 1.32f; line = word; } else line = t;
        }
        if (show) write(line, x, y, size, color, 0, false, 0);
        return y + size * big * 1.32f;
    }
    private Zone zone(float l, float t, float r, float b, int id, int arg) { Zone z = new Zone(); z.l = l; z.t = t; z.r = r; z.b = b; z.id = id; z.arg = arg; zones.add(z); return z; }
    private boolean held(int id, int arg) { return down != null && !dragged && down.id == id && down.arg == arg; }
    private void button(float l, float t, float r, float b, String s, String sub, int id, int arg, boolean on) { button(l, t, r, b, s, sub, id, arg, on, c[5]); }
    private void button(float l, float t, float r, float b, String s, String sub, int id, int arg, boolean on, int ink) {
        boolean p = held(id, arg);
        card(l, t, r, b, p || on ? c[4] : edge, p ? c[2] : on ? mix(c[4], c[1], 0.16f) : c[1], false);
        float mid = (t + b) / 2, size = Math.min(keys ? 40 : 33, (b - t) * 0.42f);
        boolean two = sub != null && !sub.isEmpty();
        write(s, (l + r) / 2, mid + size * 0.35f * big - (two ? size * 0.55f : 0), size, on ? c[4] : ink, 1, true, r - l - 20);
        if (two) write(sub, (l + r) / 2, mid + size * 0.35f * big + size * 0.66f, size * 0.82f, c[6], 1, false, r - l - 20);
        zone(l, t, r, b, id, arg);
    }
    /** A round button with an icon */
    private void disc(float x, float y, int which, int id, int arg, boolean on) {
        boolean p = held(id, arg);
        icon(which, x, y, 92, on || p ? c[4] : c[5], on || p ? DISC_ON : DISC, 0);
        zone(x - 52, y - 52, x + 52, y + 52, id, arg);
    }
    /** The page's name, and what is right of it; returns where that starts */
    private void header(String name, String right) {
        float wide = right.isEmpty() ? 0 : write(right, w - M - 8, 74, 29, c[6], 2, false, (w - 2 * M) * 0.52f);
        write(name, M + 8, 76, 38, c[4], 0, true, w - 2 * M - wide - 50);
    }
    /** Two choices in the header's right corner. Also covers what scrolled under the header */
    private void pair(String a, String b, int id, boolean second) {
        zone(0, 0, w, TOP, 0, 0);
        float wide = Math.min(210, (w - 2 * M) * 0.26f), r = w - M;
        button(r - 2 * wide - 10, 30, r - wide - 10, 92, a, null, id, 0, !second); button(r - wide, 30, r, 92, b, null, id, 1, second);
    }

    private static final int TAB = 1, OFF = 2, ACT = 3, EDIT = 4, SLOTS = 5, ADD = 6, PICK = 7, RENAME = 8, LEFT = 9, RIGHT = 10, DELETE = 11, DONE = 12, ZOOM = 13, FOLLOW = 14, PIN = 15,
            PICTURE = 16, UNPIN = 17, SIDE = 18, QUEST = 19, STEP = 20, REGION = 21, BOSS = 22, GFX = 23, FPS = 24, GEN = 25, THEME = 26, TOGGLE = 27, NOTE = 28, NOTENEW = 29, NOTEDEL = 30,
            KEY = 31, MAPAREA = 32, ORDER = 33, FITOFF = 34, REFIT = 35, CLEAR = 36, PAGE = 37, TEST = 38, OPTION = 39, DRIVER = 40, THREADS = 41, LIGHTER = 42, COOL = 43, COOLTEST = 44, BOX = 45, USEKEY = 46, ASK = 47, LEAD = 48, LEADOFF = 49, THING = 50, GROUP = 51, SPOT = 52, SPOTS = 53, LEFTONLY = 54, PATH = 55, STOP = 56, GOPATH = 57, SKIP = 58, MET = 59, FOLKS = 60, EFFECT = 61,
            LOOT = 62, LOOTCAT = 63, LOOTHIDE = 64, LOOTMARK = 65, LOOTFIND = 66, LOOTCLEAR = 67, LOOTSPOIL = 68, LOOTGRACE = 69, WARE = 70, HOLD = 71;
    private static final String[] TOGGLES = {"notes", "large", "hidebosses", "slim", "hidemap", "gamebars", "slowpouch", "wheel", "people", "rest"};

    void draw(Canvas canvas, long now) {
        synchronized (store) {
            g = canvas; zones.clear();
            int theme = Math.max(0, Math.min(COLORS.length - 1, store.num("theme", 0)));
            c = COLORS[theme]; plain = theme == 5; edge = plain ? 0xFFFFFFFF : mix(c[4], c[0], 0.5f);
            big = store.on("large", false) ? 1.16f : 1; keys = false; measuring = false;
            if (dim) { g.drawColor(0xFF000000); return; }
            if (noticeUntil > now + 60000) noticeUntil = now + 6000;   // set by a touch, which has no clock
            ground(theme);
            g.save(); g.scale(u, u);
            if (tab == NOTES && !store.on("notes", true)) tab = HOME;
            float end = low();
            reach = 0;
            if (ask) question();
            else if (typed != null) keyboard();
            else {
                if (tab == HOME) home(end); else if (tab == MAP) map(end); else if (tab == QUESTS) quests(end); else if (tab == SETTINGS) settings(end); else if (tab == STATS) stats(end); else notes(end);
                tabs(end);
            }
            if (now < noticeUntil && !notice.isEmpty()) {
                card(M, 26, w - M, 98, c[4], c[2], false);
                write(notice, w / 2, 73, 33, c[5], 1, false, w - 2 * M - 40);
            }
            g.restore(); g = null;
        }
    }
    /** Asked once: whether to run cooler, and how far */
    private void question() {
        header("Run cooler?", "");
        float y = wrap("Lower temperatures and longer battery. Pick what matters most to you:", M + 8, TOP + 34, 33, c[5], w - 2 * M - 16, true), b = h - FOOT - 24;
        float foot = b - 62, gap = 16, tall = (foot - y - 2 * gap) / 3;
        int some = 0, all = 0; for (ThorCool.Option o : cool.options) { if (ThorCool.chosen(o, 1)) some++; if (ThorCool.chosen(o, 2)) all++; }
        String[] s = {"Cooler and steady", "Coolest", "No thanks"};
        String[][] n = {{"Turns on " + some + " of the " + all + " cooling options.", "On a Thor Max: about 74\u00B0C, steady 30 fps"}, {"Turns on all " + all + " cooling options.", "On a Thor Max: low to mid 60s \u00B0C, but slight fps dips"}, {"Leaves them all off.", "Runs hotter and uses more battery"}};
        for (int i = 0; i < 3; i++, y += tall + gap) {
            int answer = (i + 1) % 3; boolean p = held(ASK, answer), first = i == 0;
            card(M, y, w - M, y + tall, first || p ? c[4] : edge, p ? c[2] : first ? mix(c[4], c[1], 0.16f) : c[1], false);
            float m = y + tall / 2;
            write(s[i], M + 30, m - 42, 40, c[4], 0, true, w - 2 * M - 60);
            write(n[i][0], M + 30, m + 14, 31, c[5], 0, false, w - 2 * M - 60); write(n[i][1], M + 30, m + 62, 31, c[5], 0, false, w - 2 * M - 60);
            zone(M, y, w - M, y + tall, ASK, answer);
        }
        write("Change it any time: Settings, then Speed", w / 2, b - 12, 29, c[6], 1, false, w - 2 * M - 16);
    }
    /** Where the tabs start */
    private float low() { return h - FOOT - TABS_TALL; }

    private static final int[] ORDER_OF = {HOME, MAP, QUESTS, NOTES, STATS, SETTINGS}, TAB_ICONS = {ThorIcons.HOME, ThorIcons.MAP, ThorIcons.QUESTS, ThorIcons.SETTINGS, ThorIcons.NOTES, ThorIcons.STATS};
    private void tabs(float y) {
        boolean notes = store.on("notes", true);
        int n = notes ? 7 : 6, k = 0; float one = (w - 2 * M) / n, bottom = h - FOOT;
        zone(0, y - 8, w, h, 0, 1);   // what scrolled under the tabs cannot be touched there
        rect(M, y, w - M, y + 2, 0, c[3]);
        for (int i : ORDER_OF) {
            if (i == NOTES && !notes) continue;
            tabAt(M + k++ * one, y, one, bottom, TABS[i], TAB_ICONS[i], tab == i, TAB, i);
        }
        tabAt(M + k * one, y, one, bottom, "Off", ThorIcons.OFF, false, OFF, 0);
    }
    private void tabAt(float l, float y, float one, float bottom, String s, int which, boolean on, int id, int arg) {
        boolean lit = on || held(id, arg);
        if (on) { rect(l, y + 2, l + one, bottom, 0, mix(c[4], c[0], 0.13f)); rect(l, y, l + one, y + 3, 0, c[4]); }
        icon(which, l + one / 2, y + 42, 50, lit ? c[4] : c[6], BARE, 0);
        write(s, l + one / 2, y + 98, 26, lit ? c[4] : c[6], 1, false, one - 8);
        zone(l, y, l + one, h, id, arg);
    }

    // ---- home ----

    private void bar(String name, int now, int max, int color, float y, float tall, float right) {
        float x = M + 62, end = right - 172;
        write(name, M + 4, y + tall / 2 + 10, 27, c[6], 0, true, 0);
        float at = max > 0 ? Math.max(0, Math.min(1f, now / (float) max)) : 0;
        if (real()) { write(now + " / " + max, right, y + tall / 2 + 10, 28, c[5], 2, false, 162); own(x, y, end, tall, at, color); return; }
        card(x, y, end, y + tall, edge, mix(c[0], 0xFF000000, 0.6f), false);
        if (at > 0) rect(x + 5, y + 5, x + 5 + (end - x - 10) * at, y + tall - 5, 0, color);
        write(now + " / " + max, right, y + tall / 2 + 10, 28, c[5], 2, false, 162);
    }
    /** The game's own bar at x: its ends as they are, its middle drawn out, its fill cut where the value is. Both are put together once per length */
    private void own(float x, float y, float end, float tall, float at, int color) {
        ThorHudArt a = hud; ThorHudArt.Pic b = a.pics[ThorHudArt.BASE], f = a.pics[color == FP && a.pics[ThorHudArt.BLUE] != null ? ThorHudArt.BLUE : color == ST && a.pics[ThorHudArt.GREEN] != null ? ThorHudArt.GREEN : ThorHudArt.RED];
        float k = Math.min(tall * 0.58f / (a.bottom - a.top), (tall + 10) / b.h), high = b.h * k, t = y + tall / 2 - (a.top + a.bottom) / 2f * k, ends = Math.min(a.cap * k, (end - x) / 3);
        int pw = Math.max(8, Math.round((end - x) * u)), ph = Math.max(4, Math.round(high * u));
        long key = 1L << 62 | (long) pw << 20 | ph;
        Bitmap m = marks.get(key);
        if (m == null) {
            Bitmap s = Bitmap.createBitmap(b.p, b.w, b.h, Bitmap.Config.ARGB_8888);
            m = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888); Canvas v = new Canvas(m); float e = ends * u, w1 = b.w - 2 * a.cap;
            v.save(); v.clipRect(0, 0, e, ph); box.set(0, 0, e * b.w / a.cap, ph); v.drawBitmap(s, null, box, image); v.restore();
            v.save(); v.clipRect(pw - e, 0, pw, ph); box.set(pw - e * b.w / a.cap, 0, pw, ph); v.drawBitmap(s, null, box, image); v.restore();
            float g1 = (pw - 2 * e) / w1; v.save(); v.clipRect(e, 0, pw - e, ph); box.set(e - a.cap * g1, 0, e - a.cap * g1 + b.w * g1, ph); v.drawBitmap(s, null, box, image); v.restore();
            marks.put(key, m);
        }
        box.set(x, t, end, t + high); g.drawBitmap(m, null, box, image);
        if (at <= 0) return;
        float l = x + Math.min(a.left * k, ends), r = end - Math.min((b.w - a.right) * k, ends), t0 = t + a.top * k, t1 = t + a.bottom * k;
        int fw = Math.max(4, Math.round((r - l) * u)), fh = Math.max(2, Math.round((t1 - t0) * u));
        key = 3L << 61 | (long) (color & 0xFFFFFF) << 32 | (long) fw << 16 | fh;
        m = marks.get(key);
        if (m == null) {
            boolean own = f == a.pics[ThorHudArt.RED] ? color == HP && !a.grey : true;
            Bitmap s = Bitmap.createBitmap(own ? f.p : ThorHudArt.tint(f.p, color == HP ? 0xFFB5362C : color == FP ? 0xFF4479C4 : 0xFF57A052), f.w, f.h, Bitmap.Config.ARGB_8888);
            m = Bitmap.createBitmap(fw, fh, Bitmap.Config.ARGB_8888); box.set(0, 0, fw, fh); new Canvas(m).drawBitmap(s, null, box, image);
            marks.put(key, m);
        }
        g.save(); g.clipRect(l, t0 - 1, l + (r - l) * at, t1 + 1); box.set(l, t0, r, t1); g.drawBitmap(m, null, box, image); g.restore();
    }
    /** One of the game's pictures in a square, or nothing where it is not to be had; says whether it drew */
    private boolean piece(int which, float x, float y, float size) {
        ThorHudArt.Pic p = arts() ? hud.pics[which] : null;
        if (p == null) return false;
        int px = Math.max(4, Math.round(size * u)); long key = 5L << 60 | (long) which << 32 | px;
        Bitmap m = marks.get(key);
        if (m == null) {
            float k = px / (float) Math.max(p.w, p.h); m = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            Bitmap s = Bitmap.createBitmap(p.p, p.w, p.h, Bitmap.Config.ARGB_8888);
            for (; k < 0.5f && s.getWidth() > 8 && s.getHeight() > 8; k *= 2) { Bitmap q = Bitmap.createBitmap(s.getWidth() / 2, s.getHeight() / 2, Bitmap.Config.ARGB_8888); box.set(0, 0, q.getWidth(), q.getHeight()); new Canvas(q).drawBitmap(s, null, box, image); s = q; }   // by halves: smooth
            float w0 = p.w * px / (float) Math.max(p.w, p.h), h0 = p.h * px / (float) Math.max(p.w, p.h);
            box.set((px - w0) / 2, (px - h0) / 2, (px + w0) / 2, (px + h0) / 2); new Canvas(m).drawBitmap(s, null, box, image);
            marks.put(key, m);
        }
        float l = Math.round((x - size / 2) * u) / u, t = Math.round((y - size / 2) * u) / u;
        box.set(l, t, l + px / u, t + px / u); g.drawBitmap(m, null, box, image);
        return true;
    }
    private void number(String label, String value, float l, float y, int color, float size) {
        float wide = write(label, l, y, 28, c[6], 0, false, 0);
        write(value, w - M - 4, y, size, color, 2, true, w - M - l - wide - 16);
    }
    static String commas(int n) { return String.format(Locale.US, "%,d", n); }

    private int slotItem(int act) {
        if (slots == null) return -1;
        if (act == 2 || act == 8) { for (int i = 0; i < 10; i++) if (slots[i] != 0) return slots[i]; return -1; }   // the first quick item
        if (act < POUCH || act > POUCH + 3) return -1;
        int[] order = ORDERS[Math.abs(store.num("pouch", 0)) % ORDERS.length];
        return slots[10 + order[act - POUCH]];
    }
    private String named(int id) {
        if (id == 0) return "Empty";
        String n = store.items.get(id);
        return n == null ? "Item " + id : n;
    }
    private int many(int id, String name) {
        Integer k = counts == null || id <= 0 ? null : counts.get(id);
        return k != null && (k > 1 || name.startsWith("Flask")) ? k : -1;
    }
    private String item(int id) { String n = named(id); int k = many(id, n); return k >= 0 ? n + "  x" + k : n; }

    private static final int[] ACT_ICONS = {ThorIcons.MAP, ThorIcons.MENU, ThorIcons.GEM, ThorIcons.SPARK, ThorIcons.POUCH, ThorIcons.POUCH, ThorIcons.POUCH, ThorIcons.POUCH, ThorIcons.USE, ThorIcons.USE,
            ThorIcons.NEXT, ThorIcons.SPARK, ThorIcons.SWORD, ThorIcons.SHIELD, ThorIcons.BOTH, ThorIcons.BOTH, ThorIcons.CROUCH, ThorIcons.LOCK, ThorIcons.SKILL, ThorIcons.JUMP};
    private static final int CRIMSON = 0xFFF0958A, CERULEAN = 0xFF93B9F2, TEAL = 0xFF9FD0E8;

    private void home(float end) {
        header(editing ? edited >= 0 ? "Button " + (edited + 1) : "Edit buttons" : place != null ? areaName(place.block) : "Elden Ring", "");
        boolean wheel = wheel(); if (wheel) { editing = false; edited = -1; }
        else button(w - M - 130, 30, w - M, 92, editing ? "Done" : "Edit", null, EDIT, 0, editing);
        float y = TOP;
        if (!editing) {
            write(stats.brief() + "   " + session, w - M - (wheel ? 8 : 152), 74, 28, c[6], 2, false, (w - 2 * M) * 0.42f);
            boolean slim = store.on("slim", false);
            if (status != null) {
                float tall = slim ? 27 : 36, step = tall + (slim ? 9 : 12), mid = w - M - Math.min(390, (w - 2 * M) * 0.35f);
                bar("HP", status.hp, status.maxHp, HP, y, tall, mid - 34); bar("FP", status.fp, status.maxFp, FP, y + step, tall, mid - 34); bar("ST", status.stamina, status.maxStamina, ST, y + 2 * step, tall, mid - 34);
                rect(mid - 14, y, mid - 12.5f, y + 2 * step + tall, 0, c[3]);
                int lost = store.num("dropped", 0);
                float in = arts() && hud.pics[ThorHudArt.RUNES] != null ? tall + 14 : 0;
                if (in > 0) piece(ThorHudArt.RUNES, mid + 8 + in / 2 - 5, y + tall / 2, tall + 8);
                if (in > 0) piece(ThorHudArt.DROPPED, mid + 8 + in / 2 - 5, y + step + tall / 2, tall + 4);
                number("Runes", status.runes < 0 ? "--" : commas(status.runes), mid + 8 + in, y + tall / 2 + 13, c[4], slim ? 34 : 42);
                number("Dropped", lost > 0 ? commas(lost) : "None", mid + 8 + in, y + step + tall / 2 + 11, lost > 0 ? RED : c[6], slim ? 29 : 32);
                number("Deaths", String.valueOf(store.deaths), mid + 8 + in, y + 2 * step + tall / 2 + 11, c[5], slim ? 29 : 32);
                y += 3 * step + 4;
            } else { write(message, w / 2, y + 78, 33, c[6], 1, false, w - 2 * M - 20); y += 142; }
            if (wheel) { wheel(y + 4, end - 8); return; }
            if (slots != null && !slim) {
                StringBuilder s = new StringBuilder();
                for (int i = 0; i < 10; i++) if (slots[i] != 0) s.append(s.length() == 0 ? "" : "   \u00B7   ").append(item(slots[i]));
                if (s.length() > 0) { write(s.toString(), M + 4, y + 28, 27, c[6], 0, false, w - 2 * M - 8); y += 42; }
            }
            y += 6;
        } else if (edited >= 0) { edit(end); return; }
        else { write("Tap a button to change it", M + 8, y + 26, 30, c[6], 0, false, 0); y += 46; }
        int n = store.buttons.size() + (editing && store.buttons.size() < 15 ? 1 : 0), cols = 3, rows = Math.max(1, (n + cols - 1) / cols);
        float gap = 12, wide = (w - 2 * M - gap * (cols - 1)) / cols, tall = Math.min(212, (end - y - 14 - gap * (rows - 1)) / rows);
        for (int i = 0; i < n; i++) {
            float l = M + i % cols * (wide + gap), t = y + i / cols * (tall + gap);
            if (i == store.buttons.size()) { action(l, t, l + wide, t + tall, "Add", "A new button", ThorIcons.PLUS, c[4], 0, -1, 0, false, null, ADD, 0); continue; }
            ThorStore.Button b = store.buttons.get(i);
            boolean own = !b.name.isEmpty();
            int id = slotItem(b.act), which = ACT_ICONS[b.act], ink = c[4], count = -1; String sub = own ? ACTS[b.act] : "";
            if (id >= 0) {
                String in = named(id); count = many(id, in);
                if (!editing || !own) sub = in.startsWith("Flask of ") ? in.substring(9) : in;
                if (id == 0) ink = c[6];
                else if (in.startsWith("Flask")) { which = ThorIcons.FLASK; ink = in.contains("Crimson") ? CRIMSON : in.contains("Cerulean") ? CERULEAN : c[4]; }
                else if (in.contains("Steed Whistle")) { which = ThorIcons.HORSE; ink = TEAL; }
            } else if (b.act == 3 || b.act == 11) ink = CERULEAN;
            int left = editing ? ThorStock.FINE : stock.left(id, counts);
            if (left == ThorStock.OUT && ThorStock.flask(id)) count = 0;
            boolean low = !editing && left != ThorStock.OUT && which == ThorIcons.FLASK && ink == CRIMSON && status != null && status.hp > 0 && status.maxHp > 0 && status.hp * 10 < status.maxHp * 3;
            action(l, t, l + wide, t + tall, own ? b.name : ACTS[b.act], sub, which, ink, id == 0 ? c[6] : ink, count, left, low, itemPic(id), editing ? SLOTS : ACT, editing ? i : i << 8 | b.act);
        }
    }

    // ---- the quick slots, as the game shows them: spell above, weapons at the sides, item below, and what comes before and after it to either side ----

    private int slideBox = -1; private float slide;   // how far a finger has pulled it, in places
    private static final float PULL = 92; private static final float[] SIZE = {1, 0.47f, 0.38f, 0.3f};
    private float bw, bh;
    /** The box this many places from the middle one: its middle's distance and its size, between two while it is pulled */
    private float[] spot(float d) {
        float a = Math.min(3.999f, Math.abs(d)), x = 0; int i = (int) a; float f = a - i;
        float[] at = new float[5]; for (int k = 1; k < 5; k++) at[k] = at[k - 1] + (bw * SIZE[k - 1] + bw * (k < 4 ? SIZE[k] : 0.2f)) / 2 + 12;
        x = at[i] + (at[i + 1] - at[i]) * f; float z = SIZE[i] + ((i < 3 ? SIZE[i + 1] : 0.2f) - SIZE[i]) * f;
        return new float[] {d < 0 ? -x : x, z};
    }
    private static int turn(int i, int n) { return ((i % n) + n) % n; }
    private void wheel(float top, float end) {
        float name = 46, tall = end - top - name; bh = (tall - 12) / 2; bw = Math.min(bh * 0.82f, (w - 2 * M) / 5); float x = w / 2, mid = top + bh + 6;
        for (int box = 0; box < 4; box++) if (box != slideBox) row(box, x, mid);
        if (slideBox >= 0) row(slideBox, x, mid);   // over the others
        int box = slideBox >= 0 ? slideBox : ThorGear.ITEM; String s = "";
        if (gear == null) s = status == null ? "" : gearState.isEmpty() ? "Reading your equipment\u2026" : gearState;
        else if (box == ThorGear.ITEM && !gear.sure && gearState.contains("items")) s = gear.full(box).length < 2 ? "A tap uses what the top screen shows" : finding ? "Looking\u2026 " + (found > 0 ? found + " of 5" : "hold still") : "Tap the empty box once to find your items";
        else { int[] f = gear.at[box] < 0 ? new int[0] : gear.full(box); int id = f.length == 0 ? 0 : box == slideBox ? gear.of(box)[f[turn(at(f, box) + Math.round(slide), f.length)]] : gear.id(box); if (id > 0) { s = label(box, id); if (box == ThorGear.ITEM && gear.refused(id)) s += "  \u00B7  not here"; } }
        write(s, w / 2, end - 10, 34, c[5], 1, false, w - 2 * M - 40);
    }
    private int at(int[] full, int box) { for (int i = 0; i < full.length; i++) if (full[i] == gear.at[box]) return i; return 0; }
    private String label(int box, int id) {
        if (box == ThorGear.LEFT || box == ThorGear.RIGHT) { ThorStore.Weapon x = store.weapon(id); return x == null ? "Weapon" : id % 100 > 0 ? x.name + " +" + id % 100 : x.name; }
        return named(id);
    }
    private void row(int box, float cx, float mid) {
        float x = box == ThorGear.LEFT ? cx - bw - 14 : box == ThorGear.RIGHT ? cx + bw + 14 : cx, low = box == ThorGear.SPELL ? mid - 6 : box == ThorGear.ITEM ? mid + 6 + bh : mid + bh / 2;
        if (box == ThorGear.ITEM && gear != null && gear.at[box] < 0 && gear.full(box).length > 0) {   // which one is chosen is not known: all of them small, the middle open
            int[] f = gear.full(box); if (f.length == 1) slot(x, low, 1, box, gear.items[f[0]], false, held(BOX, box | 15 << 4)); else slot(x, low, 1, box, 0, false, held(BOX, box | 15 << 4));
            for (int i = 0; f.length > 1 && i < f.length && i < 6; i++) { float[] p = spot(i % 2 == 0 ? i / 2 + 1 : -(i / 2 + 1)); slot(x + p[0], low, p[1], box, gear.items[f[i]], true, false); }
            zone(x - bw / 2, low - bh, x + bw / 2, low, BOX, box | 15 << 4); return;
        }
        int[] full = gear == null || gear.at[box] < 0 ? new int[0] : gear.full(box); int n = full.length, all = gear == null || n == 0 ? 0 : gear.of(box).length;
        boolean pulled = box == slideBox; float d = pulled ? slide : 0;
        if (n == 0) { slot(x, low, 1, box, 0, false, held(BOX, box)); zone(x - bw / 2, low - bh, x + bw / 2, low, BOX, box | 15 << 4); return; }
        int side = box == ThorGear.ITEM || box == ThorGear.SPELL || pulled ? Math.min(3, n - 1) : 0, here = at(full, box), near = Math.round(d);
        for (int far = side + 1; far >= 0; far--) for (int s = -1; s <= 1; s += 2) {   // the furthest first
            if (far == 0 && s == 1) continue;
            int k = near + s * far; float o = k - d; if (Math.abs(o) > side + 0.5f && far > 0) continue;
            int place = full[turn(here + k, n)]; float[] p = spot(o); float l = x + p[0] - bw * p[1] / 2, r = x + p[0] + bw * p[1] / 2;
            if (r < 0 || l > w) continue;
            float foot = box == ThorGear.SPELL ? low - bh + bh * p[1] : low;   // spells hang from the top, over the weapons
            boolean chosen = far == 0; slot(x + p[0], foot, p[1], box, gear.of(box)[place], !chosen, chosen && !pulled && (held(BOX, box | 15 << 4) || press != null && press.has(100 + box)));
            if (!pulled) zone(l, foot - bh * p[1], r, foot, BOX, box | (chosen ? 15 : place) << 4);
        }
    }
    /** One box: dark glass, a thin frame brighter above and below with a small point in the middle, and what it holds */
    private void slot(float x, float low, float size, int box, int id, boolean small, boolean lit) {
        float l = x - bw * size / 2, r = x + bw * size / 2, t = low - bh * size, b = low; boolean full = ThorGear.Now.holds(box, id);
        int left = box == ThorGear.ITEM && full ? stock.left(id, counts) : ThorStock.FINE; boolean out = left == ThorStock.OUT;
        boolean no = full && box == ThorGear.ITEM && gear != null && gear.refused(id);   // the game would refuse it here
        if (no) lit = false;   // a tap does nothing, and shows that
        String n = full ? label(box, id) : ""; boolean low3 = box == ThorGear.ITEM && !out && n.contains("Crimson") && status != null && status.hp > 0 && status.hp * 10 < status.maxHp * 3;
        int line = plain ? 0xFFFFFFFF : lit || low3 ? 0xFFFFE9A8 : out ? 0xFFFF6A5C : small ? mix(c[4], 0xFF000000, 0.55f) : mix(c[5], c[0], 0.62f);
        rect(l, t, r, b, 0, out ? lit ? 0xFFC22A20 : 0xFF8E1812 : lit ? c[2] : plain ? 0xFF000000 : mix(c[1], 0xFF000000, 0.75f));
        if (left == ThorStock.LAST) vignette(l, t, r, b);
        float q = small ? 2 : 3, e = low3 ? 6 : q;
        rect(l, t, r, t + e, 0, line); rect(l, b - e, r, b, 0, line); int faint = low3 || lit ? line : mix(line, c[0], 0.6f); rect(l, t, l + (low3 ? 5 : 2), b, 0, faint); rect(r - (low3 ? 5 : 2), t, r, b, 0, faint);
        if (!plain && !small) { rect(x - 9, t - 2, x + 9, t + 5, 0, line); rect(x - 9, b - 5, x + 9, b + 2, 0, line); }
        if (!full) return;
        ThorStore.Weapon arm = box == ThorGear.LEFT || box == ThorGear.RIGHT ? store.weapon(id) : null;
        Bitmap pic = box == ThorGear.LEFT || box == ThorGear.RIGHT ? art(arm == null ? null : arm.icon) : art(store.icons.get(id), no); float room = Math.min(r - l, b - t) - 2 * q - 4 * size, cy = (t + b) / 2;
        if (pic != null) { float k = room / Math.max(pic.getWidth(), pic.getHeight()), pw = pic.getWidth() * k / 2, ph = pic.getHeight() * k / 2; box(x - pw, cy - ph, x + pw, cy + ph, pic); }
        else icon(box == ThorGear.SPELL ? ThorIcons.SPARK : box == ThorGear.LEFT ? ThorIcons.SHIELD : box == ThorGear.RIGHT ? ThorIcons.SWORD : n.startsWith("Flask") ? ThorIcons.FLASK : ThorIcons.GEM, x, cy, room * 0.6f,
                no ? mix(c[6], c[0], 0.5f) : n.contains("Crimson") ? CRIMSON : n.contains("Cerulean") || box == ThorGear.SPELL ? CERULEAN : c[4], BARE, 0);
        if (no) { pen.setStyle(Paint.Style.STROKE); pen.setStrokeCap(Paint.Cap.ROUND); float d = Math.min(r - l, b - t) * 0.33f; pen.setColor(0xB0000000); pen.setStrokeWidth(11 * Math.max(0.6f, size)); strike(x, cy, d); pen.setColor(plain ? 0xFFFFFFFF : 0xFFB8736A); pen.setStrokeWidth(5 * Math.max(0.6f, size)); strike(x, cy, d); }
        int many = box == ThorGear.ITEM ? out && ThorStock.flask(id) ? 0 : many(id, n) : -1;
        if (many >= 0) write(String.valueOf(many), r - 8 * size - 4, b - 12 * size - 4, Math.max(24, 46 * size), c[5], 2, true, 0);
    }
    private void strike(float x, float y, float d) { Path p = new Path(); p.moveTo(x - d, y + d); p.lineTo(x + d, y - d); g.drawPath(p, pen); }
    private void box(float l, float t, float r, float b, Bitmap p) { box.set(l, t, r, b); g.drawBitmap(p, null, box, image); }

    boolean resting(int box) { return down != null && down.id == BOX && (down.arg & 15) == box && down.arg >> 4 == 15 && slideBox < 0; }
    /** A finger on the quick slots: a tap uses an item or a spell and changes a weapon, a pull to the side picks, resting charges a spell */
    private void slots(int action, float x) {
        int box = down.arg & 15, place = down.arg >> 4;
        if (action == 2) {
            if (slideBox < 0 && !holding && gear != null && gear.at[box] >= 0 && Math.abs(x - downX) > 26 && gear.full(box).length > 1) { slideBox = box; slidFrom = x; host.release(); }
            if (slideBox >= 0) slide = (slidFrom - x) / PULL;
            return;
        }
        boolean held = holding; host.release(); int was = slideBox; float far = slide; slideBox = -1; slide = 0; down = null;
        if (action != 1 || held) return;
        if (was < 0) { if (Math.abs(x - downX) < bw * 0.75f) if (box == ThorGear.ITEM && gear != null && !gear.sure && gear.full(box).length > 1) host.learn(); else host.use(box, place == 15 ? -1 : place); return; }
        if (gear == null) return;
        int[] f = gear.full(box); if (f.length > 0) { int to = f[turn(at(f, box) + Math.round(far), f.length)]; if (to != gear.at[box]) host.select(box, to); }
    }
    private float slidFrom;

    /** One of the player's buttons: its icon in a slot, its name, what it holds */
    private void action(float l, float t, float r, float b, String name, String sub, int which, int ink, int glow, int count, int left, boolean low, Bitmap pic, int id, int arg) {
        boolean p = held(id, arg) || id == ACT && press != null && press.has(arg & 255); float tall = b - t, side = Math.min(96, tall - 30), mid = (t + b) / 2, x = l + 18 + side / 2;
        boolean out = left == ThorStock.OUT; int soft = c[6];
        if (out) { card(l, t, r, b, p ? 0xFFFFFFFF : 0xFFFF6A5C, p ? 0xFFC22A20 : 0xFF961A14, false); ink = 0xFFFFFFFF; glow = 0xFFFF2A1C; soft = 0xFFFFD9D3; }   // nothing left: red all over
        else {
            card(l, t, r, b, p ? c[4] : low ? 0xFFFFE9A8 : left == ThorStock.LAST ? 0xFFE8483C : edge, p ? c[2] : c[1], true);
            if (left == ThorStock.LAST) vignette(l + 2, t + 2, r - 2, b - 2);
            if (low) for (int i = 0; i < 2; i++) { float d = 2 + i * 3; int w0 = i == 0 ? 0xFFFFE9A8 : 0xFFB08E45; rect(l + d, t + d, r - d, t + d + 3, 0, w0); rect(l + d, b - d - 3, r - d, b - d, 0, w0); rect(l + d, t + d, l + d + 3, b - d, 0, w0); rect(r - d - 3, t + d, r - d, b - d, 0, w0); }
        }
        icon(pic != null ? -1 : which, x, mid, side, ink, SLOT, mix(glow == 0 ? c[4] : glow, 0xFF000000, out ? 0.5f : 0.27f));
        if (pic != null) { float k = (side - 6) / Math.max(pic.getWidth(), pic.getHeight()), pw = pic.getWidth() * k / 2, ph = pic.getHeight() * k / 2; box.set(x - pw, mid - ph, x + pw, mid + ph); g.drawBitmap(pic, null, box, image); }
        if (count >= 0) write(String.valueOf(count), x + side / 2 - 6, mid + side / 2 - 6, 30, c[5], 2, true, 0);
        float at = l + side + 34, room = r - at - 14;
        if (sub.isEmpty()) write(name, at, mid + 11, 31, c[5], 0, true, room);
        else {
            face(27, false);
            int cut = text.measureText(sub) > room && tall > 128 ? sub.lastIndexOf(' ', Math.max(1, sub.length() * 2 / 3)) : -1;   // two lines where there is room
            write(name, at, mid - (cut > 0 ? 18 : 3), 31, c[5], 0, true, room);
            write(cut > 0 ? sub.substring(0, cut) : sub, at, mid + (cut > 0 ? 17 : 32), 27, soft, 0, false, room);
            if (cut > 0) write(sub.substring(cut + 1), at, mid + 49, 27, soft, 0, false, room);
        }
        zone(l, t, r, b, id, arg);
    }

    /** Red closing in from the sides: one is left. Drawn once per size */
    private void vignette(float l, float t, float r, float b) {
        int pw = Math.max(4, Math.round((r - l) * u)), ph = Math.max(4, Math.round((b - t) * u)); long key = 7L << 60 | (long) pw << 20 | ph;
        Bitmap m = marks.get(key);
        if (m == null) {
            m = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888); Canvas k = new Canvas(m); k.scale(pw / 100f, ph / 100f);
            fill.setColor(0xFFFFFFFF); fill.setShader(new RadialGradient(50, 50, 72, new int[] {0x00E0281C, 0x10E0281C, 0xE6E0281C}, new float[] {0, 0.42f, 1}, Shader.TileMode.CLAMP));
            box.set(0, 0, 100, 100); k.drawRect(box, fill); fill.setShader(null); marks.put(key, m);
        }
        box.set(l, t, r, b); g.drawBitmap(m, null, box, image);
    }

    private void edit(float end) {
        ThorStore.Button b = store.buttons.get(edited);
        float q = (w - 2 * M - 3 * 12) / 4;
        String[] s = {"Rename", "Move back", "Move on", "Delete"}; int[] id = {RENAME, LEFT, RIGHT, DELETE};
        for (int i = 0; i < 4; i++) button(M + i * (q + 12), TOP, M + i * (q + 12) + q, TOP + 80, s[i], null, id[i], 0, false);
        write("Name: " + (b.name.isEmpty() ? "what it does" : b.name), M + 8, TOP + 124, 30, c[5], 0, false, w - 2 * M - 16);
        int cols = 4, rows = (ACTS.length + cols - 1) / cols;
        float y = TOP + 146, tall = Math.min(120, (end - y - 14 - 12 * (rows - 1)) / rows);
        for (int i = 0; i < ACTS.length; i++) {
            float l = M + i % cols * (q + 12), t = y + i / cols * (tall + 12);
            button(l, t, l + q, t + tall, ACTS[i], null, PICK, i, b.act == i);
        }
    }

    // ---- map: north up; x grows to the east and z to the north ----

    private float sx(float x) { return w / 2 + (x - mapX) * zoom; }
    private static final int SKY = 100;   // the map's top
    private float sy(float z, float end) { return (SKY + end) / 2 - (z - mapZ) * zoom; }

    static String areaName(int a) {
        if (a == 60) return "The Lands Between";
        if (a == 61) return "Realm of Shadow";
        if (a == 62) return "Underground";
        switch (a / 10000) {
            case 10: return "Stormveil Castle"; case 11: return a / 100 % 100 == 10 ? "Roundtable Hold" : "Leyndell"; case 12: return "Underground"; case 13: return "Crumbling Farum Azula"; case 14: return "Raya Lucaria";
            case 15: return "Haligtree"; case 16: return "Volcano Manor"; case 18: return "Stranded Graveyard"; case 19: return "Fractured Marika"; case 30: return "Catacombs"; case 31: return "Cave";
            case 32: return "Tunnel"; case 34: return "Divine Tower"; case 35: return "Subterranean Shunning-Grounds"; case 39: return "Ruin-Strewn Precipice"; default: return "Indoors";
        }
    }

    private void map(float end) {
        end -= 10;
        if (place != null && follow && fitStep == 0) { mapArea = place.area; mapX = place.x; mapZ = place.z; }
        if (mapArea == 0) {
            header("Map", stats.brief());
            icon(ThorIcons.MAP, w / 2, end / 2 - 110, 110, edge, BARE, 0);
            write(place == null ? "The map starts once your position is found" : "", w / 2, end / 2 + 4, 34, c[6], 1, false, w - 80);
            write("Load your character and walk around for a moment", w / 2, end / 2 + 44, 30, c[6], 1, false, w - 80);
            return;
        }
        ThorStore.Area a = store.area(mapArea);
        if (fitStep == 0) {
            header(areaName(place != null && place.area == mapArea ? place.block : mapArea), stats.brief() + (status != null && status.runes >= 0 ? "   Runes " + commas(status.runes) : ""));
        }
        float side = 32;
        rect(side - 2, SKY - 2, w - side + 2, end + 2, 0, edge); rect(side, SKY, w - side, end, 0, c[0]);
        g.save(); g.clipRect(side, SKY, w - side, end);
        if (fitStep > 0) { fitting(end); g.restore(); return; }
        boolean real = art != null && art.ready() && mapArea <= 62, pic = !real && picture != null && a.scale != 0;
        if (real) tiles(a, end);
        else if (pic) {
            float l = sx(-a.dx / a.scale), t = sy(a.dz / a.scale, end), k = zoom / a.scale;
            box.set(l, t, l + picture.getWidth() * k, t + picture.getHeight() * k); g.drawBitmap(picture, null, box, image);
        } else {
            float half = w / 2 / zoom, tall = end / 2 / zoom, s = 32 * zoom;
            int x0 = (int) Math.floor((mapX - half) / 32) , x1 = (int) Math.floor((mapX + half) / 32), z0 = (int) Math.floor((mapZ - tall) / 32), z1 = (int) Math.floor((mapZ + tall) / 32);
            fill.setColor(c[2]);
            for (int z = z0; z <= z1; z++) {   // each row's neighbouring cells as one rectangle
                int from = Integer.MIN_VALUE;
                for (int x = x0; x <= x1 + 1; x++) {
                    boolean on = x <= x1 && a.cells.contains(ThorStore.cell(x, z));
                    if (on && from == Integer.MIN_VALUE) from = x;
                    if (!on && from != Integer.MIN_VALUE) { box.set(sx(from * 32), sy(z * 32, end) - s, sx(x * 32), sy(z * 32, end) + 0.5f); g.drawRect(box, fill); from = Integer.MIN_VALUE; }
                }
            }
            fill.setColor(c[3]);
            for (int x = (int) Math.ceil((mapX - half) / 256); x * 256 <= mapX + half; x++) { box.set(sx(x * 256), 0, sx(x * 256) + 2, end); g.drawRect(box, fill); }
            for (int z = (int) Math.ceil((mapZ - tall) / 256); z * 256 <= mapZ + tall; z++) { box.set(0, sy(z * 256, end), w, sy(z * 256, end) + 2); g.drawRect(box, fill); }
        }
        loot(end);
        boolean graces = covers(ThorItems.GRACE), bosses = covers(ThorItems.BOSS);
        for (ThorStore.Pin p : a.pins) {
            if (p != chosen && (p.kind == ThorStore.PIN_GRACE && graces || p.kind == ThorStore.PIN_BOSS && bosses)) continue;
            float x = sx(p.x), y = sy(p.z, end);
            if (x < -40 || x > w + 40 || y < -40 || y > end + 40) continue;
            int k = p.kind == ThorStore.PIN_GRACE ? GRACE : p.kind == ThorStore.PIN_BOSS ? HP : p.kind == ThorStore.PIN_DEATH ? DEATH : p.kind == ThorStore.PIN_FOLK ? FOLK : MINE;
            float r = p == chosen ? 21 : 15;
            if (p.kind == ThorStore.PIN_DEATH && piece(ThorHudArt.DROPPED, x, y, p == chosen ? 74 : 58)) continue;
            if (p.kind == ThorStore.PIN_GRACE && piece(ThorHudArt.GRACE, x, y, p == chosen ? 78 : 60)) continue;
            fill.setColor(0xFF000000); g.drawCircle(x, y, r + 4, fill); fill.setColor(k); g.drawCircle(x, y, r, fill);
            if (p.kind == ThorStore.PIN_DEATH) { fill.setColor(0xFF000000); g.drawCircle(x, y, r * 0.45f, fill); }
        }
        if (place != null && place.area == mapArea) for (ThorStore.Person q : store.around(place.area, place.x, place.z)) circle(q, end);
        ThorStore.Lead lead = store.lead; ThorStore.Path path = store.following();
        if (path != null) route(path, end);
        lead = follow_(lead);
        if (lead != null && lead.area == mapArea) guide(lead, end);
        if (place != null && place.area == mapArea) arrow(sx(place.x), sy(place.z, end));
        g.restore();
        zone(side, SKY, w - side, end, 0, 0);
        String state = art == null || real ? "" : art.state();
        if (!state.isEmpty()) { card(side + 16, SKY + 108, side + 596, SKY + 164, edge, c[1], false); write(state, side + 36, SKY + 146, 26, c[6], 0, false, 540); }
        float x = w - side - 66, t = SKY + 64;
        disc(x, t, ThorIcons.PLUS, ZOOM, 1, false); disc(x, t + 108, ThorIcons.MINUS, ZOOM, 0, false); disc(x, t + 216, ThorIcons.LOCK, FOLLOW, 0, follow); disc(x, t + 324, ThorIcons.PIN, PIN, 0, false);
        disc(x, t + 432, ThorIcons.LAYERS, MAPAREA, mapArea == 60 ? 62 : mapArea == 62 ? 61 : 60, false);
        if (!real) disc(x, t + 540, ThorIcons.PICTURE, PICTURE, 0, pic);
        float foot = store.following() != null ? 180 : chosen != null || chosenItem != null || person != null || store.lead != null || store.num("dropped", 0) > 0 ? 120 : 16;
        button(side + 16, SKY + 16, side + 236, SKY + 96, query.isEmpty() ? "Show" : "Search on", null, LOOT, 0, lootOpen || !query.isEmpty());   // at the top: no card reaches there
        if (lootOpen) filters();
        else if (!lootState.isEmpty()) write(lootState, side + 16, end - foot - 30, 26, c[6], 0, false, w - side - 420);
        int lost = store.num("dropped", 0);
        if (chosenItem != null) {
            boolean got = found(chosenItem), auto = flags != null && flags.contains(chosenItem.flag);
            int cat = chosenItem.cat;
            String done = cat == ThorItems.PERSON ? "Met" : cat == ThorItems.GRACE ? "Lit" : cat == ThorItems.BOSS ? "Beaten" : cat == ThorItems.PLACE ? "Seen" : "Found";
            card(side + 16, end - 104, w - side - 150, end - 16, edge, c[1], false);
            write(title(chosenItem), side + 40, end - 62, 30, c[5], 0, false, w - 2 * side - (auto ? 440 : 620));
            float right = auto ? w - side - 160 : w - side - 390;
            boolean led = store.lead != null && chosenItem.key().equals(store.get("leaditem", ""));
            button(right - 170, end - 94, right, end - 26, led ? "Stop" : "Lead me", null, led ? LEADOFF : LEAD, led ? 0 : 1 << 24, led);
            about(chosenItem, side, end);
            write((cat == ThorItems.PERSON ? ThorItems.sells(chosenItem.name) ? "Merchant" : "NPC  \u00B7  may have moved on in a quest" : ThorItems.CATS[cat])  + (chosenItem.how == ThorItems.DROPPED ? "  \u00B7  dropped by an enemy" : "") + (got ? "  \u00B7  " + done : ""), side + 40, end - 30, 24, c[6], 0, false, w - 2 * side - 440);
            if (!auto) button(w - side - 380, end - 94, w - side - 160, end - 26, got ? "Not " + done.toLowerCase(Locale.US) : done, null, LOOTMARK, 0, got);
        } else if (chosen != null) {
            card(side + 16, end - 104, w - side - 150, end - 16, edge, c[1], false);
            write(chosen.name, side + 40, end - 49, 32, c[5], 0, false, w - 2 * side - 620);
            button(w - side - 540, end - 94, w - side - 340, end - 26, "Lead me", null, LEAD, 0, false); button(w - side - 330, end - 94, w - side - 160, end - 26, "Remove", null, UNPIN, 0, false);
        } else if (person != null && store.around(mapArea, place == null ? 0 : place.x, place == null ? 0 : place.z).contains(person)) {
            card(side + 16, end - 112, w - side - 150, end - 16, edge, c[1], false);
            write(person.hint(), side + 40, end - 70, 31, person.in ? warmth(person.off(place)) : c[5], 0, false, w - 2 * side - 610); write(person.in ? nearness(person, place) : "You left the circle", side + 40, end - 33, 28, c[6], 0, false, w - 2 * side - 610);
            button(w - side - 330, end - 98, w - side - 160, end - 30, "Hide", null, MET, 0, false); if (person.in) button(w - side - 520, end - 98, w - side - 340, end - 30, "Found", null, MET, 1, false);
        } else if (lead != null) {
            card(side + 16, end - 112, w - side - 150, end - 16, edge, c[1], false);
            icon(ThorIcons.LOCK, side + 62, end - 64, 56, GRACE, SOLID, 0);
            float more = path != null ? 700 : 520;
            write(lead.name, side + 104, end - 70, 32, c[4], 0, true, w - 2 * side - more); write(leadWords(lead), side + 104, end - 33, 29, c[5], 0, false, w - 2 * side - more);
            zone(side + 16, end - 112, w - side - more + 170, end - 16, LEAD, 3 << 20);
            if (path != null) {
                button(w - side - 510, end - 98, w - side - 340, end - 30, lead.flag < 0 ? "Done" : "Skip", null, SKIP, 0, false);
                int k = store.next(path, flags); String s = path.name + "   " + (k + 1) + " / " + path.stops.size(); face(27, false); float wide = Math.min(620, text.measureText(s)) + 40;
                card(side + 16, end - 172, side + 16 + wide, end - 120, edge, c[1], false); write(s, side + 36, end - 137, 27, c[6], 0, false, 620);
            }
            button(w - side - 330, end - 98, w - side - 160, end - 30, "Stop", null, LEADOFF, 0, false);
        } else if (lost > 0) {
            String words = "Dropped runes: " + commas(lost); face(29, false); float wide = text.measureText(words) + 48;
            card(side + 16, end - 80, side + 16 + wide, end - 16, edge, c[1], false); write(words, side + 40, end - 38, 29, RED, 0, false, 0);
        }
    }

    // ---- the item map: the treasures lying in the world ----

    boolean found(ThorItems.Item i) { return flags != null && i.flag > 0 && flags.contains(i.flag) || store.ticks.contains(i.key()); }
    private boolean shows(int cat) { return (store.num("mapcats2", SHOWN) >> cat & 1) != 0; }
    /** Found things may be hidden; a lit grace and a seen place stay, to be travelled by */
    private boolean hidden(ThorItems.Item i) { return i.cat != ThorItems.GRACE && i.cat != ThorItems.PLACE && i.cat != ThorItems.PERSON && store.on("loothide", true) && found(i); }
    /** A boss not beaten keeps its name to itself when the player asked for that */
    private boolean secret(ThorItems.Item i) { return i.cat == ThorItems.BOSS && store.on("hidebosses", false) && !found(i); }
    private String title(ThorItems.Item i) { return secret(i) ? "A boss not yet beaten" : i.name; }
    private boolean matches(ThorItems.Item i) { return !secret(i) && ThorItems.answers(i, words(), flags); }
    private String wordsOf; private String[] words = new String[0];
    private String[] words() {
        if (!query.equals(wordsOf)) { wordsOf = query; String f = ThorItems.fold(query); words = f.isEmpty() ? new String[0] : f.split(" "); }
        return words;
    }
    /** On the map now: what a search matches, or else the categories ticked */
    private boolean listed(ThorItems.Item i) {
        if (!query.isEmpty()) return matches(i);
        return shows(i.cat) && !hidden(i);
    }

    /** Where an item lies on the map being shown, or null. A block with a frame of its own lies on the world's where the game's table says, else where the player walked in (ThorJoin) */
    private float[] onMap(ThorItems.Item i) {
        if (i.area == mapArea) return new float[] {i.x, i.z};
        if (i.wa == mapArea) return new float[] {i.wx, i.wz};
        if (i.wa != 0 || mapArea > 62 || i.area <= 62) return null;
        String[] s = store.get("at-" + i.area, "").split(",");
        if (s.length != 3) return null;
        try {
            int w = Integer.parseInt(s[0]);
            if ((w == 60 && i.area / 10000 == 12 ? 62 : w) != mapArea) return null;
            return new float[] {i.x + Float.parseFloat(s[1]), i.z + Float.parseFloat(s[2])};
        } catch (NumberFormatException e) { return null; }
    }

    /** The thing from the game's files that is led to, or null when the way goes to something else */
    private ThorItems.Item led() {
        String key = store.get("leaditem", "");
        if (key.isEmpty() || store.lead == null) return null;
        for (ThorItems.Item i : items) if (i.key().equals(key)) return i;
        return null;
    }
    /** Done with once collected or beaten. Inside the block it lies in, the way goes to its own spot there rather than to the block's entrance on the world's map */
    private ThorStore.Lead follow_(ThorStore.Lead lead) {
        ThorItems.Item i = led();
        if (i == null) return lead;
        if (i.cat != ThorItems.PLACE && i.cat != ThorItems.PERSON && found(i)) { store.lead(null); return null; }
        lead.y = lead.block == 0 ? i.y : Float.NaN;
        if (place == null || place.area != i.area || lead.area == i.area) return lead;
        ThorStore.Lead in = new ThorStore.Lead(); in.area = i.area; in.x = i.x; in.z = i.z; in.y = i.y; in.name = lead.name;
        return in;
    }
    private void leadTo(ThorItems.Item i) {
        ThorStore.Lead l = new ThorStore.Lead(); l.name = title(i);
        boolean outside = i.wa != 0 && i.wa != i.area;   // a dungeon's spot, with its place on the world's map
        l.area = outside ? i.wa : i.area; l.x = outside ? i.wx : i.x; l.z = outside ? i.wz : i.z; l.block = outside ? i.area : 0;
        l.y = outside ? Float.NaN : i.y;
        store.put("path", "");   // the player's own pick: the path rests
        store.lead(l); store.put("leaditem", i.key()); show(l);
    }
    /** The closest grace on the player's map that has not been lit */
    private void nearestGrace() {
        ThorItems.Item best = null; double near = Double.MAX_VALUE;
        if (place != null && flags != null) for (ThorItems.Item i : items) {
            if (i.cat != ThorItems.GRACE || found(i)) continue;
            float x, z;
            if (i.area == place.area) { x = i.x; z = i.z; } else if (i.wa == place.area) { x = i.wx; z = i.wz; } else continue;
            double d = Math.hypot(x - place.x, z - place.z);
            if (d < near) { near = d; best = i; }
        }
        if (best == null) { say(place == null ? "Load your character first" : flags == null ? "Graces are not being tracked yet" : "No unlit grace found on this map", android.os.SystemClock.uptimeMillis()); return; }
        leadTo(best); mapArea = place.area; chosenItem = null; lootOpen = false;
    }
    private static String wind(double dx, double dz) { return WINDS[(int) Math.round(Math.atan2(dx, dz) / Math.PI * 4 + 8) % 8]; }
    /** Where a thing is, in words: from the closest grace or named place, and from the player */
    private String where(ThorItems.Item i) {
        ThorItems.Item by = null; double near = 1500; float dx = 0, dz = 0; boolean inside = false;
        // inside a dungeon its own graces say more than what is outside its door
        for (int turn = i.area > 62 ? 0 : 1; turn < 2 && by == null; turn++) for (ThorItems.Item m : items) {
            if (m == i || m.cat != ThorItems.GRACE && m.cat != ThorItems.PLACE || m.name.equals(i.name)) continue;
            float x, z;
            if (turn == 0) { if (m.area != i.area) continue; x = i.x - m.x; z = i.z - m.z; }
            else {
                int a = i.wa != 0 ? i.wa : i.area, b = m.wa != 0 ? m.wa : m.area;
                if (a != b) continue;
                x = (i.wa != 0 ? i.wx : i.x) - (m.wa != 0 ? m.wx : m.x); z = (i.wa != 0 ? i.wz : i.z) - (m.wa != 0 ? m.wz : m.z);
            }
            double d = Math.hypot(x, z);
            if (d < near) { near = d; by = m; dx = x; dz = z; inside = turn == 0; }
        }
        StringBuilder s = new StringBuilder();
        if (by != null) s.append(inside ? "Inside, " : "").append(near < 30 ? (inside ? "at " : "At ") : commas((int) Math.round(near / 10) * 10) + " m " + wind(dx, dz) + " of ").append(by.name);
        if (place != null) {
            float x, z;
            if (place.area == i.area) { x = i.x - place.x; z = i.z - place.z; } else if (place.area == i.wa) { x = i.wx - place.x; z = i.wz - place.z; } else return s.toString();
            double d = Math.hypot(x, z);
            s.append(s.length() == 0 ? "" : "  \u00B7  ").append(d < 15 ? "right by you" : commas((int) Math.round(d / 10) * 10) + " m " + wind(x, z) + " of you").append(height(i));
        }
        return s.toString();
    }
    /** Which of the chosen merchant's things is shown */
    private int ware; private ThorItems.Item wareOf;
    /** What the chosen thing looks like and where it is, above its card; for a merchant, what they sell, one at a time */
    private void about(ThorItems.Item i, float side, float end) {
        String words = where(i);
        String[] sold = i.wares.isEmpty() ? new String[0] : i.wares.split(", ");
        read = 0;
        Bitmap one = i.cat <= ThorItems.OTHER ? mapPic(number(i.pics, 0)) : null;
        float left = side + 40, right = w - side - 174, indent = one != null ? 128 : 0, wide = right - left - indent;
        float told = words.isEmpty() ? 0 : wrap(words, left, 0, 29, c[5], wide, false);
        float top1 = one != null ? Math.max(112, told) : told, shelf = sold.length > 0 ? 222 : 0;
        if (top1 + shelf == 0) return;
        float top = end - 116 - (top1 + shelf) - 28;
        card(side + 16, top, w - side - 150, end - 112, edge, c[1], false);
        zone(side + 16, top, w - side - 150, end - 112, HOLD, 0);   // a touch here does not reach the map
        if (one != null) { box.set(left, top + 14, left + 112, top + 126); g.drawBitmap(one, null, box, image); }
        if (!words.isEmpty()) wrap(words, left + indent, top + 42, 29, c[5], wide, true);
        if (shelf > 0) shelf(i, sold, side + 28, w - side - 162, top + top1 + 14);
    }
    /** The carousel: the thing chosen large in the middle, its neighbours small beside it, arrows at the ends, its name below */
    private void shelf(ThorItems.Item i, String[] sold, float l, float r, float t) {
        // what the game would show now: for sale first, then sold out; what is not on sale yet is only counted
        String[] rows = i.stock.split(",");
        int[] left = new int[sold.length], at = new int[sold.length];
        int n = 0, locked = 0;
        for (int k = 0; k < sold.length; k++) { left[k] = ThorItems.left(k < rows.length ? rows[k] : "", flags); if (left[k] > ThorItems.SOLD) at[n++] = k; else if (left[k] == ThorItems.LOCKED) locked++; }
        int open = n;
        for (int k = 0; k < sold.length; k++) if (left[k] == ThorItems.SOLD) at[n++] = k;
        if (n == 0) { write("Nothing on sale yet", (l + r) / 2, t + 90, 32, c[6], 1, false, r - l - 20); return; }
        if (wareOf != i) {   // a search opens it at what was looked for
            wareOf = i; ware = 0;
            if (!query.isEmpty()) for (int k = 0; k < n; k++) if (ThorItems.hasAll(ThorItems.fold(sold[at[k]]), words())) { ware = k; break; }
        }
        ware = Math.floorMod(ware, n);
        float mid = (l + r) / 2, high = t + 64;
        button(l + 6, t + 18, l + 86, t + 110, "<", null, WARE, Math.floorMod(ware - 1, n), false);
        button(r - 86, t + 18, r - 6, t + 110, ">", null, WARE, Math.floorMod(ware + 1, n), false);
        int beside = Math.min(2, (n - 1) / 2);
        for (int d = -beside; d <= beside; d++) {
            int k = Math.floorMod(ware + d, n);
            float x = mid + d * 132 + Integer.signum(d) * 14, half = d == 0 ? 62 : 38;
            if (d == 0) card(x - half - 4, high - half - 4, x + half + 4, high + half + 4, c[4], c[0], false);
            Bitmap b = mapPic(number(i.pics, at[k]));
            if (b != null) { box.set(x - half, high - half, x + half, high + half); g.drawBitmap(b, null, box, image); }
            else write("?", x, high + 14, 40, c[6], 1, true, 0);
            if (k >= open) { fill.setColor(0xB0000000); g.drawRect(x - half, high - half, x + half, high + half, fill); }   // sold out
            if (d != 0) zone(x - 56, t, x + 56, t + 128, WARE, k);
        }
        int k = at[ware];
        write(sold[k], mid, t + 160, 32, ware < open ? c[5] : c[6], 1, true, r - l - 190);
        write((ware + 1) + " / " + n, r - 20, t + 160, 24, c[6], 2, false, 0);
        int price = ThorItems.cost(k < rows.length ? rows[k] : "", flags);
        String state = left[k] == ThorItems.SOLD ? "Sold out" : price >= 0 ? commas(price) + " runes" : price == ThorFormats.TRADE ? "Traded, not for runes" : "";
        if (left[k] > ThorItems.SOLD && left[k] != ThorItems.ENDLESS) state += (state.isEmpty() ? "" : "  \u00B7  ") + left[k] + " left";
        // red as in the game's shop: sold out, or more than the runes in hand
        boolean dear = left[k] == ThorItems.SOLD || status != null && status.runes >= 0 && price > status.runes;
        if (!state.isEmpty()) write(state, mid, t + 194, 27, dear ? RED : c[5], 1, false, r - l - 40);
        if (locked > 0) write("+" + locked + " not on sale yet", r - 20, t + 194, 20, c[6], 2, false, 200);
    }
    /** Whether the thing is well above or below, where both heights are of the same map block */
    private String height(ThorItems.Item i) {
        if (i == null || place == null || place.block != i.area) return "";
        float up = i.y - place.y;
        return !(Math.abs(up) >= 8) ? "" : (up > 0 ? ", above you" : ", below you");   // NaN: not known
    }

    /** Whether the list has this kind of thing and shows it, so the pin made at its discovery is not drawn over it */
    private boolean covers(int cat) { if (!shows(cat)) return false; for (ThorItems.Item i : items) if (i.cat == cat) return true; return false; }

    /** How far in the map must be for items to show as their pictures */
    private static final float CLOSE = 0.9f;
    private static int number(String list, int at) {
        String[] s = list.split(",");
        try { return at < s.length ? Integer.parseInt(s[at]) : 0; } catch (NumberFormatException e) { return 0; }
    }
    private final java.util.LinkedHashMap<Integer, Bitmap> mapPics = new java.util.LinkedHashMap<Integer, Bitmap>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<Integer, Bitmap> e) { return size() > 160; }
    };
    private int read;
    /** The game's picture by its number, small; a few are read a frame, the rest on the next */
    private Bitmap mapPic(int n) {
        if (n <= 0 || hud == null || !hud.ready) return null;
        if (mapPics.containsKey(n)) return mapPics.get(n);
        if (read >= 4) { host.redraw(); return null; }
        read++;
        ThorHudArt.Pic p = hud.item(n);
        Bitmap b = null;
        if (p != null) {
            Bitmap full = Bitmap.createBitmap(p.p, p.w, p.h, Bitmap.Config.ARGB_8888);
            float k = Math.min(1, 112f / Math.max(p.w, p.h));
            b = k < 1 ? Bitmap.createScaledBitmap(full, Math.max(1, Math.round(p.w * k)), Math.max(1, Math.round(p.h * k)), true) : full;
        }
        mapPics.put(n, b);
        return b;
    }
    private void loot(float end) {
        read = 0;
        for (ThorItems.Item i : items) {
            if (i != chosenItem && !listed(i)) continue;
            float[] p = onMap(i);
            if (p == null) continue;
            float x = sx(p[0]), y = sy(p[1], end);
            if (x < -40 || x > w + 40 || y < -40 || y > end + 40) continue;
            boolean got = found(i), big = i == chosenItem;
            if (i.cat == ThorItems.GRACE && got && piece(ThorHudArt.GRACE, x, y, big ? 70 : 46)) continue;
            int kind = kind(i);
            // zoomed far out the pins would cover the map: items and places become dots then
            boolean small = !big && zoom * u < 0.22f && query.isEmpty() && i.cat != ThorItems.GRACE && i.cat != ThorItems.BOSS;
            if (small) { fill.setColor(0xFF000000); g.drawCircle(x, y, 8, fill); fill.setColor(got ? 0xFF6A665E : LOOT_COLORS[i.cat]); g.drawCircle(x, y, 5, fill); continue; }
            float r = i.cat == ThorItems.BOSS ? 17 : i.cat == ThorItems.PLACE ? 12 : 15;
            if (zoom >= CLOSE && i.cat <= ThorItems.OTHER && !i.pics.isEmpty()) {   // near enough for the thing's own picture
                Bitmap b = mapPic(number(i.pics, 0));
                if (b != null) {
                    float rim = big ? 44 : 31;
                    fill.setColor(0xFF000000); g.drawCircle(x, y, rim + 3, fill); fill.setColor(got ? 0xFF6A665E : LOOT_COLORS[i.cat]); g.drawCircle(x, y, rim, fill);
                    fill.setColor(0xFF1B1914); g.drawCircle(x, y, rim - 4, fill);
                    box.set(x - rim + 2, y - rim + 2, x + rim - 2, y + rim - 2); g.drawBitmap(b, null, box, image);
                    continue;
                }
            }
            ThorMarks.draw(g, fill, kind, x, y, big ? r * 1.5f : r, LOOT_COLORS[i.cat], got);
        }
    }
    private static int kind(ThorItems.Item i) { return i.cat == ThorItems.PERSON && ThorItems.sells(i.name) ? ThorMarks.MERCHANT : i.cat; }

    /** Each category with how much of it is done; a tap shows or hides it. Below them the search */
    private void filters() {
        int n = ThorItems.CATS.length;
        int[] got = new int[n], all = new int[n];
        for (ThorItems.Item i : items) { all[i.cat]++; if (found(i)) got[i.cat]++; }
        float l = 280, wide = Math.min(840, w - 440), one = (wide - 48) / 2, y = SKY + 16;   // beside the Show button, which closes it
        int rows = (n + 1) / 2;
        card(l, y, l + wide, y + 24 + (rows + (query.isEmpty() ? 3 : 4)) * 78, edge, c[1], false);
        y += 16;
        for (int k = 0; k < n; k++) {
            float bl = l + 16 + k % 2 * (one + 16), bt = y + k / 2 * 78;
            button(bl, bt, bl + one, bt + 70, "    " + ThorItems.CATS[k] + "  " + got[k] + "/" + all[k], null, LOOTCAT, k, shows(k));
            ThorMarks.draw(g, fill, k, bl + 32, bt + 35, 19, LOOT_COLORS[k], k == ThorItems.GRACE);
        }
        y += rows * 78;
        button(l + 16, y, l + 16 + one, y + 70, "Search by name", null, LOOTFIND, 0, false);
        button(l + 32 + one, y, l + wide - 16, y + 70, "Hide found", null, LOOTHIDE, 0, store.on("loothide", true));
        y += 78;
        button(l + 16, y, l + wide - 16, y + 70, "Hide names of bosses not beaten", null, LOOTSPOIL, 0, store.on("hidebosses", false));
        y += 78;
        button(l + 16, y, l + wide - 16, y + 70, "Lead me to the nearest unlit grace", null, LOOTGRACE, 0, false);
        if (!query.isEmpty()) {
            int hits = 0; for (ThorItems.Item i : items) if (matches(i)) hits++;
            button(l + 16, y + 78, l + wide - 16, y + 148, "Clear \"" + query + "\"  (" + hits + " matches)", null, LOOTCLEAR, 0, true);
        }
    }

    /** The map goes to the match nearest to where it is, on whichever map that is */
    private void seek() {
        ThorItems.Item best = null; float[] at = null; double least = Double.MAX_VALUE; int area = mapArea;
        for (ThorItems.Item i : items) {
            if (!matches(i)) continue;
            float[] p = onMap(i); int a = mapArea; double d;
            if (p != null) d = Math.hypot(p[0] - mapX, p[1] - mapZ);
            else { a = i.wa != 0 ? i.wa : i.area; p = i.wa != 0 ? new float[] {i.wx, i.wz} : new float[] {i.x, i.z}; d = 1e9; }
            if (d < least) { least = d; best = i; at = p; area = a; }
        }
        if (best == null) { say("Nothing is named like that", android.os.SystemClock.uptimeMillis()); return; }
        follow = false; mapArea = area; mapX = at[0]; mapZ = at[1]; chosen = null; chosenItem = best; lootOpen = false;
    }

    /** The game's map: its coarse level under the fine one. With "hide" on, bare paper where the player has not walked since the second screen came */
    private void tiles(ThorStore.Area a, float end) {
        g.drawColor(0xFF17140F);
        boolean hide = store.on("hidemap", false);
        int layer = mapArea == 61 ? ThorMapArt.SHADOW : mapArea == 62 ? ThorMapArt.UNDER : ThorMapArt.WORLD;
        level(a, layer, 1, end, hide, false);
        if (hide || zoom * u > 0.3f) level(a, layer, 0, end, hide, true);
    }
    private void level(ThorStore.Area a, int layer, int level, float end, boolean hide, boolean walked) {
        int span = ThorMapArt.SPAN[level], n = ThorMapArt.SIDE[level];
        double left = mapX - w / 2 / zoom - ORIGIN_X, right = mapX + w / 2 / zoom - ORIGIN_X, top = ORIGIN_Z - (mapZ + end / 2 / zoom), low = ORIGIN_Z - (mapZ - end / 2 / zoom);
        for (int row = Math.max(0, (int) Math.floor(top / span)); row < n && row * span < low; row++) for (int x = Math.max(0, (int) Math.floor(left / span)); x < n && x * span < right; x++) {
            if (hide && walked && !been(a, x * span + ORIGIN_X, ORIGIN_Z - (row + 1) * span, span)) continue;
            Bitmap b = art.tile(ThorMapArt.key(layer, level, x, n - 1 - row), !hide || walked);
            if (b == null) continue;
            float l = sx(x * span + ORIGIN_X), t = sy(ORIGIN_Z - row * span, end), k = span * zoom;
            box.set(l, t, l + k + 0.6f, t + k + 0.6f); g.drawBitmap(b, null, box, image);
        }
    }
    /** The map's corner in metres: its pixel is a metre, its middle tile's origin the world's (28, 64), half a tile in */
    static final int ORIGIN_X = 28 * 256 - 128, ORIGIN_Z = 64 * 256 + 128;
    private static boolean been(ThorStore.Area a, int x, int z, int span) {
        for (int i = x / 32; i < (x + span) / 32; i++) for (int k = z / 32; k < (z + span) / 32; k++) if (a.cells.contains(ThorStore.cell(i, k))) return true;
        return false;
    }

    private void arrow(float x, float y) {
        if (!moved) { fill.setColor(0xFF000000); g.drawCircle(x, y, 21, fill); fill.setColor(0xFFF6F0E2); g.drawCircle(x, y, 15, fill); return; }
        g.save(); g.translate(x, y); g.rotate((float) Math.toDegrees(heading));
        icon(ThorIcons.ARROW, 0, 0, 78, 0xFF000000, SOLID, 0); icon(ThorIcons.ARROW, 0, -1, 56, 0xFFF6F0E2, SOLID, 0);
        g.restore();
    }

    /** Placing the user's picture: they drag it until the mark is on where they stand, twice, a good walk apart */
    private void fitting(float end) {
        float mid = (SKY + end) / 2;
        float pw = picture.getWidth() * fitScale, ph = picture.getHeight() * fitScale;
        box.set(w / 2 - fitX * fitScale, mid - fitY * fitScale, w / 2 - fitX * fitScale + pw, mid - fitY * fitScale + ph);
        g.drawBitmap(picture, null, box, image);
        fill.setColor(0xFF000000); box.set(w / 2 - 60, mid - 4, w / 2 + 60, mid + 4); g.drawRect(box, fill); box.set(w / 2 - 4, mid - 60, w / 2 + 4, mid + 60); g.drawRect(box, fill);
        fill.setColor(c[4]); box.set(w / 2 - 58, mid - 2, w / 2 + 58, mid + 2); g.drawRect(box, fill); box.set(w / 2 - 2, mid - 58, w / 2 + 2, mid + 58); g.drawRect(box, fill);
        zone(0, SKY, w, end, 0, 0);
        card(48, SKY + 16, w - 200, SKY + 134, edge, c[1], false);
        wrap(fitStep == 1 ? "Drag the picture until the cross is exactly where you are standing, then tap Here." : "Now travel at least 500 m away, line it up again and tap Here.", 70, SKY + 62, 30, c[5], w - 300, true);
        disc(w - 98, SKY + 64, ThorIcons.PLUS, ZOOM, 1, false); disc(w - 98, SKY + 172, ThorIcons.MINUS, ZOOM, 0, false);
        button(w / 2 - 330, end - 120, w / 2 - 10, end - 24, "Cancel", null, FITOFF, 0, false); button(w / 2 + 10, end - 120, w / 2 + 330, end - 24, "Here", null, FITOFF, 1, true);
    }

    void startFit() {
        if (picture == null) return;
        fitStep = 1; fitA = null; fitScale = Math.max(0.05f, Math.min(4, 1600f / Math.max(picture.getWidth(), picture.getHeight()))); fitX = picture.getWidth() / 2f; fitY = picture.getHeight() / 2f; tab = MAP;
    }

    /** The scale and offsets from two places: picture = metres * scale + offset, z upwards. False when they are too close or do not agree */
    static boolean fit(float[] a, float[] b, ThorStore.Area to) {
        double wx = b[0] - a[0], wz = b[1] - a[1], ix = b[2] - a[2], iy = -(b[3] - a[3]), d = wx * wx + wz * wz, i = ix * ix + iy * iy;
        if (d < 300 * 300 || i < 9) return false;
        double cos = (wx * ix + wz * iy) / Math.sqrt(d * i);
        if (cos < 0.94) return false;   // north is not up on it, or one mark was off by a lot
        double s = Math.sqrt(i / d);
        to.scale = (float) s;
        to.dx = (float) ((a[2] + b[2]) / 2 - (a[0] + b[0]) / 2.0 * s); to.dz = (float) ((a[3] + b[3]) / 2 + (a[1] + b[1]) / 2.0 * s);
        to.dirty = true;
        return true;
    }

    // ---- lists ----

    private boolean seen(float t, float b, float top, float end) { return !measuring && b > top && t < end; }
    /** A list's card: a name, how far it is, and room below for what it opens to */
    private void row(float t, float tall, float all, String s, int n, int of, int id, int arg, boolean open, float top, float end) {
        if (!seen(t, t + all, top, end)) return;
        boolean done = n == of;
        card(M, t, w - M, t + all - 12, open || held(id, arg) ? mix(c[4], c[0], 0.65f) : edge, held(id, arg) ? c[2] : c[1], false);
        float mid = t + (tall - 12) / 2, r = w - M - 24, l = r - 110 - Math.min(400, (w - 2 * M) * 0.34f);
        write(s, M + 24, mid + 11, 32, done ? c[6] : open ? c[4] : c[5], 0, true, l - M - 48);
        rect(l, mid - 6, r - 110, mid + 6, 0, c[3]); rect(l + 1.5f, mid - 4.5f, r - 111.5f, mid + 4.5f, 0, mix(c[0], 0xFF000000, 0.6f));
        if (n > 0) rect(l + 1.5f, mid - 4.5f, l + 1.5f + (r - l - 113) * n / of, mid + 4.5f, 0, c[4]);
        write(n + " / " + of, r, mid + 10, 28, done ? c[4] : c[6], 2, false, 104);
        zone(M, Math.max(top, t), w - M, Math.min(end, t + tall - 12), id, arg);
    }
    private float aside;   // kept free at the right of a tick's line
    /** The button that leads there, at the right of a line that began at y */
    private void way(float y, float after, int arg, float top, float end) {
        float x = w - M - 52, m = Math.max(y + 31, Math.min(after - 31, (y + after) / 2)); if (!seen(y, after, top, end)) return;
        boolean p = held(LEAD, arg); icon(ThorIcons.LOCK, x, m, 58, p ? c[5] : c[4], p ? DISC_ON : DISC, 0);
        zone(x - 56, Math.max(top, y), w - M, Math.min(end, after), LEAD, arg);
    }
    private float tick(float y, String s, String sub, boolean on, int id, int arg, float top, float end) {
        float t = y, room = w - 2 * M - 110 - aside, below = wrap(s, M + 78, y + 40, 30, c[5], room, false);
        if (sub != null && !sub.isEmpty()) below += 33 * big;
        float tall = Math.max(62, below - t + 1);
        if (seen(t, t + tall, top, end)) {
            if (held(id, arg)) rect(M + 8, t + 2, w - M - 8, t + tall - 2, 0, c[2]);
            icon(ThorIcons.TICK, M + 44, t + 30, 36, on ? c[4] : edge, on ? SOLID : BARE, 0);
            float q = wrap(s, M + 78, y + 40, 30, on && (id == STEP || id == BOSS) ? c[6] : c[5], room, true);
            if (sub != null && !sub.isEmpty()) write(sub, M + 78, q - 3, 27, c[6], 0, false, room);
            zone(M, Math.max(top, t), w - M, Math.min(end, t + tall), id, arg);
        }
        return t + tall;
    }

    boolean done(ThorStore.Quest q, int i) { int f = q.flags.get(i); return store.ticks.contains(ThorStore.key(q, i)) || (f < 0 ? store.has("g" + -f) : f != 0 && flags != null && flags.contains(f)); }
    boolean beaten(int flag) { return flags != null && flags.contains(flag) || store.ticks.contains("boss\t" + flag); }

    private float steps(int i, float y, float top, float end) {
        ThorStore.Quest q = store.quests.get(i);
        y = wrap("Starts: " + q.start, M + 26, y + 24, 28, c[6], w - 2 * M - 52, !measuring);
        if (!q.warning.isEmpty()) y = wrap("Careful: " + q.warning, M + 26, y + 2, 28, RED, w - 2 * M - 52, !measuring);
        y -= 22;
        for (int k = 0; k < q.steps.size(); k++) y = tick(y, q.steps.get(k), null, done(q, k), STEP, i << 8 | k, top, end);
        return y + 24;
    }
    private float foes(int i, float y, float top, float end) {
        ThorStore.Region r = store.regions.get(i); boolean hide = store.on("hidebosses", false);
        for (int k = 0; k < r.bosses.size(); k++) {
            ThorStore.Boss b = r.bosses.get(k); boolean on = beaten(b.flag);
            float was = y; boolean go = !on && b.area != 0; aside = go ? 96 : 0;
            y = tick(y, !on && hide ? "Not beaten yet" : b.name, !on && hide ? "" : b.place, on, BOSS, i << 8 | k, top, end); aside = 0;
            if (go) way(was, y, 1 << 20 | i << 8 | k, top, end);
        }
        return y + 24;
    }
    /** One line's height for things and places: their names fit on one */
    private float line(boolean two) { return Math.max(62, (two ? 74 : 41) * big + (two ? 6 : 1)); }
    private float things(int i, float y, float top, float end) {
        boolean left = store.on("itemsleft", false); float tall = line(false); int k = -1;
        for (ThorStore.Thing x : store.collect.get(i).things) {
            k++; boolean on = store.has(x); if (left && on) continue;
            if (seen(y, y + tall, top, end)) tick(y, x.name, null, on, THING, i << 12 | k, top, end);
            y += tall;
        }
        return y + 24;
    }
    private float spots(int i, float y, float top, float end) {
        List<ThorStore.Spot> l = store.places.get(i).list;
        for (int k = 0; k < l.size(); k++) {
            ThorStore.Spot x = l.get(k); boolean on = store.ticks.contains(x.key()); float tall = line(!x.sub.isEmpty());
            if (seen(y, y + tall, top, end)) { aside = 96; tick(y, x.name, x.sub, on, SPOT, i << 8 | k, top, end); aside = 0; way(y, y + tall, 2 << 20 | i << 8 | k, top, end); }
            y += tall;
        }
        return y + 24;
    }
    private float stops(int i, float y, float top, float end) {
        ThorStore.Path a = store.paths.get(i); boolean on = store.following() == a; boolean[] d = store.done(a, flags); int n = -1; for (int k = d.length - 1; k >= 0; k--) if (!d[k]) n = k;
        if (seen(y, y + 40, top, end)) write(a.note, M + 24, y + 28, 28, c[6], 0, false, w - 2 * M - 48);
        y += 50;
        if (seen(y, y + 78, top, end)) button(M + 24, y, w - M - 24, y + 72, n < 0 ? "All done" : on ? "Stop following" : n > 0 ? "Follow from here" : "Follow this path", null, GOPATH, i, on);
        y += 92; float tall = line(false);
        for (int k = 0; k < d.length; k++) {
            ThorStore.Stop s = a.stops.get(k); boolean boss = s.flag > 0;
            if (seen(y, y + tall, top, end)) {
                if (k == n) rect(M + 8, y + 2, M + 13, y + tall - 14, 0, GRACE);   // the next one
                tick(y, boss ? !d[k] && store.on("hidebosses", false) ? "Beat a boss" : "Beat " + s.name : s.flag < 0 ? "Speak to " + s.name : s.name, null, d[k], STOP, i << 8 | k, top, end);
            }
            y += tall;
        }
        return y + 24;
    }
    private float inside(int i, float y, float top, float end) { return view == 4 ? stops(i, y, top, end) : view == 1 ? foes(i, y, top, end) : view == 2 ? things(i, y, top, end) : view == 3 ? spots(i, y, top, end) : steps(i, y, top, end); }
    private static final String[] VIEWS = {"Quests", "Bosses", "Items", "Places", "Paths"};
    private static final int[] LISTS = {QUEST, REGION, GROUP, SPOTS, PATH}, ORDERED = {4, 0, 1, 2, 3};

    private void quests(float end) {
        String l = "", r = "";
        if (view < 2) {
            int all = 0, beat = 0, gr = 0;
            for (ThorStore.Region x : store.regions) for (ThorStore.Boss b : x.bosses) { all++; if (beaten(b.flag)) beat++; }
            if (flags != null) for (int f : store.graces) if (flags.contains(f)) gr++;
            l = "Bosses beaten " + beat + " / " + all; r = flags != null ? "Graces found " + gr + " / " + store.graces.length : "Automatic tracking is not on yet";
        } else if (view == 2) {
            int all = 0, n = 0; for (ThorStore.Group x : store.collect) for (ThorStore.Thing q : x.things) { all++; if (store.has(q)) n++; }
            l = "Found " + n + " / " + all + ", ticked from your bag";
        } else if (view == 4) { ThorStore.Path a = store.following(); l = a == null ? "Pick one and the map leads you from stop to stop" : "Following: " + a.name;
        } else l = "Tick these yourself. The round button leads you there";
        write(l, M + 8, TOP + 26, 28, c[6], 0, false, r.isEmpty() ? w - 2 * M - 260 : (w - 2 * M) / 2 - 20);
        if (!r.isEmpty()) write(r, w - M - 8, TOP + 26, 28, c[6], 2, false, (w - 2 * M) / 2 - 20);
        float top = TOP + 42, y = top - scroll[QUESTS]; end -= 8;
        g.save(); g.clipRect(0, top, w, end);
        int size = view == 4 ? store.paths.size() : view == 1 ? store.regions.size() : view == 2 ? store.collect.size() : view == 3 ? store.places.size() : store.quests.size(), now = view == 4 ? openPath : view == 1 ? openRegion : view == 2 ? openGroup : view == 3 ? openSpots : openQuest;
        for (int i = 0; i < size; i++) {
            boolean open = now == i;
            int n = 0, of; String name;
            if (view == 4) { ThorStore.Path x = store.paths.get(i); name = x.name; of = x.stops.size(); for (boolean q : store.done(x, flags)) if (q) n++; }
            else if (view == 1) { ThorStore.Region x = store.regions.get(i); name = x.name; of = x.bosses.size(); for (ThorStore.Boss b : x.bosses) if (beaten(b.flag)) n++; }
            else if (view == 2) { ThorStore.Group x = store.collect.get(i); name = x.name; of = x.things.size(); for (ThorStore.Thing q : x.things) if (store.has(q)) n++; }
            else if (view == 3) { ThorStore.Spots x = store.places.get(i); name = x.name; of = x.list.size(); for (ThorStore.Spot q : x.list) if (store.ticks.contains(q.key())) n++; }
            else { ThorStore.Quest q = store.quests.get(i); name = q.name; of = q.steps.size(); for (int k = 0; k < of; k++) if (done(q, k)) n++; }
            float next = y + 90;
            if (open) { measuring = true; next = inside(i, y + 80, top, end); measuring = false; }
            row(y, 90, next - y, name, n, of, LISTS[view], i, open, top, end);
            if (open) inside(i, y + 80, top, end);
            y = next;
        }
        g.restore();
        reach = Math.max(0, y + scroll[QUESTS] - end + 10);
        zone(0, 0, w, top, 0, 1);   // covers what scrolled under the header
        header(VIEWS[view], "");
        float wide = Math.min(170, (w - 2 * M) * 0.142f);
        for (int i = 0; i < 5; i++) { float x = w - M - (5 - i) * wide - (4 - i) * 10; int v = ORDERED[i]; button(x, 30, x + wide, 92, VIEWS[v], null, SIDE, v, view == v); }
        if (view == 2) { boolean on = store.on("itemsleft", false), p = held(LEFTONLY, 0); write("Missing only", w - M - 8, TOP + 26, 28, on || p ? c[4] : c[6], 2, on, 0); icon(ThorIcons.TICK, w - M - 214, TOP + 16, 34, on ? c[4] : edge, on ? SOLID : BARE, 0); zone(w - M - 250, TOP - 14, w, TOP + 42, LEFTONLY, 0); }
    }

    private float head(String s, float y) { float x = M + 8 + write(s, M + 8, y + 38, 31, c[4], 0, true, w - 2 * M - 16); if (x < w - M - 60) rect(x + 22, y + 27, w - M, y + 28.5f, 0, c[3]); return y + 56; }
    private float choices(String[] s, int id, int on, float y, int cols) {
        float gap = 12, wide = (w - 2 * M - gap * (cols - 1)) / cols;
        for (int i = 0; i < s.length; i++) { float l = M + i % cols * (wide + gap), t = y + i / cols * 90; button(l, t, l + wide, t + 78, s[i], null, id, i, on == i, id == THEME ? COLORS[i][4] : c[5]); }
        return y + (s.length + cols - 1) / cols * 90;
    }
    static final int[] CAPS = {0, 45, 40, 30, 20};

    private void settings(float end) {
        header("Settings", "");
        float y = TOP - scroll[SETTINGS]; end -= 8;
        g.save(); g.clipRect(0, TOP, w, end);
        if (speedPage) { speed(y, end); return; }
        y = head("Graphics", y - 6);
        y = choices(new String[] {"Performance", "Balanced", "Original", "Max"}, GFX, graphics == 3 ? 0 : graphics == 2 ? 1 : graphics == 1 ? 2 : graphics == 0 ? 3 : -1, y, 4);
        if (!graphicsInfo.isEmpty()) { write(graphicsInfo, M + 8, y + 24, 28, c[6], 0, false, w - 2 * M - 16); y += 38; }
        y = head("Frame rate cap", y);
        int at = -1; for (int i = 0; i < CAPS.length; i++) if (CAPS[i] == cap) at = i;
        y = choices(new String[] {"60", "45", "40", "30", "20"}, FPS, at, y, 5);
        if (frameGenThere) { y = head("Frame generation", y); y = choices(new String[] {"Off", "On"}, GEN, frameGen ? 1 : 0, y, 2); }
        y = head("Theme", y);
        y = choices(THEMES, THEME, store.num("theme", 0), y, 3);
        y = head("Second screen", y);
        String[] s = {"Notes page", "Larger text", "Hide names of bosses you have not beaten", "Smaller status, bigger buttons", "Hide map areas I have not walked through", "Bars, icons and item pictures from the game", "Slower pouch buttons, if one also swaps your item", "Quick slots on Home (off: the old buttons)", "Circles on the map for people worth finding", "Go dark after a minute without a touch"}; boolean[] or = {true, false, false, false, false, true, false, true, true, false};
        for (int i = 0; i < s.length; i++) y = tick(y, s[i], null, store.on(TOGGLES[i], or[i]), TOGGLE, i, TOP, end);
        y += 10;
        y = head("Button that uses items in the game", y);
        y = choices(new String[] {"Y (normal)", "X", "A", "B"}, USEKEY, store.num("usekey", 0), y, 4);
        button(M, y, w - M, y + 78, "Wrong pouch names? Tap to shuffle", null, ORDER, 0, false); y += 90;
        button(M, y, w - M, y + 78, "Clear dropped runes", null, CLEAR, 0, false); y += 90;
        if (store.num("dropped", 0) > 0 || !store.gained.isEmpty()) y = wrap("Dropped " + commas(store.num("dropped", 0)) + (store.num("one-kill", 0) == 1 ? ", as much as one enemy gave" : "") + (store.gained.isEmpty() ? ". No runes since" : ". Since then " + store.gained), M + 8, y + 24, 28, c[6], w - 2 * M - 16, true);
        if (picture != null) { button(M, y, w - M, y + 78, "Line up the map picture again", null, REFIT, 0, false); y += 90; }
        y = head("Game data", y);
        y = wrap(check, M + 8, y + 28, 28, c[6], w - 2 * M - 16, true);
        if (!gearState.isEmpty()) y = wrap(gearState + (limits.isEmpty() ? "" : ". Greys out: " + limits), M + 8, y + 4, 28, c[6], w - 2 * M - 16, true);
        for (String s1 : spirits.split("\n")) if (!s1.isEmpty()) y = wrap(s1, M + 8, y + 2, 23, c[6], w - 2 * M - 16, true);
        if (gearWords != null) for (String s1 : gearWords) if (!s1.isEmpty()) y = wrap(s1, M + 8, y + 2, 23, c[6], w - 2 * M - 16, true);
        if (gearWords != null && tryWords != null) for (String s1 : tryWords) y = wrap(s1, M + 8, y + 2, 23, c[6], w - 2 * M - 16, true);
        if (hud != null) y = wrap(hud.state, M + 8, y + 4, 28, c[6], w - 2 * M - 16, true);
        y = wrap("Your notes, pins and buttons are in " + store.dir, M + 8, y + 4, 28, c[6], w - 2 * M - 16, true);
        g.restore();
        reach = Math.max(0, y + scroll[SETTINGS] - end + 10);
        pair("General", "Speed", PAGE, false);
    }

    private boolean testing() { return speed.running() || cool.running(); }

    /** What makes the game faster: the GPU driver, engine switches measured on this device, and what each graphics setting costs here */
    private void speed(float y, float end) {
        boolean busy = testing(); float room = w - 2 * M - 16;
        write("Now: " + perf, M + 8, y + 28, 30, c[5], 0, false, room); y += 40;
        y = wrap(cool.running() ? cool.status : busy || !speed.status.isEmpty() ? speed.status : "Stand still somewhere busy, like Limgrave outdoors, then start a test. Nothing is kept unless it helps.", M + 8, y + 28, 28, busy ? c[5] : c[6], room, true) - 6;
        if (busy) { button(M, y, w - M, y + 78, "Stop", null, TEST, 2, true); y += 92; }
        else {
            float half = (w - 2 * M - 12) / 2;
            button(M, y, M + half, y + 96, "Test speed options", "about 3 minutes", TEST, 0, false); button(M + half + 12, y, w - M, y + 96, "Test graphics costs", "about 4 minutes", TEST, 1, false); y += 110;
        }
        y = head("Run cooler", y);
        y = wrap(heat, M + 8, y + 26, 29, c[5], room, true) - 6;
        for (int i = 0; i < cool.options.length; i++) {
            ThorCool.Option o = cool.options[i];
            if (o.there()) y = tick(y, o.name, o.result.isEmpty() ? o.note : o.result, store.on("cool-" + o.key, false), COOL, i, TOP, end);
        }
        if (!busy) {
            if (!cool.status.isEmpty()) y = wrap(cool.status, M + 8, y + 30, 28, c[6], room, true) - 4;
            y += 6; button(M, y, w - M, y + 96, "Measure and keep what saves power", "about 7 minutes, unplugged", COOLTEST, 0, false); y += 110;
        }
        if (fx != null) {
            y = head("Switch effects off", y);
            if (!fx.problem.isEmpty()) y = wrap(fx.problem, M + 8, y + 26, 28, c[6], room, true) - 4;
            for (int i = 0; i < fx.effects.length; i++) { ThorFx.Effect e = fx.effects[i]; y = tick(y, e.name, e.state.isEmpty() ? e.note.isEmpty() ? "On in the game" : e.note : e.state, store.on("fx-" + e.key, false), EFFECT, i, TOP, end); }
            y += 8;
        }
        y = head("Speed options", y);
        for (int i = 0; i < speed.options.length; i++) {
            ThorSpeed.Option o = speed.options[i];
            y = tick(y, o.name, o.result.isEmpty() ? o.note.isEmpty() ? "Not tested yet" : o.note : o.result, store.on("speed-" + o.key, false), OPTION, i, TOP, end);
        }
        if (speed.costed) {
            y = head("What each graphics setting costs here", y + 8);
            Integer[] order = new Integer[ThorSpeed.FIELDS];
            for (int i = 0; i < order.length; i++) { int k = i; while (k > 0 && speed.saved[order[k - 1]] < speed.saved[i]) { order[k] = order[k - 1]; k--; } order[k] = i; }
            for (Integer f : order) {
                write(EldenGraphics.FIELDS[f], M + 8, y + 32, 30, c[5], 0, false, w - 2 * M - 300);
                write(speed.saved[f] < 0.3 ? "about nothing" : String.format(Locale.US, "%.1f ms a frame", speed.saved[f]), w - M - 8, y + 32, 30, speed.saved[f] >= 0.5 ? c[4] : c[6], 2, false, 0); y += 48;
            }
            if (!busy) { y += 8; button(M, y, w - M, y + 78, "Lower the costliest ones", null, LIGHTER, 0, false); y += 90; }
        }
        y = head("From the next start of the game", y + 8);
        y = tick(y, "Asterwake's GPU driver", driverInfo, driverOn, DRIVER, 0, TOP, end);
        y = tick(y, "Put the game's main threads first", "Fewer long stutters in Asterwake's Thor tests", threadsOn, THREADS, 0, TOP, end);
        g.restore();
        reach = Math.max(0, y + scroll[SETTINGS] - end + 20);
        pair("General", "Speed", PAGE, true);
    }

    // ---- stats ----

    private static final int WARM = 0xFFF0B27A;
    private void figure(float l, float r, float t, float b, String label, String value, String unit, String sub, int color) {
        card(l, t, r, b, edge, c[1], false);
        write(label, l + 22, t + 38, 28, c[6], 0, false, r - l - 40);
        float wide = write(value, l + 22, t + 112, 80, color, 0, true, r - l - 110);
        write(unit, l + 32 + wide, t + 112, 34, color, 0, false, 0);
        write(sub, l + 22, b - 22, 27, c[6], 0, false, r - l - 40);
    }
    /** Five minutes of one reading: lo to hi, a dashed line at mark */
    private void graph(float l, float r, float t, float b, String label, float[] of, float lo, float hi, float mark, int color) {
        card(l, t, r, b, edge, c[1], false);
        write(label, l + 22, t + 38, 28, c[5], 0, false, (r - l) * 0.6f); write("5 minutes", r - 22, t + 38, 27, c[6], 2, false, (r - l) * 0.35f);
        float x0 = l + 22, x1 = r - 72, y0 = t + 58, y1 = b - 22, my = y1 - (mark - lo) / (hi - lo) * (y1 - y0);
        rect(x0, y0, x1, y0 + 1.5f, 0, c[3]); rect(x0, y1, x1, y1 + 1.5f, 0, c[3]);
        for (float x = x0; x < x1 - 8; x += 18) rect(x, my, x + 9, my + 1.5f, 0, c[6]);
        write(String.valueOf(Math.round(mark)), r - 18, my + 9, 25, c[6], 2, false, 0); if (y1 - my > 40) write(String.valueOf(Math.round(lo)), r - 18, y1 + 4, 25, c[6], 2, false, 0);
        int step = 2, points = 0; float px = 0, py = 0; float[] lines = new float[ThorStats.KEEP / step * 4];
        for (int i = 0; i < stats.n; i += step) {   // a point for two seconds, the worse one
            float v = stats.ago(of, i); if (i + 1 < stats.n) v = of == stats.fps ? Math.min(v, stats.ago(of, i + 1)) : Math.max(v, stats.ago(of, i + 1));
            if (v < 0) { px = 0; continue; }
            float x = x1 - (x1 - x0) * i / (ThorStats.KEEP - 1), y = y1 - Math.max(0, Math.min(1, (v - lo) / (hi - lo))) * (y1 - y0);
            if (px > 0) { lines[points++] = px; lines[points++] = py; lines[points++] = x; lines[points++] = y; }
            px = x; py = y;
        }
        pen.setStyle(Paint.Style.STROKE); pen.setStrokeCap(Paint.Cap.ROUND); pen.setStrokeWidth(3.2f); pen.setColor(color);
        if (points > 0) g.drawLines(lines, 0, points, pen);
    }
    private boolean folks; ThorFolk folk;
    /** Who the game has around the player: names are known for people worth finding, the others are numbers */
    private void folks(float end) {
        float y = TOP; card(M, y, w - M, end - 14, edge, c[1], false);
        write("Characters near you", M + 24, y + 46, 32, c[5], 0, false, w - 2 * M - 48); write(folk == null ? "Not started" : folk.state, M + 24, y + 86, 27, folk != null && folk.sure() ? FOLK : c[6], 0, false, w - 2 * M - 48);
        y += 140; List<ThorFolk.Near> l = folk == null ? new ArrayList<ThorFolk.Near>() : folk.near; if (l.isEmpty()) write("Nobody yet", M + 24, y, 29, c[6], 0, false, 0);
        for (ThorFolk.Near n : l) {
            if (y > end - 34) break; int k = n.name != null ? FOLK : c[5];
            write(n.name != null ? n.name : "Number " + n.id, M + 24, y, 29, n.dead() ? c[6] : k, 0, false, w * 0.36f); write(Math.round(n.d) + " m", w * 0.54f, y, 29, c[5], 2, false, 0);
            write(Math.abs(n.up) < 1.5f ? "level with you" : Math.round(Math.abs(n.up)) + " m " + (n.up > 0 ? "above" : "below"), w * 0.57f, y, 29, c[6], 0, false, w * 0.2f); write(n.dead() ? "dead" : n.hp + " HP", w - M - 24, y, 29, c[6], 2, false, 0); y += 44;
        }
    }
    private void stats(float end) {
        ThorStats s = stats; ThorStats.Now n = s.now;
        header("Diagnostics", ""); pair("Speed", "People", FOLKS, folks); if (folks) { folks(end); return; }
        float gap = 12, all = w - 2 * M, third = (all - 2 * gap) / 3, half = (all - gap) / 2, y = TOP, tall = 186;
        int low = s.low(), goal = cap > 0 ? cap : 60;
        figure(M, M + third, y, y + tall, "Frame rate", s.rate < 0 ? "--" : String.valueOf(Math.round(s.rate)), "fps", low < 0 ? "Waiting for the game" : "Lowest in a minute " + low, c[4]);
        figure(M + third + gap, M + 2 * third + gap, y, y + tall, "GPU time", s.gpu > 0 ? String.valueOf(Math.round(s.gpu)) : "--", "ms", 1000 / goal + " or less keeps " + goal + " fps", s.gpu * goal > 1000 ? RED : c[5]);
        boolean chip = n.chip > 0;
        figure(M + 2 * third + 2 * gap, w - M, y, y + tall, chip ? "Chip" : "Battery", chip ? String.valueOf(n.chip) : n.battery > 0 ? String.valueOf(n.battery) : "--", "\u00B0C", chip ? "Peak " + s.peak + ", average " + s.average() : "Chip heat is not shared", chip && n.chip >= 85 ? RED : WARM);
        y += tall + gap;
        float deep = Math.max(150, Math.min(230, (end - y) * 0.36f));
        graph(M, M + half, y, y + deep, "Frame rate", s.fps, 0, goal * 1.12f, goal, c[4]);
        graph(M + half + gap, w - M, y, y + deep, "Chip temperature", s.heat, 40, 95, 80, WARM);
        y += deep + gap;
        float b = end - 14, x = M + half + gap;
        card(M, y, M + half, b, edge, c[1], false); card(x, y, w - M, b, edge, c[1], false);
        boolean free = cool.options[1].there() && store.on("cool-core", false); int mask = free ? Integer.parseInt(cool.options[1].on) : -1;
        write("CPU core speeds", M + 22, y + 38, 28, c[5], 0, false, half * 0.52f);
        if (n.cores == null || n.cores.length == 0) write("This device does not share them", M + 22, y + 84, 27, c[6], 0, false, half - 44);
        else {
            if (free) write("Blue is kept free", M + half - 22, y + 38, 27, CERULEAN, 2, false, half * 0.42f);
            float one = (half - 44 - 10 * (n.cores.length - 1)) / n.cores.length, t0 = y + 58, t1 = b - 50;
            for (int i = 0; i < n.cores.length; i++) {
                float l = M + 22 + i * (one + 10), k = Math.max(0.02f, Math.min(1, n.cores[i]));
                card(l, t0, l + one, t1, c[3], mix(c[0], 0xFF000000, 0.6f), false);
                rect(l + 2, t1 - 2 - (t1 - t0 - 4) * k, l + one - 2, t1 - 2, 0, (mask >> i & 1) == 0 ? CERULEAN : c[4]);
                write(String.valueOf(i + 1), l + one / 2, b - 18, 25, c[6], 1, false, 0);
            }
        }
        List<String> f = new ArrayList<>();
        if (!session.isEmpty()) { f.add("Playing"); f.add(session); }
        f.add("Power"); f.add(n.plugged ? "Charging" : s.watts > 0 ? String.format(Locale.US, "%.1f W", s.watts) : "--");
        f.add("Battery"); f.add(n.level < 0 ? "--" : n.level + "%" + (n.battery > 0 ? ", " + n.battery + "\u00B0C" : ""));
        String left = s.left(); if (!left.isEmpty() && !n.plugged) { f.add("Time left"); f.add(left); }
        if (n.all > 0) { f.add("Memory in use"); f.add(ThorStats.gb(n.used) + " of " + ThorStats.gb(n.all) + " GB"); }
        if (n.busy >= 0) { f.add("CPU use"); f.add(String.format(Locale.US, "%.1f cores", n.busy)); }
        if (n.gpuMhz > 0) { f.add("GPU speed"); f.add(n.gpuMhz + " MHz"); }
        f.add("Frame rate cap"); f.add(cap > 0 ? String.valueOf(cap) : "60");
        int on = 0, there = 0; for (ThorCool.Option o : cool.options) if (o.there()) { if (ThorCool.chosen(o, 2)) there++; if (store.on("cool-" + o.key, false)) on++; }
        f.add("Cooler running"); f.add(on + " of " + there + " on");
        float line = Math.min(54, (b - y - 20) / (f.size() / 2)), size = Math.min(29, line * 0.74f), at = y + (b - y - line * (f.size() / 2)) / 2;
        for (int i = 0; i < f.size(); i += 2, at += line) { write(f.get(i), x + 22, at + line / 2 + size * 0.36f, size, c[6], 0, false, half * 0.5f); write(f.get(i + 1), w - M - 22, at + line / 2 + size * 0.36f, size, c[5], 2, false, half * 0.48f); }
    }

    private void notes(float end) {
        header("Notes", "");
        float y = TOP - scroll[NOTES]; end -= 8;
        g.save(); g.clipRect(0, TOP, w, end);
        if (store.notes.isEmpty()) { icon(ThorIcons.NOTES, w / 2, (TOP + end) / 2 - 50, 90, edge, BARE, 0); write("Locked doors, NPCs, places to come back to", w / 2, (TOP + end) / 2 + 40, 32, c[6], 1, false, w - 2 * M); }
        for (int i = 0; i < store.notes.size(); i++) {
            float room = w - 2 * M - 180, below = wrap(store.notes.get(i), M + 26, y + 48, 31, c[5], room, false), tall = Math.max(88, below - y);
            if (seen(y, y + tall, TOP, end)) {
                card(M, y, w - M, y + tall - 12, edge, held(NOTE, i) ? c[2] : c[1], false);
                wrap(store.notes.get(i), M + 26, y + 48, 31, c[5], room, true);
                write("Delete", w - M - 26, y + 48, 28, held(NOTEDEL, i) ? c[4] : c[6], 2, false, 0);
                zone(M, Math.max(TOP, y), w - M - 140, Math.min(end, y + tall - 12), NOTE, i); zone(w - M - 140, Math.max(TOP, y), w - M, Math.min(end, y + tall - 12), NOTEDEL, i);
            }
            y += tall;
        }
        g.restore();
        reach = Math.max(0, y + scroll[NOTES] - end + 20);
        zone(0, 0, w, TOP, 0, 0);
        button(w - M - 200, 30, w - M, 92, "New note", null, NOTENEW, 0, false);
    }

    // ---- keyboard ----

    private static final String[] KEYS = {"1234567890", "qwertyuiop", "asdfghjkl'", "zxcvbnm,.?"};
    private void keyboard() {
        header(typing == 1 ? "Button name" : typing == 3 ? "Search the map" : "Note", ""); keys = true;
        float in = 38, box0 = 106, box1 = h - 650, room = w - 2 * in - 60;
        card(in, box0, w - in, box1, c[4], c[1], false);
        String s = typed + "|";
        g.save(); g.clipRect(in + 3, box0 + 3, w - in - 3, box1 - 3);
        float need = wrap(s, in + 26, box0 + 54, 36, c[5], room, false), over = Math.max(0, need - (box1 - 10));
        wrap(s, in + 26, box0 + 54 - over, 36, c[5], room, true);
        g.restore();
        float gap = 8, one = (w - 2 * in - 9 * gap) / 10, y = h - 628, tall = 109;
        for (String k : KEYS) {
            for (int i = 0; i < k.length(); i++) { char ch = k.charAt(i); if (caps) ch = Character.toUpperCase(ch); float l = in + i * (one + gap); button(l, y, l + one, y + tall, String.valueOf(ch), null, KEY, ch, false); }
            y += tall + gap;
        }
        float q = (w - 2 * in - 4 * gap) / 10;
        button(in, y, in + 1.6f * q, y + tall, caps ? "abc" : "ABC", null, KEY, 1, false);
        button(in + 1.6f * q + gap, y, in + 5 * q + gap, y + tall, "Space", null, KEY, ' ', false);
        button(in + 5 * q + 2 * gap, y, in + 6.6f * q + 2 * gap, y + tall, "Back", null, KEY, 8, false);
        button(in + 6.6f * q + 3 * gap, y, in + 8.2f * q + 3 * gap, y + tall, "Cancel", null, KEY, 27, false);
        button(in + 8.2f * q + 4 * gap, y, w - in, y + tall, "Done", null, KEY, 10, true);
        keys = false;
    }
    private void key(int k) {
        if (k == 1) caps = !caps;
        else if (k == 8) { if (!typed.isEmpty()) typed = typed.substring(0, typed.length() - 1); }
        else if (k == 27) typed = null;
        else if (k == 10) {
            String s = typed.trim(); typed = null;
            if (typing == 3) { query = s.toLowerCase(Locale.US); if (!query.isEmpty()) seek(); }
            else if (typing == 1) { if (edited >= 0 && edited < store.buttons.size()) store.buttons.get(edited).name = s; }
            else if (noteAt < 0) { if (!s.isEmpty()) store.notes.add(0, s.startsWith("#") ? " " + s : s); }
            else if (noteAt < store.notes.size()) { if (s.isEmpty()) store.notes.remove(noteAt); else store.notes.set(noteAt, s.startsWith("#") ? " " + s : s); }
            store.touch();
        } else if (typed.length() < (typing == 1 ? 24 : 400)) { typed += (char) k; caps = k == '.' || k == '?' || caps && k == ' '; }
        if (typed != null && typed.isEmpty()) caps = true;
    }
    private void type(int what, int at, String was) { typing = what; noteAt = at; typed = was; caps = was.isEmpty(); }

    // ---- touch ----

    private Zone hit(float x, float y) { for (int i = zones.size() - 1; i >= 0; i--) { Zone z = zones.get(i); if (x >= z.l && x < z.r && y >= z.t && y < z.b) return z; } return null; }
    private boolean mapped() { return tab == MAP && typed == null && !ask; }

    /** Another finger down while one is held: a button of the player's is pressed all the same. False: not on one */
    boolean also(float px, float py) {
        synchronized (store) {
            if (dim || ask || tab != HOME || editing || typed != null) return false;
            Zone z = hit(px / u, py / u);
            if (z == null || z.id != ACT && z.id != BOX) return false;
            if (z.id == BOX) host.use(z.arg & 15, z.arg >> 4 == 15 ? -1 : z.arg >> 4); else host.act(z.arg & 255);
            host.redraw();
            return true;
        }
    }

    /** action 0 down, 1 up, 2 move, 3 cancel; a second finger's distance in pixels, 0 without one */
    void touch(int action, float px, float py, float spread) {
        synchronized (store) {
            float x = px / u, y = py / u;
            if (action == 0) {
                if (dim) { dim = false; down = null; host.redraw(); return; }   // the first touch only wakes it
                down = hit(x, y); downX = lastX = x; downY = lastY = y; dragged = false; pinch = 0;
                if (down != null && down.id == BOX) { if (down.arg >> 4 == 15) host.rest(down.arg & 15); host.redraw(); return; }
                if (down != null && (down.id == ACT || down.id == KEY)) { int id = down.id, arg = down.arg; if (id == ACT) host.act(arg & 255); else { key(arg); if (typed == null) { zones.clear(); down = null; } } }   // at once: the finger's lift would add delay
            } else if (down != null && down.id == BOX) { slots(action, x);
            } else if (action == 2) {
                if (spread > 0) {
                    if (pinch > 0 && mapped()) zoomBy(spread / pinch);
                    pinch = spread; dragged = true; lastX = x; lastY = y; host.redraw(); return;
                }
                if (pinch > 0) { pinch = 0; lastX = x; lastY = y; }
                boolean move = typed == null && (down == null || down.id != ACT);
                if (!dragged && move && Math.hypot(x - downX, y - downY) > 22) dragged = true;
                if (dragged) {
                    if (mapped()) {
                        if (fitStep > 0) { fitX -= (x - lastX) / fitScale; fitY -= (y - lastY) / fitScale; }
                        else { follow = false; mapX -= (x - lastX) / zoom; mapZ += (y - lastY) / zoom; }
                    } else scroll[tab] = Math.max(0, Math.min(reach, scroll[tab] - (y - lastY)));
                }
                lastX = x; lastY = y;
            } else {
                Zone z = down; down = null;
                if (action == 1 && z != null && !dragged && z.id != ACT && z.id != KEY && hit(x, y) != null && hit(x, y).id == z.id && hit(x, y).arg == z.arg) { tap(z, x, y); zones.clear(); }   // what was drawn is out of date: nothing to touch until the next draw
            }
            host.redraw();
        }
    }
    private void zoomBy(float k) {
        if (fitStep > 0) fitScale = Math.max(0.03f, Math.min(8, fitScale * k)); else zoom = Math.max(0.04f, Math.min(6, zoom * k));
    }
    private void toggle(String key) { if (!store.ticks.remove(key)) store.ticks.add(key); store.touch(); }

    private void tap(Zone z, float x, float y) {
        int a = z.arg;
        switch (z.id) {
            case TAB: tab = a; editing = false; edited = -1; chosen = null; chosenItem = null; lootOpen = false; fitStep = 0; break;
            case OFF: dim = true; break;
            case ASK: ask = false; host.coolFirst(a); break;
            case EDIT: if (edited >= 0) edited = -1; else editing = !editing; break;
            case SLOTS: edited = a; break;
            case ADD: store.buttons.add(new ThorStore.Button("", 0)); edited = store.buttons.size() - 1; store.touch(); break;
            case PICK: store.buttons.get(edited).act = a; store.touch(); break;
            case RENAME: type(1, edited, store.buttons.get(edited).name); break;
            case LEFT: case RIGHT: {
                int to = edited + (z.id == LEFT ? -1 : 1);
                if (to >= 0 && to < store.buttons.size()) { store.buttons.add(to, store.buttons.remove(edited)); edited = to; store.touch(); }
                break;
            }
            case DELETE: if (store.buttons.size() > 1) { store.buttons.remove(edited); edited = -1; store.touch(); } break;
            case ZOOM: zoomBy(a == 1 ? 1.5f : 1 / 1.5f); break;
            case FOLLOW: follow = !follow; break;
            case LOOT: lootOpen = !lootOpen; break;
            case LOOTCAT: store.put("mapcats2", store.num("mapcats2", SHOWN) ^ 1 << a); chosenItem = null; break;
            case LOOTFIND: lootOpen = false; type(3, -1, query); break;
            case LOOTCLEAR: query = ""; chosenItem = null; break;
            case LOOTGRACE: nearestGrace(); break;
            case WARE: ware = a; break;
            case HOLD: break;
            case LOOTSPOIL: store.put("hidebosses", store.on("hidebosses", false) ? 0 : 1); break;
            case LOOTHIDE: store.put("loothide", store.on("loothide", true) ? 0 : 1); break;
            case LOOTMARK: if (chosenItem != null) toggle(chosenItem.key()); break;
            case PIN: if (place != null) { store.pin(place.area, ThorStore.PIN_MINE, place.x, place.z, "My pin " + (store.area(place.area).pins.size() + 1)); follow = true; } break;
            case PICTURE: host.pickImage(); break;
            case UNPIN: store.unpin(mapArea, chosen); chosen = null; break;
            case MAPAREA: mapArea = a; follow = false; chosen = null; chosenItem = null; centre(); break;
            case SIDE: view = a; scroll[QUESTS] = 0; break;
            case QUEST: openQuest = openQuest == a ? -1 : a; break;
            case STEP: { ThorStore.Quest q = store.quests.get(a >> 8); toggle(ThorStore.key(q, a & 255)); break; }
            case REGION: openRegion = openRegion == a ? -1 : a; break;
            case BOSS: toggle("boss\t" + store.regions.get(a >> 8).bosses.get(a & 255).flag); break;
            case GROUP: openGroup = openGroup == a ? -1 : a; break;
            case SPOTS: openSpots = openSpots == a ? -1 : a; break;
            case THING: store.tick(store.collect.get(a >> 12).things.get(a & 4095)); break;
            case SPOT: toggle(store.places.get(a >> 8).list.get(a & 255).key()); break;
            case LEFTONLY: store.put("itemsleft", store.on("itemsleft", false) ? 0 : 1); break;
            case LEAD: if (a == 1 << 24) { if (chosenItem != null) { leadTo(chosenItem); chosenItem = null; } } else lead(a); break;
            case EFFECT: host.effect(a); break;
            case FOLKS: folks = a == 1; break;
            case LEADOFF: store.follow(null, null); break;
            case MET: if (person != null) { if (a == 1) store.found(person, place); else store.meet(person); } person = null; break;
            case PATH: openPath = openPath == a ? -1 : a; break;
            case STOP: { ThorStore.Path q = store.paths.get(a >> 8); if (store.done(q, flags)[a & 255]) store.untick(q, a & 255); else store.spoke(q, a & 255, null); if (store.following() == q) store.along(null, flags); break; }
            case GOPATH: { ThorStore.Path q = store.paths.get(a); if (store.following() == q) { store.follow(null, null); break; } if (store.next(q, flags) < 0) break; store.follow(q, flags); show(store.lead); break; }
            case SKIP: { ThorStore.Path q = store.following(); if (q != null) { int k = store.next(q, flags); if (k >= 0) store.spoke(q, k, place); store.follow(store.next(q, flags) < 0 ? null : q, flags); if (store.lead != null) show(store.lead); } break; }
            case GFX: if (!testing()) host.graphics(3 - a); break;
            case FPS: if (!testing()) host.fps(CAPS[a]); break;
            case GEN: host.frameGen(a == 1); break;
            case THEME: store.put("theme", a); break;
            case USEKEY: store.put("usekey", a); break;
            case TOGGLE: store.put(TOGGLES[a], store.on(TOGGLES[a], a == 0 || a == 5 || a >= 7) ? 0 : 1); break;
            case ORDER: store.put("pouch", (store.num("pouch", 0) + 1) % ORDERS.length); tab = HOME; break;
            case CLEAR: store.put("dropped", 0); store.clearDeath(); break;
            case PAGE: speedPage = a == 1; scroll[SETTINGS] = 0; break;
            case TEST: if (a == 2) { speed.stop("Stopped"); cool.stop("Stopped"); } else host.test(a == 1); break;
            case COOL: if (!testing()) host.cool(a); break;
            case COOLTEST: if (!testing()) host.coolTest(); break;
            case OPTION: if (!testing()) host.option(a); break;
            case DRIVER: host.driver(!driverOn); break;
            case THREADS: host.threads(!threadsOn); break;
            case LIGHTER: host.lighter(); break;
            case REFIT: follow = true; startFit(); break;
            case NOTENEW: type(2, -1, ""); break;
            case NOTE: type(2, a, store.notes.get(a)); break;
            case NOTEDEL: store.notes.remove(a); store.touch(); break;
            case FITOFF: here(a == 1); break;
            case 0: if (a == 0 && tab == MAP && fitStep == 0) choose(x, y); break;
            default: break;
        }
    }
    /** Leads to a boss (1), a place (2) or the pin chosen on the map (0), and shows it there */
    private void lead(int a) {
        ThorStore.Lead l = new ThorStore.Lead(); int i = a >> 8 & 4095, k = a & 255;
        if (a >> 20 == 1) {
            ThorStore.Boss b = store.regions.get(i).bosses.get(k);
            l.area = b.area; l.x = b.x; l.z = b.z; l.rough = b.rough; l.flag = b.flag; l.block = ThorStore.block(b.flag); l.name = store.on("hidebosses", false) ? "An unbeaten boss" : b.name;
        } else if (a >> 20 == 2) { ThorStore.Spot s = store.places.get(i).list.get(k); l.area = s.area; l.x = s.x; l.z = s.z; l.name = s.name; }
        else if (a >> 20 == 3) { if (store.lead != null) show(store.lead); return; }
        else { if (chosen == null) return; l.area = mapArea; l.x = chosen.x; l.z = chosen.z; l.name = chosen.name; }
        store.put("path", "");   // the player's own pick: the path rests
        show(l);
    }
    private void show(ThorStore.Lead l) {
        if (store.lead != l) store.lead(l); chosen = null; tab = MAP; editing = false; fitStep = 0; mapArea = l.area;
        follow = place != null && place.area == l.area;
        if (follow) { double d = Math.max(60, Math.hypot(l.x - place.x, l.z - place.z)); zoom = (float) Math.max(0.05, Math.min(zoom, (Math.min(w / 2, (low() - SKY) / 2) - 120) / d)); }   // both in sight
        else { mapX = l.x; mapZ = l.z; zoom = 0.3f; }
    }
    private static final String[] WINDS = {"north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west"};
    /** How far and which way, in words */
    String leadWords(ThorStore.Lead l) {
        if (place == null) return "Load your character to see the way";
        if (l.block != 0 && place.block == l.block) return "You are in the right place";
        if (place.area != l.area) return "Not on the map you are on. Look at: " + areaName(l.area);
        double dx = l.x - place.x, dz = l.z - place.z, d = Math.hypot(dx, dz);
        float up = l.y - place.y; String high = Float.isNaN(up) || Math.abs(up) < 3 ? "" : ", " + Math.round(Math.abs(up)) + " m " + (up > 0 ? "above you" : "below you");
        if (l.flag < 0 && !high.isEmpty() && d < 40) return Math.round(d) + " m " + WINDS[(int) Math.round(Math.atan2(dx, dz) / Math.PI * 4 + 8) % 8] + high;
        if (l.flag < 0 && d < (l.rough ? 150 : 40)) return l.rough ? "Somewhere around here" : Float.isNaN(l.y) ? "They should be right here" : d < 6 ? "Right here" : Math.round(d) + " m " + WINDS[(int) Math.round(Math.atan2(dx, dz) / Math.PI * 4 + 8) % 8];
        if (d < (l.rough ? 150 : 25)) return l.rough ? "Around here somewhere" : "You are there";
        return (l.rough ? "About " : "") + commas((int) (l.rough ? Math.round(d / 50) * 50 : Math.round(d / 10) * 10)) + " m " + WINDS[(int) Math.round(Math.atan2(dx, dz) / Math.PI * 4 + 8) % 8] + (l.block != 0 ? ", then inside" : high);
    }
    private static final int FOLK = 0xFF8FD3B6; private ThorStore.Person person;   // the circle that was tapped
    private static final int[] WARMTH = {0xFF3FD46A, 0xFFA6DB4A, 0xFFF2D35A, 0xFFF5933C, 0xFFEF4A3A}; private static final float[] AWAY = {8, 22, 45, 80, 130};
    /** From red, far off, to green, right there; blue where only the area is known */
    static int warmth(double d) {
        if (d < 0) return 0xFF86B6F2; if (d <= AWAY[0]) return WARMTH[0];
        for (int i = 1; i < AWAY.length; i++) if (d < AWAY[i]) return mix(WARMTH[i - 1], WARMTH[i], (float) ((AWAY[i] - d) / (AWAY[i] - AWAY[i - 1])));
        return WARMTH[4];
    }
    /** The same in words, and whether to look up or down once near */
    static String nearness(ThorStore.Person q, ThorData.Place p) {
        double d = q.off(p); if (d < 0) return "Look around inside the circle"; float up = q.up(p);
        String s = d < 12 ? "Very close" : d < 33 ? "Close" : d < 62 ? "Getting close" : d < 105 ? "Not close yet" : "Far";
        return d < 62 && Math.abs(up) > 4 ? s + (up > 0 ? ". They are higher up" : ". They are lower down") : s;
    }
    /** Someone is somewhere in here */
    private void circle(ThorStore.Person q, float end) {
        float x = sx(q.cx), y = sy(q.cz, end), r = Math.max(34, q.r * zoom); boolean p = q == person; int k = q.in ? warmth(q.off(place)) : 0xFF8A8A86;   // grey once left
        fill.setColor(k & 0xFFFFFF | (p ? 0x60000000 : q.in ? 0x46000000 : 0x1C000000)); g.drawCircle(x, y, r, fill);
        int n = Math.max(14, Math.min(60, (int) (r * 0.32f)));
        for (int i = 0; i < n; i++) { float a = x + (float) Math.cos(2 * Math.PI * i / n) * r, b = y + (float) Math.sin(2 * Math.PI * i / n) * r; fill.setColor(0xFF000000); g.drawCircle(a, b, 5.5f, fill); fill.setColor(k); g.drawCircle(a, b, 3.8f, fill); }
        write("?", x, y + 14, 40, 0xFF000000, 1, true, 0); write("?", x, y + 12, 38, k, 1, true, 0);
    }
    /** The path being followed: a line through its stops on this map, faint where it is done. Not over the leaps a gate or a lift makes */
    private void route(ThorStore.Path a, float end) {
        boolean[] d = store.done(a, flags);
        for (int k = 1; k < d.length; k++) {
            ThorStore.Stop s = a.stops.get(k - 1), e = a.stops.get(k); if (s.area != mapArea || e.area != mapArea) continue;
            double m = Math.hypot(e.x - s.x, e.z - s.z); if (m > 1700 || m < 1) continue;
            float x = sx(s.x), y = sy(s.z, end), long_ = (float) (m * zoom);
            g.save(); g.translate(x, y); g.rotate((float) Math.toDegrees(Math.atan2(sy(e.z, end) - y, sx(e.x) - x)));
            rect(0, -5, long_, 5, 0, d[k] ? 0x30000000 : 0x90000000); rect(0, -3, long_, 3, 0, GRACE & 0xFFFFFF | (d[k] ? 0x40000000 : 0xC0000000)); g.restore();
        }
        for (int k = 0; k < d.length; k++) {
            ThorStore.Stop s = a.stops.get(k); if (s.area != mapArea) continue;
            float x = sx(s.x), y = sy(s.z, end); if (x < -20 || x > w + 20 || y < -20 || y > end + 20) continue;
            float q = s.flag > 0 ? 12 : 8; fill.setColor(0xFF000000); g.drawCircle(x, y, q + 3, fill); fill.setColor(d[k] ? c[6] : s.flag > 0 ? HP : s.flag < 0 ? FOLK : GRACE); g.drawCircle(x, y, q, fill);
        }
    }
    /** The way there: dots from the player, a ring where it is, an arrow at the edge while it is out of sight */
    private void guide(ThorStore.Lead l, float end) {
        float tx = sx(l.x), ty = sy(l.z, end), left = 32 + 46, right = w - 32 - 46, top = SKY + 46, low = end - 46;
        if (l.rough) { fill.setColor(c[4] & 0xFFFFFF | 0x38000000); g.drawCircle(tx, ty, Math.max(30, 150 * zoom), fill); }
        if (place != null && place.area == mapArea) {
            float px = sx(place.x), py = sy(place.z, end); double d = Math.hypot(tx - px, ty - py), ux = (tx - px) / Math.max(1, d), uy = (ty - py) / Math.max(1, d);
            for (int i = 0, n = 0; n < 90; i++) {
                double at = 44 + i * 30; if (at > d - 34 || i > 400) break;
                float x = (float) (px + ux * at), y = (float) (py + uy * at); if (x < 32 || x > w - 32 || y < SKY || y > end) { if (n > 0) break; continue; }
                n++; fill.setColor(0xFF000000); g.drawCircle(x, y, 7.5f, fill); fill.setColor(GRACE); g.drawCircle(x, y, 5, fill);
            }
        }
        if (tx >= left && tx <= right && ty >= top && ty <= low) { icon(ThorIcons.LOCK, tx, ty, 76, 0xFF000000, SOLID, 0); icon(ThorIcons.LOCK, tx, ty, 70, GRACE, SOLID, 0); return; }
        float mx = w / 2, my = (SKY + end) / 2; double dx = tx - mx, dy = ty - my, k = Math.min(dx == 0 ? 9e9 : (dx > 0 ? right - 80 - mx : mx - left) / Math.abs(dx), dy == 0 ? 9e9 : (dy > 0 ? low - 110 - my : my - top) / Math.abs(dy));
        g.save(); g.translate((float) (mx + dx * k), (float) (my + dy * k)); g.rotate((float) Math.toDegrees(Math.atan2(dx, -dy)));
        icon(ThorIcons.ARROW, 0, 0, 80, 0xFF000000, SOLID, 0); icon(ThorIcons.ARROW, 0, -1, 60, GRACE, SOLID, 0); g.restore();
    }

    private void centre() {   // a map the player is not on: the middle of what is known
        double sx = 0, sz = 0; int n = 0;
        for (Long k : store.area(mapArea).cells) { sx += (int) (k >> 32) * 32.0; sz += (int) (long) k * 32.0; n++; }
        if (place != null && place.area <= 62 && mapArea <= 62 && (place.area == 61) == (mapArea == 61)) { mapX = place.x; mapZ = place.z; }   // the same spot, above or below
        else if (n > 0) { mapX = (float) (sx / n); mapZ = (float) (sz / n); }
        else if (mapArea <= 62) { mapX = ORIGIN_X + ThorMapArt.MAP / 2f; mapZ = ORIGIN_Z - ThorMapArt.MAP / 2f; zoom = 0.1f; }
    }
    private void choose(float x, float y) {
        chosen = null; chosenItem = null; lootOpen = false; double near = 48;
        for (ThorItems.Item i : items) {
            float[] p = listed(i) ? onMap(i) : null;
            if (p == null) continue;
            double d = Math.hypot(sx(p[0]) - x, sy(p[1], low() - 10) - y); if (d < near) { near = d; chosenItem = i; }
        }
        for (ThorStore.Pin p : store.area(mapArea).pins) { double d = Math.hypot(sx(p.x) - x, sy(p.z, low() - 10) - y); if (d < near) { near = d; chosen = p; chosenItem = null; } }
        person = null; if (chosen == null && chosenItem == null && place != null && place.area == mapArea) for (ThorStore.Person q : store.around(place.area, place.x, place.z)) if (Math.hypot(sx(q.cx) - x, sy(q.cz, low() - 10) - y) < Math.max(40, q.r * zoom)) person = q;
    }
    private void here(boolean yes) {
        if (!yes) { fitStep = 0; return; }
        if (place == null) return;
        float[] at = {place.x, place.z, fitX, fitY};
        if (fitStep == 1) { fitA = at; mapArea = place.area; fitStep = 2; return; }
        if (place.area == mapArea && fit(fitA, at, store.area(mapArea))) { fitStep = 0; follow = true; notice = "Picture placed"; }
        else notice = "Those two spots do not line up. Move further away or start over";
        noticeUntil = Long.MAX_VALUE / 2;   // draw gives it a real end
    }
    boolean fitting() { return fitStep > 0; }
}
