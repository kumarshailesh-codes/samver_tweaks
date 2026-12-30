package com.samver.tweaks;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class OverlayRepo {
    public static final String[] CATEGORIES = {
            "Battery", "Signal", "Wi-Fi", "Navbar", "Volume", "VoLTE", "VoWiFi"
    };

    private static final Map<String, String[]> CURATED = new LinkedHashMap<>();
    static {
        CURATED.put("com.android.systemui.battery.ios", new String[]{"Battery", "iOS"});
        CURATED.put("com.android.systemui.BatIosOutlin", new String[]{"Battery", "iOS Outline"});
        CURATED.put("com.android.systemui.battery.circle", new String[]{"Battery", "Circle"});
        CURATED.put("com.android.systemui.battery.pill", new String[]{"Battery", "Pill"});
        CURATED.put("com.android.systemui.battery.neko", new String[]{"Battery", "Neko"});
        CURATED.put("com.android.systemui.battery.realme", new String[]{"Battery", "Realme UI"});
        CURATED.put("com.android.systemui.battery.clux", new String[]{"Battery", "Clux"});
        CURATED.put("com.android.systemui.battery.interbox", new String[]{"Battery", "Interbox"});
        CURATED.put("com.android.systemui.battery.portrait", new String[]{"Battery", "Portrait"});
        CURATED.put("com.android.systemui.battery.rbox", new String[]{"Battery", "RBox"});
        CURATED.put("com.android.systemui.BatGemoy", new String[]{"Battery", "Gemoy"});
        CURATED.put("com.android.systemui.Fakebudy", new String[]{"Battery", "Fakebudy"});

        CURATED.put("com.android.systemui.signal.ios", new String[]{"Signal", "iOS"});
        CURATED.put("com.android.systemui.signal.ios2", new String[]{"Signal", "iOS v2"});
        CURATED.put("com.android.systemui.signal.realme", new String[]{"Signal", "Realme UI"});
        CURATED.put("com.android.systemui.signal.huawei", new String[]{"Signal", "Huawei"});
        CURATED.put("com.android.systemui.signal.xperia", new String[]{"Signal", "Xperia"});
        CURATED.put("com.android.systemui.signal.acherus", new String[]{"Signal", "Acherus"});
        CURATED.put("com.android.systemui.signal.bars", new String[]{"Signal", "Bars"});
        CURATED.put("com.android.systemui.signal.dora", new String[]{"Signal", "Dora"});
        CURATED.put("com.android.systemui.signal.inside", new String[]{"Signal", "Inside"});
        CURATED.put("com.android.systemui.signal.outline", new String[]{"Signal", "Outline"});
        CURATED.put("com.android.systemui.signal.pavlova", new String[]{"Signal", "Pavlova"});
        CURATED.put("com.android.systemui.signal.pill", new String[]{"Signal", "Pill"});
        CURATED.put("com.android.systemui.signal.round", new String[]{"Signal", "Round"});
        CURATED.put("com.android.systemui.signal.sneaky", new String[]{"Signal", "Sneaky"});
        CURATED.put("com.android.systemui.signal.stroke", new String[]{"Signal", "Stroke"});
        CURATED.put("com.android.systemui.signal.zigzag", new String[]{"Signal", "ZigZag"});
        CURATED.put("com.crdroid.systemui.signal.wavy", new String[]{"Signal", "Wavy"});
        CURATED.put("com.custom.systemui.signalbar_circle", new String[]{"Signal", "Circle"});
        CURATED.put("com.android.systemui.signalbar_r", new String[]{"Signal", "Reborn R"});

        CURATED.put("com.android.systemui.wifi.ios2", new String[]{"Wi-Fi", "iOS"});
        CURATED.put("com.android.systemui.wifi.realme", new String[]{"Wi-Fi", "Realme UI"});
        CURATED.put("com.android.systemui.wifi.xperia", new String[]{"Wi-Fi", "Xperia"});
        CURATED.put("com.android.systemui.wifi.acherus", new String[]{"Wi-Fi", "Acherus"});
        CURATED.put("com.android.systemui.wifi.dora", new String[]{"Wi-Fi", "Dora"});
        CURATED.put("com.android.systemui.wifi.inside", new String[]{"Wi-Fi", "Inside"});
        CURATED.put("com.android.systemui.wifi.outline", new String[]{"Wi-Fi", "Outline"});
        CURATED.put("com.android.systemui.wifi.round", new String[]{"Wi-Fi", "Round"});
        CURATED.put("com.android.systemui.wifi.sneaky", new String[]{"Wi-Fi", "Sneaky"});
        CURATED.put("com.android.systemui.wifi.stroke", new String[]{"Wi-Fi", "Stroke"});
        CURATED.put("com.android.systemui.wifi.wavy", new String[]{"Wi-Fi", "Wavy"});
        CURATED.put("com.android.systemui.wifi.weed", new String[]{"Wi-Fi", "Weed"});
        CURATED.put("com.android.systemui.wifi.zigzag", new String[]{"Wi-Fi", "ZigZag"});
        CURATED.put("com.android.systemui.wifibar_r", new String[]{"Wi-Fi", "Reborn R"});

        CURATED.put("com.android.system.navbar.oneui", new String[]{"Navbar", "One UI"});
        CURATED.put("com.android.system.navbar.oneplus", new String[]{"Navbar", "OnePlus"});
        CURATED.put("com.android.system.navbar.sammy", new String[]{"Navbar", "Sammy"});
        CURATED.put("com.android.system.navbar.moto", new String[]{"Navbar", "Moto"});
        CURATED.put("com.android.system.navbar.nexus", new String[]{"Navbar", "Nexus"});
        CURATED.put("com.android.system.navbar.dora", new String[]{"Navbar", "Dora"});
        CURATED.put("com.android.system.navbar.tecno", new String[]{"Navbar", "Tecno"});
        CURATED.put("com.android.system.navbar.android", new String[]{"Navbar", "Android"});
        CURATED.put("com.android.system.navbar.old", new String[]{"Navbar", "Classic"});
        CURATED.put("com.android.systemui.navbar.asus", new String[]{"Navbar", "Asus"});
        CURATED.put("com.android.system.navbar.defaultMiui", new String[]{"Navbar", "Default MIUI"});

        CURATED.put("miui.systemui.plugin_volume3", new String[]{"Volume", "Volume Style A"});
        CURATED.put("miui.systemui.plugin_volume4", new String[]{"Volume", "Volume Style B"});

        for (int i = 1; i <= 6; i++) {
            CURATED.put("com.android.systemui.volte" + i, new String[]{"VoLTE", "VoLTE " + i});
            CURATED.put("com.android.systemui_vowifi" + i, new String[]{"VoWiFi", "VoWiFi " + i});
        }
        CURATED.put("com.android.systemui_vowifir", new String[]{"VoWiFi", "VoWiFi Rounded"});
    }

    public static final class Item {
        public final String pkg;
        public final String label;
        public final String category;
        public boolean enabled;

        public Item(String pkg, String label, String category, boolean enabled) {
            this.pkg = pkg;
            this.label = label;
            this.category = category;
            this.enabled = enabled;
        }
    }

    public static List<Item> loadAll() {
        Shell.Result r = Shell.run("/system/bin/cmd overlay list", 15);
        List<Item> out = new ArrayList<>();
        if (r.out.isEmpty()) return out;

        Set<String> seen = new HashSet<>();
        for (String raw : r.out.split("\n")) {
            String line = raw.trim();
            if (!line.startsWith("[")) continue;
            boolean enabled = line.startsWith("[x]");
            if (!enabled && !line.startsWith("[ ]")) continue;
            String pkg = line.substring(3).trim();
            if (pkg.isEmpty() || !seen.add(pkg)) continue;
            String[] meta = CURATED.get(pkg);
            if (meta != null) {
                out.add(new Item(pkg, meta[1], meta[0], enabled));
            }
        }
        Collections.sort(out, Comparator
                .comparing((Item i) -> i.category)
                .thenComparing(i -> !i.enabled)
                .thenComparing(i -> i.label.toLowerCase(Locale.ROOT)));
        return out;
    }

    private static boolean sameCatPkg(String pkg, String cat) {
        String[] meta = CURATED.get(pkg);
        if (meta != null) return meta[0].equals(cat);
        String pl = pkg.toLowerCase(Locale.ROOT);
        if ("Battery".equals(cat)) return (pl.contains("bat") || pl.contains("fakebudy")) && pl.contains("systemui");
        if ("Signal".equals(cat)) return pl.contains("signal");
        if ("Wi-Fi".equals(cat)) return pl.contains("wifi") && !pl.contains("vowifi") && !pl.contains("resources");
        if ("Navbar".equals(cat)) return pl.contains("navbar") && !pl.contains("internal.systemui.navbar");
        if ("Volume".equals(cat)) return pl.contains("plugin_volume");
        if ("VoLTE".equals(cat)) return pl.contains("volte");
        if ("VoWiFi".equals(cat)) return pl.contains("vowifi");
        return false;
    }

    public static String applyExclusive(List<Item> all, Item target, boolean autoReload) {
        StringBuilder sb = new StringBuilder();
        Shell.Result listR = Shell.run("/system/bin/cmd overlay list", 10);
        for (String raw : listR.out.split("\n")) {
            String ln = raw.trim();
            if (!ln.startsWith("[x]")) continue;
            String p = ln.substring(3).trim();
            if (!p.equals(target.pkg) && sameCatPkg(p, target.category)) {
                sb.append("/system/bin/cmd overlay disable ").append(Shell.quote(p)).append("; ");
            }
        }
        boolean disablingSelf = target.enabled;
        if (disablingSelf) {
            sb.append("/system/bin/cmd overlay disable ").append(Shell.quote(target.pkg));
        } else {
            sb.append("/system/bin/cmd overlay enable --user 0 ").append(Shell.quote(target.pkg));
        }
        Shell.Result r = Shell.run(sb.toString(), 20);
        if (!r.ok()) return "Failed: " + r.out;

        for (Item i : all) {
            if (i.category.equals(target.category)) {
                i.enabled = !disablingSelf && i.pkg.equals(target.pkg);
            }
        }
        if (autoReload) {
            Shell.run("sleep 0.2; killall com.android.systemui 2>/dev/null || true", 5);
        }
        return disablingSelf
                ? target.label + " disabled (stock)"
                : target.label + (autoReload ? " applied (UI refreshed)" : " applied");
    }

    public static String resetCategory(List<Item> all, String cat, boolean autoReload) {
        StringBuilder sb = new StringBuilder();
        int count = 0;
        Shell.Result listR = Shell.run("/system/bin/cmd overlay list", 10);
        for (String raw : listR.out.split("\n")) {
            String ln = raw.trim();
            if (!ln.startsWith("[x]")) continue;
            String p = ln.substring(3).trim();
            if (sameCatPkg(p, cat)) {
                sb.append("/system/bin/cmd overlay disable ").append(Shell.quote(p)).append("; ");
                count++;
            }
        }
        if (count == 0) return cat + " already stock";
        Shell.Result r = Shell.run(sb.toString(), 20);
        if (!r.ok()) return "Failed: " + r.out;
        for (Item i : all) if (i.category.equals(cat)) i.enabled = false;
        if (autoReload) Shell.run("killall com.android.systemui 2>/dev/null || true", 5);
        return cat + " reset to stock";
    }

    public static String resetAll(List<Item> all, boolean autoReload) {
        StringBuilder sb = new StringBuilder();
        int count = 0;
        for (Item i : all) {
            if (i.enabled) {
                sb.append("/system/bin/cmd overlay disable ").append(Shell.quote(i.pkg)).append("; ");
                count++;
            }
        }
        if (count == 0) return "All styles already stock";
        Shell.Result r = Shell.run(sb.toString(), 30);
        if (!r.ok()) return "Failed: " + r.out;
        for (Item i : all) i.enabled = false;
        if (autoReload) Shell.run("killall com.android.systemui 2>/dev/null || true", 5);
        return "Reset " + count + " style(s) to stock";
    }
}
