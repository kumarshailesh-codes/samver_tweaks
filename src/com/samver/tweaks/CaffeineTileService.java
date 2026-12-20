package com.samver.tweaks;

import android.os.PowerManager;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class CaffeineTileService extends TileService {
    private static PowerManager.WakeLock sLock;
    private static boolean sOn = false;

    @Override
    public void onStartListening() {
        syncTile();
    }

    @Override
    public void onClick() {
        PowerManager pm = getSystemService(PowerManager.class);
        if (pm == null) return;
        if (!sOn) {
            if (sLock == null) {
                sLock = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ON_AFTER_RELEASE, "samver:caffeine");
            }
            if (!sLock.isHeld()) sLock.acquire(60 * 60 * 1000L);
            sOn = true;
        } else {
            if (sLock != null && sLock.isHeld()) sLock.release();
            sOn = false;
        }
        syncTile();
    }

    private void syncTile() {
        Tile t = getQsTile();
        if (t == null) return;
        t.setLabel(sOn ? "Awake ON" : "Caffeine");
        t.setState(sOn ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.updateTile();
    }
}
