package dev.nxnative.android;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.Application;
import android.app.Presentation;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.hardware.display.DisplayManager;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Display;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;

/**
 * The second screen of a dual-screen handheld (AYN Thor) while Elden Ring runs on the first one. NxApp installs it; it follows GameActivity's life. ThorPanel draws the
 * pages, ThorData reads the game on a thread of its own, ThorStore keeps what the user makes. Its window takes no key focus, so the gamepad stays with the game.
 * No lambdas here: the classes also go into a patched APK through dx.
 */
final class ThorScreen implements Application.ActivityLifecycleCallbacks, DisplayManager.DisplayListener, ThorPanel.Host, ThorData.Log, ThorSpeed.Host, ThorCool.Host {
    private static final int TICK = 200;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final long born = System.currentTimeMillis() - 5000;   // the process's start: the installer runs in NxApp.onCreate
    private final ThorData data = new ThorData(memory, this);
    private ThorStore store; private ThorPanel panel;
    private Handler work; private HandlerThread thread;
    private Activity game; private Presentation window; private View view; private DisplayManager displays;
    private long begun; private boolean refused; private volatile boolean open;
    private File logs;

    static void install(Application app) { ThorSetup.install(app); ThorDriver.early(app); app.registerActivityLifecycleCallbacks(new ThorScreen()); }

    private static boolean ours(Activity a) { return a instanceof GameActivity && ThorData.TITLE.equals(a.getIntent().getStringExtra("title_id")); }

    private int faults;
    /** What goes wrong on the second screen ends at the second screen: noted, and after a few, no more second screen for this run. The game goes on */
    private void fault(String where, Throwable e) {
        StackTraceElement[] t = e.getStackTrace(); StringBuilder s = new StringBuilder(where + ": " + e); for (int i = 0; i < 8 && i < t.length; i++) s.append("\n    ").append(t[i]);
        note("second screen: " + s);
        if (faults < 20 && store != null) try (java.io.FileWriter w = new java.io.FileWriter(new File(store.dir, "crash.txt"), faults > 0)) { w.write(new java.util.Date() + "  " + s + "\n"); } catch (IOException x) { /* the log has it */ }
        if (++faults == 20) { refused = true; try { close(); } catch (RuntimeException x) { /* as closed as it gets */ } }
    }
    @Override public void onActivityResumed(Activity a) {
        if (!ours(a)) return;
        try { resumed(a); } catch (RuntimeException e) { fault("start", e); }
    }
    private void resumed(Activity a) {
        if (game != a) { close(); game = a; }
        if (panel == null) start(a);
        if (faults >= 20) return;
        if (displays == null) { displays = (DisplayManager) a.getSystemService(Context.DISPLAY_SERVICE); displays.registerDisplayListener(this, ui); }
        refused = false;
        show();
        work.removeCallbacks(reader); work.post(reader);
        settings();
    }

    private void start(Activity a) {
        begun = SystemClock.elapsedRealtime();
        File dir = new File(Environment.getExternalStorageDirectory(), "EldenThor");   // the app has All files access: the folder outlives an uninstall
        if (!dir.isDirectory() && !dir.mkdirs() || !dir.canWrite()) dir = new File(a.getExternalFilesDir(null), "thor");
        store = new ThorStore(dir);
        try {
            store.guide(a.getAssets().open("thor/quests.txt"), a.getAssets().open("thor/bosses.tsv"), a.getAssets().open("thor/graces.txt"), a.getAssets().open("thor/items.tsv"), a.getAssets().open("thor/icons.tsv"), a.getAssets().open("thor/weapons.tsv"));
            store.lists(a.getAssets().open("thor/places.tsv"), a.getAssets().open("thor/collect.tsv")); store.ways(a.getAssets().open("thor/paths.tsv")); store.folk(a.getAssets().open("thor/people.tsv")); folk.names(ThorStore.lines(a.getAssets().open("thor/npcs.tsv")));
        } catch (IOException | RuntimeException e) { note("second screen: guide lists: " + e); }
        store.load();
        if (store.num("slots-from", 0) != 1) { store.put("slots-from", 1); store.put("pouch", 0); }   // the pouch was read two places off before: a shuffle made then no longer holds
        panel = new ThorPanel(store, this); panel.press = press; panel.folk = folk;
        try { panel.title = android.graphics.Typeface.createFromAsset(a.getAssets(), "thor/thor-title.ttf"); panel.body = android.graphics.Typeface.createFromAsset(a.getAssets(), "thor/thor-text.ttf"); }
        catch (RuntimeException e) { note("second screen: fonts: " + e); }   // the system's own then
        panel.speed = speed = new ThorSpeed(this);
        for (ThorSpeed.Option o : speed.options) o.result = store.get("result-" + o.key, "");
        panel.cool = cool = new ThorCool(this);
        cool.options[1].on = calm();
        if (store.on("cool", false)) { store.put("cool", 0); store.put("cool-gpu", 1); }   // test6 had this one alone
        for (ThorCool.Option o : cool.options) o.result = store.get("result-cool-" + o.key, "");
        boolean cooled = false; for (ThorCool.Option o : cool.options) cooled |= store.on("cool-" + o.key, false);
        fxStart(); touch = SystemClock.uptimeMillis();
        panel.ask = !cooled && !store.on("cool-asked", false);
        ctl = new File(a.getExternalFilesDir(null), "ctl.txt");   // GameActivity's DM_CTL
        driverState();
        logs = LogProvider.dir(a);
        int n = 0; for (ThorStore.Region r : store.regions) n += r.bosses.size();
        wanted = new int[n + store.graces.length]; int k = 0;
        for (ThorStore.Region r : store.regions) for (ThorStore.Boss b : r.bosses) wanted[k++] = b.flag;
        for (int g : store.graces) { wanted[k++] = g; graces.add(g); }
        thread = new HandlerThread("thor-data", android.os.Process.THREAD_PRIORITY_BACKGROUND); thread.start();
        work = new Handler(thread.getLooper());
        if (store.on("picture", false)) work.post(loader);
        join = new ThorJoin(store); cache = a.getFilesDir();
        String path = a.getIntent().getStringExtra("game");
        if (path != null) { Thread t = new Thread(new Loot(new File(path)), "thor-items"); t.setPriority(Thread.MIN_PRIORITY); t.start(); }
        if (path != null) { tiles = new Tiles(new File(path)); panel.art = tiles; }
    }

    @Override public void onActivityStopped(Activity a) { if (a == game && work != null) try { work.removeCallbacks(reader); close(); work.post(saver); } catch (RuntimeException e) { fault("stop", e); } }
    @Override public void onActivityDestroyed(Activity a) {
        if (a != game) return;
        try { close(); } catch (RuntimeException e) { fault("end", e); }
        if (displays != null) { displays.unregisterDisplayListener(this); displays = null; }
        if (store != null) try { store.save(); } catch (IOException e) { note("second screen: not saved: " + e); }   // here, before GameActivity ends the process
        game = null;
    }
    @Override public void onActivityCreated(Activity a, Bundle b) {}
    @Override public void onActivityStarted(Activity a) {}
    @Override public void onActivityPaused(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}

    @Override public void onDisplayAdded(int id) { refused = false; show(); }
    @Override public void onDisplayRemoved(int id) { if (window != null && window.getDisplay().getDisplayId() == id) close(); }
    @Override public void onDisplayChanged(int id) {}

    /** The display to use: one Android offers for presentations, never the one the game is on */
    private Display second() {
        int mine = game.getWindowManager().getDefaultDisplay().getDisplayId();
        for (Display d : displays.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)) if (d.getDisplayId() != mine) return d;
        return null;
    }

    private void show() {
        if (window != null || refused || game == null || displays == null) return;
        Display d = second();
        if (d == null) return;
        try {
            Presentation p = new Presentation(game, d, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
            Window w = p.getWindow();
            w.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
            view = new Face(p.getContext());
            view.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
            p.setContentView(view);
            p.setCancelable(false);
            p.show();
            window = p; open = true;
            ui.removeCallbacks(again); ui.postDelayed(again, 60000);
            note("second screen: shown on display " + d.getDisplayId() + " (" + d.getName() + ")");
        } catch (RuntimeException e) {   // InvalidDisplayException among them: the game goes on with one screen
            window = null; view = null; refused = true;
            note("second screen: not shown: " + e);
        }
    }

    private void close() {
        if (speed != null && speed.running()) speed.stop("Stopped: the game left the screen");
        if (cool != null && cool.running()) cool.stop("Stopped: the game left the screen");
        ui.removeCallbacks(presser); ui.removeCallbacks(holder); ui.removeCallbacks(turner); press.clear(keys); pressing = false; release();
        Presentation p = window; window = null; view = null; open = false;
        if (p != null) try { p.dismiss(); } catch (RuntimeException e) { note("second screen: " + e); }
    }

    private static void note(String s) {
        try { Native.note(s); } catch (UnsatisfiedLinkError e) { android.util.Log.i("ThorScreen", s); }
    }
    @Override public void line(String s) { note("second screen: " + s); }

    // ---- the data thread ----

    private int[] wanted = new int[0];
    private final HashSet<Integer> graces = new HashSet<>();
    private HashSet<Integer> flags; private int[] slots; private HashMap<Integer, Integer> counts;
    private volatile ThorData.Status status; private ThorData.Place place; private float lastX, lastZ, heading; private boolean moved;
    private int ticks, headArea;
    private static String memory = "/proc/self/mem"; private String gearWas = null;
    private final ThorFolk folk = new ThorFolk(memory);
    private ThorGear gear, picker; private ThorGear.Now inHand; private volatile int list = -1;

    private final Runnable saver = new Runnable() { @Override public void run() { try { store.save(); } catch (IOException e) { note("second screen: not saved: " + e); } } };

    /** The status and place five times a second, items once, progress every two seconds */
    private final Runnable reader = new Runnable() {
        @Override public void run() {
            work.postDelayed(this, TICK);
            try { read(); } catch (RuntimeException e) { if (ticks % 300 == 1) note("second screen: " + e); }
        }
    };

    private java.util.List<ThorItems.Item> sellers;
    /** What the game's flags say was bought, for checking how it counts: each limited thing with any of its eight count flags set */
    private void bought(HashSet<Integer> f) {
        if (sellers == null) return;
        StringBuilder s = new StringBuilder("name, quantity, the eight flags from where the count is kept, left as read\n");
        HashSet<String> had = new HashSet<>();
        for (ThorItems.Item i : sellers) {
            if (i.wares.isEmpty()) continue;
            String[] names = i.wares.split(", "), rows = i.stock.split(",");
            for (int k = 0; k < names.length && k < rows.length; k++) for (String row : rows[k].split("/")) {
                String[] p = row.split(":"); if (p.length < 3) continue;
                int from = Integer.parseInt(p[1]), quantity = Integer.parseInt(p[2]); if (from <= 0 || quantity <= 0) continue;
                StringBuilder bits = new StringBuilder(); for (int b = 0; b < 8; b++) bits.append(f.contains(from + b) ? '1' : '0');
                if (bits.indexOf("1") >= 0 && had.add(i.name + names[k] + from))
                    s.append(i.name).append(": ").append(names[k]).append(", ").append(quantity).append(", ").append(bits).append(" at ").append(from).append(", ").append(ThorItems.left(row, f)).append('\n');
            }
        }
        try (java.io.FileWriter w = new java.io.FileWriter(new File(store.dir, "shop-report.txt"))) { w.write(s.toString()); } catch (IOException e) { note("second screen: " + e); }
    }
    private boolean marked(int flag) { return graces.contains(flag) || store.bossNames.containsKey(flag); }

    /** The item map's flags join the ones read; the panel gets the list. On the data thread */
    private void listed(final java.util.List<ThorItems.Item> list) {
        java.util.List<Integer> stock = ThorItems.stockFlags(list);
        int[] all = java.util.Arrays.copyOf(wanted, wanted.length + list.size() + stock.size());
        for (int i = 0; i < list.size(); i++) all[wanted.length + i] = list.get(i).flag;
        for (int i = 0; i < stock.size(); i++) all[wanted.length + list.size() + i] = stock.get(i);
        sellers = list;
        wanted = all;
        ui.post(new Runnable() { @Override public void run() { panel.items = list; loot(""); } });
    }
    private void loot(String words) { panel.lootState = words; if (panel.tab == ThorPanel.MAP && !panel.dim && view != null) redraw(); }

    private void read() {
        long now = SystemClock.uptimeMillis();
        int t = ticks++;
        if (t % 5 == 0 && data.base == 0 && data.findBase(logs, born)) { note("second screen: status on"); ui.postDelayed(kept, 5000); }
        ThorData.Status s = data.status();
        ThorData.Place raw = s == null || s.hp <= 0 ? null : data.place(now), p = join.feed(raw);
        String say = null;
        boolean changed = s == null ? status != null : !s.same(status);
        synchronized (store) {
            if (s == null) store.away();
            else {
                if (raw != null) { java.util.Set<Integer> f = panel.flags; store.thief = (raw.area / 100 == 1000 || p != null && p.area == 60 && p.x > 9950 && p.x < 10330 && p.z > 9690 && p.z < 10130) && (f == null || !f.contains(10000800)); }
                int e = store.runes(s.hp, s.runes, p != null ? p : place);
                if (e == 1) {
                    int lost = store.num("dropped", 0);
                    ThorData.Place at = p != null ? p : place;
                    store.clearDeath();
                    if (at != null && lost > 0) store.pin(at.area, ThorStore.PIN_DEATH, at.x, at.z, "Dropped runes: " + ThorPanel.commas(lost));
                    say = lost > 0 ? "You dropped " + ThorPanel.commas(lost) + " runes" : null;
                } else if (e == 2) { store.clearDeath(); say = "Your runes are back"; }
                changed |= e != 0;
            }
            if (p != null) {
                if (headArea != p.area) { headArea = p.area; lastX = p.x; lastZ = p.z; moved = false; }
                double d = Math.hypot(p.x - lastX, p.z - lastZ);
                if (d > 1.2) { if (d < 60) { heading = (float) Math.atan2(p.x - lastX, p.z - lastZ); moved = true; } lastX = p.x; lastZ = p.z; }
                changed |= store.walk(p) || place == null || Math.abs(p.x - place.x) + Math.abs(p.z - place.z) > 0.2f || p.area != place.area;
            } else changed |= place != null;
        }
        if (s != null && t % 5 == 2) {
            int[] q = data.slots(now); HashMap<Integer, Integer> c = data.counts(now);
            if (q != null && !java.util.Arrays.equals(q, slots)) { slots = q; changed = true; }
            if (c != null && !c.equals(counts)) { counts = c; changed = true; }
        }
        if (s != null && slots != null) {   // what is in hand changes with every press of an arrow: each time
            if (gear == null) {
                gear = new ThorGear(memory); String at = store.get("item-at", "");   // learned in an earlier run
String[] q = at.split(","); if (q.length == 3) try { gear.pick = Integer.parseInt(q[0]); gear.plus = Integer.parseInt(q[2]); gear.spot = Integer.parseInt(q[1]); gear.learned = true; } catch (NumberFormatException e) { gear.spot = -1; }
            }
            gear.base = data.base; list = data.listAt();
            ThorGear.Now n = gear.now(slots, list);
            if (n != null && p != null && !ThorPanel.rides(p.block)) n.noHorse = true;
            if (n != null) { String l = gear.limitsState(); if (!l.equals(panel.limits)) { panel.limits = l; changed = true; } if (!gear.spirits.equals(panel.spirits)) { panel.spirits = gear.spirits; if (panel.tab == ThorPanel.SETTINGS) ui.post(paint); } }
            if (n != null && !n.equals(inHand)) { inHand = n; changed = true; }
            if (gear.learned && store.get("item-at", "").isEmpty()) { store.put("item-at", gear.pick + "," + gear.spot + "," + gear.plus); note("second screen: learned: " + gear.where()); }
            if (!gear.problem.equals(gearWas) && t > 25) {
                panel.gearWords = gear.problem.isEmpty() ? null : gear.brief(slots, list);
                gearWas = gear.problem; note("second screen: in hand: " + gear.where());
                panel.gearState = gearWas.isEmpty() ? "Quick slots on" : "Quick slots, not found:" + gearWas; changed = true;
                if (!gearWas.isEmpty()) try (java.io.FileWriter w = new java.io.FileWriter(new File(store.dir, "slots-report.txt"))) { w.write(gear.report(slots, list)); } catch (IOException e) { note("second screen: " + e); }
            }
        }
        if (s != null && t % 10 == 4) {
            HashSet<Integer> f = data.flags(wanted, now);
            if (f != null && !f.equals(flags)) {
                if (flags != null && p != null) {
                    int fresh = 0; for (Integer x : f) if (!flags.contains(x) && marked(x)) fresh++;
                    if (fresh > 0 && fresh <= 3) for (Integer x : f) if (!flags.contains(x) && marked(x)) {   // more at once is another character's save
                        boolean g = graces.contains(x);
                        String name = g ? "Grace" : store.bossNames.get(x);
                        store.pin(p.area, g ? ThorStore.PIN_GRACE : ThorStore.PIN_BOSS, p.x, p.z, name);
                        say = g ? "New grace on your map" : "Beaten: " + name;
                    }
                }
                flags = f; changed = true;
                bought(f);
            }
            ThorStore.Lead l = store.lead;
            if (f != null && l != null && l.flag != 0 && f.contains(l.flag) && store.following() == null) { store.lead(null); changed = true; }   // done: nothing to lead to
        }
        if (s != null && t % 50 == 7 && store.play(data.character())) ui.post(paint);
        if (t % 5 == 3) try { folk.base = data.base; folk.size = data.size; folk.look(raw, p, now); store.seen(folk.sure() ? folk.near : null, folk.names.values(), p); if (panel.tab == ThorPanel.STATS) ui.post(paint);
            if (t % 150 == 3 && t > 300) try (java.io.FileWriter w = new java.io.FileWriter(new File(store.dir, "people-report.txt"))) { w.write(folk.report()); } catch (IOException e) { /* only for looking into */ }
        } catch (RuntimeException e) { folk.state = "Error: " + e; store.seen(null, folk.names.values(), p); }
        if (s != null && t % 5 == 3) synchronized (store) { String who = store.passing(p); if (who != null && say == null) say = who; changed |= who != null || store.turned; String next = store.along(p, flags); if (next != null) { say = say == null ? next : say + ". " + next; changed = true; if (panel.tab == ThorPanel.QUESTS) ui.post(paint); } }
        if (s != null && t % 50 == 12) {
            HashSet<String> b = data.bag(now);
            if (b != null && store.found(data.character(), b)) ui.post(paint);
        }
        fx(s != null && p != null, now);
        status = s; place = p;
        if (t % 50 == 49) saver.run();
        if (s != null && ++seen == 100) ThorDriver.good(game);   // twenty seconds in the world: this driver works
        boolean slow = t % 5 == 0;
        if (open && (changed || slow || say != null || speed.running() || cool.running())) ui.post(new Update(s, p, flags, slots, inHand, counts, heading, moved, say, slow ? sample() : null, slow, changed));
    }

    private final class Update implements Runnable {
        final ThorData.Status s; final ThorData.Place p; final HashSet<Integer> f; final int[] q; final ThorGear.Now g; final HashMap<Integer, Integer> c; final float h; final boolean m, slow, changed; final String say; final ThorStats.Now n;
        Update(ThorData.Status s, ThorData.Place p, HashSet<Integer> f, int[] q, ThorGear.Now g, HashMap<Integer, Integer> c, float h, boolean m, String say, ThorStats.Now n, boolean slow, boolean changed) {
            this.n = n; this.g = g;
            this.s = s; this.p = p; this.f = f; this.q = q; this.c = c; this.h = h; this.m = m; this.say = say; this.slow = slow; this.changed = changed;
        }
        @Override public void run() { try { update(); } catch (RuntimeException e) { fault("update", e); } }
        private void update() {
            if (window == null || game == null) return;
            boolean marks = f != panel.flags;
            panel.status = s; panel.place = p; panel.flags = f; panel.slots = q; panel.gear = g; if (c != panel.counts) panel.stock.see(c); panel.counts = c; panel.heading = h; panel.moved = m;
            long now = SystemClock.uptimeMillis();
            boolean draw = changed && (panel.tab == ThorPanel.HOME || panel.tab == ThorPanel.MAP) || marks && panel.tab == ThorPanel.QUESTS || say != null || panel.noticeUntil > 0 && now >= panel.noticeUntil;
            if (draw && now >= panel.noticeUntil) panel.noticeUntil = 0;
            if (say != null) panel.say(say, now);
            if (speed.running()) {
                float[] v = new float[6]; boolean live = false;
                try { live = Native.fps(v); } catch (UnsatisfiedLinkError e) { /* stopped below */ }
                String was = speed.status; speed.feed(now, live, v[0], v[5], p); draw |= !was.equals(speed.status) && panel.tab == ThorPanel.SETTINGS;
            }
            if (cool.running()) {
                float[] v = new float[6]; boolean live = false;
                try { live = Native.fps(v); } catch (UnsatisfiedLinkError e) { /* stopped below */ }
                String was = cool.status; Intent b = battery(); cool.feed(now, live, v[0], watts(b), b != null && b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0, p);
                draw |= !was.equals(cool.status) && panel.tab == ThorPanel.SETTINGS;
            }
            if (slow) {
                String was = shown();
                perf(n);
                draw |= !was.equals(shown());
            }
            // the map: twice a second while walking, once with cooler running; what the player touches redraws at once
            draw |= late;
            if (draw && panel.tab == ThorPanel.MAP && say == null && now - drawn < (store.on("cool-gpu", false) || smart ? 950 : 450)) { late = true; draw = false; }
            if (draw && !panel.dim) { drawn = now; late = false; view.invalidate(); }
        }
    }

    private long drawn; private boolean late;

    private static String word(boolean on) { return on ? "on" : "looking"; }

    /** What the page that is open shows of the readings: nothing on it changed, nothing is drawn */
    private String shown() {
        int t = panel.tab;
        return t == ThorPanel.STATS ? String.valueOf(seconds) : t == ThorPanel.HOME ? panel.stats.brief() + panel.session : t == ThorPanel.MAP ? panel.stats.brief()
                : t == ThorPanel.SETTINGS ? panel.perf + panel.heat + panel.check + panel.graphicsInfo + panel.graphics : "";
    }
    private int seconds;

    private void perf(ThorStats.Now n) {
        seconds++;
        panel.message = data.blocked() ? "Status is unavailable in this build" : "Status appears once you are in the world";
        panel.check = "Status " + word(panel.status != null) + "  \u00B7  Map position " + word(data.positionFound()) + "  \u00B7  Bosses and graces " + word(data.flagsFound())
                + "  \u00B7  Pouch and items " + word(data.itemsFound()) + "  \u00B7  Bag " + data.bagWords
                + "  \u00B7  Game map " + (tiles == null ? "off" : tiles.ready() ? "on" : tiles.state());
        float[] f = new float[6];
        boolean live = false;
        try { live = Native.fps(f); } catch (UnsatisfiedLinkError e) { /* the host is not loaded yet */ }
        String p = live ? Math.round(f[0]) + " fps" + (f[5] > 0 ? "   GPU " + Math.round(f[5]) + " ms" : "") : "-- fps";
        if (n.level >= 0) p += "   " + n.level + "%   " + n.battery + "\u00B0C";
        panel.perf = p;
        panel.stats.add(n, live ? f[0] : -1, live ? f[5] : -1);
        if (live) pace(f[0]);
        if (store.on("rest", false) && !panel.dim && !panel.ask && SystemClock.uptimeMillis() - touch > 60000 && !speed.running() && !cool.running()) { panel.dim = true; redraw(); }
        int chip = n.chip; double w = n.watts;
        if (chip > 0) { peak = Math.max(peak, chip); warmth = warmth == 0 ? chip : warmth * 0.98 + chip * 0.02; }
        if (w > 0) drawnWatts = drawnWatts == 0 ? w : drawnWatts * 0.95 + w * 0.05;
        panel.heat = (chip > 0 ? "Chip " + chip + "\u00B0C, lately " + Math.round(warmth) + "\u00B0C, peak " + peak + "\u00B0C" : "This device keeps its chip temperature from apps")
                + (w > 0 ? String.format(java.util.Locale.US, "  \u00B7  %.1f W", drawnWatts) : "  \u00B7  Unplug to see power use");
        long min = (SystemClock.elapsedRealtime() - begun) / 60000;
        panel.session = min / 60 + "h " + min % 60 + "m";
        if (panel.tab == ThorPanel.SETTINGS) settings();
    }

    // ---- heat ----

    private ThorCool cool; private final ThorCool.Sensors sensors = new ThorCool.Sensors(new File("/sys/class/thermal"));
    private int peak; private double warmth, drawnWatts; private long touch;

    /** A second's readings, on the data thread; those only the Stats page shows are left out while it is closed */
    private ThorStats.Now sample() {
        ThorStats.Now n = new ThorStats.Now(); Activity a = game;
        n.chip = sensors.read();
        if (a == null) return n;
        Intent b = a.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        BatteryManager m = (BatteryManager) a.getSystemService(Context.BATTERY_SERVICE);
        if (b != null) {
            n.level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / Math.max(1, b.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
            n.battery = b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10; n.plugged = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
            int volts = b.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
            if (m != null && !n.plugged) {
                n.watts = ThorCool.power(m.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW), volts);
                long left = m.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);   // microampere hours
                if (left > 100000 && left < 30000000 && volts > 0) n.hours = left / 1e6 * volts / 1e3;
            }
        }
        long wall = SystemClock.elapsedRealtime(), cpu = android.os.Process.getElapsedCpuTime();
        if (wallWas > 0 && wall - wallWas > 300 && wall - wallWas < 5000) n.busy = (cpu - cpuWas) / (float) (wall - wallWas);
        wallWas = wall; cpuWas = cpu;
        if (panel.tab != ThorPanel.STATS || panel.dim) return n;
        ActivityManager am = (ActivityManager) a.getSystemService(Context.ACTIVITY_SERVICE);
        if (am != null) { ActivityManager.MemoryInfo i = new ActivityManager.MemoryInfo(); am.getMemoryInfo(i); n.all = i.totalMem; n.used = i.totalMem - i.availMem; }
        if (tops == null) {
            int k = 0; while (k < 32 && new File("/sys/devices/system/cpu/cpu" + k).isDirectory()) k++;
            tops = new long[k]; for (int i = 0; i < k; i++) { tops[i] = whole(new File("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_max_freq")); if (tops[i] <= 0) { tops = new long[0]; break; } }
        }
        float[] c = new float[tops.length]; int heard = 0;
        for (int i = 0; i < c.length; i++) { long v = whole(new File("/sys/devices/system/cpu/cpu" + i + "/cpufreq/scaling_cur_freq")); if (v > 0) { c[i] = v / (float) tops[i]; heard++; } }
        if (heard > 0) n.cores = c;
        long hz = whole(new File("/sys/class/kgsl/kgsl-3d0/gpuclk")); if (hz > 1000000) n.gpuMhz = (int) (hz / 1000000);
        return n;
    }
    private long wallWas, cpuWas; private long[] tops;
    private static long whole(File f) { try { return Long.parseLong(ThorCool.Sensors.first(f)); } catch (NumberFormatException e) { return -1; } }

    private Intent battery() { return game.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)); }
    private double watts(Intent b) {
        BatteryManager m = (BatteryManager) game.getSystemService(Context.BATTERY_SERVICE);
        return m == null || b == null ? -1 : ThorCool.power(m.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW), b.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0));
    }
    private static String calm() {
        int n = 0; while (n < 32 && new File("/sys/devices/system/cpu/cpu" + n).isDirectory()) n++;
        long[] k = new long[n];
        try { for (int i = 0; i < n; i++) k[i] = Long.parseLong(ThorCool.Sensors.first(new File("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_max_freq"))); } catch (NumberFormatException e) { return null; }
        return ThorCool.calm(k);
    }
    private void coolKept() { for (ThorCool.Option o : cool.options) if (o.there() && store.on("cool-" + o.key, false)) coolSend(o.line(true)); }
    /** The engine places the threads there are when the value changes: a bit for a core that does not exist makes it change, for threads started since */
    private final Runnable again = new Runnable() {
        private boolean odd;
        @Override public void run() {
            if (window == null || game == null) return;
            ThorCool.Option o = cool.options[1];
            if (o.there() && store.on("cool-core", false) && !cool.running() && !speed.running()) { odd = !odd; send("env " + o.env + "=" + (Integer.parseInt(o.on) + (odd ? 256 : 0))); }
            ui.postDelayed(this, 60000);
        }
    };
    @Override public void coolSend(String line) {
        if (!line.startsWith("env THOR_SMART=")) { send(line); return; }
        smart = line.endsWith("=1"); pace.reset(); send(cool.options[0].line(smart || !cool.running() && store.on("cool-gpu", false)));
    }
    private final ThorPace pace = new ThorPace(); private volatile boolean smart;
    /** A second's frame rate: the GPU is held at full speed only where that keeps frames from dropping */
    private void pace(float fps) { if (smart && panel.status != null && !speed.running() && pace.feed(fps, panel.cap)) send(cool.options[0].line(!pace.full)); }

    // ---- effects switched off ----

    private final ThorFx fx = new ThorFx(memory, new ThorFx.Host() {
        @Override public void field(int f, int i) { ThorScreen.this.field(f, i); }
        @Override public void restore() { ui.post(new Runnable() { @Override public void run() { ThorScreen.this.restore(); } }); }
    });
    private int fxWait; private long fxTried;
    @Override public void effect(int i) { ThorFx.Effect e = fx.effects[i]; boolean off = !store.on("fx-" + e.key, false); store.put("fx-" + e.key, off ? 1 : 0); fx.want(e, off); redraw(); }
    /** The choices of an earlier run; let go when the game ended twice right after they were made */
    private void fxStart() {
        boolean bad = store.num("fx-tries", 0) >= 2; if (bad) store.put("fx-tries", 0);
        for (ThorFx.Effect e : fx.effects) { if (bad) { store.put("fx-" + e.key, 0); e.state = "Turned off by itself: the game closed right after"; } e.want = store.on("fx-" + e.key, false); }
        panel.fx = fx;
    }
    private void fx(boolean world, long now) {
        if (!world || speed.running() || cool.running()) { if (!fx.busy()) { fxWait = 0; return; } } else fxWait++;
        if (fxWait < 25 && !fx.busy()) return;   // five seconds in the world first
        fx.base = data.base; String s; try { s = Native.erQuality(0); } catch (UnsatisfiedLinkError e) { return; }
        boolean was = fx.busy(); fx.tick(s, now);
        if (!was && fx.busy()) { store.put("fx-tries", store.num("fx-tries", 0) + 1); fxTried = now; saver.run(); }
        else if (fxTried > 0 && !fx.busy() && now - fxTried > 15000) { fxTried = 0; store.put("fx-tries", 0); }
        if (was && !fx.busy()) for (ThorFx.Effect e : fx.effects) if (!e.want && store.on("fx-" + e.key, false)) store.put("fx-" + e.key, 0);
    }
    @Override public void cool(int i) { ThorCool.Option o = cool.options[i]; set(o, !store.on("cool-" + o.key, false)); }
    @Override public void coolFirst(int answer) { store.put("cool-asked", 1); for (ThorCool.Option o : cool.options) if (ThorCool.chosen(o, answer)) set(o, true); }
    private void set(ThorCool.Option c, boolean on) {
        store.put("cool-" + c.key, on ? 1 : 0); coolSend(c.line(on));
        if (on && c.key.equals("gpu") && store.on("cool-smart", false)) set(cool.options[3], false);
        if (on && c.key.equals("smart") && store.on("cool-gpu", false)) { store.put("cool-gpu", 0); coolSend(c.line(true)); }
        if (on && (c.key.equals("gpu") || c.key.equals("smart")) && store.on("speed-clock", false)) { store.put("speed-clock", 0); for (ThorSpeed.Option o : speed.options) if (o.key.equals("clock")) send(o.send(false)); }   // the opposite wish
    }
    @Override public void coolTest() {
        if (panel.place == null) { cool.status = "Load your character first, then try again"; return; }
        cool.start(SystemClock.uptimeMillis());
    }
    @Override public void coolDone() {   // one not measured (the test was stopped) goes back to what the player had
        for (ThorCool.Option o : cool.options) {
            if (!o.there()) continue;
            if (o.tried) store.put("result-cool-" + o.key, o.result);
            set(o, o.tried ? o.keep : store.on("cool-" + o.key, false));
        }
        File f = new File(store.dir, "speed-report.txt");
        try (java.io.FileWriter w = new java.io.FileWriter(f, true)) { w.write(new java.util.Date() + "  " + panel.perf + "  " + panel.heat + "  cap " + panel.cap + "\n" + cool.report + "\n"); } catch (IOException e) { note("second screen: " + e); }
    }

    // ---- settings: the same switches as the in-game panel, kept the same way ----

    private void settings() {
        panel.cap = Prefs.paceCap(game, ThorData.TITLE);
        panel.frameGenThere = Lsfg.zero(game) || Lsfg.available(game);
        panel.frameGen = Lsfg.on(game);
        String s = null;
        try { s = Native.erQuality(0); } catch (UnsatisfiedLinkError e) { /* not started */ }
        boolean ready = s != null && s.length() > 14 && s.charAt(0) != '-';
        panel.graphics = -1;
        if (ready) {
            if (s.charAt(13) == 'O') panel.graphics = 1;
            else for (int i = 0; i < 4; i++) if (i != 1 && s.startsWith(EldenGraphics.ROWS[i])) panel.graphics = i;
        }
        panel.graphicsInfo = ready ? panel.graphics < 0 ? "Custom settings from the main panel are active" : "" : "Ready once the game has loaded";
    }
    @Override public void graphics(int preset) {
        String s;
        try { s = Native.erQuality(0); } catch (UnsatisfiedLinkError e) { return; }
        if (s == null || s.length() < 15 || s.charAt(0) == '-') return;
        EldenGraphics.save(game, ThorData.TITLE, preset, null);
        Native.erQuality(preset == 0 ? 6 : preset == 1 ? 1 : preset == 2 ? 4 : 2);
        panel.graphics = preset;
    }
    @Override public void fps(int cap) {
        Prefs.fpsCap(game, ThorData.TITLE, Integer.valueOf(cap));
        try { Native.fpsLimitSet(cap); } catch (UnsatisfiedLinkError e) { return; }   // 0: the game's own 60
        panel.cap = cap;
    }
    @Override public void frameGen(boolean on) {
        Prefs.of(game).edit().putBoolean("lsfg", on).commit();
        try { Lsfg.push(game); } catch (UnsatisfiedLinkError e) { return; }
        panel.frameGen = on;
    }
    @Override public void redraw() { if (view != null) view.invalidate(); }

    // ---- speed: switches sent to the running game, and what the next start uses ----

    private ThorSpeed speed; private File ctl; private int seen;
    @Override public void send(String line) {
        try (java.io.FileWriter w = new java.io.FileWriter(ctl, true)) { w.write(line + "\n"); } catch (IOException e) { note("second screen: " + e); }
    }
    private void sendKept() { for (ThorSpeed.Option o : speed.options) if (store.on("speed-" + o.key, false)) send(o.send(true)); coolKept(); }
    private final Runnable kept = new Runnable() { @Override public void run() { if (game != null && !speed.running() && !cool.running()) sendKept(); } };

    private String indices() {   // the graphics settings in force, a digit each; null while the game does not say
        String s = null;
        try { s = Native.erQuality(0); } catch (UnsatisfiedLinkError e) { return null; }
        return s != null && s.matches("[0-4]{13}.*") ? s.substring(0, 13) : null;
    }
    @Override public void field(int field, int index) { try { Native.erQuality(10 + field * 5 + index); } catch (UnsatisfiedLinkError e) { /* not started */ } }
    @Override public void restore() {
        if (game == null) return;
        String v = EldenGraphics.read(game, ThorData.TITLE); int m = EldenGraphics.mode(v);
        try {
            if (m != EldenGraphics.CUSTOM) { Native.erQuality(m == 0 ? 6 : m == 1 ? 1 : m == 2 ? 4 : 2); return; }
            String i = EldenGraphics.indices(v);
            for (int f = 0; f < i.length(); f++) field(f, i.charAt(f) - '0');
        } catch (UnsatisfiedLinkError e) { /* not started */ }
    }
    @Override public void test(boolean costs) {
        String base = indices();
        if (panel.place == null || costs && base == null) { speed.status = "Load your character first, then try again"; return; }
        try { Native.fpsLimitSet(0); } catch (UnsatisfiedLinkError e) { return; }   // a cap would hide any gain
        speed.start(costs, base == null ? "" : base, SystemClock.uptimeMillis());
    }
    @Override public void finished(boolean costs) {
        try { Native.fpsLimitSet(panel.cap); } catch (UnsatisfiedLinkError e) { /* gone */ }
        if (!costs) for (ThorSpeed.Option o : speed.options) {
            if (o.result.isEmpty()) continue;
            store.put("result-" + o.key, o.result);
            if (o.safe) store.put("speed-" + o.key, o.gain ? 1 : 0);   // the others only when the player says so
            else if (!o.gain) store.put("speed-" + o.key, 0);
        }
        if (!costs) { for (ThorSpeed.Option o : speed.options) send(o.send(store.on("speed-" + o.key, false))); }
        File f = new File(store.dir, "speed-report.txt");
        try (java.io.FileWriter w = new java.io.FileWriter(f, true)) { w.write(new java.util.Date() + "  " + panel.perf + "  driver " + ThorDriver.name(game) + "\n" + speed.report + "\n"); } catch (IOException e) { note("second screen: " + e); }
        speed.report.setLength(0);
    }
    @Override public void option(int i) {
        ThorSpeed.Option o = speed.options[i]; boolean on = !store.on("speed-" + o.key, false);
        store.put("speed-" + o.key, on ? 1 : 0); send(o.send(on));
        if (on && o.key.equals("clock")) for (int k = 0; k < 4; k += 3) if (store.on("cool-" + cool.options[k].key, false)) { set(cool.options[k], false); send(o.send(true)); }
    }
    @Override public void lighter() {
        String base = indices();
        if (base == null) return;
        String v = ThorSpeed.lighter(base, speed.saved);
        EldenGraphics.save(game, ThorData.TITLE, EldenGraphics.CUSTOM, v);
        restore();
        speed.status = v.equals(base) ? "Nothing costs enough here to be worth lowering" : "Lowered. To undo it, pick a graphics preset on the Settings page";
    }
    private void driverState() {
        panel.driverOn = ThorDriver.chosen(game); panel.driverNow = ThorDriver.running();
        panel.threadsOn = ThorDriver.threads(game);
        panel.driverInfo = ThorDriver.failed(game) ? "Turned off by itself: the game did not get going with it" : panel.driverNow ? panel.driverOn ? "In use now" : "In use until you restart the game" : panel.driverOn ? "Starts the next time you open the game" : "Built for the Thor's chip. The first start stutters while shaders rebuild";
    }
    @Override public void driver(final boolean on) {
        panel.driverInfo = "Setting it up\u2026";
        work.post(new Runnable() { @Override public void run() {
            final String why = ThorDriver.choose(game, on);
            ui.post(new Runnable() { @Override public void run() { if (game == null) return; driverState(); if (why != null) panel.driverInfo = why; redraw(); } });
        } });
    }
    @Override public void threads(boolean on) { ThorDriver.threads(game, on); driverState(); }

    // ---- the user's own map picture: EldenThor/map.jpg, .png or .webp ----

    private static final String[] PICTURES = {"map.jpg", "map.png", "map.jpeg", "map.webp"};
    @Override public void pickImage() {
        if (panel.picture != null && panel.place != null && store.area(panel.place.area).scale == 0) { panel.startFit(); return; }
        if (panel.picture != null) { panel.picture = null; store.put("picture", 0); return; }
        work.post(loader);
    }
    private final Runnable loader = new Runnable() {
        @Override public void run() {
            Bitmap b = null; boolean any = false;
            for (String n : PICTURES) {
                File f = new File(store.dir, n);
                if (!f.isFile()) continue;
                any = true;
                BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o);
                int k = 1; while (Math.max(o.outWidth, o.outHeight) / k > 3000) k *= 2;
                o = new BitmapFactory.Options(); o.inSampleSize = k; o.inPreferredConfig = Bitmap.Config.RGB_565;
                try { b = BitmapFactory.decodeFile(f.getPath(), o); } catch (OutOfMemoryError e) { note("second screen: map picture: " + e); }
                break;
            }
            ui.post(new Loaded(b, any));
        }
    };
    private final class Loaded implements Runnable {
        final Bitmap b; final boolean any;
        Loaded(Bitmap b, boolean any) { this.b = b; this.any = any; }
        @Override public void run() {
            if (b == null) panel.say(any ? "That map picture cannot be opened" : "Put your picture at EldenThor/map.jpg first", SystemClock.uptimeMillis());
            else {
                panel.picture = b; store.put("picture", 1);
                if (panel.place != null && store.area(panel.place.area).scale == 0 && panel.tab == ThorPanel.MAP) panel.startFit();
            }
            redraw();
        }
    }

    // ---- the game's own map: tiles read and unpacked on a thread of their own, the last asked for first ----

    private ThorJoin join; private Tiles tiles;
    private File cache;
    private final class Bars implements Runnable { final ThorHudArt h; Bars(ThorHudArt h) { this.h = h; } @Override public void run() { panel.hud = h; if ((panel.tab == ThorPanel.HOME || panel.tab == ThorPanel.SETTINGS) && !panel.dim) redraw(); } }
    /** The item map's list: from the file of an earlier run, else read once from the game package and the running game. Each step is shown and written to items-report.txt */
    private final class Loot implements Runnable, ThorData.Log {
        private static final String FILE = "map-v12.tsv";
        private final File game;
        private final long begun = SystemClock.uptimeMillis();
        private java.io.FileWriter report;
        Loot(File game) { this.game = game; }
        private void say(final String s) { ui.post(new Runnable() { @Override public void run() { loot(s); } }); }
        private void report(String s) {
            note("second screen: item map: " + s);
            if (report != null) try { report.write((SystemClock.uptimeMillis() - begun) / 1000 + "s  " + s + "\n"); report.flush(); } catch (IOException e) { report = null; }
        }
        @Override public void line(String s) { say(s); report(s); }
        @Override public void run() {
            try {
                File kept = new File(store.dir, FILE);
                java.util.List<ThorItems.Item> list = kept.isFile() ? ThorItems.load(ThorStore.lines(new java.io.FileInputStream(kept))) : null;
                if (list == null || list.isEmpty()) {
                    report = new java.io.FileWriter(new File(store.dir, "items-report.txt"));
                    list = read();
                }
                if (list == null) return;
                final java.util.List<ThorItems.Item> ready = list;
                work.post(new Runnable() { @Override public void run() { listed(ready); } });
            } catch (InterruptedException e) { /* the game is going */ }
            catch (Throwable e) { report(android.util.Log.getStackTraceString(e)); say("Item map failed: see items-report.txt"); }   // nothing here may end the game
            finally { if (report != null) try { report.close(); } catch (IOException e) { /* written as far as it got */ } }
        }
        private java.util.List<ThorItems.Item> read() throws IOException, InterruptedException {
            say("Item map: waiting for your character");
            while (status == null) Thread.sleep(5000);   // in the world the game's tables are loaded
            line("Item map: listing game files");
            System.loadLibrary("er_dcx"); System.loadLibrary("thormap");
            java.util.Map<String, Object[]> msbs = new java.util.TreeMap<>(), texts = new java.util.TreeMap<>(), talks = new java.util.TreeMap<>();
            ThorItems.files(game, msbs, texts, talks);
            report(msbs.size() + " map files, " + texts.size() + " text files " + texts.keySet() + ", " + talks.size() + " talk files");
            java.util.List<ThorItems.Found> found = new java.util.ArrayList<>();
            java.util.Map<Integer, java.util.Map<Integer, float[]>> foes = new java.util.LinkedHashMap<>();
            int bad = 0, done = 0, badFoes = 0;
            java.util.Map<Integer, java.util.List<ThorFormats.Person>> folk = new java.util.LinkedHashMap<>();
            for (java.util.Map.Entry<String, Object[]> e : msbs.entrySet()) {
                if (done++ % 50 == 0) say("Item map: reading map " + done + " of " + msbs.size());
                int block = ThorItems.block(e.getKey());
                try {
                    byte[] map = bytes(e.getValue());
                    ThorItems.add(found, block, ThorFormats.treasures(map));
                    try { java.util.List<ThorFormats.Person> who = ThorFormats.people(map); if (!who.isEmpty() && !folk.containsKey(block)) folk.put(block, who); }
                    catch (IOException | RuntimeException x) { if (badFoes++ < 5) report(e.getKey() + " people: " + x); }
                    try { java.util.Map<Integer, float[]> at = ThorFormats.characters(map, store.bossNames.keySet()); if (!at.isEmpty() && !foes.containsKey(block)) foes.put(block, at); }
                    catch (IOException | RuntimeException x) { if (badFoes++ < 5) report(e.getKey() + " characters: " + x); }
                } catch (IOException | RuntimeException x) { if (bad++ < 5) report(e.getKey() + ": " + x); }
            }
            report(found.size() + " treasures, " + bad + " maps unread");
            if (found.isEmpty()) { say(msbs.isEmpty() ? "Item map: no map files in your game" : "Item map: map files could not be read"); return null; }
            line("Item map: reading item names");
            java.util.Map<Integer, java.util.Map<Integer, String>> names = new HashMap<>();
            String[] files = {"GoodsName", "WeaponName", "ProtectorName", "AccessoryName", "GemName", "PlaceName", "NpcName"};
            for (java.util.Map.Entry<String, Object[]> t : texts.entrySet()) {
                try {
                    java.util.Map<String, byte[]> in = new java.util.TreeMap<>(ThorFormats.bundle(bytes(t.getValue())));
                    for (java.util.Map.Entry<String, byte[]> f : in.entrySet()) for (int k = 0; k < files.length; k++) {
                        if (!f.getKey().startsWith(files[k])) continue;
                        java.util.Map<Integer, String> to = names.get(k + 1);
                        if (to == null) names.put(k + 1, to = new HashMap<Integer, String>());
                        ThorFormats.texts(f.getValue(), to);
                    }
                } catch (IOException | RuntimeException x) { report(t.getKey() + ": " + x); }   // those items go unnamed
            }
            line("Item map: searching memory for the game's tables");
            ThorItems.Search how = new ThorItems.Search();
            ThorItems.Tables t = ThorItems.tables("/proc/self/maps", memory, "/proc/self/pagemap",
                    (int) android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE), found, System.currentTimeMillis() + 300000, how, this);
            report("searched " + (how.scanned >> 20) + " MB of " + how.regions + " regions: names " + how.names + " times, " + how.tables + " tables" + (how.late ? ", out of time" : ""));
            report("tables: loot " + (t.lots != null) + ", graces " + (t.graces != null) + ", map points " + (t.marks != null) + ", block places " + (t.convs != null) + ", characters " + (t.npcs != null) + ", enemy loot " + (t.enemy != null) + ", shops " + (t.shops != null));
            java.util.List<ThorItems.Item> list = t.lots == null ? new java.util.ArrayList<ThorItems.Item>() : ThorItems.join(found, t.lots, names);
            report(list.size() + " items");
            java.util.Map<Integer, String> places = names.get(6);
            if (t.graces != null) ThorItems.points(list, t.graces, places, ThorItems.GRACE);
            ThorItems.bosses(list, foes, store.bossNames);
            if (t.marks != null) ThorItems.points(list, t.marks, places, ThorItems.PLACE);
            if (t.npcs != null) {
                java.util.Map<Integer, java.util.List<int[]>> shops = t.shops == null ? new HashMap<Integer, java.util.List<int[]>>() : shopsOf(talks, folk, t.shops.keySet());
                if (t.shops != null) ThorItems.price(t.shops, t.prices);
                ThorItems.people(list, folk, t.npcs, names.get(7), new HashSet<String>(store.bossNames.values()), shops, t.shops, names);
                ThorItems.drops(list, folk, t.npcs, t.enemy, t.lots, names);
                HashSet<Integer> told = new HashSet<>();   // which blocks of shop rows each merchant's script names
                for (java.util.List<ThorFormats.Person> l : folk.values()) for (ThorFormats.Person c : l) {
                    java.util.List<int[]> s = shops.get(c.talk); ThorFormats.Npc n = t.npcs.get(c.npc);
                    if (s == null || s.isEmpty() || n == null || !told.add(c.talk)) continue;
                    StringBuilder b = new StringBuilder(); for (int[] r : s) b.append(' ').append(r[0]).append('-').append(r[1]);
                    report("talk " + c.talk + " (" + (names.get(7) == null ? "?" : names.get(7).get(n.name)) + ", character " + c.npc + "):" + b);
                }
                int sellers = 0; StringBuilder none = new StringBuilder();
                for (ThorItems.Item i : list) {
                    if (i.cat != ThorItems.PERSON) continue;
                    if (!i.wares.isEmpty()) { sellers++; report(i.name + " sells " + i.wares.split(", ").length + " things"); }
                    else if (ThorItems.sells(i.name)) none.append(none.length() == 0 ? "" : ", ").append(i.name);
                }
                report((t.shops == null ? 0 : t.shops.size()) + " shop rows, " + sellers + " characters with stock" + (none.length() == 0 ? "" : "; merchants without: " + none));
            }
            if (t.convs != null) ThorItems.world(list, t.convs);
            ThorItems.pictures(list, t.pictures);
            int pictured = 0; for (ThorItems.Item i : list) if (!i.pics.isEmpty()) pictured++;
            report("picture tables " + t.pictures.size() + " of " + ThorFormats.EQUIP.length + ", " + pictured + " entries with pictures");
            int[] count = new int[ThorItems.CATS.length]; for (ThorItems.Item i : list) count[i.cat]++;
            report("listed " + java.util.Arrays.toString(count) + " of " + java.util.Arrays.toString(ThorItems.CATS) + "; bosses known " + store.bossNames.size());
            if (list.isEmpty()) { say("Item map: the game's tables were not found"); return null; }
            if (t.all()) store.write(FILE, ThorItems.save(list));   // an incomplete list is read again next time
            return list;
        }
        /** The shops opened by the talk scripts of the characters placed: script number to its shops */
        private java.util.Map<Integer, java.util.List<int[]>> shopsOf(java.util.Map<String, Object[]> talks, java.util.Map<Integer, java.util.List<ThorFormats.Person>> folk, java.util.Set<Integer> rows) {
            line("Item map: reading what merchants sell");
            HashSet<Integer> wanted = new HashSet<>();
            for (java.util.List<ThorFormats.Person> l : folk.values()) for (ThorFormats.Person c : l) if (c.talk > 0) wanted.add(c.talk);
            java.util.Map<Integer, java.util.List<int[]>> out = new HashMap<>();
            int bad = 0, shops = 0;
            for (java.util.Map.Entry<String, Object[]> f : talks.entrySet()) {
                try {
                    for (java.util.Map.Entry<String, byte[]> e : ThorFormats.bundle(bytes(f.getValue())).entrySet()) {
                        String n = e.getKey().toLowerCase(java.util.Locale.ROOT);
                        if (!n.matches("t\\d{1,9}\\.esd")) continue;
                        int id = Integer.parseInt(n.substring(1, n.length() - 4));
                        if (!wanted.contains(id) || out.containsKey(id)) continue;
                        java.util.List<int[]> s = ThorFormats.shops(e.getValue(), rows);
                        out.put(id, s); shops += s.size();
                    }
                } catch (IOException | RuntimeException x) { if (bad++ < 5) report(f.getKey() + ": " + x); }
            }
            report(out.size() + " of " + wanted.size() + " talk scripts read, " + shops + " shops in them, " + bad + " files unread");
            return out;
        }
        private byte[] bytes(Object[] file) throws IOException { return ThorMapArt.dcx(((Nup) file[0]).read((Nup.Node) file[1], -1)); }
    }

    private final class Tiles implements ThorPanel.Art, Runnable {
        private static final int KEEP = 240, WAIT = 180;
        private final File from; private final ThorMapArt art = new ThorMapArt(ThorScreen.this);
        private final java.util.LinkedHashMap<Integer, Bitmap> kept = new java.util.LinkedHashMap<>(64, 0.75f, true);
        private final HashSet<Integer> none = new HashSet<>(); private final java.util.ArrayDeque<Integer> wait = new java.util.ArrayDeque<>(); private final HashSet<Integer> asked = new HashSet<>();
        private final Handler run; private volatile int state;   // 0 reading, 1 ready, 2 not to be had
        private final Runnable draw = new Runnable() { @Override public void run() { if (panel.tab == ThorPanel.MAP && !panel.dim) redraw(); } };
        Tiles(File from) {
            this.from = from;
            HandlerThread t = new HandlerThread("thor-map", android.os.Process.THREAD_PRIORITY_BACKGROUND); t.start();
            run = new Handler(t.getLooper()); run.postDelayed(this, 8000);   // after the game's own start, which reads the same file
        }
        @Override public boolean ready() { return state == 1; }
        @Override public String state() { return state == 0 ? "Reading the game's map\u2026" : state == 2 ? art.problem : ""; }
        @Override public Bitmap tile(int key, boolean all) {
            int k = key << 1 | (all ? 1 : 0);
            synchronized (kept) {
                Bitmap b = kept.get(k);
                if (b != null || none.contains(k)) return b;
                if (asked.remove(k)) wait.remove(k);
                wait.addLast(k); asked.add(k);
                while (wait.size() > WAIT) asked.remove(wait.removeFirst());
            }
            run.removeCallbacks(this); run.post(this);
            return null;
        }
        @Override public void run() { try { work(); } catch (RuntimeException | OutOfMemoryError e) { fault("pictures", e); } }
        private void work() {
            if (state == 0) {
                try { System.loadLibrary("er_dcx"); System.loadLibrary("thormap"); art.open(from, new File(store.dir, "map-report.txt")); }
                catch (LinkageError e) { note("second screen: map art: " + e); art.problem = "The map reader could not start"; }
                state = art.ready() ? 1 : 2; ui.post(draw);
                ThorHudArt h = new ThorHudArt(ThorScreen.this);   // after the map: the first time takes a while
                ui.post(new Bars(h));   // its state is on the settings page
                for (String old : new String[] {"thor-bars.bin", "thor-bars.bin.items", "thor-bars.bin.new", "thor-bars.bin.items.new"}) new File(cache, old).delete();
                h.open(from, new File(store.dir, "art/game-art.pack"), new File(store.dir, "art/list.txt"));   // in the user's folder: it stays through new versions, and a new install
                ui.post(new Bars(h));
                return;
            }
            if (state != 1) return;
            for (int n = 0; ; n++) {
                Integer k;
                synchronized (kept) { k = wait.pollLast(); if (k != null) asked.remove(k); }
                if (k == null) break;
                ThorMapArt.Tile t = art.pick(k >> 1, (k & 1) == 1);
                int[] p = t == null ? null : art.pixels(t);
                Bitmap b = null;
                if (p != null) { int side = (int) Math.round(Math.sqrt(p.length)); b = Bitmap.createBitmap(p, side, side, Bitmap.Config.RGB_565); }
                synchronized (kept) {
                    if (b == null) none.add(k);
                    else { kept.put(k, b); if (kept.size() > KEEP) { java.util.Iterator<Integer> i = kept.keySet().iterator(); i.next(); i.remove(); } }
                }
                if (n % 12 == 11) { ui.removeCallbacks(draw); ui.post(draw); }
                SystemClock.sleep(12);   // gently: the game needs the cores and the cooling more
            }
            ui.removeCallbacks(draw); ui.post(draw);
        }
    }

    // ---- buttons ----

    /** The gamepad that plays as player 1: the buttons here press its keys, so the game sees one controller */
    private int pad() {
        try { for (int id : InputDevice.getDeviceIds()) if (Native.devicePlayer(id) == 0) return id; } catch (UnsatisfiedLinkError e) { /* not started */ }
        return -1;
    }
    private final ThorPress press = new ThorPress(); private boolean pressing; private int player = -1;
    private final ThorPress.Keys keys = new ThorPress.Keys() {
        @Override public void key(int code, boolean down) { try { Native.key(player, real(code), down); } catch (UnsatisfiedLinkError e) { /* not started */ } }
    };
    private String padMap; private int padLabels;
    /** The key that presses in the game what this place on a pad stands for (ThorPad) */
    private int real(int code) {
        if (padMap == null) {
            String m = null, l = null;
            try { m = android.system.Os.getenv("DM_PAD_MAP"); l = android.system.Os.getenv("DM_PAD_LABELLED"); } catch (RuntimeException e) { /* the settings then */ }
            try { if (m == null) m = Prefs.padMap(game, ThorData.TITLE); if (l == null) l = Prefs.xboxButtons(game, ThorData.TITLE) == 2 ? "2" : "0"; } catch (RuntimeException e) { note("second screen: buttons: " + e); }
            padMap = m == null ? "" : m; try { padLabels = l == null ? 0 : Integer.parseInt(l.trim()); } catch (NumberFormatException e) { padLabels = 0; }
            note("second screen: button map \"" + padMap + "\", labels " + padLabels);
        }
        return ThorPad.key(code, padMap, padLabels);
    }
    private final Runnable presser = new Runnable() {
        @Override public void run() {
            long wait = press.step(keys); pressing = wait >= 0;
            if (pressing) ui.postDelayed(this, wait);
            if (panel.tab == ThorPanel.HOME && !panel.dim) redraw();
        }
    };
    private void line(int act, int[] steps) {
        if (press.add(act, steps) && !pressing) { pressing = true; presser.run(); }
    }
    private void tap(int act, int code, int hold) { line(act, ThorPress.tap(code, hold)); }
    private void withTop(int act, int code) { line(act, ThorPress.with(KeyEvent.KEYCODE_BUTTON_Y, code, store.on("slowpouch", false))); }

    // ---- the quick slots on Home ----

    private static final int WHEEL = 100; private static final long AGAIN = 800;   // a second tap on an item sooner is a double tap, not a second drink
    private static final long FORCE = 500; private long touched;
    private long used; private int heldKey, turnBox, turnTo, turns;
    private static final int[] USES = {KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_A};   // the Switch's Y, X, A, B
    private static int hand(int box) { return box == ThorGear.LEFT ? KeyEvent.KEYCODE_BUTTON_L1 : KeyEvent.KEYCODE_BUTTON_R1; }
    private boolean choose(int box, int place) {
        if (picker == null) picker = new ThorGear(memory);
        picker.base = data.base; if (gear != null) { picker.pick = gear.pick; picker.spot = gear.spot; picker.plus = gear.plus; picker.learned = gear.learned; }
        if (picker.choose(box, place, panel.slots, list)) return true;
        note("second screen: not chosen: " + picker.where()); return false;
    }
    /** Which button uses what the box shows; 0: none, and why was said */
    private int button(int box, int place) {
        if (box == ThorGear.ITEM) return USES[Math.max(0, Math.min(3, store.num("usekey", 0)))];
        if (box != ThorGear.SPELL) return hand(box);
        ThorGear.Now n = panel.gear; if (n == null) return 0;
        int h = store.caster(place >= 0 ? n.spells[place] : n.id(ThorGear.SPELL), n.id(ThorGear.LEFT), n.id(ThorGear.RIGHT));
        if (h == 0) { panel.say("Hold a staff or seal to cast", SystemClock.uptimeMillis()); redraw(); return 0; }
        return hand(h);
    }
    // finding the chosen item by trying, once: a first press only wakes the game's own display when that is hidden; then five that count, with a look before and after each
    private ThorGear finder; private int tries; private int[] trySlots;
    private final Runnable down = new Runnable() { @Override public void run() { int p = pad(); if (p != -1 && press.idle()) { player = p; tap(WHEEL, KeyEvent.KEYCODE_DPAD_DOWN, 90); } } };
    private final Runnable find = new Runnable() {
        @Override public void run() {   // on the data thread
            try {
                if (finder == null || window == null) { finish(false); return; }
                int t = tries++;
                if (t == 0) { ui.post(down); work.postDelayed(this, 900); return; }
                if (t == 1) { finder.base = data.base; if (!finder.begin(trySlots)) { finish(false); return; } }
                else if (!finder.look(t % 2 == 1)) { finish(false); return; }   // odd: a press came before
                if (t == 11) { finish(finder.end(trySlots)); return; }
                if (t % 2 == 0) { ui.post(down); panel.found = t / 2; ui.post(paint); }
                work.postDelayed(this, t % 2 == 0 ? 600 : 300);
            } catch (RuntimeException e) { note("second screen: find: " + e); finish(false); }
        }
    };
    private final Runnable paint = new Runnable() { @Override public void run() { redraw(); } };
    private void finish(final boolean ok) {
        if (ok && gear != null) { gear.pick = finder.pick; gear.spot = finder.spot; gear.plus = finder.plus; gear.learned = true; }
        else if (finder != null) { note("second screen: the chosen item was not found, look " + tries + finder.problem); if (finder.seen != null) { panel.tryWords = finder.seen; for (String s : finder.seen) note("   " + s); } }
        finder = null;
        ui.post(new Runnable() { @Override public void run() { panel.finding = false; panel.say(ok ? "Found your items" : "Not found. A photo of Settings, Game data shows why", SystemClock.uptimeMillis()); redraw(); } });
    }
    @Override public void learn() {
        if (panel.finding || panel.slots == null || work == null || data.base == 0 || !press.idle()) return;
        panel.finding = true; panel.found = 0; tries = 0; trySlots = panel.slots.clone(); finder = new ThorGear(memory); work.post(find); redraw();
    }
    @Override public void use(int box, int place) {
        int p = pad(); long now = SystemClock.uptimeMillis();
        if (p == -1 || panel.finding || !press.idle() || heldKey != 0 || box == ThorGear.ITEM && now - used < AGAIN) return;
        ThorGear.Now n = panel.gear;
        if (box == ThorGear.ITEM && n != null && n.refused(place >= 0 ? n.items[place] : n.id(box)) && now - touched < FORCE) return;   // crossed out: a tap costs no time; a rest on it uses it all the same, should the mark be wrong
        player = p;
        if (box == ThorGear.LEFT || box == ThorGear.RIGHT) { next(box, place); return; }   // weapons are changed here, not swung
        boolean other = place >= 0 && (n == null || n.at[box] != place);
        if (box == ThorGear.ITEM && n != null && panel.stock.left(place >= 0 ? n.items[place] : n.id(box), panel.counts) == ThorStock.OUT) { panel.say("None left", now); redraw(); return; }
        int key = button(box, place); if (key == 0) return;
        if (other && !choose(box, place)) { panel.say("Could not pick that one", now); redraw(); return; }
        if (other && n != null) n.at[box] = place;
        if (box == ThorGear.ITEM) used = now;
        line(WHEEL + box, new int[] {0, 0, other ? 80 : 0, key, 1, 90, key, 0, 40});   // the game sees the choice first
    }
    @Override public void select(int box, int place) {
        ThorGear.Now n = panel.gear; if (n == null || n.at[box] == place) return;
        if (box == ThorGear.SPELL || box == ThorGear.ITEM) {
            if (choose(box, place)) n.at[box] = place; else panel.say("Could not pick that one", SystemClock.uptimeMillis());
            redraw(); return;
        }
        int p = pad(); if (p == -1 || !press.idle()) return;
        player = p; turnBox = box; turnTo = place; turns = 0; ui.removeCallbacks(turner); turner.run();
    }
    /** The next weapon of a hand, or the one at place. Tapped again before it is drawn: the one after */
    private void next(int box, int place) {
        ThorGear.Now n = panel.gear; int[] f = n == null || n.at[box] < 0 ? new int[0] : n.full(box);
        if (f.length < 2) { tap(WHEEL + box, box == ThorGear.LEFT ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT, 90); return; }   // one weapon: the game's own change, to the bare hand and back
        int from = turnBox == box && SystemClock.uptimeMillis() < turning ? turnTo : n.at[box], to = f[0];
        if (place >= 0) to = place; else for (int i = 0; i < f.length; i++) if (f[i] == from) to = f[(i + 1) % f.length];
        turnBox = box; turnTo = to; turns = 0; turning = SystemClock.uptimeMillis() + 1400; ui.removeCallbacks(turner); turner.run();
    }
    private long turning;
    /** Weapons change the game's own way, for the character has to draw them: one press, a look at what is in hand, another only if that was not it */
    private final Runnable turner = new Runnable() {
        @Override public void run() {
            ThorGear.Now n = panel.gear;
            if (window == null || n == null || n.at[turnBox] == turnTo || ++turns > 4) return;
            if (press.idle()) tap(WHEEL + turnBox, turnBox == ThorGear.LEFT ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT, 90);
            ui.postDelayed(this, 700);
        }
    };
    /** A finger resting on a spell holds its button: to charge */
    private int holdBox;
    private final Runnable holder = new Runnable() {
        @Override public void run() {
            if (window == null || !press.idle() || heldKey != 0 || !panel.resting(holdBox)) return;
            int p = pad(), k = p == -1 ? 0 : button(holdBox, -1); if (k == 0) return;
            player = p; panel.holding = true; heldKey = k; keys.key(k, true); redraw();
        }
    };
    @Override public void rest(int box) { holdBox = box; ui.removeCallbacks(holder); if (box == ThorGear.SPELL) ui.postDelayed(holder, 240); }
    @Override public void release() { ui.removeCallbacks(holder); if (heldKey != 0) keys.key(heldKey, false); heldKey = 0; if (panel != null) panel.holding = false; }

    @Override public void act(int what) {
        int p = pad();
        if (p == -1) { note("second screen: no gamepad is player 1 yet"); return; }
        player = p;
        switch (what) {   // ThorPanel.ACTS
            case 0: tap(what, KeyEvent.KEYCODE_BUTTON_SELECT, 120); break;
            case 1: tap(what, KeyEvent.KEYCODE_BUTTON_START, 120); break;
            case 2: tap(what, KeyEvent.KEYCODE_DPAD_DOWN, 900); break;    // held: back to the first quick item
            case 3: tap(what, KeyEvent.KEYCODE_DPAD_UP, 900); break;      // held: back to the first memorized spell
            case 4: withTop(what, KeyEvent.KEYCODE_DPAD_UP); break;
            case 5: withTop(what, KeyEvent.KEYCODE_DPAD_RIGHT); break;
            case 6: withTop(what, KeyEvent.KEYCODE_DPAD_DOWN); break;
            case 7: withTop(what, KeyEvent.KEYCODE_DPAD_LEFT); break;
            case 8: line(what, new int[] {KeyEvent.KEYCODE_DPAD_DOWN, 1, 900, KeyEvent.KEYCODE_DPAD_DOWN, 0, 110, KeyEvent.KEYCODE_BUTTON_X, 1, 120, KeyEvent.KEYCODE_BUTTON_X, 0, 70}); break;
            case 9: tap(what, KeyEvent.KEYCODE_BUTTON_X, 120); break;
            case 10: tap(what, KeyEvent.KEYCODE_DPAD_DOWN, 110); break;
            case 11: tap(what, KeyEvent.KEYCODE_DPAD_UP, 110); break;
            case 12: tap(what, KeyEvent.KEYCODE_DPAD_RIGHT, 110); break;
            case 13: tap(what, KeyEvent.KEYCODE_DPAD_LEFT, 110); break;
            case 14: withTop(what, KeyEvent.KEYCODE_BUTTON_R1); break;
            case 15: withTop(what, KeyEvent.KEYCODE_BUTTON_L1); break;
            case 16: tap(what, KeyEvent.KEYCODE_BUTTON_THUMBL, 110); break;
            case 17: tap(what, KeyEvent.KEYCODE_BUTTON_THUMBR, 110); break;
            case 18: tap(what, KeyEvent.KEYCODE_BUTTON_L2, 140); break;
            case 19: tap(what, KeyEvent.KEYCODE_BUTTON_A, 110); break;
            default: break;
        }
    }

    private final class Face extends View {
        Face(Context c) { super(c); }
        @Override protected void onSizeChanged(int w, int h, int ow, int oh) { panel.size(w, h); }
        @Override protected void onDraw(Canvas c) { int n = c.save(); try { panel.draw(c, SystemClock.uptimeMillis()); } catch (RuntimeException e) { c.restoreToCount(n); fault("draw", e); } }
        @Override public boolean onTouchEvent(MotionEvent e) { try { return touched(e); } catch (RuntimeException x) { fault("touch", x); return true; } }
        private boolean touched(MotionEvent e) {
            int a = e.getActionMasked(); touch = SystemClock.uptimeMillis(); if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_POINTER_DOWN) touched = SystemClock.uptimeMillis();
            float spread = e.getPointerCount() > 1 ? (float) Math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1)) : 0;
            if (a == MotionEvent.ACTION_DOWN) panel.touch(0, e.getX(), e.getY(), 0);
            else if (a == MotionEvent.ACTION_POINTER_DOWN && panel.also(e.getX(e.getActionIndex()), e.getY(e.getActionIndex()))) return true;   // a second thumb on another button
            else if (a == MotionEvent.ACTION_UP) panel.touch(1, e.getX(), e.getY(), 0);
            else if (a == MotionEvent.ACTION_CANCEL) panel.touch(3, e.getX(), e.getY(), 0);
            else if (a == MotionEvent.ACTION_MOVE) panel.touch(2, e.getX(), e.getY(), spread);
            return true;
        }
    }
}
