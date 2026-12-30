package com.learnmagic.desktop;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.learnmagic.core.LaunchOptions;
import com.learnmagic.core.LearnMagicGame;

import java.util.Locale;

/**
 * Desktop entry point.
 *
 * Dev switches:
 *   --lang ru|en            starting language
 *   --demo                  autopilot (kites, casts, draws runes) for visual checks
 *   --autoClose SEC         exit after N seconds
 *   --screenshot PATH       save back buffer PNG
 *   --screenshotAfter SEC   when to take the screenshot (default 3)
 *   --stayAfterShot         do not exit right after the screenshot
 */
public final class DesktopLauncher {
    private DesktopLauncher() {
    }

    public static void main(String[] args) {
        LaunchOptions opt = new LaunchOptions();
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--lang":
                    if (i + 1 < args.length) opt.lang = args[++i].toLowerCase(Locale.ROOT);
                    break;
                case "--demo":
                    opt.demo = true;
                    break;
                case "--keepRun":
                    opt.keepRun = true;
                    break;
                case "--updates":
                    opt.openUpdates = true;
                    break;
                case "--pause":
                    opt.openPaused = true;
                    break;
                case "--afterUpdate":
                    if (i + 1 < args.length) {
                        try {
                            opt.afterUpdatePid = Long.parseLong(args[++i].trim());
                        } catch (NumberFormatException ignored) {
                        }
                    }
                    break;
                case "--autoClose":
                    if (i + 1 < args.length) opt.autoClose = Float.parseFloat(args[++i]);
                    break;
                case "--screenshot":
                    if (i + 1 < args.length) opt.screenshot = args[++i];
                    break;
                case "--screenshotAfter":
                    if (i + 1 < args.length) opt.screenshotAfter = Float.parseFloat(args[++i]);
                    break;
                case "--stayAfterShot":
                    opt.exitAfterShot = false;
                    break;
                case "--demoKillAt":
                    if (i + 1 < args.length) opt.demoKillAt = Float.parseFloat(args[++i]);
                    break;
                case "--fullscreen":
                    opt.fullscreen = true;
                    break;
                case "--testPauseAt":
                    if (i + 1 < args.length) opt.testPauseAt = Float.parseFloat(args[++i]);
                    break;
                case "--freshRun":
                    opt.freshRun = true;
                    break;
                case "--forgeDemo":
                    opt.forgeDemo = true;
                    break;
                case "--dlg":
                    if (i + 1 < args.length) opt.devDialog = args[++i].toLowerCase(Locale.ROOT);
                    break;
                case "--dlgChoose":
                    if (i + 1 < args.length) opt.devDialogChoose = Integer.parseInt(args[++i].trim());
                    break;
                case "--journal":
                    opt.devJournal = true;
                    break;
                case "--giveOrbs":
                    if (i + 1 < args.length) opt.giveOrbs = Integer.parseInt(args[++i].trim());
                    break;
                case "--givePower":
                    if (i + 1 < args.length) opt.givePower = Integer.parseInt(args[++i].trim());
                    break;
                case "--giveDark":
                    if (i + 1 < args.length) opt.giveDark = Integer.parseInt(args[++i].trim());
                    break;
                case "--darkZone":
                    opt.darkZone = true;
                    break;
                case "--element":
                    if (i + 1 < args.length) opt.element = args[++i].trim().toLowerCase(Locale.ROOT);
                    break;
                case "--learnAll":
                    opt.learnAll = true;
                    break;
                case "--menu":
                    opt.menu = true;
                    break;
                case "--tab":
                    if (i + 1 < args.length) opt.treeTab = args[++i].trim().toLowerCase(Locale.ROOT);
                    break;
                case "--seal":
                    if (i + 1 < args.length) opt.devSeal = args[++i].trim();
                    break;
                case "--sealDemo":
                    opt.sealDemo = true;
                    break;
                case "--items":
                    if (i + 1 < args.length) opt.giveItems = args[++i].trim();
                    break;
                case "--fakeUpdate":
                    if (i + 1 < args.length) opt.fakeUpdate = args[++i].trim();
                    break;
                case "--fakeUpdateReady":
                    opt.fakeUpdateReady = true;
                    break;
                case "--trainDemo":
                    opt.trainDemo = true;
                    break;
                case "--treePan":
                    if (i + 1 < args.length) opt.treePan = args[++i];
                    break;
                case "--book":
                    opt.devBook = true;
                    break;
                case "--shopDemo":
                    opt.shopDemo = true;
                    break;
                case "--autoBackAt":
                    if (i + 1 < args.length) opt.autoBackAt = Float.parseFloat(args[++i]);
                    break;
                case "--clicks":
                    if (i + 1 < args.length) opt.devClicks = args[++i];
                    break;
                case "--scene":
                    if (i + 1 < args.length) opt.scene = args[++i].toLowerCase(Locale.ROOT);
                    break;
                case "--spawn":
                    if (i + 1 < args.length) opt.spawn = args[++i];
                    break;
                case "--uiMouse":
                    if (i + 1 < args.length) opt.uiMouse = args[++i];
                    break;
                case "--testToggleFs":
                    if (i + 1 < args.length) {
                        String[] parts = args[++i].split(",");
                        opt.testToggleFullscreenAt = new float[parts.length];
                        for (int k = 0; k < parts.length; k++) {
                            opt.testToggleFullscreenAt[k] = Float.parseFloat(parts[k].trim());
                        }
                    }
                    break;
                case "--window":
                    if (i + 1 < args.length) {
                        String[] wh = args[++i].toLowerCase(Locale.ROOT).split("x");
                        if (wh.length == 2) {
                            opt.windowWidth = Math.max(480, Integer.parseInt(wh[0].trim()));
                            opt.windowHeight = Math.max(270, Integer.parseInt(wh[1].trim()));
                        }
                    }
                    break;
                default:
                    System.out.println("Unknown option: " + args[i]);
                    break;
            }
        }

        if (opt.devClicks != null && !opt.devClicks.trim().isEmpty()) {
            String[] parts = opt.devClicks.split(";");
            java.util.ArrayList<float[]> parsed = new java.util.ArrayList<>();
            for (String part : parts) {
                try {
                    String[] tp = part.trim().split(":");
                    String[] xy = tp[1].split(",");
                    String ts = tp[0].trim();
                    // "m" prefix: only move the cursor there (hover check), do not click
                    boolean moveOnly = ts.startsWith("m");
                    if (moveOnly) ts = ts.substring(1);
                    float tv = Float.parseFloat(ts);
                    parsed.add(new float[]{moveOnly ? -tv : tv, Float.parseFloat(xy[0].trim()), Float.parseFloat(xy[1].trim())});
                } catch (RuntimeException e) {
                    System.out.println("Bad --clicks entry: " + part);
                }
            }
            parsed.sort((a, b) -> Float.compare(Math.abs(a[0]), Math.abs(b[0])));
            opt.devClickTimes = new float[parsed.size()];
            opt.devClickX = new float[parsed.size()];
            opt.devClickY = new float[parsed.size()];
            for (int k = 0; k < parsed.size(); k++) {
                opt.devClickTimes[k] = parsed.get(k)[0];
                opt.devClickX[k] = parsed.get(k)[1];
                opt.devClickY[k] = parsed.get(k)[2];
            }
        }

        // restarted into a freshly downloaded update: give the old process a moment to exit first
        if (opt.afterUpdatePid > 0) {
            long deadline = System.currentTimeMillis() + 8000L;
            while (System.currentTimeMillis() < deadline) {
                boolean alive = ProcessHandle.of(opt.afterUpdatePid).map(ProcessHandle::isAlive).orElse(false);
                if (!alive) break;
                try {
                    Thread.sleep(100L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }

        Lwjgl3ApplicationConfiguration cfg = new Lwjgl3ApplicationConfiguration();
        cfg.setTitle("Learn Magic");
        cfg.setWindowedMode(opt.windowWidth, opt.windowHeight);
        cfg.setResizable(true);
        cfg.setWindowSizeLimits(960, 540, -1, -1);
        cfg.useVsync(true);
        cfg.setForegroundFPS(60);
        cfg.setBackBufferConfig(8, 8, 8, 8, 16, 0, 0);
        if (opt.fullscreen) {
            cfg.setFullscreenMode(Lwjgl3ApplicationConfiguration.getDisplayMode());
        }

        new Lwjgl3Application(new LearnMagicGame(opt), cfg);
    }
}
