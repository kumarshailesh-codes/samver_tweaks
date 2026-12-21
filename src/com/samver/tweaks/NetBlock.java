package com.samver.tweaks;

import org.json.JSONArray;

import java.util.HashSet;
import java.util.Set;

public final class NetBlock {
    public static final String STORE = "/sdcard/Samver/netblock.json";
    private static final String CHAIN = "SAMVER_NETBLOCK";

    public static Set<String> loadBlocked() {
        Set<String> set = new HashSet<>();
        String txt = FileUtil.readText(STORE);
        if (txt.isEmpty()) return set;
        try {
            JSONArray a = new JSONArray(txt);
            for (int i = 0; i < a.length(); i++) set.add(a.getString(i));
        } catch (Throwable ignored) {}
        return set;
    }

    private static void saveBlocked(Set<String> set) {
        JSONArray a = new JSONArray();
        for (String s : set) a.put(s);
        FileUtil.writeText(STORE, a.toString());
    }

    private static String uidForPkg(String pkg) {
        String out = Shell.run("awk '$1==\"" + pkg + "\"{print $2; exit}' /data/system/packages.list 2>/dev/null", 4).out.trim();
        if (out.matches("\\d+")) return out;
        return "";
    }

    public static void ensureChain() {
        Shell.run(
                "for T in /system/bin/iptables /system/bin/ip6tables; do "
                        + "$T -N " + CHAIN + " 2>/dev/null || true; "
                        + "$T -C OUTPUT -j " + CHAIN + " 2>/dev/null || $T -I OUTPUT 1 -j " + CHAIN + "; "
                        + "done", 8);
    }

    public static boolean toggle(String pkg) {
        Set<String> set = loadBlocked();
        boolean blockNow = !set.contains(pkg);
        if (blockNow) set.add(pkg);
        else set.remove(pkg);
        saveBlocked(set);
        applyAll(set);
        return blockNow;
    }

    public static void clearAll() {
        saveBlocked(new HashSet<>());
        Shell.run(
                "for T in /system/bin/iptables /system/bin/ip6tables; do "
                        + "$T -F " + CHAIN + " 2>/dev/null || true; "
                        + "done", 6);
    }

    public static void applyAll(Set<String> blocked) {
        ensureChain();
        StringBuilder sb = new StringBuilder();
        sb.append("for T in /system/bin/iptables /system/bin/ip6tables; do $T -F ").append(CHAIN).append(" 2>/dev/null || true; done; ");
        for (String pkg : blocked) {
            String uid = uidForPkg(pkg);
            if (!uid.isEmpty()) {
                sb.append("/system/bin/iptables -A ").append(CHAIN).append(" -m owner --uid-owner ").append(uid).append(" -j REJECT 2>/dev/null; ");
                sb.append("/system/bin/ip6tables -A ").append(CHAIN).append(" -m owner --uid-owner ").append(uid).append(" -j REJECT 2>/dev/null; ");
            }
        }
        Shell.run(sb.toString(), 12);
    }
}
