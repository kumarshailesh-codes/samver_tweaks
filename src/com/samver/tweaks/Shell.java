package com.samver.tweaks;

import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.os.Handler;
import android.os.Looper;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class Shell {
    public static final ExecutorService EXEC = Executors.newFixedThreadPool(4);
    public static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String SOCK_PATH = "/dev/socket/samver_ctl";
    private static volatile Boolean sHasSu = null;

    public static final class Result {
        public final int code;
        public final String out;

        public Result(int code, String out) {
            this.code = code;
            this.out = out == null ? "" : out.trim();
        }

        public boolean ok() {
            return code == 0;
        }
    }

    public static boolean hasRoot() {
        Result r = runDaemon("PING", 4000);
        if (r != null && r.ok() && r.out.contains("ROOT_OK")) {
            return true;
        }
        Result su = execLocal(new String[]{"/system/bin/su", "-c", "id"}, 3);
        boolean ok = su.ok() && su.out.contains("uid=0");
        sHasSu = ok;
        return ok;
    }

    public static boolean isRooted() {
        if (sHasSu != null) return sHasSu;
        Result su = execLocal(new String[]{"/system/bin/su", "-c", "id"}, 2);
        boolean ok = su.ok() && su.out.contains("uid=0");
        sHasSu = ok;
        return ok;
    }

    public static void resetCache() {
        sHasSu = null;
    }

    public static Result run(String cmd) {
        return run(cmd, 25);
    }

    private static boolean needsSuFallback(Result r) {
        if (r == null) return true;
        if (r.ok()) return false;
        String lo = r.out.toLowerCase(java.util.Locale.ROOT);
        return lo.contains("permission denied")
                || lo.contains("selinux")
                || lo.contains("securityexception")
                || lo.contains("unable to set property")
                || lo.contains("failed to set property")
                || lo.contains("service ") && lo.contains("not found")
                || lo.contains("cannot find service")
                || lo.contains("is not accessible")
                || lo.contains("operation not permitted")
                || lo.contains("avc:");
    }

    public static Result run(String cmd, int timeoutSec) {
        Result dr = runDaemon(cmd, timeoutSec * 1000);
        if (dr != null && dr.ok()) {
            return dr;
        }
        // Fallback to /system/bin/su when daemon is absent OR blocked by vendor SELinux policy
        if (dr == null || needsSuFallback(dr)) {
            if (isRooted()) {
                Result su = execLocal(new String[]{"/system/bin/su", "-c", cmd}, timeoutSec);
                if (su.ok() || dr == null) return su;
            }
        }
        if (dr != null) return dr;
        return execLocal(new String[]{"/system/bin/sh", "-c", cmd}, timeoutSec);
    }

    private static Result runDaemon(String cmd, int timeoutMs) {
        LocalSocket sock = null;
        try {
            sock = new LocalSocket();
            sock.connect(new LocalSocketAddress(SOCK_PATH, LocalSocketAddress.Namespace.FILESYSTEM));
            sock.setSoTimeout(timeoutMs);
            OutputStream os = sock.getOutputStream();
            String wire = "PING".equals(cmd) ? "PING" : ("/system/bin/sh -c " + quote(cmd));
            os.write((wire + "\n").getBytes(StandardCharsets.UTF_8));
            os.flush();
            InputStream is = sock.getInputStream();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0) {
                bos.write(buf, 0, n);
                if (bos.size() > 65536) break;
            }
            String full = bos.toString("UTF-8");
            int nl = full.indexOf('\n');
            if (nl < 0) return new Result(1, full);
            String hdr = full.substring(0, nl).trim();
            String body = full.substring(nl + 1);
            int code = 0;
            int col = hdr.indexOf(':');
            if (col >= 0) {
                try { code = Integer.parseInt(hdr.substring(col + 1)); } catch (Throwable ignored) {}
            } else if (hdr.startsWith("ERR")) {
                code = 1;
            }
            return new Result(code, body);
        } catch (Throwable t) {
            return null;
        } finally {
            if (sock != null) {
                try { sock.close(); } catch (Throwable ignored) {}
            }
        }
    }

    private static Result execLocal(String[] argv, int timeoutSec) {
        Process p = null;
        try {
            p = new ProcessBuilder(argv).redirectErrorStream(true).start();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            final Process proc = p;
            Thread t = new Thread(() -> {
                try (InputStream is = proc.getInputStream()) {
                    byte[] buf = new byte[2048];
                    int n;
                    while ((n = is.read(buf)) > 0) {
                        bos.write(buf, 0, n);
                        if (bos.size() > 32768) break;
                    }
                } catch (Throwable ignored) {}
            });
            t.start();
            boolean done = p.waitFor(timeoutSec, TimeUnit.SECONDS);
            if (!done) {
                p.destroyForcibly();
                return new Result(-1, "Timed out");
            }
            t.join(800);
            return new Result(p.exitValue(), bos.toString("UTF-8"));
        } catch (Throwable t) {
            return new Result(-1, String.valueOf(t.getMessage()));
        } finally {
            if (p != null) try { p.destroy(); } catch (Throwable ignored) {}
        }
    }

    public static String getProp(String key, String def) {
        Result r = run("/system/bin/getprop " + key, 4);
        if (r.ok() && !r.out.isEmpty()) return r.out;
        if (isRooted()) {
            Result su = execLocal(new String[]{"/system/bin/su", "-c", "/system/bin/getprop " + key}, 4);
            if (su.ok() && !su.out.isEmpty()) return su.out;
        }
        return def;
    }

    public static boolean setProp(String key, String val) {
        return run("/system/bin/setprop " + key + " " + quote(val), 5).ok();
    }

    public static String getSetting(String ns, String key, String def) {
        Result r = run("/system/bin/settings get " + ns + " " + key, 5);
        if (!r.ok() || r.out.isEmpty() || "null".equals(r.out)) return def;
        return r.out;
    }

    public static boolean putSetting(String ns, String key, String val) {
        return run("/system/bin/settings put " + ns + " " + key + " " + quote(val), 5).ok();
    }

    public static Result installApkStream(java.io.File apk, int timeoutSec) {
        if (apk == null || !apk.exists()) return new Result(1, "APK missing");
        long len = apk.length();
        // Stream verified APK bytes over /dev/socket/samver_ctl
        LocalSocket sock = null;
        try {
            sock = new LocalSocket();
            sock.connect(new LocalSocketAddress(SOCK_PATH, LocalSocketAddress.Namespace.FILESYSTEM));
            sock.setSoTimeout(timeoutSec * 1000);
            OutputStream os = sock.getOutputStream();
            os.write(("OTA_INSTALL " + len + "\n").getBytes(StandardCharsets.UTF_8));
            try (java.io.FileInputStream fis = new java.io.FileInputStream(apk)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = fis.read(buf)) > 0) os.write(buf, 0, n);
            }
            os.flush();
            InputStream is = sock.getInputStream();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0) {
                bos.write(buf, 0, n);
                if (bos.size() > 16384) break;
            }
            String full = bos.toString("UTF-8");
            int nl = full.indexOf('\n');
            if (nl >= 0) {
                String hdr = full.substring(0, nl).trim();
                String body = full.substring(nl + 1);
                int code = hdr.startsWith("OK") ? 0 : 1;
                if (code == 0 && body.contains("Success")) return new Result(0, body);
                // If running against an older daemon without OTA_INSTALL, fall through to su
                if (body.contains("inaccessible") || body.contains("not found") || body.contains("Syntax error")) {
                    // fall back below
                } else {
                    if (!isRooted()) return new Result(code, body);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (sock != null) try { sock.close(); } catch (Throwable ignored) {}
        }
        if (isRooted()) {
            String src = quote(apk.getAbsolutePath());
            return execLocal(new String[]{
                    "/system/bin/su", "-c",
                    "cp -f " + src + " /data/local/tmp/samver_ota.apk && chmod 0644 /data/local/tmp/samver_ota.apk && /system/bin/pm install -r -d /data/local/tmp/samver_ota.apk; RC=$?; rm -f /data/local/tmp/samver_ota.apk; exit $RC"
            }, timeoutSec);
        }
        return new Result(1, "OTA daemon unavailable");
    }

    public static String quote(String s) {
        return "'" + s.replace("'", "'\"'\"'") + "'";
    }

    public static void async(Runnable r) { EXEC.execute(r); }
    public static void ui(Runnable r) { MAIN.post(r); }
}
