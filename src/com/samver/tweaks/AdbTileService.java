package com.samver.tweaks;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class AdbTileService extends TileService {
    @Override
    public void onStartListening() {
        update();
    }

    @Override
    public void onClick() {
        Shell.async(() -> {
            boolean on = "1".equals(Shell.getSetting("global", "adb_enabled", "0"));
            Shell.putSetting("global", "adb_enabled", on ? "0" : "1");
            Shell.ui(this::update);
        });
    }

    private void update() {
        Tile t = getQsTile();
        if (t == null) return;
        Shell.async(() -> {
            boolean on = "1".equals(Shell.getSetting("global", "adb_enabled", "0"));
            Shell.ui(() -> {
                t.setLabel(on ? "ADB ON" : "USB Debug");
                t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
                t.updateTile();
            });
        });
    }
}
