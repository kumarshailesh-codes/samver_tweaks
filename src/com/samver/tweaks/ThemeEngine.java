package com.samver.tweaks;

import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;

public final class ThemeEngine {
    private static final String PREF = "samver_theme";

    // Design token presets: Auto (Wallpaper), Neutral, Stone, Matcha, Gothic, Y2K
    public static final String[] PRESETS = {"Auto", "Neutral", "Stone", "Matcha", "Gothic", "Y2K"};
    public static final String[] BACKDROPS = {
            "anime_neon", "crimson_hero", "guardians", "wallpaper", "custom", "oled"
    };
    public static final String[] BACKDROP_LABELS = {
            "Anime Night", "Crimson Hero", "Guardians", "Wallpaper", "Custom", "Pure OLED"
    };

    private static String sPreset = "Auto";
    private static String sBackdrop = "anime_neon";
    private static String sCustomBgPath = "";
    private static int sBlurPct = 35;      // 0..100 backdrop blur strength
    private static int sScrimPct = 58;     // 20..92 dark overlay readability scrim
    private static int sCardOpacity = 78;  // 45..96 card surface opacity

    private static int sAccent = 0xFF38BDF8;
    private static int sSecondary = 0xFF818CF8;
    private static int sSurfaceBase = 0xFF101014;
    private static int sSurfaceElevated = 0xFF181820;
    private static int sOutlineBase = 0xFF282834;

    public static void load(Context c) {
        SharedPreferences sp = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        sPreset = sp.getString("preset", "Auto");
        sBackdrop = sp.getString("backdrop", "anime_neon");
        sCustomBgPath = sp.getString("custom_bg_path", "");
        sBlurPct = sp.getInt("bg_blur_pct", 35);
        sScrimPct = sp.getInt("bg_scrim_pct", 58);
        sCardOpacity = sp.getInt("card_opacity_pct", 78);
        refreshPalette(c);
    }

    public static void refreshWallpaperAccent(Context c) {
        refreshPalette(c);
    }

    public static void refreshPalette(Context c) {
        switch (sPreset) {
            case "Neutral":
                sAccent = 0xFF3B82F6; sSecondary = 0xFF93C5FD;
                sSurfaceBase = 0xFF101114; sSurfaceElevated = 0xFF181A1F; sOutlineBase = 0xFF2A2D36;
                return;
            case "Stone":
                sAccent = 0xFFE5A85C; sSecondary = 0xFFF3C98B;
                sSurfaceBase = 0xFF141210; sSurfaceElevated = 0xFF1D1A17; sOutlineBase = 0xFF312C26;
                return;
            case "Matcha":
                sAccent = 0xFF6BCB77; sSecondary = 0xFFA3E4A8;
                sSurfaceBase = 0xFF0E1310; sSurfaceElevated = 0xFF151E18; sOutlineBase = 0xFF26352B;
                return;
            case "Gothic":
                sAccent = 0xFFE11D48; sSecondary = 0xFFFB7185;
                sSurfaceBase = 0xFF110D10; sSurfaceElevated = 0xFF1B1419; sOutlineBase = 0xFF33242E;
                return;
            case "Y2K":
                sAccent = 0xFF22D3EE; sSecondary = 0xFFE879F9;
                sSurfaceBase = 0xFF0D1018; sSurfaceElevated = 0xFF151A28; sOutlineBase = 0xFF28324C;
                return;
            default:
                break;
        }
        // Auto: extract polished colors from live system wallpaper (or backdrop palette fallback)
        if ("anime_neon".equals(sBackdrop)) {
            sAccent = 0xFF38BDF8; sSecondary = 0xFFA78BFA;
            sSurfaceBase = 0xFF0C1018; sSurfaceElevated = 0xFF141A26; sOutlineBase = 0xFF27324A;
        } else if ("crimson_hero".equals(sBackdrop)) {
            sAccent = 0xFFEF4444; sSecondary = 0xFFF59E0B;
            sSurfaceBase = 0xFF140D0E; sSurfaceElevated = 0xFF1E1315; sOutlineBase = 0xFF382326;
        } else if ("guardians".equals(sBackdrop)) {
            sAccent = 0xFF60A5FA; sSecondary = 0xFFFBBF24;
            sSurfaceBase = 0xFF0D1119; sSurfaceElevated = 0xFF141B27; sOutlineBase = 0xFF27344A;
        } else {
            sAccent = 0xFF3B82F6; sSecondary = 0xFF60A5FA;
            sSurfaceBase = 0xFF101014; sSurfaceElevated = 0xFF181820; sOutlineBase = 0xFF282834;
        }
        if ("wallpaper".equals(sBackdrop) || "oled".equals(sBackdrop)) {
            try {
                WallpaperManager wm = WallpaperManager.getInstance(c);
                WallpaperColors wc = wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
                if (wc != null) {
                    sAccent = tuneForContrast(c, wc.getPrimaryColor().toArgb());
                    sSecondary = wc.getSecondaryColor() != null
                            ? tuneForContrast(c, wc.getSecondaryColor().toArgb())
                            : shiftHue(sAccent, 24f);
                    // Tint surface subtly toward wallpaper hue
                    float[] hsv = new float[3];
                    Color.colorToHSV(sAccent, hsv);
                    sSurfaceBase = Color.HSVToColor(new float[]{hsv[0], 0.16f, 0.09f});
                    sSurfaceElevated = Color.HSVToColor(new float[]{hsv[0], 0.18f, 0.14f});
                    sOutlineBase = Color.HSVToColor(new float[]{hsv[0], 0.20f, 0.24f});
                }
            } catch (Throwable ignored) {}
        }
    }

    private static int tuneForContrast(Context c, int raw) {
        float[] hsv = new float[3];
        Color.colorToHSV(raw, hsv);
        boolean night = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_NO;
        if (hsv[1] < 0.14f) return night ? 0xFF60A5FA : 0xFF2563EB;
        hsv[1] = Math.max(0.45f, Math.min(0.82f, hsv[1]));
        hsv[2] = night ? Math.max(0.82f, hsv[2]) : Math.max(0.55f, Math.min(0.84f, hsv[2]));
        return Color.HSVToColor(hsv);
    }

    private static int shiftHue(int color, float deg) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        hsv[0] = (hsv[0] + deg + 360f) % 360f;
        return Color.HSVToColor(hsv);
    }

    public static String preset() { return sPreset; }
    public static void setPreset(Context c, String p) {
        sPreset = p;
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString("preset", p).apply();
        refreshPalette(c);
    }

    public static String backdrop() { return sBackdrop; }
    public static void setBackdrop(Context c, String b) {
        sBackdrop = b;
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString("backdrop", b).apply();
        refreshPalette(c);
    }

    public static String customBgPath() { return sCustomBgPath; }
    public static void setCustomBgPath(Context c, String path) {
        sCustomBgPath = path == null ? "" : path;
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString("custom_bg_path", sCustomBgPath).apply();
    }

    public static int blurPct() { return sBlurPct; }
    public static void setBlurPct(Context c, int pct) {
        sBlurPct = Math.max(0, Math.min(100, pct));
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putInt("bg_blur_pct", sBlurPct).apply();
    }

    public static int scrimPct() { return sScrimPct; }
    public static void setScrimPct(Context c, int pct) {
        sScrimPct = Math.max(20, Math.min(92, pct));
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putInt("bg_scrim_pct", sScrimPct).apply();
    }

    public static int cardOpacityPct() { return sCardOpacity; }
    public static void setCardOpacityPct(Context c, int pct) {
        sCardOpacity = Math.max(45, Math.min(98, pct));
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putInt("card_opacity_pct", sCardOpacity).apply();
    }

    public static boolean isMatchWallpaper() { return "Auto".equals(sPreset); }
    public static void setMatchWallpaper(Context c, boolean on) { setPreset(c, on ? "Auto" : "Neutral"); }

    public static int accent() { return sAccent; }
    public static int secondary() { return sSecondary; }
    public static int accentSoft() { return withAlpha(sAccent, 48); }

    public static int cardSurface() {
        int a = "oled".equals(sBackdrop) ? 245 : Math.round((sCardOpacity / 100f) * 255f);
        return withAlpha(sSurfaceBase, a);
    }

    public static int elevatedSurface() {
        int a = "oled".equals(sBackdrop) ? 250 : Math.min(248, Math.round((sCardOpacity / 100f) * 255f) + 18);
        return withAlpha(sSurfaceElevated, a);
    }

    public static int outlineColor() {
        return withAlpha(sOutlineBase, "oled".equals(sBackdrop) ? 190 : 145);
    }

    public static int withAlpha(int color, int alpha) {
        return Color.argb(Math.max(0, Math.min(255, alpha)), Color.red(color), Color.green(color), Color.blue(color));
    }
}
