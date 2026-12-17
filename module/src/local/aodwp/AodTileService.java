package local.aodwp;

import android.provider.Settings;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Quick Settings tile: toggles the wallpaper on the Always-on Display (Settings.Global aodwp_enabled). */
public class AodTileService extends TileService {
    boolean isOn() { return Settings.Global.getInt(getContentResolver(), Hook.KEY_ENABLED, 1) == 1; }

    @Override public void onStartListening() { update(); }

    @Override public void onClick() {
        boolean next = !isOn();
        try {
            Settings.Global.putInt(getContentResolver(), Hook.KEY_ENABLED, next ? 1 : 0); // needs WRITE_SECURE_SETTINGS (granted via pm grant)
        } catch (SecurityException e) {
            MainActivity.su("settings put global " + Hook.KEY_ENABLED + (next ? " 1" : " 0"));
        }
        update();
    }

    void update() {
        Tile t = getQsTile();
        if (t == null) return;
        boolean on = isOn();
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.setLabel("AOD wallpaper");
        t.setSubtitle(on ? "On" : "Off");
        t.updateTile();
    }
}
