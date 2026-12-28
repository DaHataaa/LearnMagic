package com.learnmagic.tree;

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
import com.learnmagic.gameplay.PlayerMods;
import com.learnmagic.gameplay.RuneTree;
import com.learnmagic.gameplay.SigilData;
import com.learnmagic.gameplay.SigilForms;
import com.learnmagic.gameplay.TreeDef;
import com.learnmagic.gameplay.WeaponTree;
import com.learnmagic.gfx.Colors;
import com.learnmagic.gfx.Draw;
import com.learnmagic.gfx.Fx;
import com.learnmagic.gfx.PixelViewport;
import com.learnmagic.interior.InteriorMap;
import com.learnmagic.interior.InteriorScreen;
import com.learnmagic.town.TownScreen;

import java.util.ArrayList;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/**
 * Progression tree screen with three live tabs: "Ядро" (Core Tree), "Оружие"
 * (Weapon Tree) and "Руны" (Rune Tree). One generic screen renders every
 * {@link TreeDef}: branches of tiered
 * medallions grow from the free root; the right panel persistently shows the
 * wallet and either the totals sheet or the details of the hovered/selected
 * node with its action button.
 *
 * Interactions: hovering a node previews it in the panel; clicking an
 * affordable node buys the next level right away (the panel button does the
 * same for the focused node); core-tree sockets list the free sigils to place
 * and a placed sigil can be taken out freely. Clicking the root or the empty
 * tree area returns the panel to the totals sheet, which also offers a safe
 * two-click reset of the tree with a full orb refund.
 */
public final class TreeScreen extends ScreenAdapter {
    private static final int VIEW_W = 640;
    private static final int VIEW_H = 360;
    private static final int BRANCHES = 3;

    private static final float PANEL_W = 204f, PANEL_Y = 12f, PANEL_H = 336f;
    private static final float BACK_X = 12f, BACK_Y = 326f, BACK_W = 88f, BACK_H = 24f;
    private static final float TAB_X = 108f, TAB_Y = 326f, TAB_W = 72f, TAB_H = 24f, TAB_STEP = 76f;
    private static final float NODE_R = 17f, ROOT_R = 19f;
    private static final float ROOT_Y = 54f, TIER_STEP = 56f;
    private static final float BTN_Y = 16f, BTN_H = 26f;
    private static final float SIGIL_LIST_TOP = 196f, SIGIL_ROW_STEP = 29f, SIGIL_ROW_H = 26f;

    private static final Color GOLD_HI = Colors.hex("#ffe6a0");
    private static final Color CREAM = Colors.hex("#f1e6d2");
    private static final Color RIM_LOCKED = Colors.hex("#4a4048");
    private static final Color POWER_ORB = Colors.hex("#a98cff");
    private static final Color[] GRADE_COL = {
            Colors.hex("#d0705c"), Colors.hex("#b79a7c"), Colors.hex("#d9b56a"), Colors.hex("#f0c05a"), Colors.hex("#ffe6a0")
    };

    // panel action kinds
    private static final int PA_NONE = 0, PA_BUY = 1, PA_MAX = 2, PA_LOCKED = 3, PA_NO_ORBS = 4, PA_UNSOCKET = 5;

    private final LearnMagicGame game;
    private final LaunchOptions options;
    /** Where "Back" returns to: null/"town" = town square, otherwise an interior room id. */
    private final String returnScene;
    private final float returnX, returnY;
    private final OrthographicCamera cam = new OrthographicCamera(VIEW_W, VIEW_H);
    private final PixelViewport viewport;
    private final SpriteBatch batch;
    private final Fx fx;
    private final GlyphLayout layout = new GlyphLayout();
    private final Color tmp = new Color();
    private final Color tmp2 = new Color();
    // dedicated scratch colours so colours never alias each other inside one draw call
    private final Color ca = new Color(), cb = new Color(), cc = new Color(), cd = new Color(), ce = new Color(), cf = new Color();
    private final Color[] branchColors = {new Color(), new Color(), new Color()};
    private final ArrayList<String> wrapTmp = new ArrayList<>();
    private final Random rng = new Random(0xC0AE);

    // active tree
    private int activeTab;
    private TreeDef.Def def;
    private TreeMap<String, Integer> levels = new TreeMap<>();

    private float viewWidth = VIEW_W;
    private float wallTime;
    private float mouseX, mouseY;
    private float forcedMouseX = Float.NaN, forcedMouseY = Float.NaN;
    private boolean prevLmb;

    private boolean hoverBack;
    private int hoverTab = -1;
    private String hoverNodeId;
    private boolean hoverButton;
    private boolean hoverPanel;
    private int hoverSigil = -1;
    private String selectedId;
    private boolean hoverReset;
    private float resetArmedTimer;
    private int resetArmedTab = -1;

    private String toastText;
    private float toastTimer;
    private boolean toastGood;
    private float emberTimer = 0.25f;

    private int devClickIdx;
    private boolean shotTaken;
    private boolean cursorHidden;
    private int windowedWidth = 1280, windowedHeight = 720;

    public TreeScreen(LearnMagicGame game, LaunchOptions options, String returnScene, float returnX, float returnY) {
        this.game = game;
        this.options = options;
        this.returnScene = returnScene;
        this.returnX = returnX;
        this.returnY = returnY;
        this.viewport = new PixelViewport(VIEW_H, cam);
        this.batch = new SpriteBatch();
        this.fx = new Fx(game.art, game.fonts);
        setTree(0);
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

    /** Switches the visible tree (0 = core, 1 = weapons, 2 = runes) and resets per-tree selection. */
    private void setTree(int tab) {
        activeTab = tab;
        def = tab == 0 ? CoreTree.DEF : (tab == 1 ? WeaponTree.DEF : RuneTree.DEF);
        levels = tab == 0 ? game.run.coreLevels : (tab == 1 ? game.run.weaponLevels : game.run.runeLevels);
        if (levels == null) levels = new TreeMap<>();
        for (int i = 0; i < BRANCHES; i++) branchColors[i].set(Colors.hex(def.branchColors[i]));
        selectedId = null;
        hoverNodeId = null;
        hoverTab = -1;
        hoverButton = false;
        hoverSigil = -1;
        hoverReset = false;
        resetArmedTimer = 0f;
        resetArmedTab = -1;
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
    // Layout helpers (logical pixels, y up)
    // =========================================================================

    private float panelX() {
        return viewWidth - PANEL_W - 12f;
    }

    private float treeLeft() {
        return 12f;
    }

    private float treeRight() {
        return panelX() - 8f;
    }

    private float treeCx() {
        return (treeLeft() + treeRight()) * 0.5f;
    }

    private float colStep() {
        return Math.min(150f, (treeRight() - treeLeft() - 84f) * 0.5f);
    }

    private float nodeX(TreeDef.Node n) {
        return treeCx() + (n.branch - 1) * colStep();
    }

    private float nodeY(TreeDef.Node n) {
        return ROOT_Y + n.tier * TIER_STEP;
    }

    private float parentX(TreeDef.Node n) {
        TreeDef.Node p = def.node(n.parent);
        return p == null ? treeCx() : nodeX(p);
    }

    private float parentY(TreeDef.Node n) {
        TreeDef.Node p = def.node(n.parent);
        return p == null ? ROOT_Y : nodeY(p);
    }

    private float btnX() {
        return panelX() + 10f;
    }

    private float btnW() {
        return PANEL_W - 20f;
    }

    private float[] sigilRowRect(int i) {
        float top = SIGIL_LIST_TOP - i * SIGIL_ROW_STEP;
        return new float[]{panelX() + 10f, top - SIGIL_ROW_H, PANEL_W - 20f, SIGIL_ROW_H};
    }

    private static boolean inRect(float mx, float my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    // =========================================================================
    // Logic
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

    /** Node id under logical point (mx, my): a real node id, {@link TreeDef#ROOT} or null. */
    private String nodeAt(float mx, float my) {
        float dx = mx - treeCx(), dy = my - ROOT_Y;
        if (dx * dx + dy * dy <= (ROOT_R + 4f) * (ROOT_R + 4f)) return TreeDef.ROOT;
        for (TreeDef.Node n : def.nodes) {
            float nx = nodeX(n), ny = nodeY(n);
            float ddx = mx - nx, ddy = my - ny;
            if (ddx * ddx + ddy * ddy <= (NODE_R + 4f) * (NODE_R + 4f)) return n.id;
        }
        return null;
    }

    /** Node whose details the panel shows: hovered node first, then the selected one. Root -> null. */
    private TreeDef.Node focusedNode() {
        if (hoverNodeId != null && !TreeDef.ROOT.equals(hoverNodeId)) return def.node(hoverNodeId);
        if (selectedId != null && !TreeDef.ROOT.equals(selectedId)) return def.node(selectedId);
        return null;
    }

    private boolean rootFocused() {
        return TreeDef.ROOT.equals(hoverNodeId) || (hoverNodeId == null && TreeDef.ROOT.equals(selectedId));
    }

    /** What the panel's bottom button does for this node. */
    private int panelAction(TreeDef.Node n) {
        if (n == null) return PA_NONE;
        RunState run = game.run;
        if (n.socket && TreeDef.level(levels, n.id) >= 1) {
            return CoreTree.socketed(run, n.id) != null ? PA_UNSOCKET : PA_NONE;
        }
        switch (TreeDef.canBuy(run, levels, n)) {
            case TreeDef.RESULT_OK:
                return PA_BUY;
            case TreeDef.RESULT_MAXED:
                return PA_MAX;
            case TreeDef.RESULT_LOCKED:
                return PA_LOCKED;
            default:
                return PA_NO_ORBS;
        }
    }

    private void updateHover() {
        hoverBack = inRect(mouseX, mouseY, BACK_X, BACK_Y, BACK_W, BACK_H);
        hoverTab = -1;
        for (int i = 0; i < BRANCHES; i++) {
            if (inRect(mouseX, mouseY, TAB_X + i * TAB_STEP, TAB_Y, TAB_W, TAB_H)) hoverTab = i;
        }
        hoverNodeId = (hoverTab < 0 && !hoverBack) ? nodeAt(mouseX, mouseY) : null;
        float px = panelX();
        hoverPanel = mouseX >= px && mouseX <= px + PANEL_W && mouseY >= PANEL_Y && mouseY <= PANEL_Y + PANEL_H;
        hoverButton = false;
        hoverSigil = -1;
        hoverReset = false;
        if (hoverNodeId == null && hoverPanel) {
            TreeDef.Node n = focusedNode();
            if (n == null) {
                int[] spent = treeSpent();
                hoverReset = spent[0] + spent[1] > 0 && inRect(mouseX, mouseY, panelX() + 20f, 14f, PANEL_W - 40f, 30f);
            }
            if (n != null) {
                int act = panelAction(n);
                if (act != PA_NONE && inRect(mouseX, mouseY, btnX(), BTN_Y, btnW(), BTN_H)) hoverButton = true;
                if (!hoverButton && n.socket && TreeDef.level(levels, n.id) >= 1 && CoreTree.socketed(game.run, n.id) == null) {
                    ArrayList<SigilData> free = CoreTree.freeSigils(game.run);
                    for (int i = 0; i < Math.min(3, free.size()); i++) {
                        float[] r = sigilRowRect(i);
                        if (inRect(mouseX, mouseY, r[0], r[1], r[2], r[3])) {
                            hoverSigil = i;
                            break;
                        }
                    }
                }
            }
        }
    }

    private boolean cursorActive() {
        if (hoverBack || hoverTab >= 0 || hoverNodeId != null || hoverSigil >= 0 || hoverReset) return true;
        if (hoverButton) {
            int act = panelAction(focusedNode());
            return act == PA_BUY || act == PA_UNSOCKET;
        }
        return false;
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
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE) || Gdx.input.isKeyJustPressed(Input.Keys.T)) {
            leave();
            return;
        }
        if (clicked && handleClick()) return;

        if (toastTimer > 0f) toastTimer -= dt;
        if (resetArmedTimer > 0f) {
            resetArmedTimer -= dt;
            if (resetArmedTimer <= 0f) resetArmedTab = -1;
        }

        // drifting embers over the tree
        emberTimer -= dt;
        while (emberTimer <= 0f) {
            emberTimer += 0.16f + rng.nextFloat() * 0.2f;
            fx.ambient(rand(treeLeft() + 8f, treeRight() - 8f), rand(24f, 300f), rand(-4f, 4f), rand(6f, 16f),
                    rand(1.4f, 2.4f), 2f, 1f, rand(0.55f, 0.8f), 0.3f, 0.42f, true);
        }
        fx.update(dt);

        renderFrame();
        handleScreenshot();
    }

    private float rand(float min, float max) {
        return min + rng.nextFloat() * (max - min);
    }

    /** Returns true when the screen was left (the caller must stop touching this instance). */
    private boolean handleClick() {
        if (hoverBack) {
            game.audio.play("ui_switch", 0.5f, 0.95f);
            leave();
            return true;
        }
        if (hoverTab >= 0) {
            if (hoverTab != activeTab) {
                game.audio.play("ui_switch", 0.4f, 1.08f);
                setTree(hoverTab);
                toastTimer = 0f;
                updateHover();
            } else {
                game.audio.play("ui_switch", 0.25f, 1.0f);
            }
            return false;
        }
        if (hoverNodeId != null) {
            clickNode(hoverNodeId);
            return false;
        }
        if (hoverButton) {
            doPanelAction(focusedNode());
            return false;
        }
        if (hoverSigil >= 0) {
            TreeDef.Node n = focusedNode();
            ArrayList<SigilData> free = CoreTree.freeSigils(game.run);
            if (n != null && hoverSigil < free.size()) socketSigil(n, free.get(hoverSigil));
            return false;
        }
        if (hoverReset) {
            if (resetArmedTimer > 0f && resetArmedTab == activeTab) {
                resetTree();
            } else {
                resetArmedTimer = 3.2f;
                resetArmedTab = activeTab;
                game.audio.play("ui_switch", 0.35f, 0.62f);
                toast(game.loc.t("tree.reset.confirm"), false);
            }
            return false;
        }
        // click on the empty tree area clears the selection (panel returns to the totals sheet)
        if (mouseX >= treeLeft() && mouseX <= treeRight() && mouseY >= 18f && mouseY <= 306f) {
            if (selectedId != null) game.audio.play("ui_switch", 0.25f, 0.95f);
            selectedId = null;
        }
        return false;
    }

    private void clickNode(String id) {
        if (TreeDef.ROOT.equals(id)) {
            selectedId = TreeDef.ROOT;
            game.audio.play("ui_switch", 0.3f, 1.0f);
            return;
        }
        TreeDef.Node n = def.node(id);
        if (n == null) return;
        selectedId = n.id;
        if (n.socket && TreeDef.level(levels, n.id) >= 1) {
            // already opened: just select it, the panel lists free sigils / the placed sigil
            game.audio.play("ui_switch", 0.3f, 1.05f);
            return;
        }
        buyNode(n);
    }

    private void buyNode(TreeDef.Node n) {
        RunState run = game.run;
        int res = TreeDef.buy(run, levels, n);
        if (res == TreeDef.RESULT_OK) {
            if (n.costPower > 0) game.audio.play("orb_power", 0.65f, 1.0f);
            else game.audio.play("orb_pickup", 0.55f, 1.03f);
            toast(game.loc.f("tree.toast.bought", game.loc.t(n.nameKey), TreeDef.level(levels, n.id)), true);
            burst(nodeX(n), nodeY(n), branchColors[n.branch], 14);
            run.save();
        } else {
            deny(res, n);
        }
    }

    private void deny(int res, TreeDef.Node n) {
        game.audio.play("ui_switch", 0.3f, 0.55f);
        if (res == TreeDef.RESULT_MAXED) toast(game.loc.f("tree.toast.max", game.loc.t(n.nameKey)), false);
        else if (res == TreeDef.RESULT_LOCKED) toast(game.loc.t("tree.toast.locked"), false);
        else toast(game.loc.t("tree.toast.noOrbs"), false);
    }

    private void doPanelAction(TreeDef.Node n) {
        if (n == null) return;
        int act = panelAction(n);
        if (act == PA_BUY) {
            buyNode(n);
        } else if (act == PA_UNSOCKET) {
            SigilData s = CoreTree.unsocket(game.run, n.id);
            if (s != null) {
                game.audio.play("ui_switch", 0.45f, 0.95f);
                toast(game.loc.f("tree.toast.unsocketed", sigilName(s)), true);
                burst(nodeX(n), nodeY(n), branchColors[n.branch], 10);
                game.run.save();
            }
        } else if (act == PA_MAX) {
            deny(TreeDef.RESULT_MAXED, n);
        } else if (act == PA_LOCKED) {
            deny(TreeDef.RESULT_LOCKED, n);
        } else if (act == PA_NO_ORBS) {
            deny(TreeDef.RESULT_NO_ORBS, n);
        }
    }

    private void socketSigil(TreeDef.Node n, SigilData s) {
        if (CoreTree.socket(game.run, n, s)) {
            game.audio.play("orb_power", 0.6f, 1.06f);
            toast(game.loc.f("tree.toast.socketed", sigilName(s)), true);
            burst(nodeX(n), nodeY(n), GRADE_COL[s.grade()], 14);
            game.run.save();
        } else {
            game.audio.play("ui_switch", 0.3f, 0.55f);
            toast(game.loc.t("tree.toast.socketTaken"), false);
        }
    }

    private String sigilName(SigilData s) {
        return game.loc.t("sigil.epithet." + s.epithetId()) + " " + game.loc.t("sigil.form." + s.formId());
    }

    private void toast(String text, boolean good) {
        toastText = text;
        toastGood = good;
        toastTimer = 2.7f;
    }

    private void burst(float x, float y, Color c, int count) {
        for (int i = 0; i < count; i++) {
            fx.ambient(x + rand(-9f, 9f), y + rand(-9f, 9f), rand(-16f, 16f), rand(4f, 28f), rand(0.5f, 0.95f),
                    2f, c.r, c.g, c.b, 0.95f, true);
        }
    }

    /** Orbs invested into the active tree: {elemental, power}. */
    private int[] treeSpent() {
        return TreeDef.spent(def, levels);
    }

    /** Full reset of the active tree: every invested orb comes back (core sigils return to the free pool). */
    private void resetTree() {
        int[] spent = treeSpent();
        if (spent[0] + spent[1] <= 0) return;
        RunState run = game.run;
        if (activeTab == 0) run.coreSockets.clear();
        int each = spent[0] / 4, rem = spent[0] % 4;
        for (int i = 0; i < 4; i++) run.elementOrbs[i] += each + (i < rem ? 1 : 0);
        run.powerOrbs += spent[1];
        levels.clear();
        selectedId = null;
        resetArmedTimer = 0f;
        resetArmedTab = -1;
        hoverReset = false;
        game.audio.play("orb_power", 0.6f, 1.05f);
        burst(treeCx(), 166f, ca.set(1f, 0.84f, 0.52f, 1f), 26);
        run.save();
        toast(game.loc.f("tree.reset.done", refundText(spent[0], spent[1])), true);
        updateHover();
    }

    private String refundText(int orbs, int power) {
        StringBuilder sb = new StringBuilder();
        if (orbs > 0) sb.append(game.loc.f("tree.reset.orbs", orbs));
        if (power > 0) {
            if (sb.length() > 0) sb.append(" + ");
            sb.append(game.loc.f("tree.reset.power", power));
        }
        return sb.toString();
    }

    private void leave() {
        game.run.save();
        if (returnScene != null && InteriorMap.isInterior(returnScene)) {
            game.switchScreen(new InteriorScreen(game, options, returnScene, returnX, returnY));
        } else {
            game.switchScreen(new TownScreen(game, options, returnX, returnY));
        }
    }

    // =========================================================================
    // Rendering
    // =========================================================================

    private void renderFrame() {
        float cx = viewWidth * 0.5f;
        ScreenUtils.clear(0.030f, 0.026f, 0.045f, 1f);
        cam.position.set(cx, VIEW_H * 0.5f, 0f);
        cam.update();
        batch.setProjectionMatrix(cam.combined);
        batch.begin();

        // warm backdrop: a big soft glow behind the tree and a pulsing hearth under the root
        float pulse = 0.5f + 0.5f * MathUtils.sin(wallTime * 1.9f);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        batch.setColor(1f, 0.55f, 0.28f, 0.11f + 0.025f * pulse);
        batch.draw(game.art.glow, treeCx() - 215f, 166f - 215f, 430f, 430f);
        batch.setColor(1f, 0.7f, 0.38f, 0.2f + 0.07f * pulse);
        batch.draw(game.art.glow, treeCx() - 52f, ROOT_Y - 52f, 104f, 104f);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        batch.setColor(1f, 1f, 1f, 0.62f);
        batch.draw(game.art.vignette, cx - viewWidth * 0.5f, 0f, viewWidth, VIEW_H);
        batch.setColor(Color.WHITE);

        drawWatermark();
        drawEdges();
        drawNodeGlows();
        // ambient embers behind the medallions
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        fx.drawAdditive(batch);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);

        drawRoot();
        for (TreeDef.Node n : def.nodes) drawNode(n);

        drawBackButton();
        drawTabs();
        drawPanel();
        drawToast();
        drawCursor();
        batch.end();
    }

    /** Faint engraved rings behind the tree, echoing the rune plate of the forge. */
    private void drawWatermark() {
        float cx = treeCx(), cy = 166f;
        Color c = tmp.set(0.9f, 0.72f, 0.46f, 0.055f);
        Draw.pixelCircle(batch, game.art.white, cx, cy, 152f, 1, c);
        Draw.pixelCircle(batch, game.art.white, cx, cy, 130f, 1, tmp.set(0.9f, 0.72f, 0.46f, 0.075f));
        Draw.pixelCircle(batch, game.art.white, cx, cy, 104f, 1, c);
        for (int k = 0; k < 24; k++) {
            float a = k * MathUtils.PI2 / 24f;
            float r0 = (k % 6 == 0) ? 138f : 144f;
            float r1 = 152f;
            Draw.pixelLine(batch, game.art.white, cx + MathUtils.cos(a) * r0, cy + MathUtils.sin(a) * r0,
                    cx + MathUtils.cos(a) * r1, cy + MathUtils.sin(a) * r1, 1, tmp.set(0.9f, 0.72f, 0.46f, 0.09f));
        }
    }

    private void drawEdges() {
        // 1) connection lines
        for (TreeDef.Node n : def.nodes) {
            float x0 = parentX(n), y0 = parentY(n), x1 = nodeX(n), y1 = nodeY(n);
            boolean parentOwned = TreeDef.ROOT.equals(n.parent) || TreeDef.level(levels, n.parent) >= 1;
            int lvl = TreeDef.level(levels, n.id);
            Color bc = branchColors[n.branch];
            if (lvl > 0) {
                Draw.pixelLine(batch, game.art.white, x0, y0, x1, y1, 3, tmp.set(bc.r, bc.g, bc.b, 0.5f));
            } else if (parentOwned) {
                Draw.pixelLine(batch, game.art.white, x0, y0, x1, y1, 2, tmp.set(bc.r * 0.85f, bc.g * 0.85f, bc.b * 0.85f, 0.42f));
            } else {
                Draw.pixelLine(batch, game.art.white, x0, y0, x1, y1, 2, tmp.set(0.2f, 0.17f, 0.21f, 0.9f));
            }
        }
        // 2) ember pulses running from the parent towards every connected node
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        for (TreeDef.Node n : def.nodes) {
            boolean parentOwned = TreeDef.ROOT.equals(n.parent) || TreeDef.level(levels, n.parent) >= 1;
            if (!parentOwned) continue;
            float x0 = parentX(n), y0 = parentY(n), x1 = nodeX(n), y1 = nodeY(n);
            float t = (wallTime * 0.3f + n.tier * 0.21f + n.branch * 0.33f) % 1f;
            float tt = 0.25f + 0.6f * t;
            float px = x0 + (x1 - x0) * tt, py = y0 + (y1 - y0) * tt;
            Color bc = branchColors[n.branch];
            float a = Math.min(1f, Math.min(t, 1f - t) * 6f) * 0.75f;
            batch.setColor(bc.r, bc.g, bc.b, 0.35f * a);
            batch.draw(game.art.glow, px - 7f, py - 7f, 14f, 14f);
            batch.setColor(1f, 0.92f, 0.72f, a);
            batch.draw(game.art.white, Math.round(px) - 1, Math.round(py) - 1, 2f, 2f);
        }
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        batch.setColor(Color.WHITE);
    }

    /** Additive halo behind owned medallions (drawn before the nodes themselves). */
    private void drawNodeGlows() {
        RunState run = game.run;
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        for (TreeDef.Node n : def.nodes) {
            int lvl = TreeDef.level(levels, n.id);
            if (lvl <= 0) continue;
            Color bc = branchColors[n.branch];
            boolean maxed = lvl >= n.maxLevel;
            SigilData sig = n.socket ? CoreTree.socketed(run, n.id) : null;
            if (sig != null) {
                bc = GRADE_COL[sig.grade()];
                maxed = true;
            }
            boolean sel = n.id.equals(selectedId) || n.id.equals(hoverNodeId);
            float a = (maxed ? 0.3f : 0.2f) + (sel ? 0.1f : 0f) + 0.04f * MathUtils.sin(wallTime * 2.6f + n.tier);
            float s = 64f;
            batch.setColor(bc.r, bc.g, bc.b, a);
            batch.draw(game.art.glow, nodeX(n) - s * 0.5f, nodeY(n) - s * 0.5f, s, s);
        }
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        batch.setColor(Color.WHITE);
    }

    private void drawRoot() {
        float x = treeCx(), y = ROOT_Y, R = ROOT_R;
        float pulse = 0.5f + 0.5f * MathUtils.sin(wallTime * 2.6f);
        boolean hovered = TreeDef.ROOT.equals(hoverNodeId);
        boolean selected = TreeDef.ROOT.equals(selectedId) && hoverNodeId == null;
        Draw.filledCircle(batch, game.art.white, x, y - 2f, R + 3f, tmp.set(0f, 0f, 0f, 0.35f));
        Draw.filledCircle(batch, game.art.white, x, y, R, tmp.set(0.10f, 0.075f, 0.10f, 1f));
        Draw.filledCircle(batch, game.art.white, x, y, R - 3.5f, tmp.set(0.17f, 0.12f, 0.125f, 0.95f));
        Draw.pixelCircle(batch, game.art.white, x, y, R, 2, tmp.set(1f, 0.82f, 0.5f, 0.95f));
        Draw.pixelCircle(batch, game.art.white, x, y, R + 3.5f, 1, tmp.set(1f, 0.82f, 0.5f, 0.22f + 0.18f * pulse));
        int ix = Math.round(x) - TreeIcons.SIZE / 2, iy = Math.round(y) - TreeIcons.SIZE / 2;
        TreeIcons.draw(batch, game.art.white, def.rootIcon, ix, iy, ca.set(1f, 0.84f, 0.52f, 1f), cb.set(1f, 0.97f, 0.86f, 1f));
        if (hovered) Draw.pixelCircle(batch, game.art.white, x, y, R + 2.5f, 1, tmp.set(1f, 0.93f, 0.8f, 0.55f));
        ctext(batch, game.fonts.tiny, game.loc.t(def.rootNameKey), x, y - R - 8f,
                hovered || selected ? tmp.set(1f, 0.9f, 0.68f, 1f) : tmp.set(0.9f, 0.8f, 0.62f, 0.95f), true);
        if (selected) bracket(x - R - 5f, y - R - 5f, x + R + 5f, y + R + 5f);
    }

    private void drawNode(TreeDef.Node n) {
        RunState run = game.run;
        float x = nodeX(n), y = nodeY(n), R = NODE_R;
        int lvl = TreeDef.level(levels, n.id);
        boolean owned = lvl > 0;
        boolean unlocked = TreeDef.unlocked(levels, n);
        boolean maxed = lvl >= n.maxLevel;
        boolean selected = n.id.equals(selectedId) && hoverNodeId == null;
        boolean hovered = n.id.equals(hoverNodeId);
        boolean socketSig = n.socket && owned ? CoreTree.socketed(run, n.id) != null : false;
        SigilData sig = socketSig ? CoreTree.socketed(run, n.id) : null;
        Color bc = branchColors[n.branch];
        float pulse = 0.5f + 0.5f * MathUtils.sin(wallTime * 4.2f + x * 0.07f);

        // rim, icon and label colours by state (each in its own scratch colour: no aliasing)
        Color rim;
        Color iconCol;
        Color iconHi;
        Color labelCol;
        Color tint = null;
        Color body;
        if (sig != null) {
            Color gc = GRADE_COL[sig.grade()];
            rim = ca.set(gc.r, gc.g, gc.b, 1f);
            iconCol = cb.set(gc.r, gc.g, gc.b, 1f);
            iconHi = cc.set(Math.min(1f, gc.r + 0.22f), Math.min(1f, gc.g + 0.22f), Math.min(1f, gc.b + 0.22f), 1f);
            labelCol = cd.set(CREAM);
            tint = ce.set(gc.r, gc.g, gc.b, 1f);
            body = cf.set(0.095f, 0.078f, 0.105f, 1f);
        } else if (owned) {
            if (maxed) {
                rim = ca.set(GOLD_HI);
                iconCol = cb.set(Math.min(1f, bc.r * 0.55f + 0.45f), Math.min(1f, bc.g * 0.55f + 0.42f), Math.min(1f, bc.b * 0.55f + 0.3f), 1f);
            } else {
                rim = ca.set(bc);
                iconCol = cb.set(bc);
            }
            iconHi = cc.set(GOLD_HI);
            labelCol = cd.set(CREAM);
            tint = ce.set(bc);
            body = cf.set(0.105f, 0.085f, 0.115f, 1f);
        } else if (unlocked) {
            rim = ca.set(bc.r, bc.g, bc.b, 0.92f);
            iconCol = cb.set(bc.r * 0.88f, bc.g * 0.88f, bc.b * 0.88f, 0.9f);
            iconHi = cc.set(1f, 0.93f, 0.8f, 0.95f);
            labelCol = cd.set(1f, 0.87f, 0.62f, 0.95f);
            body = cf.set(0.085f, 0.07f, 0.10f, 0.97f);
        } else {
            rim = ca.set(RIM_LOCKED);
            iconCol = cb.set(0.46f, 0.42f, 0.47f, 1f);
            iconHi = cc.set(0.56f, 0.52f, 0.56f, 1f);
            labelCol = cd.set(0.52f, 0.49f, 0.54f, 0.92f);
            body = cf.set(0.07f, 0.063f, 0.08f, 0.95f);
        }

        Draw.filledCircle(batch, game.art.white, x, y - 2f, R + 3f, tmp.set(0f, 0f, 0f, 0.35f));
        Draw.filledCircle(batch, game.art.white, x, y, R, body);
        if (tint != null) {
            float ta = 0.2f + (selected || hovered ? 0.1f + 0.05f * pulse : 0f);
            Draw.filledCircle(batch, game.art.white, x, y, R - 3.5f, tmp.set(tint.r, tint.g, tint.b, ta));
        }
        Draw.pixelCircle(batch, game.art.white, x, y, R, (owned || unlocked) ? 2 : 1, rim);
        if (maxed) Draw.pixelCircle(batch, game.art.white, x, y, R + 3f, 1, tmp.set(GOLD_HI.r, GOLD_HI.g, GOLD_HI.b, 0.4f + 0.2f * pulse));

        int bxI = Math.round(x) - TreeIcons.SIZE / 2, byI = Math.round(y) - TreeIcons.SIZE / 2;
        if (n.socket) {
            if (sig != null && sig.glyph != null && sig.glyph.length >= 4) {
                drawMiniGlyph(sig.glyph, x - 11f, y - 11f, 22f, iconCol, iconHi);
            } else {
                TreeIcons.draw(batch, game.art.white, "socket", bxI, byI, iconCol, iconHi);
            }
        } else {
            TreeIcons.draw(batch, game.art.white, n.icon, bxI, byI, iconCol, iconHi);
        }

        // level pips
        int pipW = 5, pipGap = 2;
        int total = n.maxLevel * pipW + (n.maxLevel - 1) * pipGap;
        int sx = Math.round(x - total * 0.5f);
        int py = Math.round(y - R - 6f);
        for (int i = 0; i < n.maxLevel; i++) {
            boolean filled = i < lvl;
            Color pc = filled ? (maxed ? GOLD_HI : bc) : tmp.set(0.22f, 0.2f, 0.26f, 0.95f);
            Draw.rect(batch, game.art.white, sx + i * (pipW + pipGap), py, pipW, 3f, pc);
        }

        // name
        ctext(batch, game.fonts.tiny, game.loc.t(n.nameKey), x, y - R - 10f, labelCol, owned || unlocked);

        // "you can buy / place here" badge
        boolean showPlus = false;
        if (!owned && unlocked) showPlus = TreeDef.canBuy(run, levels, n) == TreeDef.RESULT_OK;
        else if (n.socket && owned && sig == null) showPlus = !CoreTree.freeSigils(run).isEmpty();
        if (showPlus) {
            float bx = x + R * 0.74f, by = y - R * 0.3f;
            float bp = 0.7f + 0.3f * pulse;
            Draw.filledCircle(batch, game.art.white, bx, by, 6.5f, tmp.set(0.06f, 0.05f, 0.07f, 0.96f));
            Draw.pixelCircle(batch, game.art.white, bx, by, 6f, 1, tmp.set(1f, 0.84f, 0.5f, 0.55f + 0.45f * bp));
            int ix = Math.round(bx), iy = Math.round(by);
            Draw.rect(batch, game.art.white, ix - 2, iy, 5f, 1f, tmp.set(1f, 0.93f, 0.74f, 1f));
            Draw.rect(batch, game.art.white, ix, iy - 2, 1f, 5f, tmp.set(1f, 0.93f, 0.74f, 1f));
        }

        if (hovered) Draw.pixelCircle(batch, game.art.white, x, y, R + 2.5f, 1, tmp.set(1f, 0.93f, 0.8f, 0.55f));
        if (selected) bracket(x - R - 5f, y - R - 5f, x + R + 5f, y + R + 5f);
    }

    /** Bold golden corner brackets with a dark underlay around the selected medallion. */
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

    private void drawMiniGlyph(float[] flat, float ox, float oy, float size, Color mid, Color core) {
        if (flat == null || flat.length < 4) return;
        int n = flat.length / 2;
        for (int i = 1; i < n; i++) {
            Draw.pixelLine(batch, game.art.white, ox + flat[(i - 1) * 2] * size, oy + flat[(i - 1) * 2 + 1] * size,
                    ox + flat[i * 2] * size, oy + flat[i * 2 + 1] * size, 3, ca.set(0.045f, 0.032f, 0.055f, 0.9f));
        }
        for (int i = 1; i < n; i++) {
            Draw.pixelLine(batch, game.art.white, ox + flat[(i - 1) * 2] * size, oy + flat[(i - 1) * 2 + 1] * size,
                    ox + flat[i * 2] * size, oy + flat[i * 2 + 1] * size, 2, mid);
        }
        for (int i = 1; i < n; i++) {
            Draw.pixelLine(batch, game.art.white, ox + flat[(i - 1) * 2] * size, oy + flat[(i - 1) * 2 + 1] * size,
                    ox + flat[i * 2] * size, oy + flat[i * 2 + 1] * size, 1, core);
        }
    }

    // ---- top bar -----------------------------------------------------------------------

    private void drawBackButton() {
        float a = hoverBack ? 1f : 0.86f;
        Draw.rect(batch, game.art.white, BACK_X, BACK_Y, BACK_W, BACK_H, tmp.set(0.09f, 0.075f, 0.115f, 0.94f * a));
        Draw.frame(batch, game.art.white, BACK_X, BACK_Y, BACK_W, BACK_H, 1f,
                hoverBack ? tmp.set(1f, 0.84f, 0.5f, 0.8f) : tmp.set(0.8f, 0.72f, 0.62f, 0.45f));
        ctext(batch, game.fonts.small, "< " + game.loc.t("forge.back"), BACK_X + BACK_W * 0.5f, BACK_Y + BACK_H - 7f,
                tmp.set(1f, 0.93f, 0.78f, 1f), false);
    }

    private void drawTabs() {
        String[] keys = {CoreTree.DEF.tabKey, WeaponTree.DEF.tabKey, RuneTree.DEF.tabKey};
        for (int i = 0; i < keys.length; i++) {
            float x = TAB_X + i * TAB_STEP, y = TAB_Y, w = TAB_W, h = TAB_H;
            boolean active = i == activeTab;
            boolean hov = i == hoverTab;
            Draw.rect(batch, game.art.white, x, y, w, h, active ? tmp.set(0.17f, 0.125f, 0.14f, 0.96f)
                    : tmp.set(0.075f, 0.062f, 0.09f, hov ? 0.95f : 0.82f));
            Draw.frame(batch, game.art.white, x, y, w, h, 1f, active ? tmp.set(1f, 0.82f, 0.46f, hov ? 1f : 0.85f)
                    : (hov ? tmp.set(0.82f, 0.74f, 0.6f, 0.6f) : tmp.set(0.5f, 0.44f, 0.42f, 0.3f)));
            if (active) {
                Draw.rect(batch, game.art.white, x + 6f, y + h - 3f, w - 12f, 2f, tmp.set(1f, 0.84f, 0.5f, 0.9f));
            }
            Color tc = active ? tmp.set(1f, 0.94f, 0.78f, 1f) : (hov ? tmp.set(0.86f, 0.8f, 0.72f, 0.95f) : tmp.set(0.62f, 0.58f, 0.62f, 0.9f));
            ctext(batch, game.fonts.small, game.loc.t(keys[i]), x + w * 0.5f, y + h - 7f, tc, false);
            if (!active && treeHasAffordable(i)) {
                // a pulsing ember dot: this tree has a node you can buy right now
                float dp = 0.65f + 0.35f * MathUtils.sin(wallTime * 4.5f + i * 1.3f);
                Draw.filledCircle(batch, game.art.white, x + w - 7f, y + h - 7f, 4.6f, tmp.set(0.06f, 0.05f, 0.07f, 0.95f));
                Draw.filledCircle(batch, game.art.white, x + w - 7f, y + h - 7f, 3.3f, tmp.set(1f, 0.84f, 0.48f, dp));
            }
        }
    }

    /** True when the tree of tab {@code i} (0 core, 1 weapons, 2 runes) has a node that can be bought right now. */
    private boolean treeHasAffordable(int i) {
        TreeDef.Def d = i == 0 ? CoreTree.DEF : (i == 1 ? WeaponTree.DEF : RuneTree.DEF);
        TreeMap<String, Integer> lv = i == 0 ? game.run.coreLevels : (i == 1 ? game.run.weaponLevels : game.run.runeLevels);
        if (lv == null) return false;
        for (TreeDef.Node n : d.nodes) {
            if (TreeDef.canBuy(game.run, lv, n) == TreeDef.RESULT_OK) return true;
        }
        return false;
    }

    private void drawToast() {
        if (toastTimer <= 0f || toastText == null) return;
        float a = Math.min(1f, toastTimer / 0.4f);
        Color c = toastGood ? tmp.set(0.84f, 0.95f, 0.64f, a) : tmp.set(0.96f, 0.58f, 0.48f, a);
        ctext(batch, game.fonts.small, toastText, treeCx(), 16f, c, true);
    }

    // ---- right panel -------------------------------------------------------------------

    private void drawPanel() {
        RunState run = game.run;
        float px = panelX(), py = PANEL_Y, pw = PANEL_W, ph = PANEL_H;
        Draw.rect(batch, game.art.white, px, py, pw, ph, tmp.set(0.06f, 0.05f, 0.075f, 0.94f));
        Draw.frame(batch, game.art.white, px, py, pw, ph, 1f, tmp.set(0.9f, 0.72f, 0.46f, 0.55f));
        Draw.rect(batch, game.art.white, px + 1f, py + ph - 2f, pw - 2f, 1f, tmp.set(1f, 0.9f, 0.72f, 0.1f));

        text(batch, game.fonts.title, game.loc.t(def.titleKey), px + 12f, py + ph - 12f, tmp.set(1f, 0.86f, 0.56f, 1f), true);
        Draw.rect(batch, game.art.white, px + 10f, py + ph - 38f, pw - 20f, 1f, tmp.set(0.9f, 0.72f, 0.46f, 0.25f));

        // wallet: orbs per element, orbs of power and forged sigils
        float c1 = px + 12f, c2 = px + 102f;
        float r1 = 302f, r2 = 288f, r3 = 274f;
        Color tc = tmp.set(0.94f, 0.9f, 0.84f, 0.96f);
        for (int i = 0; i < 4; i++) {
            String id = elementId(i);
            Color ec = Colors.hex(i < game.data.elements.size() ? game.data.elements.get(i).color : "#ff9a3d");
            walletChip(i % 2 == 0 ? c1 : c2, i < 2 ? r1 : r2, ec, game.loc.t("element." + id) + " ×" + run.elementOrbs[i], tc);
        }
        walletChip(c1, r3, POWER_ORB, game.loc.t("tree.wallet.power") + " ×" + run.powerOrbs, tc);
        text(batch, game.fonts.small, game.loc.f("tree.sigils.count", run.sigils.size(), SigilForms.all().length), c2, r3,
                tmp.set(0.78f, 0.74f, 0.7f, 0.92f), false);

        Draw.rect(batch, game.art.white, px + 10f, 262f, pw - 20f, 1f, tmp.set(0.9f, 0.72f, 0.46f, 0.25f));

        TreeDef.Node fn = focusedNode();
        if (fn == null) drawSummary(px, rootFocused());
        else drawNodePanel(px, fn);
        batch.setColor(Color.WHITE);
    }

    private String elementId(int i) {
        return i >= 0 && i < game.data.elements.size() ? game.data.elements.get(i).id : "fire";
    }

    private void walletChip(float x, float yTop, Color dot, String s, Color textCol) {
        Draw.filledCircle(batch, game.art.white, x + 5f, yTop - 4f, 4f, ca.set(0.04f, 0.035f, 0.05f, 0.95f));
        Draw.filledCircle(batch, game.art.white, x + 5f, yTop - 4f, 3.2f, cb.set(dot.r, dot.g, dot.b, 1f));
        Draw.rect(batch, game.art.white, x + 4f, yTop - 3f, 1f, 1f, cc.set(1f, 0.97f, 0.88f, 0.85f));
        text(batch, game.fonts.small, s, x + 12f, yTop, textCol, true);
    }

    private void drawSummary(float px, boolean rootFocused) {
        RunState run = game.run;
        float cy = 248f;
        if (rootFocused) {
            text(batch, game.fonts.body, game.loc.t(def.rootNameKey), px + 12f, cy, tmp.set(1f, 0.9f, 0.66f, 1f), true);
            cy = wrapped(batch, game.fonts.small, game.loc.t(def.rootDescKey), px + 12f, cy - 17f, 180f, 16f,
                    tmp.set(0.92f, 0.88f, 0.82f, 0.95f), false);
            cy -= 4f;
        }
        text(batch, game.fonts.small, game.loc.t(def.summaryKey), px + 12f, cy, tmp.set(0.86f, 0.76f, 0.56f, 0.95f), false);

        if (def.sheetStatIds != null) {
            // generic sheet: plain sum of the bought node levels (weapon tree and any future tree)
            Map<String, Float> totals = TreeDef.totals(def, levels);
            cy -= 18f;
            for (String id : def.sheetStatIds) {
                float v = totals.containsKey(id) ? totals.get(id) : 0f;
                text(batch, game.fonts.tiny, game.loc.t("tree.stat." + id), px + 12f, cy, tmp.set(0.82f, 0.78f, 0.74f, 0.94f), false);
                String val = statText(id, v);
                layout.setText(game.fonts.tiny, val);
                text(batch, game.fonts.tiny, val, px + PANEL_W - 12f - layout.width, cy, statTextColor(id, v), true);
                cy -= 13f;
            }
            cy -= 3f;
            wrapped(batch, game.fonts.tiny, game.loc.t(def.summaryHintKey), px + 12f, cy, 180f, 12f,
                    tmp.set(0.62f, 0.59f, 0.64f, 0.9f), false);
            drawResetControl(px);
            return;
        }

        // core tree: totals of the whole build (tree + socketed sigils) from PlayerMods
        cy -= 20f;
        PlayerMods mods = PlayerMods.compute(run);
        for (String id : CoreTree.STAT_IDS) {
            float v = mods.total(id);
            text(batch, game.fonts.small, game.loc.t("tree.stat." + id), px + 12f, cy, tmp.set(0.8f, 0.76f, 0.72f, 0.92f), false);
            String val = statValue(id, v);
            layout.setText(game.fonts.small, val);
            text(batch, game.fonts.small, val, px + PANEL_W - 12f - layout.width, cy, statValueColor(id, v), true);
            cy -= 16f;
        }
        if (!rootFocused) {
            cy -= 4f;
            wrapped(batch, game.fonts.tiny, game.loc.t(def.summaryHintKey), px + 12f, cy, 180f, 13f,
                    tmp.set(0.62f, 0.59f, 0.64f, 0.9f), false);
        }
        drawResetControl(px);
    }

    /** Two-click tree reset shown at the bottom of the totals sheet when the tree has invested orbs. */
    private void drawResetControl(float px) {
        int[] spent = treeSpent();
        if (spent[0] + spent[1] <= 0) return;
        boolean armed = resetArmedTimer > 0f && resetArmedTab == activeTab;
        float cx = px + PANEL_W * 0.5f;
        String label = game.loc.t(armed ? "tree.reset.confirmBtn" : "tree.reset.btn");
        Color c = armed ? tmp.set(0.96f, 0.6f, 0.48f, 0.96f)
                : (hoverReset ? tmp.set(1f, 0.86f, 0.56f, 1f) : tmp.set(0.8f, 0.74f, 0.66f, 0.88f));
        if (hoverReset || armed) Draw.rect(batch, game.art.white, px + 40f, 33f, PANEL_W - 80f, 1f, tmp.set(c.r, c.g, c.b, 0.35f));
        ctext(batch, game.fonts.small, label, cx, 37f, c, hoverReset || armed);
        ctext(batch, game.fonts.tiny, game.loc.f("tree.reset.refund", refundText(spent[0], spent[1])), cx, 23f,
                tmp.set(0.64f, 0.6f, 0.64f, 0.92f), false);
    }

    private void drawNodePanel(float px, TreeDef.Node n) {
        RunState run = game.run;
        boolean socketOpened = n.socket && TreeDef.level(levels, n.id) >= 1;
        SigilData sig = socketOpened ? CoreTree.socketed(run, n.id) : null;
        text(batch, game.fonts.body, game.loc.t(n.nameKey), px + 12f, 248f, tmp.set(1f, 0.93f, 0.82f, 1f), true);
        Color bc = branchColors[n.branch];
        String sub = game.loc.t(def.branchNameKeys[n.branch]) + " · "
                + (n.socket ? game.loc.t("tree.socketType") : game.loc.f("tree.level", TreeDef.level(levels, n.id), n.maxLevel));
        text(batch, game.fonts.tiny, sub, px + 12f, 232f, tmp.set(bc.r * 0.92f, bc.g * 0.92f, bc.b * 0.92f, 0.95f), false);

        if (socketOpened) {
            if (sig != null) drawSocketCard(px, sig);
            else drawSocketEmpty(px, n);
            return;
        }

        float cy = wrapped(batch, game.fonts.small, game.loc.t(n.descKey), px + 12f, 215f, 180f, 16f,
                tmp.set(0.93f, 0.89f, 0.83f, 0.96f), false);
        if (!n.socket) {
            int lvl = TreeDef.level(levels, n.id);
            cy -= 3f;
            for (int i = 0; i < n.stats.length && i < n.perLevel.length; i++) {
                String sid = n.stats[i];
                float cur = statNow(sid);
                String line;
                if (lvl >= n.maxLevel) {
                    line = game.loc.f("tree.effect.max", game.loc.t("tree.short." + sid), statText(sid, cur));
                } else {
                    line = game.loc.f("tree.effect.delta", game.loc.t("tree.short." + sid), statText(sid, cur),
                            statText(sid, cur + n.perLevel[i]));
                }
                text(batch, game.fonts.small, line, px + 12f, cy, tmp.set(0.96f, 0.88f, 0.68f, 0.96f), true);
                cy -= 16f;
            }
        }
        if (!TreeDef.unlocked(levels, n)) {
            cy -= 1f;
            TreeDef.Node p = def.node(n.parent);
            String req = game.loc.f("tree.need", p != null ? game.loc.t(p.nameKey) : "?", n.parentLevel);
            wrapped(batch, game.fonts.small, req, px + 12f, cy, 180f, 15f, tmp.set(0.96f, 0.6f, 0.48f, 1f), false);
        }
        drawActionButton(px, n);
    }

    /** Current total of a stat: core stats include socketed sigils (PlayerMods), weapon stats are tree-only. */
    private float statNow(String statId) {
        if (CoreTree.statIndex(statId) < 0) {
            float sum = 0f;
            for (TreeDef.Node n : def.nodes) {
                int lvl = TreeDef.level(levels, n.id);
                if (lvl <= 0) continue;
                for (int i = 0; i < n.stats.length; i++) if (statId.equals(n.stats[i])) sum += n.perLevel[i] * lvl;
            }
            return sum;
        }
        return PlayerMods.compute(game.run).total(statId);
    }

    private void drawActionButton(float px, TreeDef.Node n) {
        int act = panelAction(n);
        if (act == PA_NONE) return;
        String label;
        boolean enabled = false;
        boolean danger = false;
        switch (act) {
            case PA_BUY: {
                enabled = true;
                if (n.costPower > 0) label = game.loc.f("tree.btn.upgradePower", game.loc.f("tree.cost.power", n.costPower));
                else label = game.loc.f("tree.btn.upgrade", game.loc.f("tree.cost.orbs", n.costOrbs));
                break;
            }
            case PA_MAX:
                label = game.loc.t("tree.btn.max");
                break;
            case PA_LOCKED:
                label = game.loc.t("tree.btn.locked");
                break;
            case PA_NO_ORBS:
                label = game.loc.t("tree.btn.noOrbs");
                danger = true;
                break;
            default:
                return;
        }
        drawPanelButton(px, label, act == PA_BUY, act == PA_BUY && hoverButton, danger, false);
    }

    private void drawPanelButton(float px, String label, boolean enabled, boolean hov, boolean danger, boolean primary) {
        float x = btnX(), y = BTN_Y, w = btnW(), h = BTN_H;
        Draw.rect(batch, game.art.white, x, y, w, h, tmp.set(0.09f, 0.075f, 0.115f, 0.94f * (enabled ? (hov ? 1f : 0.92f) : 0.8f)));
        Color border;
        if (enabled) {
            if (hov) border = tmp.set(1f, 0.86f, 0.52f, 0.95f);
            else border = primary ? tmp.set(1f, 0.84f, 0.5f, 0.8f) : tmp.set(1f, 0.82f, 0.46f, 0.75f);
        } else {
            border = danger ? tmp.set(0.8f, 0.45f, 0.4f, 0.5f) : tmp.set(0.45f, 0.42f, 0.46f, 0.4f);
        }
        Draw.frame(batch, game.art.white, x, y, w, h, 1f, border);
        if (hov) Draw.rect(batch, game.art.white, x + 3f, y + h - 5f, w - 6f, 1f, tmp.set(1f, 0.9f, 0.66f, 0.35f));
        Color tc = enabled ? tmp.set(1f, 0.93f, 0.78f, 1f)
                : (danger ? tmp.set(0.9f, 0.62f, 0.55f, 0.9f) : tmp.set(0.6f, 0.57f, 0.58f, 0.85f));
        ctext(batch, game.fonts.small, label, x + w * 0.5f, y + h - 7f, tc, enabled && hov);
    }

    private void drawSocketEmpty(float px, TreeDef.Node n) {
        RunState run = game.run;
        text(batch, game.fonts.small, game.loc.t("tree.freeSigils"), px + 12f, 212f, tmp.set(0.86f, 0.76f, 0.56f, 0.95f), false);
        ArrayList<SigilData> free = CoreTree.freeSigils(run);
        if (free.isEmpty()) {
            wrapped(batch, game.fonts.small, game.loc.t("tree.noFreeSigils"), px + 12f, 192f, 180f, 16f,
                    tmp.set(0.74f, 0.7f, 0.72f, 0.92f), false);
            return;
        }
        for (int i = 0; i < Math.min(3, free.size()); i++) drawSigilRow(i, free.get(i));
    }

    private void drawSigilRow(int i, SigilData s) {
        float[] r = sigilRowRect(i);
        boolean hov = hoverSigil == i;
        Draw.rect(batch, game.art.white, r[0], r[1], r[2], r[3], hov ? tmp.set(0.17f, 0.125f, 0.14f, 0.96f) : tmp.set(0.085f, 0.07f, 0.11f, 0.86f));
        Draw.frame(batch, game.art.white, r[0], r[1], r[2], r[3], 1f, hov ? tmp.set(1f, 0.82f, 0.46f, 0.9f) : tmp.set(0.55f, 0.47f, 0.42f, 0.3f));
        Color gc = GRADE_COL[Math.max(0, Math.min(4, s.grade()))];
        Draw.rect(batch, game.art.white, r[0] + 4f, r[1] + 4f, 18f, 18f, tmp.set(0.04f, 0.035f, 0.06f, 0.95f));
        drawMiniGlyph(s.glyph, r[0] + 6f, r[1] + 6f, 14f, tmp.set(gc.r, gc.g, gc.b, 0.98f),
                tmp2.set(Math.min(1f, gc.r + 0.22f), Math.min(1f, gc.g + 0.22f), Math.min(1f, gc.b + 0.22f), 1f));
        text(batch, game.fonts.small, sigilName(s), r[0] + 26f, r[1] + 18f,
                hov ? tmp.set(1f, 0.94f, 0.78f, 1f) : tmp.set(0.93f, 0.89f, 0.83f, 0.96f), hov);
        text(batch, game.fonts.tiny, game.loc.t("forge.grade." + s.grade()) + " · " + s.score, r[0] + 26f, r[1] + 8f,
                tmp.set(gc.r, gc.g, gc.b, 0.92f), false);
    }

    private void drawSocketCard(float px, SigilData s) {
        Color gc = GRADE_COL[Math.max(0, Math.min(4, s.grade()))];
        // glyph plaque + name + grade sit below the sub line (top 232), stats follow underneath
        float gx = px + 12f, gy = 180f, gs = 38f;
        Draw.rect(batch, game.art.white, gx, gy, gs, gs, tmp.set(0.04f, 0.035f, 0.06f, 0.95f));
        Draw.frame(batch, game.art.white, gx, gy, gs, gs, 1f, tmp.set(gc.r, gc.g, gc.b, 0.55f));
        drawMiniGlyph(s.glyph, gx + 6f, gy + 6f, gs - 12f, tmp.set(gc.r, gc.g, gc.b, 0.98f),
                tmp2.set(Math.min(1f, gc.r + 0.22f), Math.min(1f, gc.g + 0.22f), Math.min(1f, gc.b + 0.22f), 1f));
        float cy = wrapped(batch, game.fonts.small, sigilName(s), px + 58f, 218f, 134f, 15f, tmp.set(1f, 0.93f, 0.82f, 1f), true);
        text(batch, game.fonts.tiny, game.loc.t("forge.grade." + s.grade()) + " · " + s.score, px + 58f, cy, tmp.set(gc.r, gc.g, gc.b, 0.95f), false);
        float sy = 170f;
        for (int i = 0; i < SigilForms.STAT_COUNT; i++) {
            int v = s.stat(i);
            if (v == 0) continue;
            text(batch, game.fonts.tiny, sigilStatLine(i, v), px + 12f, sy, sigilStatColor(v), false);
            sy -= 13f;
        }
        sy -= 2f;
        wrapped(batch, game.fonts.tiny, game.loc.t("tree.socketActive"), px + 12f, sy, 180f, 13f, tmp.set(0.64f, 0.6f, 0.64f, 0.9f), false);
        drawPanelButton(px, game.loc.t("tree.btn.unsocket"), true, hoverButton, false, false);
    }

    private String sigilStatLine(int idx, int value) {
        int disp = idx == SigilForms.STAT_MANA ? -value : value;
        String sign = disp >= 0 ? "+" : "-";
        return sign + Math.abs(disp) + "% " + game.loc.t("stat." + SigilForms.STAT_IDS[idx]);
    }

    private Color sigilStatColor(int value) {
        return value < 0 ? tmp.set(0.96f, 0.52f, 0.44f, 1f) : tmp.set(0.82f, 0.93f, 0.62f, 1f);
    }

    // ---- stat formatting ---------------------------------------------------------------

    /** Core stat formatting: percentages with %, flat values plain; mana cost flips sign (cheaper = -%). */
    private String statValue(String statId, float v) {
        int i = CoreTree.statIndex(statId);
        boolean flat = i >= 0 && CoreTree.STAT_FLAT[i];
        float disp = CoreTree.ST_MANA.equals(statId) ? -v : v;
        long rounded = Math.round(disp);
        if (rounded == 0) return flat ? "0" : "0%";
        String sign = rounded > 0 ? "+" : "-";
        return sign + Math.abs(rounded) + (flat ? "" : "%");
    }

    private Color statValueColor(String statId, float v) {
        long rounded = Math.round(v);
        if (rounded == 0) return tmp.set(0.56f, 0.53f, 0.57f, 0.9f);
        return rounded > 0 ? tmp.set(0.9f, 0.88f, 0.62f, 1f) : tmp.set(0.96f, 0.52f, 0.44f, 1f);
    }

    private static boolean isBoolStat(String statId) {
        return WeaponTree.ST_SECOND_BOLT.equals(statId) || WeaponTree.ST_SECOND_BLAST.equals(statId)
                || RuneTree.ST_TRIPLE_LANCE.equals(statId) || RuneTree.ST_PERFECT.equals(statId)
                || RuneTree.ST_SECOND_NOVA.equals(statId);
    }

    /** Formatting for any stat id: weapon/rune stats have flat, boolean and inverted kinds; the rest is core. */
    private String statText(String statId, float v) {
        if (isBoolStat(statId)) return game.loc.t(v > 0.5f ? "tree.yes" : "tree.no");
        if (WeaponTree.statIndex(statId) >= 0 || RuneTree.statIndex(statId) >= 0) {
            long n = Math.round(v);
            if (WeaponTree.ST_PIERCE.equals(statId)) {
                if (n == 0) return "0";
                return (n > 0 ? "+" : "-") + Math.abs(n);
            }
            if (n == 0) return "0%";
            // "steady hand" lowers the success threshold, so a positive value is a discount (shown with a minus)
            boolean inverted = RuneTree.ST_EASE.equals(statId);
            return ((n > 0) != inverted ? "+" : "-") + Math.abs(n) + "%";
        }
        return statValue(statId, v);
    }

    private Color statTextColor(String statId, float v) {
        if (isBoolStat(statId)) {
            return v > 0.5f ? tmp.set(0.9f, 0.88f, 0.62f, 1f) : tmp.set(0.56f, 0.53f, 0.57f, 0.9f);
        }
        if (WeaponTree.statIndex(statId) >= 0 || RuneTree.statIndex(statId) >= 0) {
            long n = Math.round(v);
            if (n == 0) return tmp.set(0.56f, 0.53f, 0.57f, 0.9f);
            return n > 0 ? tmp.set(0.9f, 0.88f, 0.62f, 1f) : tmp.set(0.96f, 0.52f, 0.44f, 1f);
        }
        return statValueColor(statId, v);
    }

    // ---- text helpers ------------------------------------------------------------------

    private float wrapped(SpriteBatch batch, BitmapFont font, String s, float x, float y, float maxW, float lineH,
                          Color color, boolean shadow) {
        wrapList(font, s, maxW);
        for (String line : wrapTmp) {
            text(batch, font, line, x, y, color, shadow);
            y -= lineH;
        }
        return y;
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

    private void drawCursor() {
        int tx = Math.round(mouseX);
        int ty = Math.round(mouseY);
        boolean active = cursorActive();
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
