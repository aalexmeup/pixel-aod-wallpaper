package local.aodwp;

import android.app.ActivityManager;
import android.app.Application;
import android.app.WallpaperManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.content.ComponentName;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import java.lang.ref.WeakReference;
import java.util.List;

public class Hook implements IXposedHookLoadPackage {
    static final String KEY_ENABLED = "aodwp_enabled";
    static final String KEY_REVEAL_MS = "aodwp_reveal_ms";
    static final String LAUNCHER = "com.google.android.apps.nexuslauncher";
    static final String KEY_SEQ_SLEEP = "aodwp_seq_sleep";
    static final String DEF_SEQ_SLEEP = "0:action_force_lock,30:action_aod";
    static Handler handler;
    static Handler h() { if (handler == null) handler = new Handler(Looper.getMainLooper()); return handler; }
    static volatile boolean replayed;

    static volatile boolean dozing;        // AOD active and feature enabled
    static volatile boolean homeAtSleep;   // launcher was on top when the screen went off
    static volatile boolean kgShowing;
    static volatile long kgSince;
    static WeakReference<View> scrim = new WeakReference<>(null);

    static Application app() {
        try {
            return (Application) Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null);
        } catch (Throwable t) { return null; }
    }

    static boolean enabled() {
        Application a = app();
        return a == null || Settings.Global.getInt(a.getContentResolver(), KEY_ENABLED, 1) == 1;
    }

    static long revealMs() {
        Application a = app();
        return a == null ? 600 : Settings.Global.getLong(a.getContentResolver(), KEY_REVEAL_MS, 600);
    }

    @SuppressWarnings("deprecation")
    static boolean topIsHome() {
        try {
            ActivityManager am = (ActivityManager) app().getSystemService("activity");
            List<ActivityManager.RunningTaskInfo> t = am.getRunningTasks(1);
            if (t.isEmpty()) return false;
            ComponentName c = t.get(0).topActivity;
            return c != null && LAUNCHER.equals(c.getPackageName());
        } catch (Throwable e) { return false; }
    }

    /** Hide the black light-reveal scrim? Only once the keyguard has hidden whatever app/launcher was on top. */
    static boolean hideScrim() {
        return dozing && kgShowing && SystemClock.uptimeMillis() - kgSince >= revealMs();
    }

    static void scheduleRedraw() {
        View v = scrim.get();
        if (v != null) v.postInvalidate();
        h().removeCallbacks(reveal);
        if (dozing && kgShowing) {
            long wait = kgSince + revealMs() - SystemClock.uptimeMillis();
            h().postDelayed(reveal, Math.max(0, wait) + 20);
        }
    }

    /** Uncover the wallpaper and replay its lock -> AOD animation so it is actually visible. */
    static final Runnable reveal = new Runnable() {
        public void run() {
            if (!hideScrim()) return;
            View v = scrim.get();
            if (v != null) v.invalidate();
            if (replayed) return;
            replayed = true;
            Application a = app();
            String seq = a == null ? null : Settings.Global.getString(a.getContentResolver(), KEY_SEQ_SLEEP);
            runSeq(seq == null ? DEF_SEQ_SLEEP : seq);
        }
    };

    static void runSeq(String seq) {
        long t = 0;
        for (String part : seq.split(",")) {
            String[] kv = part.trim().split(":", 2);
            if (kv.length != 2) continue;
            try { t += Long.parseLong(kv[0].trim()); } catch (NumberFormatException e) { continue; }
            final String action = kv[1].trim();
            h().postDelayed(new Runnable() { public void run() { send(action); } }, t);
        }
    }

    /** Send a command to the live wallpaper using the shade window (wallpaper target while keyguard shows). */
    static void send(String action) {
        View v = scrim.get();
        IBinder tok = v == null ? null : v.getWindowToken();
        if (tok == null) { XposedBridge.log("AODWP: no shade token for " + action); return; }
        try {
            WallpaperManager.getInstance(v.getContext()).sendWallpaperCommand(tok, action, 0, 0, 0, null);
            XposedBridge.log("AODWP: sent " + action);
        } catch (Throwable t) { XposedBridge.log(t); }
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam p) throws Throwable {
        if (LAUNCHER.equals(p.packageName)) { LauncherHook.hook(p.classLoader); return; }
        if (!"com.android.systemui".equals(p.packageName)) return;
        ClassLoader cl = p.classLoader;

        // Keep FLAG_SHOW_WALLPAPER on the shade window while dozing (AOD).
        try {
            XposedHelpers.findAndHookMethod("com.android.systemui.shade.NotificationShadeWindowControllerImpl", cl,
                "applyKeyguardFlags", "com.android.systemui.shade.NotificationShadeWindowState",
                new XC_MethodHook() {
                    @Override protected void beforeHookedMethod(MethodHookParam m) {
                        Object s = m.args[0];
                        boolean d = XposedHelpers.getBooleanField(s, "dozing") && enabled();
                        boolean kg = XposedHelpers.getBooleanField(s, "keyguardShowing");
                        boolean changed = false;
                        if (d && !dozing) { homeAtSleep = topIsHome(); replayed = false; changed = true; }
                        if (kg && !kgShowing) { kgSince = SystemClock.uptimeMillis(); changed = true; }
                        if (d != dozing) { XposedBridge.log("AODWP: active=" + d + " home=" + homeAtSleep); changed = true; }
                        kgShowing = kg;
                        dozing = d;
                        if (d) XposedHelpers.setBooleanField(s, "lightRevealScrimOpaque", false);
                        if (changed) scheduleRedraw();
                    }
                });
            XposedBridge.log("AODWP: hooked applyKeyguardFlags");
        } catch (Throwable t) { XposedBridge.log("AODWP: applyKeyguardFlags hook failed"); XposedBridge.log(t); }

        // Black light-reveal scrim: draw normally while an app must be covered, skip once only the wallpaper is behind.
        try {
            XposedHelpers.findAndHookMethod("com.android.systemui.statusbar.LightRevealScrim", cl,
                "onDraw", "android.graphics.Canvas",
                new XC_MethodHook() {
                    @Override protected void beforeHookedMethod(MethodHookParam m) {
                        scrim = new WeakReference<>((View) m.thisObject);
                        if (hideScrim()) m.setResult(null);
                    }
                });
            XposedBridge.log("AODWP: hooked LightRevealScrim.onDraw");
        } catch (Throwable t) { XposedBridge.log("AODWP: LightRevealScrim hook failed"); XposedBridge.log(t); }
    }
}
