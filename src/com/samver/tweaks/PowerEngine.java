package com.samver.tweaks;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

public final class PowerEngine {
    public static final String BYPASS_NODE = "/sys/class/power_supply/battery/bypass_charging";
    public static final String SUSPEND_NODE = "/sys/class/power_supply/battery/input_suspend";
    public static final String APP_PROFILES_PATH = "/sdcard/Samver/app_profiles.json";
    public static final String APP_HZ_PATH = "/sdcard/Samver/app_hz.json";
    public static final String[] PROFILES = {"Balanced", "Battery", "Performance", "Gaming"};
    private static final String PREF = "samver_power";

    public static final class BatteryInfo {
        public boolean bypassSupported;
        public boolean bypassOn;
        public boolean suspendOn;
        public int capacity = 0;
        public int tempC = 0;
        public float tempExactC = 0f;
        public int currentMa = 0;
        public int voltageMv = 0;
        public int cycleCount = 0;
        public int chargeFullMah = 0;
        public int chargeDesignMah = 0;
        public String health = "?";
        public String status = "?";
        public long zramOrigBytes = 0;
        public long zramComprBytes = 0;
        public long zramUsedBytes = 0;
        public long zramDiskBytes = 0;
        public int cpu0Mhz = 0;
        public int cpu6Mhz = 0;
        public int gpuMhz = 0;
    }

    public static BatteryInfo readBattery() {
        BatteryInfo bi = new BatteryInfo();
        String out = Shell.run(
                "if [ -f " + BYPASS_NODE + " ]; then echo BSUP=1; echo BYP=$(cat " + BYPASS_NODE + " 2>/dev/null); else echo BSUP=0; echo BYP=0; fi; "
                        + "echo SUSP=$(cat " + SUSPEND_NODE + " 2>/dev/null); "
                        + "echo CAP=$(cat /sys/class/power_supply/battery/capacity 2>/dev/null); "
                        + "echo TMP=$(cat /sys/class/power_supply/battery/temp 2>/dev/null); "
                        + "echo CUR=$(cat /sys/class/power_supply/battery/current_now 2>/dev/null); "
                        + "echo VOL=$(cat /sys/class/power_supply/battery/voltage_now 2>/dev/null); "
                        + "echo CYC=$(cat /sys/class/power_supply/battery/cycle_count 2>/dev/null); "
                        + "echo CHF=$(cat /sys/class/power_supply/battery/charge_full 2>/dev/null); "
                        + "echo CHD=$(cat /sys/class/power_supply/battery/charge_full_design 2>/dev/null); "
                        + "echo HLT=$(cat /sys/class/power_supply/battery/health 2>/dev/null); "
                        + "echo STA=$(cat /sys/class/power_supply/battery/status 2>/dev/null); "
                        + "echo ZRM=$(cat /sys/block/zram0/mm_stat 2>/dev/null); "
                        + "echo ZRD=$(cat /sys/block/zram0/disksize 2>/dev/null); "
                        + "echo C0F=$(cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq 2>/dev/null); "
                        + "echo C6F=$(cat /sys/devices/system/cpu/cpu6/cpufreq/scaling_cur_freq 2>/dev/null); "
                        + "echo GPF=$(cat /sys/class/kgsl/kgsl-3d0/devfreq/cur_freq 2>/dev/null)",
                4).out;
        for (String ln : out.split("\n")) {
            int eq = ln.indexOf('=');
            if (eq < 0) continue;
            String k = ln.substring(0, eq).trim();
            String v = ln.substring(eq + 1).trim();
            if (v.isEmpty()) continue;
            try {
                if ("BSUP".equals(k)) bi.bypassSupported = "1".equals(v);
                else if ("BYP".equals(k)) bi.bypassOn = "1".equals(v);
                else if ("SUSP".equals(k)) bi.suspendOn = "1".equals(v);
                else if ("CAP".equals(k)) bi.capacity = Integer.parseInt(v);
                else if ("TMP".equals(k)) {
                    int t = Integer.parseInt(v);
                    bi.tempExactC = t / 10f;
                    bi.tempC = Math.round(bi.tempExactC);
                } else if ("CUR".equals(k)) {
                    int c = Integer.parseInt(v);
                    bi.currentMa = Math.abs(c) > 4000 ? c / 1000 : c;
                } else if ("VOL".equals(k)) {
                    int mv = Integer.parseInt(v);
                    bi.voltageMv = mv > 100000 ? mv / 1000 : mv;
                } else if ("CYC".equals(k)) bi.cycleCount = Integer.parseInt(v);
                else if ("CHF".equals(k)) {
                    int ch = Integer.parseInt(v);
                    bi.chargeFullMah = ch > 50000 ? ch / 1000 : ch;
                } else if ("CHD".equals(k)) {
                    int cd = Integer.parseInt(v);
                    bi.chargeDesignMah = cd > 50000 ? cd / 1000 : cd;
                } else if ("HLT".equals(k)) bi.health = v;
                else if ("STA".equals(k)) bi.status = v;
                else if ("ZRM".equals(k)) {
                    String[] sp = v.split("\\s+");
                    if (sp.length >= 3) {
                        bi.zramOrigBytes = Long.parseLong(sp[0]);
                        bi.zramComprBytes = Long.parseLong(sp[1]);
                        bi.zramUsedBytes = Long.parseLong(sp[2]);
                    }
                } else if ("ZRD".equals(k)) bi.zramDiskBytes = Long.parseLong(v);
                else if ("C0F".equals(k)) bi.cpu0Mhz = Integer.parseInt(v) / 1000;
                else if ("C6F".equals(k)) bi.cpu6Mhz = Integer.parseInt(v) / 1000;
                else if ("GPF".equals(k)) {
                    long g = Long.parseLong(v);
                    bi.gpuMhz = (int) (g > 100000 ? g / 1000000L : g / 1000L);
                }
            } catch (Throwable ignored) {}
        }
        return bi;
    }

    public static boolean setBypass(boolean on) {
        String v = on ? "1" : "0";
        Shell.Result r = Shell.run("echo " + v + " > " + BYPASS_NODE + " && cat " + BYPASS_NODE, 4);
        return r.ok() && r.out.trim().equals(v);
    }

    public static boolean setSuspend(boolean on) {
        String v = on ? "1" : "0";
        Shell.Result r = Shell.run("echo " + v + " > " + SUSPEND_NODE + " && cat " + SUSPEND_NODE, 4);
        return r.ok() && r.out.trim().equals(v);
    }

    public static String getActiveProfile(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("profile", "Balanced");
    }

    public static boolean isAutoBypassGaming(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean("auto_bypass_gaming", false);
    }

    public static void setAutoBypassGaming(Context c, boolean on) {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putBoolean("auto_bypass_gaming", on).apply();
    }

    public static boolean isAutoEngine(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean("auto_engine", false);
    }

    public static void setAutoEngine(Context c, boolean on) {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putBoolean("auto_engine", on).apply();
    }

    public static void applyProfile(Context c, String profile, boolean persist) {
        if (persist) {
            c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString("profile", profile).apply();
        }
        String bigGov = ("Performance".equals(profile) || "Gaming".equals(profile)) ? "performance" : "schedutil";
        String litGov = "Battery".equals(profile) ? "powersave" : "schedutil";
        String isl = "Gaming".equals(profile) ? "0" : "1";
        StringBuilder sb = new StringBuilder();
        sb.append("for i in 0 1 2 3 4 5; do echo ").append(litGov).append(" > /sys/devices/system/cpu/cpu$i/cpufreq/scaling_governor 2>/dev/null; done; ");
        sb.append("echo ").append(bigGov).append(" > /sys/devices/system/cpu/cpu6/cpufreq/scaling_governor 2>/dev/null; ");
        sb.append("echo ").append(bigGov).append(" > /sys/devices/system/cpu/cpu7/cpufreq/scaling_governor 2>/dev/null; ");
        sb.append("/system/bin/setprop persist.sys.feature.island ").append(isl).append("; ");
        if ("Battery".equals(profile)) {
            sb.append("/system/bin/settings put system is_smart_fps 0; /system/bin/settings put system user_refresh_rate 60; /system/bin/settings put system min_refresh_rate 60.0; /system/bin/settings put system peak_refresh_rate 60.0; ");
        } else if ("Gaming".equals(profile) || "Performance".equals(profile)) {
            sb.append("/system/bin/settings put system is_smart_fps 0; /system/bin/settings put system user_refresh_rate 120; /system/bin/settings put system min_refresh_rate 120.0; /system/bin/settings put system peak_refresh_rate 120.0; ");
        } else {
            sb.append("/system/bin/settings put system is_smart_fps 1; /system/bin/settings put system user_refresh_rate 0; /system/bin/settings put system min_refresh_rate 60.0; /system/bin/settings put system peak_refresh_rate 120.0; ");
        }
        if (isAutoBypassGaming(c)) {
            if ("Gaming".equals(profile)) {
                sb.append("echo 1 > ").append(BYPASS_NODE).append(" 2>/dev/null; ");
            } else {
                sb.append("echo 0 > ").append(BYPASS_NODE).append(" 2>/dev/null; ");
            }
        }
        Shell.run(sb.toString(), 8);
    }

    public static JSONObject loadAppProfiles() {
        String txt = FileUtil.readText(APP_PROFILES_PATH);
        if (txt.isEmpty()) return new JSONObject();
        try { return new JSONObject(txt); } catch (Throwable t) { return new JSONObject(); }
    }

    public static void saveAppProfiles(JSONObject obj) {
        FileUtil.writeText(APP_PROFILES_PATH, obj.toString());
    }

    public static JSONObject loadAppHz() {
        String txt = FileUtil.readText(APP_HZ_PATH);
        if (txt.isEmpty()) return new JSONObject();
        try { return new JSONObject(txt); } catch (Throwable t) { return new JSONObject(); }
    }

    public static void saveAppHz(JSONObject obj) {
        FileUtil.writeText(APP_HZ_PATH, obj.toString());
    }
}
