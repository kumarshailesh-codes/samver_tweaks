package com.samver.tweaks;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        PendingResult pr = goAsync();
        final Context appCtx = context.getApplicationContext();
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            HotfixEngine.applyPending(appCtx);
            OtaUpdater.checkAndAutoInstall(appCtx, false, (msg, updated) -> {
                if (pr != null) try { pr.finish(); } catch (Throwable ignored) {}
            });
            // Safety finish in case OTA is disabled or slow
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (pr != null) try { pr.finish(); } catch (Throwable ignored) {}
            }, 8000);
        }, 15000);
    }
}
