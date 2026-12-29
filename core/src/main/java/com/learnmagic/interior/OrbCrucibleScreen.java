package com.learnmagic.interior;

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
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.ScreenUtils;
import com.learnmagic.core.LaunchOptions;
import com.learnmagic.core.LearnMagicGame;
import com.learnmagic.core.RunState;
import com.learnmagic.gameplay.OrbCrafting;
import com.learnmagic.gfx.Colors;
import com.learnmagic.gfx.Draw;
import com.learnmagic.gfx.Fx;
import com.learnmagic.gfx.PixelViewport;

import java.util.ArrayList;

/**
 * Orb Crucible ("Плавильня орбов") — the smelting pot standing in Bran's forge. This is the
 * ONLY place where orbs are turned into other orbs (never "on the hands"):
 *
 *  - orb of power (LIGHT, pale-gold pearl): 1 fire + 1 water + 1 earth + 1 air -> 1 orb of power;
 *  - dark orb (CORRUPTED, violet-magenta crack): 10 orbs of power -> 1 dark orb.
 *
 * Two recipe rows show the ingredients, the arrow and the result orb (additive glow: warm gold
 * for the light orb, sickly violet for the corrupted one), how many batches are possible right
 * now and a "craft one" / "craft all" button pair. Opened from the crucible prop in the forge;
 * Back / Esc returns to the forge at the hero's spot.
 */
public final class OrbCrucibleScreen extends ScreenAdapter {
    private static final int VIEW_W = 640;
    private static final int VIEW_H = 360;

    private static final float BACK_X = 12f, BACK_Y = 326f, BACK_W = 100f, BACK_H = 24f;
    private static final float ROW_H = 114f;
    private static final float ROW0_TOP = 288f, ROW1_TOP = 166f;
    private static final float BTN_W = 104f, BTN_H = 28f, ALL_H = 24f;

    private static final Color LIGHT = Colors.hex(OrbCrafting.POWER_HEX);
    private static final Color DARK = Colors.hex(OrbCrafting.DARK_HEX);
    private static final Color DARK_CORE = Colors.hex(OrbCrafting.DARK_CORE_HEX);

    private final LearnMagicGame game;
    private final LaunchOptions options;
    private final float returnX, returnY;
    private final OrthographicCamera cam = new OrthographicCamera(VIEW_W, VIEW_H);
    private final PixelViewport viewport;
    private final SpriteBatch batch;
    private final Fx fx;
    private final GlyphLayout layout = new GlyphLayout();
    private final Color tmp = new Color();
    private final Color tmp2 = new Color();
    private final Color tmp3 = new Color();
    private final ArrayList<String> wrapTmp = new ArrayList<>();
    private final java.util.Random rng = new java.util.Random(0xC0FFEE);

    private float viewWidth = VIEW_W;
    private float wallTime;
    private float mouseX, mouseY;
    private float forcedMouseX = Float.NaN, forcedMouseY = Float.NaN;
    private boolean prevLmb;
    private boolean hoverBack;
    private int hoverRow = -1;
    /** 0 = none, 1 = main craft button, 2 = craft-all button. */
    private int hoverButton;
    private String statusText;
    private float statusTimer;
    private boolean statusGood;
    private float emberTimer = 0.2f;
    private int devClickIdx;
    private boolean shotTaken;
    private boolean cursorHidden;
    private int windowedWidth = 1280, windowedHeight = 720;

    public OrbCrucibleScreen(LearnMagicGame game, LaunchOptions options, float returnX, float returnY) {
        this.game = game;
        this.options = options;
        this.returnX = returnX;
        this.returnY = returnY;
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
        ensureCleanWindowedSize();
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

    // =========================================================================
    // Layout helpers
    // =========================================================================

    private float cx() {
        return viewWidth * 0.5f;
    }

    private float contentW() {
        return Math.min(580f, viewWidth - 36f);
    }

    private float contentX() {
        return Math.round(cx() - contentW() * 0.5f);
    }

    private float rowTop(int row) {
        return row == 0 ? ROW0_TOP : ROW1_TOP;
    }

    /** Rect of the whole recipe row: {x, y, w, h}. */
    private float[] rowRect(int row) {
        return new float[]{contentX(), rowTop(row) - ROW_H, contentW(), ROW_H};
    }

    private float btnX() {
        return contentX() + contentW() - 14f - BTN_W;
    }

    /** Main "craft one" button rect {x, y, w, h}. */
    private float[] mainBtnRect(int row) {
        return new float[]{btnX(), rowTop(row) - 92f, BTN_W, BTN_H};
    }

    /** Secondary "craft all xN" button rect {x, y, w, h}. */
    private float[] allBtnRect(int row) {
        return new float[]{btnX(), rowTop(row) - 58f, BTN_W, ALL_H};
    }

    /** Ingredient/result visual box rect {x, y, w, h}; also the origin of the result orb glow. */
    private float[] visualRect(int row) {
        return new float[]{contentX() + 10f, rowTop(row) - 104f, 150f, 92f};
    }

    /** Where the result orb sits (centre) for the particle burst. */
    private float[] resultCenter(int row) {
        float[] v = visualRect(row);
        return new float[]{v[0] + 122f, v[1] + 46f};
    }

    private static boolean inRect(float mx, float my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private int maxCrafts(int row) {
        return row == 0 ? OrbCrafting.maxPowerCrafts(game.run) : OrbCrafting.maxDarkCrafts(game.run);
    }

    private boolean rowInteractive(int row) {
        return maxCrafts(row) >= 1;
    }

    // =========================================================================
    // Input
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

    /** Dev harness: fires the scripted clicks (--clicks) that are due, moving the forced cursor there. */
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

    private void updateHover() {
        hoverBack = inRect(mouseX, mouseY, BACK_X, BACK_Y, BACK_W, BACK_H);
        hoverRow = -1;
        hoverButton = 0;
        if (hoverBack) return;
        for (int row = 0; row < 2; row++) {
            float[] r = rowRect(row);
            if (!inRect(mouseX, mouseY, r[0], r[1], r[2], r[3])) continue;
            hoverRow = row;
            float[] m = mainBtnRect(row);
            float[] a = allBtnRect(row);
            if (inRect(mouseX, mouseY, m[0], m[1], m[2], m[3])) hoverButton = 1;
            else if (inRect(mouseX, mouseY, a[0], a[1], a[2], a[3])) hoverButton = 2;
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
        updateHover();

        if (Gdx.input.isKeyJustPressed(Input.Keys.F1)) {
            game.toggleLanguage();
            game.audio.play("ui_switch", 0.6f, 1.15f);
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.F11)
                || (Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT) && Gdx.input.isKeyJustPressed(Input.Keys.ENTER))) {
            toggleFullscreen();
        }
        if (options.autoClose > 0f && wallTime >= options.autoClose) {
            Gdx.app.exit();
            return;
        }
        boolean lmb = Gdx.input.isButtonPressed(Input.Buttons.LEFT);
        boolean clicked = (lmb && !prevLmb) || scripted;
        prevLmb = lmb && !scripted;
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            leave();
            return;
        }
        if (clicked) {
            if (hoverBack) {
                game.audio.play("ui_switch", 0.5f, 0.95f);
                leave();
                return;
            }
            if (hoverRow >= 0 && hoverButton != 0) craft(hoverRow, hoverButton == 2);
        }
        if (options.autoBackAt > 0f && wallTime >= options.autoBackAt) {
            leave();
            return;
        }
        if (statusTimer > 0f) statusTimer -= dt;

        // ambient sparks: warm gold embers over the light side, violet motes over the dark side
        emberTimer -= dt;
        while (emberTimer <= 0f) {
            emberTimer += 0.16f + rng.nextFloat() * 0.16f;
            boolean darkSide = rng.nextFloat() < 0.45f;
            float x = darkSide ? rand(cx() + 20f, viewWidth - 20f) : rand(20f, cx() - 20f);
            if (darkSide) {
                fx.ambient(x, rand(20f, 120f), rand(-4f, 4f), rand(10f, 26f), rand(1.4f, 2.4f),
                        0.72f, rand(0.35f, 0.55f), rand(0.75f, 0.95f), 0.4f, 0.55f, true);
            } else {
                fx.ambient(x, rand(20f, 120f), rand(-5f, 5f), rand(12f, 28f), rand(1.2f, 2.2f),
                        1f, rand(0.72f, 0.9f), rand(0.42f, 0.62f), 0.3f, 0.6f, true);
            }
        }
        fx.update(dt);

        renderFrame();
        handleScreenshot();
    }

    private void craft(int row, boolean all) {
        RunState run = game.run;
        int batches = 0, got = 0;
        if (row == 0) {
            if (all) {
                batches = OrbCrafting.craftAllPower(run);
                got = batches * OrbCrafting.POWER_OUT;
            } else if (OrbCrafting.craftPower(run) == OrbCrafting.RESULT_OK) {
                batches = 1;
                got = OrbCrafting.POWER_OUT;
            }
        } else {
            if (all) {
                batches = OrbCrafting.craftAllDark(run);
                got = batches * OrbCrafting.DARK_OUT;
            } else if (OrbCrafting.craftDark(run) == OrbCrafting.RESULT_OK) {
                batches = 1;
                got = OrbCrafting.DARK_OUT;
            }
        }
        if (batches <= 0) {
            game.audio.play("ui_switch", 0.35f, 0.55f);
            setStatus(game.loc.t("crucible.noOrbs"), false);
            return;
        }
        game.run.save();
        float[] rc = resultCenter(row);
        if (row == 0) {
            game.audio.play("orb_power", 0.65f, batches > 1 ? 1.1f : 1.0f);
            setStatus(game.loc.f("crucible.power.done", got), true);
            burst(rc[0], rc[1], 1f, 0.9f, 0.62f, 18);
        } else {
            game.audio.play("orb_power", 0.72f, 0.64f);
            setStatus(game.loc.f("crucible.dark.done", got), true);
            burst(rc[0], rc[1], 0.72f, 0.3f, 0.92f, 22);
            burst(rc[0], rc[1], 1f, 0.36f, 0.55f, 8);
        }
        updateHover();
    }

    private void burst(float x, float y, float r, float g, float b, int count) {
        for (int i = 0; i < count; i++) {
            float a = rand(0f, MathUtils.PI2);
            float sp = rand(18f, 62f);
            fx.ambient(x, y, MathUtils.cos(a) * sp, MathUtils.sin(a) * sp + 14f, rand(0.45f, 0.9f),
                    r, g, b, 0.9f, 0.3f, true);
        }
    }

    private void setStatus(String text, boolean good) {
        statusText = text;
        statusGood = good;
        statusTimer = 3.4f;
    }

    private void leave() {
        game.run.save();
        game.switchScreen(new InteriorScreen(game, options, "forge", returnX, returnY));
    }

    private float rand(float min, float max) {
        return min + rng.nextFloat() * (max - min);
    }

    // =========================================================================
    // Rendering
    // =========================================================================

    private void renderFrame() {
        float cx = cx();
        float x0 = contentX();
        float cw = contentW();
        ScreenUtils.clear(0.032f, 0.026f, 0.044f, 1f);
        cam.position.set(viewWidth * 0.5f, VIEW_H * 0.5f, 0f);
        cam.update();
        batch.setProjectionMatrix(cam.combined);
        batch.begin();

        // backdrop: warm gold glow on the left (light), corrupted violet glow on the right (dark)
        float pulse = 0.5f + 0.5f * MathUtils.sin(wallTime * 2.0f);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        batch.setColor(1f, 0.78f, 0.42f, 0.11f + 0.03f * pulse);
        batch.draw(game.art.glow, x0 + 60f - 220f, 190f - 220f, 440f, 440f);
        batch.setColor(0.62f, 0.26f, 0.8f, 0.1f + 0.03f * (1f - pulse));
        batch.draw(game.art.glow, x0 + cw - 60f - 220f, 190f - 220f, 440f, 440f);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        batch.setColor(1f, 1f, 1f, 0.6f);
        batch.draw(game.art.vignette, cx - viewWidth * 0.5f, 0f, viewWidth, VIEW_H);
        batch.setColor(Color.WHITE);

        ctext(batch, game.fonts.title, game.loc.t("crucible.title"), cx, 336f, tmp.set(1f, 0.86f, 0.56f, 1f), true);
        drawOrbSummary(batch, cx, 310f);

        // rows panel
        float panelTop = ROW0_TOP + 4f, panelBottom = ROW1_TOP - ROW_H - 4f;
        Draw.rect(batch, game.art.white, x0 - 8f, panelBottom, cw + 16f, panelTop - panelBottom,
                tmp.set(0.055f, 0.046f, 0.072f, 0.82f));
        Draw.frame(batch, game.art.white, x0 - 8f, panelBottom, cw + 16f, panelTop - panelBottom, 1f,
                tmp.set(0.62f, 0.52f, 0.42f, 0.35f));

        drawRecipeRow(batch, 0);
        drawRecipeRow(batch, 1);

        drawButton(batch, BACK_X, BACK_Y, BACK_W, BACK_H, "< " + game.loc.t("forge.back"), hoverBack, 0, true, false);

        // status / hint line under the rows
        if (statusTimer > 0f && statusText != null) {
            float a = Math.min(1f, statusTimer / 0.4f);
            ctext(batch, game.fonts.small, statusText, cx, 30f,
                    statusGood ? tmp.set(0.84f, 0.95f, 0.64f, a) : tmp.set(0.96f, 0.58f, 0.48f, a), true);
        } else {
            ctext(batch, game.fonts.small, game.loc.t("crucible.hint"), cx, 30f, tmp.set(0.74f, 0.7f, 0.74f, 0.88f), true);
        }

        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        fx.drawAdditive(batch);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);

        drawCursor(batch);
        batch.end();
    }

    /** Wallet row under the title: 4 elements | orb of power (light) | dark orb (corrupted). */
    private void drawOrbSummary(SpriteBatch batch, float cx, float y) {
        RunState run = game.run;
        String[] parts = new String[6];
        Color[] cols = new Color[6];
        for (int i = 0; i < 4; i++) {
            String id = game.data.elements.get(i).id;
            parts[i] = game.loc.t("element." + id) + " ×" + run.elementOrbs[i];
            cols[i] = Colors.hex(game.data.elements.get(i).color);
        }
        parts[4] = game.loc.t("orb.power") + " ×" + run.powerOrbs;
        cols[4] = LIGHT;
        parts[5] = game.loc.t("orb.dark") + " ×" + run.darkOrbs;
        cols[5] = DARK;
        BitmapFont font = game.fonts.small;
        float gap = 14f, dot = 8f, inner = 5f, group = 9f;
        float total = measureSummary(font, parts, gap, dot, inner, group);
        if (total > viewWidth - 16f) {
            font = game.fonts.tiny;
            gap = 10f;
            dot = 7f;
            inner = 4f;
            group = 7f;
            total = measureSummary(font, parts, gap, dot, inner, group);
        }
        float x = cx - total * 0.5f;
        for (int i = 0; i < 6; i++) {
            Draw.filledCircle(batch, game.art.white, x + dot * 0.5f, y - 6f, dot * 0.5f + 0.6f, tmp.set(0.05f, 0.04f, 0.06f, 0.95f));
            Draw.filledCircle(batch, game.art.white, x + dot * 0.5f, y - 6f, dot * 0.5f - 0.8f,
                    tmp.set(cols[i].r, cols[i].g, cols[i].b, 1f));
            Draw.rect(batch, game.art.white, x + dot * 0.5f - 1.6f, y - 6f + 0.8f, 1.5f, 1.5f, tmp.set(1f, 0.97f, 0.88f, 0.85f));
            if (i == 4) {
                // divider between the elemental orbs and the two special ones
                Draw.rect(batch, game.art.white, x - group - 1f, y - 13f, 1f, 14f, tmp.set(1f, 0.9f, 0.72f, 0.28f));
            }
            text(batch, font, parts[i], x + dot + inner, y,
                    i == 5 ? tmp.set(0.9f, 0.78f, 0.98f, 0.96f) : (i == 4 ? tmp.set(1f, 0.95f, 0.82f, 0.96f) : tmp.set(0.92f, 0.88f, 0.82f, 0.95f)), true);
            layout.setText(font, parts[i]);
            x += dot + inner + layout.width + (i == 3 ? group + gap : gap);
        }
    }

    private float measureSummary(BitmapFont font, String[] parts, float gap, float dot, float inner, float group) {
        float total = 0f;
        for (int i = 0; i < parts.length; i++) {
            layout.setText(font, parts[i]);
            total += dot + inner + layout.width;
            if (i < parts.length - 1) total += gap + (i == 3 ? group : 0f);
        }
        return total;
    }

    private void drawRecipeRow(SpriteBatch batch, int row) {
        float[] r = rowRect(row);
        float x = r[0], y = r[1], w = r[2], h = r[3], top = y + h;
        boolean hov = hoverRow == row;
        boolean light = row == 0;
        Draw.rect(batch, game.art.white, x, y, w, h, hov ? tmp.set(0.10f, 0.083f, 0.118f, 0.94f) : tmp.set(0.075f, 0.062f, 0.095f, 0.86f));
        Draw.frame(batch, game.art.white, x, y, w, h, 1f,
                hov ? tmp.set(0.95f, 0.78f, 0.5f, 0.55f) : tmp.set(0.55f, 0.47f, 0.42f, 0.26f));

        drawRecipeVisual(batch, row);

        // texts
        float tx = x + 172f;
        float textW = btnX() - 12f - tx;
        text(batch, game.fonts.body, game.loc.t(light ? "crucible.power.name" : "crucible.dark.name"), tx, top - 18f,
                light ? tmp.set(1f, 0.95f, 0.82f, 1f) : tmp.set(0.9f, 0.76f, 0.98f, 1f), true);
        text(batch, game.fonts.tiny, game.loc.t(light ? "crucible.power.tag" : "crucible.dark.tag"), tx, top - 38f,
                light ? tmp.set(0.92f, 0.8f, 0.56f, 0.95f) : tmp.set(0.78f, 0.52f, 0.9f, 0.95f), false);
        wrapped(batch, game.fonts.small, game.loc.t(light ? "crucible.power.desc" : "crucible.dark.desc"), tx, top - 56f,
                textW, 15.5f, tmp.set(0.88f, 0.84f, 0.8f, 0.94f), false);

        int max = maxCrafts(row);
        String status;
        Color sc;
        if (max > 0) {
            status = game.loc.f(light ? "crucible.power.can" : "crucible.dark.can", max);
            sc = light ? tmp.set(1f, 0.9f, 0.66f, 0.98f) : tmp.set(0.86f, 0.68f, 0.98f, 0.98f);
        } else {
            status = light ? game.loc.t("crucible.power.need") : game.loc.f("crucible.dark.need", game.run.powerOrbs);
            sc = tmp.set(0.9f, 0.6f, 0.52f, 0.92f);
        }
        text(batch, game.fonts.tiny, status, tx, top - 98f, sc, false);

        // buttons
        boolean afford = max >= 1;
        float[] m = mainBtnRect(row);
        boolean mh = hov && hoverButton == 1;
        drawButton(batch, m[0], m[1], m[2], m[3], game.loc.t(light ? "crucible.btn.fuse" : "crucible.btn.temper"),
                mh, light ? 2 : 3, afford, mh && afford);
        if (max >= 2) {
            float[] a = allBtnRect(row);
            boolean ah = hov && hoverButton == 2;
            String label = game.loc.f("crucible.btn.all", max);
            drawButton(batch, a[0], a[1], a[2], a[3], label, ah, 0, true, ah);
        }
        batch.setColor(Color.WHITE);
    }

    /**
     * Left visual of a recipe: ingredients on the left, a golden arrow, the result orb on the
     * right with a pulsing additive halo (light gold for the orb of power, corrupted violet
     * with magenta motes for the dark orb).
     */
    private void drawRecipeVisual(SpriteBatch batch, int row) {
        float[] v = visualRect(row);
        float vx = v[0], vy = v[1], vw = v[2], vh = v[3];
        boolean light = row == 0;
        Draw.rect(batch, game.art.white, vx, vy, vw, vh, tmp.set(0.035f, 0.03f, 0.05f, 0.92f));
        Draw.frame(batch, game.art.white, vx, vy, vw, vh, 1f,
                light ? tmp.set(0.72f, 0.6f, 0.4f, 0.34f) : tmp.set(0.55f, 0.36f, 0.62f, 0.34f));
        int frame = (int) (wallTime * 6f);

        // ---- ingredients (left)
        if (light) {
            // 2x2: fire / water on top, earth / air below
            float[][] pos = {{vx + 14f, vy + 49f}, {vx + 38f, vy + 49f}, {vx + 14f, vy + 23f}, {vx + 38f, vy + 23f}};
            for (int i = 0; i < 4 && i < game.data.elements.size(); i++) {
                String id = game.data.elements.get(i).id;
                Color ec = Colors.hex(game.data.elements.get(i).color);
                batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
                batch.setColor(ec.r, ec.g, ec.b, 0.22f + 0.06f * MathUtils.sin(wallTime * 3f + i));
                batch.draw(game.art.glow, pos[i][0] - 6f, pos[i][1] - 6f, 32f, 32f);
                batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
                batch.setColor(Color.WHITE);
                batch.draw(game.art.orbRegion(id, frame), pos[i][0], pos[i][1], 20f, 20f);
            }
            drawArrow(batch, vx + 66f, vy + 46f, 26f, tmp.set(1f, 0.86f, 0.52f, 0.9f));
        } else {
            // one orb of power with its x10 label
            float px = vx + 18f, py = vy + 42f;
            batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
            batch.setColor(1f, 0.9f, 0.64f, 0.26f + 0.06f * MathUtils.sin(wallTime * 3f));
            batch.draw(game.art.glow, px - 8f, py - 8f, 38f, 38f);
            batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
            batch.setColor(Color.WHITE);
            batch.draw(game.art.orbRegion("power", frame), px, py, 22f, 22f);
            text(batch, game.fonts.small, "×" + OrbCrafting.DARK_POWER_COST, px + 26f, py + 17f, tmp.set(1f, 0.94f, 0.78f, 1f), true);
            drawArrow(batch, vx + 74f, vy + 46f, 22f, tmp.set(0.86f, 0.62f, 0.95f, 0.9f));
        }

        // ---- result orb (right) with its halo
        float rcx = vx + 122f, rcy = vy + 46f; // centre
        float pulse = 0.5f + 0.5f * MathUtils.sin(wallTime * 2.4f);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        if (light) {
            batch.setColor(1f, 0.86f, 0.55f, 0.34f + 0.14f * pulse);
            batch.draw(game.art.glow, rcx - 34f, rcy - 34f, 68f, 68f);
            batch.setColor(1f, 0.96f, 0.82f, 0.32f + 0.12f * (1f - pulse));
            batch.draw(game.art.glow, rcx - 22f, rcy - 22f, 44f, 44f);
        } else {
            batch.setColor(0.56f, 0.2f, 0.78f, 0.36f + 0.14f * pulse);
            batch.draw(game.art.glow, rcx - 34f, rcy - 34f, 68f, 68f);
            batch.setColor(1f, 0.36f, 0.56f, 0.3f + 0.14f * (1f - pulse));
            batch.draw(game.art.glow, rcx - 20f, rcy - 20f, 40f, 40f);
        }
        // a few orbiting sparkles: white-gold rays for the light orb, drifting embers for the dark one
        for (int i = 0; i < 5; i++) {
            float a = wallTime * (light ? 1.1f : -0.7f) + i * MathUtils.PI2 / 5f + (light ? 0f : 0.4f);
            float rad = light ? 25f + 2.5f * MathUtils.sin(wallTime * 3f + i) : 24f + 3f * MathUtils.sin(wallTime * 1.7f + i * 1.3f);
            float sx = rcx + MathUtils.cos(a) * rad;
            float sy = rcy + MathUtils.sin(a) * rad * 0.82f;
            float tw = 0.45f + 0.45f * MathUtils.sin(wallTime * 5f + i * 1.7f);
            if (light) batch.setColor(1f, 0.95f, 0.8f, tw);
            else batch.setColor(i % 2 == 0 ? 0.72f : 1f, i % 2 == 0 ? 0.32f : 0.36f, i % 2 == 0 ? 0.92f : 0.56f, tw * 0.9f);
            batch.draw(game.art.white, Math.round(sx), Math.round(sy), light ? 2f : 2f, light ? 2f : 2f);
        }
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        batch.setColor(Color.WHITE);
        // the big orb sprite itself (nearest-scaled 12x12 -> 44x44)
        TextureRegion reg = game.art.orbRegion(light ? "power" : "dark", frame);
        float bob = MathUtils.sin(wallTime * 2.2f + (light ? 0f : 1.3f)) * 1.2f;
        batch.draw(reg, Math.round(rcx - 22f), Math.round(rcy - 22f + bob), 44f, 44f);
    }

    /** Small pixel arrow (shaft + head) from (x, y) to the right. */
    private void drawArrow(SpriteBatch batch, float x, float y, float len, Color c) {
        Draw.rect(batch, game.art.white, x, y, len - 4f, 1f, c);
        Draw.rect(batch, game.art.white, x + len - 5f, y + 1f, 1f, 1f, c);
        Draw.rect(batch, game.art.white, x + len - 4f, y, 1f, 1f, c);
        Draw.rect(batch, game.art.white, x + len - 5f, y - 1f, 1f, 1f, c);
    }

    /**
     * Button: style 0 = neutral, 2 = light (gold border, light orb craft), 3 = dark (violet border,
     * dark orb craft). Disabled buttons are dimmed and never react.
     */
    private void drawButton(SpriteBatch batch, float x, float y, float w, float h, String label, boolean hover,
                            int style, boolean enabled, boolean lit) {
        Draw.rect(batch, game.art.white, x, y, w, h, tmp.set(0.09f, 0.075f, 0.115f, 0.94f * (enabled ? (hover ? 1f : 0.9f) : 0.78f)));
        Color border;
        if (!enabled) {
            border = style == 3 ? tmp.set(0.5f, 0.36f, 0.52f, 0.35f) : tmp.set(0.45f, 0.42f, 0.46f, 0.38f);
        } else if (style == 2) {
            border = tmp.set(1f, 0.86f, 0.52f, hover ? 0.98f : 0.72f);
        } else if (style == 3) {
            border = tmp.set(0.8f, 0.52f, 0.96f, hover ? 0.98f : 0.72f);
        } else {
            border = tmp.set(0.8f, 0.72f, 0.62f, hover ? 0.85f : 0.48f);
        }
        Draw.frame(batch, game.art.white, x, y, w, h, 1f, border);
        if (hover && enabled) Draw.rect(batch, game.art.white, x + 3f, y + h - 5f, w - 6f, 1f, tmp.set(1f, 0.9f, 0.66f, 0.35f));
        Color tc;
        if (!enabled) tc = tmp.set(0.58f, 0.55f, 0.58f, 0.85f);
        else if (style == 3) tc = tmp.set(0.92f, 0.82f, 1f, 1f);
        else tc = tmp.set(1f, 0.93f, 0.78f, 1f);
        ctext(batch, game.fonts.small, label, x + w * 0.5f, y + h - 7f, tc, lit);
    }

    // ---- text helpers ------------------------------------------------------------------

    private void wrapped(SpriteBatch batch, BitmapFont font, String s, float x, float y, float maxW, float lineH,
                         Color color, boolean shadow) {
        wrapList(font, s, maxW);
        for (String line : wrapTmp) {
            text(batch, font, line, x, y, color, shadow);
            y -= lineH;
        }
    }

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

    // ---- custom pixel cursor (same arrow as everywhere else) --------------------------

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

    private void drawCursor(SpriteBatch batch) {
        int tx = Math.round(mouseX);
        int ty = Math.round(mouseY);
        boolean active = hoverBack || (hoverButton != 0 && hoverRow >= 0 && rowInteractive(hoverRow));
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
        Graphics g = Gdx.graphics;
        if (g.isFullscreen()) {
            g.setWindowedMode(windowedWidth, windowedHeight);
        } else {
            Graphics.DisplayMode mode = g.getDisplayMode();
            int[] size = bestCleanWindowedSize(mode);
            windowedWidth = size[0];
            windowedHeight = size[1];
            g.setFullscreenMode(mode);
        }
        // the chosen mode is remembered for the next launch (settings.json), like in the main menu
        game.rememberFullscreen(g.isFullscreen());
    }

    private void ensureCleanWindowedSize() {
        if (options.windowWidth != 1280 || options.windowHeight != 720) return;
        Graphics.DisplayMode mode = Gdx.graphics.getDisplayMode();
        int k = windowedWidth / VIEW_W;
        boolean clean = k >= 1 && windowedWidth == VIEW_W * k && windowedHeight == VIEW_H * k
                && windowedWidth <= mode.width - 28 && windowedHeight <= mode.height - 80;
        if (clean) return;
        int[] size = bestCleanWindowedSize(mode);
        windowedWidth = size[0];
        windowedHeight = size[1];
    }

    private int[] bestCleanWindowedSize(Graphics.DisplayMode mode) {
        for (int k = 4; k >= 1; k--) {
            int w = VIEW_W * k;
            int h = VIEW_H * k;
            if (w <= mode.width - 28 && h <= mode.height - 80) return new int[]{w, h};
        }
        return new int[]{VIEW_W, VIEW_H};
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
