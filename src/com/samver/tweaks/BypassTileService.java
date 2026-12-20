package com.samver.tweaks;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class BypassTileService extends TileService {
    @Override
    public void onStartListening() {
        super.onStartListening();
        Shell.async(() -> {
            boolean on = PowerEngine.readBattery().bypassOn;
            Shell.ui(() -> {
                Tile t = getQsTile();
                if (t == null) return;
                t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
                t.setSubtitle(on ? "ON" : "OFF");
                t.updateTile();
            });
        });
    }

    @Override
    public void onClick() {
        super.onClick();
        Shell.async(() -> {
            boolean target = !PowerEngine.readBattery().bypassOn;
            boolean ok = PowerEngine.setBypass(target);
            final boolean now = ok ? target : !target;
            Shell.ui(() -> {
                Tile t = getQsTile();
                if (t == null) return;
                t.setState(now ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
                t.setSubtitle(now ? "ON" : "OFF");
                t.updateTile();
            });
        });
    }
}
