package com.learnmagic.core;

import com.badlogic.gdx.Game;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.Cursor;
import com.learnmagic.audio.Audio;
import com.learnmagic.data.GameData;
import com.learnmagic.gfx.Art;
import com.learnmagic.gfx.Fonts;
import com.learnmagic.gfx.Fx;
import com.learnmagic.i18n.Loc;
import com.learnmagic.interior.InteriorMap;
import com.learnmagic.interior.InteriorScreen;
import com.learnmagic.interior.SigilForgeScreen;
import com.learnmagic.sandbox.SandboxScreen;
import com.learnmagic.town.ShopScreen;
import com.learnmagic.town.TownScreen;
import com.learnmagic.tree.TreeScreen;

/**
 * Application entry. Owns content data, localization and shared rendering
 * services; screens are switchable (sandbox now, town/zones later).
 */
public final class LearnMagicGame extends Game {
    private final LaunchOptions options;
    /** Wall-clock watchdog for dev runs: --autoClose always ends the app even across screen switches. */
    private float globalTime;

    public Loc loc;
    public GameData data;
    public Art art;
    public Fonts fonts;
    public Fx fx;
    public Audio audio;
    /** Persistent state of the current run (orbs, chosen element, last scene). */
    public RunState run;
    /** In-game updater: checks GitHub releases and downloads the new jar. */
    public UpdateManager updates;
    /** Player preferences (language, volume, shake, fullscreen); saved apart from the run. */
    public Settings settings;
    /** Volume that the ambience loop was last started with. */
    private float appliedVolume = -1f;
    /** "Обновления" modal opened from the pause menu (U). */
    public UpdateOverlay updateOverlay;

    public LearnMagicGame(LaunchOptions options) {
        this.options = options != null ? options : new LaunchOptions();
    }

    @Override
    public void create() {
        // preferences live apart from the run: language, master volume, screen shake, fullscreen
        settings = Settings.loadOrNew();
        loc = new Loc();
        loc.setLang(initialLanguage(options.lang, settings));
        data = GameData.load();
        art = new Art();
        fonts = new Fonts();
        fx = new Fx(art, fonts);
        fx.shakeEnabled = settings.shake;
        audio = new Audio();
        audio.setMaster(settings.volume);
        appliedVolume = settings.volume;
        audio.startAmbience();
        // demo/screenshot autopilot always starts with a clean, unsaved run
        run = RunState.loadOrNew(options.freshRun || (options.demo && !options.keepRun));
        // knowledge: drop unknown ids; a run that already chose its element always knows its bolt
        com.learnmagic.gameplay.Teaching.normalize(run, data);
        // dev: --items a,b,c puts items into the bag (screenshots / flow checks)
        if (options.giveItems != null && !options.giveItems.isEmpty()) {
            for (String id : options.giveItems.split(",")) {
                com.learnmagic.gameplay.Items.add(run, id.trim());
            }
        }
        // a normal launch starts at the main menu; dev scenes / --demo / --menu-less flags go straight into the game
        boolean menuFirst = options.menu || (options.scene == null && !options.demo);
        if (menuFirst) {
            setScreen(new MainMenuScreen(this, options));
        } else {
        // dev: --giveOrbs N adds N orbs of EVERY element (prices mix own element with small off-element extras)
        if (options.giveOrbs > 0) for (int i = 0; i < run.elementOrbs.length; i++) run.elementOrbs[i] += options.giveOrbs;
        if (options.givePower > 0) run.powerOrbs += options.givePower;
        if (options.giveDark > 0) run.darkOrbs += options.giveDark;
        String scene = options.scene;
        if (scene == null) scene = options.demo ? "clearing" : run.savedAt;
        // dev: --element X performs the ritual of X (for --scene clearing / --demo / tree screenshots)
        if (options.element != null && !options.element.isEmpty()) {
            if (!run.elementChosen || !options.element.equals(run.elementId)) {
                com.learnmagic.gameplay.Teaching.chooseElement(run, data, options.element);
            }
        }
        boolean clearingScene = "clearing".equals(scene) || "clearing_dark".equals(scene)
                || (run.savedAt != null && run.savedAt.startsWith("clearing"));
        // a fresh run that starts in the clearing (dev/demo) still needs an element to cast anything:
        // the ritual is auto-performed with fire (or --element), and the demo autopilot knows the whole kit
        if (!run.elementChosen && (options.demo || clearingScene || options.learnAll)) {
            com.learnmagic.gameplay.Teaching.chooseElement(run, data, "fire");
        }
        if (options.learnAll || options.demo) {
            com.learnmagic.gameplay.Teaching.learnAll(run, data);
            if (options.demo) {
                // the autopilot uses the kit of the run's own element (data order would pick fire)
                run.spellSlots = new java.util.ArrayList<>();
                run.runeSlots = new java.util.ArrayList<>();
                String bolt = com.learnmagic.gameplay.Teaching.boltSpell(data, run.elementId);
                String bloom = com.learnmagic.gameplay.Teaching.bloomSpell(data, run.elementId);
                String lance = com.learnmagic.gameplay.Teaching.lanceRune(data, run.elementId);
                String wave = com.learnmagic.gameplay.Teaching.waveRune(data, run.elementId);
                if (bolt != null) run.spellSlots.add(bolt);
                if (bloom != null) run.spellSlots.add(bloom);
                if (lance != null) run.runeSlots.add(lance);
                if (wave != null) run.runeSlots.add(wave);
            }
        }
        if ("town".equals(scene)) {
            run.savedAt = "town";
            setScreen(new TownScreen(this, options));
        } else if ("shop_ui".equals(scene)) {
            run.savedAt = "town";
            setScreen(new ShopScreen(this, options, false, 236f, 166f));
        } else if ("shop_ui_int".equals(scene)) {
            run.savedAt = "int_shop";
            setScreen(new ShopScreen(this, options, true, 444f, 214f));
        } else if ("tree".equals(scene)) {
            run.savedAt = "town";
            int treeTab = TreeScreen.TAB_SUMMARY;
            if ("core".equals(options.treeTab)) treeTab = TreeScreen.TAB_CORE;
            else if ("weapon".equals(options.treeTab)) treeTab = TreeScreen.TAB_WEAPON;
            else if ("runes".equals(options.treeTab)) treeTab = TreeScreen.TAB_RUNES;
            setScreen(new TreeScreen(this, options, null, 236f, 166f, treeTab, TreeScreen.DESK_NONE));
        } else if ("sigil".equals(scene)) {
            run.savedAt = "int_forge";
            setScreen(new SigilForgeScreen(this, options, 288f, 172f));
        } else if ("crucible".equals(scene)) {
            run.savedAt = "int_forge";
            setScreen(new com.learnmagic.interior.OrbCrucibleScreen(this, options, 288f, 172f));
        } else if ("ritual".equals(scene)) {
            run.savedAt = "int_school";
            setScreen(new com.learnmagic.interior.ElementRitualScreen(this, options, "school", 352f, 104f));
        } else if (scene.startsWith("int_") && InteriorMap.isInterior(scene.substring(4))) {
            run.savedAt = scene;
            setScreen(new InteriorScreen(this, options, scene.substring(4)));
        } else if (InteriorMap.isInterior(scene)) {
            run.savedAt = "int_" + scene;
            setScreen(new InteriorScreen(this, options, scene));
        } else if ("clearing_dark".equals(scene)) {
            // the dark clearing (saved there, or --scene clearing_dark): dark orbs drop only here
            if (!run.elementChosen) com.learnmagic.gameplay.Teaching.chooseElement(run, data, "fire");
            run.savedAt = "clearing_dark";
            setScreen(new SandboxScreen(this, options, true));
        } else {
            run.savedAt = "clearing";
            setScreen(new SandboxScreen(this, options));
        }
        } // end of dev / direct scene routing
        updates = new UpdateManager(AppInfo.VERSION);
        updateOverlay = new UpdateOverlay(this);
        // remove jars of older versions downloaded by a previous in-game update (never the running one)
        updates.cleanupOldJars();
        updates.cleanupStaleParts();
        // automatic update check on normal launches; dev runs (demo / screenshots / autoClose) stay offline
        if (options.fakeUpdate != null && !options.fakeUpdate.isEmpty()) {
            // dev/screenshot helper: show the update window as if this version were published (no network)
            String v = options.fakeUpdate;
            String notes = loc.t("update.demoNotes");
            updates.latest = new UpdateManager.Release("v" + v, v, "Learn Magic " + v, notes,
                    "LearnMagic-" + v + ".jar", "", 48_500_000L);
            updates.noticeTimer = 10f;
            if (options.fakeUpdateReady) {
                updates.state = UpdateManager.S_DOWNLOADED;
                updates.downloadedPath = "D:\\Games\\LearnMagic\\LearnMagic-" + v + ".jar";
                updates.downloaded = 48_500_000L;
            } else {
                updates.state = UpdateManager.S_AVAILABLE;
            }
        }
        boolean quiet = options.demo || options.screenshot != null || options.autoClose > 0f || options.fakeUpdate != null;
        if (!quiet) updates.checkAsync(false);
        if (options.openUpdates) updateOverlay.open();
        // the "fullscreen" preference is applied to a normal launch (the main menu), once the first screen exists
        if (menuFirst && settings.fullscreen && !options.menu && options.autoClose <= 0f && options.screenshot == null) {
            try {
                if (!Gdx.graphics.isFullscreen()) Gdx.graphics.setFullscreenMode(Gdx.graphics.getDisplayMode());
            } catch (Exception ignored) {
            }
        }
        Gdx.app.log("LearnMagic", AppInfo.NAME + " " + AppInfo.VERSION + ": " + data.elements.size() + " elements, "
                + data.effects.size() + " effects, " + data.spells.size() + " spells, " + data.runes.size() + " runes, "
                + data.enemies.size() + " enemies");
    }

    /**
     * Language of a fresh start: an explicit dev flag --lang wins, then the language saved in the
     * settings (chosen in the settings menu or with F1), then the default Russian.
     */
    public static String initialLanguage(String cliLang, Settings settings) {
        if (cliLang != null && ("ru".equals(cliLang) || "en".equals(cliLang))) return cliLang;
        if (settings != null && settings.hasLanguage()) return settings.languageCode();
        return "ru";
    }

    /** Remembers the fullscreen preference after an F11 / Alt+Enter toggle so the next launch keeps it. */
    public void rememberFullscreen(boolean on) {
        if (settings == null || settings.fullscreen == on) return;
        settings.fullscreen = on;
        settings.save();
    }

    /** Toggles RU/EN and remembers the choice in the settings file. */
    public void toggleLanguage() {
        loc.toggle();
        if (settings != null) {
            settings.lang = loc.lang();
            settings.save();
        }
    }

    /**
     * Applies the settings after the settings menu changed them (language, volume, screen
     * shake) and writes the settings file. The ambience loop is restarted only when the
     * volume changed, because a looping sound keeps the volume it was started with.
     */
    public void applySettings() {
        if (settings == null) return;
        settings.normalize();
        if (settings.hasLanguage() && !settings.languageCode().equals(loc.lang())) loc.setLang(settings.languageCode());
        if (audio != null) {
            audio.setMaster(settings.volume);
            if (Math.abs(appliedVolume - settings.volume) > 1e-4f) {
                appliedVolume = settings.volume;
                audio.startAmbience();
            }
        }
        if (fx != null) fx.shakeEnabled = settings.shake;
        settings.save();
    }

    /** Opens the screen that matches the run's last scene ("Continue" / "New game" in the main menu). */
    public void openRunScene() {
        String saved = run.savedAt == null ? "town" : run.savedAt;
        boolean clearingSaved = "clearing".equals(saved) || "clearing_dark".equals(saved);
        if (clearingSaved && !run.elementChosen) {
            // saves from before the ritual of the element that were left in the clearing: wake the fire
            // bolt right away (the same migration the dev/demo start does), otherwise the hero is unarmed
            com.learnmagic.gameplay.Teaching.chooseElement(run, data, "fire");
            run.save();
        }
        if (saved.startsWith("int_") && InteriorMap.isInterior(saved.substring(4))) {
            switchScreen(new InteriorScreen(this, options, saved.substring(4)));
        } else if (InteriorMap.isInterior(saved)) {
            switchScreen(new InteriorScreen(this, options, saved));
        } else if ("clearing_dark".equals(saved)) {
            switchScreen(new SandboxScreen(this, options, true));
        } else if ("clearing".equals(saved)) {
            switchScreen(new SandboxScreen(this, options));
        } else {
            run.savedAt = "town";
            switchScreen(new TownScreen(this, options));
        }
    }

    /**
     * Switches to another scene and disposes the old screen (it is no longer needed).
     * Callers inside a render() method must return immediately after this call.
     */
    public void switchScreen(Screen next) {
        Screen old = getScreen();
        setScreen(next);
        if (old != null && old != next) {
            old.dispose();
            // the disposed screen hands the OS cursor back; every game screen draws its own, so hide it again
            try {
                Gdx.graphics.setSystemCursor(Cursor.SystemCursor.None);
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public void render() {
        super.render();
        float frameDt = Math.min(Gdx.graphics.getDeltaTime(), 0.05f);
        if (updates != null) updates.update(frameDt);
        globalTime += frameDt;
        if (options.autoClose > 0f && globalTime > options.autoClose + 6f) {
            Gdx.app.exit();
        }
    }

    @Override
    public void dispose() {
        Screen current = getScreen();
        if (current != null) {
            current.hide();
            current.dispose();
        }
        // quitting from the main menu must not create a phantom save for a run that was never started
        if (run != null && !options.demo && !(current instanceof MainMenuScreen)) run.save();
        if (audio != null) audio.dispose();
        if (art != null) art.dispose();
        if (fonts != null) fonts.dispose();
    }
}
