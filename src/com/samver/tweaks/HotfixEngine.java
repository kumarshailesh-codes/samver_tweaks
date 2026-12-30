package com.samver.tweaks;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Applies versioned one-shot runtime configuration fixes.
 */
public final class HotfixEngine {
    private static final String PREF = "samver_hotfix";
    public static final int LATEST_HOTFIX = 2;

    public static int appliedVersion(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getInt("applied_ver", 0);
    }

    public static void applyPending(Context c) {
        Shell.async(() -> {
            SharedPreferences sp = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
            int cur = sp.getInt("applied_ver", 0);
            if (cur >= LATEST_HOTFIX) return;

            if (cur < 1) {
                cur = 1;
            }
            if (cur < 2) {
                // Keep ContactsProvider & GMS exempt from Doze
                Shell.run("dumpsys deviceidle whitelist +com.android.providers.contacts +com.google.android.gms >/dev/null 2>&1 || true", 8);
                Shell.setProp("debug.sysui.screenshot_blur", "-1");
                cur = 2;
            }
            sp.edit().putInt("applied_ver", cur).apply();
        });
    }
}
