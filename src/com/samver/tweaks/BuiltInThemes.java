package com.samver.tweaks;

import android.app.AlertDialog;
import android.app.WallpaperManager;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Built-in HyperOS themes (from /product/etc/precust_theme) and
 * System / Pets Dynamic wallpapers (from /product/media/wallpaper).
 */
public final class BuiltInThemes {
    private static final String PREF = "samver_theme";
    private static final String KEY_ACTIVE = "applied_builtin_theme";
    private static final String PRECUST_BASE = "/product/etc/precust_theme/theme/.data";
    private static final String CONTENT = PRECUST_BASE + "/content";
    private static final String PREVIEW = PRECUST_BASE + "/preview/theme";
    private static final String THEME_DIR = "/data/system/theme";
    private static final String WP_ROOT = "/product/media/wallpaper";
    private static final String STOCK_WP = WP_ROOT + "/wallpaper_BG.jpg";
    private static final String PETS_DIR = WP_ROOT + "/pets_dynamic";

    public static final class ThemePack {
        public final String id;
        public final String label;
        public final String subtitle;
        public final String previewPath;
        public final String homeWallpaper;
        public final String lockWallpaper;
        public final String[][] modules; // {destRelPath, srcPath}

        ThemePack(String id, String label, String subtitle, String previewPath,
                  String homeWallpaper, String lockWallpaper, String[][] modules) {
            this.id = id;
            this.label = label;
            this.subtitle = subtitle;
            this.previewPath = previewPath;
            this.homeWallpaper = homeWallpaper;
            this.lockWallpaper = lockWallpaper;
            this.modules = modules;
        }
    }

    public static final ThemePack[] PACKS = {
            new ThemePack(
                    "stock",
                    "Stock",
                    "Default HyperOS 4 look",
                    STOCK_WP,
                    STOCK_WP,
                    STOCK_WP,
                    new String[0][]
            ),
            new ThemePack(
                    "harry_potter",
                    "Harry Potter",
                    "Icons, Lockstyle, AOD, Clock, Boot anim (43 MB)",
                    PREVIEW + "/edce9977-f274-4d7d-87ca-2e3187f683d1/preview_launcher_0.jpg",
                    CONTENT + "/wallpaper/f80983eb-8285-4d3b-a357-6071ca4fba17.mrc",
                    CONTENT + "/lockscreen/fdf314d5-920f-4d1e-a2ca-ea10f9314e88.mrc",
                    new String[][]{
                            {"icons", CONTENT + "/icons/44bfdda3-7d16-469a-92fb-86c1f61eb351.mrc"},
                            {"lockscreen", CONTENT + "/lockstyle/b97a079f-b43c-4e85-91c2-76cea59b08ef.mrc"},
                            {"com.miui.home", CONTENT + "/launcher/72e0accb-9319-4bf1-ae00-5316decc39b0.mrc"},
                            {"com.miui.aod", CONTENT + "/aod/0dc889b8-971f-4424-b33e-7a08da4997fb.mrc"},
                            {"clock_2x4", CONTENT + "/clock_2x4/e41f4224-72d3-402e-a246-7292898a8ca5.mrc"},
                            {"com.miui.miwallpaper", CONTENT + "/miwallpaper/50029375-fd85-47fa-aef7-88a97dd1bc11.mrc"},
                            {"boots/bootanimation.zip", CONTENT + "/bootanimation/825c9381-1bca-4e07-afd9-9fb14e77ae87.mrc"},
                            {"lock_wallpaper", CONTENT + "/lockscreen/fdf314d5-920f-4d1e-a2ca-ea10f9314e88.mrc"},
                    }
            ),
            new ThemePack(
                    "limitless",
                    "Limitless",
                    "Icons, Launcher, UI accents (8.9 MB)",
                    PREVIEW + "/018f9d39-fdc2-4181-962b-a8f4739dd753/preview_launcher_0.jpg",
                    CONTENT + "/wallpaper/c00e4951-8932-4149-912f-7300cf9c867b.mrc",
                    CONTENT + "/lockscreen/038ce1bb-6cf9-4c96-bf62-7b1e42a33591.mrc",
                    new String[][]{
                            {"icons", CONTENT + "/icons/99d719ef-cc46-4da2-82f9-13ee5a6a3099.mrc"},
                            {"com.miui.home", CONTENT + "/launcher/3fe670bb-96a1-47fb-a716-6b0772a93eef.mrc"},
                            {"framework-miui-res", CONTENT + "/framework-miui-res/4f5a1d3a-c890-452f-bc23-e16ec052c0cf.mrc"},
                            {"com.miui.touchassistant", CONTENT + "/com.miui.touchassistant/b2af3f65-a7a2-444e-bc2f-2ef98f1a816e.mrc"},
                            {"com.miui.gallery", CONTENT + "/com.miui.gallery/c4cebdcb-9640-4c87-a007-d7e45d4fabf9.mrc"},
                            {"lock_wallpaper", CONTENT + "/lockscreen/038ce1bb-6cf9-4c96-bf62-7b1e42a33591.mrc"},
                    }
            ),
            new ThemePack(
                    "classic",
                    "Classic",
                    "Classic MIUI icon pack (16.5 MB)",
                    PREVIEW + "/09cd0c66-9a42-4eee-8066-9eb3703cab50/preview_icons_mask_0.png",
                    null,
                    null,
                    new String[][]{
                            {"icons", CONTENT + "/icons/5edd6a35-b729-4eac-a4c3-384aa6b5f891.mrc"},
                    }
            ),
    };

    private static final String[] CLEAR_TARGETS = {
            "icons", "lockscreen", "com.miui.home", "com.miui.aod", "clock_2x4",
            "com.miui.miwallpaper", "framework-miui-res", "com.miui.touchassistant",
            "com.miui.gallery", "boots", "lock_wallpaper", "wallpaper"
    };

    private BuiltInThemes() {}

    public static String activeId(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_ACTIVE, "stock");
    }

    public static ThemePack find(String id) {
        for (ThemePack p : PACKS) {
            if (p.id.equals(id)) return p;
        }
        return PACKS[0];
    }

    public static boolean hasAssets(ThemePack p) {
        if ("stock".equals(p.id)) return true;
        for (String[] m : p.modules) {
            if (!new File(m[1]).exists()) return false;
        }
        return true;
    }

    public static String applyTheme(Context c, String id) {
        ThemePack p = find(id);
        if (!hasAssets(p)) {
            return "Theme assets missing on /product";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("mkdir -p ").append(THEME_DIR);
        for (String rel : CLEAR_TARGETS) {
            sb.append(" && rm -rf ").append(THEME_DIR).append('/').append(rel);
        }
        for (String[] mod : p.modules) {
            String dst = THEME_DIR + "/" + mod[0];
            int slash = dst.lastIndexOf('/');
            if (slash > THEME_DIR.length()) {
                sb.append(" && mkdir -p ").append(Shell.quote(dst.substring(0, slash)));
            }
            sb.append(" && cp -f ").append(Shell.quote(mod[1])).append(' ').append(Shell.quote(dst));
        }
        sb.append(" && chown -R 6101:6101 ").append(THEME_DIR);
        sb.append(" && chmod 0777 ").append(THEME_DIR);
        sb.append(" && if [ -d ").append(THEME_DIR).append("/boots ]; then chmod 0755 ").append(THEME_DIR).append("/boots; fi");
        sb.append(" && for f in");
        for (String[] mod : p.modules) {
            sb.append(' ').append(Shell.quote(THEME_DIR + "/" + mod[0]));
        }
        if (p.modules.length == 0) {
            sb.append(" /dev/null");
        }
        sb.append("; do [ -f \"$f\" ] && chmod 0644 \"$f\"; done");

        Shell.Result r = Shell.run(sb.toString(), 45);
        if (!r.ok()) {
            return "Apply failed: " + (r.out.isEmpty() ? ("rc=" + r.code) : r.out);
        }

        // Apply home and lock wallpapers natively via WallpaperManager (zero root needed)
        try {
            WallpaperManager wm = WallpaperManager.getInstance(c);
            if (p.homeWallpaper != null && new File(p.homeWallpaper).exists()) {
                try (InputStream is = new FileInputStream(p.homeWallpaper)) {
                    wm.setStream(is, null, true, WallpaperManager.FLAG_SYSTEM);
                }
            }
            if (p.lockWallpaper != null && new File(p.lockWallpaper).exists()) {
                try (InputStream is = new FileInputStream(p.lockWallpaper)) {
                    wm.setStream(is, null, true, WallpaperManager.FLAG_LOCK);
                }
            }
        } catch (Throwable ignored) {}

        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString(KEY_ACTIVE, p.id).apply();

        Shell.run("/system/bin/am force-stop com.miui.home; /system/bin/killall com.android.systemui 2>/dev/null || true", 12);
        return "Applied " + p.label + " (UI reloaded)";
    }

    public static Bitmap decodeThumb(String path, int reqW) {
        try {
            if (path == null || !new File(path).exists()) return null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, o);
            int sample = 1;
            while (o.outWidth / sample > reqW * 2) sample *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            return BitmapFactory.decodeFile(path, o);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static Bitmap decodeVideoThumb(String path) {
        MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        try {
            mmr.setDataSource(path);
            Bitmap bmp = mmr.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            if (bmp == null) bmp = mmr.getFrameAtTime(0);
            if (bmp != null && bmp.getWidth() > 240) {
                int h = Math.max(1, bmp.getHeight() * 240 / bmp.getWidth());
                Bitmap scaled = Bitmap.createScaledBitmap(bmp, 240, h, true);
                if (scaled != bmp) bmp.recycle();
                return scaled;
            }
            return bmp;
        } catch (Throwable ignored) {
            return null;
        } finally {
            try { mmr.release(); } catch (Throwable ignored) {}
        }
    }

    public static int petsCount() {
        int n = 0;
        for (int i = 1; i <= 6; i++) {
            if (new File(PETS_DIR + "/Pets-Dynamic-Wallpaper-" + i + ".mp4").exists()) n++;
        }
        return n;
    }

    public static Uri exportPetVideo(Context c, int idx) {
        String name = "Pets-Dynamic-Wallpaper-" + idx + ".mp4";
        return exportMediaVideo(c, new File(PETS_DIR + "/" + name), "Pets");
    }

    public static Uri exportMediaVideo(Context c, File src, String subDir) {
        if (src == null || !src.exists()) return null;
        String name = src.getName();
        ContentResolver cr = c.getContentResolver();
        String relPath = Environment.DIRECTORY_DOWNLOADS + "/" + subDir + "/";
        try {
            Uri col = MediaStore.Downloads.EXTERNAL_CONTENT_URI;
            try (Cursor cur = cr.query(col,
                    new String[]{MediaStore.Downloads._ID, MediaStore.Downloads.SIZE},
                    MediaStore.Downloads.DISPLAY_NAME + "=? AND " + MediaStore.Downloads.RELATIVE_PATH + "=?",
                    new String[]{name, relPath}, null)) {
                if (cur != null && cur.moveToFirst()) {
                    long id = cur.getLong(0);
                    long sz = cur.getLong(1);
                    if (sz == src.length()) {
                        return ContentUris.withAppendedId(col, id);
                    }
                    cr.delete(ContentUris.withAppendedId(col, id), null, null);
                }
            }
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Downloads.DISPLAY_NAME, name);
            cv.put(MediaStore.Downloads.MIME_TYPE, "video/mp4");
            cv.put(MediaStore.Downloads.RELATIVE_PATH, relPath);
            cv.put(MediaStore.Downloads.IS_PENDING, 1);
            Uri uri = cr.insert(col, cv);
            if (uri == null) return null;
            try (InputStream is = new FileInputStream(src); OutputStream os = cr.openOutputStream(uri)) {
                if (os == null) return null;
                byte[] buf = new byte[65536];
                int n;
                while ((n = is.read(buf)) > 0) os.write(buf, 0, n);
            }
            cv.clear();
            cv.put(MediaStore.Downloads.IS_PENDING, 0);
            cr.update(uri, cv, null, null);
            return uri;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static final class WpItem {
        final File file;
        final String label;
        final String group;
        final boolean isVideo;
        WpItem(File file, String label, String group, boolean isVideo) {
            this.file = file;
            this.label = label;
            this.group = group;
            this.isVideo = isVideo;
        }
    }

    private static void scanWallpapers(File dir, String rootPath, List<WpItem> out) {
        File[] list = dir.listFiles();
        if (list == null) return;
        Arrays.sort(list, Comparator.comparing(File::getName));
        for (File f : list) {
            if (f.isDirectory()) {
                if ("pets_dynamic".equalsIgnoreCase(f.getName())) continue;
                scanWallpapers(f, rootPath, out);
                continue;
            }
            String n = f.getName();
            String lo = n.toLowerCase(Locale.ROOT);
            if (lo.contains("_mask") || lo.contains("_subject")) continue;
            boolean isImg = lo.endsWith(".jpg") || lo.endsWith(".jpeg") || lo.endsWith(".png") || lo.endsWith(".webp");
            boolean isVid = lo.endsWith(".mp4");
            if (!isImg && !isVid) continue;
            String rel = f.getAbsolutePath().substring(rootPath.length());
            if (rel.startsWith("/")) rel = rel.substring(1);
            int slash = rel.lastIndexOf('/');
            String group = slash > 0 ? rel.substring(slash > 0 && rel.indexOf('/') < slash ? rel.indexOf('/') + 1 : 0, slash) : "Stock";
            group = group.replace('_', ' ');
            String base = n.contains(".") ? n.substring(0, n.lastIndexOf('.')) : n;
            if (base.length() > 14) base = base.substring(0, 12);
            out.add(new WpItem(f, base.replace('_', ' '), group, isVid));
        }
    }

    private static List<WpItem> listSystemWallpapers() {
        List<WpItem> out = new ArrayList<>();
        File root = new File(WP_ROOT);
        if (root.exists()) scanWallpapers(root, root.getAbsolutePath(), out);
        return out;
    }

    public static String systemWallpapersSummary() {
        int imgs = 0, vids = 0;
        for (WpItem w : listSystemWallpapers()) {
            if (w.isVideo) vids++; else imgs++;
        }
        if (imgs == 0 && vids == 0) return "None found";
        return imgs + " photos \u00B7 " + vids + " videos";
    }

    private static String applyImageWallpaper(Context c, File f, int flags) {
        try (InputStream is = new FileInputStream(f)) {
            WallpaperManager wm = WallpaperManager.getInstance(c);
            wm.setStream(is, null, true, flags);
            if ((flags & WallpaperManager.FLAG_LOCK) != 0) {
                Shell.run("cp -f " + Shell.quote(f.getAbsolutePath()) + " " + THEME_DIR + "/lock_wallpaper && chown 6101:6101 " + THEME_DIR + "/lock_wallpaper && chmod 0644 " + THEME_DIR + "/lock_wallpaper", 8);
            }
            return flags == WallpaperManager.FLAG_SYSTEM ? "Home wallpaper set"
                    : (flags == WallpaperManager.FLAG_LOCK ? "Lock wallpaper set" : "Home & Lock wallpaper set");
        } catch (Throwable t) {
            return "Failed: " + t.getMessage();
        }
    }

    private static Bitmap decodeThumb565(String path, int reqW) {
        try {
            if (path == null || !new File(path).exists()) return null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, o);
            int sample = 1;
            while (o.outWidth / sample > reqW * 2) sample *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeFile(path, o);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void openSystemWallpapersDialog(Context c) {
        List<WpItem> all = listSystemWallpapers();
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.round(Ui.SURFACE, Ui.OUTLINE_STRONG, Math.max(1, Ui.dp(c, 0.8f)), Ui.dp(c, 24)));
        box.setPadding(Ui.dp(c, 16), Ui.dp(c, 16), Ui.dp(c, 16), Ui.dp(c, 12));
        box.addView(Ui.text(c, "System Wallpapers", 18f, Ui.INK, true));
        box.addView(Ui.text(c, "Built-in library from /product/media/wallpaper", 11.2f, Ui.INK_SUB, false));

        android.view.View gap1 = new android.view.View(c);
        gap1.setLayoutParams(new LinearLayout.LayoutParams(1, Ui.dp(c, 8)));
        box.addView(gap1);

        ScrollView sv = new ScrollView(c);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 390)));
        LinearLayout grid = new LinearLayout(c);
        grid.setOrientation(LinearLayout.VERTICAL);
        sv.addView(grid);

        final int[] filter = {0}; // 0=All, 1=Photos, 2=Videos
        Runnable render = () -> {
            grid.removeAllViews();
            List<WpItem> shown = new ArrayList<>();
            for (WpItem w : all) {
                if (filter[0] == 1 && w.isVideo) continue;
                if (filter[0] == 2 && !w.isVideo) continue;
                shown.add(w);
            }
            if (shown.isEmpty()) {
                grid.addView(Ui.text(c, "No wallpapers found.", 12.2f, Ui.INK_SUB, false));
                return;
            }
            for (int i = 0; i < shown.size(); i += 2) {
                LinearLayout row = new LinearLayout(c);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = Ui.dp(c, 8);
                row.setLayoutParams(rlp);
                for (int col = 0; col < 2; col++) {
                    if (i + col >= shown.size()) {
                        android.view.View sp = new android.view.View(c);
                        sp.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
                        row.addView(sp);
                        break;
                    }
                    WpItem w = shown.get(i + col);
                    LinearLayout card = new LinearLayout(c);
                    card.setOrientation(LinearLayout.VERTICAL);
                    card.setBackground(Ui.ripple(c, Ui.SURFACE_HIGH, 12));
                    card.setPadding(Ui.dp(c, 6), Ui.dp(c, 6), Ui.dp(c, 6), Ui.dp(c, 8));
                    LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    if (col == 0) clp.rightMargin = Ui.dp(c, 8);
                    card.setLayoutParams(clp);

                    ImageView iv = new ImageView(c);
                    iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    iv.setBackground(Ui.round(Ui.SURFACE_TOP, Ui.OUTLINE_STRONG, 1, Ui.dp(c, 8)));
                    iv.setClipToOutline(true);
                    iv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 132)));
                    card.addView(iv);

                    Shell.async(() -> {
                        Bitmap b = w.isVideo ? decodeVideoThumb(w.file.getAbsolutePath()) : decodeThumb565(w.file.getAbsolutePath(), Ui.dp(c, 110));
                        if (b != null) Shell.ui(() -> iv.setImageBitmap(b));
                    });

                    TextView ttl = Ui.text(c, (w.isVideo ? "\u25B6 " : "") + w.label, 11.8f, Ui.INK, true);
                    ttl.setSingleLine(true);
                    ttl.setPadding(Ui.dp(c, 2), Ui.dp(c, 5), Ui.dp(c, 2), 0);
                    card.addView(ttl);

                    TextView sub = Ui.text(c, w.group, 10.2f, w.isVideo ? ThemeEngine.accent() : Ui.INK_SUB, false);
                    sub.setSingleLine(true);
                    sub.setPadding(Ui.dp(c, 2), 0, Ui.dp(c, 2), 0);
                    card.addView(sub);

                    card.setOnClickListener(v -> {
                        if (w.isVideo) {
                            Toast.makeText(c, "Saving video wallpaper...", Toast.LENGTH_SHORT).show();
                            Shell.async(() -> {
                                Uri u = exportMediaVideo(c, w.file, "Wallpapers");
                                Shell.ui(() -> {
                                    if (u == null) {
                                        Toast.makeText(c, "Export failed", Toast.LENGTH_LONG).show();
                                        return;
                                    }
                                    Toast.makeText(c, "Saved to Download/Wallpapers", Toast.LENGTH_LONG).show();
                                    try {
                                        Intent view = new Intent(Intent.ACTION_VIEW);
                                        view.setDataAndType(u, "video/mp4");
                                        view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                                        c.startActivity(view);
                                    } catch (Throwable ignored) {}
                                });
                            });
                        } else {
                            String[] opts = {"Set Home Screen", "Set Lock Screen", "Set Both"};
                            new AlertDialog.Builder(c)
                                    .setTitle(w.label)
                                    .setItems(opts, (d2, which) -> {
                                        int fl = which == 0 ? WallpaperManager.FLAG_SYSTEM
                                                : (which == 1 ? WallpaperManager.FLAG_LOCK
                                                : (WallpaperManager.FLAG_SYSTEM | WallpaperManager.FLAG_LOCK));
                                        Toast.makeText(c, "Applying wallpaper...", Toast.LENGTH_SHORT).show();
                                        Shell.async(() -> {
                                            String msg = applyImageWallpaper(c, w.file, fl);
                                            Shell.ui(() -> Toast.makeText(c, msg, Toast.LENGTH_SHORT).show());
                                        });
                                    }).show();
                        }
                    });
                    row.addView(card);
                }
                grid.addView(row);
            }
        };

        box.addView(Ui.segmented(c, new String[]{"All", "Photos", "Videos"}, 0, i -> {
            filter[0] = i;
            render.run();
        }));
        android.view.View gap2 = new android.view.View(c);
        gap2.setLayoutParams(new LinearLayout.LayoutParams(1, Ui.dp(c, 8)));
        box.addView(gap2);
        box.addView(sv);

        android.view.View gap3 = new android.view.View(c);
        gap3.setLayoutParams(new LinearLayout.LayoutParams(1, Ui.dp(c, 8)));
        box.addView(gap3);

        AlertDialog dlg = new AlertDialog.Builder(c).setView(box).create();
        if (dlg.getWindow() != null) dlg.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));

        LinearLayout btns = new LinearLayout(c);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        TextView pers = Ui.button(c, "Personalization", Ui.SURFACE_TOP, Ui.INK, v -> {
            dlg.dismiss();
            try {
                Intent i = new Intent();
                i.setClassName("com.android.thememanager", "com.android.thememanager.settings.WallpaperSettingsActivity");
                c.startActivity(i);
            } catch (Throwable t) {
                Toast.makeText(c, "Theme personalization unavailable", Toast.LENGTH_SHORT).show();
            }
        });
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        plp.rightMargin = Ui.dp(c, 8);
        pers.setLayoutParams(plp);
        TextView close = Ui.button(c, "Close", ThemeEngine.accent(), Color.WHITE, v -> dlg.dismiss());
        close.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        btns.addView(pers);
        btns.addView(close);
        box.addView(btns);

        render.run();
        dlg.show();
    }

    public static void openThemesDialog(Context c, Runnable onApplied) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.round(Ui.SURFACE, Ui.OUTLINE_STRONG, Math.max(1, Ui.dp(c, 0.8f)), Ui.dp(c, 24)));
        box.setPadding(Ui.dp(c, 18), Ui.dp(c, 18), Ui.dp(c, 18), Ui.dp(c, 14));
        box.addView(Ui.text(c, "Built-in Themes", 18f, Ui.INK, true));
        box.addView(Ui.text(c, "Offline packs from /product/etc/precust_theme (no root needed)", 11.2f, Ui.INK_SUB, false));
        android.view.View sp = new android.view.View(c);
        sp.setLayoutParams(new LinearLayout.LayoutParams(1, Ui.dp(c, 10)));
        box.addView(sp);

        ScrollView sv = new ScrollView(c);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 360)));
        LinearLayout list = new LinearLayout(c);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list);
        box.addView(sv);

        android.view.View sp2 = new android.view.View(c);
        sp2.setLayoutParams(new LinearLayout.LayoutParams(1, Ui.dp(c, 10)));
        box.addView(sp2);

        AlertDialog dlg = new AlertDialog.Builder(c).setView(box).create();
        if (dlg.getWindow() != null) dlg.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        box.addView(Ui.button(c, "Close", ThemeEngine.accent(), Color.WHITE, v -> dlg.dismiss()));

        String cur = activeId(c);
        for (ThemePack p : PACKS) {
            boolean avail = hasAssets(p);
            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(c, 10), Ui.dp(c, 10), Ui.dp(c, 10), Ui.dp(c, 10));
            row.setBackground(Ui.ripple(c, Ui.SURFACE_HIGH, 14));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = Ui.dp(c, 8);
            row.setLayoutParams(rlp);

            ImageView thumb = new ImageView(c);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setBackground(Ui.round(Ui.SURFACE_TOP, Ui.OUTLINE_STRONG, 1, Ui.dp(c, 10)));
            thumb.setClipToOutline(true);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(Ui.dp(c, 52), Ui.dp(c, 86));
            tlp.rightMargin = Ui.dp(c, 12);
            thumb.setLayoutParams(tlp);
            row.addView(thumb);

            Shell.async(() -> {
                Bitmap b = decodeThumb(p.previewPath, Ui.dp(c, 52));
                if (b != null) Shell.ui(() -> thumb.setImageBitmap(b));
            });

            LinearLayout info = new LinearLayout(c);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            info.addView(Ui.text(c, p.label, 15f, p.id.equals(cur) ? ThemeEngine.accent() : Ui.INK, true));
            info.addView(Ui.text(c, avail ? p.subtitle : "Assets not found", 11.2f, Ui.INK_SUB, false));
            row.addView(info);

            if (p.id.equals(cur)) {
                row.addView(Ui.badge(c, "ACTIVE", Ui.GREEN, 0xFF102417));
            } else if (avail) {
                row.addView(Ui.badge(c, "APPLY", Color.WHITE, ThemeEngine.accent()));
            }
            if (avail) {
                row.setOnClickListener(v -> {
                    dlg.dismiss();
                    Toast.makeText(c, "Applying " + p.label + "...", Toast.LENGTH_SHORT).show();
                    Shell.async(() -> {
                        String msg = applyTheme(c, p.id);
                        Shell.ui(() -> {
                            Toast.makeText(c, msg, Toast.LENGTH_LONG).show();
                            if (onApplied != null) onApplied.run();
                        });
                    });
                });
            }
            list.addView(row);
        }
        dlg.show();
    }

    public static void openPetsDialog(Context c) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.round(Ui.SURFACE, Ui.OUTLINE_STRONG, Math.max(1, Ui.dp(c, 0.8f)), Ui.dp(c, 24)));
        box.setPadding(Ui.dp(c, 18), Ui.dp(c, 18), Ui.dp(c, 18), Ui.dp(c, 14));
        box.addView(Ui.text(c, "Pets Dynamic Wallpapers", 18f, Ui.INK, true));
        box.addView(Ui.text(c, "Saves to Download/Pets & opens Gallery to set live video", 11.2f, Ui.INK_SUB, false));
        android.view.View sp = new android.view.View(c);
        sp.setLayoutParams(new LinearLayout.LayoutParams(1, Ui.dp(c, 10)));
        box.addView(sp);

        ScrollView sv = new ScrollView(c);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 360)));
        LinearLayout list = new LinearLayout(c);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list);
        box.addView(sv);

        android.view.View sp2 = new android.view.View(c);
        sp2.setLayoutParams(new LinearLayout.LayoutParams(1, Ui.dp(c, 10)));
        box.addView(sp2);

        AlertDialog dlg = new AlertDialog.Builder(c).setView(box).create();
        if (dlg.getWindow() != null) dlg.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));

        LinearLayout btns = new LinearLayout(c);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        TextView saveAll = Ui.button(c, "Save All 6", Ui.SURFACE_TOP, Ui.INK, v -> {
            dlg.dismiss();
            Toast.makeText(c, "Saving all Pets videos to Download/Pets...", Toast.LENGTH_SHORT).show();
            Shell.async(() -> {
                int ok = 0;
                for (int i = 1; i <= 6; i++) {
                    if (exportPetVideo(c, i) != null) ok++;
                }
                int finalOk = ok;
                Shell.ui(() -> Toast.makeText(c, "Saved " + finalOk + "/6 to Download/Pets", Toast.LENGTH_LONG).show());
            });
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        slp.rightMargin = Ui.dp(c, 8);
        saveAll.setLayoutParams(slp);
        TextView close = Ui.button(c, "Close", ThemeEngine.accent(), Color.WHITE, v -> dlg.dismiss());
        close.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        btns.addView(saveAll);
        btns.addView(close);
        box.addView(btns);

        int found = 0;
        for (int i = 1; i <= 6; i++) {
            final int idx = i;
            String path = PETS_DIR + "/Pets-Dynamic-Wallpaper-" + i + ".mp4";
            File f = new File(path);
            if (!f.exists()) continue;
            found++;
            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(c, 10), Ui.dp(c, 10), Ui.dp(c, 10), Ui.dp(c, 10));
            row.setBackground(Ui.ripple(c, Ui.SURFACE_HIGH, 14));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = Ui.dp(c, 8);
            row.setLayoutParams(rlp);

            ImageView thumb = new ImageView(c);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setBackground(Ui.round(Ui.SURFACE_TOP, Ui.OUTLINE_STRONG, 1, Ui.dp(c, 10)));
            thumb.setClipToOutline(true);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(Ui.dp(c, 48), Ui.dp(c, 76));
            tlp.rightMargin = Ui.dp(c, 12);
            thumb.setLayoutParams(tlp);
            row.addView(thumb);

            Shell.async(() -> {
                Bitmap b = decodeVideoThumb(path);
                if (b != null) Shell.ui(() -> thumb.setImageBitmap(b));
            });

            LinearLayout info = new LinearLayout(c);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            info.addView(Ui.text(c, "Pets Cat " + i, 14.8f, Ui.INK, true));
            double mb = f.length() / (1024.0 * 1024.0);
            info.addView(Ui.text(c, String.format(Locale.US, "Dynamic video \u00B7 %.1f MB", mb), 11.2f, Ui.INK_SUB, false));
            row.addView(info);
            row.addView(Ui.badge(c, "OPEN", Color.WHITE, ThemeEngine.accent()));

            row.setOnClickListener(v -> {
                dlg.dismiss();
                Toast.makeText(c, "Preparing Pets Cat " + idx + "...", Toast.LENGTH_SHORT).show();
                Shell.async(() -> {
                    Uri u = exportPetVideo(c, idx);
                    Shell.ui(() -> {
                        if (u == null) {
                            Toast.makeText(c, "Export failed", Toast.LENGTH_LONG).show();
                            return;
                        }
                        Toast.makeText(c, "Saved to Download/Pets — tap Set video wallpaper", Toast.LENGTH_LONG).show();
                        try {
                            Intent view = new Intent(Intent.ACTION_VIEW);
                            view.setDataAndType(u, "video/mp4");
                            view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            c.startActivity(view);
                        } catch (Throwable ignored) {}
                    });
                });
            });
            list.addView(row);
        }
        if (found == 0) {
            list.addView(Ui.text(c, "No Pets Dynamic videos found in /product/media/wallpaper/pets_dynamic.", 12.2f, Ui.INK_SUB, false));
        }
        dlg.show();
    }
}
