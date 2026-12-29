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
    /** "Обновления" modal opened from the pause menu (U). */
    public UpdateOverlay updateOverlay;

    public LearnMagicGame(LaunchOptions options) {
        this.options = options != null ? options : new LaunchOptions();
    }

    @Override
    public void create() {
        loc = new Loc();
        if (loc.hasLang(options.lang)) loc.setLang(options.lang);
        data = GameData.load();
        art = new Art();
        fonts = new Fonts();
        fx = new Fx(art, fonts);
        audio = new Audio();
        audio.startAmbience();
        // demo/screenshot autopilot always starts with a clean, unsaved run
        run = RunState.loadOrNew(options.freshRun || (options.demo && !options.keepRun));
        // knowledge: drop unknown ids; a run that already chose its element always knows its bolt
        com.learnmagic.gameplay.Teaching.normalize(run, data);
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
                String ring = com.learnmagic.gameplay.Teaching.ringRune(data, run.elementId);
                if (bolt != null) run.spellSlots.add(bolt);
                if (bloom != null) run.spellSlots.add(bloom);
                if (lance != null) run.runeSlots.add(lance);
                if (ring != null) run.runeSlots.add(ring);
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
            setScreen(new TreeScreen(this, options, null, 236f, 166f));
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
        Gdx.app.log("LearnMagic", AppInfo.NAME + " " + AppInfo.VERSION + ": " + data.elements.size() + " elements, "
                + data.effects.size() + " effects, " + data.spells.size() + " spells, " + data.runes.size() + " runes, "
                + data.enemies.size() + " enemies");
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
        if (run != null && !options.demo) run.save();
        if (audio != null) audio.dispose();
        if (art != null) art.dispose();
        if (fonts != null) fonts.dispose();
    }
}
