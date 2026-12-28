package dev.nxnative.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;

/**
 * The setup that held 30 fps on an AYN Thor Max. Offered once in the launcher, before the game reads any of it: to every new install, whatever its version, and to
 * who updates to 0.30.2 only. From then on these are the player's own settings, changed where they always are.
 */
final class ThorSetup implements Application.ActivityLifecycleCallbacks {
    /** Everything lowest but shadows and lighting, one step up (EldenGraphics.FIELDS' order; C: custom) */
    static final String GRAPHICS = "C0000011000000", OUTPUT = "720", SCENE = "87.5";
    static final int FPS = 30;
    private static final String DONE = "thor_tested";
    private AlertDialog open; private Activity over; private boolean later;

    /** The one version (its code) whose updates ask too. Not to be raised with the next ones */
    static final int UPDATES = 14;

    static void install(Application a) { a.registerActivityLifecycleCallbacks(new ThorSetup()); }
    static boolean asks(boolean answered, boolean fresh, int version) { return !answered && (fresh || version == UPDATES); }
    static boolean answered(Context c) { return Prefs.of(c).getInt(DONE, 0) != 0; }

    static void answer(Context c, boolean tested) {
        String at = "@" + ThorData.TITLE;
        SharedPreferences.Editor e = Prefs.of(c).edit(); e.putInt(DONE, 1);
        if (tested) { e.putString("er_graphics" + at, GRAPHICS); e.putString("er_output" + at, OUTPUT); e.putString("er_scene" + at, SCENE); e.putInt("fps_cap" + at, FPS); }
        e.commit();
    }

    @Override public void onActivityResumed(final Activity a) {
        if (!(a instanceof MainActivity) || later || open != null) return;
        try {
            if (answered(a)) return;
            PackageInfo p = a.getPackageManager().getPackageInfo(a.getPackageName(), 0);
            boolean fresh = p.firstInstallTime == p.lastUpdateTime;   // installed and never updated
            if (!asks(false, fresh, p.versionCode)) { later = true; return; }
            AlertDialog.Builder b = new PadFocus.Builder(a);
            b.setTitle("Use the tested settings?");
            b.setMessage("These held a steady 30 fps on an AYN Thor Max:\n\n\u2022 720p, with 3D resolution at 87.5%\n\u2022 Shadows and lighting at 1, all other graphics at 0\n\u2022 30 fps cap\n\n" + (fresh ? "You can change them any time in the game's settings." : "This replaces your graphics, resolution and frame rate settings for Elden Ring. You can change them again any time. Your saves are not touched."));
            b.setPositiveButton("Use tested settings", new Answer(a, true));
            b.setNegativeButton(fresh ? "Use the defaults" : "Keep mine", new Answer(a, false));
            b.setCancelable(false);
            open = b.show(); over = a;
            open.setOnDismissListener(new DialogInterface.OnDismissListener() { @Override public void onDismiss(DialogInterface d) { open = null; over = null; } });
            open.setOnCancelListener(new DialogInterface.OnCancelListener() { @Override public void onCancel(DialogInterface d) { later = true; } });   // the pad's B: asked again the next time the app starts
        } catch (RuntimeException | PackageManager.NameNotFoundException e) { later = true; android.util.Log.w("ThorSetup", e); }
    }
    private static final class Answer implements DialogInterface.OnClickListener {
        private final Activity a; private final boolean tested;
        Answer(Activity a, boolean tested) { this.a = a; this.tested = tested; }
        @Override public void onClick(DialogInterface d, int which) { answer(a, tested); if (tested) ((MainActivity) a).refreshPerformance(); }
    }
    @Override public void onActivityDestroyed(Activity a) { if (a == over && open != null) { AlertDialog d = open; open = null; over = null; try { d.dismiss(); } catch (RuntimeException e) { /* gone with its window */ } } }
    @Override public void onActivityCreated(Activity a, Bundle b) {}
    @Override public void onActivityStarted(Activity a) {}
    @Override public void onActivityPaused(Activity a) {}
    @Override public void onActivityStopped(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
}
