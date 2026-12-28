package com.learnmagic.desktop;

import com.learnmagic.core.AppInfo;
import com.learnmagic.core.UpdateManager;

/**
 * Command-line check of the in-game updater (no window needed):
 *   UpdateSelfTest [currentVersion] [--download]
 * Prints the parsed latest release and, with --download, downloads the update
 * asset into the working directory. Exit code 0 = check ok, 2 = check failed,
 * 3 = download failed.
 */
public final class UpdateSelfTest {
    private UpdateSelfTest() {
    }

    public static void main(String[] args) {
        String version = AppInfo.VERSION;
        boolean download = false;
        for (String a : args) {
            if ("--download".equals(a)) download = true;
            else if (!a.startsWith("--")) version = a;
        }
        UpdateManager u = new UpdateManager(version);
        boolean ok = u.checkBlocking();
        UpdateManager.Release rel = u.latest;
        System.out.println("updateSelfTest: current=" + version
                + " latest=" + (rel != null ? rel.version : "-")
                + " asset=" + (rel != null ? rel.assetName : "-")
                + " size=" + (rel != null ? rel.assetSize : 0)
                + " state=" + stateName(u.state)
                + " error=" + u.error);
        if (rel != null) {
            System.out.println("updateSelfTest: notes=" + rel.notes.replace("\n", " | "));
        }
        if (!ok) System.exit(2);
        if (download && u.state == UpdateManager.S_AVAILABLE) {
            boolean dl = u.downloadBlocking();
            System.out.println("updateSelfTest: download state=" + stateName(u.state)
                    + " downloaded=" + u.downloaded + " path=" + u.downloadedPath + " error=" + u.error);
            if (!dl) System.exit(3);
        }
        System.exit(0);
    }

    private static String stateName(int s) {
        switch (s) {
            case UpdateManager.S_IDLE: return "IDLE";
            case UpdateManager.S_CHECKING: return "CHECKING";
            case UpdateManager.S_UP_TO_DATE: return "UP_TO_DATE";
            case UpdateManager.S_AVAILABLE: return "AVAILABLE";
            case UpdateManager.S_DOWNLOADING: return "DOWNLOADING";
            case UpdateManager.S_DOWNLOADED: return "DOWNLOADED";
            case UpdateManager.S_ERROR: return "ERROR";
            default: return "?";
        }
    }
}
