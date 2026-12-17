package local.aodwp;

import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.content.ComponentName;
import android.content.Context;
import java.lang.reflect.Method;

/** Run as root via app_process: get | set <pkg/cls> */
public class RootTool {
    public static void main(String[] a) throws Throwable {
        if (android.os.Looper.getMainLooper() == null) android.os.Looper.prepareMainLooper();
        Class<?> at = Class.forName("android.app.ActivityThread");
        Object thr = at.getMethod("systemMain").invoke(null);
        Context ctx = (Context) at.getMethod("getSystemContext").invoke(thr);
        WallpaperManager wm = WallpaperManager.getInstance(ctx);
        if (a.length > 0 && a[0].equals("set")) {
            ComponentName cn = ComponentName.unflattenFromString(a[1]);
            try {
                Method m = WallpaperManager.class.getMethod("setWallpaperComponentWithFlags", ComponentName.class, int.class);
                m.invoke(wm, cn, WallpaperManager.FLAG_SYSTEM | WallpaperManager.FLAG_LOCK);
            } catch (NoSuchMethodException e) {
                WallpaperManager.class.getMethod("setWallpaperComponent", ComponentName.class).invoke(wm, cn);
            }
            System.out.println("ok");
        } else {
            WallpaperInfo i = wm.getWallpaperInfo();
            System.out.println(i == null ? "static" : i.getComponent().flattenToString());
        }
        System.exit(0);
    }
}
