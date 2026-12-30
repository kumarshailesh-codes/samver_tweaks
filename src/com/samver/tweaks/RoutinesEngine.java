package com.samver.tweaks;

import android.content.Context;
import android.content.SharedPreferences;

public final class RoutinesEngine {
    private static final String PREF = "samver_routines";

    public static boolean isGamingBypass(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean("r_gaming_bypass", false);
    }
    public static void setGamingBypass(Context c, boolean v) {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putBoolean("r_gaming_bypass", v).apply();
    }

    public static boolean isProtect85(Context c) {
        return getChargeLimitPct(c) < 100;
    }
    public static void setProtect85(Context c, boolean v) {
        setChargeLimitPct(c, v ? 85 : 100);
    }

    public static int getChargeLimitPct(Context c) {
        SharedPreferences sp = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        if (sp.contains("r_charge_limit_pct")) return sp.getInt("r_charge_limit_pct", 100);
        return sp.getBoolean("r_protect_85", false) ? 85 : 100;
    }
    public static void setChargeLimitPct(Context c, int pct) {
        int safe = (pct == 80 || pct == 85 || pct == 90) ? pct : 100;
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                .putInt("r_charge_limit_pct", safe)
                .putBoolean("r_protect_85", safe < 100)
                .apply();
    }

    public static boolean isSmartDexopt(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean("r_smart_dexopt", false);
    }
    public static void setSmartDexopt(Context c, boolean v) {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putBoolean("r_smart_dexopt", v).apply();
    }

    public static long getLastSmartDexoptMs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getLong("r_last_smart_dexopt", 0L);
    }
    public static void setLastSmartDexoptMs(Context c, long ms) {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putLong("r_last_smart_dexopt", ms).apply();
    }

    public static boolean isLowBatSave(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean("r_low_bat", false);
    }
    public static void setLowBatSave(Context c, boolean v) {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putBoolean("r_low_bat", v).apply();
    }

    public static boolean isNightMode(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean("r_night", false);
    }
    public static void setNightMode(Context c, boolean v) {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putBoolean("r_night", v).apply();
    }

    public static boolean isThermalGuard(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean("r_thermal", false);
    }
    public static void setThermalGuard(Context c, boolean v) {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putBoolean("r_thermal", v).apply();
    }

    public static boolean isAutoDoze(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean("r_doze", false);
    }
    public static void setAutoDoze(Context c, boolean v) {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putBoolean("r_doze", v).apply();
    }

    public static boolean isQuietKill(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean("r_quiet_kill", false);
    }
    public static void setQuietKill(Context c, boolean v) {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putBoolean("r_quiet_kill", v).apply();
    }

    public static boolean anyActive(Context c) {
        SharedPreferences sp = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        return sp.getBoolean("r_gaming_bypass", false) || getChargeLimitPct(c) < 100
                || sp.getBoolean("r_low_bat", false) || sp.getBoolean("r_night", false)
                || sp.getBoolean("r_thermal", false) || sp.getBoolean("r_doze", false)
                || sp.getBoolean("r_quiet_kill", false) || sp.getBoolean("r_smart_dexopt", false)
                || PowerEngine.isAutoEngine(c) || hasPerAppHz(c);
    }

    public static boolean hasPerAppHz(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean("r_app_hz_enabled", false);
    }
    public static void setPerAppHzEnabled(Context c, boolean v) {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putBoolean("r_app_hz_enabled", v).apply();
    }

    public static int readCpuTempC() {
        String raw = Shell.run(
                "for z in /sys/class/thermal/thermal_zone14 /sys/class/thermal/thermal_zone16 /sys/class/thermal/thermal_zone2; do "
                        + "t=$(cat $z/type 2>/dev/null); v=$(cat $z/temp 2>/dev/null); "
                        + "case \"$t\" in *cpu*) if [ -n \"$v\" ] && [ \"$v\" != \"0\" ]; then echo \"$v\"; exit 0; fi;; esac; done; "
                        + "for z in /sys/class/thermal/thermal_zone*; do "
                        + "t=$(cat $z/type 2>/dev/null); case \"$t\" in *cpuss*|*cpu-1-*) v=$(cat $z/temp 2>/dev/null); if [ -n \"$v\" ] && [ \"$v\" != \"0\" ]; then echo \"$v\"; exit 0; fi;; esac; done",
                4).out.trim();
        try {
            int t = Integer.parseInt(raw.split("\\s+")[0]);
            return t > 1000 ? Math.round(t / 1000f) : t;
        } catch (Throwable t) {
            return 0;
        }
    }

    public static void forceDeepDoze(boolean enable) {
        Shell.run(enable ? "/system/bin/dumpsys deviceidle force-idle" : "/system/bin/dumpsys deviceidle unforce", 6);
    }

    public static void quietKillBackground() {
        Shell.run("for p in $(/system/bin/pm list packages -3 | cut -d: -f2); do "
                + "case \"$p\" in com.samver.tweaks|com.android.vending|com.whatsapp|com.whatsapp.w4b|org.telegram.*) continue;; esac; "
                + "/system/bin/am force-stop \"$p\" 2>/dev/null; done; sync; echo 3 > /proc/sys/vm/drop_caches", 12);
    }
}
