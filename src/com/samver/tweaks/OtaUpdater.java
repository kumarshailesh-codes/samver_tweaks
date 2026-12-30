package com.samver.tweaks;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

public final class OtaUpdater {
    private static final String PREF = "samver_ota";
    private static final String RELEASE_API = "https://api.github.com/repos/kumarshailesh-codes/samver_tweaks/releases/latest";
    private static volatile boolean sChecking = false;

    public interface Callback {
        void onStatus(String msg, boolean updated);
    }

    public static boolean isAutoEnabled(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean("auto_ota", true);
    }

    public static void setAutoEnabled(Context c, boolean on) {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putBoolean("auto_ota", on).apply();
    }

    public static String getLastStatus(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("last_status", "Not checked yet");
    }

    private static void saveStatus(Context c, String msg) {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                .putString("last_status", msg)
                .putLong("last_check_ms", System.currentTimeMillis())
                .apply();
    }

    public static long currentVersionCode(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
        } catch (Throwable t) {
            return 0L;
        }
    }

    public static String currentVersionName(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "?";
        }
    }

    public static void checkAndAutoInstall(Context c, boolean force, Callback cb) {
        if (sChecking) {
            if (cb != null) cb.onStatus("Update check already running...", false);
            return;
        }
        if (!force && !isAutoEnabled(c)) return;
        sChecking = true;
        Shell.async(() -> {
            try {
                String relJson = httpGetString(RELEASE_API);
                JSONObject rel = new JSONObject(relJson);
                JSONArray assets = rel.optJSONArray("assets");
                String metaUrl = null;
                String fallbackApkUrl = null;
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject a = assets.getJSONObject(i);
                        String nm = a.optString("name", "");
                        String dl = a.optString("browser_download_url", "");
                        if ("version.json".equalsIgnoreCase(nm) && dl.startsWith("https://")) metaUrl = dl;
                        if (nm.endsWith(".apk") && dl.startsWith("https://")) fallbackApkUrl = dl;
                    }
                }
                if (metaUrl == null) {
                    String msg = "No version.json in latest release";
                    saveStatus(c, msg);
                    if (cb != null) cb.onStatus(msg, false);
                    return;
                }
                JSONObject meta = new JSONObject(httpGetString(metaUrl));
                long remoteCode = meta.optLong("versionCode", 0L);
                String remoteName = meta.optString("versionName", "?");
                String sha256Exp = meta.optString("sha256", "").toLowerCase(java.util.Locale.ROOT).trim();
                String apkUrl = meta.optString("apkUrl", fallbackApkUrl == null ? "" : fallbackApkUrl);
                long localCode = currentVersionCode(c);

                if (remoteCode <= localCode) {
                    String msg = "Up to date (v" + currentVersionName(c) + ")";
                    saveStatus(c, msg);
                    if (cb != null) cb.onStatus(msg, false);
                    return;
                }
                if (!apkUrl.startsWith("https://github.com/kumarshailesh-codes/samver_tweaks/releases/")
                        || sha256Exp.length() != 64) {
                    String msg = "OTA rejected: invalid URL/SHA-256";
                    saveStatus(c, msg);
                    if (cb != null) cb.onStatus(msg, false);
                    return;
                }

                if (cb != null) cb.onStatus("Downloading v" + remoteName + "...", false);
                File tmpApk = new File(c.getCacheDir(), "samver_ota.apk");
                httpDownload(apkUrl, tmpApk);

                String gotSha = sha256File(tmpApk);
                if (!sha256Exp.equals(gotSha)) {
                    tmpApk.delete();
                    String msg = "OTA rejected: SHA-256 mismatch";
                    saveStatus(c, msg);
                    if (cb != null) cb.onStatus(msg, false);
                    return;
                }

                if (!verifyMatchingSignature(c, tmpApk)) {
                    tmpApk.delete();
                    String msg = "OTA rejected: signing cert mismatch";
                    saveStatus(c, msg);
                    if (cb != null) cb.onStatus(msg, false);
                    return;
                }

                // Stream verified APK directly via samver_ctld (or su fallback on older daemon)
                Shell.Result r = Shell.installApkStream(tmpApk, 90);
                tmpApk.delete();
                if (r.ok() && r.out.contains("Success")) {
                    String msg = "Auto-updated to v" + remoteName;
                    saveStatus(c, msg);
                    if (cb != null) cb.onStatus(msg, true);
                } else {
                    String msg = "Install failed: " + r.out;
                    saveStatus(c, msg);
                    if (cb != null) cb.onStatus(msg, false);
                }
            } catch (Throwable t) {
                String msg = "Offline / check failed: " + (t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage());
                saveStatus(c, msg);
                if (cb != null) cb.onStatus(msg, false);
            } finally {
                sChecking = false;
            }
        });
    }

    private static boolean verifyMatchingSignature(Context c, File apk) {
        try {
            PackageManager pm = c.getPackageManager();
            int flags = PackageManager.GET_SIGNING_CERTIFICATES;
            PackageInfo cur = pm.getPackageInfo(c.getPackageName(), flags);
            PackageInfo arc = pm.getPackageArchiveInfo(apk.getAbsolutePath(), flags);
            if (cur == null || arc == null || cur.signingInfo == null || arc.signingInfo == null) return false;
            Signature[] cs = cur.signingInfo.getApkContentsSigners();
            Signature[] as = arc.signingInfo.getApkContentsSigners();
            if (cs == null || as == null || cs.length == 0 || as.length == 0) return false;
            return cs[0].equals(as[0]);
        } catch (Throwable t) {
            return false;
        }
    }

    private static String httpGetString(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(7000);
        conn.setReadTimeout(9000);
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        conn.setRequestProperty("User-Agent", "SamverTweaks-OTA");
        conn.setInstanceFollowRedirects(true);
        try (InputStream is = conn.getInputStream()) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.toString(StandardCharsets.UTF_8.name());
        } finally {
            conn.disconnect();
        }
    }

    private static void httpDownload(String urlStr, File out) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", "SamverTweaks-OTA");
        conn.setInstanceFollowRedirects(true);
        try (InputStream is = conn.getInputStream(); FileOutputStream fos = new FileOutputStream(out)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) fos.write(buf, 0, n);
        } finally {
            conn.disconnect();
        }
    }

    private static String sha256File(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (FileInputStream fis = new FileInputStream(f)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = fis.read(buf)) > 0) md.update(buf, 0, n);
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) sb.append(String.format(java.util.Locale.ROOT, "%02x", b));
        return sb.toString();
    }
}
