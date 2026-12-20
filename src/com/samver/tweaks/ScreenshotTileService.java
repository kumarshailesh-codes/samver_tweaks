package com.samver.tweaks;

import android.service.quicksettings.TileService;

public class ScreenshotTileService extends TileService {
    @Override
    public void onClick() {
        super.onClick();
        Shell.async(() -> Shell.run("/system/bin/cmd statusbar collapse; sleep 0.35; /system/bin/input keyevent 120", 6));
    }
}
