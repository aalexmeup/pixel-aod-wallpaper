package local.aodwp;

import android.app.Activity;
import android.app.WallpaperManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.lang.ref.WeakReference;

/**
 * Runs inside the Pixel launcher. The launcher is the wallpaper target while home is visible,
 * so it may send commands to the live wallpaper engine.
 *
 * Sequences are "delayMs:action,delayMs:action" (delays cumulative), configurable via
 * Settings.Global so they can be tuned without rebuilding.
 */
public class LauncherHook {
    static final String KEY_FX = "aodwp_fx_enabled";
    static final String KEY_SEQ_APP = "aodwp_seq_app";
    static final String KEY_SEQ_UNLOCK = "aodwp_seq_unlock";
    static final String DEF_SEQ_APP = "0:action_force_aod,30:android.wallpaper.wakingup";
    static final String DEF_SEQ_UNLOCK = "0:action_desk";
    static final String TEST_ACTION = "local.aodwp.WPCMD";

    static volatile boolean lockedSinceScreenOff;
    static WeakReference<Activity> launcher = new WeakReference<>(null);
    static boolean registered;
    static Handler handler;
    static Handler h() { if (handler == null) handler = new Handler(Looper.getMainLooper()); return handler; }

    static void hook(ClassLoader cl) {
        try {
            XposedHelpers.findAndHookMethod("com.android.launcher3.Launcher", cl, "onResume", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam m) {
                    Activity a = (Activity) m.thisObject;
                    launcher = new WeakReference<>(a);
                    register(a);
                    if (!fxEnabled(a)) { lockedSinceScreenOff = false; return; }
                    boolean unlock = lockedSinceScreenOff;
                    lockedSinceScreenOff = false;
                    String seq = Settings.Global.getString(a.getContentResolver(), unlock ? KEY_SEQ_UNLOCK : KEY_SEQ_APP);
                    if (seq == null) seq = unlock ? DEF_SEQ_UNLOCK : DEF_SEQ_APP;
                    XposedBridge.log("AODWP: launcher resume, unlock=" + unlock + " seq=" + seq);
                    run(seq);
                }
            });
            XposedBridge.log("AODWP: hooked Launcher.onResume");
        } catch (Throwable t) { XposedBridge.log("AODWP: Launcher hook failed"); XposedBridge.log(t); }
    }

    static boolean fxEnabled(Context c) {
        return Settings.Global.getInt(c.getContentResolver(), KEY_FX, 1) == 1;
    }

    static void register(Activity a) {
        if (registered) return;
        registered = true;
        Context app = a.getApplicationContext();
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        app.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { lockedSinceScreenOff = true; }
        }, f, Context.RECEIVER_NOT_EXPORTED);
        // Test hook: am broadcast -a local.aodwp.WPCMD --es seq "0:action_force_aod,30:action_desk" (root/shell only)
        app.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                String s = i.getStringExtra("seq");
                if (s != null) run(s);
            }
        }, new IntentFilter(TEST_ACTION), "android.permission.DUMP", null, Context.RECEIVER_EXPORTED);
    }

    static void run(String seq) {
        long t = 0;
        for (String part : seq.split(",")) {
            String[] kv = part.trim().split(":", 2);
            if (kv.length != 2) continue;
            try { t += Long.parseLong(kv[0].trim()); } catch (NumberFormatException e) { continue; }
            final String action = kv[1].trim();
            h().postDelayed(new Runnable() { public void run() { send(action); } }, t);
        }
    }

    static void send(String action) {
        Activity a = launcher.get();
        if (a == null) return;
        IBinder tok = a.getWindow().getDecorView().getWindowToken();
        if (tok == null) { XposedBridge.log("AODWP: no window token for " + action); return; }
        try {
            WallpaperManager.getInstance(a).sendWallpaperCommand(tok, action, 0, 0, 0, null);
        } catch (Throwable t) { XposedBridge.log(t); }
    }
}
