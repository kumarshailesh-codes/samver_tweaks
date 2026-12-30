package com.samver.tweaks;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class HeadsUpTileService extends TileService {
    @Override
    public void onStartListening() {
        update();
    }

    @Override
    public void onClick() {
        Shell.async(() -> {
            boolean on = "1".equals(Shell.getSetting("global", "heads_up_notifications_enabled", "1"));
            Shell.putSetting("global", "heads_up_notifications_enabled", on ? "0" : "1");
            Shell.ui(this::update);
        });
    }

    private void update() {
        Tile t = getQsTile();
        if (t == null) return;
        Shell.async(() -> {
            boolean on = "1".equals(Shell.getSetting("global", "heads_up_notifications_enabled", "1"));
            Shell.ui(() -> {
                t.setLabel(on ? "Heads-Up ON" : "Heads-Up OFF");
                t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
                t.updateTile();
            });
        });
    }
}
