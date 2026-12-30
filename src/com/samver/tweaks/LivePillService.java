package com.samver.tweaks;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.widget.TextView;

public class LivePillService extends Service {
    public static boolean sRunning = false;
    private WindowManager wm;
    private TextView pill;
    private WindowManager.LayoutParams lp;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int startX, startY;
    private float touchX, touchY;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!sRunning || pill == null) return;
            Shell.async(() -> {
                String hz = Shell.getSetting("system", "peak_refresh_rate", "120").replace(".0", "");
                int cpuC = RoutinesEngine.readCpuTempC();
                String temp = cpuC > 0 ? (cpuC + "\u00B0C") : "--";
                String mem = Shell.run("awk '/MemAvailable/{printf \"%.1fG\", $2/1048576}' /proc/meminfo", 2).out;
                if (mem.isEmpty()) mem = "--";
                final String txt = hz + "Hz \u00B7 " + temp + " \u00B7 " + mem;
                Shell.ui(() -> { if (pill != null) pill.setText(txt); });
            });
            handler.postDelayed(this, 1800);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        sRunning = true;
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) {
            nm.createNotificationChannel(new NotificationChannel("samver_pill", "Live Pill", NotificationManager.IMPORTANCE_LOW));
        }
        Notification n = new Notification.Builder(this, "samver_pill")
                .setContentTitle("Samver Live Pill")
                .setContentText("Showing Hz, CPU temp and free RAM")
                .setSmallIcon(R.drawable.ic_tile_hz)
                .build();
        startForeground(101, n);

        wm = getSystemService(WindowManager.class);
        pill = new TextView(this);
        pill.setText("120Hz \u00B7 --\u00B0C \u00B7 --G");
        pill.setTextSize(11f);
        pill.setFontFeatureSettings("tnum");
        pill.setTypeface(Ui.bold());
        pill.setTextColor(Ui.INK);
        pill.setBackground(Ui.round(0xE6111114, 0xFF282830, Math.max(1, Ui.dp(this, 0.8f)), Ui.dp(this, 16)));
        pill.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));

        lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = Ui.dp(this, 16);
        lp.y = Ui.dp(this, 110);

        pill.setOnTouchListener((v, e) -> {
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    startX = lp.x; startY = lp.y;
                    touchX = e.getRawX(); touchY = e.getRawY();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    lp.x = startX + (int) (e.getRawX() - touchX);
                    lp.y = startY + (int) (e.getRawY() - touchY);
                    wm.updateViewLayout(pill, lp);
                    return true;
            }
            return false;
        });

        try {
            wm.addView(pill, lp);
            handler.post(tick);
        } catch (Throwable t) {
            stopSelf();
        }
    }

    @Override
    public void onDestroy() {
        sRunning = false;
        handler.removeCallbacks(tick);
        if (wm != null && pill != null) {
            try { wm.removeView(pill); } catch (Throwable ignored) {}
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
