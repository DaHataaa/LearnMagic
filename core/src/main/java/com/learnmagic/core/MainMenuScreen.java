package com.learnmagic.core;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Cursor;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.ScreenUtils;
import com.learnmagic.data.ElementDef;
import com.learnmagic.gameplay.Teaching;
import com.learnmagic.gfx.Colors;
import com.learnmagic.gfx.Draw;
import com.learnmagic.gfx.Fx;
import com.learnmagic.gfx.PixelViewport;
import com.learnmagic.town.TownScreen;

import java.util.ArrayList;
import java.util.Random;

/**
 * Main menu: the title screen of Learn Magic. Minimal but complete: Continue (only with a
 * save, showing the element and the last place), New game (with an overwrite confirmation),
 * Settings, Updates (the in-game updater modal) and Quit — plus the version caption and the
 * auto-update badge. Works with mouse and keyboard (arrows/WASD, Enter/Space, Esc), F1
 * switches RU/EN, F11 toggles fullscreen.
 *
 * <p>Settings (their own file {@code ~/.learnmagic/settings.json}, independent of the run):
 * language, master volume (5 steps), screen shake on/off and fullscreen on/off — all applied
 * immediately.
 */
public final class MainMenuScreen extends ScreenAdapter {
    private static final int VIEW_W = 640;
    private static final int VIEW_H = 360;

    private static final int MODE_MENU = 0, MODE_SETTINGS = 1, MODE_CONFIRM = 2;

    // main menu entries
    private static final int E_CONTINUE = 0, E_NEW = 1, E_SETTINGS = 2, E_UPDATES = 3, E_QUIT = 4, E_COUNT = 5;
    private static final float BTN_W = 252f, BTN_H = 28f, BTN_STEP = 34f, BTN_TOP = 222f;
    /** Extra gap between "Continue" (which carries a caption under it) and "New game". */
    private static final float CONTINUE_GAP = 14f;

    // settings rows
    private static final int S_LANG = 0, S_VOLUME = 1, S_SHAKE = 2, S_FULLSCREEN = 3, S_BACK = 4, S_COUNT = 5;

    private final LearnMagicGame game;
    private final LaunchOptions options;
    private final OrthographicCamera cam = new OrthographicCamera(VIEW_W, VIEW_H);
    private final PixelViewport viewport;
    private final SpriteBatch batch;
    private final Fx fx;
    private final GlyphLayout layout = new GlyphLayout();
    private final Color tmp = new Color();
    private final Color tmp2 = new Color();
    private final Color tmp3 = new Color();
    private final Random rng = new Random(0x4D454E55);
    private final ArrayList<String> wrapTmp = new ArrayList<>();

    private float viewWidth = VIEW_W;
    private float wallTime;
    private float mouseX, mouseY;
    private float forcedMouseX = Float.NaN, forcedMouseY = Float.NaN;
    private boolean prevLmb;
    private int devClickIdx;
    private boolean shotTaken;
    private boolean cursorHidden;
    private boolean left;
    private int windowedWidth = 1280, windowedHeight = 720;

    private int mode = MODE_MENU;
    // main menu state
    private boolean hasSave;
    private String saveCaption = "";
    private int selected = E_NEW;
    private int hoverEntry = -1;
    // settings state
    private int setSel = 0;
    private int hoverRow = -1;
    // confirm-new-game state (0 = cancel, 1 = start)
    private int confirmSel = 0;
    private int hoverConfirm = -1;
    private float emberTimer = 0.1f;

    public MainMenuScreen(LearnMagicGame game, LaunchOptions options) {
        this.game = game;
        this.options = options;
        this.viewport = new PixelViewport(VIEW_H, cam);
        this.batch = new SpriteBatch();
        this.fx = new Fx(game.art, game.fonts);
        if (options.uiMouse != null) {
            String[] xy = options.uiMouse.split(",");
            if (xy.length == 2) {
                try {
                    forcedMouseX = Float.parseFloat(xy[0].trim());
                    forcedMouseY = Float.parseFloat(xy[1].trim());
                } catch (NumberFormatException ignored) {
                }
            }
        }
        windowedWidth = options.windowWidth;
        windowedHeight = options.windowHeight;
        refreshSave();
        // keyboard focus starts on Continue when there is something to continue, otherwise on New game
        selected = hasSave ? E_CONTINUE : E_NEW;
    }

    @Override
    public void show() {
        hideSystemCursor();
        viewWidth = viewport.updateToWindow(Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), false);
    }

    @Override
    public void resize(int w, int h) {
        if (w > 0 && h > 0) viewWidth = viewport.updateToWindow(w, h, false);
    }

    /** Re-reads the save file so Continue and its caption always match the disk. */
    private void refreshSave() {
        hasSave = RunState.hasSave();
        RunState s = hasSave ? RunState.peekSaved() : null;
        if (hasSave && s == null) {
            // a file exists but cannot be parsed: treat it as no save (New game will overwrite it)
            hasSave = false;
        }
        saveCaption = hasSave ? saveCaption(s) : game.loc.t("menu.noSave");
    }

    private String saveCaption(RunState s) {
        String saved = s.savedAt == null ? "town" : s.savedAt;
        String sceneKey = "menu.scene." + saved;
        String scene = game.loc.t(sceneKey);
        if (scene.equals(sceneKey)) scene = game.loc.t("menu.scene.town");
        if (!s.elementChosen) return game.loc.t("menu.save.noElement") + " · " + scene;
        String el = s.elementId == null ? "fire" : s.elementId;
        String elKey = "element." + el;
        String elName = game.loc.t(elKey);
        if (elName.equals(elKey)) elName = game.loc.t("element.fire");
        return game.loc.f("menu.save.caption", elName, scene);
    }

    // =========================================================================
    // Layout
    // =========================================================================

    private float cx() {
        return viewWidth * 0.5f;
    }

    private float entryX() {
        return Math.round(cx() - BTN_W * 0.5f);
    }

    /** Button rect of main-menu entry {x, y, w, h}: top = BTN_TOP, going down by BTN_STEP (plus the caption gap). */
    private float[] entryRect(int i) {
        float top = BTN_TOP - i * BTN_STEP - (i >= E_NEW ? CONTINUE_GAP : 0f);
        return new float[]{entryX(), top - BTN_H, BTN_W, BTN_H};
    }

    private float settingsPanelW() {
        return Math.min(420f, viewWidth - 40f);
    }

    private float settingsPanelX() {
        return Math.round(cx() - settingsPanelW() * 0.5f);
    }

    private static final float SET_PANEL_Y = 52f, SET_PANEL_H = 256f;

    private float[] settingsRowRect(int i) {
        float top = SET_PANEL_Y + SET_PANEL_H - 58f - i * 36f;
        return new float[]{settingsPanelX() + 20f, top - 30f, settingsPanelW() - 40f, 30f};
    }

    private float[] settingsBackRect() {
        return new float[]{Math.round(cx() - 78f), SET_PANEL_Y + 14f, 156f, 30f};
    }

    private static final float CONFIRM_W = 400f, CONFIRM_H = 158f;

    private float[] confirmBtnRect(int i) {
        float px = Math.round(cx() - CONFIRM_W * 0.5f);
        float py = Math.round(VIEW_H * 0.5f - CONFIRM_H * 0.5f);
        float w = i == 0 ? 150f : 176f;
        float total = 150f + 10f + 176f;
        float x = Math.round(cx() - total * 0.5f + (i == 1 ? 160f : 0f));
        return new float[]{x, py + 18f, w, 30f};
    }

    private static boolean inRect(float mx, float my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private boolean entryEnabled(int i) {
        return i != E_CONTINUE || hasSave;
    }

    // =========================================================================
    // Input helpers
    // =========================================================================

    private void updateMouse() {
        if (!Float.isNaN(forcedMouseX)) {
            mouseX = forcedMouseX;
            mouseY = forcedMouseY;
            return;
        }
        float gw = Math.max(1, Gdx.graphics.getWidth());
        float gh = Math.max(1, Gdx.graphics.getHeight());
        mouseX = Gdx.input.getX() * viewWidth / gw;
        mouseY = VIEW_H * (1f - Gdx.input.getY() / gh);
    }

    private boolean devClick(float time) {
        if (options.devClickTimes == null) return false;
        boolean fired = false;
        while (devClickIdx < options.devClickTimes.length && time >= options.devClickTimes[devClickIdx]) {
            forcedMouseX = options.devClickX[devClickIdx];
            forcedMouseY = options.devClickY[devClickIdx];
            devClickIdx++;
            fired = true;
        }
        if (fired) updateMouse();
        return fired;
    }

    /** SpriteBatch is alive flag for the post-switch checks: once we switch, render() must stop. */
    private void updateHover() {
        hoverEntry = -1;
        hoverRow = -1;
        hoverConfirm = -1;
        if (mode == MODE_MENU) {
            for (int i = 0; i < E_COUNT; i++) {
                float[] r = entryRect(i);
                if (inRect(mouseX, mouseY, r[0], r[1], r[2], r[3])) hoverEntry = i;
            }
            if (hoverEntry >= 0 && entryEnabled(hoverEntry) && hoverEntry != selected) {
                selected = hoverEntry;
                game.audio.play("ui_switch", 0.22f, 1.08f);
            }
        } else if (mode == MODE_SETTINGS) {
            for (int i = 0; i < S_COUNT; i++) {
                float[] r = i == S_BACK ? settingsBackRect() : settingsRowRect(i);
                if (inRect(mouseX, mouseY, r[0], r[1], r[2], r[3])) hoverRow = i;
            }
            if (hoverRow >= 0 && hoverRow != setSel) {
                setSel = hoverRow;
                game.audio.play("ui_switch", 0.2f, 1.1f);
            }
        } else {
            for (int i = 0; i < 2; i++) {
                float[] r = confirmBtnRect(i);
                if (inRect(mouseX, mouseY, r[0], r[1], r[2], r[3])) hoverConfirm = i;
            }
            if (hoverConfirm >= 0 && hoverConfirm != confirmSel) {
                confirmSel = hoverConfirm;
                game.audio.play("ui_switch", 0.2f, 1.1f);
            }
        }
    }

    @Override
    public void render(float delta) {
        float dt = Math.min(delta, 0.05f);
        wallTime += dt;
        viewWidth = viewport.updateToWindow(Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), false);
        updateMouse();
        boolean scripted = devClick(wallTime);
        if (scripted) updateMouse();
        boolean lmb = Gdx.input.isButtonPressed(Input.Buttons.LEFT);
        boolean clicked = (lmb && !prevLmb) || scripted;
        prevLmb = lmb && !scripted;

        if (options.autoClose > 0f && wallTime >= options.autoClose) {
            Gdx.app.exit();
            return;
        }

        // the update modal is a layer on top of the menu and takes all input while open
        if (game.updateOverlay.isOpen()) {
            boolean esc = Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE) || Gdx.input.isKeyJustPressed(Input.Keys.U);
            game.updateOverlay.update(dt, mouseX, mouseY, lmb, clicked, esc,
                    Gdx.input.isKeyJustPressed(Input.Keys.ENTER) || Gdx.input.isKeyJustPressed(Input.Keys.SPACE),
                    Gdx.input.isKeyJustPressed(Input.Keys.R), viewWidth);
            if (Gdx.input.isKeyJustPressed(Input.Keys.F1)) game.toggleLanguage();
            if (!game.updateOverlay.isOpen()) refreshSave();
        } else {
            if (Gdx.input.isKeyJustPressed(Input.Keys.F1)) {
                game.toggleLanguage();
                refreshSave();
            }
            if (Gdx.input.isKeyJustPressed(Input.Keys.F11)
                    || (Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT) && Gdx.input.isKeyJustPressed(Input.Keys.ENTER))) {
                toggleFullscreen();
            }
            updateHover();
            if (mode == MODE_MENU) {
                if (handleMenuKeys(clicked)) return;
            } else if (mode == MODE_SETTINGS) {
                if (handleSettingsKeys(clicked)) return;
            } else {
                if (handleConfirmKeys(clicked)) return;
            }
            if (Gdx.input.isKeyJustPressed(Input.Keys.U) && mode == MODE_MENU) {
                openUpdates();
            }
        }

        // drifting embers: warm over the hearth side, a few cold violet ones
        emberTimer -= dt;
        while (emberTimer <= 0f) {
            emberTimer += 0.1f + rng.nextFloat() * 0.14f;
            boolean violet = rng.nextFloat() < 0.18f;
            float x = rand(10f, viewWidth - 10f);
            if (violet) {
                fx.ambient(x, rand(-10f, 40f), rand(-5f, 5f), rand(12f, 28f), rand(1.6f, 2.8f),
                        0.66f, rand(0.3f, 0.45f), rand(0.75f, 0.95f), 0.3f, 0.5f, true);
            } else {
                fx.ambient(x, rand(-10f, 40f), rand(-6f, 6f), rand(12f, 30f), rand(1.4f, 2.6f),
                        1f, rand(0.62f, 0.84f), rand(0.34f, 0.55f), 0.28f, 0.6f, true);
            }
        }
        fx.update(dt);

        renderFrame();
        handleScreenshot();
    }

    // =========================================================================
    // Main menu actions
    // =========================================================================

    /** @return true when the screen was switched (the caller must return at once). */
    private boolean handleMenuKeys(boolean clicked) {
        int prev = selected;
        if (Gdx.input.isKeyJustPressed(Input.Keys.UP) || Gdx.input.isKeyJustPressed(Input.Keys.W)) {
            for (int k = 0; k < E_COUNT; k++) {
                selected = (selected - 1 + E_COUNT) % E_COUNT;
                if (entryEnabled(selected)) break;
            }
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.DOWN) || Gdx.input.isKeyJustPressed(Input.Keys.S)) {
            for (int k = 0; k < E_COUNT; k++) {
                selected = (selected + 1) % E_COUNT;
                if (entryEnabled(selected)) break;
            }
        }
        if (selected != prev) game.audio.play("ui_switch", 0.22f, 1.08f);
        boolean activate = Gdx.input.isKeyJustPressed(Input.Keys.ENTER) || Gdx.input.isKeyJustPressed(Input.Keys.SPACE);
        if (clicked && hoverEntry >= 0 && entryEnabled(hoverEntry)) {
            selected = hoverEntry;
            activate = true;
        }
        if (!activate) return false;
        return activateEntry(selected);
    }

    private boolean activateEntry(int i) {
        switch (i) {
            case E_CONTINUE:
                if (!hasSave) {
                    game.audio.play("ui_switch", 0.3f, 0.55f);
                    return false;
                }
                continueGame();
                return true;
            case E_NEW:
                if (hasSave) {
                    game.audio.play("ui_switch", 0.4f, 1.0f);
                    mode = MODE_CONFIRM;
                    confirmSel = 0;
                    hoverConfirm = -1;
                } else {
                    startNewGame();
                    return true;
                }
                return false;
            case E_SETTINGS:
                game.audio.play("ui_switch", 0.4f, 1.05f);
                mode = MODE_SETTINGS;
                setSel = 0;
                hoverRow = -1;
                return false;
            case E_UPDATES:
                openUpdates();
                return false;
            case E_QUIT:
                game.audio.play("ui_switch", 0.5f, 0.9f);
                Gdx.app.exit();
                return true;
            default:
                return false;
        }
    }

    private void openUpdates() {
        game.audio.play("ui_switch", 0.5f, 1.05f);
        game.updateOverlay.open();
        prevLmb = true;
    }

    private void continueGame() {
        game.audio.play("ui_switch", 0.6f, 1.1f);
        game.run = RunState.loadOrNew(false);
        Teaching.normalize(game.run, game.data);
        left = true;
        game.openRunScene();
    }

    private void startNewGame() {
        game.audio.play("ui_switch", 0.6f, 1.15f);
        RunState run = new RunState();
        run.runSeed = new Random().nextLong() | 1L;
        game.run = run;
        Teaching.normalize(run, game.data);
        run.save();
        left = true;
        game.switchScreen(new TownScreen(game, options));
    }

    private void returnToMenu() {
        game.audio.play("ui_switch", 0.45f, 0.95f);
        mode = MODE_MENU;
        hoverEntry = -1;
        refreshSave();
        selected = hasSave ? E_CONTINUE : E_NEW;
    }

    // =========================================================================
    // Settings actions
    // =========================================================================

    private boolean handleSettingsKeys(boolean clicked) {
        int prev = setSel;
        if (Gdx.input.isKeyJustPressed(Input.Keys.UP) || Gdx.input.isKeyJustPressed(Input.Keys.W)) setSel = (setSel - 1 + S_COUNT) % S_COUNT;
        if (Gdx.input.isKeyJustPressed(Input.Keys.DOWN) || Gdx.input.isKeyJustPressed(Input.Keys.S)) setSel = (setSel + 1) % S_COUNT;
        if (setSel != prev) game.audio.play("ui_switch", 0.2f, 1.1f);
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            returnToMenu();
            return false;
        }
        boolean activate = Gdx.input.isKeyJustPressed(Input.Keys.ENTER) || Gdx.input.isKeyJustPressed(Input.Keys.SPACE);
        int dir = 0;
        if (Gdx.input.isKeyJustPressed(Input.Keys.RIGHT) || Gdx.input.isKeyJustPressed(Input.Keys.D)) dir = 1;
        if (Gdx.input.isKeyJustPressed(Input.Keys.LEFT) || Gdx.input.isKeyJustPressed(Input.Keys.A)) dir = -1;
        if (clicked && hoverRow >= 0) {
            setSel = hoverRow;
            activate = true;
        }
        if (setSel == S_BACK) {
            if (activate) returnToMenu();
            return false;
        }
        if (activate && dir == 0) dir = 1;
        if (dir != 0) changeSetting(setSel, dir);
        return false;
    }

    /** Changes one setting by one step (dir +1 / -1) and applies + saves immediately. */
    private void changeSetting(int row, int dir) {
        Settings st = game.settings;
        if (st == null) return;
        switch (row) {
            case S_LANG:
                st.lang = "ru".equals(game.loc.lang()) ? "en" : "ru";
                break;
            case S_VOLUME:
                st.setVolumeStep(st.volumeStep() + dir);
                break;
            case S_SHAKE:
                st.shake = !st.shake;
                break;
            case S_FULLSCREEN:
                st.fullscreen = !st.fullscreen;
                applyFullscreen(st.fullscreen);
                break;
            default:
                return;
        }
        game.applySettings();
        refreshSave();
        game.audio.play("ui_switch", 0.35f, 1.08f);
    }

    private void applyFullscreen(boolean on) {
        try {
            Graphics g = Gdx.graphics;
            if (on && !g.isFullscreen()) {
                windowedWidth = g.getWidth() > 0 ? g.getWidth() : windowedWidth;
                windowedHeight = g.getHeight() > 0 ? g.getHeight() : windowedHeight;
                g.setFullscreenMode(g.getDisplayMode());
            } else if (!on && g.isFullscreen()) {
                g.setWindowedMode(windowedWidth, windowedHeight);
            }
        } catch (Exception ignored) {
        }
    }

    // =========================================================================
    // Confirm-new-game actions
    // =========================================================================

    private boolean handleConfirmKeys(boolean clicked) {
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            returnToMenu();
            return false;
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.LEFT) || Gdx.input.isKeyJustPressed(Input.Keys.RIGHT)
                || Gdx.input.isKeyJustPressed(Input.Keys.A) || Gdx.input.isKeyJustPressed(Input.Keys.D)
                || Gdx.input.isKeyJustPressed(Input.Keys.TAB)) {
            confirmSel = 1 - confirmSel;
            game.audio.play("ui_switch", 0.22f, 1.08f);
        }
        boolean activate = Gdx.input.isKeyJustPressed(Input.Keys.ENTER) || Gdx.input.isKeyJustPressed(Input.Keys.SPACE);
        if (clicked && hoverConfirm >= 0) {
            confirmSel = hoverConfirm;
            activate = true;
        }
        if (!activate) return false;
        if (confirmSel == 1) {
            startNewGame();
            return true;
        }
        returnToMenu();
        return false;
    }

    private float rand(float min, float max) {
        return min + rng.nextFloat() * (max - min);
    }

    // =========================================================================
    // Rendering
    // =========================================================================

    private void renderFrame() {
        float cx = cx();
        float top = VIEW_H;
        ScreenUtils.clear(0.026f, 0.021f, 0.036f, 1f);
        cam.position.set(viewWidth * 0.5f, VIEW_H * 0.5f, 0f);
        cam.update();
        batch.setProjectionMatrix(cam.combined);
        batch.begin();

        // ---- backdrop: warm hearth glow from below, faint magic circle behind the logo
        float pulse = 0.5f + 0.5f * MathUtils.sin(wallTime * 1.7f);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        batch.setColor(1f, 0.56f, 0.28f, 0.15f + 0.035f * pulse);
        batch.draw(game.art.glow, cx - 300f, -210f, 600f, 420f);
        batch.setColor(1f, 0.72f, 0.4f, 0.1f + 0.03f * pulse);
        batch.draw(game.art.glow, cx - 180f, 236f - 110f, 360f, 220f);
        batch.setColor(0.66f, 0.38f, 0.95f, 0.07f + 0.03f * (1f - pulse));
        batch.draw(game.art.glow, cx - 430f, 20f, 300f, 300f);
        batch.draw(game.art.glow, cx + 130f, 170f, 300f, 300f);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        batch.setColor(1f, 1f, 1f, 0.55f);
        batch.draw(game.art.vignette, cx - viewWidth * 0.5f, 0f, viewWidth, VIEW_H);
        batch.setColor(Color.WHITE);

        drawMagicCircle(cx, 284f);
        drawOrbitOrbs(cx, 284f);

        // embers (behind the logo and the buttons)
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        fx.drawAdditive(batch);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);

        drawLogo(cx, 308f);

        if (mode == MODE_MENU) {
            drawMenu(cx);
            drawFooter(cx);
        } else {
            drawMenu(cx);
            // modal overlay dims the menu behind it
            Draw.rect(batch, game.art.white, 0f, 0f, viewWidth, VIEW_H, tmp.set(0.02f, 0.016f, 0.03f, 0.74f));
            if (mode == MODE_SETTINGS) drawSettings(cx);
            else drawConfirm(cx);
            drawFooter(cx);
        }

        if (game.updateOverlay.isOpen()) {
            game.updateOverlay.draw(batch, game.art.white, viewWidth);
            game.updateOverlay.drawCursor(batch, game.art.white);
        } else {
            drawCursor();
        }
        batch.end();
    }

    /** Engraved pixel magic circle behind the logo (concentric rings + ticks + a star). */
    private void drawMagicCircle(float cx, float cy) {
        float spin = wallTime * 0.05f;
        Color c = tmp.set(0.92f, 0.74f, 0.46f, 0.08f);
        Draw.pixelCircle(batch, game.art.white, cx, cy, 132f, 1, c);
        Draw.pixelCircle(batch, game.art.white, cx, cy, 112f, 1, tmp.set(0.92f, 0.74f, 0.46f, 0.11f));
        Draw.pixelCircle(batch, game.art.white, cx, cy, 84f, 1, c);
        for (int k = 0; k < 24; k++) {
            float a = k * MathUtils.PI2 / 24f + spin;
            float r0 = (k % 6 == 0) ? 118f : 124f;
            Draw.pixelLine(batch, game.art.white, cx + MathUtils.cos(a) * r0, cy + MathUtils.sin(a) * r0,
                    cx + MathUtils.cos(a) * 132f, cy + MathUtils.sin(a) * 132f, 1, tmp.set(0.92f, 0.74f, 0.46f, 0.11f));
        }
        // a six-pointed star inside the ring (two slow counter-rotating triangles)
        for (int tri = 0; tri < 2; tri++) {
            float base = spin * 2f + tri * MathUtils.PI / 3f;
            float px0 = 0f, py0 = 0f;
            for (int k = 0; k <= 3; k++) {
                float a = base + k * MathUtils.PI2 / 3f;
                float x = cx + MathUtils.cos(a) * 84f;
                float y = cy + MathUtils.sin(a) * 84f;
                if (k > 0) Draw.pixelLine(batch, game.art.white, px0, py0, x, y, 1, tmp.set(0.86f, 0.72f, 0.5f, 0.075f));
                px0 = x;
                py0 = y;
            }
        }
    }

    /** The four element orbs slowly orbit the logo, each with a soft halo in its colour. */
    private void drawOrbitOrbs(float cx, float cy) {
        int n = Math.min(4, game.data.elements.size());
        float rx = Math.min(196f, viewWidth * 0.315f), ry = 34f;
        int frame = (int) (wallTime * 6f);
        float[] xs = new float[n], ys = new float[n];
        for (int i = 0; i < n; i++) {
            float a = wallTime * 0.22f + i * MathUtils.PI2 / n;
            xs[i] = cx + MathUtils.cos(a) * rx;
            ys[i] = cy + MathUtils.sin(a) * ry + MathUtils.sin(wallTime * 1.6f + i * 1.7f) * 3f;
        }
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < n; i++) {
                boolean lower = ys[i] <= cy;
                if ((pass == 0) == lower) continue;   // pass 0: behind the title (top half), pass 1: in front (bottom)
                ElementDef def = game.data.elements.get(i);
                Color ec = Colors.hex(def.color);
                batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
                batch.setColor(ec.r, ec.g, ec.b, 0.34f + 0.1f * MathUtils.sin(wallTime * 2.6f + i));
                batch.draw(game.art.glow, xs[i] - 19f, ys[i] - 19f, 38f, 38f);
                batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
                batch.setColor(Color.WHITE);
                batch.draw(game.art.orbRegion(def.id, frame), Math.round(xs[i] - 9f), Math.round(ys[i] - 9f), 18f, 18f);
            }
        }
    }

    private void drawLogo(float cx, float y) {
        String title = "LEARN MAGIC";
        BitmapFont f = game.fonts.huge;
        layout.setText(f, title);
        float tw = layout.width;
        if (tw > viewWidth - 24f) {
            f = game.fonts.big;
            layout.setText(f, title);
            tw = layout.width;
        }
        float x = Math.round(cx - tw * 0.5f);
        // pulsing warm halo behind the letters
        float pulse = 0.5f + 0.5f * MathUtils.sin(wallTime * 1.9f);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        batch.setColor(1f, 0.74f, 0.4f, 0.16f + 0.06f * pulse);
        batch.draw(game.art.glow, cx - 170f, y - 190f, 340f, 220f);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        batch.setColor(Color.WHITE);
        // dark outline (8-neighbour offsets), a bright top edge and the warm golden face.
        // NOTE: BitmapFont takes the colour from the font when the GlyphLayout is laid out, so
        // layout.setText(f, title) is called after every setColor to capture it into the glyph run.
        f.setColor(0.07f, 0.045f, 0.07f, 1f);
        layout.setText(f, title);
        for (int oy = -2; oy <= 2; oy += 1) {
            for (int ox = -2; ox <= 2; ox += 1) {
                if (ox == 0 && oy == 0) continue;
                if (Math.abs(ox) + Math.abs(oy) > 3) continue;
                f.draw(batch, layout, x + ox, y + oy);
            }
        }
        float g = 0.5f + 0.5f * MathUtils.sin(wallTime * 1.4f);
        f.setColor(1f, 0.95f, 0.76f, 0.85f + 0.15f * g);
        layout.setText(f, title);
        f.draw(batch, layout, x, y + 1f);
        f.setColor(Colors.hex("#ffc766"));
        layout.setText(f, title);
        f.draw(batch, layout, x, y);
        f.setColor(Color.WHITE);
        // tagline with little rules and diamonds on both sides (clear of the logo letters)
        String tag = game.loc.t("menu.tagline");
        float ty = y - 64f;
        layout.setText(game.fonts.small, tag);
        float tagW = layout.width;
        text(batch, game.fonts.small, tag, cx - tagW * 0.5f, ty, tmp.set(0.86f, 0.78f, 0.66f, 0.95f), true);
        float ly = ty - 6f;
        float gap = 12f, lineLen = 44f;
        for (int side = -1; side <= 1; side += 2) {
            float x0 = cx + side * (tagW * 0.5f + gap);
            float x1 = x0 + side * lineLen;
            Draw.rect(batch, game.art.white, Math.min(x0, x1), ly, lineLen, 1f, tmp.set(0.9f, 0.72f, 0.46f, 0.45f));
            float dx = cx + side * (tagW * 0.5f + gap + lineLen + 7f);
            Draw.rect(batch, game.art.white, dx - 1f, ly - 1f, 3f, 3f, tmp.set(1f, 0.84f, 0.5f, 0.8f));
        }
    }

    private void drawMenu(float cx) {
        String[] labels = {
                game.loc.t("menu.continue"), game.loc.t("menu.new"), game.loc.t("menu.settings"),
                game.loc.t("menu.updates"), game.loc.t("menu.quit")
        };
        for (int i = 0; i < E_COUNT; i++) {
            float[] r = entryRect(i);
            boolean enabled = entryEnabled(i);
            boolean sel = i == selected;
            drawButton(r[0], r[1], r[2], r[3], labels[i], sel, enabled, i == E_NEW || (i == E_CONTINUE && sel && enabled));
        }
        // caption under Continue: the element and last place of the save (or "no save yet")
        float[] cr = entryRect(E_CONTINUE);
        ctext(batch, game.fonts.tiny, saveCaption, cx, cr[1] - 4f,
                hasSave ? tmp.set(0.76f, 0.72f, 0.66f, 0.95f) : tmp.set(0.57f, 0.54f, 0.58f, 0.88f), true);
        // update badge next to "Updates"
        String badge = game.updates != null ? game.updates.availableBadge() : null;
        if (badge != null) {
            float[] ur = entryRect(E_UPDATES);
            String b = "v" + badge;
            layout.setText(game.fonts.tiny, b);
            float bw = layout.width + 12f;
            float bx = ur[0] + ur[2] + 8f, by = ur[1] + ur[3] * 0.5f - 9f;
            float pulse = 0.6f + 0.4f * MathUtils.sin(wallTime * 4f);
            Draw.rect(batch, game.art.white, bx, by, bw, 18f, tmp.set(0.09f, 0.07f, 0.1f, 0.95f));
            Draw.frame(batch, game.art.white, bx, by, bw, 18f, 1f, tmp.set(1f, 0.82f, 0.46f, 0.5f + 0.35f * pulse));
            ctext(batch, game.fonts.tiny, b, bx + bw * 0.5f, by + 13f, tmp.set(1f, 0.9f, 0.62f, 1f), false);
        }
    }

    private void drawFooter(float cx) {
        text(batch, game.fonts.tiny, "Learn Magic  v" + AppInfo.VERSION, 10f, 14f, tmp.set(0.56f, 0.53f, 0.58f, 0.9f), false);
        String repo = "github.com/DaHataaa/LearnMagic";
        layout.setText(game.fonts.tiny, repo);
        text(batch, game.fonts.tiny, repo, viewWidth - 10f - layout.width, 14f, tmp.set(0.56f, 0.53f, 0.58f, 0.9f), false);
        String hint = game.loc.t(mode == MODE_SETTINGS ? "menu.settingsHint" : (mode == MODE_CONFIRM ? "menu.confirmHint" : "menu.hint"));
        ctext(batch, game.fonts.tiny, hint, cx, 30f, tmp.set(0.62f, 0.58f, 0.62f, 0.9f), true);
    }

    private void drawSettings(float cx) {
        float px = settingsPanelX(), pw = settingsPanelW(), py = SET_PANEL_Y, ph = SET_PANEL_H;
        Draw.rect(batch, game.art.white, px, py, pw, ph, tmp.set(0.06f, 0.048f, 0.08f, 0.96f));
        Draw.frame(batch, game.art.white, px, py, pw, ph, 1f, tmp.set(0.9f, 0.72f, 0.46f, 0.55f));
        Draw.rect(batch, game.art.white, px + 1f, py + ph - 2f, pw - 2f, 1f, tmp.set(1f, 0.9f, 0.72f, 0.1f));
        ctext(batch, game.fonts.title, game.loc.t("settings.title"), cx, py + ph - 14f, tmp.set(1f, 0.86f, 0.56f, 1f), true);
        Draw.rect(batch, game.art.white, px + 16f, py + ph - 48f, pw - 32f, 1f, tmp.set(0.9f, 0.72f, 0.46f, 0.28f));

        Settings st = game.settings;
        String[] labelKeys = {"settings.lang", "settings.volume", "settings.shake", "settings.fullscreen"};
        String[] values = {
                game.loc.t("ru".equals(game.loc.lang()) ? "settings.lang.ru" : "settings.lang.en"),
                st == null ? "—" : (st.volume <= 0f ? game.loc.t("settings.off") : Math.round(st.volume * 100f) + "%"),
                game.loc.t(st != null && st.shake ? "settings.on" : "settings.off"),
                game.loc.t(st != null && st.fullscreen ? "settings.on" : "settings.off")
        };
        for (int i = 0; i < 4; i++) {
            float[] r = settingsRowRect(i);
            boolean sel = i == setSel;
            boolean hov = i == hoverRow;
            Draw.rect(batch, game.art.white, r[0], r[1], r[2], r[3], sel ? tmp.set(0.15f, 0.115f, 0.14f, 0.96f)
                    : tmp.set(0.08f, 0.065f, 0.095f, hov ? 0.94f : 0.85f));
            Draw.frame(batch, game.art.white, r[0], r[1], r[2], r[3], 1f, sel ? tmp.set(1f, 0.84f, 0.5f, 0.88f)
                    : (hov ? tmp.set(0.82f, 0.74f, 0.62f, 0.6f) : tmp.set(0.55f, 0.47f, 0.42f, 0.3f)));
            text(batch, game.fonts.body, game.loc.t(labelKeys[i]), r[0] + 12f, r[1] + r[3] - 7f,
                    sel ? tmp.set(1f, 0.94f, 0.8f, 1f) : tmp.set(0.9f, 0.86f, 0.8f, 0.95f), sel);
            layout.setText(game.fonts.body, values[i]);
            text(batch, game.fonts.body, values[i], r[0] + r[2] - 12f - layout.width, r[1] + r[3] - 7f,
                    sel ? tmp.set(1f, 0.87f, 0.56f, 1f) : tmp.set(0.8f, 0.74f, 0.64f, 0.95f), sel);
            if (sel) {
                // little arrows around the value hint that it can be changed
                float vx = r[0] + r[2] - 12f - layout.width;
                float ay = r[1] + r[3] * 0.5f - 4f;
                Color ac = tmp.set(1f, 0.82f, 0.5f, 0.8f);
                Draw.rect(batch, game.art.white, vx - 13f, ay, 5f, 1f, ac);
                Draw.rect(batch, game.art.white, vx - 10f, ay + 2f, 1f, 1f, ac);
                Draw.rect(batch, game.art.white, vx - 10f, ay - 2f, 1f, 1f, ac);
                Draw.rect(batch, game.art.white, vx + 8f, ay, 5f, 1f, ac);
                Draw.rect(batch, game.art.white, vx + 11f, ay + 2f, 1f, 1f, ac);
                Draw.rect(batch, game.art.white, vx + 11f, ay - 2f, 1f, 1f, ac);
            }
        }
        float[] br = settingsBackRect();
        drawButton(br[0], br[1], br[2], br[3], "< " + game.loc.t("forge.back"), setSel == S_BACK, true, false);
    }

    private void drawConfirm(float cx) {
        float px = Math.round(cx - CONFIRM_W * 0.5f), py = Math.round(VIEW_H * 0.5f - CONFIRM_H * 0.5f), pw = CONFIRM_W, ph = CONFIRM_H;
        Draw.rect(batch, game.art.white, px, py, pw, ph, tmp.set(0.06f, 0.048f, 0.08f, 0.97f));
        Draw.frame(batch, game.art.white, px, py, pw, ph, 1f, tmp.set(0.9f, 0.72f, 0.46f, 0.6f));
        Draw.rect(batch, game.art.white, px + 1f, py + ph - 2f, pw - 2f, 1f, tmp.set(1f, 0.9f, 0.72f, 0.1f));
        ctext(batch, game.fonts.title, game.loc.t("menu.new"), cx, py + ph - 12f, tmp.set(1f, 0.86f, 0.56f, 1f), true);
        wrapList(game.fonts.small, game.loc.t("menu.confirm.new"), pw - 40f);
        float ty = py + ph - 54f;
        for (int i = 0; i < Math.min(3, wrapTmp.size()); i++) {
            ctext(batch, game.fonts.small, wrapTmp.get(i), cx, ty, tmp.set(0.92f, 0.88f, 0.82f, 0.96f), false);
            ty -= 16f;
        }
        drawButton(confirmBtnRect(0)[0], confirmBtnRect(0)[1], confirmBtnRect(0)[2], confirmBtnRect(0)[3],
                game.loc.t("menu.cancel"), confirmSel == 0, true, false);
        drawButton(confirmBtnRect(1)[0], confirmBtnRect(1)[1], confirmBtnRect(1)[2], confirmBtnRect(1)[3],
                game.loc.t("menu.confirm.start"), confirmSel == 1, true, true);
    }

    /** Shared menu button: gold frame when selected + tiny sparkles on both sides. */
    private void drawButton(float x, float y, float w, float h, String label, boolean selected, boolean enabled, boolean primary) {
        Draw.rect(batch, game.art.white, x, y, w, h, tmp.set(0.075f, 0.06f, 0.09f, enabled ? (selected ? 0.97f : 0.84f) : 0.7f));
        Color border;
        if (!enabled) border = tmp.set(0.42f, 0.39f, 0.43f, 0.38f);
        else if (selected) border = tmp.set(1f, 0.84f, 0.5f, 0.95f);
        else border = primary ? tmp.set(0.86f, 0.72f, 0.5f, 0.55f) : tmp.set(0.66f, 0.56f, 0.46f, 0.4f);
        Draw.frame(batch, game.art.white, x, y, w, h, 1f, border);
        if (selected && enabled) {
            Draw.rect(batch, game.art.white, x + 4f, y + h - 4f, w - 8f, 1f, tmp.set(1f, 0.9f, 0.66f, 0.35f));
            // sparkles on both sides of the selected button
            float p = 0.7f + 0.3f * MathUtils.sin(wallTime * 5f);
            sparkle(x - 13f, y + h * 0.5f, p);
            sparkle(x + w + 13f, y + h * 0.5f, 0.7f + 0.3f * MathUtils.sin(wallTime * 5f + 1.7f));
        }
        Color tc = !enabled ? tmp.set(0.55f, 0.52f, 0.55f, 0.85f)
                : (selected ? tmp.set(1f, 0.95f, 0.8f, 1f) : tmp.set(0.9f, 0.85f, 0.78f, 0.95f));
        ctext(batch, game.fonts.body, label, x + w * 0.5f, y + h - 7f, tc, selected && enabled);
    }

    /** Tiny pixel sparkle (a plus with a bright centre and a dark underlay). */
    private void sparkle(float x, float y, float alpha) {
        int ix = Math.round(x), iy = Math.round(y);
        Color dark = tmp.set(0.05f, 0.035f, 0.06f, 0.8f * alpha);
        Draw.rect(batch, game.art.white, ix, iy - 3, 1f, 7f, dark);
        Draw.rect(batch, game.art.white, ix - 3, iy, 7f, 1f, dark);
        Color gold = tmp.set(1f, 0.84f, 0.5f, alpha);
        Draw.rect(batch, game.art.white, ix, iy - 2, 1f, 5f, gold);
        Draw.rect(batch, game.art.white, ix - 2, iy, 5f, 1f, gold);
        Draw.rect(batch, game.art.white, ix, iy, 1f, 1f, tmp.set(1f, 0.97f, 0.86f, alpha));
    }

    // ---- text helpers ------------------------------------------------------------------

    private void wrapList(BitmapFont font, String s, float maxW) {
        wrapTmp.clear();
        if (s == null || s.isEmpty()) return;
        String[] words = s.split(" ");
        StringBuilder cur = new StringBuilder();
        for (String w : words) {
            String cand = cur.length() == 0 ? w : cur + " " + w;
            layout.setText(font, cand);
            if (layout.width <= maxW || cur.length() == 0) {
                cur.setLength(0);
                cur.append(cand);
            } else {
                wrapTmp.add(cur.toString());
                cur.setLength(0);
                cur.append(w);
            }
        }
        if (cur.length() > 0) wrapTmp.add(cur.toString());
    }

    private void text(SpriteBatch batch, BitmapFont font, String s, float x, float y, Color color, boolean shadow) {
        if (s == null || s.isEmpty()) return;
        float rx = Math.round(x);
        float ry = Math.round(y);
        if (shadow) {
            font.setColor(0.04f, 0.03f, 0.06f, color.a * 0.9f);
            layout.setText(font, s);
            font.draw(batch, layout, rx + 1f, ry - 1f);
        }
        font.setColor(color);
        layout.setText(font, s);
        font.draw(batch, layout, rx, ry);
        font.setColor(Color.WHITE);
    }

    private void ctext(SpriteBatch batch, BitmapFont font, String s, float centerX, float y, Color color, boolean shadow) {
        if (s == null || s.isEmpty()) return;
        layout.setText(font, s);
        text(batch, font, s, centerX - layout.width * 0.5f, y, color, shadow);
    }

    // ---- custom pixel cursor (the same arrow as everywhere else) ----------------------

    private static final String[] CURSOR_ROWS = {
            "#...........", "##..........", "#w#.........", "#wo#........", "#woo#.......", "#wooo#......",
            "#woooo#.....", "#wooooo#....", "#woooooo#...", "#wooooooo#..", "#wooooo####.", "#woo#oo#....",
            "#wo#.#so#...", "#b#..#so#...", "##....#so#..", "#......#s#..", ".......##..."
    };
    private static final Color CUR_OUTLINE = Colors.hex("#181320");
    private static final Color CUR_HI = Colors.hex("#fff8e8");
    private static final Color CUR_FILL = Colors.hex("#f1e1c0");
    private static final Color CUR_SHADE = Colors.hex("#c4aa7c");
    private static final Color CUR_GEM = Colors.hex("#e3a04c");
    private static final Color CUR_HI_ACTIVE = Colors.hex("#fff7dc");
    private static final Color CUR_FILL_ACTIVE = Colors.hex("#ffd584");
    private static final Color CUR_SHADE_ACTIVE = Colors.hex("#d5974c");
    private static final Color CUR_GEM_ACTIVE = Colors.hex("#fff0b8");

    private boolean cursorOnSomething() {
        if (cursorHidden) return false;
        if (mode == MODE_MENU) return hoverEntry >= 0 && entryEnabled(hoverEntry);
        if (mode == MODE_SETTINGS) return hoverRow >= 0;
        return hoverConfirm >= 0;
    }

    private void drawCursor() {
        int tx = Math.round(mouseX);
        int ty = Math.round(mouseY);
        boolean active = cursorOnSomething();
        Color hi = active ? CUR_HI_ACTIVE : CUR_HI;
        Color fill = active ? CUR_FILL_ACTIVE : CUR_FILL;
        Color shade = active ? CUR_SHADE_ACTIVE : CUR_SHADE;
        Color gem = active ? CUR_GEM_ACTIVE : CUR_GEM;
        for (int row = 0; row < CURSOR_ROWS.length; row++) {
            String line = CURSOR_ROWS[row];
            for (int col = 0; col < line.length(); col++) {
                char ch = line.charAt(col);
                Color c;
                switch (ch) {
                    case '#': c = CUR_OUTLINE; break;
                    case 'w': c = hi; break;
                    case 'o': c = fill; break;
                    case 's': c = shade; break;
                    case 'b': c = gem; break;
                    default: continue;
                }
                Draw.rect(batch, game.art.white, tx + col, ty - row, 1f, 1f, c);
            }
        }
        Draw.rect(batch, game.art.white, tx + 2, ty - 3, 1f, 1f, hi);
        if (active) {
            int sx = tx + 14, sy = ty - 1;
            Color dark = tmp.set(0.05f, 0.035f, 0.06f, 0.85f);
            Draw.rect(batch, game.art.white, sx, sy + 2, 1f, 1f, dark);
            Draw.rect(batch, game.art.white, sx - 1, sy + 1, 3f, 1f, dark);
            Draw.rect(batch, game.art.white, sx - 2, sy, 5f, 1f, dark);
            Draw.rect(batch, game.art.white, sx - 1, sy - 1, 3f, 1f, dark);
            Draw.rect(batch, game.art.white, sx, sy - 2, 1f, 1f, dark);
            Color gold = tmp.set(1f, 0.82f, 0.46f, 1f);
            Draw.rect(batch, game.art.white, sx, sy + 1, 1f, 1f, gold);
            Draw.rect(batch, game.art.white, sx - 1, sy, 3f, 1f, gold);
            Draw.rect(batch, game.art.white, sx, sy - 1, 1f, 1f, gold);
            Draw.rect(batch, game.art.white, sx, sy, 1f, 1f, tmp.set(1f, 0.97f, 0.84f, 1f));
        }
        batch.setColor(Color.WHITE);
    }

    // ---- window / cursor / screenshot helpers ----------------------------------------

    private void toggleFullscreen() {
        try {
            Graphics g = Gdx.graphics;
            boolean on = !g.isFullscreen();
            if (on) {
                windowedWidth = g.getWidth() > 0 ? g.getWidth() : windowedWidth;
                windowedHeight = g.getHeight() > 0 ? g.getHeight() : windowedHeight;
                g.setFullscreenMode(g.getDisplayMode());
            } else {
                g.setWindowedMode(windowedWidth, windowedHeight);
            }
            if (game.settings != null) {
                game.settings.fullscreen = g.isFullscreen();
                game.settings.save();
            }
        } catch (Exception ignored) {
        }
    }

    private void hideSystemCursor() {
        try {
            Gdx.graphics.setSystemCursor(Cursor.SystemCursor.None);
            cursorHidden = true;
        } catch (Exception e) {
            cursorHidden = false;
        }
    }

    private void restoreCursor() {
        if (!cursorHidden) return;
        try {
            Gdx.graphics.setSystemCursor(Cursor.SystemCursor.Arrow);
        } catch (Exception ignored) {
        }
        cursorHidden = false;
    }

    private void handleScreenshot() {
        if (options.screenshot == null || shotTaken || wallTime < options.screenshotAfter) return;
        shotTaken = true;
        try {
            int w = Gdx.graphics.getBackBufferWidth();
            int h = Gdx.graphics.getBackBufferHeight();
            byte[] pixels = ScreenUtils.getFrameBufferPixels(0, 0, w, h, true);
            Pixmap pm = new Pixmap(w, h, Pixmap.Format.RGBA8888);
            BufferUtils.copy(pixels, 0, pm.getPixels(), pixels.length);
            PixmapIO.writePNG(Gdx.files.absolute(options.screenshot), pm);
            pm.dispose();
            Gdx.app.log("LearnMagic", "Screenshot saved: " + options.screenshot + " (" + w + "x" + h + ")");
        } catch (Exception e) {
            Gdx.app.error("LearnMagic", "Screenshot failed", e);
        }
        if (options.exitAfterShot) Gdx.app.exit();
    }

    @Override
    public void hide() {
        restoreCursor();
    }

    @Override
    public void dispose() {
        restoreCursor();
        batch.dispose();
    }
}
