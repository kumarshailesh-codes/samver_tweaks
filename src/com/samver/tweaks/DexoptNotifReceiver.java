package com.samver.tweaks;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class DexoptNotifReceiver extends BroadcastReceiver {
    public static final String ACTION = "com.samver.tweaks.DEXOPT_PROGRESS";
    private static final String CHANNEL_ID = "samver_dexopt";
    private static final int NOTIF_PROGRESS = 201;
    private static final int NOTIF_DONE = 202;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION.equals(intent.getAction())) return;
        int step = Math.max(0, intent.getIntExtra("step", 0));
        int total = Math.max(1, intent.getIntExtra("total", 1));
        String pkg = intent.getStringExtra("pkg");
        boolean done = intent.getBooleanExtra("done", false);
        String label = (pkg == null || pkg.isEmpty()) ? "Apps" : friendlyName(pkg);
        post(context, step, total, label, done);
    }

    public static void post(Context context, int step, int total, String label, boolean done) {
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm == null) return;
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "App Optimization", NotificationManager.IMPORTANCE_LOW);
            ch.setSound(null, null);
            ch.enableVibration(false);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        if (done) {
            nm.cancel(NOTIF_PROGRESS);
            Notification fin = new Notification.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_check)
                    .setContentTitle("App optimization complete")
                    .setContentText(total + " app" + (total == 1 ? "" : "s") + " optimized")
                    .setOngoing(false)
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(true)
                    .build();
            nm.notify(NOTIF_DONE, fin);
        } else {
            nm.cancel(NOTIF_DONE);
            int safeStep = Math.min(Math.max(0, step), Math.max(1, total));
            Notification prog = new Notification.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_speed)
                    .setContentTitle("Optimizing apps (" + safeStep + "/" + total + ") \u2014 " + label)
                    .setProgress(Math.max(1, total), safeStep, false)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .build();
            nm.notify(NOTIF_PROGRESS, prog);
        }
    }

    public static void cancel(Context context) {
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(NOTIF_PROGRESS);
    }

    private static String friendlyName(String pkg) {
        switch (pkg) {
            case "com.android.settings": return "Settings";
            case "com.android.camera": return "Camera";
            case "com.android.systemui": return "SystemUI";
            case "miui.systemui.plugin": return "SystemUI Plugin";
            case "com.miui.packageinstaller": return "Installer";
            case "com.miui.aod": return "AOD";
            case "com.samver.tweaks": return "Samver Tweaks";
            case "com.miui.securitycenter": return "Security";
            case "com.miui.screenshot": return "Screenshot";
            case "com.miui.miwallpaper": return "Wallpaper";
            case "com.google.android.gms": return "Play Services";
            case "com.android.vending": return "Play Store";
            case "com.xiaomi.misettings": return "MiSettings";
            case "com.android.thememanager": return "Themes";
            case "com.miui.personalassistant": return "App Vault";
            case "com.google.android.inputmethod.latin": return "Gboard";
            case "com.android.dialer": return "Dialer";
            case "org.lunaris.dolby": return "Dolby";
            case "org.lunaris.markup": return "Markup";
            default:
                int dot = pkg.lastIndexOf('.');
                String s = dot >= 0 && dot + 1 < pkg.length() ? pkg.substring(dot + 1) : pkg;
                return s.length() > 1 ? Character.toUpperCase(s.charAt(0)) + s.substring(1) : s;
        }
    }
}
