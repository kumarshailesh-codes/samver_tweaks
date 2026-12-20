package com.samver.tweaks;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class DnsTileService extends TileService {
    @Override
    public void onStartListening() {
        update();
    }

    @Override
    public void onClick() {
        Shell.async(() -> {
            String mode = Shell.getSetting("global", "private_dns_mode", "opportunistic");
            if ("hostname".equals(mode)) {
                Shell.putSetting("global", "private_dns_mode", "opportunistic");
            } else {
                Shell.putSetting("global", "private_dns_specifier", "dns.adguard.com");
                Shell.putSetting("global", "private_dns_mode", "hostname");
            }
            Shell.ui(this::update);
        });
    }

    private void update() {
        Tile t = getQsTile();
        if (t == null) return;
        Shell.async(() -> {
            String mode = Shell.getSetting("global", "private_dns_mode", "opportunistic");
            String host = Shell.getSetting("global", "private_dns_specifier", "");
            boolean active = "hostname".equals(mode) && host.contains("adguard");
            Shell.ui(() -> {
                t.setLabel(active ? "AdGuard ON" : "AdGuard DNS");
                t.setState(active ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
                t.updateTile();
            });
        });
    }
}
