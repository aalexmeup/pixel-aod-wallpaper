package local.aodwp;

import android.app.Activity;
import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MainActivity extends Activity {
    static final String THEME_KEY = "theme_customization_overlay_packages";
    static final String PREFIX = "com.miui.miwallpaper.";

    /** package suffix -> {display name, seed hex, theme style} */
    static String[] themeFor(String pkg) {
        String s = pkg.startsWith(PREFIX) ? pkg.substring(PREFIX.length()) : pkg;
        if (s.startsWith("mars"))         return new String[]{"Mars", "B3261E", "TONAL_SPOT"};
        if (s.startsWith("earth"))        return new String[]{"Earth", "1F5FAF", "TONAL_SPOT"};
        if (s.startsWith("saturn"))       return new String[]{"Saturn", "C39A45", "TONAL_SPOT"};
        if (s.startsWith("snowmountain")) return new String[]{"Snow Mountain", "6FA3D6", "TONAL_SPOT"};
        if (s.startsWith("geometry"))     return new String[]{"Geometry", "7E57C2", "VIBRANT"};
        if (s.startsWith("moon"))         return new String[]{"Moon", "333333", "MONOCHROMATIC"};
        return new String[]{s, null, null};
    }

    Switch aodSw, colorSw;
    RadioGroup list;
    TextView status;
    final List<ComponentName> walls = new ArrayList<>();
    final Handler ui = new Handler(Looper.getMainLooper());
    boolean updating;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        int pad = dp(20);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad * 2, pad, pad);

        TextView title = new TextView(this);
        title.setText("AOD Wallpaper");
        title.setTextSize(26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        aodSw = sw("Wallpaper on Always-on Display");
        root.addView(aodSw);
        root.addView(hint("Show the live wallpaper behind the AOD clock instead of black."));

        colorSw = sw("Match Material You colors");
        root.addView(colorSw);
        root.addView(hint("When you pick a wallpaper, also apply its color: Mars red, Earth blue, Saturn gold, Snow Mountain ice, Geometry purple, Moon grey."));

        TextView h = new TextView(this);
        h.setText("Super wallpaper");
        h.setTextSize(18);
        h.setTypeface(Typeface.DEFAULT_BOLD);
        h.setPadding(0, dp(28), 0, dp(4));
        root.addView(h);

        list = new RadioGroup(this);
        root.addView(list);

        status = new TextView(this);
        status.setPadding(0, dp(16), 0, 0);
        status.setAlpha(0.7f);
        root.addView(status);

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);

        colorSw.setChecked(getSharedPreferences("state", MODE_PRIVATE).getBoolean("match_colors", true));
        colorSw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton v, boolean on) {
                getSharedPreferences("state", MODE_PRIVATE).edit().putBoolean("match_colors", on).apply();
            }
        });
        aodSw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton v, final boolean on) {
                if (updating) return;
                bg(new Runnable() { public void run() {
                    String r = su("settings put global " + Hook.KEY_ENABLED + (on ? " 1" : " 0"));
                    say(r == null ? "AOD wallpaper " + (on ? "on" : "off") : "Error: " + r);
                }});
            }
        });
        list.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            public void onCheckedChanged(RadioGroup g, int id) {
                if (updating) return;
                final int i = id - 1000;
                if (i < 0 || i >= walls.size()) return;
                final ComponentName cn = walls.get(i);
                final boolean colors = colorSw.isChecked();
                say("Applying…");
                bg(new Runnable() { public void run() { apply(cn, colors); }});
            }
        });
    }

    @Override protected void onResume() { super.onResume(); refresh(); }

    void refresh() {
        updating = true;
        aodSw.setChecked(Settings.Global.getInt(getContentResolver(), Hook.KEY_ENABLED, 1) == 1);
        walls.clear();
        for (ResolveInfo r : getPackageManager().queryIntentServices(
                new Intent("android.service.wallpaper.WallpaperService"), PackageManager.GET_META_DATA)) {
            if (r.serviceInfo.packageName.startsWith(PREFIX))
                walls.add(new ComponentName(r.serviceInfo.packageName, r.serviceInfo.name));
        }
        Collections.sort(walls);
        list.removeAllViews();
        ComponentName cur = currentWallpaper();
        for (int i = 0; i < walls.size(); i++) {
            ComponentName cn = walls.get(i);
            String[] t = themeFor(cn.getPackageName());
            RadioButton rb = new RadioButton(this);
            rb.setId(1000 + i);
            rb.setText(t[0] + "  ·  " + variant(cn));
            rb.setTextSize(16);
            rb.setPadding(dp(8), dp(10), 0, dp(10));
            if (t[1] != null) {
                GradientDrawable dot = new GradientDrawable();
                dot.setShape(GradientDrawable.OVAL);
                dot.setColor(Color.parseColor("#" + t[1]));
                dot.setSize(dp(14), dp(14));
                rb.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, dot, null);
                rb.setCompoundDrawablePadding(dp(10));
            }
            list.addView(rb);
            if (cn.equals(cur)) list.check(1000 + i);
        }
        if (walls.isEmpty()) say("No Xiaomi super wallpapers installed.");
        updating = false;
    }

    void apply(ComponentName cn, boolean colors) {
        String err = setWallpaper(cn);
        String err2 = null;
        String[] t = themeFor(cn.getPackageName());
        if (colors && t[1] != null) {
            String theme = "{\"android.theme.customization.theme_style\":\"" + t[2] + "\","
                + "\"android.theme.customization.color_source\":\"preset\","
                + "\"android.theme.customization.seed_color_list\":[\"" + t[1] + "\"],"
                + "\"android.theme.customization.system_palette\":\"" + t[1] + "\","
                + "\"android.theme.customization.accent_color\":\"" + t[1] + "\","
                + "\"_applied_timestamp\":" + System.currentTimeMillis() + "}";
            err2 = su("settings put secure " + THEME_KEY + " '" + theme + "'");
        }
        say(err == null && err2 == null ? t[0] + " applied" + (colors && t[1] != null ? " with matching colors" : "")
                                         : "Error: " + (err != null ? err : "") + " " + (err2 != null ? err2 : ""));
    }

    String setWallpaper(ComponentName cn) {
        String apk = getApplicationInfo().sourceDir;
        return su1000("CLASSPATH=" + apk + " app_process /system/bin local.aodwp.RootTool set " + cn.flattenToString());
    }

    ComponentName currentWallpaper() {
        WallpaperInfo i = WallpaperManager.getInstance(this).getWallpaperInfo();
        return i == null ? null : i.getComponent();
    }

    String variant(ComponentName cn) {
        String c = cn.getClassName();
        c = c.substring(c.lastIndexOf('.') + 1);
        String digits = c.replaceAll("^\\D*", "");
        return digits.isEmpty() ? "Style 1" : "Style " + (Integer.parseInt(digits) + 1);
    }

    // ---- helpers ----
    Switch sw(String text) {
        Switch s = new Switch(this);
        s.setText(text);
        s.setTextSize(18);
        s.setPadding(0, dp(24), 0, dp(4));
        return s;
    }
    TextView hint(String t) { TextView v = new TextView(this); v.setText(t); v.setAlpha(0.7f); return v; }
    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    void bg(Runnable r) { new Thread(r).start(); }
    void say(final String s) { ui.post(new Runnable() { public void run() { status.setText(s); }}); }

    /** Returns null on success, else error text. */
    static String su(String cmd) { String[] r = exec(new String[]{"su", "-c", cmd}); return "0".equals(r[0]) ? null : r[1]; }
    static String su1000(String cmd) { String[] r = exec(new String[]{"su", "1000", "-c", cmd}); return "0".equals(r[0]) ? null : r[1]; }
    static String[] exec(String[] c) {
        try {
            Process p = Runtime.getRuntime().exec(c);
            String out = read(p.getInputStream()), err = read(p.getErrorStream());
            int code = p.waitFor();
            return new String[]{String.valueOf(code), err.isEmpty() ? out : err, out};
        } catch (Throwable t) { return new String[]{"-1", String.valueOf(t), ""}; }
    }
    static String read(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] buf = new byte[4096]; int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        return b.toString();
    }
}
