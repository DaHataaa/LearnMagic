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
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.ScreenUtils;
import com.learnmagic.core.LaunchOptions;
import com.learnmagic.core.LearnMagicGame;
import com.learnmagic.data.ElementDef;
import com.learnmagic.gameplay.Teaching;
import com.learnmagic.gfx.Colors;
import com.learnmagic.gfx.Draw;
import com.learnmagic.gfx.Fx;
import com.learnmagic.gfx.PixelViewport;

import java.util.ArrayList;

/**
 * Ritual of the Element ("Ритуал стихии"): the first thing a new run does at the school's rune
 * circle. Four cards (fire / water / earth / air) show the orb, the status effect of the
 * element and the first spell it awakens; the hero picks one and confirms. The choice fixes
 * {@code RunState.elementId} for the whole run: it becomes the hero's own element for tree
 * prices, colours the HUD and decides which spell kit the director teaches. After the ritual
 * the rune circle opens the progression trees as before.
 */
public final class ElementRitualScreen extends ScreenAdapter {
    private static final int VIEW_W = 640;
    private static final int VIEW_H = 360;

    private static final float BACK_X = 12f, BACK_Y = 326f, BACK_W = 100f, BACK_H = 24f;
    private static final float CARD_TOP = 292f, CARD_H = 188f, CARD_GAP = 8f;
    private static final float CONFIRM_W = 212f, CONFIRM_H = 30f, CONFIRM_Y = 42f;

    private final LearnMagicGame game;
    private final LaunchOptions options;
    /** Where Back / confirm returns to (an interior id, normally "school"). */
    private final String returnScene;
    private final float returnX, returnY;
    private final OrthographicCamera cam = new OrthographicCamera(VIEW_W, VIEW_H);
    private final PixelViewport viewport;
    private final SpriteBatch batch;
    private final Fx fx;
    private final GlyphLayout layout = new GlyphLayout();
    private final Color tmp = new Color();
    private final ArrayList<String> wrapTmp = new ArrayList<>();
    private final java.util.Random rng = new java.util.Random(0xE1E3);

    private float viewWidth = VIEW_W;
    private float wallTime;
    private float mouseX, mouseY;
    private float forcedMouseX = Float.NaN, forcedMouseY = Float.NaN;
    private boolean prevLmb;
    private boolean hoverBack;
    private int hoverCard = -1;
    private boolean hoverConfirm;
    private int selected;
    private float emberTimer = 0.15f;
    private int devClickIdx;
    private boolean shotTaken;
    private boolean cursorHidden;
    private boolean left;
    private int windowedWidth = 1280, windowedHeight = 720;

    public ElementRitualScreen(LearnMagicGame game, LaunchOptions options, String returnScene, float returnX, float returnY) {
        this.game = game;
        this.options = options;
        this.returnScene = returnScene;
        this.returnX = returnX;
        this.returnY = returnY;
        this.viewport = new PixelViewport(VIEW_H, cam);
        this.batch = new SpriteBatch();
        this.fx = new Fx(game.art, game.fonts);
        this.selected = -1;
        // a fresh run has nothing preselected: the choice is the hero's; a run that already
        // performed the ritual keeps its element preselected
        if (game.run.elementChosen) {
            for (int i = 0; i < game.data.elements.size() && i < 4; i++) {
                if (game.data.elements.get(i).id.equals(game.run.elementId)) selected = i;
            }
        }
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
    // Layout
    // =========================================================================

    private float cx() {
        return viewWidth * 0.5f;
    }

    private int cardCount() {
        return Math.min(4, game.data.elements.size());
    }

    private float contentW() {
        return Math.min(584f, viewWidth - 32f);
    }

    private float contentX() {
        return Math.round(cx() - contentW() * 0.5f);
    }

    private float cardW() {
        return (contentW() - (cardCount() - 1) * CARD_GAP) / Math.max(1, cardCount());
    }

    /** Card rect {x, y, w, h}. */
    private float[] cardRect(int i) {
        return new float[]{contentX() + i * (cardW() + CARD_GAP), CARD_TOP - CARD_H, cardW(), CARD_H};
    }

    /** Confirm button rect {x, y, w, h}. */
    private float[] confirmRect() {
        return new float[]{Math.round(cx() - CONFIRM_W * 0.5f), CONFIRM_Y, CONFIRM_W, CONFIRM_H};
    }

    private static boolean inRect(float mx, float my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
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
        hoverCard = -1;
        hoverConfirm = false;
        if (hoverBack) return;
        for (int i = 0; i < cardCount(); i++) {
            float[] r = cardRect(i);
            if (inRect(mouseX, mouseY, r[0], r[1], r[2], r[3])) hoverCard = i;
        }
        float[] c = confirmRect();
        hoverConfirm = selected >= 0 && inRect(mouseX, mouseY, c[0], c[1], c[2], c[3]);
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
            leave(false);
            return;
        }
        // number keys 1..4 pick a card, Enter confirms
        for (int i = 0; i < cardCount(); i++) {
            int key = i == 0 ? Input.Keys.NUM_1 : i == 1 ? Input.Keys.NUM_2 : i == 2 ? Input.Keys.NUM_3 : Input.Keys.NUM_4;
            if (Gdx.input.isKeyJustPressed(key)) {
                selected = i;
                game.audio.play("ui_switch", 0.35f, 1.05f);
            }
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.ENTER) && selected >= 0) {
            confirm();
            return;
        }
        if (clicked) {
            if (hoverBack) {
                game.audio.play("ui_switch", 0.5f, 0.95f);
                leave(false);
                return;
            }
            if (hoverCard >= 0) {
                selected = hoverCard;
                game.audio.play("ui_switch", 0.35f, 1.05f);
                updateHover();
            } else if (hoverConfirm) {
                confirm();
                return;
            }
        }
        if (options.autoBackAt > 0f && wallTime >= options.autoBackAt) {
            leave(false);
            return;
        }

        // drifting motes in the four element colours
        emberTimer -= dt;
        while (emberTimer <= 0f) {
            emberTimer += 0.14f + rng.nextFloat() * 0.16f;
            int e = rng.nextInt(4);
            ElementDef def = game.data.elements.get(e);
            Color ec = Colors.hex(def.color);
            fx.ambient(rand(20f, viewWidth - 20f), rand(20f, 130f), rand(-4f, 4f), rand(10f, 24f), rand(1.2f, 2.4f),
                    ec.r, ec.g, ec.b, 0.34f, 0.55f, true);
        }
        fx.update(dt);
        renderFrame();
        handleScreenshot();
    }

    /** Performs the ritual with the selected card and returns to the school. */
    private void confirm() {
        if (selected < 0 || selected >= cardCount()) return;
        ElementDef def = game.data.elements.get(selected);
        if (!Teaching.chooseElement(game.run, game.data, def.id)) return;
        game.run.save();
        game.audio.play("orb_power", 0.75f, 1.1f);
        float[] r = cardRect(selected);
        burst(r[0] + r[2] * 0.5f, r[1] + r[3] * 0.55f, Colors.hex(def.color), 26);
        burst(r[0] + r[2] * 0.5f, r[1] + r[3] * 0.55f, Colors.hex(def.glow), 14);
        leave(true);
    }

    private void burst(float x, float y, Color c, int count) {
        for (int i = 0; i < count; i++) {
            fx.ambient(x, y, rand(-46f, 46f), rand(-30f, 50f), rand(0.4f, 0.9f), c.r, c.g, c.b, 0.9f, 0.3f, true);
        }
    }

    private void leave(boolean chosen) {
        if (left) return;
        left = true;
        if (!chosen) game.run.save();
        game.switchScreen(new InteriorScreen(game, options, returnScene, returnX, returnY));
    }

    private float rand(float min, float max) {
        return min + rng.nextFloat() * (max - min);
    }

    // =========================================================================
    // Rendering
    // =========================================================================

    private void renderFrame() {
        float cx = cx();
        ScreenUtils.clear(0.03f, 0.026f, 0.044f, 1f);
        cam.position.set(viewWidth * 0.5f, VIEW_H * 0.5f, 0f);
        cam.update();
        batch.setProjectionMatrix(cam.combined);
        batch.begin();

        // backdrop: four soft glows, one per element, behind the cards
        float pulse = 0.5f + 0.5f * MathUtils.sin(wallTime * 1.8f);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        for (int i = 0; i < cardCount(); i++) {
            ElementDef def = game.data.elements.get(i);
            Color ec = Colors.hex(def.color);
            float[] r = cardRect(i);
            float gx = r[0] + r[2] * 0.5f, gy = r[1] + r[3] * 0.55f;
            boolean sel = i == selected;
            batch.setColor(ec.r, ec.g, ec.b, (sel ? 0.2f : 0.09f) + 0.03f * MathUtils.sin(wallTime * 2f + i));
            batch.draw(game.art.glow, gx - 130f, gy - 130f, 260f, 260f);
        }
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        batch.setColor(1f, 1f, 1f, 0.6f);
        batch.draw(game.art.vignette, cx - viewWidth * 0.5f, 0f, viewWidth, VIEW_H);
        batch.setColor(Color.WHITE);

        ctext(batch, game.fonts.title, game.loc.t("ritual.title"), cx, 337f, tmp.set(1f, 0.86f, 0.56f, 1f), true);
        ctext(batch, game.fonts.small, game.loc.t("ritual.subtitle"), cx, 311f, tmp.set(0.82f, 0.78f, 0.84f, 0.92f), false);

        for (int i = 0; i < cardCount(); i++) drawCard(i);

        // confirm button + rule reminder
        float[] cr = confirmRect();
        boolean can = selected >= 0;
        Draw.rect(batch, game.art.white, cr[0], cr[1], cr[2], cr[3],
                tmp.set(0.09f, 0.075f, 0.115f, 0.94f * (can ? (hoverConfirm ? 1f : 0.9f) : 0.75f)));
        Color border = !can ? tmp.set(0.45f, 0.42f, 0.46f, 0.38f)
                : (hoverConfirm ? tmp.set(1f, 0.88f, 0.56f, 1f) : tmp.set(1f, 0.84f, 0.5f, 0.8f));
        Draw.frame(batch, game.art.white, cr[0], cr[1], cr[2], cr[3], 1f, border);
        if (hoverConfirm) Draw.rect(batch, game.art.white, cr[0] + 4f, cr[1] + cr[3] - 5f, cr[2] - 8f, 1f, tmp.set(1f, 0.9f, 0.66f, 0.35f));
        ctext(batch, game.fonts.body, game.loc.t("ritual.confirm"), cr[0] + cr[2] * 0.5f, cr[1] + cr[3] - 8f,
                can ? tmp.set(1f, 0.94f, 0.8f, 1f) : tmp.set(0.58f, 0.55f, 0.58f, 0.85f), can && hoverConfirm);
        ctext(batch, game.fonts.tiny, game.loc.t("ritual.hint"), cx, 26f, tmp.set(0.66f, 0.62f, 0.66f, 0.92f), true);

        drawButton(BACK_X, BACK_Y, BACK_W, BACK_H, "< " + game.loc.t("forge.back"), hoverBack, 0, true, false);

        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        fx.drawAdditive(batch);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);

        drawCursor();
        batch.end();
    }

    private void drawCard(int i) {
        ElementDef def = game.data.elements.get(i);
        float[] r = cardRect(i);
        float x = r[0], y = r[1], w = r[2], h = r[3], top = y + h;
        boolean sel = i == selected;
        boolean hov = i == hoverCard;
        Color ec = Colors.hex(def.color);
        Color glow = Colors.hex(def.glow);
        Draw.rect(batch, game.art.white, x, y, w, h, sel ? tmp.set(0.15f, 0.115f, 0.135f, 0.97f)
                : tmp.set(0.065f, 0.054f, 0.084f, hov ? 0.95f : 0.86f));
        Draw.frame(batch, game.art.white, x, y, w, h, 1f, sel ? tmp.set(1f, 0.84f, 0.5f, 0.92f)
                : (hov ? tmp.set(ec.r, ec.g, ec.b, 0.85f) : tmp.set(ec.r * 0.7f, ec.g * 0.7f, ec.b * 0.7f, 0.42f)));
        if (sel) Draw.rect(batch, game.art.white, x + 6f, top - 5f, w - 12f, 1f, tmp.set(1f, 0.9f, 0.68f, 0.4f));

        float cxp = x + w * 0.5f;
        // big orb with a pulsing halo in the element colour
        float oy = top - 74f;
        float pulse = 0.5f + 0.5f * MathUtils.sin(wallTime * 2.6f + i * 1.4f);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        batch.setColor(ec.r, ec.g, ec.b, 0.34f + 0.16f * pulse + (sel ? 0.12f : 0f));
        batch.draw(game.art.glow, cxp - 38f, oy - 38f, 76f, 76f);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        batch.setColor(Color.WHITE);
        int frame = (int) (wallTime * 6f);
        float bob = MathUtils.sin(wallTime * 1.9f + i) * 1.6f;
        batch.draw(game.art.orbRegion(def.id, frame), Math.round(cxp - 24f), Math.round(oy - 24f + bob), 48f, 48f);

        // name + effect tag
        ctext(batch, game.fonts.body, game.loc.t("element." + def.id), cxp, top - 102f,
                sel ? tmp.set(1f, 0.95f, 0.82f, 1f) : tmp.set(0.94f, 0.9f, 0.84f, 0.96f), true);
        ctext(batch, game.fonts.tiny, game.loc.t("ritual." + def.id + ".tag"), cxp, top - 119f,
                tmp.set(glow.r, glow.g, glow.b, 0.95f), false);
        // effect description, wrapped and centred (two lines are enough for every element)
        wrapList(game.fonts.tiny, game.loc.t("ritual." + def.id + ".desc"), w - 14f);
        float ty = top - 133f;
        for (int li = 0; li < Math.min(2, wrapTmp.size()); li++) {
            ctext(batch, game.fonts.tiny, wrapTmp.get(li), cxp, ty, tmp.set(0.82f, 0.78f, 0.8f, 0.94f), false);
            ty -= 11.5f;
        }
        // gift anchored to the card bottom: the first spell the ritual awakens
        String bolt = Teaching.boltSpell(game.data, def.id);
        String gift = game.loc.t("ritual.gift") + " " + (bolt != null ? game.loc.t(game.data.spell(bolt).nameKey) : "—");
        wrapList(game.fonts.tiny, gift, w - 14f);
        int gl = Math.min(2, wrapTmp.size());
        float gy = y + 22f + (gl - 1) * 11f;
        for (int li = 0; li < gl; li++) {
            ctext(batch, game.fonts.tiny, wrapTmp.get(li), cxp, gy, tmp.set(1f, 0.9f, 0.68f, 0.95f), false);
            gy -= 11f;
        }
        if (sel) bracket(x - 3f, y - 3f, x + w + 3f, top + 3f);
    }

    private void drawButton(float x, float y, float w, float h, String label, boolean hover, int style, boolean enabled, boolean lit) {
        Draw.rect(batch, game.art.white, x, y, w, h, tmp.set(0.09f, 0.075f, 0.115f, 0.94f * (enabled ? (hover ? 1f : 0.9f) : 0.78f)));
        Color border = !enabled ? tmp.set(0.45f, 0.42f, 0.46f, 0.38f) : (hover ? tmp.set(1f, 0.86f, 0.52f, 0.95f) : tmp.set(0.8f, 0.72f, 0.62f, 0.48f));
        Draw.frame(batch, game.art.white, x, y, w, h, 1f, border);
        if (hover && enabled) Draw.rect(batch, game.art.white, x + 3f, y + h - 5f, w - 6f, 1f, tmp.set(1f, 0.9f, 0.66f, 0.35f));
        ctext(batch, game.fonts.small, label, x + w * 0.5f, y + h - 7f,
                enabled ? tmp.set(1f, 0.93f, 0.78f, 1f) : tmp.set(0.58f, 0.55f, 0.58f, 0.85f), lit);
    }

    private void bracket(float x0, float y0, float x1, float y1) {
        float pulse = 0.8f + 0.2f * MathUtils.sin(wallTime * 5f);
        for (int pass = 0; pass < 2; pass++) {
            float t = pass == 0 ? 4f : 2f;
            float arm = pass == 0 ? 9f : 7f;
            float pad = pass == 0 ? 1f : 0f;
            Color c = pass == 0 ? tmp.set(0.04f, 0.03f, 0.055f, 0.8f) : tmp.set(1f, 0.84f, 0.5f, 0.75f + 0.25f * pulse);
            Draw.rect(batch, game.art.white, x0 - pad, y1 - arm - pad, t, arm + pad * 2f, c);
            Draw.rect(batch, game.art.white, x0 - pad, y1 - t + 1f - pad, arm + pad * 2f, t, c);
            Draw.rect(batch, game.art.white, x1 - arm + 1f - pad, y1 - t + 1f - pad, arm + pad * 2f, t, c);
            Draw.rect(batch, game.art.white, x1 - t + 1f - pad, y1 - arm - pad, t, arm + pad * 2f, c);
            Draw.rect(batch, game.art.white, x0 - pad, y0 - pad, t, arm + pad * 2f, c);
            Draw.rect(batch, game.art.white, x0 - pad, y0 - pad, arm + pad * 2f, t, c);
            Draw.rect(batch, game.art.white, x1 - t + 1f - pad, y0 - pad, t, arm + pad * 2f, c);
            Draw.rect(batch, game.art.white, x1 - arm + 1f - pad, y0 - pad, arm + pad * 2f, t, c);
        }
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

    // ---- custom pixel cursor -------------------------------------------------------------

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

    private void drawCursor() {
        int tx = Math.round(mouseX);
        int ty = Math.round(mouseY);
        boolean active = hoverBack || hoverCard >= 0 || hoverConfirm;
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
