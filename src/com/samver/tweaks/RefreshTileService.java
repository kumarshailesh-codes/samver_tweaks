package com.samver.tweaks;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class RefreshTileService extends TileService {
    @Override
    public void onStartListening() {
        updateState();
    }

    @Override
    public void onClick() {
        Shell.async(() -> {
            String cur = Shell.getSetting("system", "peak_refresh_rate", "120");
            String next = cur.startsWith("120") ? "90" : (cur.startsWith("90") ? "60" : "120");
            Shell.putSetting("system", "peak_refresh_rate", next + ".0");
            Shell.putSetting("system", "min_refresh_rate", next + ".0");
            Shell.putSetting("system", "user_refresh_rate", next);
            Shell.ui(this::updateState);
        });
    }

    private void updateState() {
        Tile t = getQsTile();
        if (t == null) return;
        Shell.async(() -> {
            String cur = Shell.getSetting("system", "peak_refresh_rate", "120").replace(".0", "");
            Shell.ui(() -> {
                t.setLabel(cur + " Hz");
                t.setState("120".equals(cur) ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
                t.updateTile();
            });
        });
    }
}
