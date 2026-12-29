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
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.ScreenUtils;
import com.learnmagic.core.LaunchOptions;
import com.learnmagic.core.LearnMagicGame;
import com.learnmagic.core.RunState;
import com.learnmagic.gameplay.CoreTree;
import com.learnmagic.gameplay.Items;
import com.learnmagic.gameplay.PlayerMods;
import com.learnmagic.gameplay.RuneTree;
import com.learnmagic.gameplay.TreeDef;
import com.learnmagic.gameplay.WeaponTree;
import com.learnmagic.gfx.Colors;
import com.learnmagic.gfx.Draw;
import com.learnmagic.gfx.Fx;
import com.learnmagic.gfx.PixelText;
import com.learnmagic.gfx.PixelViewport;
import com.learnmagic.interior.InteriorScreen;
import com.learnmagic.tree.TreeIcons;

import java.util.ArrayList;

/**
 * Marta's shop: two tabs ("Товары" — consumables, "Снаряжение" — weapons and armour pieces)
 * shown as a two-column grid of cards. Prices are paid in orbs of the hero's own element and
 * the goods go straight into the small bag (see {@link Items}); everything is saved at once.
 */
public final class ShopScreen extends ScreenAdapter {
    private static final int VIEW_W = 640, VIEW_H = 360;
    private static final float BACK_X = 12f, BACK_Y = 326f, BACK_W = 100f, BACK_H = 24f;
    private static final float TAB_X = 12f, TAB_Y = 302f, TAB_W = 86f, TAB_H = 22f, TAB_GAP = 4f;
    private static final float GRID_TOP = 278f, CARD_H = 57f, CARD_STEP = 61f, COL_GAP = 10f;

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
    private final ArrayList<String> wrapTmp = new ArrayList<>();
    private final java.util.Random rng = new java.util.Random(0x5A0B);

    private float viewWidth = VIEW_W;
    private float wallTime;
    private float mouseX, mouseY;
    private float forcedMouseX = Float.NaN, forcedMouseY = Float.NaN;
    private boolean prevLmb;
    private boolean hoverBack;
    private int hoverTab = -1;
    private int hoverCard = -1;
    private boolean hoverButton;
    private int shopTab;
    private String statusText;
    private float statusTimer;
    private boolean statusGood;
    private float emberTimer = 0.2f;
    private boolean shopDemoDone;
    private int devClickIdx;
    private boolean shotTaken;
    private boolean cursorHidden;
    private boolean left;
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
        prevLmb = Gdx.input.isButtonPressed(Input.Buttons.LEFT);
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

    private float colW() {
        return (contentW() - COL_GAP) * 0.5f;
    }

    private ArrayList<Items.Def> currentList() {
        return shopTab == 0 ? ShopItems.goods() : ShopItems.gear();
    }

    /** Card rect {x, y, w, h} of entry i (two columns). */
    private float[] cardRect(int i) {
        float w = colW();
        int col = i % 2, row = i / 2;
        float top = GRID_TOP - row * CARD_STEP;
        return new float[]{contentX() + col * (w + COL_GAP), top - CARD_H, w, CARD_H};
    }

    private float[] buttonRect(int i) {
        float[] r = cardRect(i);
        return new float[]{r[0] + r[2] - 58f, r[1] + 5f, 52f, 20f};
    }

    private static boolean inRect(float mx, float my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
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
        hoverTab = -1;
        for (int t = 0; t < 2; t++) {
            if (inRect(mouseX, mouseY, TAB_X + t * (TAB_W + TAB_GAP), TAB_Y, TAB_W, TAB_H)) hoverTab = t;
        }
        hoverCard = -1;
        hoverButton = false;
        ArrayList<Items.Def> list = currentList();
        for (int i = 0; i < list.size(); i++) {
            float[] r = cardRect(i);
            if (inRect(mouseX, mouseY, r[0], r[1], r[2], r[3])) {
                hoverCard = i;
                float[] b = buttonRect(i);
                hoverButton = inRect(mouseX, mouseY, b[0], b[1], b[2], b[3]);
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
            if (hoverTab >= 0) {
                if (hoverTab != shopTab) {
                    shopTab = hoverTab;
                    game.audio.play("ui_switch", 0.4f, 1.08f);
                    updateHover();
                }
                return;
            }
            if (hoverCard >= 0 && hoverButton) {
                ArrayList<Items.Def> list = currentList();
                if (hoverCard < list.size()) buyItem(list.get(hoverCard));
                return;
            }
        }
        if (options.shopDemo && !shopDemoDone && wallTime > 0.7f) {
            shopDemoDone = true;
            // buys one apple and one loaf of bread (the first two goods) to show the bag filling up
            ArrayList<Items.Def> goods = ShopItems.goods();
            for (int i = 0; i < Math.min(2, goods.size()); i++) buyItem(goods.get(i));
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

    private void buyItem(Items.Def d) {
        RunState run = game.run;
        int res = ShopItems.buy(run, d);
        if (res == ShopItems.RESULT_OK) {
            run.save();
            game.audio.play("orb_pickup", 0.55f, 1.05f);
            setStatus(game.loc.f("shop.bought", game.loc.t(d.nameKey)), true);
        } else if (res == ShopItems.RESULT_LIMIT) {
            game.audio.play("ui_switch", 0.35f, 0.6f);
            setStatus(game.loc.t("shop.limit"), false);
        } else if (res == ShopItems.RESULT_FULL) {
            game.audio.play("ui_switch", 0.35f, 0.6f);
            setStatus(game.loc.t("shop.full"), false);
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
        if (left) return;
        left = true;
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
        float x0 = contentX();
        float cw = contentW();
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
        ctext(batch, game.fonts.title, game.loc.t("shop.title"), cx, 346f, tmp.set(1f, 0.86f, 0.56f, 1f), true);
        drawBack();
        drawTabs();
        drawOrbSummary(batch, cx, 298f);

        // grid panel behind the cards
        int rows = (currentList().size() + 1) / 2;
        float panelTop = GRID_TOP + 6f, panelBottom = GRID_TOP - rows * CARD_STEP + 2f;
        Draw.rect(batch, game.art.white, x0 - 8f, panelBottom, cw + 16f, panelTop - panelBottom, tmp.set(0.055f, 0.046f, 0.072f, 0.82f));
        Draw.frame(batch, game.art.white, x0 - 8f, panelBottom, cw + 16f, panelTop - panelBottom, 1f, tmp.set(0.62f, 0.52f, 0.42f, 0.35f));

        ArrayList<Items.Def> list = currentList();
        for (int i = 0; i < list.size(); i++) drawCard(i, list.get(i));

        // status / hint line under the grid
        float lineY = 29f;
        if (statusTimer > 0f && statusText != null) {
            float a = Math.min(1f, statusTimer / 0.4f);
            ctext(batch, game.fonts.small, statusText, cx, lineY,
                    statusGood ? tmp.set(0.8f, 0.93f, 0.62f, a) : tmp.set(0.96f, 0.56f, 0.46f, a), true);
        } else {
            ctext(batch, game.fonts.small, game.loc.t("shop.hint"), cx, lineY, tmp.set(0.78f, 0.74f, 0.76f, 0.9f), true);
        }
        ctext(batch, game.fonts.tiny, game.loc.t("shop.hint.orbs"), cx, 13f, tmp.set(0.62f, 0.58f, 0.64f, 0.9f), true);

        // particles (embers)
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        fx.drawAdditive(batch);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);

        drawCursor(batch);
        batch.end();
    }

    private void drawBack() {
        Draw.rect(batch, game.art.white, BACK_X, BACK_Y, BACK_W, BACK_H, tmp.set(0.09f, 0.075f, 0.115f, hoverBack ? 0.98f : 0.88f));
        Draw.frame(batch, game.art.white, BACK_X, BACK_Y, BACK_W, BACK_H, 1f,
                hoverBack ? tmp.set(1f, 0.84f, 0.5f, 0.85f) : tmp.set(0.8f, 0.72f, 0.62f, 0.45f));
        ctext(batch, game.fonts.small, "< " + game.loc.t("forge.back"), BACK_X + BACK_W * 0.5f, BACK_Y + BACK_H - 7f,
                tmp.set(1f, 0.93f, 0.78f, 1f), false);
    }

    private void drawTabs() {
        String[] keys = {"shop.tab.goods", "shop.tab.gear"};
        for (int t = 0; t < 2; t++) {
            float x = TAB_X + t * (TAB_W + TAB_GAP);
            boolean active = t == shopTab;
            boolean hov = hoverTab == t;
            Draw.rect(batch, game.art.white, x, TAB_Y, TAB_W, TAB_H, active ? tmp.set(0.17f, 0.125f, 0.14f, 0.96f)
                    : tmp.set(0.075f, 0.062f, 0.09f, hov ? 0.95f : 0.82f));
            Draw.frame(batch, game.art.white, x, TAB_Y, TAB_W, TAB_H, 1f, active ? tmp.set(1f, 0.82f, 0.46f, 0.9f)
                    : (hov ? tmp.set(0.82f, 0.74f, 0.6f, 0.6f) : tmp.set(0.5f, 0.44f, 0.42f, 0.3f)));
            Color tc = active ? tmp.set(1f, 0.94f, 0.78f, 1f) : (hov ? tmp.set(0.86f, 0.8f, 0.72f, 0.95f) : tmp.set(0.62f, 0.58f, 0.62f, 0.9f));
            ctext(batch, game.fonts.small, game.loc.t(keys[t]), x + TAB_W * 0.5f, TAB_Y + TAB_H - 6f, tc, false);
        }
    }

    /** Orb wallet row: in-game orb sprites with element names and counts (the hero's own element is highlighted). */
    private void drawOrbSummary(SpriteBatch batch, float cx, float y) {
        RunState run = game.run;
        int n = 5 + (run.darkOrbs > 0 ? 1 : 0);
        String[] parts = new String[n];
        int[] kinds = new int[n];
        for (int i = 0; i < 4; i++) {
            String id = i < game.data.elements.size() ? game.data.elements.get(i).id : "fire";
            parts[i] = game.loc.t("element." + id) + " ×" + run.elementOrbs[i];
            kinds[i] = i;
        }
        parts[4] = game.loc.t("orb.power") + " ×" + run.powerOrbs;
        kinds[4] = TreeDef.POWER_SLOT;
        if (n > 5) {
            parts[5] = game.loc.t("orb.dark") + " ×" + run.darkOrbs;
            kinds[5] = 5;
        }
        float gap = 14f, dot = 11f, inner = 4f;
        float total = 0f;
        for (int i = 0; i < n; i++) {
            layout.setText(game.fonts.small, parts[i]);
            total += dot + inner + layout.width;
            if (i < n - 1) total += gap;
        }
        float x = Math.round(cx - total * 0.5f);
        int frame = (int) (wallTime * 6f);
        for (int i = 0; i < n; i++) {
            String sprite = kinds[i] == TreeDef.POWER_SLOT ? "power" : (kinds[i] == 5 ? "dark" : game.data.elements.get(kinds[i]).id);
            batch.setColor(1f, 1f, 1f, kinds[i] == 5 ? 0.92f : 1f);
            batch.draw(game.art.orbRegion(sprite, frame), x, y - 10f, dot, dot);
            batch.setColor(Color.WHITE);
            boolean own = kinds[i] < 4 && run.isOwnElement(game.data.elements.get(kinds[i]).id);
            text(batch, game.fonts.small, parts[i], x + dot + inner, y,
                    own ? tmp.set(1f, 0.93f, 0.72f, 1f) : (kinds[i] == 5 ? tmp.set(0.9f, 0.8f, 0.98f, 0.96f) : tmp.set(0.92f, 0.88f, 0.82f, 0.95f)), true);
            if (own) Draw.rect(batch, game.art.white, x + 1f, y - 13f, dot - 2f, 1f, tmp.set(1f, 0.84f, 0.5f, 0.8f));
            layout.setText(game.fonts.small, parts[i]);
            x += dot + inner + layout.width + gap;
        }
    }

    /** One short line of an item's bonuses, e.g. "Урон +6% · Каст +5%". */
    private String statsText(Items.Def d) {
        if (d.consumable()) return game.loc.t("item." + d.id + ".gain");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < d.stats.length && i < d.values.length; i++) {
            String sid = d.stats[i];
            float v = d.values[i];
            long n = Math.round(v);
            String val;
            int ci = CoreTree.statIndex(sid);
            boolean flat = ci >= 0 && CoreTree.STAT_FLAT[ci];
            if (CoreTree.ST_MANA.equals(sid) || WeaponTree.ST_CAST_ECO.equals(sid)) {
                val = "-" + Math.abs(n) + "%";
            } else if (flat || WeaponTree.ST_PIERCE.equals(sid)) {
                val = (n >= 0 ? "+" : "-") + Math.abs(n);
            } else {
                val = (n >= 0 ? "+" : "-") + Math.abs(n) + "%";
            }
            if (sb.length() > 0) sb.append(" · ");
            // short, unambiguous labels for the card line (the totals sheet uses the longer tree labels)
            String label = game.loc.t("tree.short." + sid);
            if (WeaponTree.ST_PROJ_SPEED.equals(sid)) label = game.loc.t("shop.stat.projSpeed");
            else if (PlayerMods.ST_PACE.equals(sid)) label = game.loc.t("shop.stat.pace");
            sb.append(label).append(' ').append(val);
        }
        return sb.toString();
    }

    private void drawCard(int index, Items.Def d) {
        float[] r = cardRect(index);
        float x = r[0], y = r[1], w = r[2], h = r[3], top = y + h;
        RunState run = game.run;
        boolean hov = hoverCard == index;
        int stock = ShopItems.stock(run, d);
        boolean soldOut = stock <= 0;
        boolean afford = ShopItems.canAfford(run, d);

        Draw.rect(batch, game.art.white, x, y, w, h, hov ? tmp.set(0.105f, 0.085f, 0.12f, 0.95f) : tmp.set(0.075f, 0.062f, 0.095f, 0.88f));
        Draw.frame(batch, game.art.white, x, y, w, h, 1f, hov ? tmp.set(0.95f, 0.78f, 0.5f, 0.62f) : tmp.set(0.55f, 0.47f, 0.42f, 0.26f));

        // icon box
        float bx = x + 7f, by = y + (h - 36f) * 0.5f;
        Draw.rect(batch, game.art.white, bx, by, 36f, 36f, tmp.set(0.04f, 0.034f, 0.055f, 0.92f));
        Draw.frame(batch, game.art.white, bx, by, 36f, 36f, 1f, tmp.set(0.6f, 0.5f, 0.42f, 0.3f));
        Color tint = Colors.hex(d.tintHex);
        if (soldOut && d.consumable()) tint = tmp.set(tint.r * 0.62f, tint.g * 0.62f, tint.b * 0.62f, 0.9f);
        TreeIcons.drawScaled(batch, game.art.white, d.icon, bx + 7f, by + 7f, 2f, tint,
                tmp2.set(Math.min(1f, tint.r * 1.2f + 0.12f), Math.min(1f, tint.g * 1.2f + 0.12f), Math.min(1f, tint.b * 1.2f + 0.12f), 1f));

        // top row: name on the left, price (orb sprite + ×N) right-aligned; the button sits in the
        // bottom-right corner, so nothing can collide with the bonuses underneath the name
        float tx = x + 48f, right = x + w - 10f;
        String priceStr = "×" + d.price;
        layout.setText(game.fonts.small, priceStr);
        float px0 = right - 15f - layout.width - 16f;
        // the name drops to the small type on narrow windows instead of running into the price
        String nameStr = game.loc.t(d.nameKey);
        layout.setText(game.fonts.small, nameStr);
        boolean nameFits = layout.width <= px0 - 6f - tx;
        text(batch, nameFits ? game.fonts.small : game.fonts.tiny, nameStr, tx, nameFits ? top - 6f : top - 8f,
                tmp.set(1f, 0.93f, 0.82f, 1f), true);
        int frame = (int) (wallTime * 6f);
        String ownSprite = game.data.elements.get(TreeDef.ownIndex(run)).id;
        batch.setColor(1f, 1f, 1f, afford || soldOut ? 1f : 0.7f);
        batch.draw(game.art.orbRegion(ownSprite, frame), px0, top - 17f, 12f, 12f);
        batch.setColor(Color.WHITE);
        text(batch, game.fonts.small, priceStr, px0 + 15f, top - 6f,
                soldOut ? tmp.set(0.6f, 0.57f, 0.58f, 0.9f) : (afford ? tmp.set(1f, 0.93f, 0.78f, 1f) : tmp.set(0.96f, 0.56f, 0.46f, 0.96f)), true);

        // bonuses: one line across the card when it fits, otherwise two lines that stop before the button
        float[] br = buttonRect(index);
        String stats = statsText(d);
        layout.setText(game.fonts.tiny, stats);
        if (layout.width <= right - tx) {
            text(batch, game.fonts.tiny, stats, tx, top - 23f, tmp.set(0.84f, 0.8f, 0.74f, 0.94f), false);
        } else {
            wrapLines(game.fonts.tiny, stats, br[0] - 6f - tx);
            float ly = top - 23f;
            int lines = Math.min(2, wrapTmp.size());
            for (int i = 0; i < lines; i++) {
                text(batch, game.fonts.tiny, wrapTmp.get(i), tx, ly, tmp.set(0.84f, 0.8f, 0.74f, 0.94f), false);
                ly -= 11f;
            }
        }
        if (d.consumable()) {
            String leftStr = game.loc.f("shop.left", stock);
            text(batch, game.fonts.tiny, leftStr, tx, top - 36f, soldOut ? tmp.set(0.62f, 0.58f, 0.6f, 0.9f) : tmp.set(0.68f, 0.64f, 0.6f, 0.92f), false);
        }

        // buy button (bottom-right corner of the card)
        boolean canClick = !soldOut;
        boolean bHov = hov && hoverButton && canClick;
        Draw.rect(batch, game.art.white, br[0], br[1], br[2], br[3], tmp.set(0.09f, 0.075f, 0.115f, canClick ? (bHov ? 1f : 0.92f) : 0.7f));
        Draw.frame(batch, game.art.white, br[0], br[1], br[2], br[3], 1f,
                !canClick ? tmp.set(0.45f, 0.42f, 0.46f, 0.38f) : (bHov ? tmp.set(1f, 0.86f, 0.52f, 0.95f) : tmp.set(1f, 0.82f, 0.46f, 0.7f)));
        ctext(batch, game.fonts.tiny, game.loc.t(soldOut ? "shop.owned" : "shop.buy"), br[0] + br[2] * 0.5f, br[1] + br[3] - 6f,
                canClick ? tmp.set(1f, 0.93f, 0.78f, 1f) : tmp.set(0.6f, 0.57f, 0.58f, 0.85f), bHov);
    }

    // ---- text helpers ---------------------------------------------------------------------

    private void wrapLines(BitmapFont font, String s, float maxW) {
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
        PixelText.draw(batch, layout, font, s, x, y, color, shadow);
    }

    private void ctext(SpriteBatch batch, BitmapFont font, String s, float centerX, float y, Color color, boolean shadow) {
        PixelText.centered(batch, layout, font, s, centerX, y, color, shadow);
    }

    // ---- custom pixel cursor (the same arrow as everywhere else) --------------------------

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
        int tx = Math.round(mouseX), ty = Math.round(mouseY);
        boolean active = !cursorHidden && (hoverBack || hoverTab >= 0 || (hoverCard >= 0 && hoverButton && ShopItems.stock(game.run, currentList().get(hoverCard)) > 0));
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

    // ---- window / cursor / screenshot helpers ------------------------------------------------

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

    private int[] bestCleanWindowedSize(Graphics.DisplayMode mode) {
        int mw = mode.width, mh = mode.height;
        for (int k = 4; k >= 1; k--) {
            int w = 640 * k, h = 360 * k;
            if (w <= mw - 80 && h <= mh - 120) return new int[]{w, h};
        }
        return new int[]{1280, 720};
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
