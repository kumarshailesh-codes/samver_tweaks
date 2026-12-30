package com.samver.tweaks;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ProfileWatcherService extends Service {
    public static boolean sRunning = false;
    private static final Pattern RESUMED = Pattern.compile("topResumedActivity=ActivityRecord\\{[^ ]+ [^ ]+ ([^ /]+)/");
    private static final Pattern USAGE_PKG = Pattern.compile("package=([a-zA-Z0-9._]+).*?totalTimeUsed=\"?([0-9:hms ]+)\"?");
    private final Handler handler = new Handler(Looper.getMainLooper());
    private String lastPkg = "";
    private String appliedProfile = "";
    private String appliedHz = "";
    private String savedBaseHz = null;
    private boolean limitBypassActive = false;
    private boolean thermalThrottled = false;
    private volatile boolean screenOff = false;
    private volatile boolean smartDexoptRunning = false;

    private final BroadcastReceiver screenRx = new BroadcastReceiver() {
        @Override
        public void onReceive(Context ctx, Intent intent) {
            String act = intent.getAction();
            if (Intent.ACTION_SCREEN_OFF.equals(act)) {
                screenOff = true;
                Shell.async(() -> {
                    if (RoutinesEngine.isQuietKill(ctx)) RoutinesEngine.quietKillBackground();
                    if (RoutinesEngine.isSmartDexopt(ctx)) maybeRunSmartDexopt(ctx);
                    if (RoutinesEngine.isAutoDoze(ctx)) RoutinesEngine.forceDeepDoze(true);
                });
            } else if (Intent.ACTION_SCREEN_ON.equals(act)) {
                screenOff = false;
                Shell.async(() -> {
                    if (RoutinesEngine.isAutoDoze(ctx)) RoutinesEngine.forceDeepDoze(false);
                });
            }
        }
    };

    private void maybeRunSmartDexopt(Context ctx) {
        if (smartDexoptRunning) return;
        long now = System.currentTimeMillis();
        if (now - RoutinesEngine.getLastSmartDexoptMs(ctx) < 24L * 3600L * 1000L) return;
        PowerEngine.BatteryInfo bi = PowerEngine.readBattery();
        if (bi.capacity < 20) return;
        smartDexoptRunning = true;
        try {
            String out = Shell.run("/system/bin/dumpsys usagestats 2>/dev/null | grep 'package=' | head -n 120", 12).out;
            List<String> top = new ArrayList<>();
            Matcher m = USAGE_PKG.matcher(out);
            while (m.find() && top.size() < 5) {
                String p = m.group(1);
                if (p.equals("android") || p.startsWith("com.android.systemui") || p.equals("com.miui.home")) continue;
                if (!top.contains(p)) top.add(p);
            }
            if (top.isEmpty()) {
                List<String> third = FileUtil.listThirdPartyPackages();
                for (int i = 0; i < Math.min(5, third.size()); i++) top.add(third.get(i));
            }
            if (top.isEmpty()) return;
            for (int i = 0; i < top.size(); i++) {
                if (!screenOff) return;
                String pkg = top.get(i);
                DexoptNotifReceiver.post(ctx, i + 1, top.size(), pkg, false);
                Shell.run("/system/bin/cmd package compile -m speed-profile " + Shell.quote(pkg), 90);
            }
            RoutinesEngine.setLastSmartDexoptMs(ctx, System.currentTimeMillis());
            DexoptNotifReceiver.post(ctx, top.size(), top.size(), "", true);
        } finally {
            smartDexoptRunning = false;
        }
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!sRunning) return;
            Shell.async(() -> {
                Context ctx = ProfileWatcherService.this;
                String targetProfile = PowerEngine.getActiveProfile(ctx);

                // 1. Foreground app lookup (for Per-App profile & Per-App refresh rate)
                String fgPkg = "";
                if (PowerEngine.isAutoEngine(ctx) || RoutinesEngine.hasPerAppHz(ctx)) {
                    String out = Shell.run("/system/bin/dumpsys activity activities | grep -m1 topResumedActivity", 4).out;
                    Matcher m = RESUMED.matcher(out);
                    if (m.find()) {
                        fgPkg = m.group(1);
                        if (!fgPkg.equals(lastPkg)) lastPkg = fgPkg;
                    }
                }
                if (PowerEngine.isAutoEngine(ctx) && !fgPkg.isEmpty()) {
                    JSONObject map = PowerEngine.loadAppProfiles();
                    String appProf = map.optString(fgPkg, "");
                    if (!appProf.isEmpty()) targetProfile = appProf;
                }

                // 2. Time / Charger / Battery Routines
                PowerEngine.BatteryInfo bi = PowerEngine.readBattery();
                int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
                boolean isNight = (hour >= 23 || hour < 7);
                if (RoutinesEngine.isNightMode(ctx) && isNight) targetProfile = "Battery";
                if (RoutinesEngine.isLowBatSave(ctx) && bi.capacity > 0 && bi.capacity < 20) targetProfile = "Battery";

                int limitPct = RoutinesEngine.getChargeLimitPct(ctx);
                if (limitPct < 100 && bi.capacity >= limitPct && "Charging".equalsIgnoreCase(bi.status)) {
                    if (!bi.bypassOn) {
                        PowerEngine.setBypass(true);
                        limitBypassActive = true;
                    }
                } else if (limitBypassActive && (limitPct >= 100 || bi.capacity <= limitPct - 3)) {
                    PowerEngine.setBypass(false);
                    limitBypassActive = false;
                } else if (RoutinesEngine.isGamingBypass(ctx) && "Gaming".equals(targetProfile) && ("Charging".equalsIgnoreCase(bi.status) || "Full".equalsIgnoreCase(bi.status)) && !bi.bypassOn) {
                    PowerEngine.setBypass(true);
                }

                // 3. Thermal Guard (cpu-0-0-usr >= 68C or battery >= 42C)
                if (RoutinesEngine.isThermalGuard(ctx)) {
                    int cpuC = RoutinesEngine.readCpuTempC();
                    if (cpuC >= 68 || bi.tempC >= 42) {
                        if (!thermalThrottled) {
                            thermalThrottled = true;
                            Shell.run("echo schedutil > /sys/devices/system/cpu/cpu6/cpufreq/scaling_governor; echo schedutil > /sys/devices/system/cpu/cpu7/cpufreq/scaling_governor", 4);
                        }
                        if ("Performance".equals(targetProfile) || "Gaming".equals(targetProfile)) {
                            targetProfile = "Balanced";
                        }
                    } else if (thermalThrottled && cpuC <= 58 && bi.tempC <= 39) {
                        thermalThrottled = false;
                    }
                }

                if (!targetProfile.equals(appliedProfile)) {
                    appliedProfile = targetProfile;
                    PowerEngine.applyProfile(ctx, targetProfile, false);
                }

                // 4. Per-App Refresh Rate override
                if (RoutinesEngine.hasPerAppHz(ctx) && !fgPkg.isEmpty()) {
                    JSONObject hzMap = PowerEngine.loadAppHz();
                    String wantHz = hzMap.optString(fgPkg, "");
                    if (!wantHz.isEmpty()) {
                        if (!wantHz.equals(appliedHz)) {
                            if (savedBaseHz == null) {
                                savedBaseHz = Shell.getSetting("system", "user_refresh_rate", "0");
                            }
                            appliedHz = wantHz;
                            Shell.run("/system/bin/settings put system is_smart_fps 0; "
                                    + "/system/bin/settings put system user_refresh_rate " + wantHz + "; "
                                    + "/system/bin/settings put system min_refresh_rate " + wantHz + ".0; "
                                    + "/system/bin/settings put system peak_refresh_rate " + wantHz + ".0", 5);
                        }
                    } else if (!appliedHz.isEmpty() && savedBaseHz != null) {
                        String restore = savedBaseHz;
                        appliedHz = "";
                        savedBaseHz = null;
                        if ("0".equals(restore) || restore.isEmpty()) {
                            Shell.run("/system/bin/settings put system is_smart_fps 1; /system/bin/settings put system user_refresh_rate 0; /system/bin/settings put system min_refresh_rate 60.0; /system/bin/settings put system peak_refresh_rate 120.0", 5);
                        } else {
                            Shell.run("/system/bin/settings put system is_smart_fps 0; /system/bin/settings put system user_refresh_rate " + restore + "; /system/bin/settings put system min_refresh_rate " + restore + ".0; /system/bin/settings put system peak_refresh_rate " + restore + ".0", 5);
                        }
                    }
                }
            });
            handler.postDelayed(this, 4500);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        sRunning = true;
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) {
            nm.createNotificationChannel(new NotificationChannel("samver_prof", "Samver Engine", NotificationManager.IMPORTANCE_LOW));
        }
        Notification n = new Notification.Builder(this, "samver_prof")
                .setContentTitle("Samver Engine")
                .setContentText("Routines, Thermal Guard & profiles active")
                .setSmallIcon(R.drawable.ic_cpu)
                .build();
        startForeground(102, n);
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        registerReceiver(screenRx, f);
        handler.post(tick);
    }

    @Override
    public void onDestroy() {
        sRunning = false;
        handler.removeCallbacks(tick);
        try { unregisterReceiver(screenRx); } catch (Throwable ignored) {}
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
