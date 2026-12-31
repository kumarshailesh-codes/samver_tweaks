package com.samver.tweaks;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.WallpaperManager;
import android.content.ContentValues;
import android.content.ComponentName;
import android.content.Intent;
import android.provider.MediaStore;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

public class MainActivity extends Activity {
    private static final String[] TAB_NAMES = {"Dash", "Display", "Engine", "Tools"};
    private static final int[] TAB_ICONS = {
            R.drawable.ic_tab_home,
            R.drawable.ic_tab_themes,
            R.drawable.ic_cpu,
            R.drawable.ic_tab_system
    };
    private static final int REQ_IMPORT_CONFIG = 103;
    private static final int REQ_PICK_BG = 104;
    private static final String BACKUP_PATH = "/sdcard/Samver/config.json";

    private int activeTab = 0;
    private String activeCat = "Battery";
    private String overlayQuery = "";
    private String globalQuery = "";
    private boolean autoReloadOv = true;
    private List<OverlayRepo.Item> cachedOverlays = null;

    private FrameLayout shellRoot;
    private ImageView bgImage;
    private View bgScrim;
    private LinearLayout root;
    private LinearLayout chipWrap;
    private ImageView settingsBtn;
    private LinearLayout searchWrap;
    private LinearLayout content;
    private ScrollView scroll;
    private TextView pageTitle;
    private View statusDot;
    private TextView statusLabel;
    private EditText globalSearch;
    private TextView searchClear;
    private LinearLayout navBar;
    private LinearLayout[] navItems = new LinearLayout[4];
    private ImageView[] navImgs = new ImageView[4];
    private TextView[] navTxt = new TextView[4];

    // Live dashboard telemetry references (updated every 2s while Dash tab is visible)
    private final Handler liveHandler = new Handler(Looper.getMainLooper());
    private boolean isResumed = false;
    private StudioViews.SparklineView spCpuLit, spCpuBig, spGpu;
    private StudioViews.BarMeterView ramMeter, zramMeter;
    private TextView tvCpuLit, tvCpuBig, tvGpuVal, tvCpuTemp, tvBatMain, tvBatSub, tvRamLbl, tvZramLbl, tvQBypass, tvQBypassSub, tvQHz;
    private LinearLayout tileBypass;

    private final List<SearchEntry> searchIndex = new ArrayList<>();

    private static final class SearchEntry {
        final String title;
        final String subtitle;
        final String keywords;
        final int tab;
        final Runnable action;

        SearchEntry(String title, String subtitle, String keywords, int tab, Runnable action) {
            this.title = title;
            this.subtitle = subtitle;
            this.keywords = (title + " " + subtitle + " " + keywords).toLowerCase(Locale.ROOT);
            this.tab = tab;
            this.action = action;
        }
    }

    private final Runnable liveTick = new Runnable() {
        @Override
        public void run() {
            if (!isResumed || activeTab != 0 || !globalQuery.isEmpty() || spCpuLit == null) return;
            refreshDashTelemetry();
            liveHandler.postDelayed(this, 2200);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String savedFont = getSharedPreferences("samver_theme", MODE_PRIVATE).getString("custom_font", "");
        if (!savedFont.isEmpty()) Ui.setFontPath(savedFont);
        Ui.initFonts();
        ThemeEngine.load(this);
        autoReloadOv = getSharedPreferences("samver_ov", MODE_PRIVATE).getBoolean("auto_reload", true);
        buildSearchIndex();

        shellRoot = new FrameLayout(this);
        shellRoot.setBackgroundColor(Color.BLACK);

        bgImage = new ImageView(this);
        bgImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
        bgImage.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        shellRoot.addView(bgImage);

        bgScrim = new View(this);
        bgScrim.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        shellRoot.addView(bgScrim);

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.TRANSPARENT);
        root.setFocusableInTouchMode(true);
        root.requestFocus();
        shellRoot.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Compact modern header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Ui.dp(this, 20), Ui.dp(this, 44), Ui.dp(this, 16), Ui.dp(this, 8));

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        pageTitle = Ui.text(this, "Samver", 25f, Ui.INK, true);
        pageTitle.setLetterSpacing(-0.02f);
        titleCol.addView(pageTitle);
        header.addView(titleCol);

        chipWrap = new LinearLayout(this);
        chipWrap.setOrientation(LinearLayout.HORIZONTAL);
        chipWrap.setGravity(Gravity.CENTER_VERTICAL);
        chipWrap.setPadding(Ui.dp(this, 11), Ui.dp(this, 6), Ui.dp(this, 11), Ui.dp(this, 6));
        chipWrap.setBackground(Ui.round(ThemeEngine.cardSurface(), ThemeEngine.outlineColor(), Math.max(1, Ui.dp(this, 0.8f)), Ui.dp(this, 18)));
        statusDot = new View(this);
        statusDot.setBackground(Ui.round(Ui.AMBER, 0, 0, Ui.dp(this, 4)));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(this, 7), Ui.dp(this, 7));
        dlp.rightMargin = Ui.dp(this, 6);
        statusDot.setLayoutParams(dlp);
        statusLabel = Ui.text(this, "Checking", 11f, Ui.INK_SUB, true);
        chipWrap.addView(statusDot);
        chipWrap.addView(statusLabel);
        header.addView(chipWrap);

        settingsBtn = new ImageView(this);
        settingsBtn.setImageResource(R.drawable.ic_settings);
        settingsBtn.setColorFilter(Ui.INK);
        int sp = Ui.dp(this, 8);
        settingsBtn.setPadding(sp, sp, sp, sp);
        settingsBtn.setContentDescription("Appearance and OTA settings");
        settingsBtn.setBackground(Ui.round(ThemeEngine.cardSurface(), ThemeEngine.outlineColor(), Math.max(1, Ui.dp(this, 0.8f)), Ui.dp(this, 18)));
        LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 36));
        sblp.leftMargin = Ui.dp(this, 8);
        settingsBtn.setLayoutParams(sblp);
        settingsBtn.setOnClickListener(v -> openSettingsSheet());
        Ui.addPressSpring(settingsBtn);
        header.addView(settingsBtn);
        root.addView(header);

        // Persistent translucent Pill Global Search Bar
        searchWrap = new LinearLayout(this);
        searchWrap.setOrientation(LinearLayout.HORIZONTAL);
        searchWrap.setGravity(Gravity.CENTER_VERTICAL);
        searchWrap.setBackground(Ui.round(ThemeEngine.cardSurface(), ThemeEngine.outlineColor(), Math.max(1, Ui.dp(this, 0.8f)), Ui.dp(this, 24)));
        searchWrap.setPadding(Ui.dp(this, 14), Ui.dp(this, 2), Ui.dp(this, 10), Ui.dp(this, 2));
        LinearLayout.LayoutParams swlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 44));
        swlp.leftMargin = Ui.dp(this, 16);
        swlp.rightMargin = Ui.dp(this, 16);
        swlp.bottomMargin = Ui.dp(this, 10);
        searchWrap.setLayoutParams(swlp);

        ImageView sIcon = new ImageView(this);
        sIcon.setImageResource(R.drawable.ic_search);
        sIcon.setColorFilter(Ui.INK_DIM);
        LinearLayout.LayoutParams silp = new LinearLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18));
        silp.rightMargin = Ui.dp(this, 10);
        sIcon.setLayoutParams(silp);
        searchWrap.addView(sIcon);

        globalSearch = new EditText(this);
        globalSearch.setHint("Search tweaks, Hz, dialer, USB, overlays...");
        globalSearch.setHintTextColor(Ui.INK_DIM);
        globalSearch.setTextColor(Ui.INK);
        globalSearch.setTextSize(13.5f);
        globalSearch.setTypeface(Ui.regular());
        globalSearch.setSingleLine(true);
        globalSearch.setBackground(null);
        globalSearch.setPadding(0, 0, 0, 0);
        globalSearch.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        globalSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                globalQuery = s.toString().trim();
                searchClear.setVisibility(globalQuery.isEmpty() ? View.GONE : View.VISIBLE);
                if (globalQuery.isEmpty()) {
                    switchTab(activeTab);
                } else {
                    renderGlobalSearch(globalQuery);
                }
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        searchWrap.addView(globalSearch);

        searchClear = Ui.text(this, "\u2715", 13f, Ui.INK_SUB, true);
        searchClear.setGravity(Gravity.CENTER);
        searchClear.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30)));
        searchClear.setVisibility(View.GONE);
        searchClear.setOnClickListener(v -> { globalSearch.setText(""); globalSearch.clearFocus(); root.requestFocus(); });
        searchWrap.addView(searchClear);
        root.addView(searchWrap);

        // Body stack: content scrolls underneath the floating round capsule dock
        FrameLayout bodyStack = new FrameLayout(this);
        bodyStack.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        scroll = new ScrollView(this);
        scroll.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(Ui.dp(this, 16), Ui.dp(this, 2), Ui.dp(this, 16), Ui.dp(this, 96));
        scroll.addView(content);
        bodyStack.addView(scroll);

        // True floating stadium-pill 4-Tab Dock (transparent wrapper, zero rectangular bar)
        FrameLayout navWrap = new FrameLayout(this);
        navWrap.setBackgroundColor(Color.TRANSPARENT);
        FrameLayout.LayoutParams nwlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        navWrap.setLayoutParams(nwlp);
        navWrap.setPadding(Ui.dp(this, 22), 0, Ui.dp(this, 22), Ui.dp(this, 14));
        navBar = new LinearLayout(this);
        navBar.setOrientation(LinearLayout.HORIZONTAL);
        navBar.setBackground(Ui.round(0xFF10131C, ThemeEngine.outlineColor(), Math.max(1, Ui.dp(this, 0.9f)), Ui.dp(this, 999)));
        navBar.setElevation(Ui.dp(this, 10));
        navBar.setClipToOutline(true);
        int np = Ui.dp(this, 5);
        navBar.setPadding(np, np, np, np);

        for (int i = 0; i < 4; i++) {
            final int idx = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 7));
            item.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            ImageView iv = new ImageView(this);
            iv.setImageResource(TAB_ICONS[i]);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20));
            ilp.gravity = Gravity.CENTER_HORIZONTAL;
            iv.setLayoutParams(ilp);
            TextView tv = Ui.text(this, TAB_NAMES[i], 10f, Ui.INK_DIM, true);
            tv.setGravity(Gravity.CENTER);
            tv.setSingleLine(true);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tlp.gravity = Gravity.CENTER_HORIZONTAL;
            tlp.topMargin = Ui.dp(this, 2);
            tv.setLayoutParams(tlp);
            item.addView(iv);
            item.addView(tv);
            item.setOnClickListener(v -> {
                if (!globalQuery.isEmpty()) globalSearch.setText("");
                switchTab(idx);
            });
            Ui.addPressSpring(item);
            navItems[i] = item;
            navImgs[i] = iv;
            navTxt[i] = tv;
            navBar.addView(item);
        }
        navWrap.addView(navBar);
        bodyStack.addView(navWrap);
        root.addView(bodyStack);

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = insets.getInsets(WindowInsets.Type.statusBars()).top;
            int bot = insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
            header.setPadding(Ui.dp(this, 20), top + Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 8));
            int dockBot = Math.max(bot, Ui.dp(this, 10)) + Ui.dp(this, 6);
            navWrap.setPadding(Ui.dp(this, 22), 0, Ui.dp(this, 22), dockBot);
            content.setPadding(Ui.dp(this, 16), Ui.dp(this, 2), Ui.dp(this, 16), dockBot + Ui.dp(this, 78));
            return insets;
        });

        setContentView(shellRoot);
        applyBackdrop();
        checkRootBadge();
        switchTab(0);
        HotfixEngine.applyPending(this);
        OtaUpdater.checkAndAutoInstall(this, false, (msg, updated) -> {
            if (updated) toast(msg + " — restart app to apply");
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        isResumed = true;
        if (activeTab == 0 && globalQuery.isEmpty()) {
            liveHandler.removeCallbacks(liveTick);
            liveHandler.postDelayed(liveTick, 600);
        }
    }

    @Override
    protected void onPause() {
        isResumed = false;
        liveHandler.removeCallbacks(liveTick);
        super.onPause();
    }

    private void buildSearchIndex() {
        searchIndex.clear();
        // Dash (0)
        searchIndex.add(new SearchEntry("Live Telemetry & Sparklines", "CPU, GPU, RAM, ZRAM, battery", "cpu gpu ram zram temp clock stats", 0, () -> switchTab(0)));
        searchIndex.add(new SearchEntry("Trim RAM / Drop Caches", "Free Linux page caches", "ram memory cache clean trim", 0, () -> Shell.async(() -> { Shell.run("sync; echo 3 > /proc/sys/vm/drop_caches", 6); toast("Caches trimmed"); })));
        searchIndex.add(new SearchEntry("Reboot to TWRP Recovery", "Boot recovery without power key", "reboot recovery twrp", 0, () -> Ui.sheetDialog(this, "Reboot to TWRP?", "Boots directly into recovery.", "Reboot TWRP", Ui.RED, () -> Shell.async(() -> Shell.run("/system/bin/reboot recovery")))));
        searchIndex.add(new SearchEntry("Reboot System", "Clean restart", "reboot restart system", 0, () -> Ui.sheetDialog(this, "Reboot System?", "Device will restart cleanly.", "Reboot", ThemeEngine.accent(), () -> Shell.async(() -> Shell.run("/system/bin/reboot")))));
        searchIndex.add(new SearchEntry("Reboot Bootloader", "Enter fastboot", "fastboot bootloader", 0, () -> Ui.sheetDialog(this, "Reboot to Fastboot?", "Useful for flashing.", "Fastboot", ThemeEngine.accent(), () -> Shell.async(() -> Shell.run("/system/bin/reboot bootloader")))));

        // Display (1)
        searchIndex.add(new SearchEntry("Refresh Rate", "Auto / 60 / 90 / 120 Hz", "hz fps refresh rate 60 90 120", 1, () -> switchTab(1)));
        searchIndex.add(new SearchEntry("Animation Scale", "0.5x / 0.75x / 1.0x / 1.5x", "animation speed scale transition", 1, () -> switchTab(1)));
        searchIndex.add(new SearchEntry("Smallest Width (DPI)", "360 / 392 / 411 / 440 / Stock", "dpi density smallest width", 1, () -> switchTab(1)));
        searchIndex.add(new SearchEntry("DC Dimming", "Low-brightness anti-flicker", "dc dimming flicker pwm display", 1, () -> switchTab(1)));
        searchIndex.add(new SearchEntry("Reading Mode", "Warm paper eyecare", "reading paper warm eye night", 1, () -> switchTab(1)));
        searchIndex.add(new SearchEntry("Always-On Display (AOD)", "AOD toggle, mode, styles, glow", "aod always on display clock edge glow", 1, () -> switchTab(1)));
        searchIndex.add(new SearchEntry("Control Center & Glass", "Bionic Glass / Classic Blur / Off", "bionic glass blur control center shade", 1, () -> switchTab(1)));
        searchIndex.add(new SearchEntry("High-Tier Blur (Level 3)", "Max valid HOS4 blur tier", "high tier blur level computility", 1, () -> switchTab(1)));
        searchIndex.add(new SearchEntry("Restart SystemUI", "Reload blur, overlays, glass", "restart kill systemui reload", 1, () -> Shell.async(() -> { Shell.run("/system/bin/killall com.android.systemui", 6); toast("SystemUI restarted"); })));
        searchIndex.add(new SearchEntry("Recents Layout", "Vertical / Horizontal / Stacked", "recents task stack launcher", 1, () -> switchTab(1)));
        searchIndex.add(new SearchEntry("Screen Color Profile", "Natural / Vivid / Auto Pro", "color profile srgb p3 vivid natural", 1, () -> switchTab(1)));
        searchIndex.add(new SearchEntry("Font Library", "Live preview /product/fonts", "font typography serif misans", 1, this::openFontPicker));
        searchIndex.add(new SearchEntry("Built-in Themes", "Harry Potter, Limitless, Classic, Stock", "theme harry potter limitless classic icons lockscreen aod bootanimation", 1, () -> BuiltInThemes.openThemesDialog(this, () -> switchTab(activeTab))));
        searchIndex.add(new SearchEntry("Pets Dynamic Wallpapers", "Cat 1-6 live video wallpapers", "pets cat dynamic live video wallpaper", 1, () -> BuiltInThemes.openPetsDialog(this)));
        searchIndex.add(new SearchEntry("System Wallpapers", "Built-in photo & live video gallery", "system wallpaper gallery photos videos home lock personalization", 1, () -> BuiltInThemes.openSystemWallpapersDialog(this)));
        searchIndex.add(new SearchEntry("Monet Wallpaper Accent", "Match wallpaper + glass intensity", "monet accent wallpaper theme color", 1, () -> switchTab(1)));
        searchIndex.add(new SearchEntry("SmoothCorner & MiShadow", "Squircle corners & depth shadows", "smoothcorner mishadow corner shadow freeform", 1, () -> switchTab(1)));
        searchIndex.add(new SearchEntry("Navigation Bar & Gesture Pill", "Gesture / Immersive / 3-Button", "navbar gesture pill immersive three button", 1, () -> switchTab(1)));
        searchIndex.add(new SearchEntry("Super Island", "Dynamic pill notifications & shader", "island dynamic pill shader animation", 1, () -> switchTab(1)));
        searchIndex.add(new SearchEntry("Clock Seconds & Status Icons", "Hide alarm, NFC, BT, GPS, VoLTE", "clock seconds status bar blacklist hide icon", 1, () -> switchTab(1)));
        searchIndex.add(new SearchEntry("Verified Overlays", "Battery, Signal, Wi-Fi, Volume, VoLTE", "overlay battery signal wifi navbar volume volte vowifi fakebudy ios", 1, () -> switchTab(1)));

        // Engine (2)
        searchIndex.add(new SearchEntry("Bypass Charging", "Direct USB power (0% battery wear)", "bypass charging direct usb", 2, () -> switchTab(2)));
        searchIndex.add(new SearchEntry("Stop USB Input (Suspend)", "Force battery discharge", "suspend usb input charge stop", 2, () -> switchTab(2)));
        searchIndex.add(new SearchEntry("Charge Limit", "80% / 85% / 90% / 100%", "charge limit 80 85 90 protect battery", 2, () -> switchTab(2)));
        searchIndex.add(new SearchEntry("Power Profile Engine", "Balanced / Battery / Performance / Gaming", "profile governor gaming performance battery balanced", 2, () -> switchTab(2)));
        searchIndex.add(new SearchEntry("Per-App Profile Rules", "Auto profile per app", "per app profile rules auto engine", 2, () -> openPerAppPicker("Per-App Profile")));
        searchIndex.add(new SearchEntry("Per-App Refresh Rate", "Lock 60/90/120 Hz per app", "per app refresh rate hz lock", 2, this::openPerAppHzPicker));
        searchIndex.add(new SearchEntry("Smart Background Dexopt", "Auto-compile top 5 used apps", "smart dexopt compile art background", 2, () -> switchTab(2)));
        searchIndex.add(new SearchEntry("Night Mode (23:00-07:00)", "Overnight 60 Hz + Battery", "night mode sleep schedule", 2, () -> switchTab(2)));
        searchIndex.add(new SearchEntry("Low Battery (<20%) Saver", "Auto saver under 20%", "low battery saver 20", 2, () -> switchTab(2)));
        searchIndex.add(new SearchEntry("Thermal Guard", "Steps down CPU6-7 at 68C/42C", "thermal guard heat throttle cpu temp", 2, () -> switchTab(2)));
        searchIndex.add(new SearchEntry("Auto Deep Doze", "Force idle on screen off", "doze deep idle standby", 2, () -> switchTab(2)));
        searchIndex.add(new SearchEntry("Auto QuietKill", "Close idle apps on screen off", "quietkill kill background ram", 2, () -> switchTab(2)));
        searchIndex.add(new SearchEntry("Smart Night Charging", "Slows overnight top-off", "night charging slow", 2, () -> switchTab(2)));
        searchIndex.add(new SearchEntry("Charging Animation", "HyperOS charge wave", "charging animation wave", 2, () -> switchTab(2)));
        searchIndex.add(new SearchEntry("Per-App Internet Blocker", "Firewall via iptables/ip6tables", "firewall internet block iptables network", 2, this::openNetBlockPicker));

        // Tools (3)
        searchIndex.add(new SearchEntry("Default Dialer", "Switch Stock MIUI / Ghosuto Dialer", "dialer phone call ghosuto contacts role", 3, () -> switchTab(3)));
        searchIndex.add(new SearchEntry("USB Mode", "MTP+ADB / Tether / ADB / Charge", "usb mtp adb tether file transfer charge", 3, () -> switchTab(3)));
        searchIndex.add(new SearchEntry("Private DNS", "Off / Auto / 1.1.1.1 / AdGuard", "dns adguard cloudflare 1.1.1.1 adblock", 3, () -> switchTab(3)));
        searchIndex.add(new SearchEntry("Keep GMS & FCM Unfrozen", "Whitelist Play Services push", "gms fcm push play services unfreeze whatsapp", 3, () -> switchTab(3)));
        searchIndex.add(new SearchEntry("Global Background Push", "Disable aggressive background idle", "global push background power mode", 3, () -> switchTab(3)));
        searchIndex.add(new SearchEntry("Wake GMS / Push Heartbeat", "Trigger MCS/GCM reconnect", "wake gms heartbeat fcm", 3, () -> Shell.async(() -> { Shell.run("dumpsys deviceidle whitelist +com.google.android.gms +com.android.vending; cmd appops set com.google.android.gms RUN_ANY_IN_BACKGROUND allow; am broadcast -a com.google.android.intent.action.MCS_HEARTBEAT; am broadcast -a com.google.android.intent.action.GCM_RECONNECT", 12); toast("GMS / Push woken"); })));
        searchIndex.add(new SearchEntry("Torch Intensity", "LED brightness slider 20-500", "torch flashlight led brightness", 3, () -> switchTab(3)));
        searchIndex.add(new SearchEntry("Mute Camera Shutter", "Silent camera photo/video", "camera shutter mute sound", 3, () -> switchTab(3)));
        searchIndex.add(new SearchEntry("Per-App Dexopt", "Manual verify / profile / speed compile", "dexopt compile speed verify profile app", 3, this::openPerAppDexoptDialog));
        searchIndex.add(new SearchEntry("Per-App Cache Cleaner", "Safe cache cleanup", "cache cleaner clear storage", 3, this::openCacheCleanerDialog));
        searchIndex.add(new SearchEntry("Floating Live Pill", "Overlay Hz, CPU temp, RAM", "floating pill overlay fps temp monitor", 3, () -> switchTab(3)));
        searchIndex.add(new SearchEntry("Grab Tester Logs", "Save logcat, dmesg, tombstones", "logs logcat dmesg tombstone bugreport tester", 3, () -> Shell.async(this::grabTesterLogs)));
        searchIndex.add(new SearchEntry("Export / Import Config (.json)", "Backup & restore Samver settings", "backup restore export import json config", 3, () -> switchTab(3)));
        searchIndex.add(new SearchEntry("Manage Apps", "Open Android app settings", "manage apps uninstall", 3, () -> { try { startActivity(new Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)); } catch (Throwable ignored) {} }));
        searchIndex.add(new SearchEntry("Appearance, Backdrop & OTA", "Theme presets, anime/hero/wallpaper backdrop, blur, auto-updater", "theme preset neutral stone matcha gothic y2k backdrop wallpaper anime hero guardians custom blur scrim opacity ota update hotfix settings gear", 0, this::openSettingsSheet));
    }

    private void renderGlobalSearch(String qRaw) {
        liveHandler.removeCallbacks(liveTick);
        String q = qRaw.toLowerCase(Locale.ROOT);
        content.removeAllViews();
        scroll.scrollTo(0, 0);
        content.addView(Ui.sectionLabel(this, "Search Results"));
        LinearLayout card = Ui.groupCard(this);
        int hits = 0;
        for (SearchEntry e : searchIndex) {
            if (!e.keywords.contains(q)) continue;
            if (hits > 0) card.addView(Ui.insetDivider(this, 14));
            hits++;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
            row.setBackground(Ui.ripple(this, Color.TRANSPARENT, 0));
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            col.addView(Ui.text(this, e.title, 14.5f, Ui.INK, true));
            col.addView(Ui.text(this, e.subtitle, 11.2f, Ui.INK_SUB, false));
            row.addView(col);
            row.addView(Ui.badge(this, TAB_NAMES[e.tab], ThemeEngine.accent(), Ui.SURFACE_HIGH));
            row.setOnClickListener(v -> {
                globalSearch.setText("");
                e.action.run();
            });
            card.addView(row);
        }
        if (hits == 0) {
            TextView empty = Ui.text(this, "No matches for \"" + qRaw + "\".", 13f, Ui.INK_SUB, false);
            empty.setPadding(Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18));
            card.addView(empty);
        }
        content.addView(card);
    }

    private void checkRootBadge() {
        Shell.async(() -> {
            boolean ok = Shell.hasRoot();
            boolean su = Shell.isRooted();
            Shell.ui(() -> {
                statusDot.setBackground(Ui.round(ok ? Ui.GREEN : Ui.RED, 0, 0, Ui.dp(this, 4)));
                statusLabel.setText(su ? "Root" : (ok ? "Active" : "No Access"));
                statusLabel.setTextColor(ok ? Ui.INK : Ui.RED);
            });
        });
    }

    private void refreshNavChrome() {
        if (chipWrap != null) chipWrap.setBackground(Ui.round(ThemeEngine.cardSurface(), ThemeEngine.outlineColor(), Math.max(1, Ui.dp(this, 0.8f)), Ui.dp(this, 18)));
        if (settingsBtn != null) settingsBtn.setBackground(Ui.round(ThemeEngine.cardSurface(), ThemeEngine.outlineColor(), Math.max(1, Ui.dp(this, 0.8f)), Ui.dp(this, 18)));
        if (searchWrap != null) searchWrap.setBackground(Ui.round(ThemeEngine.cardSurface(), ThemeEngine.outlineColor(), Math.max(1, Ui.dp(this, 0.8f)), Ui.dp(this, 24)));
        if (navBar != null) navBar.setBackground(Ui.round(0xFF10131C, ThemeEngine.outlineColor(), Math.max(1, Ui.dp(this, 0.9f)), Ui.dp(this, 999)));
        for (int i = 0; i < 4; i++) {
            boolean act = i == activeTab;
            navItems[i].setBackground(act
                    ? Ui.round(ThemeEngine.accentSoft(), 0, 0, Ui.dp(this, 999))
                    : new ColorDrawable(Color.TRANSPARENT));
            navImgs[i].setColorFilter(act ? ThemeEngine.accent() : Ui.INK_DIM);
            navTxt[i].setTextColor(act ? Ui.INK : Ui.INK_DIM);
        }
    }

    private void applyBackdrop() {
        String mode = ThemeEngine.backdrop();
        int scrimAlpha = Math.round((ThemeEngine.scrimPct() / 100f) * 255f);
        if ("oled".equals(mode)) {
            bgImage.setImageDrawable(null);
            bgScrim.setBackgroundColor(Color.BLACK);
            return;
        }
        bgScrim.setBackgroundColor(Color.argb(scrimAlpha, 5, 7, 13));
        final int blurPct = ThemeEngine.blurPct();
        final String customPath = ThemeEngine.customBgPath();
        Shell.async(() -> {
            Bitmap bm = null;
            try {
                if ("anime_neon".equals(mode)) {
                    bm = decodeResScaled(R.drawable.bg_anime_neon, 540, 1200);
                } else if ("crimson_hero".equals(mode)) {
                    bm = decodeResScaled(R.drawable.bg_crimson_hero, 540, 1200);
                } else if ("guardians".equals(mode)) {
                    bm = decodeResScaled(R.drawable.bg_guardians, 540, 1200);
                } else if ("custom".equals(mode) && !customPath.isEmpty() && new File(customPath).exists()) {
                    bm = decodeFileScaled(customPath, 540, 1200);
                } else if ("wallpaper".equals(mode)) {
                    Drawable wd = WallpaperManager.getInstance(this).getDrawable();
                    if (wd != null) {
                        bm = Bitmap.createBitmap(270, 600, Bitmap.Config.ARGB_8888);
                        Canvas cv = new Canvas(bm);
                        wd.setBounds(0, 0, 270, 600);
                        wd.draw(cv);
                    }
                }
            } catch (Throwable ignored) {}
            if (bm == null) bm = decodeResScaled(R.drawable.bg_anime_neon, 540, 1200);
            if (bm != null && blurPct > 4) {
                int r = Math.max(1, Math.min(20, Math.round((blurPct / 100f) * 16f)));
                int tw = Math.max(96, bm.getWidth() / 2);
                int th = Math.max(192, bm.getHeight() / 2);
                Bitmap small = Bitmap.createScaledBitmap(bm, tw, th, true);
                bm = fastBlur(small, r);
            }
            final Bitmap finalBm = bm;
            Shell.ui(() -> {
                if (finalBm != null && bgImage != null) bgImage.setImageBitmap(finalBm);
            });
        });
    }

    private Bitmap decodeResScaled(int resId, int maxW, int maxH) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeResource(getResources(), resId, o);
        o.inSampleSize = calcSample(o.outWidth, o.outHeight, maxW, maxH);
        o.inJustDecodeBounds = false;
        return BitmapFactory.decodeResource(getResources(), resId, o);
    }

    private Bitmap decodeFileScaled(String path, int maxW, int maxH) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, o);
        o.inSampleSize = calcSample(o.outWidth, o.outHeight, maxW, maxH);
        o.inJustDecodeBounds = false;
        return BitmapFactory.decodeFile(path, o);
    }

    private static int calcSample(int w, int h, int maxW, int maxH) {
        int s = 1;
        while ((w / s) > maxW * 2 || (h / s) > maxH * 2) s *= 2;
        return s;
    }

    // Fast multi-pass box blur (approximates Gaussian cleanly with zero external deps)
    private static Bitmap fastBlur(Bitmap src, int radius) {
        Bitmap out = src.copy(Bitmap.Config.ARGB_8888, true);
        int w = out.getWidth(), h = out.getHeight();
        int[] pix = new int[w * h];
        int[] tmp = new int[w * h];
        out.getPixels(pix, 0, w, 0, 0, w, h);
        for (int pass = 0; pass < 2; pass++) {
            for (int y = 0; y < h; y++) {
                int rSum = 0, gSum = 0, bSum = 0, cnt = 0;
                int row = y * w;
                for (int x = -radius; x <= radius; x++) {
                    int px = pix[row + Math.max(0, Math.min(w - 1, x))];
                    rSum += (px >> 16) & 0xFF; gSum += (px >> 8) & 0xFF; bSum += px & 0xFF; cnt++;
                }
                for (int x = 0; x < w; x++) {
                    tmp[row + x] = 0xFF000000 | ((rSum / cnt) << 16) | ((gSum / cnt) << 8) | (bSum / cnt);
                    int rem = pix[row + Math.max(0, x - radius)];
                    int add = pix[row + Math.min(w - 1, x + radius + 1)];
                    rSum += ((add >> 16) & 0xFF) - ((rem >> 16) & 0xFF);
                    gSum += ((add >> 8) & 0xFF) - ((rem >> 8) & 0xFF);
                    bSum += (add & 0xFF) - (rem & 0xFF);
                }
            }
            for (int x = 0; x < w; x++) {
                int rSum = 0, gSum = 0, bSum = 0, cnt = 0;
                for (int y = -radius; y <= radius; y++) {
                    int px = tmp[Math.max(0, Math.min(h - 1, y)) * w + x];
                    rSum += (px >> 16) & 0xFF; gSum += (px >> 8) & 0xFF; bSum += px & 0xFF; cnt++;
                }
                for (int y = 0; y < h; y++) {
                    pix[y * w + x] = 0xFF000000 | ((rSum / cnt) << 16) | ((gSum / cnt) << 8) | (bSum / cnt);
                    int rem = tmp[Math.max(0, y - radius) * w + x];
                    int add = tmp[Math.min(h - 1, y + radius + 1) * w + x];
                    rSum += ((add >> 16) & 0xFF) - ((rem >> 16) & 0xFF);
                    gSum += ((add >> 8) & 0xFF) - ((rem >> 8) & 0xFF);
                    bSum += (add & 0xFF) - (rem & 0xFF);
                }
            }
        }
        out.setPixels(pix, 0, w, 0, 0, w, h);
        return out;
    }

    private void openSettingsSheet() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.round(0xF012141B, ThemeEngine.outlineColor(), Math.max(1, Ui.dp(this, 0.9f)), Ui.dp(this, 26)));
        box.setPadding(Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 16));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout hCol = new LinearLayout(this);
        hCol.setOrientation(LinearLayout.VERTICAL);
        hCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        hCol.addView(Ui.text(this, "Appearance & OTA", 18.5f, Ui.INK, true));
        hCol.addView(Ui.text(this, "Theme tokens, backdrops, backups & auto-updates", 11f, Ui.INK_SUB, false));
        head.addView(hCol);
        head.addView(Ui.badge(this, "v" + OtaUpdater.currentVersionName(this), ThemeEngine.accent(), ThemeEngine.elevatedSurface()));
        box.addView(head);
        gap(box, 12);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 430)));
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        sv.addView(body);
        box.addView(sv);

        AlertDialog dlg = new AlertDialog.Builder(this).setView(box).create();
        if (dlg.getWindow() != null) dlg.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));

        // 1. Theme Presets
        body.addView(Ui.sectionLabel(this, "Theme Preset"));
        HorizontalScrollView pScroll = new HorizontalScrollView(this);
        pScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout pRow = new LinearLayout(this);
        pRow.setOrientation(LinearLayout.HORIZONTAL);
        pRow.setPadding(0, 0, 0, Ui.dp(this, 8));
        for (String pr : ThemeEngine.PRESETS) {
            boolean act = pr.equals(ThemeEngine.preset());
            TextView ch = Ui.text(this, pr, 12f, act ? Color.WHITE : Ui.INK_SUB, true);
            ch.setPadding(Ui.dp(this, 13), Ui.dp(this, 8), Ui.dp(this, 13), Ui.dp(this, 8));
            ch.setBackground(Ui.round(act ? ThemeEngine.accent() : Ui.SURFACE_HIGH, ThemeEngine.outlineColor(), 1, Ui.dp(this, 16)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = Ui.dp(this, 7);
            ch.setLayoutParams(lp);
            ch.setOnClickListener(v -> {
                ThemeEngine.setPreset(this, pr);
                applyBackdrop();
                refreshNavChrome();
                switchTab(activeTab);
                dlg.dismiss();
                openSettingsSheet();
            });
            pRow.addView(ch);
        }
        pScroll.addView(pRow);
        body.addView(pScroll);

        // 2. Backdrop Gallery (2 rows x 3 cols)
        body.addView(Ui.sectionLabel(this, "Backdrop Wallpaper"));
        for (int r = 0; r < 2; r++) {
            LinearLayout br = new LinearLayout(this);
            br.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams brlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            brlp.bottomMargin = Ui.dp(this, 7);
            br.setLayoutParams(brlp);
            for (int c = 0; c < 3; c++) {
                int idx = r * 3 + c;
                String key = ThemeEngine.BACKDROPS[idx];
                String lbl = ThemeEngine.BACKDROP_LABELS[idx];
                boolean act = key.equals(ThemeEngine.backdrop());
                TextView ch = Ui.text(this, lbl, 11.2f, act ? Color.WHITE : Ui.INK_SUB, true);
                ch.setGravity(Gravity.CENTER);
                ch.setSingleLine(true);
                ch.setPadding(Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10));
                ch.setBackground(Ui.round(act ? ThemeEngine.accent() : Ui.SURFACE_HIGH, ThemeEngine.outlineColor(), 1, Ui.dp(this, 12)));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (c < 2) clp.rightMargin = Ui.dp(this, 7);
                ch.setLayoutParams(clp);
                ch.setOnClickListener(v -> {
                    if ("custom".equals(key)) {
                        dlg.dismiss();
                        openFilePicker(REQ_PICK_BG, new String[]{"image/*"});
                        return;
                    }
                    ThemeEngine.setBackdrop(this, key);
                    applyBackdrop();
                    refreshNavChrome();
                    switchTab(activeTab);
                    dlg.dismiss();
                    openSettingsSheet();
                });
                br.addView(ch);
            }
            body.addView(br);
        }

        // 3. Backdrop Depth & Opacity Sliders
        LinearLayout slCard = Ui.groupCard(this);
        slCard.addView(Ui.sliderRow(this, "Backdrop Blur", ThemeEngine.blurPct(), null, pct -> {
            ThemeEngine.setBlurPct(this, pct);
            applyBackdrop();
        }));
        slCard.addView(Ui.insetDivider(this, 14));
        slCard.addView(Ui.sliderRow(this, "Readability Scrim", ThemeEngine.scrimPct(),
                pct -> bgScrim.setBackgroundColor(Color.argb(Math.round((Math.max(20, Math.min(92, pct)) / 100f) * 255f), 5, 7, 13)),
                pct -> ThemeEngine.setScrimPct(this, pct)));
        slCard.addView(Ui.insetDivider(this, 14));
        slCard.addView(Ui.sliderRow(this, "Card Opacity", ThemeEngine.cardOpacityPct(), null, pct -> {
            ThemeEngine.setCardOpacityPct(this, pct);
            refreshNavChrome();
            switchTab(activeTab);
        }));
        body.addView(slCard);

        // 4. Shortcuts
        body.addView(Ui.sectionLabel(this, "Typography & Backup"));
        LinearLayout scCard = Ui.groupCard(this);
        scCard.addView(Ui.actionRow(this, R.drawable.ic_tab_themes, 0, "Font Library", "Live preview", v -> { dlg.dismiss(); openFontPicker(); }));
        scCard.addView(Ui.insetDivider(this, 60));
        scCard.addView(Ui.actionRow(this, R.drawable.ic_backup, 0, "Export Config (.json)", "/sdcard/Samver", v -> Shell.async(this::backupConfig)));
        scCard.addView(Ui.insetDivider(this, 60));
        scCard.addView(Ui.actionRow(this, R.drawable.ic_backup, 0, "Import Config (.json)", "Pick file", v -> { dlg.dismiss(); openFilePicker(REQ_IMPORT_CONFIG, new String[]{"application/json", "text/plain", "*/*"}); }));
        body.addView(scCard);

        // 5. Inbuilt OTA Auto-Updater & Runtime Hotfix
        body.addView(Ui.sectionLabel(this, "OTA & Hotfix Engine"));
        LinearLayout otaCard = Ui.groupCard(this);
        otaCard.addView(Ui.switchRow(this, R.drawable.ic_refresh, 0, "Auto-Update on Boot & Open",
                "Verifies SHA-256 & signing cert silently", OtaUpdater.isAutoEnabled(this),
                v -> OtaUpdater.setAutoEnabled(this, v)));
        otaCard.addView(Ui.insetDivider(this, 60));
        LinearLayout otaInfo = new LinearLayout(this);
        otaInfo.setOrientation(LinearLayout.VERTICAL);
        otaInfo.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 12));
        TextView otaStatusTv = Ui.text(this, "Status: " + OtaUpdater.getLastStatus(this), 11.5f, Ui.INK_SUB, false);
        TextView hfTv = Ui.numText(this, "Runtime Hotfix: v" + HotfixEngine.appliedVersion(this) + " / v" + HotfixEngine.LATEST_HOTFIX, 11f, Ui.GREEN, true);
        gap(otaInfo, 2);
        otaInfo.addView(otaStatusTv);
        gap(otaInfo, 3);
        otaInfo.addView(hfTv);
        gap(otaInfo, 10);
        otaInfo.addView(Ui.button(this, "Check for Updates Now", ThemeEngine.accent(), Color.WHITE, v -> {
            otaStatusTv.setText("Status: Checking GitHub Releases...");
            OtaUpdater.checkAndAutoInstall(this, true, (msg, updated) -> Shell.ui(() -> {
                otaStatusTv.setText("Status: " + msg);
                if (updated) toast(msg + " — reopen app");
            }));
        }));
        otaCard.addView(otaInfo);
        body.addView(otaCard);

        TextView credit = Ui.text(this, "Created by Samver (@samver08)", 10.5f, Ui.INK_DIM, false);
        credit.setGravity(Gravity.CENTER);
        credit.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 8));
        body.addView(credit);

        gap(box, 10);
        box.addView(Ui.button(this, "Done", ThemeEngine.accent(), Color.WHITE, v -> dlg.dismiss()));
        dlg.show();
    }

    private void switchTab(int idx) {
        activeTab = idx;
        liveHandler.removeCallbacks(liveTick);
        String[] titles = {"Samver", "Display", "Engine", "Tools"};
        pageTitle.setText(titles[idx]);
        refreshNavChrome();
        content.removeAllViews();
        scroll.scrollTo(0, 0);
        spCpuLit = null; spCpuBig = null; spGpu = null;
        switch (idx) {
            case 0: buildDash(); break;
            case 1: buildDisplay(); break;
            case 2: buildEngine(); break;
            case 3: buildTools(); break;
        }
        if (idx == 0 && isResumed && globalQuery.isEmpty()) {
            liveHandler.postDelayed(liveTick, 120);
        }
    }

    private void toast(String msg) {
        Shell.ui(() -> Toast.makeText(this, msg, Toast.LENGTH_SHORT).show());
    }

    private void gap(LinearLayout p, float dp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, dp), Ui.dp(this, dp)));
        p.addView(v);
    }

    private void openFilePicker(int reqCode, String[] mimes) {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            if (mimes != null && mimes.length > 0) i.putExtra(Intent.EXTRA_MIME_TYPES, mimes);
            startActivityForResult(i, reqCode);
        } catch (Throwable t) {
            toast("No file picker: " + t.getMessage());
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        Shell.async(() -> {
            if (req == REQ_PICK_BG) {
                try (InputStream is = getContentResolver().openInputStream(uri)) {
                    if (is == null) { toast("Could not open image"); return; }
                    Bitmap raw = BitmapFactory.decodeStream(is);
                    if (raw == null) { toast("Invalid image file"); return; }
                    int maxDim = 1440;
                    int rw = raw.getWidth(), rh = raw.getHeight();
                    if (rw > maxDim || rh > maxDim) {
                        float sc = Math.min((float) maxDim / rw, (float) maxDim / rh);
                        raw = Bitmap.createScaledBitmap(raw, Math.max(1, Math.round(rw * sc)), Math.max(1, Math.round(rh * sc)), true);
                    }
                    File out = new File(getFilesDir(), "custom_bg.jpg");
                    try (FileOutputStream fos = new FileOutputStream(out)) {
                        raw.compress(Bitmap.CompressFormat.JPEG, 86, fos);
                    }
                    ThemeEngine.setCustomBgPath(this, out.getAbsolutePath());
                    ThemeEngine.setBackdrop(this, "custom");
                    Shell.ui(() -> { applyBackdrop(); refreshNavChrome(); switchTab(activeTab); toast("Custom backdrop applied"); });
                } catch (Throwable t) {
                    toast("Backdrop error: " + t.getMessage());
                }
                return;
            }
            String text = readUriText(uri);
            if (text == null || text.isEmpty()) {
                toast("Could not read selected file");
                return;
            }
            if (req == REQ_IMPORT_CONFIG) applyConfigJson(text);
        });
    }

    private String readUriText(Uri uri) {
        try (InputStream is = getContentResolver().openInputStream(uri)) {
            if (is == null) return null;
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0) {
                bos.write(buf, 0, n);
                if (bos.size() > 512 * 1024) break;
            }
            return bos.toString("UTF-8");
        } catch (Throwable t) {
            return null;
        }
    }

    private String readRomBuildLabel() {
        String inc = Shell.getProp("ro.mi.xms.version.incremental", "");
        if (inc.isEmpty() || "?".equals(inc)) inc = Build.VERSION.INCREMENTAL;
        if (inc == null || inc.isEmpty()) inc = "Samver";
        return inc;
    }

    // ==================== TAB 0: DASH (Telemetry + Quick Grid) ====================
    private void buildDash() {
        // Hero SoC Sparkline Card
        LinearLayout socCard = Ui.groupCard(this);
        socCard.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));

        LinearLayout socHead = new LinearLayout(this);
        socHead.setOrientation(LinearLayout.HORIZONTAL);
        socHead.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout shL = new LinearLayout(this);
        shL.setOrientation(LinearLayout.VERTICAL);
        shL.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        shL.addView(Ui.text(this, "Snapdragon 750G", 15.5f, Ui.INK, true));
        shL.addView(Ui.text(this, "Mi 10i 5G \u00B7 HyperOS 4 \u00B7 " + PowerEngine.getActiveProfile(this), 11.2f, Ui.INK_SUB, false));
        socHead.addView(shL);
        tvCpuTemp = Ui.badge(this, "--\u00B0C", Ui.GREEN, Ui.SURFACE_HIGH);
        socHead.addView(tvCpuTemp);
        socCard.addView(socHead);
        gap(socCard, 12);

        // 3 Sparkline Columns: CPU0-5, CPU6-7, Adreno GPU
        LinearLayout sparkRow = new LinearLayout(this);
        sparkRow.setOrientation(LinearLayout.HORIZONTAL);
        spCpuLit = new StudioViews.SparklineView(this, ThemeEngine.accent(), 1850f);
        spCpuBig = new StudioViews.SparklineView(this, Ui.GREEN, 2250f);
        spGpu = new StudioViews.SparklineView(this, Ui.AMBER, 660f);
        tvCpuLit = Ui.numText(this, "-- MHz", 13f, Ui.INK, true);
        tvCpuBig = Ui.numText(this, "-- MHz", 13f, Ui.INK, true);
        tvGpuVal = Ui.numText(this, "-- MHz", 13f, Ui.INK, true);
        sparkRow.addView(sparkMini("LITTLE 0-5", tvCpuLit, spCpuLit, 0));
        sparkRow.addView(sparkMini("BIG 6-7", tvCpuBig, spCpuBig, 6));
        sparkRow.addView(sparkMini("ADRENO", tvGpuVal, spGpu, 6));
        socCard.addView(sparkRow);
        content.addView(socCard);

        // Memory & Battery Telemetry Card
        LinearLayout memCard = Ui.groupCard(this);
        memCard.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
        LinearLayout ramTop = new LinearLayout(this);
        ramTop.setOrientation(LinearLayout.HORIZONTAL);
        ramTop.addView(Ui.text(this, "Memory (RAM)", 12.5f, Ui.INK_SUB, true));
        View rs = new View(this); rs.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f)); ramTop.addView(rs);
        tvRamLbl = Ui.numText(this, "-- / -- GB", 11.5f, Ui.INK, true);
        ramTop.addView(tvRamLbl);
        memCard.addView(ramTop);
        gap(memCard, 6);
        ramMeter = new StudioViews.BarMeterView(this, ThemeEngine.accent());
        ramMeter.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 6)));
        memCard.addView(ramMeter);
        gap(memCard, 12);
        LinearLayout zTop = new LinearLayout(this);
        zTop.setOrientation(LinearLayout.HORIZONTAL);
        zTop.addView(Ui.text(this, "ZRAM Swap", 12.5f, Ui.INK_SUB, true));
        View zs = new View(this); zs.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f)); zTop.addView(zs);
        tvZramLbl = Ui.numText(this, "--", 11.5f, Ui.INK, true);
        zTop.addView(tvZramLbl);
        memCard.addView(zTop);
        gap(memCard, 6);
        zramMeter = new StudioViews.BarMeterView(this, Ui.GREEN);
        zramMeter.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 6)));
        memCard.addView(zramMeter);
        gap(memCard, 12);
        memCard.addView(Ui.insetDivider(this, 0));
        gap(memCard, 10);
        LinearLayout batRow = new LinearLayout(this);
        batRow.setOrientation(LinearLayout.HORIZONTAL);
        batRow.setGravity(Gravity.CENTER_VERTICAL);
        tvBatMain = Ui.numText(this, "--%  \u00B7  -- mA", 14f, Ui.INK, true);
        tvBatMain.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tvBatSub = Ui.numText(this, "Good \u00B7 -- mV \u00B7 --\u00B0C", 11f, Ui.INK_SUB, false);
        batRow.addView(tvBatMain);
        batRow.addView(tvBatSub);
        memCard.addView(batRow);
        content.addView(memCard);

        // 2x2 Quick Action Tiles
        content.addView(Ui.sectionLabel(this, "Quick Actions"));
        LinearLayout qRow1 = new LinearLayout(this);
        qRow1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams qr1lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qr1lp.bottomMargin = Ui.dp(this, 10);
        qRow1.setLayoutParams(qr1lp);

        final boolean[] bypState = {false};
        tileBypass = quickTile(R.drawable.ic_bolt, "Bypass", "Checking...");
        TextView[] bypTvs = (TextView[]) tileBypass.getTag();
        tvQBypass = bypTvs[0];
        tvQBypassSub = bypTvs[1];
        LinearLayout.LayoutParams tl1 = new LinearLayout.LayoutParams(0, Ui.dp(this, 78), 1f);
        tl1.rightMargin = Ui.dp(this, 5);
        tileBypass.setLayoutParams(tl1);
        tileBypass.setOnClickListener(v -> Shell.async(() -> {
            boolean target = !bypState[0];
            boolean ok = PowerEngine.setBypass(target);
            if (ok) bypState[0] = target;
            Shell.ui(() -> {
                updateBypassTile(bypState[0], true);
                toast(ok ? (bypState[0] ? "Bypass ON" : "Bypass OFF") : "Bypass failed");
            });
        }));

        LinearLayout tileHz = quickTile(R.drawable.ic_tile_hz, "Refresh", "Auto");
        tvQHz = ((TextView[]) tileHz.getTag())[1];
        LinearLayout.LayoutParams tl2 = new LinearLayout.LayoutParams(0, Ui.dp(this, 78), 1f);
        tl2.leftMargin = Ui.dp(this, 5);
        tileHz.setLayoutParams(tl2);
        tileHz.setOnClickListener(v -> Shell.async(() -> {
            String cur = Shell.getSetting("system", "user_refresh_rate", "0");
            String next = "0".equals(cur) ? "120" : (cur.startsWith("120") ? "90" : (cur.startsWith("90") ? "60" : "0"));
            if ("0".equals(next)) {
                Shell.run("settings put system is_smart_fps 1; settings put system user_refresh_rate 0; settings put system min_refresh_rate 60.0; settings put system peak_refresh_rate 120.0", 5);
            } else {
                Shell.run("settings put system is_smart_fps 0; settings put system user_refresh_rate " + next + "; settings put system min_refresh_rate " + next + ".0; settings put system peak_refresh_rate " + next + ".0", 5);
            }
            String lbl = "0".equals(next) ? "Auto" : (next + " Hz");
            Shell.ui(() -> { tvQHz.setText(lbl); toast("Refresh: " + lbl); });
        }));
        qRow1.addView(tileBypass);
        qRow1.addView(tileHz);
        content.addView(qRow1);

        LinearLayout qRow2 = new LinearLayout(this);
        qRow2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams qr2lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qr2lp.bottomMargin = Ui.dp(this, 12);
        qRow2.setLayoutParams(qr2lp);

        LinearLayout tileTrim = quickTile(R.drawable.ic_clean, "Trim RAM", "Drop cache");
        LinearLayout.LayoutParams tl3 = new LinearLayout.LayoutParams(0, Ui.dp(this, 78), 1f);
        tl3.rightMargin = Ui.dp(this, 5);
        tileTrim.setLayoutParams(tl3);
        tileTrim.setOnClickListener(v -> Shell.async(() -> {
            Shell.run("sync; echo 3 > /proc/sys/vm/drop_caches", 6);
            toast("Page caches trimmed");
            refreshDashTelemetry();
        }));

        LinearLayout tileLogs = quickTile(R.drawable.ic_backup, "Grab Logs", "/Download");
        LinearLayout.LayoutParams tl4 = new LinearLayout.LayoutParams(0, Ui.dp(this, 78), 1f);
        tl4.leftMargin = Ui.dp(this, 5);
        tileLogs.setLayoutParams(tl4);
        tileLogs.setOnClickListener(v -> Shell.async(this::grabTesterLogs));
        qRow2.addView(tileTrim);
        qRow2.addView(tileLogs);
        content.addView(qRow2);

        // Compact System Info Card
        content.addView(Ui.sectionLabel(this, "System"));
        LinearLayout sysCard = Ui.groupCard(this);
        LinearLayout sysPad = new LinearLayout(this);
        sysPad.setOrientation(LinearLayout.VERTICAL);
        sysPad.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        TextView sysL1 = Ui.numText(this, "Loading kernel & SELinux...", 12.2f, Ui.INK, true);
        TextView sysL2 = Ui.numText(this, "Overlays / Key Dexopt / Build", 11.2f, Ui.INK_SUB, false);
        sysPad.addView(sysL1);
        gap(sysPad, 3);
        sysPad.addView(sysL2);
        sysCard.addView(sysPad);
        content.addView(sysCard);

        // Power & Recovery
        content.addView(Ui.sectionLabel(this, "Power & Recovery"));
        LinearLayout pwr = Ui.groupCard(this);
        pwr.addView(Ui.actionRow(this, R.drawable.ic_tile_power, Ui.RED, "Reboot to TWRP Recovery", "Recovery",
                v -> Ui.sheetDialog(this, "Reboot to TWRP?", "Saves power button wear and boots into recovery.", "Reboot TWRP", Ui.RED,
                        () -> Shell.async(() -> Shell.run("/system/bin/reboot recovery")))));
        pwr.addView(Ui.insetDivider(this, 60));
        pwr.addView(Ui.actionRow(this, R.drawable.ic_tile_power, 0, "Reboot System", "",
                v -> Ui.sheetDialog(this, "Reboot System?", "Device will restart cleanly.", "Reboot", ThemeEngine.accent(),
                        () -> Shell.async(() -> Shell.run("/system/bin/reboot")))));
        pwr.addView(Ui.insetDivider(this, 60));
        pwr.addView(Ui.actionRow(this, R.drawable.ic_usb, 0, "Reboot Bootloader", "Fastboot",
                v -> Ui.sheetDialog(this, "Reboot to Fastboot?", "Useful for flashing.", "Fastboot", ThemeEngine.accent(),
                        () -> Shell.async(() -> Shell.run("/system/bin/reboot bootloader")))));
        content.addView(pwr);

        // One-shot static info load
        Shell.async(() -> {
            String k = Shell.run("uname -r", 3).out.replaceAll("-g[0-9a-f]+$", "");
            String sel = Shell.run("getenforce", 3).out;
            String build = readRomBuildLabel();
            String ovCnt = Shell.run("cmd overlay list 2>/dev/null | grep -c '\\[x\\]'", 5).out;
            String dexSum = Shell.run("sp=0; pr=0; vr=0; for p in com.android.settings com.android.camera com.android.systemui miui.systemui.plugin com.miui.aod com.miui.screenshot com.miui.miwallpaper com.miui.securitycenter com.samver.tweaks com.google.android.gms com.android.vending; do s=$(dumpsys package \"$p\" 2>/dev/null | grep -m1 'status='); case \"$s\" in *status=speed-profile*) pr=$((pr+1));; *status=speed*) sp=$((sp+1));; *status=verify*) vr=$((vr+1));; esac; done; echo \"${sp} speed \u00B7 ${pr} profile \u00B7 ${vr} verify\"", 8).out;
            String ur = Shell.getSetting("system", "user_refresh_rate", "0");
            String hzLbl = ("0".equals(ur) || ur.isEmpty()) ? "Auto" : ur.replace(".0", "") + " Hz";
            PowerEngine.BatteryInfo bi = PowerEngine.readBattery();
            bypState[0] = bi.bypassOn;
            Shell.ui(() -> {
                if (sysL1 != null) sysL1.setText(k + " \u00B7 SELinux " + sel + " \u00B7 Build " + build);
                if (sysL2 != null) sysL2.setText("Overlays: " + ovCnt + " active \u00B7 Dexopt: " + dexSum);
                if (tvQHz != null) tvQHz.setText(hzLbl);
                updateBypassTile(bi.bypassOn, bi.bypassSupported);
            });
        });
    }

    private LinearLayout sparkMini(String label, TextView valTv, StudioViews.SparklineView sp, int leftMarginDp) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackground(Ui.round(ThemeEngine.elevatedSurface(), ThemeEngine.outlineColor(), Math.max(1, Ui.dp(this, 0.6f)), Ui.dp(this, 14)));
        col.setPadding(Ui.dp(this, 9), Ui.dp(this, 8), Ui.dp(this, 9), Ui.dp(this, 8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (leftMarginDp > 0) lp.leftMargin = Ui.dp(this, leftMarginDp);
        col.setLayoutParams(lp);
        TextView lb = Ui.text(this, label, 9f, Ui.INK_DIM, true);
        lb.setLetterSpacing(0.06f);
        col.addView(lb);
        gap(col, 2);
        col.addView(valTv);
        gap(col, 6);
        sp.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 36)));
        col.addView(sp);
        return col;
    }

    private LinearLayout quickTile(int iconRes, String title, String sub) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(Ui.cardBg(this, 20, false));
        box.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        box.setClickable(true);
        Ui.addPressSpring(box);
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView iv = new ImageView(this);
        iv.setImageResource(iconRes);
        iv.setColorFilter(ThemeEngine.accent());
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18));
        ilp.rightMargin = Ui.dp(this, 8);
        iv.setLayoutParams(ilp);
        TextView tvT = Ui.text(this, title, 13.5f, Ui.INK, true);
        top.addView(iv);
        top.addView(tvT);
        TextView tvS = Ui.numText(this, sub, 11.2f, Ui.INK_SUB, false);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(this, 4);
        tvS.setLayoutParams(slp);
        box.addView(top);
        box.addView(tvS);
        box.setTag(new TextView[]{tvT, tvS});
        return box;
    }

    private void updateBypassTile(boolean on, boolean supported) {
        if (tileBypass == null) return;
        tileBypass.setBackground(on
                ? Ui.round(0xFF102417, 0xFF1E4F30, Math.max(1, Ui.dp(this, 0.8f)), Ui.dp(this, 20))
                : Ui.cardBg(this, 20, false));
        tvQBypass.setText(supported ? (on ? "Bypass ON" : "Bypass OFF") : "Bypass N/A");
        tvQBypass.setTextColor(on ? Ui.GREEN : Ui.INK);
        tvQBypassSub.setText(supported ? (on ? "Direct USB power" : "Normal charge") : "Node missing");
    }

    private void refreshDashTelemetry() {
        Shell.async(() -> {
            PowerEngine.BatteryInfo bi = PowerEngine.readBattery();
            int cpuC = RoutinesEngine.readCpuTempC();
            String memOut = Shell.run("awk '/MemAvailable/{a=$2}/MemTotal/{t=$2}END{printf \"%d %d\",a,t}' /proc/meminfo", 3).out;
            long availKb = 0, totalKb = 0;
            try {
                String[] sp = memOut.trim().split("\\s+");
                if (sp.length >= 2) { availKb = Long.parseLong(sp[0]); totalKb = Long.parseLong(sp[1]); }
            } catch (Throwable ignored) {}
            final float usedGb = totalKb > 0 ? (totalKb - availKb) / 1048576f : 0f;
            final float totGb = totalKb / 1048576f;
            final float ramFrac = totalKb > 0 ? (float) (totalKb - availKb) / totalKb : 0f;
            final float zFrac = bi.zramDiskBytes > 0 ? (float) bi.zramOrigBytes / bi.zramDiskBytes : 0f;
            final String zRatio = bi.zramUsedBytes > 0 ? String.format(Locale.US, "%.2fx", (float) bi.zramOrigBytes / bi.zramUsedBytes) : "--";
            Shell.ui(() -> {
                if (spCpuLit == null) return;
                tvCpuLit.setText(bi.cpu0Mhz + " MHz");
                tvCpuBig.setText(bi.cpu6Mhz + " MHz");
                tvGpuVal.setText(bi.gpuMhz + " MHz");
                spCpuLit.push(bi.cpu0Mhz);
                spCpuBig.push(bi.cpu6Mhz);
                spGpu.push(bi.gpuMhz);
                int tCol = cpuC >= 68 ? Ui.RED : (cpuC >= 55 ? Ui.AMBER : Ui.GREEN);
                tvCpuTemp.setText(cpuC > 0 ? ("CPU " + cpuC + "\u00B0C") : "--\u00B0C");
                tvCpuTemp.setTextColor(tCol);
                tvRamLbl.setText(String.format(Locale.US, "%.1f / %.1f GB", usedGb, totGb));
                ramMeter.setProgress(ramFrac, ramFrac > 0.85f ? Ui.AMBER : ThemeEngine.accent());
                tvZramLbl.setText((bi.zramUsedBytes / 1048576L) + " MB (" + zRatio + ") \u00B7 " + (bi.zramDiskBytes / 1073741824L) + " GB pool");
                zramMeter.setProgress(zFrac, Ui.GREEN);
                tvBatMain.setText(bi.capacity + "%  \u00B7  " + bi.currentMa + " mA");
                tvBatSub.setText(bi.health + " \u00B7 " + bi.voltageMv + " mV \u00B7 " + String.format(Locale.US, "%.1f\u00B0C", bi.tempExactC));
                updateBypassTile(bi.bypassOn, bi.bypassSupported);
            });
        });
    }

    // ==================== TAB 1: DISPLAY (Refresh, Glass, AOD, Styles & Overlays) ====================
    private void buildDisplay() {
        content.addView(Ui.sectionLabel(this, "Display & Motion"));
        LinearLayout dispCard = Ui.groupCard(this);
        LinearLayout dispInner = new LinearLayout(this);
        dispInner.setOrientation(LinearLayout.VERTICAL);
        dispCard.addView(dispInner);
        content.addView(dispCard);

        content.addView(Ui.sectionLabel(this, "Control Center & Glass"));
        LinearLayout glassCard = Ui.groupCard(this);
        LinearLayout glassInner = new LinearLayout(this);
        glassInner.setOrientation(LinearLayout.VERTICAL);
        glassCard.addView(glassInner);
        content.addView(glassCard);

        content.addView(Ui.sectionLabel(this, "Theme, Recents & Island"));
        LinearLayout monCard = Ui.groupCard(this);
        monCard.addView(Ui.switchRow(this, R.drawable.ic_sun, 0, "Match Wallpaper", "Dynamic Monet accent",
                ThemeEngine.isMatchWallpaper(), v -> { ThemeEngine.setMatchWallpaper(this, v); switchTab(1); }));
        monCard.addView(Ui.insetDivider(this, 60));
        StudioViews.MiniQsPreview qsPrev = new StudioViews.MiniQsPreview(this);
        final boolean[] st = {true, true};
        monCard.addView(Ui.sliderRow(this, "Preview Surface Contrast", ThemeEngine.blurPct(),
                pct -> { ThemeEngine.setBlurPct(this, pct); qsPrev.update(st[0], st[1], ThemeEngine.accent(), pct); },
                pct -> refreshNavChrome()));
        content.addView(monCard);

        LinearLayout phonesRow = new LinearLayout(this);
        phonesRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams prlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prlp.bottomMargin = Ui.dp(this, 10);
        phonesRow.setLayoutParams(prlp);
        content.addView(phonesRow);

        qsPrev.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 138)));
        LinearLayout qWrap = Ui.groupCard(this);
        qWrap.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        qWrap.addView(qsPrev);
        content.addView(qWrap);

        LinearLayout styleList = Ui.groupCard(this);
        content.addView(styleList);

        content.addView(Ui.sectionLabel(this, "Built-in Themes & Live Wallpapers"));
        LinearLayout themeLibCard = Ui.groupCard(this);
        String activeThemeName = BuiltInThemes.find(BuiltInThemes.activeId(this)).label;
        themeLibCard.addView(Ui.actionRow(this, R.drawable.ic_tab_themes, ThemeEngine.accent(),
                "Built-in Themes", activeThemeName,
                v -> BuiltInThemes.openThemesDialog(this, () -> switchTab(activeTab))));
        themeLibCard.addView(Ui.insetDivider(this, 60));
        int petsN = BuiltInThemes.petsCount();
        themeLibCard.addView(Ui.actionRow(this, R.drawable.ic_tab_studio, 0,
                "Pets Dynamic Wallpapers", petsN > 0 ? (petsN + " live videos") : "Not bundled",
                v -> BuiltInThemes.openPetsDialog(this)));
        themeLibCard.addView(Ui.insetDivider(this, 60));
        themeLibCard.addView(Ui.actionRow(this, R.drawable.ic_layers, 0,
                "System Wallpapers", BuiltInThemes.systemWallpapersSummary(),
                v -> BuiltInThemes.openSystemWallpapersDialog(this)));
        content.addView(themeLibCard);

        content.addView(Ui.sectionLabel(this, "Super Island & Status Bar"));
        LinearLayout islList = Ui.groupCard(this);
        content.addView(islList);

        content.addView(Ui.sectionLabel(this, "Verified Overlays"));
        LinearLayout ovCard = Ui.groupCard(this);
        LinearLayout ovPad = new LinearLayout(this);
        ovPad.setOrientation(LinearLayout.VERTICAL);
        ovPad.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 10));

        StudioViews.StatusBarPreview sbPrev = new StudioViews.StatusBarPreview(this);
        sbPrev.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 54)));
        ovPad.addView(sbPrev);
        gap(ovPad, 8);
        ovPad.addView(Ui.switchRow(this, R.drawable.ic_refresh, 0, "Auto-apply UI Refresh",
                "Reloads SystemUI so icons switch live", autoReloadOv, v -> {
                    autoReloadOv = v;
                    getSharedPreferences("samver_ov", MODE_PRIVATE).edit().putBoolean("auto_reload", v).apply();
                }));

        HorizontalScrollView catScroll = new HorizontalScrollView(this);
        catScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        chipRow.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 6));
        TextView[] catChips = new TextView[OverlayRepo.CATEGORIES.length];
        LinearLayout ovList = new LinearLayout(this);
        ovList.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < OverlayRepo.CATEGORIES.length; i++) {
            final String cat = OverlayRepo.CATEGORIES[i];
            boolean act = cat.equals(activeCat);
            TextView ch = Ui.text(this, cat, 11.8f, act ? Color.WHITE : Ui.INK_SUB, true);
            ch.setPadding(Ui.dp(this, 13), Ui.dp(this, 7), Ui.dp(this, 13), Ui.dp(this, 7));
            ch.setBackground(Ui.round(act ? ThemeEngine.accent() : Ui.SURFACE_HIGH, 0, 0, Ui.dp(this, 16)));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.rightMargin = Ui.dp(this, 6);
            ch.setLayoutParams(clp);
            ch.setOnClickListener(v -> {
                activeCat = cat;
                for (int j = 0; j < catChips.length; j++) {
                    boolean a = OverlayRepo.CATEGORIES[j].equals(activeCat);
                    catChips[j].setBackground(Ui.round(a ? ThemeEngine.accent() : Ui.SURFACE_HIGH, 0, 0, Ui.dp(this, 16)));
                    catChips[j].setTextColor(a ? Color.WHITE : Ui.INK_SUB);
                }
                renderOverlays(ovList, sbPrev);
            });
            catChips[i] = ch;
            chipRow.addView(ch);
        }
        catScroll.addView(chipRow);
        ovPad.addView(catScroll);

        EditText oSearch = new EditText(this);
        oSearch.setHint("Filter overlays...");
        oSearch.setHintTextColor(Ui.INK_DIM);
        oSearch.setTextColor(Ui.INK);
        oSearch.setTextSize(13f);
        oSearch.setSingleLine(true);
        oSearch.setText(overlayQuery);
        oSearch.setBackground(Ui.round(Ui.SURFACE_HIGH, Ui.OUTLINE_STRONG, 1, Ui.dp(this, 12)));
        oSearch.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        oSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                overlayQuery = s.toString();
                renderOverlays(ovList, sbPrev);
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        ovPad.addView(oSearch);
        gap(ovPad, 8);

        LinearLayout rstRow = new LinearLayout(this);
        rstRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView rstCat = Ui.button(this, "Reset Tab", Ui.SURFACE_HIGH, Ui.INK, v -> {
            if (cachedOverlays == null) return;
            Shell.async(() -> { toast(OverlayRepo.resetCategory(cachedOverlays, activeCat, autoReloadOv)); Shell.ui(() -> renderOverlays(ovList, sbPrev)); });
        });
        LinearLayout.LayoutParams r1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        r1.rightMargin = Ui.dp(this, 8);
        rstCat.setLayoutParams(r1);
        TextView rstAll = Ui.button(this, "Reset All", 0xFF2B1416, Ui.RED, v -> {
            if (cachedOverlays == null) return;
            Shell.async(() -> { toast(OverlayRepo.resetAll(cachedOverlays, autoReloadOv)); Shell.ui(() -> renderOverlays(ovList, sbPrev)); });
        });
        rstAll.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        rstRow.addView(rstCat);
        rstRow.addView(rstAll);
        ovPad.addView(rstRow);
        ovCard.addView(ovPad);
        ovCard.addView(Ui.insetDivider(this, 0));
        ovCard.addView(ovList);
        content.addView(ovCard);

        Shell.async(() -> {
            String ur = Shell.getSetting("system", "user_refresh_rate", "0");
            int hzIdx = ("0".equals(ur) || ur.isEmpty()) ? 0 : (ur.startsWith("60") ? 1 : (ur.startsWith("90") ? 2 : 3));
            String anim = Shell.getSetting("global", "transition_animation_scale", "1.0");
            int aIdx = anim.startsWith("0.5") ? 0 : (anim.startsWith("0.75") ? 1 : (anim.startsWith("1.5") ? 3 : 2));
            String densOut = Shell.run("/system/bin/wm density", 4).out;
            int dpiIdx = 4; // Stock
            if (densOut.contains("Override density:")) {
                try {
                    String num = densOut.substring(densOut.indexOf("Override density:") + 17).trim().split("\\s+")[0];
                    int dpi = Integer.parseInt(num);
                    if (dpi >= 460) dpiIdx = 0;      // 360dp
                    else if (dpi >= 430) dpiIdx = 1; // 392dp
                    else if (dpi >= 405) dpiIdx = 2; // 411dp
                    else dpiIdx = 3;                 // 440dp
                } catch (Throwable ignored) {}
            }
            boolean dc = "1".equals(Shell.getSetting("system", "dc_back_light", "0"));
            boolean paper = "1".equals(Shell.getSetting("system", "screen_paper_mode_enabled", "0"));
            boolean aodOn = "1".equals(Shell.getSetting("secure", "aod_mode", "0"));
            String matRaw = Shell.getSetting("secure", "material_style", "0");
            boolean blurEn = "1".equals(Shell.getSetting("secure", "background_blur_enable", "1"));
            int glassIdx = !blurEn ? 2 : ("1".equals(matRaw) ? 0 : ("-1".equals(matRaw) ? 2 : 1));
            boolean highTierBlur = "3".equals(Shell.getProp("persist.sys.computilityV2.devicelevel", "3"));

            String recStyle = Shell.getSetting("global", "task_stack_view_layout_style", "2");
            int recIdx = "0".equals(recStyle) ? 0 : ("1".equals(recStyle) ? 1 : 2);
            boolean vShadow = "true".equals(Shell.getProp("persist.sys.support_view_mishadow", "true"));
            boolean wShadow = "true".equals(Shell.getProp("persist.sys.support_window_mishadow", "true"));
            boolean vCorner = "true".equals(Shell.getProp("persist.sys.support_view_smoothcorner", "true"));
            boolean wCorner = "true".equals(Shell.getProp("persist.sys.support_window_smoothcorner", "true"));
            boolean ffCorner = "true".equals(Shell.getProp("persist.sys.device.freeform_hwui_corner_supported", "true"));
            boolean hidePill = "1".equals(Shell.getSetting("global", "hide_gesture_line", "0"));
            boolean islOn = "1".equals(Shell.getProp("persist.sys.feature.island", "1"));
            boolean islAnim = "1".equals(Shell.getProp("persist.sys.feature.island.animation", "1"));
            boolean islShad = "1".equals(Shell.getProp("persist.sys.feature.island.shader", "1"));
            boolean clkSec = "1".equals(Shell.getSetting("secure", "clock_seconds", "0"));
            String bl = Shell.getSetting("secure", "icon_blacklist", "");
            String colorMode = Shell.getSetting("system", "display_color_mode", "3");
            int colIdx = "0".equals(colorMode) ? 0 : ("1".equals(colorMode) ? 1 : 2);
            String ovOut = Shell.run("/system/bin/cmd overlay list", 10).out;
            boolean serifOn = ovOut.contains("[x] com.android.theme.font.notoserifsource");
            int navIdx = ovOut.contains("[x] com.android.internal.systemui.navbar.threebutton") ? 2
                    : (ovOut.contains("[x] com.android.internal.systemui.navbar.transparent") ? 1 : 0);
            st[0] = vCorner && wCorner;
            st[1] = islOn;
            if (cachedOverlays == null) cachedOverlays = OverlayRepo.loadAll();
            final int fDpiIdx = dpiIdx;

            Shell.ui(() -> {
                LinearLayout dpPad = new LinearLayout(this);
                dpPad.setOrientation(LinearLayout.VERTICAL);
                dpPad.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 12));
                dpPad.addView(Ui.text(this, "Refresh Rate (60\u2013120 Hz)", 12f, Ui.INK_SUB, true));
                gap(dpPad, 6);
                dpPad.addView(Ui.segmented(this, new String[]{"Auto", "60 Hz", "90 Hz", "120 Hz"}, hzIdx, i -> Shell.async(() -> {
                    if (i == 0) {
                        Shell.run("settings put system is_smart_fps 1; settings put system user_refresh_rate 0; settings put system min_refresh_rate 60.0; settings put system peak_refresh_rate 120.0", 5);
                        toast("Refresh: Auto");
                    } else {
                        String val = i == 1 ? "60" : (i == 2 ? "90" : "120");
                        Shell.run("settings put system is_smart_fps 0; settings put system peak_refresh_rate " + val + ".0; settings put system min_refresh_rate " + val + ".0; settings put system user_refresh_rate " + val, 5);
                        toast("Refresh locked: " + val + " Hz");
                    }
                })));
                gap(dpPad, 10);
                dpPad.addView(Ui.text(this, "Animation Scale", 12f, Ui.INK_SUB, true));
                gap(dpPad, 6);
                dpPad.addView(Ui.segmented(this, new String[]{"0.5x", "0.75x", "1.0x", "1.5x"}, aIdx, i -> {
                    String val = i == 0 ? "0.5" : (i == 1 ? "0.75" : (i == 2 ? "1.0" : "1.5"));
                    Shell.async(() -> {
                        Shell.putSetting("global", "window_animation_scale", val);
                        Shell.putSetting("global", "transition_animation_scale", val);
                        Shell.putSetting("global", "animator_duration_scale", val);
                        toast("Animations: " + val + "x");
                    });
                }));
                gap(dpPad, 10);
                dpPad.addView(Ui.text(this, "Smallest Width (DPI)", 12f, Ui.INK_SUB, true));
                gap(dpPad, 6);
                dpPad.addView(Ui.segmented(this, new String[]{"360", "392", "411", "440", "Stock"}, fDpiIdx, i -> {
                    if (i == 4) Shell.async(() -> { Shell.run("/system/bin/wm density reset"); toast("DPI reset to stock"); });
                    else {
                        int sw = i == 0 ? 360 : (i == 1 ? 392 : (i == 2 ? 411 : 440));
                        int dpi = Math.round((1080f * 160f) / sw);
                        Shell.async(() -> { Shell.run("/system/bin/wm density " + dpi); toast(sw + "dp (" + dpi + " dpi)"); });
                    }
                }));
                dispInner.addView(dpPad);
                dispInner.addView(Ui.insetDivider(this, 60));
                dispInner.addView(Ui.switchRow(this, R.drawable.ic_sun, 0, "DC Dimming", "Low-brightness flicker reduction", dc, v ->
                        Shell.async(() -> Shell.putSetting("system", "dc_back_light", v ? "1" : "0"))));
                dispInner.addView(Ui.insetDivider(this, 60));
                dispInner.addView(Ui.switchRow(this, R.drawable.ic_moon, 0, "Reading Mode", "Warm paper eyecare tint", paper, v ->
                        Shell.async(() -> Shell.putSetting("system", "screen_paper_mode_enabled", v ? "1" : "0"))));
                dispInner.addView(Ui.insetDivider(this, 60));
                dispInner.addView(Ui.switchRow(this, R.drawable.ic_moon, 0, "Always-On Display (AOD)", "IPS LCD uses extra battery", aodOn, v ->
                        Shell.async(() -> {
                            Shell.putSetting("secure", "aod_mode", v ? "1" : "0");
                            Shell.putSetting("secure", "doze_always_on", v ? "1" : "0");
                            toast(v ? "AOD enabled" : "AOD disabled");
                        })));
                dispInner.addView(Ui.insetDivider(this, 60));
                dispInner.addView(Ui.actionRow(this, R.drawable.ic_sun, 0, "AOD Display Mode", "Always / Scheduled", v -> launchAodActivity("com.miui.aod.settings.AodShowModeSettingActivity")));
                dispInner.addView(Ui.insetDivider(this, 60));
                dispInner.addView(Ui.actionRow(this, R.drawable.ic_tab_themes, 0, "AOD Styles", "Clocks & Themes", v -> launchAodActivity("com.miui.aod.settings.AodStyleCategoriesActivity")));
                dispInner.addView(Ui.insetDivider(this, 60));
                dispInner.addView(Ui.actionRow(this, R.drawable.ic_bolt, 0, "Notification Animation", "Edge Glow / Pulse", v -> launchAodActivity("com.miui.aod.settings.NotificationAnimationSelectActivity")));
                dispInner.addView(Ui.insetDivider(this, 60));
                dispInner.addView(Ui.actionRow(this, R.drawable.ic_tab_studio, 0, "Lock / AOD Editor", "Customize", v -> launchAodActivity("com.miui.keyguard.editor.EditorActivityForSettings")));

                LinearLayout glassPad = new LinearLayout(this);
                glassPad.setOrientation(LinearLayout.VERTICAL);
                glassPad.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 12));
                glassPad.addView(Ui.text(this, "Control Center Glass Mode", 12f, Ui.INK_SUB, true));
                gap(glassPad, 6);
                glassPad.addView(Ui.segmented(this, new String[]{"Bionic Glass", "Classic Blur", "Off"}, glassIdx, i -> Shell.async(() -> {
                    if (i == 0) {
                        Shell.putSetting("secure", "background_blur_enable", "1");
                        Shell.putSetting("secure", "material_style", "1");
                        Shell.setProp("persist.sys.background_blur_supported", "true");
                        Shell.setProp("persist.sys.bionic_material_supported", "true");
                        Shell.setProp("persist.sys.advanced_visual_release", "4");
                        toast("Bionic Glass set \u2014 tap Restart SystemUI");
                    } else if (i == 1) {
                        Shell.putSetting("secure", "background_blur_enable", "1");
                        Shell.putSetting("secure", "material_style", "0");
                        toast("Classic Blur set \u2014 tap Restart SystemUI");
                    } else {
                        Shell.putSetting("secure", "background_blur_enable", "0");
                        Shell.putSetting("secure", "material_style", "-1");
                        toast("Blur Off \u2014 tap Restart SystemUI");
                    }
                })));
                glassInner.addView(glassPad);
                glassInner.addView(Ui.insetDivider(this, 60));
                glassInner.addView(Ui.switchRow(this, R.drawable.ic_layers, 0,
                        "High-Tier Blur (Level 3)", "Max valid HOS4 blur tier",
                        highTierBlur, v -> Shell.async(() -> {
                            String lv = v ? "3" : "2";
                            boolean ok1 = Shell.setProp("persist.sys.computilityV2.devicelevel", lv);
                            Shell.setProp("persist.sys.computilityV2.cpulevel", lv);
                            Shell.setProp("persist.sys.computilityV2.gpulevel", lv);
                            Shell.setProp("persist.sys.background_blur_status_default", v ? "true" : "false");
                            toast(ok1 ? ("Blur tier " + lv + " \u2014 tap Restart SystemUI") : "Blur tier write denied");
                        })));
                glassInner.addView(Ui.insetDivider(this, 60));
                glassInner.addView(Ui.actionRow(this, R.drawable.ic_refresh, ThemeEngine.accent(),
                        "Apply & Restart SystemUI", "Reload Control Center", v ->
                        Shell.async(() -> { Shell.run("/system/bin/killall com.android.systemui", 6); toast("SystemUI restarted"); })));

                qsPrev.update(st[0], st[1], ThemeEngine.accent(), ThemeEngine.blurPct());
                String[] rLabels = {"Vertical", "Horizontal", "Stacked"};
                StudioViews.MiniRecentsCard[] cards = new StudioViews.MiniRecentsCard[3];
                TextView[] lbls = new TextView[3];
                for (int i = 0; i < 3; i++) {
                    final int idx = i;
                    LinearLayout col = new LinearLayout(this);
                    col.setOrientation(LinearLayout.VERTICAL);
                    col.setGravity(Gravity.CENTER_HORIZONTAL);
                    LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    if (i < 2) clp.rightMargin = Ui.dp(this, 8);
                    col.setLayoutParams(clp);
                    StudioViews.MiniRecentsCard mc = new StudioViews.MiniRecentsCard(this, i, i == recIdx);
                    mc.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 108)));
                    TextView lb = Ui.text(this, rLabels[i], 11.5f, i == recIdx ? ThemeEngine.accent() : Ui.INK_SUB, i == recIdx);
                    LinearLayout.LayoutParams lblp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    lblp.topMargin = Ui.dp(this, 5);
                    lb.setLayoutParams(lblp);
                    cards[i] = mc; lbls[i] = lb;
                    col.addView(mc); col.addView(lb);
                    col.setOnClickListener(v -> {
                        for (int j = 0; j < 3; j++) {
                            cards[j].setSelectedStyle(j == idx);
                            lbls[j].setTextColor(j == idx ? ThemeEngine.accent() : Ui.INK_SUB);
                            lbls[j].setTypeface(j == idx ? Ui.bold() : Ui.regular());
                        }
                        Shell.async(() -> {
                            Shell.putSetting("global", "task_stack_view_layout_style", String.valueOf(idx));
                            Shell.run("/system/bin/am force-stop com.miui.home");
                            toast("Recents: " + rLabels[idx]);
                        });
                    });
                    phonesRow.addView(col);
                }

                LinearLayout pickPad = new LinearLayout(this);
                pickPad.setOrientation(LinearLayout.VERTICAL);
                pickPad.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
                pickPad.addView(Ui.text(this, "Screen Color Profile", 12f, Ui.INK_SUB, true));
                gap(pickPad, 6);
                pickPad.addView(Ui.segmented(this, new String[]{"Natural", "Vivid", "Auto Pro"}, colIdx, i ->
                        Shell.async(() -> { Shell.putSetting("system", "display_color_mode", i == 0 ? "0" : (i == 1 ? "1" : "3")); toast("Color profile applied"); })));
                gap(pickPad, 10);
                pickPad.addView(Ui.text(this, "System Font Style", 12f, Ui.INK_SUB, true));
                gap(pickPad, 6);
                pickPad.addView(Ui.segmented(this, new String[]{"MiSans VF", "Noto Serif"}, serifOn ? 1 : 0, i ->
                        Shell.async(() -> { Shell.run("/system/bin/cmd overlay " + (i == 1 ? "enable" : "disable") + " com.android.theme.font.notoserifsource", 10); toast(i == 1 ? "Noto Serif applied" : "MiSans VF applied"); })));
                gap(pickPad, 10);
                pickPad.addView(Ui.text(this, "Navigation Bar Style", 12f, Ui.INK_SUB, true));
                gap(pickPad, 6);
                pickPad.addView(Ui.segmented(this, new String[]{"Gesture", "Immersive", "3-Button"}, navIdx, i ->
                        Shell.async(() -> {
                            String pkg = i == 2 ? "com.android.internal.systemui.navbar.threebutton"
                                    : (i == 1 ? "com.android.internal.systemui.navbar.transparent" : "com.android.internal.systemui.navbar.gestural");
                            Shell.run("/system/bin/cmd overlay enable-exclusive --category android.theme.customization.navbar " + pkg + "; /system/bin/cmd overlay enable " + pkg, 12);
                            toast("Navbar updated");
                        })));
                styleList.addView(pickPad);
                styleList.addView(Ui.insetDivider(this, 60));
                styleList.addView(Ui.actionRow(this, R.drawable.ic_tab_themes, 0, "Font Library", "Live preview", v -> openFontPicker()));
                styleList.addView(Ui.insetDivider(this, 60));
                styleList.addView(Ui.switchRow(this, R.drawable.ic_tab_studio, 0, "SmoothCorner", "Continuous squircle corners", st[0], v -> {
                    st[0] = v; qsPrev.update(st[0], st[1], ThemeEngine.accent(), ThemeEngine.blurPct());
                    Shell.async(() -> { Shell.setProp("persist.sys.support_view_smoothcorner", v ? "true" : "false"); Shell.setProp("persist.sys.support_window_smoothcorner", v ? "true" : "false"); });
                }));
                styleList.addView(Ui.insetDivider(this, 60));
                styleList.addView(Ui.switchRow(this, R.drawable.ic_layers, 0, "MiShadow Depth", "Views & dialogs shadow layer", vShadow && wShadow, v ->
                        Shell.async(() -> { Shell.setProp("persist.sys.support_view_mishadow", v ? "true" : "false"); Shell.setProp("persist.sys.support_window_mishadow", v ? "true" : "false"); })));
                styleList.addView(Ui.insetDivider(this, 60));
                styleList.addView(Ui.switchRow(this, R.drawable.ic_window, 0, "Freeform Corners", "Floating window frames", ffCorner, v ->
                        Shell.async(() -> { Shell.setProp("persist.sys.device.freeform_hwui_corner_supported", v ? "true" : "false"); Shell.setProp("persist.sys.device.freeform_hwui_shadow_supported", v ? "true" : "false"); })));
                styleList.addView(Ui.insetDivider(this, 60));
                styleList.addView(Ui.switchRow(this, R.drawable.ic_clean, 0, "Hide Gesture Pill", "Remove bottom gesture handle", hidePill, v ->
                        Shell.async(() -> Shell.putSetting("global", "hide_gesture_line", v ? "1" : "0"))));

                islList.addView(Ui.switchRow(this, R.drawable.ic_tab_home, 0, "Super Island", "Dynamic pill notifications", islOn, v -> {
                    st[1] = v; qsPrev.update(st[0], st[1], ThemeEngine.accent(), ThemeEngine.blurPct());
                    Shell.async(() -> Shell.setProp("persist.sys.feature.island", v ? "1" : "0"));
                }));
                islList.addView(Ui.insetDivider(this, 60));
                islList.addView(Ui.switchRow(this, R.drawable.ic_speed, 0, "Fluid Animations", "Spring morph transitions", islAnim, v ->
                        Shell.async(() -> Shell.setProp("persist.sys.feature.island.animation", v ? "1" : "0"))));
                islList.addView(Ui.insetDivider(this, 60));
                islList.addView(Ui.switchRow(this, R.drawable.ic_blur, 0, "Glass Shader Glow", "Specular rim on Island pill", islShad, v ->
                        Shell.async(() -> Shell.setProp("persist.sys.feature.island.shader", v ? "1" : "0"))));
                islList.addView(Ui.insetDivider(this, 60));
                islList.addView(Ui.switchRow(this, R.drawable.ic_refresh, 0, "Clock Seconds", "Display HH:MM:SS", clkSec, v ->
                        Shell.async(() -> Shell.putSetting("secure", "clock_seconds", v ? "1" : "0"))));
                islList.addView(Ui.insetDivider(this, 0));
                LinearLayout grid = new LinearLayout(this);
                grid.setOrientation(LinearLayout.VERTICAL);
                grid.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 14));
                String[] hKeys = {"alarm_clock", "nfc", "bluetooth", "hotspot", "headset", "location", "cast", "volte"};
                String[] hLbl = {"Alarm", "NFC", "BT", "Hotspot", "Headset", "GPS", "Cast", "VoLTE"};
                for (int r = 0; r < 2; r++) {
                    LinearLayout row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    for (int c = 0; c < 4; c++) {
                        int k = r * 4 + c;
                        boolean hid = Arrays.asList(bl.split(",")).contains(hKeys[k]);
                        TextView chip = Ui.text(this, hLbl[k], 11.2f, hid ? Color.WHITE : Ui.INK_SUB, true);
                        chip.setGravity(Gravity.CENTER);
                        chip.setPadding(Ui.dp(this, 4), Ui.dp(this, 7), Ui.dp(this, 4), Ui.dp(this, 7));
                        chip.setBackground(Ui.round(hid ? Ui.RED : Ui.SURFACE_HIGH, 0, 0, Ui.dp(this, 10)));
                        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                        if (c < 3) lp.rightMargin = Ui.dp(this, 6);
                        chip.setLayoutParams(lp);
                        chip.setOnClickListener(v -> Shell.async(() -> { toggleBlacklist(hKeys[k]); Shell.ui(() -> switchTab(1)); }));
                        row.addView(chip);
                    }
                    if (r == 0) {
                        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        rlp.bottomMargin = Ui.dp(this, 6);
                        row.setLayoutParams(rlp);
                    }
                    grid.addView(row);
                }
                islList.addView(grid);
                renderOverlays(ovList, sbPrev);
            });
        });
    }

    // ==================== TAB 2: ENGINE (Profiles, Bypass, Charge Limit, Routines) ====================
    private void buildEngine() {
        content.addView(Ui.sectionLabel(this, "Power & Thermal Profile"));
        LinearLayout profCard = Ui.groupCard(this);
        LinearLayout profPad = new LinearLayout(this);
        profPad.setOrientation(LinearLayout.VERTICAL);
        profPad.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 12));
        String curProf = PowerEngine.getActiveProfile(this);
        int pIdx = Arrays.asList(PowerEngine.PROFILES).indexOf(curProf);
        if (pIdx < 0) pIdx = 0;
        profPad.addView(Ui.segmented(this, PowerEngine.PROFILES, pIdx, i -> {
            String target = PowerEngine.PROFILES[i];
            Shell.async(() -> { PowerEngine.applyProfile(this, target, true); toast("Profile: " + target); });
        }));
        profCard.addView(profPad);
        profCard.addView(Ui.insetDivider(this, 60));
        profCard.addView(Ui.switchRow(this, R.drawable.ic_cpu, 0, "Auto Per-App Engine",
                "Switches governor, Hz, Island & Bypass", PowerEngine.isAutoEngine(this), v -> {
                    PowerEngine.setAutoEngine(this, v); syncWatcherService();
                }));
        profCard.addView(Ui.insetDivider(this, 60));
        profCard.addView(Ui.actionRow(this, R.drawable.ic_layers, 0, "Per-App Profile Rules", "Rules", v -> openPerAppPicker("Per-App Profile")));
        profCard.addView(Ui.insetDivider(this, 60));
        profCard.addView(Ui.actionRow(this, R.drawable.ic_tile_hz, 0, "Per-App Refresh Rate", "60/90/120 Hz", v -> openPerAppHzPicker()));
        content.addView(profCard);

        content.addView(Ui.sectionLabel(this, "Charging & Hardware Battery"));
        LinearLayout bypCard = Ui.groupCard(this);
        LinearLayout bypInner = new LinearLayout(this);
        bypInner.setOrientation(LinearLayout.VERTICAL);
        bypCard.addView(bypInner);
        content.addView(bypCard);

        content.addView(Ui.sectionLabel(this, "Automation & Thermal Routines"));
        LinearLayout rtCard = Ui.groupCard(this);
        rtCard.addView(Ui.switchRow(this, R.drawable.ic_bolt, 0, "Gaming + Charge \u2192 Bypass",
                "Auto bypass during Gaming profile", RoutinesEngine.isGamingBypass(this), v -> {
                    RoutinesEngine.setGamingBypass(this, v); syncWatcherService();
                }));
        rtCard.addView(Ui.insetDivider(this, 60));
        LinearLayout limPad = new LinearLayout(this);
        limPad.setOrientation(LinearLayout.VERTICAL);
        limPad.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        limPad.addView(Ui.text(this, "Charge Limit (triggers Bypass)", 12f, Ui.INK_SUB, true));
        gap(limPad, 6);
        int curLim = RoutinesEngine.getChargeLimitPct(this);
        int limIdx = curLim == 80 ? 0 : (curLim == 85 ? 1 : (curLim == 90 ? 2 : 3));
        int[] limVals = {80, 85, 90, 100};
        limPad.addView(Ui.segmented(this, new String[]{"80%", "85%", "90%", "100%"}, limIdx, i -> {
            RoutinesEngine.setChargeLimitPct(this, limVals[i]);
            syncWatcherService();
            toast(limVals[i] < 100 ? ("Charge limit: " + limVals[i] + "%") : "Charge limit off (100%)");
        }));
        rtCard.addView(limPad);
        rtCard.addView(Ui.insetDivider(this, 60));
        rtCard.addView(Ui.switchRow(this, R.drawable.ic_speed, 0, "Smart Background Dexopt",
                "Top 5 used apps when screen off & batt \u2265 20%", RoutinesEngine.isSmartDexopt(this), v -> {
                    RoutinesEngine.setSmartDexopt(this, v); syncWatcherService();
                }));
        rtCard.addView(Ui.insetDivider(this, 60));
        rtCard.addView(Ui.switchRow(this, R.drawable.ic_moon, 0, "Night Mode (23:00\u201307:00)",
                "Auto 60 Hz + Battery profile overnight", RoutinesEngine.isNightMode(this), v -> {
                    RoutinesEngine.setNightMode(this, v); syncWatcherService();
                }));
        rtCard.addView(Ui.insetDivider(this, 60));
        rtCard.addView(Ui.switchRow(this, R.drawable.ic_bolt, 0, "Low Battery (<20%) Saver",
                "Switches to Battery 60 Hz automatically", RoutinesEngine.isLowBatSave(this), v -> {
                    RoutinesEngine.setLowBatSave(this, v); syncWatcherService();
                }));
        rtCard.addView(Ui.insetDivider(this, 60));
        rtCard.addView(Ui.switchRow(this, R.drawable.ic_cpu, 0, "Thermal Guard",
                "Steps down CPU6-7 at 68\u00B0C CPU / 42\u00B0C batt", RoutinesEngine.isThermalGuard(this), v -> {
                    RoutinesEngine.setThermalGuard(this, v); syncWatcherService();
                }));
        rtCard.addView(Ui.insetDivider(this, 60));
        rtCard.addView(Ui.switchRow(this, R.drawable.ic_moon, 0, "Auto Deep Doze",
                "Force idle on screen off", RoutinesEngine.isAutoDoze(this), v -> {
                    RoutinesEngine.setAutoDoze(this, v); syncWatcherService();
                }));
        rtCard.addView(Ui.insetDivider(this, 60));
        rtCard.addView(Ui.switchRow(this, R.drawable.ic_clean, 0, "Auto QuietKill",
                "Close idle background apps on screen off", RoutinesEngine.isQuietKill(this), v -> {
                    RoutinesEngine.setQuietKill(this, v); syncWatcherService();
                }));
        rtCard.addView(Ui.insetDivider(this, 60));
        rtCard.addView(Ui.actionRow(this, R.drawable.ic_shield, Ui.RED, "Per-App Internet Blocker", "iptables", v -> openNetBlockPicker()));
        content.addView(rtCard);

        Shell.async(() -> {
            PowerEngine.BatteryInfo bi = PowerEngine.readBattery();
            boolean night = "true".equals(Shell.getProp("persist.vendor.night.charge", "true"));
            boolean chAnim = "true".equals(Shell.getProp("persist.sys.sf_charge_anim_supported", "true"));
            Shell.ui(() -> {
                String bypDesc = bi.bypassSupported
                        ? ((bi.bypassOn ? "Active" : bi.status) + " \u00B7 " + bi.capacity + "% \u00B7 " + bi.cycleCount + " cycles \u00B7 " + bi.currentMa + " mA")
                        : "Kernel node missing";
                bypInner.addView(Ui.switchRow(this, R.drawable.ic_bolt, 0, "Bypass Charging", bypDesc, bi.bypassOn, v -> Shell.async(() -> {
                    boolean ok = PowerEngine.setBypass(v);
                    if (ok) {
                        try { Thread.sleep(700); } catch (InterruptedException ignored) {}
                        PowerEngine.BatteryInfo nb = PowerEngine.readBattery();
                        toast(v ? ("Bypass ON \u00B7 " + nb.currentMa + " mA") : ("Bypass OFF \u00B7 " + nb.currentMa + " mA"));
                    } else toast("Failed toggling bypass");
                })));
                bypInner.addView(Ui.insetDivider(this, 60));
                bypInner.addView(Ui.switchRow(this, R.drawable.ic_shield, 0, "Stop USB Input (Suspend)", "Forces battery discharge", bi.suspendOn, v ->
                        Shell.async(() -> toast(PowerEngine.setSuspend(v) ? (v ? "USB Input Suspended" : "USB Input Restored") : "Failed toggling suspend"))));
                bypInner.addView(Ui.insetDivider(this, 60));
                bypInner.addView(Ui.switchRow(this, R.drawable.ic_cpu, 0, "Auto Bypass in Gaming", "Stops charging when Gaming activates",
                        PowerEngine.isAutoBypassGaming(this), v -> PowerEngine.setAutoBypassGaming(this, v)));
                bypInner.addView(Ui.insetDivider(this, 60));
                bypInner.addView(Ui.switchRow(this, R.drawable.ic_bolt, 0, "Smart Night Charging", "Slows overnight top-off", night, v ->
                        Shell.async(() -> toast(Shell.setProp("persist.vendor.night.charge", v ? "true" : "false") ? "Updated" : "Prop write denied"))));
                bypInner.addView(Ui.insetDivider(this, 60));
                bypInner.addView(Ui.switchRow(this, R.drawable.ic_tile_hz, 0, "Charging Animation", "HyperOS charge wave", chAnim, v ->
                        Shell.async(() -> toast(Shell.setProp("persist.sys.sf_charge_anim_supported", v ? "true" : "false") ? "Updated" : "Prop write denied"))));
            });
        });
    }

    // ==================== TAB 3: TOOLS (Dialer, USB, DNS, GMS, Torch, Dexopt, Logs) ====================
    private void buildTools() {
        content.addView(Ui.sectionLabel(this, "Connectivity & Defaults"));
        LinearLayout connCard = Ui.groupCard(this);
        LinearLayout connInner = new LinearLayout(this);
        connInner.setOrientation(LinearLayout.VERTICAL);
        connCard.addView(connInner);
        content.addView(connCard);

        content.addView(Ui.sectionLabel(this, "Hardware & Torch"));
        LinearLayout hwCard = Ui.groupCard(this);
        LinearLayout hwInner = new LinearLayout(this);
        hwInner.setOrientation(LinearLayout.VERTICAL);
        hwCard.addView(hwInner);
        content.addView(hwCard);

        content.addView(Ui.sectionLabel(this, "Maintenance & Diagnostics"));
        LinearLayout util = Ui.groupCard(this);
        util.addView(Ui.switchRow(this, R.drawable.ic_speed, 0, "Floating Live Pill", "Draggable Hz, CPU temp & RAM", LivePillService.sRunning, v -> {
            if (v) {
                if (!Settings.canDrawOverlays(this)) {
                    startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
                    toast("Grant overlay permission first");
                    return;
                }
                startForegroundService(new Intent(this, LivePillService.class));
            } else stopService(new Intent(this, LivePillService.class));
        }));
        util.addView(Ui.insetDivider(this, 60));
        util.addView(Ui.actionRow(this, R.drawable.ic_speed, 0, "Per-App Dexopt", "verify / profile / speed", v -> openPerAppDexoptDialog()));
        util.addView(Ui.insetDivider(this, 60));
        util.addView(Ui.actionRow(this, R.drawable.ic_clean, 0, "Per-App Cache Cleaner", "Safe trim", v -> openCacheCleanerDialog()));
        util.addView(Ui.insetDivider(this, 60));
        util.addView(Ui.actionRow(this, R.drawable.ic_backup, 0, "Grab Tester Logs", "/sdcard/Download", v -> Shell.async(this::grabTesterLogs)));
        util.addView(Ui.insetDivider(this, 60));
        util.addView(Ui.actionRow(this, R.drawable.ic_backup, 0, "Import Config (.json)", "Pick file", v -> openFilePicker(REQ_IMPORT_CONFIG, new String[]{"application/json", "text/plain", "*/*"})));
        util.addView(Ui.insetDivider(this, 60));
        util.addView(Ui.actionRow(this, R.drawable.ic_backup, 0, "Export Config (.json)", "/sdcard/Samver", v -> Shell.async(this::backupConfig)));
        util.addView(Ui.insetDivider(this, 60));
        util.addView(Ui.actionRow(this, R.drawable.ic_tab_system, 0, "Manage Apps", "", v -> { try { startActivity(new Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)); } catch (Throwable ignored) {} }));
        content.addView(util);

        Shell.async(() -> {
            String dialerHolder = Shell.run("/system/bin/cmd role get-role-holders android.app.role.DIALER 2>/dev/null", 5).out;
            int dialIdx = dialerHolder.contains("com.android.dialer") ? 1 : 0;
            String dnsMode = Shell.getSetting("global", "private_dns_mode", "opportunistic");
            String dnsHost = Shell.getSetting("global", "private_dns_specifier", "");
            int dIdx = "off".equals(dnsMode) ? 0 : ("hostname".equals(dnsMode) && dnsHost.contains("1dot1dot1dot1") ? 2 : ("hostname".equals(dnsMode) && dnsHost.contains("adguard") ? 3 : 1));
            String usbDump = Shell.run("/system/bin/dumpsys usb 2>/dev/null | grep -E 'current_functions=|screen_unlocked_functions='", 5).out;
            String adbEn = Shell.getSetting("global", "adb_enabled", "0");
            int usbIdx = usbDump.contains("RNDIS") ? 1 : (usbDump.contains("MTP") ? 0 : ("1".equals(adbEn) ? 2 : 3));
            boolean cnPushGms = "1".equals(Shell.getSetting("global", "samver_cn_gms_unfreeze", "0"));
            boolean cnPushBg = "1".equals(Shell.getSetting("global", "samver_cn_bg_push", "0"));
            boolean shutterMute = "0".equals(Shell.getSetting("system", "csc_pref_camera_forced_shuttersound_key", "1"));
            int tIntSaved = 350;
            try { tIntSaved = Integer.parseInt(Shell.getSetting("global", "samver_torch_intensity", "350")); } catch (Exception ignored) {}
            String liveTorch = Shell.run("cat /sys/class/leds/led:torch_0/brightness 2>/dev/null", 3).out.trim();
            int liveBr = 0;
            try { liveBr = Integer.parseInt(liveTorch); } catch (Exception ignored) {}
            final int fLiveBr = liveBr;
            final int[] presets = {0, 50, 200, 350, 500};
            int tSegIdx = 0;
            if (fLiveBr > 0) {
                tSegIdx = fLiveBr >= 420 ? 4 : (fLiveBr >= 270 ? 3 : (fLiveBr >= 120 ? 2 : 1));
            }
            final int fTSegIdx = tSegIdx;
            final int fSavedBr = Math.max(20, Math.min(500, tIntSaved));

            Shell.ui(() -> {
                LinearLayout cPad = new LinearLayout(this);
                cPad.setOrientation(LinearLayout.VERTICAL);
                cPad.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 12));

                cPad.addView(Ui.text(this, "Default Dialer (role.DIALER)", 12f, Ui.INK_SUB, true));
                gap(cPad, 6);
                cPad.addView(Ui.segmented(this, new String[]{"Stock MIUI", "Ghosuto Dialer"}, dialIdx, i -> Shell.async(() -> {
                    String pkg = i == 1 ? "com.android.dialer" : "com.android.contacts";
                    Shell.Result check = Shell.run("/system/bin/pm path " + pkg, 4);
                    if (!check.ok() || check.out.isEmpty()) { toast(pkg + " not installed"); return; }
                    Shell.Result r = Shell.run("/system/bin/cmd role add-role-holder --user 0 android.app.role.DIALER " + pkg, 6);
                    String verify = Shell.run("/system/bin/cmd role get-role-holders --user 0 android.app.role.DIALER", 4).out;
                    toast(r.ok() && verify.contains(pkg)
                            ? ("Default dialer: " + (i == 1 ? "Ghosuto" : "Stock MIUI"))
                            : ("Role change failed: " + r.out));
                })));

                gap(cPad, 12);
                cPad.addView(Ui.text(this, "USB Mode (Gadget HAL safe)", 12f, Ui.INK_SUB, true));
                gap(cPad, 6);
                cPad.addView(Ui.segmented(this, new String[]{"MTP+ADB", "Tether", "ADB", "Charge"}, usbIdx, i -> Shell.async(() -> {
                    if (i == 0) {
                        Shell.run("/system/bin/settings put global adb_enabled 1; /system/bin/svc usb setScreenUnlockedFunctions mtp; /system/bin/svc usb setFunctions mtp", 8);
                        toast("USB: MTP + ADB");
                    } else if (i == 1) {
                        Shell.run("/system/bin/settings put global adb_enabled 1; /system/bin/svc usb setFunctions rndis", 8);
                        toast("USB: Tethering + ADB");
                    } else if (i == 2) {
                        Shell.run("/system/bin/settings put global adb_enabled 1; /system/bin/svc usb setScreenUnlockedFunctions none; /system/bin/svc usb setFunctions", 8);
                        toast("USB: ADB only");
                    } else {
                        Shell.run("/system/bin/svc usb setScreenUnlockedFunctions none; /system/bin/svc usb setFunctions; /system/bin/settings put global adb_enabled 0", 8);
                        toast("USB: Charging only");
                    }
                })));

                gap(cPad, 12);
                cPad.addView(Ui.text(this, "Private DNS", 12f, Ui.INK_SUB, true));
                gap(cPad, 6);
                cPad.addView(Ui.segmented(this, new String[]{"Off", "Auto", "1.1.1.1", "AdGuard"}, dIdx, i -> Shell.async(() -> {
                    if (i == 0) Shell.putSetting("global", "private_dns_mode", "off");
                    else if (i == 1) Shell.putSetting("global", "private_dns_mode", "opportunistic");
                    else if (i == 2) {
                        Shell.putSetting("global", "private_dns_specifier", "1dot1dot1dot1.cloudflare-dns.com");
                        Shell.putSetting("global", "private_dns_mode", "hostname");
                    } else {
                        Shell.putSetting("global", "private_dns_specifier", "dns.adguard.com");
                        Shell.putSetting("global", "private_dns_mode", "hostname");
                    }
                    toast("Private DNS updated");
                })));
                connInner.addView(cPad);
                connInner.addView(Ui.insetDivider(this, 60));
                connInner.addView(Ui.actionRow(this, R.drawable.ic_usb, 0, "Reset USB (MTP + ADB)", "Restore Gadget HAL", v ->
                        Shell.async(() -> {
                            Shell.run("/system/bin/settings put global adb_enabled 1; /system/bin/svc usb setScreenUnlockedFunctions mtp; /system/bin/svc usb setFunctions mtp", 8);
                            toast("USB reset: MTP + ADB");
                        })));
                connInner.addView(Ui.insetDivider(this, 60));
                connInner.addView(Ui.switchRow(this, R.drawable.ic_bolt, 0, "Keep GMS & FCM Unfrozen",
                        "Whitelist Play Services from Doze", cnPushGms, v -> Shell.async(() -> {
                            Shell.putSetting("global", "samver_cn_gms_unfreeze", v ? "1" : "0");
                            Shell.Result r;
                            if (v) {
                                r = Shell.run("dumpsys deviceidle whitelist +com.google.android.gms +com.android.vending +com.google.android.gsf; cmd appops set com.google.android.gms RUN_ANY_IN_BACKGROUND allow; cmd appops set com.google.android.gms RUN_IN_BACKGROUND allow", 12);
                            } else {
                                r = Shell.run("dumpsys deviceidle whitelist -com.google.android.gms -com.android.vending -com.google.android.gsf", 12);
                            }
                            toast(r.ok() ? (v ? "GMS & FCM unfrozen" : "GMS whitelist removed") : "GMS policy failed");
                        })));
                connInner.addView(Ui.insetDivider(this, 60));
                connInner.addView(Ui.switchRow(this, R.drawable.ic_layers, 0, "Global Background Push",
                        "Keep push apps active when screen off", cnPushBg, v -> Shell.async(() -> {
                            Shell.putSetting("global", "samver_cn_bg_push", v ? "1" : "0");
                            Shell.putSetting("global", "device_idle_constants", v ? "inactive_to=300000,sensing_to=0,locating_to=0" : "");
                            Shell.setProp("persist.sys.miui_power_mode", v ? "0" : "1");
                            toast(v ? "Global push ON" : "Global push OFF");
                        })));
                connInner.addView(Ui.insetDivider(this, 60));
                connInner.addView(Ui.actionRow(this, R.drawable.ic_refresh, 0, "Wake GMS / Push Heartbeat", "Trigger MCS/GCM", v ->
                        Shell.async(() -> {
                            Shell.run("dumpsys deviceidle whitelist +com.google.android.gms +com.android.vending; cmd appops set com.google.android.gms RUN_ANY_IN_BACKGROUND allow; am broadcast -a com.google.android.intent.action.MCS_HEARTBEAT; am broadcast -a com.google.android.intent.action.GCM_RECONNECT", 12);
                            toast("GMS / Push woken");
                        })));

                hwInner.addView(Ui.switchRow(this, R.drawable.ic_mute, 0, "Mute Camera Shutter", "Silent photo & video shutter", shutterMute, v ->
                        Shell.async(() -> Shell.putSetting("system", "csc_pref_camera_forced_shuttersound_key", v ? "0" : "1"))));
                hwInner.addView(Ui.insetDivider(this, 0));
                final int[] torchState = {fSavedBr, fLiveBr > 0 ? 1 : 0};
                LinearLayout torchPad = new LinearLayout(this);
                torchPad.setOrientation(LinearLayout.VERTICAL);
                torchPad.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 14));
                final TextView torchValLbl = Ui.numText(this, "Torch Intensity: " + torchState[0] + " / 500 (" + (torchState[0] * 100 / 500) + "%)", 12f, Ui.INK, true);
                torchPad.addView(torchValLbl);
                torchPad.addView(Ui.text(this, "Single physical LED (led:torch_0 + switch_2)", 10.8f, Ui.INK_SUB, false));
                gap(torchPad, 6);
                final Runnable applyTorch = () -> Shell.async(() -> {
                    int br = torchState[0], m = torchState[1];
                    String offCmd = "echo 0 > /sys/class/leds/led:switch_2/brightness; echo 0 > /sys/class/leds/led:switch_0/brightness; echo 0 > /sys/class/leds/led:torch_0/brightness; echo 0 > /sys/class/leds/led:torch_1/brightness";
                    Shell.run(m == 0 ? offCmd : (offCmd + "; echo " + br + " > /sys/class/leds/led:torch_0/brightness; echo 1 > /sys/class/leds/led:switch_2/brightness"), 6);
                    Shell.putSetting("global", "samver_torch_intensity", String.valueOf(br));
                    Shell.putSetting("global", "samver_torch_mode", String.valueOf(m));
                });
                SeekBar torchSeek = new SeekBar(this);
                torchSeek.setMax(48);
                torchSeek.setProgress((torchState[0] - 20) / 10);
                torchSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                    @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                        torchState[0] = 20 + (p * 10);
                        torchValLbl.setText("Torch Intensity: " + torchState[0] + " / 500 (" + (torchState[0] * 100 / 500) + "%)");
                    }
                    @Override public void onStartTrackingTouch(SeekBar s) {}
                    @Override public void onStopTrackingTouch(SeekBar s) {
                        if (torchState[1] != 0) applyTorch.run();
                        else Shell.async(() -> Shell.putSetting("global", "samver_torch_intensity", String.valueOf(torchState[0])));
                    }
                });
                torchPad.addView(torchSeek);
                gap(torchPad, 8);
                torchPad.addView(Ui.segmented(this, new String[]{"Off", "50", "200", "350", "500"}, fTSegIdx, i -> {
                    int val = presets[i];
                    if (val == 0) {
                        torchState[1] = 0; applyTorch.run(); toast("Torch OFF");
                    } else {
                        torchState[0] = val; torchState[1] = 1;
                        torchSeek.setProgress((val - 20) / 10);
                        applyTorch.run(); toast("Torch ON @ " + val + "/500");
                    }
                }));
                hwInner.addView(torchPad);
            });
        });
    }

    private void renderOverlays(LinearLayout ovList, StudioViews.StatusBarPreview sbPrev) {
        ovList.removeAllViews();
        if (cachedOverlays == null) return;
        int activeTotal = 0, shown = 0;
        String q = overlayQuery.toLowerCase(Locale.ROOT).trim();
        for (OverlayRepo.Item it : cachedOverlays) {
            if (it.enabled) activeTotal++;
            if (!it.category.equals(activeCat)) continue;
            if (!q.isEmpty() && !it.label.toLowerCase(Locale.ROOT).contains(q) && !it.pkg.toLowerCase(Locale.ROOT).contains(q)) continue;
            shown++;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(this, 14), Ui.dp(this, 11), Ui.dp(this, 14), Ui.dp(this, 11));
            row.setBackground(Ui.ripple(this, Color.TRANSPARENT, 0));
            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            info.addView(Ui.text(this, it.label, 14f, it.enabled ? ThemeEngine.accent() : Ui.INK, it.enabled));
            info.addView(Ui.text(this, it.pkg, 10f, Ui.INK_DIM, false));
            row.addView(info);
            row.addView(Ui.badge(this, it.enabled ? "ACTIVE" : "Apply",
                    it.enabled ? Ui.GREEN : Ui.INK_SUB, it.enabled ? 0xFF102417 : Ui.SURFACE_HIGH));
            row.setOnClickListener(v -> Shell.async(() -> { toast(OverlayRepo.applyExclusive(cachedOverlays, it, autoReloadOv)); Shell.ui(() -> renderOverlays(ovList, sbPrev)); }));
            ovList.addView(row);
            ovList.addView(Ui.insetDivider(this, 14));
        }
        if (shown == 0) {
            TextView empty = Ui.text(this, "No matching overlays.", 12.5f, Ui.INK_SUB, false);
            empty.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
            ovList.addView(empty);
        }
        sbPrev.setSummary(activeTotal == 0 ? "Stock HyperOS 4 icons" : activeTotal + " verified overlay(s) active");
    }

    private void toggleBlacklist(String key) {
        String cur = Shell.getSetting("secure", "icon_blacklist", "");
        List<String> list = new ArrayList<>();
        if (!cur.isEmpty()) for (String s : cur.split(",")) if (!s.trim().isEmpty()) list.add(s.trim());
        if (list.contains(key)) { list.remove(key); toast("Showing " + key); }
        else { list.add(key); toast("Hidden " + key); }
        Shell.putSetting("secure", "icon_blacklist", String.join(",", list));
    }

    private void openPerAppPicker(String title) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.round(Ui.SURFACE, Ui.OUTLINE_STRONG, Math.max(1, Ui.dp(this, 0.8f)), Ui.dp(this, 24)));
        box.setPadding(Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 14));
        box.addView(Ui.text(this, title, 17.5f, Ui.INK, true));
        box.addView(Ui.text(this, "Tap app to cycle Balanced / Battery / Performance / Gaming", 11.2f, Ui.INK_SUB, false));
        gap(box, 10);
        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 340)));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.addView(Ui.text(this, "Reading installed apps...", 12.5f, Ui.INK_SUB, false));
        sv.addView(list);
        box.addView(sv);
        gap(box, 10);
        AlertDialog dlg = new AlertDialog.Builder(this).setView(box).create();
        if (dlg.getWindow() != null) dlg.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        box.addView(Ui.button(this, "Done", ThemeEngine.accent(), Color.WHITE, v -> dlg.dismiss()));
        dlg.show();
        Shell.async(() -> {
            List<String> pkgs = FileUtil.listThirdPartyPackages();
            if (pkgs.isEmpty()) pkgs.addAll(Arrays.asList("com.android.vending", "com.miui.gallery", "com.android.camera"));
            JSONObject map = PowerEngine.loadAppProfiles();
            Shell.ui(() -> {
                list.removeAllViews();
                for (String pkg : pkgs) {
                    LinearLayout row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10));
                    row.setBackground(Ui.ripple(this, Color.TRANSPARENT, 10));
                    TextView tv = Ui.text(this, pkg, 12.2f, Ui.INK, false);
                    tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    String cur = map.optString(pkg, "Balanced");
                    TextView pill = Ui.badge(this, cur, !"Balanced".equals(cur) ? ThemeEngine.accent() : Ui.INK_SUB, Ui.SURFACE_HIGH);
                    row.addView(tv);
                    row.addView(pill);
                    row.setOnClickListener(v -> {
                        String c = map.optString(pkg, "Balanced");
                        int idx = Arrays.asList(PowerEngine.PROFILES).indexOf(c);
                        String nxt = PowerEngine.PROFILES[(idx + 1) % PowerEngine.PROFILES.length];
                        try {
                            if ("Balanced".equals(nxt)) map.remove(pkg);
                            else map.put(pkg, nxt);
                            Shell.async(() -> PowerEngine.saveAppProfiles(map));
                        } catch (Throwable ignored) {}
                        pill.setText(nxt);
                        pill.setTextColor("Balanced".equals(nxt) ? Ui.INK_SUB : ThemeEngine.accent());
                    });
                    list.addView(row);
                    list.addView(Ui.insetDivider(this, 8));
                }
            });
        });
    }

    private void openPerAppHzPicker() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.round(Ui.SURFACE, Ui.OUTLINE_STRONG, Math.max(1, Ui.dp(this, 0.8f)), Ui.dp(this, 24)));
        box.setPadding(Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 14));
        box.addView(Ui.text(this, "Per-App Refresh Rate", 17.5f, Ui.INK, true));
        box.addView(Ui.text(this, "Tap app to cycle Auto / 60 / 90 / 120 Hz", 11.2f, Ui.INK_SUB, false));
        gap(box, 10);
        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 340)));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.addView(Ui.text(this, "Reading installed apps...", 12.5f, Ui.INK_SUB, false));
        sv.addView(list);
        box.addView(sv);
        gap(box, 10);
        AlertDialog dlg = new AlertDialog.Builder(this).setView(box).create();
        if (dlg.getWindow() != null) dlg.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        box.addView(Ui.button(this, "Done", ThemeEngine.accent(), Color.WHITE, v -> dlg.dismiss()));
        dlg.show();
        final String[] opts = {"Auto", "60", "90", "120"};
        Shell.async(() -> {
            List<String> pkgs = FileUtil.listThirdPartyPackages();
            JSONObject hzMap = PowerEngine.loadAppHz();
            Shell.ui(() -> {
                list.removeAllViews();
                if (pkgs.isEmpty()) { list.addView(Ui.text(this, "No third-party apps installed.", 12.5f, Ui.INK_SUB, false)); return; }
                for (String pkg : pkgs) {
                    LinearLayout row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10));
                    row.setBackground(Ui.ripple(this, Color.TRANSPARENT, 10));
                    TextView tv = Ui.text(this, pkg, 12.2f, Ui.INK, false);
                    tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    String cur = hzMap.optString(pkg, "Auto");
                    TextView pill = Ui.badge(this, "Auto".equals(cur) ? "Auto" : (cur + " Hz"), !"Auto".equals(cur) ? ThemeEngine.accent() : Ui.INK_SUB, Ui.SURFACE_HIGH);
                    row.addView(tv);
                    row.addView(pill);
                    row.setOnClickListener(v -> {
                        String c = hzMap.optString(pkg, "Auto");
                        int idx = Arrays.asList(opts).indexOf(c);
                        String nxt = opts[(idx + 1) % opts.length];
                        try {
                            if ("Auto".equals(nxt)) hzMap.remove(pkg);
                            else hzMap.put(pkg, nxt);
                            boolean any = hzMap.length() > 0;
                            RoutinesEngine.setPerAppHzEnabled(this, any);
                            Shell.async(() -> PowerEngine.saveAppHz(hzMap));
                            if (any && !ProfileWatcherService.sRunning) startForegroundService(new Intent(this, ProfileWatcherService.class));
                        } catch (Throwable ignored) {}
                        pill.setText("Auto".equals(nxt) ? "Auto" : (nxt + " Hz"));
                        pill.setTextColor("Auto".equals(nxt) ? Ui.INK_SUB : ThemeEngine.accent());
                    });
                    list.addView(row);
                    list.addView(Ui.insetDivider(this, 8));
                }
            });
        });
    }

    private void openPerAppDexoptDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.round(Ui.SURFACE, Ui.OUTLINE_STRONG, Math.max(1, Ui.dp(this, 0.8f)), Ui.dp(this, 24)));
        box.setPadding(Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 14));
        box.addView(Ui.text(this, "Per-App Dexopt", 17.5f, Ui.INK, true));
        TextView status = Ui.text(this, "Tap an app to compile (verify / profile / speed)", 11.2f, Ui.INK_SUB, false);
        box.addView(status);
        gap(box, 8);
        final int[] modeIdx = {2};
        final String[] modes = {"verify", "speed-profile", "speed"};
        box.addView(Ui.segmented(this, new String[]{"verify", "profile", "speed"}, modeIdx[0], i -> modeIdx[0] = i));
        gap(box, 10);
        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 310)));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.addView(Ui.text(this, "Loading apps...", 12.5f, Ui.INK_SUB, false));
        sv.addView(list);
        box.addView(sv);
        gap(box, 10);
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        final String[] runningPkg = {""};
        AlertDialog dlg = new AlertDialog.Builder(this).setView(box).create();
        if (dlg.getWindow() != null) dlg.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        TextView cancelBtn = Ui.button(this, "Cancel Compile", 0xFF2B1416, Ui.RED, v -> {
            cancelled.set(true);
            String rp = runningPkg[0];
            DexoptNotifReceiver.cancel(this);
            Shell.async(() -> {
                if (!rp.isEmpty()) Shell.run("pkill -f 'cmd package compile.*" + rp + "' 2>/dev/null; pkill -f 'dex2oat.*" + rp + "' 2>/dev/null", 5);
                Shell.ui(() -> status.setText("Cancelled"));
            });
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.rightMargin = Ui.dp(this, 8);
        cancelBtn.setLayoutParams(clp);
        TextView done = Ui.button(this, "Close", ThemeEngine.accent(), Color.WHITE, v -> dlg.dismiss());
        done.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        btns.addView(cancelBtn);
        btns.addView(done);
        box.addView(btns);
        dlg.show();

        Shell.async(() -> {
            List<String> pkgs = new ArrayList<>(Arrays.asList("com.android.settings", "com.android.camera", "com.android.systemui",
                    "miui.systemui.plugin", "com.miui.screenshot", "com.miui.miwallpaper", "com.miui.aod",
                    "com.android.dialer", "org.lunaris.dolby", "org.lunaris.markup"));
            for (String p : FileUtil.listThirdPartyPackages()) if (!pkgs.contains(p)) pkgs.add(p);
            Shell.ui(() -> {
                list.removeAllViews();
                for (String pkg : pkgs) {
                    LinearLayout row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10));
                    row.setBackground(Ui.ripple(this, Color.TRANSPARENT, 10));
                    TextView tv = Ui.text(this, pkg, 12.2f, Ui.INK, false);
                    tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    TextView badge = Ui.badge(this, "Run", ThemeEngine.accent(), Ui.SURFACE_HIGH);
                    row.addView(tv);
                    row.addView(badge);
                    row.setOnClickListener(v -> {
                        if (!runningPkg[0].isEmpty()) { toast("Compile already running"); return; }
                        cancelled.set(false);
                        runningPkg[0] = pkg;
                        String mode = modes[modeIdx[0]];
                        status.setText("Compiling " + pkg + " (" + mode + ")...");
                        badge.setText("...");
                        DexoptNotifReceiver.post(this, 0, 1, pkg, false);
                        Shell.async(() -> {
                            Shell.Result r = Shell.run("/system/bin/cmd package compile -m " + mode + " -f " + Shell.quote(pkg), 180);
                            boolean wasCancelled = cancelled.get();
                            runningPkg[0] = "";
                            Shell.ui(() -> {
                                if (wasCancelled) { badge.setText("Stop"); status.setText("Cancelled " + pkg); }
                                else if (r.ok() && r.out.contains("Success")) { badge.setText("OK"); badge.setTextColor(Ui.GREEN); status.setText("Compiled " + pkg); DexoptNotifReceiver.post(this, 1, 1, pkg, true); }
                                else { badge.setText("Fail"); badge.setTextColor(Ui.RED); status.setText("Failed: " + r.out); DexoptNotifReceiver.cancel(this); }
                            });
                        });
                    });
                    list.addView(row);
                    list.addView(Ui.insetDivider(this, 8));
                }
            });
        });
    }

    private void openCacheCleanerDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.round(Ui.SURFACE, Ui.OUTLINE_STRONG, Math.max(1, Ui.dp(this, 0.8f)), Ui.dp(this, 24)));
        box.setPadding(Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 14));
        box.addView(Ui.text(this, "Per-App Cache Cleaner", 17.5f, Ui.INK, true));
        box.addView(Ui.text(this, "Clears app caches only (never logins/data).", 11.2f, Ui.INK_SUB, false));
        gap(box, 10);
        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 320)));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.addView(Ui.text(this, "Scanning caches...", 12.5f, Ui.INK_SUB, false));
        sv.addView(list);
        box.addView(sv);
        gap(box, 10);
        AlertDialog dlg = new AlertDialog.Builder(this).setView(box).create();
        if (dlg.getWindow() != null) dlg.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        TextView clearAll = Ui.button(this, "Clear All", 0xFF2B1416, Ui.RED, v -> Shell.async(() -> {
            Shell.run("/system/bin/pm trim-caches 999G", 20);
            toast("All caches trimmed");
            Shell.ui(dlg::dismiss);
        }));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.rightMargin = Ui.dp(this, 8);
        clearAll.setLayoutParams(clp);
        TextView done = Ui.button(this, "Close", ThemeEngine.accent(), Color.WHITE, v -> dlg.dismiss());
        done.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        btns.addView(clearAll);
        btns.addView(done);
        box.addView(btns);
        dlg.show();

        Shell.async(() -> {
            List<String> pkgs = FileUtil.listThirdPartyPackages();
            List<String[]> rows = new ArrayList<>();
            for (String p : pkgs) {
                String out = Shell.run("du -sk /data/data/" + Shell.quote(p) + "/cache /sdcard/Android/data/" + Shell.quote(p) + "/cache 2>/dev/null | awk '{s+=$1} END {print s+0}'", 4).out.trim();
                int kb = 0;
                try { kb = Integer.parseInt(out); } catch (Throwable ignored) {}
                if (kb > 0) rows.add(new String[]{p, String.valueOf(kb)});
            }
            rows.sort((a, b) -> Integer.compare(Integer.parseInt(b[1]), Integer.parseInt(a[1])));
            Shell.ui(() -> {
                list.removeAllViews();
                if (rows.isEmpty()) { list.addView(Ui.text(this, "No sizeable app caches found.", 12.5f, Ui.INK_SUB, false)); return; }
                for (String[] r : rows) {
                    String pkg = r[0];
                    int kb = Integer.parseInt(r[1]);
                    String sz = kb >= 1024 ? String.format(Locale.US, "%.1f MB", kb / 1024f) : (kb + " KB");
                    LinearLayout row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10));
                    row.setBackground(Ui.ripple(this, Color.TRANSPARENT, 10));
                    TextView tv = Ui.text(this, pkg, 12.2f, Ui.INK, false);
                    tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    TextView pill = Ui.badge(this, sz, Ui.AMBER, Ui.SURFACE_HIGH);
                    row.addView(tv);
                    row.addView(pill);
                    row.setOnClickListener(v -> Shell.async(() -> {
                        Shell.run("rm -rf /data/data/" + Shell.quote(pkg) + "/cache/* /data/user_de/0/" + Shell.quote(pkg) + "/cache/* /sdcard/Android/data/" + Shell.quote(pkg) + "/cache/* 2>/dev/null", 8);
                        toast("Cleared cache: " + pkg);
                        Shell.ui(() -> { pill.setText("0 KB"); pill.setTextColor(Ui.GREEN); });
                    }));
                    list.addView(row);
                    list.addView(Ui.insetDivider(this, 8));
                }
            });
        });
    }

    private Uri writeDownloadFile(String displayName, String mime, String subDir, byte[] data) {
        try {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Downloads.DISPLAY_NAME, displayName);
            cv.put(MediaStore.Downloads.MIME_TYPE, mime);
            cv.put(MediaStore.Downloads.RELATIVE_PATH, "Download" + (subDir.isEmpty() ? "" : ("/" + subDir)));
            Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            if (uri == null) return null;
            try (java.io.OutputStream os = getContentResolver().openOutputStream(uri)) {
                if (os == null) return null;
                os.write(data);
            }
            return uri;
        } catch (Throwable t) {
            return null;
        }
    }

    private void grabTesterLogs() {
        String ts = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        String fname = "hos4_logs_" + ts + ".txt";
        toast("Capturing tester logs...");
        StringBuilder sb = new StringBuilder();
        sb.append("=== HOS4 LOG CAPTURE ").append(new Date()).append(" ===\n");
        sb.append("=== UNAME ===\n").append(Shell.run("uname -a", 4).out).append('\n');
        sb.append("=== SELINUX ===\n").append(Shell.run("getenforce", 3).out).append('\n');
        sb.append("=== GETPROP ===\n").append(Shell.run("getprop", 6).out).append('\n');
        sb.append("=== TOMBSTONES ===\n").append(Shell.run("ls -lt /data/tombstones 2>/dev/null | head -n 10", 5).out).append('\n');
        sb.append("=== DMESG (tail 350) ===\n").append(Shell.run("dmesg 2>/dev/null | tail -n 350", 8).out).append('\n');
        sb.append("=== LOGCAT (tail 600) ===\n").append(Shell.run("logcat -d -t 600", 8).out).append('\n');
        Uri saved = writeDownloadFile(fname, "text/plain", "", sb.toString().getBytes(StandardCharsets.UTF_8));
        if (saved != null) {
            toast("Saved: /sdcard/Download/" + fname);
        } else {
            toast("Log capture failed");
        }
    }

    private void backupConfig() {
        try {
            List<OverlayRepo.Item> items = cachedOverlays != null ? cachedOverlays : OverlayRepo.loadAll();
            JSONArray ov = new JSONArray();
            for (OverlayRepo.Item i : items) if (i.enabled) ov.put(i.pkg);
            JSONObject obj = new JSONObject();
            obj.put("overlays", ov);
            obj.put("recents", Shell.getSetting("global", "task_stack_view_layout_style", "2"));
            obj.put("user_hz", Shell.getSetting("system", "user_refresh_rate", "0"));
            obj.put("anim", Shell.getSetting("global", "transition_animation_scale", "1.0"));
            obj.put("clock_sec", Shell.getSetting("secure", "clock_seconds", "0"));
            obj.put("dns_mode", Shell.getSetting("global", "private_dns_mode", "opportunistic"));
            obj.put("dns_host", Shell.getSetting("global", "private_dns_specifier", ""));
            obj.put("blacklist", Shell.getSetting("secure", "icon_blacklist", ""));
            obj.put("blur_pct", ThemeEngine.blurPct());
            obj.put("scrim_pct", ThemeEngine.scrimPct());
            obj.put("card_opacity_pct", ThemeEngine.cardOpacityPct());
            obj.put("theme_preset", ThemeEngine.preset());
            obj.put("backdrop", ThemeEngine.backdrop());
            obj.put("match_wallpaper", ThemeEngine.isMatchWallpaper());
            String fname = "samver_config.json";
            Uri saved = writeDownloadFile(fname, "application/json", "Samver", obj.toString(2).getBytes(StandardCharsets.UTF_8));
            toast(saved != null ? ("Exported: /sdcard/Download/Samver/" + fname) : "Export failed");
        } catch (Throwable t) {
            toast("Export failed: " + t.getMessage());
        }
    }

    private void applyConfigJson(String json) {
        try {
            JSONObject obj = new JSONObject(json);
            if (obj.has("blur_pct")) ThemeEngine.setBlurPct(this, obj.optInt("blur_pct", 35));
            if (obj.has("scrim_pct")) ThemeEngine.setScrimPct(this, obj.optInt("scrim_pct", 58));
            if (obj.has("card_opacity_pct")) ThemeEngine.setCardOpacityPct(this, obj.optInt("card_opacity_pct", 78));
            if (obj.has("theme_preset")) ThemeEngine.setPreset(this, obj.optString("theme_preset", "Auto"));
            else if (obj.has("match_wallpaper")) ThemeEngine.setMatchWallpaper(this, obj.optBoolean("match_wallpaper", true));
            if (obj.has("backdrop")) ThemeEngine.setBackdrop(this, obj.optString("backdrop", "anime_neon"));
            JSONArray ov = obj.optJSONArray("overlays");
            if (ov != null) {
                for (int i = 0; i < ov.length(); i++) Shell.run("/system/bin/cmd overlay enable --user 0 " + Shell.quote(ov.getString(i)), 10);
                if (autoReloadOv) Shell.run("killall com.android.systemui 2>/dev/null || true", 5);
            }
            if (obj.has("recents")) Shell.putSetting("global", "task_stack_view_layout_style", obj.optString("recents", "2"));
            if (obj.has("user_hz")) {
                String ur = obj.optString("user_hz", "0");
                if ("0".equals(ur) || ur.isEmpty()) Shell.run("settings put system is_smart_fps 1; settings put system user_refresh_rate 0; settings put system min_refresh_rate 60.0; settings put system peak_refresh_rate 120.0", 5);
                else Shell.run("settings put system is_smart_fps 0; settings put system user_refresh_rate " + ur + "; settings put system min_refresh_rate " + ur + ".0; settings put system peak_refresh_rate " + ur + ".0", 5);
            }
            if (obj.has("anim")) {
                String a = obj.optString("anim", "1.0");
                Shell.putSetting("global", "window_animation_scale", a);
                Shell.putSetting("global", "transition_animation_scale", a);
                Shell.putSetting("global", "animator_duration_scale", a);
            }
            if (obj.has("clock_sec")) Shell.putSetting("secure", "clock_seconds", obj.optString("clock_sec", "0"));
            if (obj.has("dns_mode")) Shell.putSetting("global", "private_dns_mode", obj.optString("dns_mode", "opportunistic"));
            if (obj.has("dns_host")) Shell.putSetting("global", "private_dns_specifier", obj.optString("dns_host", ""));
            if (obj.has("blacklist")) Shell.putSetting("secure", "icon_blacklist", obj.optString("blacklist", ""));
            cachedOverlays = null;
            toast("Config imported & applied");
            Shell.ui(() -> switchTab(activeTab));
        } catch (Throwable t) {
            toast("Invalid config JSON: " + t.getMessage());
        }
    }

    private void launchAodActivity(String cls) {
        try {
            Intent ai = new Intent();
            ai.setComponent(new ComponentName("com.miui.aod", cls));
            ai.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(ai);
        } catch (Throwable t) {
            Shell.async(() -> {
                Shell.Result r = Shell.run("/system/bin/am start -n com.miui.aod/" + cls, 6);
                if (!r.ok() || r.out.contains("Error")) toast("AOD launch failed: " + (r.out.isEmpty() ? t.getMessage() : r.out));
            });
        }
    }

    private void syncWatcherService() {
        if (RoutinesEngine.anyActive(this)) {
            startForegroundService(new Intent(this, ProfileWatcherService.class));
            toast("Samver Engine active");
        } else {
            stopService(new Intent(this, ProfileWatcherService.class));
            toast("Samver Engine stopped");
        }
    }

    private void openFontPicker() {
        String[] fonts = {
                "MiSansLatinVF.ttf|MiSans VF (Default)|/system/fonts/MiSansLatinVF.ttf",
                "MiSansRoundedF.ttf|MiSans Rounded|/product/fonts/MiSansRoundedF.ttf",
                "MiSansSquareF.ttf|MiSans Square|/product/fonts/MiSansSquareF.ttf",
                "MiSerif.ttf|MiSerif|/product/fonts/MiSerif.ttf",
                "Interscaled-Regular.otf|Inter Scaled|/product/fonts/Interscaled-Regular.otf",
                "InterMono-SemiBold.otf|Inter Mono|/product/fonts/InterMono-SemiBold.otf",
                "BebasNeue-Mono.otf|Bebas Neue Mono|/product/fonts/BebasNeue-Mono.otf",
                "ChamberiDisplay-Semibold.ttf|Chamberi Display|/product/fonts/ChamberiDisplay-Semibold.ttf",
                "DelaGothicOne.otf|Dela Gothic One|/product/fonts/DelaGothicOne.otf",
                "GulfsDisplay-ExtraExpandedItalic.otf|Gulfs Display|/product/fonts/GulfsDisplay-ExtraExpandedItalic.otf",
                "MichromaMono.otf|Michroma Mono|/product/fonts/MichromaMono.otf",
                "MiHaus.ttf|MiHaus|/product/fonts/MiHaus.ttf",
                "CommutersSansMono.otf|Commuters Sans Mono|/product/fonts/CommutersSansMono.otf"
        };
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.round(Ui.SURFACE, Ui.OUTLINE_STRONG, Math.max(1, Ui.dp(this, 0.8f)), Ui.dp(this, 24)));
        box.setPadding(Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 14));
        box.addView(Ui.text(this, "Font Library", 18f, Ui.INK, true));
        box.addView(Ui.text(this, "Live preview from /product/fonts", 11.2f, Ui.INK_SUB, false));
        gap(box, 10);
        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 360)));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list);
        box.addView(sv);
        gap(box, 10);
        AlertDialog dlg = new AlertDialog.Builder(this).setView(box).create();
        if (dlg.getWindow() != null) dlg.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        box.addView(Ui.button(this, "Close", ThemeEngine.accent(), Color.WHITE, v -> dlg.dismiss()));
        String curPath = Ui.getFontPath();
        for (String entry : fonts) {
            String[] sp = entry.split("\\|");
            String name = sp[1], path = sp[2];
            File f = new File(path);
            if (!f.exists()) continue;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(this, 10), Ui.dp(this, 11), Ui.dp(this, 10), Ui.dp(this, 11));
            row.setBackground(Ui.ripple(this, Color.TRANSPARENT, 10));
            TextView tv = Ui.text(this, name, 15f, path.equals(curPath) ? ThemeEngine.accent() : Ui.INK, false);
            try { tv.setTypeface(Typeface.createFromFile(f)); } catch (Throwable ignored) {}
            tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(tv);
            if (path.equals(curPath)) row.addView(Ui.badge(this, "ACTIVE", Ui.GREEN, 0xFF102417));
            row.setOnClickListener(v -> {
                Ui.setFontPath(path);
                getSharedPreferences("samver_theme", MODE_PRIVATE).edit().putString("custom_font", path).apply();
                Shell.async(() -> {
                    Shell.run("mkdir -p /data/system/theme/fonts && cp -f " + Shell.quote(path) + " /data/system/theme/fonts/Roboto-Regular.ttf && chmod 0644 /data/system/theme/fonts/Roboto-Regular.ttf", 6);
                    toast("Font applied: " + name);
                });
                dlg.dismiss();
                switchTab(activeTab);
            });
            list.addView(row);
            list.addView(Ui.insetDivider(this, 10));
        }
        dlg.show();
    }

    private void openNetBlockPicker() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.round(Ui.SURFACE, Ui.OUTLINE_STRONG, Math.max(1, Ui.dp(this, 0.8f)), Ui.dp(this, 24)));
        box.setPadding(Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 14));
        box.addView(Ui.text(this, "Per-App Internet Blocker", 17.5f, Ui.INK, true));
        box.addView(Ui.text(this, "Tap app to block/allow via iptables + ip6tables", 11.2f, Ui.INK_SUB, false));
        gap(box, 10);
        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 340)));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.addView(Ui.text(this, "Reading installed apps...", 12.5f, Ui.INK_SUB, false));
        sv.addView(list);
        box.addView(sv);
        gap(box, 10);
        AlertDialog dlg = new AlertDialog.Builder(this).setView(box).create();
        if (dlg.getWindow() != null) dlg.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        TextView clr = Ui.button(this, "Unblock All", 0xFF2B1416, Ui.RED, v -> {
            Shell.async(() -> { NetBlock.clearAll(); toast("All apps unblocked"); });
            dlg.dismiss();
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.rightMargin = Ui.dp(this, 8);
        clr.setLayoutParams(clp);
        TextView done = Ui.button(this, "Done", ThemeEngine.accent(), Color.WHITE, v -> dlg.dismiss());
        done.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        btns.addView(clr);
        btns.addView(done);
        box.addView(btns);
        dlg.show();
        Shell.async(() -> {
            List<String> pkgs = FileUtil.listThirdPartyPackages();
            Set<String> blocked = NetBlock.loadBlocked();
            Shell.ui(() -> {
                list.removeAllViews();
                if (pkgs.isEmpty()) { list.addView(Ui.text(this, "No third-party apps installed.", 12.5f, Ui.INK_SUB, false)); return; }
                for (String pkg : pkgs) {
                    LinearLayout row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10));
                    row.setBackground(Ui.ripple(this, Color.TRANSPARENT, 10));
                    TextView tv = Ui.text(this, pkg, 12.2f, Ui.INK, false);
                    tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    boolean isB = blocked.contains(pkg);
                    TextView pill = Ui.badge(this, isB ? "BLOCKED" : "ALLOWED", isB ? Ui.RED : Ui.GREEN, isB ? 0xFF2B1416 : 0xFF102417);
                    row.addView(tv);
                    row.addView(pill);
                    row.setOnClickListener(v -> Shell.async(() -> {
                        boolean nowB = NetBlock.toggle(pkg);
                        toast((nowB ? "Blocked " : "Allowed ") + pkg);
                        Shell.ui(() -> {
                            pill.setText(nowB ? "BLOCKED" : "ALLOWED");
                            pill.setTextColor(nowB ? Ui.RED : Ui.GREEN);
                            pill.setBackground(Ui.round(nowB ? 0xFF2B1416 : 0xFF102417, 0, 0, Ui.dp(this, 9)));
                        });
                    }));
                    list.addView(row);
                    list.addView(Ui.insetDivider(this, 8));
                }
            });
        });
    }
}
