package com.learnmagic.town;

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
import com.learnmagic.gfx.Colors;
import com.learnmagic.gfx.Draw;
import com.learnmagic.gfx.Fx;
import com.learnmagic.gfx.PixelViewport;
import com.learnmagic.interior.InteriorScreen;

/**
 * Marta's shop counter ("Лавка Марты"): buy sturdy apples (+5 max HP) and
 * honey bread (+5 max mana) for elemental orbs of any element, or exchange
 * 4 elemental orbs for 1 orb of power. Purchases are permanent for the run,
 * saved immediately and applied to the hero when he next enters the clearing.
 * Opened from Marta's dialogue in the shop or on the town square.
 */
public final class ShopScreen extends ScreenAdapter {
    private static final int VIEW_W = 640;
    private static final int VIEW_H = 360;

    private static final float BACK_X = 12f, BACK_Y = 326f, BACK_W = 100f, BACK_H = 24f;
    private static final float ROW_H = 72f, ROW_BOX = 64f, ROW_Y0 = 282f;

    private final LearnMagicGame game;
    private final LaunchOptions options;
    private final boolean fromInterior;
    private final float returnX, returnY;
    private final OrthographicCamera cam = new OrthographicCamera(VIEW_W, VIEW_H);
    private final PixelViewport viewport;
    private final SpriteBatch batch;
    private final Fx fx;
    private final GlyphLayout layout = new GlyphLayout();
    private final Color tmp = new Color();
    private final Color tmp2 = new Color();
    private final java.util.Random rng = new java.util.Random(0x5A0B);

    private float viewWidth = VIEW_W;
    private float wallTime;
    private float mouseX, mouseY;
    private float forcedMouseX = Float.NaN, forcedMouseY = Float.NaN;
    private boolean prevLmb;
    private boolean hoverBack;
    private int hoverRow = -1;
    private boolean hoverButton;
    private String statusText;
    private float statusTimer;
    private boolean statusGood;
    private float emberTimer = 0.2f;
    private boolean shopDemoDone;
    private int devClickIdx;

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

    private boolean shotTaken;
    private boolean cursorHidden;
    private int windowedWidth = 1280, windowedHeight = 720;

    public ShopScreen(LearnMagicGame game, LaunchOptions options, boolean fromInterior, float returnX, float returnY) {
        this.game = game;
        this.options = options;
        this.fromInterior = fromInterior;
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

    private float cx() {
        return viewWidth * 0.5f;
    }

    private float contentW() {
        return Math.min(560f, viewWidth - 36f);
    }

    private float contentX() {
        return Math.round(cx() - contentW() * 0.5f);
    }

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

    private float buttonX(int row) {
        float cw = contentW();
        float x0 = contentX();
        return x0 + cw - (row == ShopItems.all().length ? 104f : 92f);
    }

    private float buttonY(int row) {
        float top = ROW_Y0 - row * ROW_H;
        return top - 48f;
    }

    private float buttonW(int row) {
        return row == ShopItems.all().length ? 92f : 80f;
    }

    private void updateHover() {
        hoverBack = mouseX >= BACK_X && mouseX <= BACK_X + BACK_W && mouseY >= BACK_Y && mouseY <= BACK_Y + BACK_H;
        hoverRow = -1;
        hoverButton = false;
        float x0 = contentX();
        float cw = contentW();
        int rows = ShopItems.all().length + 1;
        for (int i = 0; i < rows; i++) {
            float top = ROW_Y0 - i * ROW_H;
            if (mouseX >= x0 && mouseX <= x0 + cw && mouseY <= top && mouseY >= top - ROW_BOX) {
                hoverRow = i;
                float bx = buttonX(i), by = buttonY(i), bw = buttonW(i);
                hoverButton = mouseX >= bx && mouseX <= bx + bw && mouseY >= by && mouseY <= by + 26f;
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
        updateHover();

        if (Gdx.input.isKeyJustPressed(Input.Keys.F1)) {
            game.loc.toggle();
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
            if (hoverButton && hoverRow >= 0) {
                if (hoverRow < ShopItems.all().length) buyItem(ShopItems.all()[hoverRow]);
                else exchange();
            }
        }
        if (options.shopDemo && !shopDemoDone && wallTime > 0.7f) {
            shopDemoDone = true;
            buyItem(ShopItems.all()[0]);
            exchange();
        }
        if (options.autoBackAt > 0f && wallTime >= options.autoBackAt) {
            leave();
            return;
        }

        if (statusTimer > 0f) statusTimer -= dt;

        // ambient warm embers
        emberTimer -= dt;
        while (emberTimer <= 0f) {
            emberTimer += 0.22f + rng.nextFloat() * 0.2f;
            fx.ambient(rand(20f, viewWidth - 20f), rand(-10f, 20f), rand(-5f, 5f), rand(12f, 26f), rand(1.2f, 2.2f), 2f,
                    1f, rand(0.55f, 0.8f), 0.3f, 0.6f, true);
        }
        fx.update(dt);

        renderFrame();
        handleScreenshot();
    }

    private void buyItem(ShopItems.Item it) {
        int res = ShopItems.buy(game.run, it);
        if (res == ShopItems.RESULT_OK) {
            game.run.save();
            game.audio.play("orb_pickup", 0.55f, 1.05f);
            setStatus(game.loc.t(it.boughtKey), true);
        } else if (res == ShopItems.RESULT_LIMIT) {
            game.audio.play("ui_switch", 0.35f, 0.6f);
            setStatus(game.loc.t("shop.limit"), false);
        } else {
            game.audio.play("ui_switch", 0.35f, 0.55f);
            setStatus(game.loc.t("shop.noOrbs"), false);
        }
    }

    private void exchange() {
        int res = ShopItems.exchange(game.run);
        if (res == ShopItems.RESULT_OK) {
            game.run.save();
            game.audio.play("orb_power", 0.6f, 1.0f);
            setStatus(game.loc.t("shop.exchange.done"), true);
        } else {
            game.audio.play("ui_switch", 0.35f, 0.55f);
            setStatus(game.loc.t("shop.noOrbs"), false);
        }
    }

    private void setStatus(String text, boolean good) {
        statusText = text;
        statusGood = good;
        statusTimer = 3.4f;
    }

    private void leave() {
        game.run.save();
        if (fromInterior) game.switchScreen(new InteriorScreen(game, options, "shop", returnX, returnY));
        else game.switchScreen(new TownScreen(game, options, returnX, returnY));
    }

    private float rand(float min, float max) {
        return min + rng.nextFloat() * (max - min);
    }

    // =========================================================================
    // Rendering
    // =========================================================================

    private void renderFrame() {
        float cx = cx();
        float cw = contentW();
        float x0 = contentX();
        ScreenUtils.clear(0.034f, 0.028f, 0.045f, 1f);
        cam.position.set(viewWidth * 0.5f, VIEW_H * 0.5f, 0f);
        cam.update();
        batch.setProjectionMatrix(cam.combined);
        batch.begin();

        // warm shop backdrop + vignette
        float pulse = 0.5f + 0.5f * MathUtils.sin(wallTime * 2.0f);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        batch.setColor(1f, 0.56f, 0.28f, 0.14f + 0.03f * pulse);
        batch.draw(game.art.glow, cx - 260f, 150f - 260f, 520f, 520f);
        batch.setColor(1f, 0.74f, 0.42f, 0.1f + 0.03f * pulse);
        batch.draw(game.art.glow, cx - 150f, 40f, 300f, 260f);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        batch.setColor(1f, 1f, 1f, 0.6f);
        batch.draw(game.art.vignette, cx - viewWidth * 0.5f, 0f, viewWidth, VIEW_H);
        batch.setColor(Color.WHITE);

        // header
        ctext(batch, game.fonts.title, game.loc.t("shop.title"), cx, 334f, tmp.set(1f, 0.86f, 0.56f, 1f), true);
        // orb summary row under the title
        drawOrbSummary(batch, cx, 310f);
        drawButton(batch, BACK_X, BACK_Y, BACK_W, BACK_H, "< " + game.loc.t("forge.back"), hoverBack, false, true, 1f);

        // rows panel
        int rows = ShopItems.all().length + 1;
        Draw.rect(batch, game.art.white, x0 - 8f, ROW_Y0 - rows * ROW_H + 4f, cw + 16f, rows * ROW_H + 8f,
                tmp.set(0.055f, 0.046f, 0.072f, 0.82f));
        Draw.frame(batch, game.art.white, x0 - 8f, ROW_Y0 - rows * ROW_H + 4f, cw + 16f, rows * ROW_H + 8f, 1f,
                tmp.set(0.62f, 0.52f, 0.42f, 0.35f));

        for (int i = 0; i < ShopItems.all().length; i++) drawItemRow(batch, i, ShopItems.all()[i], x0, cw);
        drawExchangeRow(batch, ShopItems.all().length, x0, cw);

        // status / hint line
        if (statusTimer > 0f && statusText != null) {
            float a = Math.min(1f, statusTimer / 0.4f);
            ctext(batch, game.fonts.small, statusText, cx, 42f,
                    statusGood ? tmp.set(0.8f, 0.93f, 0.62f, a) : tmp.set(0.96f, 0.56f, 0.46f, a), true);
        } else {
            ctext(batch, game.fonts.small, game.loc.t("shop.hint"), cx, 42f, tmp.set(0.74f, 0.7f, 0.74f, 0.85f), true);
        }

        // particles (embers)
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        fx.drawAdditive(batch);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);

        drawCursor(batch);
        batch.end();
    }

    private void drawOrbSummary(SpriteBatch batch, float cx, float y) {
        RunState run = game.run;
        String[] parts = new String[5];
        Color[] cols = new Color[5];
        for (int i = 0; i < 4; i++) {
            String id = game.data.elements.get(i).id;
            parts[i] = game.loc.t("element." + id) + " ×" + run.elementOrbs[i];
            cols[i] = Colors.hex(game.data.elements.get(i).color);
        }
        parts[4] = game.loc.t("shop.power") + " ×" + run.powerOrbs;
        cols[4] = Colors.hex("#a98cff");
        float gap = 18f, dot = 8f, inner = 5f;
        float total = 0f;
        for (int i = 0; i < 5; i++) {
            layout.setText(game.fonts.small, parts[i]);
            total += dot + inner + layout.width;
            if (i < 4) total += gap;
        }
        float x = cx - total * 0.5f;
        for (int i = 0; i < 5; i++) {
            Draw.filledCircle(batch, game.art.white, x + dot * 0.5f, y - 6f, dot * 0.5f, tmp.set(0.05f, 0.04f, 0.06f, 0.95f));
            Draw.filledCircle(batch, game.art.white, x + dot * 0.5f, y - 6f, dot * 0.5f - 1.4f,
                    tmp.set(cols[i].r, cols[i].g, cols[i].b, 1f));
            Draw.rect(batch, game.art.white, x + 2f, y - 6f, 1.5f, 1.5f, tmp.set(1f, 0.97f, 0.88f, 0.85f));
            if (i == 4) {
                Draw.rect(batch, game.art.white, x - 4f, y - 13f, 1f, 13f, tmp.set(1f, 0.9f, 0.72f, 0.25f));
            }
            text(batch, game.fonts.small, parts[i], x + dot + inner, y, tmp.set(0.92f, 0.88f, 0.82f, 0.95f), true);
            layout.setText(game.fonts.small, parts[i]);
            x += dot + inner + layout.width + gap;
        }
    }

    private void drawItemRow(SpriteBatch batch, int index, ShopItems.Item it, float x0, float cw) {
        float top = ROW_Y0 - index * ROW_H;
        float ry = top - ROW_BOX, rx = x0, rw = cw, rh = ROW_BOX;
        boolean hov = hoverRow == index;
        RunState run = game.run;
        int owned = ShopItems.owned(run, it);
        boolean maxed = owned >= it.maxCount;
        boolean afford = run.totalOrbs() >= it.price;

        Draw.rect(batch, game.art.white, rx, ry, rw, rh, hov ? tmp.set(0.105f, 0.085f, 0.12f, 0.94f) : tmp.set(0.075f, 0.062f, 0.095f, 0.86f));
        Draw.frame(batch, game.art.white, rx, ry, rw, rh, 1f,
                hov ? tmp.set(0.95f, 0.78f, 0.5f, 0.6f) : tmp.set(0.55f, 0.47f, 0.42f, 0.26f));

        // icon box
        float bx = rx + 10f, by = top - 8f - 44f;
        Draw.rect(batch, game.art.white, bx, by, 44f, 44f, tmp.set(0.04f, 0.034f, 0.055f, 0.92f));
        Draw.frame(batch, game.art.white, bx, by, 44f, 44f, 1f, tmp.set(0.6f, 0.5f, 0.42f, 0.3f));
        if (it.kind == ShopItems.KIND_APPLE) drawAppleIcon(batch, bx + 22f, by + 21f);
        else drawBreadIcon(batch, bx + 22f, by + 22f);

        // texts
        text(batch, game.fonts.body, game.loc.t(it.nameKey), rx + 64f, top - 15f, tmp.set(1f, 0.93f, 0.82f, 1f), true);
        text(batch, game.fonts.small, game.loc.t(it.descKey), rx + 64f, top - 34f, tmp.set(0.82f, 0.78f, 0.74f, 0.92f), false);
        String ownedStr = game.loc.f("shop.owned", owned, it.maxCount);
        text(batch, game.fonts.tiny, ownedStr, rx + 64f, top - 49f,
                maxed ? tmp.set(0.8f, 0.74f, 0.6f, 0.9f) : tmp.set(0.66f, 0.62f, 0.66f, 0.9f), false);

        // price
        float px = buttonX(index) - 34f;
        Draw.filledCircle(batch, game.art.white, px, top - 34f, 6f, tmp.set(0.05f, 0.04f, 0.06f, 0.95f));
        Draw.filledCircle(batch, game.art.white, px, top - 34f, 4.6f, tmp.set(0.36f, 0.68f, 0.82f, 1f));
        Draw.rect(batch, game.art.white, px - 1.5f, top - 34f, 2f, 2f, tmp.set(1f, 0.97f, 0.88f, 0.85f));
        text(batch, game.fonts.body, String.valueOf(it.price), px - 24f, top - 28f,
                afford ? tmp.set(0.96f, 0.9f, 0.8f, 0.95f) : tmp.set(0.8f, 0.5f, 0.45f, 0.9f), true);

        // buy button
        String label = maxed ? game.loc.t("shop.max") : game.loc.t("shop.buy");
        drawButton(batch, buttonX(index), buttonY(index), buttonW(index), 26f, label,
                hov && hoverButton && !maxed, true, !maxed && afford, 0f);
        batch.setColor(Color.WHITE);
    }

    private void drawExchangeRow(SpriteBatch batch, int index, float x0, float cw) {
        float top = ROW_Y0 - index * ROW_H;
        float ry = top - ROW_BOX, rx = x0, rw = cw, rh = ROW_BOX;
        boolean hov = hoverRow == index;
        RunState run = game.run;
        boolean afford = run.totalOrbs() >= ShopItems.EXCHANGE_COST;
        Draw.rect(batch, game.art.white, rx, ry, rw, rh, hov ? tmp.set(0.105f, 0.085f, 0.12f, 0.94f) : tmp.set(0.075f, 0.062f, 0.095f, 0.86f));
        Draw.frame(batch, game.art.white, rx, ry, rw, rh, 1f,
                hov ? tmp.set(0.95f, 0.78f, 0.5f, 0.6f) : tmp.set(0.55f, 0.47f, 0.42f, 0.26f));

        float bx = rx + 10f, by = top - 8f - 44f;
        Draw.rect(batch, game.art.white, bx, by, 44f, 44f, tmp.set(0.04f, 0.034f, 0.055f, 0.92f));
        Draw.frame(batch, game.art.white, bx, by, 44f, 44f, 1f, tmp.set(0.6f, 0.5f, 0.42f, 0.3f));
        // exchange icon: blue orb -> violet orb with a little arrow
        float icy = by + 22f;
        Draw.filledCircle(batch, game.art.white, bx + 13f, icy, 7.5f, tmp.set(0.05f, 0.04f, 0.06f, 0.95f));
        Draw.filledCircle(batch, game.art.white, bx + 13f, icy, 6f, tmp.set(0.36f, 0.68f, 0.82f, 1f));
        Draw.rect(batch, game.art.white, bx + 11f, icy + 1f, 2f, 2f, tmp.set(1f, 0.97f, 0.88f, 0.9f));
        Draw.rect(batch, game.art.white, bx + 20f, icy, 4f, 1f, tmp.set(1f, 0.84f, 0.5f, 0.9f));
        Draw.rect(batch, game.art.white, bx + 22f, icy + 1f, 1f, 1f, tmp.set(1f, 0.84f, 0.5f, 0.9f));
        Draw.rect(batch, game.art.white, bx + 22f, icy - 1f, 1f, 1f, tmp.set(1f, 0.84f, 0.5f, 0.9f));
        Draw.filledCircle(batch, game.art.white, bx + 32f, icy, 7.5f, tmp.set(0.05f, 0.04f, 0.06f, 0.95f));
        Draw.filledCircle(batch, game.art.white, bx + 32f, icy, 6f, tmp.set(0.66f, 0.55f, 1f, 1f));
        Draw.rect(batch, game.art.white, bx + 30f, icy + 1f, 2f, 2f, tmp.set(1f, 0.97f, 0.88f, 0.9f));

        text(batch, game.fonts.body, game.loc.t("shop.exchange.name"), rx + 64f, top - 15f, tmp.set(1f, 0.93f, 0.82f, 1f), true);
        text(batch, game.fonts.small, game.loc.t("shop.exchange.desc"), rx + 64f, top - 34f, tmp.set(0.82f, 0.78f, 0.74f, 0.92f), false);
        text(batch, game.fonts.tiny, "4 → 1", rx + 64f, top - 49f, tmp.set(0.7f, 0.66f, 0.7f, 0.85f), false);

        drawButton(batch, buttonX(index), buttonY(index), buttonW(index), 26f, game.loc.t("shop.exchange.btn"),
                hov && hoverButton && afford, true, afford, 0f);
        batch.setColor(Color.WHITE);
    }

    private void drawAppleIcon(SpriteBatch batch, float x, float y) {
        Draw.filledCircle(batch, game.art.white, x, y - 4f, 13f, tmp.set(0.06f, 0.045f, 0.06f, 0.95f));
        Draw.filledCircle(batch, game.art.white, x - 4.5f, y - 4f, 8f, tmp.set(0.78f, 0.27f, 0.23f, 1f));
        Draw.filledCircle(batch, game.art.white, x + 4.5f, y - 4f, 8f, tmp.set(0.78f, 0.27f, 0.23f, 1f));
        Draw.filledCircle(batch, game.art.white, x, y - 7f, 8.5f, tmp.set(0.85f, 0.32f, 0.27f, 1f));
        Draw.filledCircle(batch, game.art.white, x - 4f, y - 2f, 3.2f, tmp.set(1f, 0.68f, 0.58f, 0.9f));
        Draw.rect(batch, game.art.white, x - 1f, y + 8f, 2f, 5f, tmp.set(0.32f, 0.2f, 0.14f, 1f));
        Draw.rect(batch, game.art.white, x + 1f, y + 10f, 6f, 3f, tmp.set(0.37f, 0.62f, 0.38f, 1f));
        Draw.rect(batch, game.art.white, x + 2f, y + 11f, 3f, 1f, tmp.set(0.55f, 0.8f, 0.5f, 1f));
    }

    private void drawBreadIcon(SpriteBatch batch, float x, float y) {
        Draw.filledCircle(batch, game.art.white, x, y, 14f, tmp.set(0.06f, 0.045f, 0.06f, 0.95f));
        Draw.filledCircle(batch, game.art.white, x - 6f, y, 9f, tmp.set(0.78f, 0.56f, 0.3f, 1f));
        Draw.filledCircle(batch, game.art.white, x + 6f, y, 9f, tmp.set(0.78f, 0.56f, 0.3f, 1f));
        Draw.filledCircle(batch, game.art.white, x, y, 11f, tmp.set(0.85f, 0.63f, 0.33f, 1f));
        Draw.rect(batch, game.art.white, x - 7f, y + 3f, 3f, 5f, tmp.set(0.62f, 0.42f, 0.22f, 0.9f));
        Draw.rect(batch, game.art.white, x - 1f, y + 4f, 3f, 6f, tmp.set(0.62f, 0.42f, 0.22f, 0.9f));
        Draw.rect(batch, game.art.white, x + 5f, y + 3f, 3f, 5f, tmp.set(0.62f, 0.42f, 0.22f, 0.9f));
        Draw.filledCircle(batch, game.art.white, x - 4f, y + 6f, 2.4f, tmp.set(1f, 0.86f, 0.56f, 0.85f));
    }

    private void drawButton(SpriteBatch batch, float x, float y, float w, float h, String label, boolean hover, boolean primary, boolean enabled, float alpha) {
        if (alpha <= 0f) alpha = 1f;
        float a = (hover ? 1f : 0.9f) * alpha;
        Draw.rect(batch, game.art.white, x, y, w, h, tmp.set(0.09f, 0.075f, 0.115f, 0.94f * a));
        Color border = !enabled ? tmp.set(0.45f, 0.42f, 0.46f, 0.4f)
                : primary ? tmp.set(1f, 0.84f, 0.5f, hover ? 0.95f : 0.65f)
                : tmp.set(0.8f, 0.72f, 0.62f, hover ? 0.8f : 0.45f);
        Draw.frame(batch, game.art.white, x, y, w, h, 1f, border);
        ctext(batch, (h <= 24f) ? game.fonts.small : game.fonts.small, label, x + w * 0.5f, y + h - 6f,
                enabled ? tmp.set(1f, 0.93f, 0.78f, 1f) : tmp.set(0.6f, 0.57f, 0.58f, 0.85f), false);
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
        boolean active = hoverBack || hoverButton;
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
