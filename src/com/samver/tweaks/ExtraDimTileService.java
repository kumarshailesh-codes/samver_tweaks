package com.samver.tweaks;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class ExtraDimTileService extends TileService {
    @Override
    public void onStartListening() {
        update();
    }

    @Override
    public void onClick() {
        Shell.async(() -> {
            boolean on = "1".equals(Shell.getSetting("secure", "reduce_bright_colors_activated", "0"));
            Shell.putSetting("secure", "reduce_bright_colors_activated", on ? "0" : "1");
            Shell.ui(this::update);
        });
    }

    private void update() {
        Tile t = getQsTile();
        if (t == null) return;
        Shell.async(() -> {
            boolean on = "1".equals(Shell.getSetting("secure", "reduce_bright_colors_activated", "0"));
            Shell.ui(() -> {
                t.setLabel(on ? "Extra Dim ON" : "Extra Dim");
                t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
                t.updateTile();
            });
        });
    }
}
