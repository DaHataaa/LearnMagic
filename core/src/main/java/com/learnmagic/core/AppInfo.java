package com.learnmagic.core;

/**
 * Application identity used by the title screen, the pause menu and the
 * in-game updater. Keep {@link #VERSION} in sync with the Gradle project
 * version and the git tag of the GitHub release ("v" + VERSION).
 */
public final class AppInfo {
    public static final String NAME = "Learn Magic";
    public static final String VERSION = "1.8.0";
    /** GitHub repository ("owner/name") that hosts releases and the updater feed. */
    public static final String REPO = "DaHataaa/LearnMagic";
    public static final String RELEASES_PAGE = "https://github.com/" + REPO + "/releases";
    public static final String LATEST_RELEASE_API = "https://api.github.com/repos/" + REPO + "/releases/latest";
    /** Release asset prefix: the updater downloads "LearnMagic-<version>.jar". */
    public static final String ASSET_PREFIX = "LearnMagic-";

    private AppInfo() {
    }

    /** "v1.2.3" -> "1.2.3"; null-safe. */
    public static String cleanVersion(String tag) {
        if (tag == null) return "";
        String s = tag.trim();
        while (s.startsWith("v") || s.startsWith("V")) s = s.substring(1);
        return s;
    }

    /**
     * Compares two version strings numerically, ignoring a leading "v" and any
     * pre-release suffix ("1.0.0-beta" counts as 1.0.0). Missing parts count as 0.
     * Returns a negative number when {@code a} is older than {@code b}.
     */
    public static int compareVersions(String a, String b) {
        int[] pa = parseVersion(a);
        int[] pb = parseVersion(b);
        int n = Math.max(pa.length, pb.length);
        for (int i = 0; i < n; i++) {
            int va = i < pa.length ? pa[i] : 0;
            int vb = i < pb.length ? pb[i] : 0;
            if (va != vb) return va < vb ? -1 : 1;
        }
        return 0;
    }

    /** True when {@code latest} is strictly newer than {@code current}. */
    public static boolean isNewer(String latest, String current) {
        if (latest == null || cleanVersion(latest).isEmpty()) return false;
        return compareVersions(latest, current) > 0;
    }

    private static int[] parseVersion(String v) {
        String s = cleanVersion(v);
        int end = s.length();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '.' && (c < '0' || c > '9')) {
                end = i;
                break;
            }
        }
        String core = s.substring(0, end);
        if (core.isEmpty()) return new int[0];
        String[] parts = core.split("\\.");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                out[i] = Integer.parseInt(parts[i]);
            } catch (NumberFormatException e) {
                out[i] = 0;
            }
        }
        return out;
    }
}
