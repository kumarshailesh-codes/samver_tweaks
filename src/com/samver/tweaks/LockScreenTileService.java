package com.samver.tweaks;

import android.service.quicksettings.TileService;

public class LockScreenTileService extends TileService {
    @Override
    public void onClick() {
        super.onClick();
        Shell.async(() -> Shell.run("/system/bin/cmd statusbar collapse; sleep 0.15; /system/bin/input keyevent 26", 6));
    }
}
