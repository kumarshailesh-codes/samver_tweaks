package com.samver.tweaks;

import android.os.Handler;
import android.os.Looper;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class RecoveryTileService extends TileService {
    private boolean armed = false;
    private final Handler h = new Handler(Looper.getMainLooper());

    @Override
    public void onStartListening() {
        armed = false;
        render();
    }

    @Override
    public void onClick() {
        if (!armed) {
            armed = true;
            render();
            h.postDelayed(() -> {
                armed = false;
                render();
            }, 3500);
        } else {
            armed = false;
            Shell.async(() -> Shell.run("/system/bin/reboot recovery", 5));
        }
    }

    private void render() {
        Tile t = getQsTile();
        if (t == null) return;
        t.setLabel(armed ? "Tap again!" : "TWRP Reboot");
        t.setState(armed ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.updateTile();
    }
}
