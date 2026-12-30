package dev.nxnative.android;

import java.util.Locale;

/**
 * Cooler running, measured: switches that should save power, each tried on top of those before it that helped. The player stands still while one is off, on, on, off (heat and
 * weather cancel out) and the battery's own reading says what each part drew. No Android classes: ThorScreen feeds it and sends what it asks.
 */
final class ThorCool {
    static final class Option {
        final String key, name, note, env; String on, off, result = ""; boolean keep, tried; double saved;
        Option(String key, String env, String on, String off, String name, String note) { this.key = key; this.env = env; this.on = on; this.off = off; this.name = name; this.note = note; }
        boolean there() { return on != null; }
        String line(boolean yes) { return "env " + env + "=" + (yes ? on : off); }   // without a value: the engine's own default again
    }
    interface Host { void coolSend(String line); void coolDone(); }

    final Option[] options = {
        new Option("gpu", "DM_VK_GPU_FLOOR", "0", "", "Let the GPU slow down", "It picks its own speed. 30 fps can dip to 29 now and then"),
        new Option("core", "DM_VK_AFF_ALL", null, "255", "Stay off the hottest CPU core", "Uses the other cores, which need less power"),
        new Option("wait", "DM_VK_ENC_SPIN", "20", "", "Rest sooner between jobs", "A graphics thread sleeps instead of idling awake"),
        new Option("smart", "THOR_SMART", "1", "", "Smart GPU speed", "Slows down like the first one, but speeds up when frames drop")};   // ThorPace, not the engine
    private Option option(String key) { for (Option o : options) if (o.key.equals(key)) return o; return null; }

    /** The first start's answer: 1 those that held a steady 30 on a Thor Max, 2 all, with the GPU one, which was cooler still but dipped now and then */
    static boolean chosen(Option o, int answer) { return o.there() && !o.key.equals("smart") && (answer == 2 || answer == 1 && !o.key.equals("gpu")); }

    static final long SETTLE = 8000, READ = 17000;
    private final Host host;
    String status = ""; final StringBuilder report = new StringBuilder();
    private int at, step = -1, n, frames; private long since; private double watts, fps, x, z; private boolean placed;
    private final double[] w = new double[4], f = new double[4];

    ThorCool(Host host) { this.host = host; }
    boolean running() { return step >= 0; }
    private static boolean on(int step) { return step == 1 || step == 2; }

    void start(long now) {
        placed = false; clear(); report.setLength(0); report.append("cooler running\n"); at = -1;
        for (Option o : options) { o.keep = o.tried = false; if (o.there()) host.coolSend(o.line(false)); }
        next(now);
    }
    private void next(long now) {
        do at++; while (at < options.length && !options[at].there());
        step = at < options.length ? 0 : -1; since = now;
        if (step == 0 && options[at].key.equals("smart")) host.coolSend(option("gpu").line(false));   // measured against full speed, as the first was
    }
    private void clear() { watts = fps = 0; n = frames = 0; }
    void stop(String why) {
        if (step < 0) return;
        step = -1; status = why; report.append("stopped: ").append(why).append('\n');
        host.coolDone();
    }

    /** One reading; watts below 0: the battery gave none */
    void feed(long now, boolean live, float rate, double power, boolean plugged, ThorData.Place p) {
        if (step < 0) return;
        if (plugged) { stop("Stopped: unplug the charger first, it hides what the game draws"); return; }
        if (!live || p == null) { stop("Stopped: the game was not running. Load your character and try again"); return; }
        if (!placed) { placed = true; x = p.x; z = p.z; }
        if (Math.hypot(p.x - x, p.z - z) > 2.5) { stop("Stopped: you moved. Stand still in a safe spot and try again"); return; }
        long t = now - since;
        int more = 0; for (int i = at + 1; i < options.length; i++) if (options[i].there()) more++;
        int left = (int) Math.max(0, ((4 - step + 4 * more) * (SETTLE + READ) - t) / 1000);
        status = "Measuring: " + options[at].name.toLowerCase(Locale.ROOT).replace("gpu", "GPU").replace("cpu", "CPU") + ". Stand still, about " + left / 60 + "m " + left % 60 + "s left";
        if (t < SETTLE) return;
        if (power > 0) { watts += power; n++; }
        if (rate > 1) { fps += rate; frames++; }
        if (t < SETTLE + READ) return;
        if (n == 0 || frames == 0) { stop(n == 0 ? "Stopped: this device does not say what the battery gives" : "Stopped: the game gave no frame times"); return; }
        w[step] = watts / n; f[step] = fps / frames;
        report.append(String.format(Locale.ROOT, "%s %s %.2f W %.1f fps%n", options[at].key, on(step) ? "on" : "off", w[step], f[step]));
        clear(); since = now; step++;
        Option o = options[at];
        if (step < 4) { host.coolSend(o.line(on(step))); return; }
        double a = (w[0] + w[3]) / 2, b = (w[1] + w[2]) / 2, fa = (f[0] + f[3]) / 2, fb = (f[1] + f[2]) / 2;
        boolean less = w[1] < w[0] * 0.99 && w[2] < w[3] * 0.99 && b < a * 0.98, slow = fb < fa * 0.97;
        o.result = String.format(Locale.US, "%s: %.1f W, was %.1f W. %.0f fps, was %.0f fps", !less ? "No clear saving" : slow ? "Saves power but slows the game" : "Saves power", b, a, fb, fa);
        o.keep = less && !slow; o.tried = true; o.saved = a - b;
        if (o.key.equals("smart")) { Option g = option("gpu"); if (o.keep && g.keep && o.saved < g.saved * 0.5) o.keep = false; if (o.keep) g.keep = false; }   // one of the two: the one that holds the frame rate, unless it saves much less
        report.append(o.key).append(": ").append(o.result).append('\n');
        if (o.keep) host.coolSend(o.line(true)); else if (o.key.equals("smart") && option("gpu").keep) host.coolSend(option("gpu").line(true));
        next(now);
        if (step >= 0) return;
        int kept = 0; for (Option x : options) if (x.keep) kept++;
        status = kept == 0 ? "Done. Nothing saved enough to keep" : "Done. What saved power is on now";
        host.coolDone();
    }

    /** The cores but the fastest, as the engine takes them (a decimal mask); null unless one or two cores are clocked above all others */
    static String calm(long[] khz) {
        long top = 0, next = 0; for (long k : khz) top = Math.max(top, k);
        int mask = 0, fast = 0;
        for (int i = 0; i < khz.length; i++) if (khz[i] == top) fast++; else { mask |= 1 << i; next = Math.max(next, khz[i]); }
        return khz.length >= 6 && khz.length <= 8 && fast <= 2 && next > 0 && top > next * 1.05 ? String.valueOf(mask) : null;
    }

    /** Battery current as Android gives it (microamperes; milliamperes on some devices; either sign) and millivolts, in watts; -1: no reading */
    static double power(long current, int millivolts) {
        if (current == Long.MIN_VALUE || current == Integer.MIN_VALUE || current == 0 || millivolts <= 0) return -1;
        double a = Math.abs((double) current); a /= a < 20000 ? 1e3 : 1e6;
        double w = a * millivolts / 1e3;
        return w > 0.3 && w < 60 ? w : -1;
    }

    /** The chip's hottest CPU or GPU sensor in degrees; -1 where the system does not let apps read them */
    static final class Sensors {
        private final java.util.List<java.io.File> files = new java.util.ArrayList<>(); private boolean looked;
        private final java.io.File root;
        Sensors(java.io.File root) { this.root = root; }
        static String first(java.io.File f) {
            try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(f))) { String s = r.readLine(); return s == null ? "" : s.trim(); }
            catch (java.io.IOException | RuntimeException e) { return ""; }
        }
        private static int degrees(java.io.File f) {
            try { int v = Integer.parseInt(first(f)); if (v > 1000) v /= 1000; return v > 15 && v < 126 ? v : -1; } catch (NumberFormatException e) { return -1; }
        }
        int read() {
            if (!looked) {
                looked = true;
                java.io.File[] d = root.listFiles();
                if (d != null) for (java.io.File z : d) {
                    if (!z.getName().startsWith("thermal_zone")) continue;
                    String t = first(new java.io.File(z, "type")).toLowerCase(Locale.ROOT);
                    java.io.File v = new java.io.File(z, "temp");
                    if ((t.startsWith("cpu") || t.startsWith("gpu")) && !t.contains("step") && degrees(v) > 0) files.add(v);
                }
            }
            int top = -1; for (java.io.File f : files) top = Math.max(top, degrees(f));
            return top;
        }
    }
}
