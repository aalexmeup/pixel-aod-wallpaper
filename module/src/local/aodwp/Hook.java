package local.aodwp;

import android.app.Application;
import android.provider.Settings;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class Hook implements IXposedHookLoadPackage {
    static final String KEY_ENABLED = "aodwp_enabled";
    static volatile boolean dozing;

    static boolean enabled() {
        try {
            Application app = (Application) Class.forName("android.app.ActivityThread")
                .getMethod("currentApplication").invoke(null);
            return app == null || Settings.Global.getInt(app.getContentResolver(), KEY_ENABLED, 1) == 1;
        } catch (Throwable t) { return true; }
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam p) throws Throwable {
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
                        if (d != dozing) XposedBridge.log("AODWP: active=" + d);
                        dozing = d;
                        if (d) XposedHelpers.setBooleanField(s, "lightRevealScrimOpaque", false);
                    }
                });
            XposedBridge.log("AODWP: hooked applyKeyguardFlags");
        } catch (Throwable t) { XposedBridge.log("AODWP: applyKeyguardFlags hook failed"); XposedBridge.log(t); }

        // Don't paint the black light-reveal scrim while on AOD.
        try {
            XposedHelpers.findAndHookMethod("com.android.systemui.statusbar.LightRevealScrim", cl,
                "onDraw", "android.graphics.Canvas",
                new XC_MethodHook() {
                    @Override protected void beforeHookedMethod(MethodHookParam m) {
                        if (dozing) m.setResult(null);
                    }
                });
            XposedBridge.log("AODWP: hooked LightRevealScrim.onDraw");
        } catch (Throwable t) { XposedBridge.log("AODWP: LightRevealScrim hook failed"); XposedBridge.log(t); }
    }
}
