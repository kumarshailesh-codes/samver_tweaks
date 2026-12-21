package com.samver.tweaks;

import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class FileUtil {
    private FileUtil() {}

    public static String readText(String path) {
        Shell.Result r = Shell.run("[ -f " + Shell.quote(path) + " ] && cat " + Shell.quote(path), 6);
        return r.ok() ? r.out : "";
    }

    public static boolean writeText(String path, String content) {
        String b64 = Base64.encodeToString(content.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
        String dir = path.substring(0, path.lastIndexOf('/'));
        Shell.Result r = Shell.run("mkdir -p " + Shell.quote(dir) + " && printf '%s' " + Shell.quote(b64) + " | base64 -d > " + Shell.quote(path) + " && chmod 0644 " + Shell.quote(path), 10);
        return r.ok();
    }

    public static List<String> listThirdPartyPackages() {
        Shell.Result r = Shell.run("/system/bin/pm list packages -3", 10);
        List<String> out = new ArrayList<>();
        if (!r.ok()) return out;
        for (String ln : r.out.split("\n")) {
            if (ln.startsWith("package:")) {
                String p = ln.substring(8).trim();
                if (!p.isEmpty()) out.add(p);
            }
        }
        Collections.sort(out);
        return out;
    }
}
