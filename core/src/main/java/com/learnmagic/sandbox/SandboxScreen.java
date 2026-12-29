package com.learnmagic.sandbox;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Cursor;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.ScreenUtils;
import com.learnmagic.core.LaunchOptions;
import com.learnmagic.core.LearnMagicGame;
import com.learnmagic.data.ElementDef;
import com.learnmagic.data.SpellDef;
import com.learnmagic.engine.Light2D;
import com.learnmagic.engine.Lighting;
import com.learnmagic.engine.SceneRenderer;
import com.learnmagic.gfx.Colors;
import com.learnmagic.gfx.PixelViewport;
import com.learnmagic.town.TownScreen;
import com.learnmagic.tree.TreeScreen;

import java.util.Random;

/**
 * Combat sandbox screen: gathers input (or the demo autopilot), steps the
 * world, follows the hero with a pixel-aligned camera and renders world + HUD.
 */
public final class SandboxScreen extends ScreenAdapter {
    public static final int VIEW_W = 640;
    public static final int VIEW_H = 360;

    private final LearnMagicGame game;
    private final LaunchOptions options;
    private final Arena arena;
    private final SandboxWorld world;
    private final WorldRenderer worldRenderer;
    private final Hud hud;

    private final OrthographicCamera worldCam = new OrthographicCamera(VIEW_W, VIEW_H);
    private final OrthographicCamera hudCam = new OrthographicCamera(VIEW_W, VIEW_H);
    private final PixelViewport viewport;
    private final SpriteBatch batch;
    private final SceneRenderer sceneRenderer;
    private final Color clearColor = new Color(0.03f, 0.026f, 0.045f, 1f);

    private final InputState realInput = new InputState();
    private final Vector2 unproject = new Vector2();
    private final DemoDriver demo;
    private final Random rng = new Random(4242);

    private boolean prevLmb;
    private boolean prevRmb;
    private boolean prevSpace;
    private boolean cursorHidden;
    private boolean paused;
    private float camX = 448f;
    private float camY = 294f;
    private float viewWidth = VIEW_W;
    private float elapsed;
    private float wallTime;
    private float portalCooldown = 1.0f;
    private boolean shotTaken;
    private boolean killedForDebug;
    private boolean pauseTestDone;
    /** Set on the frame the HUD trees button was clicked (handled right after input gathering). */
    private boolean treeClickRequested;
    private float hudMouseX, hudMouseY;
    // dev harness: --clicks in the sandbox only presses HUD buttons (the trees button), never casts
    private float forcedMouseX = Float.NaN, forcedMouseY = Float.NaN;
    private int devClickIdx;
    private boolean scriptedHudClick;

    private boolean devClick(float time) {
        if (options.devClickTimes == null) return false;
        boolean fired = false;
        while (devClickIdx < options.devClickTimes.length && time >= options.devClickTimes[devClickIdx]) {
            forcedMouseX = options.devClickX[devClickIdx];
            forcedMouseY = options.devClickY[devClickIdx];
            devClickIdx++;
            fired = true;
        }
        return fired;
    }
    private int fsToggleIndex;
    private int windowedWidth = 1280;
    private int windowedHeight = 720;

    public SandboxScreen(LearnMagicGame game, LaunchOptions options) {
        this(game, options, false);
    }

    /**
     * @param forceDark true opens the clearing as the dark location (the dark mentor's path);
     *                  a save made in the dark lands ("clearing_dark") also reopens it dark.
     */
    public SandboxScreen(LearnMagicGame game, LaunchOptions options, boolean forceDark) {
        this.game = game;
        this.options = options;
        boolean dark = options.darkZone || forceDark || (!options.demo && "clearing_dark".equals(game.run.savedAt));
        this.arena = new Arena(dark);
        this.world = new SandboxWorld(game.data, game.fx, game.audio, game.loc, arena, game.run);
        this.worldRenderer = new WorldRenderer(game.art, game.fx);
        this.hud = new Hud(game.art, game.fonts, game.data);
        this.viewport = new PixelViewport(VIEW_H, worldCam);
        this.batch = new SpriteBatch();
        this.sceneRenderer = new SceneRenderer(game.art);
        this.demo = options.demo ? new DemoDriver(world) : null;
        if (options.openUpdates || options.openPaused) paused = true;

        hudCam.position.set(VIEW_W * 0.5f, VIEW_H * 0.5f, 0f);
        hudCam.update();
        camX = arena.startX;
        camY = arena.startY + 8f;
        if (options.spawn != null && demo == null) {
            String[] xy = options.spawn.split(",");
            if (xy.length == 2) {
                try {
                    world.player.pos.set(Float.parseFloat(xy[0].trim()), Float.parseFloat(xy[1].trim()));
                    camX = world.player.pos.x;
                    camY = world.player.pos.y + 8f;
                } catch (NumberFormatException ignored) {
                }
            }
        }
        windowedWidth = options.windowWidth;
        windowedHeight = options.windowHeight;
        ensureCleanWindowedSize();
    }

    @Override
    public void show() {
        hideSystemCursor();
        // a click that opened this screen may still be held: never read the same press as a new click
        prevLmb = Gdx.input.isButtonPressed(Input.Buttons.LEFT);
        viewWidth = viewport.updateToWindow(Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), false);
    }

    @Override
    public void resize(int width, int height) {
        if (width > 0 && height > 0) {
            viewWidth = viewport.updateToWindow(width, height, false);
        }
    }

    @Override
    public void render(float delta) {
        float dt = Math.min(delta, 0.05f);
        wallTime += dt;
        // adaptive canvas: always fills the window, extra width on ultrawide shows more world
        viewWidth = viewport.updateToWindow(Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), false);

        scriptedHudClick = devClick(wallTime);
        if (!Float.isNaN(forcedMouseX)) {
            hudMouseX = forcedMouseX;
            hudMouseY = forcedMouseY;
        } else {
            hudMouseX = Gdx.input.getX() * viewWidth / Math.max(1, Gdx.graphics.getWidth());
            hudMouseY = 360f * (1f - Gdx.input.getY() / (float) Math.max(1, Gdx.graphics.getHeight()));
        }
        // Esc toggles a minimal pause menu (resume / language / quit / updates); no in-game helper text.
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE) && !game.updateOverlay.isOpen()) {
            paused = !paused;
            game.audio.play("ui_switch", 0.5f, paused ? 0.7f : 1.1f);
        }

        if (!paused) {
            elapsed += dt;

            if (options.autoClose > 0f && wallTime >= options.autoClose) {
                Gdx.app.exit();
                return;
            }

            if (demo != null && options.testPauseAt > 0f && !pauseTestDone && elapsed >= options.testPauseAt) {
                pauseTestDone = true;
                paused = true;
            }

            if (demo == null && Gdx.input.isKeyJustPressed(Input.Keys.F)) {
                openTree();
                return;
            }
            InputState in = demo != null ? demo.update(dt, world) : gatherRealInput();
            if (treeClickRequested) {
                treeClickRequested = false;
                openTree();
                return;
            }
            if (demo != null && options.demoKillAt > 0f && !killedForDebug && elapsed >= options.demoKillAt) {
                killedForDebug = true;
                world.debugKillPlayer();
            }
            // the rune overlay clamps itself to the visible area of the previous camera frame
            world.viewWidth = viewWidth;
            world.viewCenterX = camX;
            world.viewCenterY = camY;
            world.update(dt, in);
            updateCamera(dt);

            // dev harness: scripted fullscreen toggles to verify scaling/restore
            if (demo != null && options.testToggleFullscreenAt != null) {
                while (fsToggleIndex < options.testToggleFullscreenAt.length
                        && elapsed >= options.testToggleFullscreenAt[fsToggleIndex]) {
                    fsToggleIndex++;
                    toggleFullscreen();
                }
            }

            // walking into the return portal takes the hero back to Hearthglen (disabled for the demo autopilot)
            portalCooldown = Math.max(0f, portalCooldown - dt);
            if (demo == null && portalCooldown <= 0f && !world.dead) {
                float dx = world.player.pos.x - arena.portalX;
                float dy = world.player.pos.y - (arena.portalY + 8f);
                if (dx * dx + dy * dy < 14f * 14f) {
                    game.run.savedAt = "town";
                    game.run.save();
                    game.audio.play("ui_switch", 0.8f, 1.25f);
                    game.switchScreen(new TownScreen(game, options));
                    return;
                }
            }
        } else {
            // pause menu is keyboard-only; the "Обновления" modal inside it is mouse-driven
            boolean lmb = Gdx.input.isButtonPressed(Input.Buttons.LEFT);
            boolean clicked = lmb && !prevLmb;
            prevLmb = lmb;
            prevRmb = Gdx.input.isButtonPressed(Input.Buttons.RIGHT);
            prevSpace = Gdx.input.isKeyPressed(Input.Keys.SPACE);
            boolean escOnly = Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE);
            boolean uKey = Gdx.input.isKeyJustPressed(Input.Keys.U);
            boolean escKey = escOnly || uKey;
            if (game.updateOverlay.isOpen()) {
                float mx = Gdx.input.getX() * viewWidth / Math.max(1, Gdx.graphics.getWidth());
                float my = 360f * (1f - Gdx.input.getY() / (float) Math.max(1, Gdx.graphics.getHeight()));
                game.updateOverlay.update(dt, mx, my, lmb, clicked, escKey,
                        Gdx.input.isKeyJustPressed(Input.Keys.ENTER) || Gdx.input.isKeyJustPressed(Input.Keys.SPACE),
                        Gdx.input.isKeyJustPressed(Input.Keys.R), viewWidth);
                if (Gdx.input.isKeyJustPressed(Input.Keys.F1)) game.toggleLanguage();
            } else {
                if (uKey) {
                    game.audio.play("ui_switch", 0.5f, 1.05f);
                    game.updateOverlay.open();
                }
                if (Gdx.input.isKeyJustPressed(Input.Keys.F) || Gdx.input.isKeyJustPressed(Input.Keys.T)) {
                    openTree();
                    return;
                }
                if (Gdx.input.isKeyJustPressed(Input.Keys.M)) {
                    // back to the main menu: remember whether the hero was in the dark lands (demo runs never save)
                    if (demo == null) {
                        game.run.savedAt = arena.darkZone ? "clearing_dark" : "clearing";
                        game.run.save();
                    }
                    game.audio.play("ui_switch", 0.5f, 1.0f);
                    game.switchScreen(new com.learnmagic.core.MainMenuScreen(game, options));
                    return;
                }
                if (Gdx.input.isKeyJustPressed(Input.Keys.F1)) {
                    game.toggleLanguage();
                }
                if (Gdx.input.isKeyJustPressed(Input.Keys.Q)) {
                    Gdx.app.exit();
                    return;
                }
                if (Gdx.input.isKeyJustPressed(Input.Keys.F11)
                        || (Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT) && Gdx.input.isKeyJustPressed(Input.Keys.ENTER))) {
                    toggleFullscreen();
                }
            }
        }

        // engine pipeline: lit world pass -> light map pass -> multiply composite
        ScreenUtils.clear(0.022f, 0.018f, 0.032f, 1f);
        sceneRenderer.beginWorld(clearColor);
        batch.setProjectionMatrix(worldCam.combined);
        batch.begin();
        worldRenderer.renderLit(batch, world, worldCam);
        batch.end();
        sceneRenderer.endWorld();

        buildDynamicLights();
        sceneRenderer.renderLighting(batch, arena.lighting, worldCam, world.realTime);
        sceneRenderer.composite();

        // unlit overlay: glows, spell effects, telegraphs, runes, numbers, reticle
        batch.setProjectionMatrix(worldCam.combined);
        batch.begin();
        worldRenderer.renderOverlay(batch, world, worldCam);
        batch.end();

        // HUD uses the same adaptive logical width so corner panels stay glued to the real edges
        hudCam.viewportWidth = viewWidth;
        hudCam.viewportHeight = VIEW_H;
        hudCam.position.set(viewWidth * 0.5f, VIEW_H * 0.5f, 0f);
        hudCam.update();
        batch.setProjectionMatrix(hudCam.combined);
        batch.begin();
        hud.draw(batch, world, game.fx.flashColor, viewWidth);
        if (!paused) {
            boolean hov = demo == null && !world.dead && hud.treeButtonHover(hudMouseX, hudMouseY, viewWidth, true);
            hud.drawTreeButton(batch, game.loc, game.run, viewWidth, true, hov, wallTime);
        }
        if (paused && !game.updateOverlay.isOpen()) {
            hud.drawPause(batch, game.loc, viewWidth, false, game.updates != null ? game.updates.availableBadge() : null);
        }
        if (game.updateOverlay.isOpen()) {
            game.updateOverlay.draw(batch, game.art.white, viewWidth);
            game.updateOverlay.drawCursor(batch, game.art.white);
        } else if (game.updateOverlay.bannerVisible()) {
            game.updateOverlay.drawBanner(batch, game.art.white, 10f, 271f);
        }
        batch.end();

        handleScreenshot();
    }

    // =========================================================================
    // Real input
    // =========================================================================

    private InputState gatherRealInput() {
        InputState in = realInput;
        in.clearEdges();

        boolean up = Gdx.input.isKeyPressed(Input.Keys.W) || Gdx.input.isKeyPressed(Input.Keys.UP);
        boolean down = Gdx.input.isKeyPressed(Input.Keys.S) || Gdx.input.isKeyPressed(Input.Keys.DOWN);
        boolean left = Gdx.input.isKeyPressed(Input.Keys.A) || Gdx.input.isKeyPressed(Input.Keys.LEFT);
        boolean right = Gdx.input.isKeyPressed(Input.Keys.D) || Gdx.input.isKeyPressed(Input.Keys.RIGHT);
        in.moveX = (right ? 1f : 0f) - (left ? 1f : 0f);
        in.moveY = (up ? 1f : 0f) - (down ? 1f : 0f);

        // mouse -> world (camera may be clamped near edges, so always unproject)
        viewport.unproject(unproject.set(Gdx.input.getX(), Gdx.input.getY()));
        in.aimWorldX = unproject.x;
        in.aimWorldY = unproject.y;

        boolean lmb = Gdx.input.isButtonPressed(Input.Buttons.LEFT);
        boolean onTreeBtn = hud.treeButtonHover(hudMouseX, hudMouseY, viewWidth, true);
        in.quickPressed = lmb && !prevLmb && !onTreeBtn;
        in.pointerHeld = lmb && !onTreeBtn;
        if (((lmb && !prevLmb) || scriptedHudClick) && onTreeBtn) treeClickRequested = true;
        scriptedHudClick = false;
        prevLmb = lmb;

        boolean rmb = Gdx.input.isButtonPressed(Input.Buttons.RIGHT);
        in.chargeHeld = rmb;
        in.chargePressed = rmb && !prevRmb;
        prevRmb = rmb;

        boolean space = Gdx.input.isKeyPressed(Input.Keys.SPACE);
        in.dashPressed = space && !prevSpace;
        prevSpace = space;

        if (Gdx.input.isKeyJustPressed(Input.Keys.NUM_1) || Gdx.input.isKeyJustPressed(Input.Keys.NUMPAD_1)) in.selectSpell = 0;
        if (Gdx.input.isKeyJustPressed(Input.Keys.NUM_2) || Gdx.input.isKeyJustPressed(Input.Keys.NUMPAD_2)) in.selectSpell = 1;

        boolean rune3 = Gdx.input.isKeyPressed(Input.Keys.NUM_3) || Gdx.input.isKeyPressed(Input.Keys.NUMPAD_3);
        boolean rune4 = Gdx.input.isKeyPressed(Input.Keys.NUM_4) || Gdx.input.isKeyPressed(Input.Keys.NUMPAD_4);
        in.runeHeld = rune3 ? 0 : (rune4 ? 1 : -1);

        if (Gdx.input.isKeyJustPressed(Input.Keys.F1)) {
            game.toggleLanguage();
            game.audio.play("ui_switch", 0.7f, 1.15f);
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.R)) {
            world.reset();
            camX = arena.startX;
            camY = arena.startY + 8f;
            game.audio.play("ui_switch", 0.7f, 0.85f);
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.F11)
                || (Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT) && Gdx.input.isKeyJustPressed(Input.Keys.ENTER))) {
            toggleFullscreen();
        }
        return in;
    }

    /** Opens the hero window (F / T / HUD button); Back returns to a fresh clearing with the same run. */
    private void openTree() {
        game.run.save();
        game.audio.play("ui_switch", 0.6f, 1.1f);
        game.switchScreen(new TreeScreen(game, options, "sandbox", world.player.pos.x, world.player.pos.y,
                TreeScreen.TAB_SUMMARY, TreeScreen.DESK_NONE));
    }

    private void toggleFullscreen() {
        Graphics g = Gdx.graphics;
        if (g.isFullscreen()) {
            g.setWindowedMode(windowedWidth, windowedHeight);
        } else {
            Graphics.DisplayMode mode = g.getDisplayMode();
            // Leaving fullscreen should give a clean windowed picture without huge letterbox bars:
            // pick the largest 640x360 multiple (up to x4) that fits the monitor with room for
            // window borders / title bar / taskbar. 1920x1080 -> 1280x720 (x2), 2560x1440 -> 1920x1080 (x3).
            int[] size = bestCleanWindowedSize(mode);
            windowedWidth = size[0];
            windowedHeight = size[1];
            g.setFullscreenMode(mode);
        }
        // the chosen mode is remembered for the next launch (settings.json), like in the main menu
        game.rememberFullscreen(g.isFullscreen());
    }

    /** Clean 16:9 windowed size for the current monitor, used when leaving fullscreen. */
    private void ensureCleanWindowedSize() {
        // explicit dev --window WxH is honoured as-is (used to verify non-16:9 adaptive canvases)
        if (options.windowWidth != 1280 || options.windowHeight != 720) return;
        Graphics.DisplayMode mode = Gdx.graphics.getDisplayMode();
        int k = windowedWidth / VIEW_W;
        boolean clean = k >= 1 && windowedWidth == VIEW_W * k && windowedHeight == VIEW_H * k
                && windowedWidth <= mode.width - 28 && windowedHeight <= mode.height - 80;
        if (clean) {
            return; // already a clean multiple that fits the monitor (e.g. 1280x720 on 1920x1080)
        }
        int[] size = bestCleanWindowedSize(mode);
        windowedWidth = size[0];
        windowedHeight = size[1];
    }

    private int[] bestCleanWindowedSize(Graphics.DisplayMode mode) {
        for (int k = 4; k >= 1; k--) {
            int w = VIEW_W * k;
            int h = VIEW_H * k;
            if (w <= mode.width - 28 && h <= mode.height - 80) {
                return new int[]{w, h};
            }
        }
        return new int[]{VIEW_W, VIEW_H};
    }

    // =========================================================================
    // Camera
    // =========================================================================

    private void updateCamera(float dt) {
        Player p = world.player;
        // gentle look-ahead toward the aim point; horizontal view follows the real window aspect
        float halfW = viewWidth * 0.5f;
        float halfH = VIEW_H * 0.5f;
        float tx = p.pos.x + (world.aimX - p.pos.x) * 0.08f;
        float ty = p.pos.y + 8f + (world.aimY - (p.pos.y + 8f)) * 0.06f;
        float minX = halfW;
        float maxX = Arena.WIDTH - halfW;
        if (minX > maxX) {
            // very wide screens see the whole arena width; keep it centered
            tx = Arena.WIDTH * 0.5f;
            camX = tx;
        } else {
            tx = MathUtils.clamp(tx, minX, maxX);
        }
        ty = MathUtils.clamp(ty, halfH, Arena.HEIGHT - halfH);
        float k = 1f - (float) Math.exp(-6.5f * dt);
        camX += (tx - camX) * k;
        camY += (ty - camY) * k;
        camX = minX > maxX ? Arena.WIDTH * 0.5f : MathUtils.clamp(camX, minX, maxX);
        camY = MathUtils.clamp(camY, halfH, Arena.HEIGHT - halfH);

        float trauma = game.fx.trauma;
        float sh = trauma * trauma * 7.5f;
        float ox = (rng.nextFloat() * 2f - 1f) * sh;
        float oy = (rng.nextFloat() * 2f - 1f) * sh * 0.7f;
        // full-precision (sub-logical-pixel) camera + shake: smooth motion instead of 1-pixel stepping
        worldCam.position.set(camX + ox, camY + oy, 0f);
        worldCam.update();
    }

    /**
     * Per-frame emissive lights for the engine light map: orbs glow in their
     * element colour and literally light the grass around them, the hero's hand
     * carries a small light (bigger while charging), projectiles, the rune circle
     * and enemy telegraphs / burning enemies add their own pools.
     */
    private void buildDynamicLights() {
        Lighting L = arena.lighting;
        L.beginFrame();
        float pp = 0.5f + 0.5f * MathUtils.sin(world.realTime * 2.4f);
        Light2D portalPulse = L.addDynamic(arena.portalX, arena.portalY + 27f, 96f, 0.62f, 0.48f, 1f, 0.22f + 0.24f * pp);
        portalPulse.castShadows = false;

        // orbs are real shadow-casting lights in their element colour
        for (Orb o : world.orbs) {
            boolean power = "power".equals(o.kind);
            boolean dark = "dark".equals(o.kind);
            float cr, cg, cb;
            if (power) {
                // the orb of power is LIGHT: a warm white-gold glow
                cr = 1f; cg = 0.9f; cb = 0.66f;
            } else if (dark) {
                // the dark orb is CORRUPTED: a sickly violet-magenta gloom
                cr = 0.64f; cg = 0.25f; cb = 0.82f;
            } else {
                int idx = world.elementIndex(o.kind);
                Color ec = Colors.hex(world.data.elements.get(Math.max(0, idx)).color);
                cr = ec.r; cg = ec.g; cb = ec.b;
            }
            Light2D ol = L.addDynamic(o.x, o.y, power ? 84f : (dark ? 72f : 62f), cr, cg, cb,
                    power ? 0.95f : (dark ? 0.86f : 0.82f));
            ol.core = 0.5f;
        }

        // hero's hand light: a soft personal aura, not blocked by the hero himself
        if (!world.dead) {
            Player p = world.player;
            SpellDef sp = world.activeSpellDef();
            ElementDef el = sp.element == null ? null : world.data.element(sp.element);
            Color col = el == null ? Colors.ORANGE : Colors.hex(el.color);
            float hx = p.pos.x + MathUtils.cos(p.facing) * 8f;
            float hy = p.pos.y + 8f + MathUtils.sin(p.facing) * 8f;
            float rad = 48f;
            float inten = 0.45f;
            if (p.charging) {
                float full = Math.max(0.05f, p.chargeFull);
                float pr = Math.min(1f, p.chargeElapsed / full);
                rad = 52f + 66f * pr;
                inten = 0.5f + 0.5f * pr;
            }
            Light2D hand = L.addDynamic(hx, hy, rad, col.r, col.g, col.b, inten);
            hand.castShadows = false;
            // the hero blocks brazier / lantern / orb light and casts a short soft shadow away from it
            // (hero sprite 16x20 drawn at (x-8, y-2): torso centre (x, y+8), half-width ~4.6)
            L.addDynamicCircle(p.pos.x, p.pos.y + 8f, 4.6f);
        }

        // projectiles light and are blocked like any other light
        for (Projectile pr : world.projectiles) {
            Light2D pl = L.addDynamic(pr.x, pr.y, 46f + pr.radius * 2.2f, pr.fr, pr.fg, pr.fb, 0.9f);
            pl.core = 0.5f;
        }
        // the rune spotlight is an overlay-like magical glow: no occlusion
        if (world.runeDrawing != null) {
            RuneDrawing rd = world.runeDrawing;
            Light2D rl = L.addDynamic(rd.originX, rd.originY, rd.size * 1.8f, 1f, 0.78f, 0.46f, 0.85f);
            rl.castShadows = false;
        }
        // enemies: telegraph / burning glows + their bodies as dynamic occluders
        for (Enemy e : world.enemies) {
            if (!e.alive) continue;
            // enemy sprites are 16x16 centred on (e.x, e.y + drawOffsetY)
            float ey = e.y + e.def.drawOffsetY;
            L.addDynamicCircle(e.x, ey, 4.6f);
            if (e.state == Enemy.WINDUP) {
                float pr = 1f - Math.max(0f, Math.min(1f, e.stateTimer / Math.max(0.01f, e.windupTotal)));
                Light2D wl = L.addDynamic(e.x, e.y, 40f + 20f * pr, 1f, 0.55f, 0.25f, 0.55f + 0.3f * pr);
                wl.castShadows = false;
            } else if (e.statuses.has("burn")) {
                Light2D bl = L.addDynamic(e.x, e.y, 38f, 1f, 0.5f, 0.2f, 0.55f);
                bl.castShadows = false;
            }
        }
    }

    // =========================================================================
    // Dev helpers: screenshot / cursor
    // =========================================================================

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
        if (options.exitAfterShot) {
            Gdx.app.exit();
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

    private void restoreSystemCursor() {
        if (!cursorHidden) return;
        try {
            Gdx.graphics.setSystemCursor(Cursor.SystemCursor.Arrow);
        } catch (Exception ignored) {
        }
        cursorHidden = false;
    }

    @Override
    public void hide() {
        restoreSystemCursor();
    }

    @Override
    public void dispose() {
        restoreSystemCursor();
        sceneRenderer.dispose();
        batch.dispose();
    }
}
