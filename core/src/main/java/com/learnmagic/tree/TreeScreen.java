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
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.ScreenUtils;
import com.learnmagic.core.LaunchOptions;
import com.learnmagic.core.LearnMagicGame;
import com.learnmagic.core.RunState;
import com.learnmagic.data.RuneDef;
import com.learnmagic.data.SpellDef;
import com.learnmagic.gameplay.CoreTree;
import com.learnmagic.gameplay.Items;
import com.learnmagic.gameplay.Loadout;
import com.learnmagic.gameplay.OrbCrafting;
import com.learnmagic.gameplay.PlayerMods;
import com.learnmagic.gameplay.RuneTree;
import com.learnmagic.gameplay.Seals;
import com.learnmagic.gameplay.SigilData;
import com.learnmagic.gameplay.SigilForms;
import com.learnmagic.gameplay.Teaching;
import com.learnmagic.gameplay.TreeDef;
import com.learnmagic.gameplay.WeaponTree;
import com.learnmagic.gfx.Colors;
import com.learnmagic.gfx.Draw;
import com.learnmagic.gfx.Fx;
import com.learnmagic.gfx.HeroLook;
import com.learnmagic.gfx.OrbTray;
import com.learnmagic.gfx.PixelText;
import com.learnmagic.gfx.PixelViewport;
import com.learnmagic.interior.InteriorMap;
import com.learnmagic.interior.InteriorScreen;
import com.learnmagic.sandbox.SandboxScreen;
import com.learnmagic.town.TownScreen;

import java.util.ArrayList;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/**
 * The hero window ("Оснастка", opened with F / T / the HUD button): four tabs.
 *
 *  - "Оснастка" (first tab, always shown when the window is opened normally): the minimal
 *    summary of the current state — the hero preview (armour on the sprite, eyes following
 *    the cursor), HP and mana, the four battle slots (click to pick / click again to cycle),
 *    the equipped weapon and armour, and the small bag (12 cells, stackables up to 8; click an
 *    item to equip it, take it in hand or use it);
 *  - "Ядро": the Core Tree with the sigil sockets (no reset: every level is kept);
 *  - "Оружие": the branch of the CURRENT weapon — the root is the equipped weapon (arrows or
 *    the panel switch between owned weapons) — plus the belt of spell seals at the bottom;
 *  - "Руны": the rune mastery branches (lance, ring, ultimate wave, tracing) plus the belt of
 *    rune seals at the bottom.
 *
 * Seals are cognized at the school desks: the weapon hall desk opens this window on the
 * "Оружие" tab, the rune hall desk on "Руны" (desk mode). Other tabs stay accessible, but only
 * the hall's own seals can be cognized there; the panel always says what can be learned and
 * what is still locked (and why). A seal is cognized by tracing its glyph: a rune's seal is
 * the rune itself, a spell's seal is its own knot.
 */
public final class TreeScreen extends ScreenAdapter {
    private static final int VIEW_W = 640, VIEW_H = 360;
    public static final int TAB_SUMMARY = 0, TAB_CORE = 1, TAB_WEAPON = 2, TAB_RUNES = 3;
    public static final int DESK_NONE = 0, DESK_WEAPON = 1, DESK_RUNES = 2;
    private static final int TABS = 4;

    private static final float PANEL_W = 208f, PANEL_Y = 12f, PANEL_H = 340f;
    /** Panel header: the orb tray sits in the top-right corner (as in the HUD), title and divider below it. */
    private static final float PANEL_TITLE_Y = 302f, PANEL_DIV_Y = 278f, PANEL_HEAD_Y = 262f;
    private static final float BACK_X = 8f, BACK_Y = 326f, BACK_W = 68f, BACK_H = 24f;
    private static final float TAB_Y = 326f, TAB_H = 24f, TAB_MAX_W = 86f, TAB_GAP = 2f;
    private static final float NODE_R = 15f, ROOT_R = 19f, ROOT_Y = 25f, TIER_STEP = 60f;
    /** Seal shelf under the tabs: square seal tablets (seals are knowledge, never tree upgrades). */
    private static final float SEAL_Y = 311f, SEAL_SZ = 24f, SEAL_GAP = 44f, SEAL_X0 = 24f;
    private static final float TREE_TOP = 297f, TREE_BOTTOM = 44f;
    /** Seal states shown in the belt and the panel: locked, can be cognized, cognized, in a battle slot. */
    private static final int SEAL_ST_LOCKED = 0, SEAL_ST_AVAIL = 1, SEAL_ST_KNOWN = 2, SEAL_ST_INSLOT = 3;
    private static final float BTN_Y = 16f, BTN_H = 26f;
    private static final float SIGIL_LIST_TOP = 211f, SIGIL_ROW_STEP = 30f, SIGIL_ROW_H = 28f;
    private static final float COG_Y = 184f, COG_SIZE = 132f;

    private static final int COG_READY = 0, COG_DRAWING = 1, COG_RESULT = 2;

    private static final Color GOLD_HI = Colors.hex("#ffe6a0");
    private static final Color CREAM = Colors.hex("#f1e6d2");
    private static final Color RIM_LOCKED = Colors.hex("#4a4048");
    private static final Color POWER_ORB = Colors.hex(OrbCrafting.POWER_HEX);
    private static final Color DARK_ORB = Colors.hex(OrbCrafting.DARK_HEX);
    private static final Color MANA_COLOR = Colors.hex("#4aa8f5");
    private static final Color GOOD = Colors.hex("#d1ee9e");
    private static final Color SEC_ATTACK = Colors.hex("#ffb266");
    private static final Color SEC_DEFENSE = Colors.hex("#b8d98a");
    private static final Color SEC_OTHER = Colors.hex("#cbb8ea");
    private static final Color BAD = Colors.hex("#f58a70");
    private static final Color[] GRADE_COL = {
            Colors.hex("#d0705c"), Colors.hex("#b79a7c"), Colors.hex("#d9b56a"), Colors.hex("#f0c05a"), Colors.hex("#ffe6a0")
    };

    private static final int PA_NONE = 0, PA_BUY = 1, PA_MAX = 2, PA_LOCKED = 3, PA_NO_ORBS = 4, PA_UNSOCKET = 5;

    private final LearnMagicGame game;
    private final LaunchOptions options;
    private final String returnScene;
    private final float returnX, returnY;
    private final int deskMode;
    private final OrthographicCamera cam = new OrthographicCamera(VIEW_W, VIEW_H);
    private final PixelViewport viewport;
    private final SpriteBatch batch;
    private final Fx fx;
    private final GlyphLayout layout = new GlyphLayout();
    private final Color tmp = new Color();
    private final Color tmp2 = new Color();
    private final Color ca = new Color(), cb = new Color(), cc = new Color(), cd = new Color(), ce = new Color(), cf = new Color();
    private final Color sc1 = new Color(), sc2 = new Color();
    private final Color[] branchColors = {new Color(), new Color(), new Color(), new Color()};
    private final ArrayList<String> wrapTmp = new ArrayList<>();
    private final Random rng = new Random(0xC0AE);
    private final ArrayList<float[]> cogPoints = new ArrayList<>();

    // active tab / tree
    private int activeTab;
    private TreeDef.Def def;
    private TreeMap<String, Integer> levels = new TreeMap<>();
    private int branches = 3;

    private float viewWidth = VIEW_W;
    private float wallTime;
    private float mouseX, mouseY;
    private float forcedMouseX = Float.NaN, forcedMouseY = Float.NaN;
    private boolean prevLmb, prevRmb;
    // tree panning (no zoom): drag the empty tree area (LMB or RMB) or hold arrows / WASD
    private float panX, panY, panTX, panTY;
    private boolean panDown, panMoved;
    private float panGrabX, panGrabY, panGrabPanX, panGrabPanY;

    // hover / selection
    private boolean hoverBack;
    private int hoverTab = -1;
    private String hoverNodeId;
    private boolean hoverButton;
    private boolean hoverPanel;
    private int hoverSigil = -1;
    private String selectedId;
    private int hoverSeal = -1;
    private String selectedSealId;
    private int hoverWeaponArrow = -1;
    private int hoverWeaponRow = -1;
    private int hoverSlot = -1;
    private int hoverGear = -1;
    private int hoverBag = -1;
    private int hoverGearRow = -1;
    private int hoverSlotRow = -1;
    // summary tab state
    private int selectedSlot = -1;
    private int selectedGear = -1;

    // seal cognition overlay
    private String cogId;
    private int cogState = COG_READY;
    private float cogStart;
    private float cogEndTimer;
    private float cogSparkTimer;
    private float cogDemoAt, cogDemoRelease;
    private boolean cogSuccess;

    private String toastText;
    private float toastTimer;
    private boolean toastGood;
    private float emberTimer = 0.25f;
    private int devClickIdx;
    private boolean shotTaken;
    private boolean cursorHidden;
    private boolean left;
    private int windowedWidth = 1280, windowedHeight = 720;

    public TreeScreen(LearnMagicGame game, LaunchOptions options, String returnScene, float returnX, float returnY) {
        this(game, options, returnScene, returnX, returnY, TAB_SUMMARY, DESK_NONE);
    }

    public TreeScreen(LearnMagicGame game, LaunchOptions options, String returnScene, float returnX, float returnY,
                      int startTab, int deskMode) {
        this.game = game;
        this.options = options;
        this.returnScene = returnScene;
        this.returnX = returnX;
        this.returnY = returnY;
        Seals.Seal dev = options.devSeal != null && !options.devSeal.isEmpty() ? Seals.forId(game.data, options.devSeal) : null;
        int mode = deskMode;
        if (dev != null) mode = dev.rune ? DESK_RUNES : DESK_WEAPON;
        this.deskMode = mode;
        this.viewport = new PixelViewport(VIEW_H, cam);
        this.batch = new SpriteBatch();
        this.fx = new Fx(game.art, game.fonts);
        prevLmb = Gdx.input.isButtonPressed(Input.Buttons.LEFT);
        setTree(Math.max(0, Math.min(TABS - 1, startTab)));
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
        // dev: open the seal overlay right away for a given knowledge id (--seal <id>)
        if (dev != null && Seals.state(game.run, game.data, dev.id) == Seals.ST_AVAILABLE) {
            setTree(dev.rune ? TAB_RUNES : TAB_WEAPON);
            selectedSealId = dev.id;
            startCognition(dev.id);
        }
    }

    // =========================================================================
    // Setup
    // =========================================================================

    /** Switches the visible tab and resets its selection and hover state. */
    private void setTree(int tab) {
        activeTab = tab;
        panX = panY = panTX = panTY = 0f;
        panDown = false;
        panMoved = false;
        if (options.treePan != null) {
            String[] xy = options.treePan.split(",");
            if (xy.length == 2) {
                try {
                    panTX = Float.parseFloat(xy[0].trim());
                    panTY = Float.parseFloat(xy[1].trim());
                } catch (NumberFormatException ignored) {
                }
            }
        }
        selectedId = null;
        hoverNodeId = null;
        hoverTab = -1;
        hoverButton = false;
        hoverSeal = -1;
        selectedSealId = null;
        hoverSigil = -1;
        hoverSlot = -1;
        hoverGear = -1;
        hoverBag = -1;
        hoverGearRow = -1;
        hoverSlotRow = -1;
        hoverWeaponRow = -1;
        hoverWeaponArrow = -1;
        selectedSlot = -1;
        selectedGear = -1;
        if (tab == TAB_SUMMARY) {
            def = null;
            levels = new TreeMap<>();
            return;
        }
        def = tab == TAB_CORE ? CoreTree.DEF : (tab == TAB_WEAPON ? WeaponTree.DEF : RuneTree.DEF);
        levels = tab == TAB_CORE ? game.run.coreLevels : (tab == TAB_WEAPON ? game.run.weaponLevels : game.run.runeLevels);
        if (levels == null) levels = new TreeMap<>();
        branches = def.branchNameKeys.length;
        for (int i = 0; i < Math.min(4, branches); i++) branchColors[i].set(Colors.hex(def.branchColors[i]));
    }

    private boolean summaryTab() {
        return activeTab == TAB_SUMMARY;
    }

    private boolean treeTab() {
        return !summaryTab();
    }

    private String tabTitleKey(int tab) {
        switch (tab) {
            case TAB_SUMMARY: return "tree.tab.summary";
            case TAB_CORE: return CoreTree.DEF.tabKey;
            case TAB_WEAPON: return WeaponTree.DEF.tabKey;
            default: return RuneTree.DEF.tabKey;
        }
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
    // Layout (logical pixels, y up)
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

    /** Centre of the panned tree content: the root medallion sits here. */
    private float viewCx() {
        return treeCx() + panX;
    }

    private float rootY() {
        return ROOT_Y + panY;
    }

    private float colStep() {
        // a bit wider than the visible strip for four branches: the tree can be dragged sideways
        return Math.min(150f, (treeRight() - treeLeft() - 30f) / Math.max(1, branches - 1));
    }

    /** How far the tree can be dragged sideways (0 = the whole tree fits the strip). */
    private float panLimitX() {
        float content = (branches - 1) * 0.5f * colStep() + 54f;
        float region = (treeRight() - treeLeft()) * 0.5f;
        return Math.max(0f, content - region + 4f);
    }

    private float nodeX(TreeDef.Node n) {
        return viewCx() + (n.branch - (branches - 1) * 0.5f) * colStep();
    }

    private float nodeY(TreeDef.Node n) {
        return rootY() + n.tier * TIER_STEP;
    }

    private float parentX(TreeDef.Node n) {
        TreeDef.Node p = def.node(n.parent);
        return p == null ? viewCx() : nodeX(p);
    }

    private float parentY(TreeDef.Node n) {
        TreeDef.Node p = def.node(n.parent);
        return p == null ? rootY() : nodeY(p);
    }

    private float btnX() {
        return panelX() + 10f;
    }

    private float btnW() {
        return PANEL_W - 20f;
    }

    private static boolean inRect(float mx, float my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private float[] sigilRowRect(int i) {
        float top = SIGIL_LIST_TOP - i * SIGIL_ROW_STEP;
        return new float[]{panelX() + 10f, top - SIGIL_ROW_H, PANEL_W - 20f, SIGIL_ROW_H};
    }

    private float sealX(int i) {
        return SEAL_X0 + i * SEAL_GAP;
    }

    /** True when the pointer is on seal tablet {@code i} of the shelf. */
    private boolean onSeal(int i, float mx, float my) {
        float dx = mx - sealX(i), dy = my - SEAL_Y;
        float half = SEAL_SZ * 0.5f + 4f;
        return Math.abs(dx) <= half && Math.abs(dy) <= half;
    }

    private float tabW() {
        return Math.max(56f, Math.min(TAB_MAX_W, (panelX() - 8f - BACK_W - 4f - 6f - (TABS - 1) * TAB_GAP) / TABS));
    }

    private float tabX0() {
        float total = TABS * tabW() + (TABS - 1) * TAB_GAP;
        float left = BACK_X + BACK_W + 6f;
        float free = panelX() - 6f - left - total;
        return left + Math.max(0f, free * 0.5f);
    }

    private float tabX(int i) {
        return tabX0() + i * (tabW() + TAB_GAP);
    }

    // ---- summary tab layout: centre block (weapon, battle slots, 4x3 bag) + big hero showcase with armour slots ----

    private float sumTop() {
        return 314f;
    }

    private float mainW() {
        return treeRight() - treeLeft();
    }

    private boolean compact() {
        return mainW() < 380f;
    }

    private float sumGap() {
        return compact() ? 4f : 5f;
    }

    // --- centre column: big weapon cell on top, four battle slots in a row, 4x3 bag under them ---
    private float bagCellSize() {
        return compact() ? 36f : 42f;
    }

    private float slotCellSize() {
        return bagCellSize();
    }

    private float centreX() {
        return treeLeft();
    }

    private float gridW() {
        return bagCellSize() * 4f + sumGap() * 3f;
    }

    private float weaponCellH() {
        return compact() ? 50f : 58f;
    }

    private float[] weaponCellRect() {
        return new float[]{centreX(), sumTop() - weaponCellH(), gridW(), weaponCellH()};
    }

    private float slotsCaptionY() {
        return sumTop() - weaponCellH() - 10f;
    }

    private float[] slotCardRect(int k) {
        float s = slotCellSize(), gap = sumGap();
        return new float[]{centreX() + k * (s + gap), slotsCaptionY() - 11f - s, s, s};
    }

    private float bagCaptionY() {
        return slotCardRect(0)[1] - 10f;
    }

    /** Bag cell rect {x, y, w, h} for cell 0..11: 4 columns x 3 rows, the columns line up with the battle slots. */
    private float[] bagCellRect(int i) {
        float cs = bagCellSize(), gap = sumGap();
        int col = i % 4, row = i / 4;
        float top = bagCaptionY() - 11f - row * (cs + gap);
        return new float[]{centreX() + col * (cs + gap), top - cs, cs, cs};
    }

    // --- right column: a big hero showcase (like Minecraft) and, beside the hero, four square armour slots ---
    private float heroScale() {
        return compact() ? 8f : 9f;
    }

    private float heroPadX() {
        return compact() ? 3f : 8f;
    }

    private float heroPadBottom() {
        return compact() ? 5f : 6f;
    }

    private float heroBoxW() {
        return 16f * heroScale() + heroPadX() * 2f;
    }

    private float heroBoxH() {
        return 20f * heroScale() + heroPadBottom() + (compact() ? 3f : 5f);
    }

    private float armorCellSize() {
        return compact() ? 25f : 30f;
    }

    private float armorMiniSize() {
        return compact() ? 14f : 16f;
    }

    private float armorColGap() {
        return compact() ? 4f : 5f;
    }

    private float armorMiniGap() {
        return compact() ? 2f : 3f;
    }

    private float heroZoneW() {
        return heroBoxW() + armorColGap() + armorCellSize() + armorMiniGap() + armorMiniSize();
    }

    private float heroZoneX() {
        return treeRight() - heroZoneW();
    }

    private float heroBoxX() {
        return heroZoneX();
    }

    private float heroBoxTop() {
        return sumTop();
    }

    private float heroBoxBottom() {
        return heroBoxTop() - heroBoxH();
    }

    private float heroX() {
        return heroBoxX() + heroPadX();
    }

    private float heroY() {
        return heroBoxBottom() + heroPadBottom();
    }

    private float armorColX() {
        return heroBoxX() + heroBoxW() + armorColGap();
    }

    /**
     * Armour cell rect {x, y, w, h} for slot 0..3 (head, body, legs, boots). The head slot sits beside
     * the hero's head, the body slot beside the torso; the legs and boots slots are stacked at the
     * bottom of the showcase next to the hero's legs and feet (they are too close for full-size cells).
     */
    private float[] armorCellRect(int s) {
        float cs = armorCellSize(), sc = heroScale(), bottom = heroBoxBottom();
        float bootsCy = bottom + 1f + cs * 0.5f;
        float legsCy = bootsCy + cs + 1f;
        float cy;
        switch (s) {
            case 0: cy = heroY() + 15.5f * sc; break; // head
            case 1: cy = heroY() + 8.5f * sc; break;  // torso
            case 2: cy = legsCy; break;               // legs
            default: cy = bootsCy; break;             // boots
        }
        return new float[]{armorColX(), cy - cs * 0.5f, cs, cs};
    }

    /** Small square enchantment slot right beside an armour cell. */
    private float[] armorMiniRect(int s) {
        float[] r = armorCellRect(s);
        float ms = armorMiniSize();
        return new float[]{r[0] + r[2] + armorMiniGap(), r[1] + (r[3] - ms) * 0.5f, ms, ms};
    }

    /** Weapon switch chevron rect {x, y, w, h} (0 = left "<", 1 = right ">"). */
    private float[] weaponArrowRect(int a) {
        float w = 14f, h = 18f;
        float x;

        // the root name is drawn to the right of the medallion; the chevrons follow the name
        float right = rootNameEndX() + 4f;
        x = right + a * (w + 2f);
        return new float[]{x, rootY() - h * 0.5f, w, h};
    }

    private String weaponRootName() {
        Items.Def w = Items.byId(Items.equippedWeapon(game.run));
        if (w == null) return game.loc.t("item.hands.name");
        String name = game.loc.t(w.nameKey);
        layout.setText(game.fonts.small, name);
        if (rootNameX() + layout.width + 38f > treeRight()) {
            name = game.loc.t(w.shortKey);
            layout.setText(game.fonts.small, name);
            if (rootNameX() + layout.width + 38f > treeRight()) name = game.loc.t(w.nameKey);
        }
        return name;
    }

    private BitmapFont rootNameFont() {
        String s = weaponRootName();
        layout.setText(game.fonts.small, s);
        return rootNameX() + layout.width + 38f > treeRight() ? game.fonts.tiny : game.fonts.small;
    }

    private float rootNameX() {
        return viewCx() + ROOT_R + 7f;
    }

    private float rootNameEndX() {
        String s = weaponRootName();
        BitmapFont f = rootNameFont();
        layout.setText(f, s);
        return rootNameX() + layout.width;
    }

    // =========================================================================
    // Small helpers
    // =========================================================================

    /** Colour of an orb kind: 0..3 elements in data order, 4 = orb of power, 5 = dark orb. */
    private Color orbColor(int kind) {
        if (kind == TreeDef.POWER_SLOT) return POWER_ORB;
        if (kind == 5) return DARK_ORB;
        String id = kind >= 0 && kind < game.data.elements.size() ? game.data.elements.get(kind).id : "fire";
        return Colors.hex(elementColorHex(id));
    }

    private String elementColorHex(String id) {
        if ("dark".equals(id)) return OrbCrafting.DARK_HEX;
        for (int i = 0; i < game.data.elements.size(); i++) {
            if (game.data.elements.get(i).id.equals(id)) return game.data.elements.get(i).color;
        }
        return "#ff8a33";
    }

    private String orbSpriteName(int kind) {
        if (kind == TreeDef.POWER_SLOT) return "power";
        if (kind == 5) return "dark";
        return kind >= 0 && kind < game.data.elements.size() ? game.data.elements.get(kind).id : "fire";
    }

    /** The in-game orb sprite, optionally with a tiny mote orbiting it (each orb kind has its own colour). */
    private void drawOrb(int kind, float cx, float cy, float size, float alpha, boolean mote) {
        int frame = (int) (wallTime * 6f);
        batch.setColor(1f, 1f, 1f, alpha);
        batch.draw(game.art.orbRegion(orbSpriteName(kind), frame), Math.round(cx - size * 0.5f), Math.round(cy - size * 0.5f),
                Math.round(size), Math.round(size));
        batch.setColor(Color.WHITE);
        if (!mote) return;
        float speed = 1.3f + kind * 0.21f;
        float a = wallTime * speed + kind * 1.73f;
        float mx = cx + MathUtils.cos(a) * size * 0.68f;
        float my = cy + MathUtils.sin(a * (kind == 3 ? 2f : 1f)) * size * 0.5f;
        Color oc = orbColor(kind);
        Draw.rect(batch, game.art.white, Math.round(mx), Math.round(my), 1.5f, 1.5f, tmp.set(oc.r, oc.g, oc.b, 0.9f * alpha));
    }

    private float rand(float min, float max) {
        return min + rng.nextFloat() * (max - min);
    }

    private String roman(int n) {
        switch (n) {
            case 0: return "0";
            case 1: return "I";
            case 2: return "II";
            case 3: return "III";
            case 4: return "IV";
            default: return Integer.toString(n);
        }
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

    /**
     * Dev harness: fires the scripted clicks (--clicks) that are due, moving the forced cursor there.
     * An entry with a negative time ("m1.5:x,y") only moves the cursor (hover checks, no click).
     */
    private boolean devClick(float time) {
        if (options.devClickTimes == null) return false;
        boolean fired = false;
        while (devClickIdx < options.devClickTimes.length
                && time >= Math.abs(options.devClickTimes[devClickIdx])) {
            forcedMouseX = options.devClickX[devClickIdx];
            forcedMouseY = options.devClickY[devClickIdx];
            if (options.devClickTimes[devClickIdx] >= 0f) fired = true;
            devClickIdx++;
            updateMouse();
        }
        return fired;
    }

    // =========================================================================
    // Data helpers
    // =========================================================================

    /** Seals shown on the active tree tab: spells on the weapon tab, runes on the rune tab. */
    private ArrayList<String> beltSeals() {
        RunState run = game.run;
        if (activeTab == TAB_WEAPON) return Seals.weaponSeals(run, game.data);
        if (activeTab == TAB_RUNES) return Seals.runeSeals(run, game.data);
        return new ArrayList<>();
    }

    /** Seal whose details the panel shows: hovered one first, then the selected one. */
    private String focusedSealId() {
        ArrayList<String> belt = beltSeals();
        if (hoverSeal >= 0 && hoverSeal < belt.size()) return belt.get(hoverSeal);
        if (selectedSealId != null && belt.contains(selectedSealId)) return selectedSealId;
        return null;
    }

    private TreeDef.Node focusedNode() {
        if (hoverNodeId != null && !TreeDef.ROOT.equals(hoverNodeId)) return def.node(hoverNodeId);
        if (selectedId != null && !TreeDef.ROOT.equals(selectedId)) return def.node(selectedId);
        return null;
    }

    private boolean rootFocused() {
        return TreeDef.ROOT.equals(hoverNodeId) || (hoverNodeId == null && TreeDef.ROOT.equals(selectedId));
    }

    /** Node id under logical point (mx, my): a real node id, {@link TreeDef#ROOT} or null. */
    private String nodeAt(float mx, float my) {
        float dx = mx - viewCx(), dy = my - rootY();
        if (dx * dx + dy * dy <= (ROOT_R + 4f) * (ROOT_R + 4f)) return TreeDef.ROOT;
        for (TreeDef.Node n : def.nodes) {
            float ddx = mx - nodeX(n), ddy = my - nodeY(n);
            if (ddx * ddx + ddy * ddy <= (NODE_R + 4f) * (NODE_R + 4f)) return n.id;
        }
        return null;
    }

    /** What the panel's bottom button does for this node. */
    private int panelAction(TreeDef.Node n) {
        if (n == null) return PA_NONE;
        RunState run = game.run;
        if (n.socket && TreeDef.level(levels, n.id) >= 1) {
            return CoreTree.socketed(run, n.id) != null ? PA_UNSOCKET : PA_NONE;
        }
        switch (TreeDef.canBuy(run, levels, n)) {
            case TreeDef.RESULT_OK: return PA_BUY;
            case TreeDef.RESULT_MAXED: return PA_MAX;
            case TreeDef.RESULT_LOCKED: return PA_LOCKED;
            default: return PA_NO_ORBS;
        }
    }

    /** Slot card id (spell or rune in one of the four battle slots), null for an empty slot. */
    private String[] slotIds() {
        String[] sp = Loadout.spellIds(game.run, game.data);
        String[] rn = Loadout.runeIds(game.run, game.data);
        return new String[]{sp.length > 0 ? sp[0] : null, sp.length > 1 ? sp[1] : null,
                rn.length > 0 ? rn[0] : null, rn.length > 1 ? rn[1] : null};
    }

    /** Learned items that can go into the battle slot kind (0 = spells, 1 = runes). */
    private ArrayList<String> knownFor(boolean runes) {
        return runes ? Loadout.knownRunes(game.run, game.data) : Loadout.knownSpells(game.run, game.data);
    }

    /** Bag cell index -> item id, or null for an empty cell. */
    private String bagIdAt(int cell) {
        ArrayList<Items.Cell> cells = Items.cells(game.run);
        return cell >= 0 && cell < cells.size() ? cells.get(cell).id : null;
    }

    /** Rows of the weapon switcher panel (all weapons in registry order). */
    private ArrayList<String> weaponRows() {
        ArrayList<String> out = new ArrayList<>();
        for (Items.Def d : Items.all()) if (d.weapon()) out.add(d.id);
        return out;
    }

    /** Rows of the armour switcher panel: pieces of the slot the run owns (equipped or in the bag). */
    private ArrayList<String> armorRows(int slot) {
        ArrayList<String> out = new ArrayList<>();
        String eq = Items.equippedArmor(game.run, slot);
        if (eq != null) out.add(eq);
        for (Items.Def d : Items.all()) {
            if (d.armor() && d.armorSlot == slot && !d.id.equals(eq) && Items.count(game.run, d.id) > 0) out.add(d.id);
        }
        return out;
    }

    private boolean weaponOwned(String id) {
        RunState run = game.run;
        return id.equals(Items.equippedWeapon(run)) || Items.count(run, id) > 0;
    }

    /** Seal colour: the colour of the element the knowledge belongs to (dark = violet). */
    private Color sealColor(String id, Color out) {
        String el = null;
        SpellDef sp = Teaching.spellOrNull(game.data, id);
        if (sp != null) el = sp.element;
        RuneDef rn = Teaching.runeOrNull(game.data, id);
        if (rn != null) el = rn.element;
        Color c = Colors.hex(elementColorHex(el == null ? "fire" : el));
        return out.set(c.r, c.g, c.b, 1f);
    }

    /** Descriptive stat label for the totals sheets ("Move speed") with the short tree label as fallback. */
    private String totalLabel(String statId) {
        String k = "tree.total." + statId;
        String v = game.loc.t(k);
        return v.equals(k) ? game.loc.t("tree.short." + statId) : v;
    }

    private String idName(String id) {
        SpellDef sp = Teaching.spellOrNull(game.data, id);
        if (sp != null) return game.loc.t(sp.nameKey);
        RuneDef rn = Teaching.runeOrNull(game.data, id);
        return rn != null ? game.loc.t(rn.nameKey) : "";
    }

    /** True when the seal can be cognized right now at the desk the hero sits at. */
    private boolean canCognizeHere(String id) {
        Seals.Seal seal = Seals.forId(game.data, id);
        if (seal == null) return false;
        if (seal.rune && deskMode != DESK_RUNES) return false;
        if (!seal.rune && deskMode != DESK_WEAPON) return false;
        return Seals.state(game.run, game.data, id) == Seals.ST_AVAILABLE;
    }

    // =========================================================================
    // Hover + clicks
    // =========================================================================

    private void updateHover() {
        hoverBack = inRect(mouseX, mouseY, BACK_X, BACK_Y, BACK_W, BACK_H);
        hoverTab = -1;
        for (int i = 0; i < TABS; i++) {
            if (inRect(mouseX, mouseY, tabX(i), TAB_Y, tabW(), TAB_H)) hoverTab = i;
        }
        float px = panelX();
        hoverPanel = mouseX >= px && mouseX <= px + PANEL_W && mouseY >= PANEL_Y && mouseY <= PANEL_Y + PANEL_H;
        hoverButton = false;
        hoverSigil = -1;
        hoverSlot = -1;
        hoverGear = -1;
        hoverBag = -1;
        hoverGearRow = -1;
        hoverSlotRow = -1;
        hoverWeaponRow = -1;
        hoverWeaponArrow = -1;
        hoverSeal = -1;
        hoverNodeId = null;
        if (cogId != null) return;

        if (summaryTab()) {
            if (hoverTab < 0 && !hoverBack) {
                for (int k = 0; k < 4; k++) {
                    float[] r = slotCardRect(k);
                    if (inRect(mouseX, mouseY, r[0], r[1], r[2], r[3])) hoverSlot = k;
                }
                float[] wr = weaponCellRect();
                if (inRect(mouseX, mouseY, wr[0], wr[1], wr[2], wr[3])) hoverGear = 4;
                for (int s = 0; s < 4; s++) {
                    float[] r = armorCellRect(s);
                    float[] mr = armorMiniRect(s);
                    if (inRect(mouseX, mouseY, r[0], r[1], r[2], r[3]) || inRect(mouseX, mouseY, mr[0], mr[1], mr[2], mr[3])) hoverGear = s;
                }
                for (int i = 0; i < Items.CAPACITY; i++) {
                    float[] r = bagCellRect(i);
                    if (inRect(mouseX, mouseY, r[0], r[1], r[2], r[3])) hoverBag = i;
                }
                // hovering another target drops the previous selection: hover always wins and the
                // old selection highlight is cleared; the same target keeps its selection (click-click cycles)
                if (hoverSlot >= 0 && selectedSlot != hoverSlot) {
                    selectedSlot = -1;
                    selectedGear = -1;
                }
                if (hoverGear >= 0 && selectedGear != hoverGear) {
                    selectedGear = -1;
                    selectedSlot = -1;
                }
                if (hoverBag >= 0) {
                    selectedSlot = -1;
                    selectedGear = -1;
                }
            }
            if (hoverPanel && hoverSlot < 0 && hoverGear < 0 && hoverBag < 0 && hoverTab < 0) {
                if (selectedSlot >= 0) {
                    ArrayList<String> known = knownFor(selectedSlot >= 2);
                    for (int i = 0; i < known.size(); i++) {
                        float[] r = slotRowRect(i);
                        if (inRect(mouseX, mouseY, r[0], r[1], r[2], r[3])) hoverSlotRow = i;
                    }
                } else if (selectedGear >= 0) {
                    ArrayList<String> rows = selectedGear == 4 ? weaponRows() : armorRows(selectedGear);
                    for (int i = 0; i < rows.size(); i++) {
                        float[] r = gearRowRect(i);
                        if (inRect(mouseX, mouseY, r[0], r[1], r[2], r[3])) hoverGearRow = i;
                    }
                }
            }
            return;
        }

        // tree tabs: seal belt, weapon chevrons and nodes (only inside the tree strip, never under the panel)
        if (hoverTab < 0 && !hoverBack && !(panDown && panMoved) && mouseX < panelX() - 2f) {
            ArrayList<String> belt = beltSeals();
            for (int i = 0; i < belt.size(); i++) {
                if (onSeal(i, mouseX, mouseY)) hoverSeal = i;
            }
            if (hoverSeal < 0 && activeTab == TAB_WEAPON) {
                for (int a = 0; a < 2; a++) {
                    float[] r = weaponArrowRect(a);
                    if (inRect(mouseX, mouseY, r[0], r[1], r[2], r[3])) hoverWeaponArrow = a;
                }
            }
            if (hoverSeal < 0 && hoverWeaponArrow < 0) hoverNodeId = nodeAt(mouseX, mouseY);
        }
        if (hoverPanel && hoverSeal < 0 && hoverNodeId == null) {
            String fs = focusedSealId();
            if (fs != null) {
                if (canCognizeHere(fs) && inRect(mouseX, mouseY, btnX(), BTN_Y, btnW(), BTN_H)) hoverButton = true;
            } else {
                TreeDef.Node n = focusedNode();
                if (n == null) {
                    if (rootFocused() && activeTab == TAB_WEAPON) {
                        ArrayList<String> rows = weaponRows();
                        for (int i = 0; i < rows.size(); i++) {
                            float[] r = weaponRowRect(i);
                            if (inRect(mouseX, mouseY, r[0], r[1], r[2], r[3])) hoverWeaponRow = i;
                        }
                    }
                } else {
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
    }

    private boolean cursorActive() {
        if (cogId != null) return false;
        if (hoverBack || hoverTab >= 0 || hoverNodeId != null || hoverSigil >= 0) return true;
        if (hoverSlot >= 0 || hoverGear >= 0 || hoverBag >= 0 || hoverSeal >= 0) return true;
        if (hoverWeaponArrow >= 0 || hoverWeaponRow >= 0 || hoverGearRow >= 0 || hoverSlotRow >= 0) return true;
        if (hoverButton) {
            String fs = focusedSealId();
            if (fs != null) return canCognizeHere(fs);
            int act = panelAction(focusedNode());
            return act == PA_BUY || act == PA_UNSOCKET;
        }
        return false;
    }

    // ---- panel row rects (shared by hover, drawing and clicks) --------------------------

    /** Learned-item row in the slot panel {x, y, w, h}. */
    private float[] slotRowRect(int i) {
        float top = PANEL_HEAD_Y - 59f - i * 25f;
        return new float[]{panelX() + 10f, top - 23f, PANEL_W - 20f, 23f};
    }

    /** Row of the weapon / armour switcher panel {x, y, w, h}. */
    private float[] gearRowRect(int i) {
        float top = gearRowsTop() - i * 24f;
        return new float[]{panelX() + 10f, top - 22f, PANEL_W - 20f, 22f};
    }

    private float[] weaponRowRect(int i) {
        return gearRowRect(i);
    }

    private float gearRowsTop() {
        return PANEL_HEAD_Y - 85f;
    }

    // =========================================================================
    // Render
    // =========================================================================

    /** Panning of the tree layer (no zoom): arrows / WASD, or dragging the empty tree strip with LMB or RMB. */
    private void updatePan(float dt, boolean lmb) {
        float kx = 0f, ky = 0f;
        if (Gdx.input.isKeyPressed(Input.Keys.LEFT) || Gdx.input.isKeyPressed(Input.Keys.A)) kx -= 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.RIGHT) || Gdx.input.isKeyPressed(Input.Keys.D)) kx += 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.UP) || Gdx.input.isKeyPressed(Input.Keys.W)) ky += 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.DOWN) || Gdx.input.isKeyPressed(Input.Keys.S)) ky -= 1f;
        if (kx != 0f || ky != 0f) {
            panTX -= kx * 170f * dt;
            panTY -= ky * 130f * dt;
        }
        boolean rmb = Gdx.input.isButtonPressed(Input.Buttons.RIGHT);
        boolean pressed = lmb && !prevLmb;
        boolean rmbPressed = rmb && !prevRmb;
        prevRmb = rmb;
        boolean inTree = mouseX >= treeLeft() && mouseX <= treeRight() && mouseY >= TREE_BOTTOM && mouseY <= TREE_TOP;
        if ((pressed || rmbPressed) && inTree && hoverNodeId == null && hoverSeal < 0 && hoverWeaponArrow < 0
                && !hoverPanel && hoverTab < 0 && !hoverBack) {
            panDown = true;
            panMoved = false;
            panGrabX = mouseX;
            panGrabY = mouseY;
            panGrabPanX = panTX;
            panGrabPanY = panTY;
        }
        if (panDown) {
            if (!lmb && !rmb) {
                panDown = false;
                panMoved = false;
            } else {
                float dx = mouseX - panGrabX, dy = mouseY - panGrabY;
                if (!panMoved && dx * dx + dy * dy > 9f) panMoved = true;
                if (panMoved) {
                    panTX = panGrabPanX + dx;
                    panTY = panGrabPanY + dy;
                }
            }
        }
        float lim = panLimitX();
        panTX = Math.max(-lim, Math.min(lim, panTX));
        panTY = Math.max(-3f, Math.min(3f, panTY));
        float k = 1f - (float) Math.exp(-16f * dt);
        panX += (panTX - panX) * k;
        panY += (panTY - panY) * k;
        if (Math.abs(panTX - panX) < 0.05f) panX = panTX;
        if (Math.abs(panTY - panY) < 0.05f) panY = panTY;
    }

    @Override
    public void render(float delta) {
        float dt = Math.min(delta, 0.05f);
        wallTime += dt;
        viewWidth = viewport.updateToWindow(Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), false);
        updateMouse();
        boolean scripted = devClick(wallTime);
        if (scripted) updateMouse();
        if (treeTab() && cogId == null) updatePan(dt, Gdx.input.isButtonPressed(Input.Buttons.LEFT));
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
        boolean released = !lmb && prevLmb;
        prevLmb = lmb && !scripted;

        if (cogId != null) {
            updateCognition(dt, lmb, clicked, released, Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE));
            if (toastTimer > 0f) toastTimer -= dt;
            fx.update(dt);
            renderFrame();
            handleScreenshot();
            return;
        }

        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE) || Gdx.input.isKeyJustPressed(Input.Keys.F)
                || Gdx.input.isKeyJustPressed(Input.Keys.T)) {
            leave();
            return;
        }
        if (clicked && handleClick()) return;

        if (toastTimer > 0f) toastTimer -= dt;

        // drifting embers over the window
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

    /** Returns true when the screen was left (the caller must stop touching this instance). */
    private boolean handleClick() {
        if (left) return true;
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
        if (summaryTab()) {
            handleSummaryClick();
            return false;
        }
        // weapon root chevrons
        if (hoverWeaponArrow >= 0) {
            cycleWeapon(hoverWeaponArrow == 0 ? -1 : 1);
            return false;
        }
        if (hoverSeal >= 0) {
            ArrayList<String> belt = beltSeals();
            if (hoverSeal < belt.size()) {
                String id = belt.get(hoverSeal);
                selectedSealId = id.equals(selectedSealId) ? null : id;
                selectedId = null;
                game.audio.play("ui_switch", 0.3f, 1.05f);
                updateHover();
            }
            return false;
        }
        if (hoverNodeId != null) {
            clickNode(hoverNodeId);
            return false;
        }
        if (hoverButton) {
            String fs = focusedSealId();
            if (fs != null) {
                if (canCognizeHere(fs)) startCognition(fs);
                else game.audio.play("ui_switch", 0.3f, 0.55f);
            } else {
                doPanelAction(focusedNode());
            }
            return false;
        }
        if (hoverWeaponRow >= 0) {
            ArrayList<String> rows = weaponRows();
            if (hoverWeaponRow < rows.size()) switchWeapon(rows.get(hoverWeaponRow));
            return false;
        }
        if (hoverSigil >= 0) {
            TreeDef.Node n = focusedNode();
            ArrayList<SigilData> free = CoreTree.freeSigils(game.run);
            if (n != null && hoverSigil < free.size()) socketSigil(n, free.get(hoverSigil));
            return false;
        }
        // click on the empty tree area clears the selection (panel returns to the totals sheet)
        if (mouseX >= treeLeft() && mouseX <= treeRight() && mouseY >= 44f && mouseY <= 322f) {
            if (selectedId != null || selectedSealId != null) game.audio.play("ui_switch", 0.25f, 0.95f);
            selectedId = null;
            selectedSealId = null;
        }
        return false;
    }

    // =========================================================================
    // Summary tab actions
    // =========================================================================

    private void handleSummaryClick() {
        if (hoverSlot >= 0) {
            int k = hoverSlot;
            if (selectedSlot == k) {
                // second click on the selected slot: cycle to the next learned item of its kind
                cycleSlot(k);
            } else {
                selectedSlot = k;
                selectedGear = -1;
                game.audio.play("ui_switch", 0.3f, 1.05f);
            }
            updateHover();
            return;
        }
        if (hoverGear >= 0) {
            if (selectedGear == hoverGear && hoverGear < 4) {
                // second click on the selected armour slot: put the piece back into the bag
                if (Items.unequipArmor(game.run, hoverGear)) {
                    game.run.save();
                    game.audio.play("ui_switch", 0.45f, 0.95f);
                    toast(game.loc.t("hero.toast.unequipped"), true);
                } else {
                    game.audio.play("ui_switch", 0.3f, 0.55f);
                    toast(game.loc.t("hero.toast.bagFull"), false);
                }
            } else if (selectedGear == hoverGear && hoverGear == 4) {
                if (Items.equipWeapon(game.run, Items.HANDS)) {
                    game.run.save();
                    game.audio.play("ui_switch", 0.45f, 0.95f);
                    toast(game.loc.f("hero.toast.weapon", game.loc.t("item.hands.name")), true);
                }
            } else {
                selectedGear = hoverGear;
                selectedSlot = -1;
                game.audio.play("ui_switch", 0.3f, 1.05f);
            }
            updateHover();
            return;
        }
        if (hoverBag >= 0) {
            String id = bagIdAt(hoverBag);
            if (id != null) useBagItem(id);
            updateHover();
            return;
        }
        if (hoverSlotRow >= 0 && selectedSlot >= 0) {
            ArrayList<String> known = knownFor(selectedSlot >= 2);
            if (hoverSlotRow < known.size()) assignSlot(selectedSlot, known.get(hoverSlotRow));
            return;
        }
        if (hoverGearRow >= 0 && selectedGear >= 0) {
            if (selectedGear == 4) {
                ArrayList<String> rows = weaponRows();
                if (hoverGearRow < rows.size()) switchWeapon(rows.get(hoverGearRow));
            } else {
                ArrayList<String> rows = armorRows(selectedGear);
                if (hoverGearRow < rows.size()) {
                    String id = rows.get(hoverGearRow);
                    boolean equipped = id.equals(Items.equippedArmor(game.run, selectedGear));
                    boolean ok = equipped ? Items.unequipArmor(game.run, selectedGear) : Items.equipArmor(game.run, id);
                    if (ok) {
                        game.run.save();
                        game.audio.play("orb_pickup", 0.5f, 1.04f);
                        toast(game.loc.f(equipped ? "hero.toast.unequippedItem" : "hero.toast.equipped",
                                game.loc.t(Items.byId(id).nameKey)), true);
                    } else {
                        game.audio.play("ui_switch", 0.3f, 0.55f);
                        toast(game.loc.t("hero.toast.bagFull"), false);
                    }
                }
            }
            updateHover();
            return;
        }
        // click on the hero card or empty space: back to the totals sheet
        if (selectedSlot >= 0 || selectedGear >= 0) {
            selectedSlot = -1;
            selectedGear = -1;
            game.audio.play("ui_switch", 0.25f, 0.95f);
            updateHover();
        }
    }

    private void cycleSlot(int k) {
        boolean runes = k >= 2;
        ArrayList<String> known = knownFor(runes);
        if (known.size() < 2) {
            game.audio.play("ui_switch", 0.3f, 0.7f);
            return;
        }
        String[] cur = slotIds();
        int idx = known.indexOf(cur[k]);
        String next = known.get((idx + 1) % known.size());
        assignSlot(k, next);
        selectedSlot = k;
    }

    private void assignSlot(int k, String id) {
        RunState run = game.run;
        boolean ok = k < 2 ? Loadout.setSpell(run, game.data, k, id) : Loadout.setRune(run, game.data, k - 2, id);
        if (ok) {
            run.save();
            game.audio.play("orb_pickup", 0.5f, 1.05f);
            toast(game.loc.f("slots.toast.set", k + 1, idName(id)), true);
            burst(centreX() + gridW() * 0.5f, slotCardRect(k)[1] + 28f, ca.set(1f, 0.84f, 0.52f, 1f), 10);
        } else {
            game.audio.play("ui_switch", 0.3f, 0.95f);
        }
        updateHover();
    }

    /** Click on a bag cell: equip a weapon / armour piece or use a consumable; the item leaves the bag. */
    private void useBagItem(String id) {
        Items.Def d = Items.byId(id);
        if (d == null) return;
        RunState run = game.run;
        if (d.weapon()) {
            if (Items.equipWeapon(run, id)) {
                run.save();
                game.audio.play("orb_pickup", 0.5f, 1.02f);
                toast(game.loc.f("hero.toast.weapon", game.loc.t(d.nameKey)), true);
            } else {
                game.audio.play("ui_switch", 0.3f, 0.55f);
            }
        } else if (d.armor()) {
            if (Items.equipArmor(run, id)) {
                run.save();
                game.audio.play("orb_pickup", 0.5f, 1.04f);
                toast(game.loc.f("hero.toast.equipped", game.loc.t(d.nameKey)), true);
            } else {
                game.audio.play("ui_switch", 0.3f, 0.55f);
            }
        } else if (d.consumable()) {
            int left = Items.remainingUses(run, id);
            if (left <= 0) {
                game.audio.play("ui_switch", 0.3f, 0.55f);
                toast(game.loc.t("hero.toast.noUse"), false);
            } else if (Items.use(run, id)) {
                run.save();
                game.audio.play("orb_power", 0.6f, 1.08f);
                String gain = Items.APPLE.equals(id) ? game.loc.f("hero.toast.hp", Items.APPLE_HP)
                        : game.loc.f("hero.toast.mana", Items.BREAD_MANA);
                toast(game.loc.f("hero.toast.used", game.loc.t(d.nameKey), gain), true);
            }
        }
    }

    // =========================================================================
    // Tree tab actions
    // =========================================================================

    private void clickNode(String id) {
        selectedSealId = null;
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

    // ---- weapons ---------------------------------------------------------------------------

    /** Cycles the equipped weapon through the owned ones (direction -1 / +1). */
    private void cycleWeapon(int dir) {
        ArrayList<String> rows = weaponRows();
        ArrayList<String> owned = new ArrayList<>();
        for (String id : rows) if (weaponOwned(id)) owned.add(id);
        if (owned.size() < 2) {
            game.audio.play("ui_switch", 0.3f, 0.65f);
            toast(game.loc.t("hero.weaponOnlyOne"), false);
            return;
        }
        String cur = Items.equippedWeapon(game.run);
        int idx = owned.indexOf(cur);
        String next = owned.get(Math.floorMod(idx + dir, owned.size()));
        switchWeapon(next);
    }

    /** Equips a weapon by id from the root panel list (must be owned). */
    private void switchWeapon(String id) {
        RunState run = game.run;
        Items.Def d = Items.byId(id);
        if (d == null) return;
        if (!weaponOwned(id)) {
            game.audio.play("ui_switch", 0.3f, 0.55f);
            toast(game.loc.t("hero.weaponNotOwned"), false);
            return;
        }
        if (id.equals(Items.equippedWeapon(run))) {
            game.audio.play("ui_switch", 0.25f, 0.95f);
            return;
        }
        if (Items.equipWeapon(run, id)) {
            run.save();
            game.audio.play("orb_pickup", 0.55f, 1.02f);
            toast(game.loc.f("hero.toast.weapon", game.loc.t(d.nameKey)), true);
            burst(viewCx(), rootY(), ca.set(1f, 0.84f, 0.52f, 1f), 12);
            updateHover();
        } else {
            game.audio.play("ui_switch", 0.3f, 0.6f);
            toast(game.loc.t("hero.toast.bagFull"), false);
        }
    }

    // =========================================================================
    // Seal cognition (tracing overlay)
    // =========================================================================

    private float cogToX(float nx) {
        return viewWidth * 0.5f + (nx - 0.5f) * COG_SIZE;
    }

    private float cogToY(float ny) {
        return COG_Y + (ny - 0.5f) * COG_SIZE;
    }

    private void startCognition(String id) {
        Seals.Seal seal = Seals.forId(game.data, id);
        if (seal == null) return;
        cogId = id;
        cogState = COG_READY;
        cogPoints.clear();
        cogSuccess = false;
        cogSparkTimer = 0f;
        cogEndTimer = 0f;
        cogDemoAt = wallTime + 0.55f;
        prevLmb = Gdx.input.isButtonPressed(Input.Buttons.LEFT);
        game.audio.play("ui_switch", 0.45f, 1.08f);
    }

    private void updateCognition(float dt, boolean lmb, boolean clicked, boolean released, boolean esc) {
        Seals.Seal seal = Seals.forId(game.data, cogId);
        if (seal == null) {
            cogId = null;
            return;
        }
        if (options.sealDemo) {
            updateCogDemo(dt, seal);
            return;
        }
        if (cogState == COG_RESULT) {
            cogEndTimer -= dt;
            if (cogEndTimer <= 0f) {
                if (cogSuccess) {
                    cogId = null;
                } else {
                    cogState = COG_READY;
                    cogPoints.clear();
                }
            }
            return;
        }
        if (esc) {
            if (cogState == COG_DRAWING) {
                cogState = COG_READY;
                cogPoints.clear();
                game.audio.play("ui_switch", 0.4f, 0.7f);
            } else {
                cogId = null;
                game.audio.play("ui_switch", 0.4f, 0.85f);
            }
            return;
        }
        if (cogState == COG_READY) {
            if (clicked) {
                float sx = cogToX(seal.glyph[0][0]), sy = cogToY(seal.glyph[0][1]);
                float dx = mouseX - sx, dy = mouseY - sy;
                if (dx * dx + dy * dy <= 19f * 19f) {
                    cogState = COG_DRAWING;
                    cogPoints.clear();
                    cogPoints.add(new float[]{mouseX, mouseY});
                    cogStart = wallTime;
                    cogSparkTimer = 0f;
                    game.audio.play("rune_draw", 0.5f, 1.12f);
                } else {
                    game.audio.play("ui_switch", 0.3f, 0.7f);
                }
            }
            return;
        }
        // drawing
        float elapsed = wallTime - cogStart;
        if (lmb) {
            if (cogPoints.isEmpty()) cogPoints.add(new float[]{mouseX, mouseY});
            float[] last = cogPoints.get(cogPoints.size() - 1);
            float dx = mouseX - last[0], dy = mouseY - last[1];
            if (dx * dx + dy * dy >= 1.4f * 1.4f) cogPoints.add(new float[]{mouseX, mouseY});
            cogSparkTimer -= dt;
            while (cogSparkTimer <= 0f) {
                cogSparkTimer += 0.045f;
                fx.ambient(mouseX + rand(-3f, 3f), mouseY + rand(-3f, 3f), rand(-8f, 8f), rand(6f, 22f),
                        rand(0.25f, 0.55f), 2f, 1f, rand(0.66f, 0.9f), 0.36f, 0.85f, true);
            }
        }
        if (released || elapsed >= seal.timeLimit) finishCognition(seal, elapsed, released);
    }

    private void finishCognition(Seals.Seal seal, float elapsed, boolean addMouse) {
        if (addMouse) cogPoints.add(new float[]{mouseX, mouseY});
        if (cogPoints.size() < 4) {
            cogState = COG_READY;
            cogPoints.clear();
            return;
        }
        float cx = viewWidth * 0.5f;
        float[][] drawn = new float[cogPoints.size()][2];
        for (int i = 0; i < drawn.length; i++) {
            drawn[i][0] = 0.5f + (cogPoints.get(i)[0] - cx) / COG_SIZE;
            drawn[i][1] = 0.5f + (cogPoints.get(i)[1] - COG_Y) / COG_SIZE;
        }
        com.learnmagic.gameplay.RuneMatcher.Result res = com.learnmagic.gameplay.RuneMatcher.evaluate(seal.glyph, drawn,
                elapsed, seal.timeLimit, seal.threshold);
        cogSuccess = res.success && Seals.cognize(game.run, game.data, seal.id);
        cogState = COG_RESULT;
        cogEndTimer = cogSuccess ? 1.5f : 1.25f;
        if (cogSuccess) {
            game.run.save();
            game.audio.play("orb_power", 0.75f, 1.1f);
            toast(game.loc.f("seal.toast.learned", game.loc.t(Teaching.nameKey(game.data, seal.id))), true);
            Color sc = sealColor(seal.id, ca);
            burst(cx, COG_Y, sc, 34);
            int idx = beltSeals().indexOf(seal.id);
            if (idx >= 0) burst(sealX(idx), SEAL_Y, sc, 14);
        } else {
            game.audio.play("rune_fail", 0.85f, 1f);
            fx.runeFail(cx, COG_Y);
        }
    }

    /** Dev/screenshot autopilot (--sealDemo): traces the seal with a light organic wobble. */
    private void updateCogDemo(float dt, Seals.Seal seal) {
        if (cogState == COG_READY) {
            if (wallTime >= cogDemoAt) {
                float[][] along = com.learnmagic.gameplay.RuneMatcher.resample(seal.glyph, 72);
                cogPoints.clear();
                for (int i = 0; i < along.length; i++) {
                    float wob = 0.0045f * MathUtils.sin(i * 0.52f) + 0.0022f * MathUtils.cos(i * 1.27f);
                    float wob2 = 0.0038f * MathUtils.sin(i * 0.45f + 1.1f);
                    cogPoints.add(new float[]{cogToX(along[i][0] + wob), cogToY(along[i][1] + wob2)});
                }
                cogState = COG_DRAWING;
                cogStart = wallTime;
                cogDemoRelease = wallTime + 0.95f;
                game.audio.play("rune_draw", 0.5f, 1.12f);
            }
        } else if (cogState == COG_DRAWING) {
            if (wallTime >= cogDemoRelease) finishCognition(seal, 0.95f, false);
        } else if (cogState == COG_RESULT) {
            cogEndTimer -= dt;
            if (cogEndTimer <= 0f) {
                if (cogSuccess) {
                    cogId = null;
                } else {
                    cogState = COG_READY;
                    cogPoints.clear();
                    cogDemoAt = wallTime + 0.6f;
                }
            }
        }
    }

    // =========================================================================
    // Leave / window helpers
    // =========================================================================

    private void leave() {
        if (left) return;
        left = true;
        game.run.save();
        if ("sandbox".equals(returnScene)) {
            game.switchScreen(new SandboxScreen(game, options));
        } else if (returnScene != null && InteriorMap.isInterior(returnScene)) {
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

        // warm backdrop: a big soft glow behind the content and the hearth under the tree root
        float pulse = 0.5f + 0.5f * MathUtils.sin(wallTime * 1.9f);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        batch.setColor(1f, 0.55f, 0.28f, 0.11f + 0.025f * pulse);
        batch.draw(game.art.glow, treeCx() - 215f, 170f - 215f, 430f, 430f);
        if (treeTab()) {
            batch.setColor(1f, 0.7f, 0.38f, 0.2f + 0.07f * pulse);
            batch.draw(game.art.glow, treeCx() - 52f, ROOT_Y - 52f, 104f, 104f);
        }
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        batch.setColor(1f, 1f, 1f, 0.62f);
        batch.draw(game.art.vignette, cx - viewWidth * 0.5f, 0f, viewWidth, VIEW_H);
        batch.setColor(Color.WHITE);

        if (treeTab()) {
            drawWatermark();
            drawEdges();
            drawNodeGlows();
            // ambient embers behind the medallions
            batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
            fx.drawAdditive(batch);
            batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
            drawRoot();
            for (TreeDef.Node n : def.nodes) drawNode(n);
            drawSealBelt();
        } else {
            batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
            fx.drawAdditive(batch);
            batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
            drawSummary();
        }

        drawBackButton();
        drawTabs();
        drawPanel();
        drawToast();
        if (cogId != null) {
            drawCognition();
            drawCursor();
        } else {
            drawCursor();
        }
        batch.end();
    }

    // ---- tree tabs -------------------------------------------------------------------------

    /** Faint engraved rings behind the tree, echoing the rune plate of the forge. */
    private void drawWatermark() {
        float cx = viewCx(), cy = 162f + panY;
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

    /** The root medallion: the Core/Rune root, or the equipped weapon on the Weapon tab. */
    private void drawRoot() {
        float x = viewCx(), y = rootY(), R = ROOT_R;
        float pulse = 0.5f + 0.5f * MathUtils.sin(wallTime * 2.6f);
        boolean hovered = TreeDef.ROOT.equals(hoverNodeId);
        boolean selected = TreeDef.ROOT.equals(selectedId) && hoverNodeId == null && selectedSealId == null;
        Draw.filledCircle(batch, game.art.white, x, y - 2f, R + 3f, tmp.set(0f, 0f, 0f, 0.35f));
        Draw.filledCircle(batch, game.art.white, x, y, R, tmp.set(0.10f, 0.075f, 0.10f, 1f));
        Draw.filledCircle(batch, game.art.white, x, y, R - 3.5f, tmp.set(0.17f, 0.12f, 0.125f, 0.95f));
        Draw.pixelCircle(batch, game.art.white, x, y, R, 2, tmp.set(1f, 0.82f, 0.5f, 0.95f));
        Draw.pixelCircle(batch, game.art.white, x, y, R + 3.5f, 1, tmp.set(1f, 0.82f, 0.5f, 0.22f + 0.18f * pulse));
        String icon = activeTab == TAB_WEAPON ? weaponIcon() : def.rootIcon;
        int ix = Math.round(x) - TreeIcons.SIZE / 2, iy = Math.round(y) - TreeIcons.SIZE / 2;
        TreeIcons.draw(batch, game.art.white, icon, ix, iy, ca.set(1f, 0.84f, 0.52f, 1f), cb.set(1f, 0.97f, 0.86f, 1f));
        if (hovered) Draw.pixelCircle(batch, game.art.white, x, y, R + 2.5f, 1, tmp.set(1f, 0.93f, 0.8f, 0.55f));
        if (selected) selectionRing(x, y, R + 2f);
        // name: always to the right of the medallion (leaves the bottom strip free for the seal belt)
        if (activeTab == TAB_WEAPON) {
            BitmapFont nf = rootNameFont();
            text(batch, nf, weaponRootName(), rootNameX(), y + 2f,
                    hovered || selected ? tmp.set(1f, 0.92f, 0.7f, 1f) : tmp.set(0.95f, 0.86f, 0.68f, 0.96f), true);
            for (int a = 0; a < 2; a++) drawWeaponArrow(a);
        } else {
            text(batch, game.fonts.small, game.loc.t(def.rootNameKey), rootNameX(), y + 1f,
                    hovered || selected ? tmp.set(1f, 0.92f, 0.7f, 1f) : tmp.set(0.95f, 0.86f, 0.68f, 0.96f), true);
        }
    }

    private String weaponIcon() {
        Items.Def w = Items.byId(Items.equippedWeapon(game.run));
        return w == null ? "hands" : w.icon;
    }

    private void drawWeaponArrow(int a) {
        float[] r = weaponArrowRect(a);
        boolean hov = hoverWeaponArrow == a;
        Draw.rect(batch, game.art.white, r[0], r[1], r[2], r[3], tmp.set(0.09f, 0.075f, 0.11f, hov ? 0.96f : 0.72f));
        Draw.frame(batch, game.art.white, r[0], r[1], r[2], r[3], 1f, hov ? tmp.set(1f, 0.84f, 0.5f, 0.9f) : tmp.set(0.6f, 0.52f, 0.44f, 0.4f));
        Color c = hov ? tmp.set(1f, 0.94f, 0.78f, 1f) : tmp.set(0.86f, 0.8f, 0.7f, 0.9f);
        int ix = Math.round(r[0] + r[2] * 0.5f), iy = Math.round(r[1] + r[3] * 0.5f);
        for (int k = 0; k < 3; k++) {
            int ox = a == 0 ? -k : k;
            Draw.rect(batch, game.art.white, ix + ox, iy + 2 - k, 1f, 1f, c);
            Draw.rect(batch, game.art.white, ix + ox, iy - 2 + k, 1f, 1f, c);
        }
    }

    private float nodeCostTagWidth(RunState run, TreeDef.Node n) {
        int[] v = TreeDef.costVector(run, n);
        int[] counts = new int[5];
        int np = 0;
        for (int i = 0; i < 4; i++) if (v[i] > 0) counts[np++] = v[i];
        if (n.costPower > 0) counts[np++] = n.costPower;
        if (np == 0) return 0f;
        float inner = 0f;
        for (int i = 0; i < np; i++) {
            layout.setText(game.fonts.tiny, Integer.toString(counts[i]));
            inner += 11f + layout.width + (i > 0 ? 4f : 0f);
        }
        return inner + 8f;
    }

    /** Price tag tucked over the bottom edge of a medallion: in-game orb sprites with counts, one level's price. */
    private void drawNodeCostTag(RunState run, TreeDef.Node n, float x, float y, float R, boolean dim, boolean owned) {
        int[] v = TreeDef.costVector(run, n);
        int[] kinds = new int[5];
        int[] counts = new int[5];
        int np = 0;
        for (int i = 0; i < 4; i++) {
            if (v[i] > 0) {
                kinds[np] = i;
                counts[np] = v[i];
                np++;
            }
        }
        if (n.costPower > 0) {
            kinds[np] = TreeDef.POWER_SLOT;
            counts[np] = n.costPower;
            np++;
        }
        if (np == 0) return;
        float[] partW = new float[np];
        float inner = 0f;
        for (int i = 0; i < np; i++) {
            layout.setText(game.fonts.tiny, Integer.toString(counts[i]));
            partW[i] = 9f + layout.width;
            inner += partW[i] + (i > 0 ? 3f : 0f);
        }
        float w = inner + 7f, h = 13f;
        float x0 = Math.round(x - w * 0.5f);
        // a tag of a node still inside the strip is nudged left at the panel edge so the price stays readable;
        // nodes dragged out of the strip are not drawn at all, so nothing piles up at the edge
        x0 = Math.max(treeLeft() + 2f, Math.min(panelX() - 2f - w, x0));
        float y0 = Math.round(y - R + 2f - h);
        Draw.rect(batch, game.art.white, x0, y0, w, h, tmp.set(0.055f, 0.045f, 0.07f, dim ? 0.82f : 0.96f));
        Color border;
        if (dim) border = tmp.set(0.42f, 0.38f, 0.42f, 0.45f);
        else if (owned) border = tmp.set(branchColors[n.branch].r, branchColors[n.branch].g, branchColors[n.branch].b, 0.82f);
        else border = tmp.set(1f, 0.82f, 0.46f, 0.66f);
        Draw.frame(batch, game.art.white, x0, y0, w, h, 1f, border);
        float cxp = x0 + 3.5f;
        float a = dim ? 0.72f : 1f;
        float cy = y0 + h * 0.5f;
        for (int i = 0; i < np; i++) {
            drawOrb(kinds[i], cxp + 4f, cy, 9f, a, false);
            text(batch, game.fonts.tiny, Integer.toString(counts[i]), cxp + 8.5f, cy + 3.5f,
                    dim ? tmp.set(0.76f, 0.72f, 0.74f, 0.95f) : tmp.set(0.98f, 0.93f, 0.82f, 1f), false);
            cxp += partW[i] + 3f;
        }
    }

    /** Bold pulsing golden ring around the selected medallion (thicker than the thin hover ring). */
    private void selectionRing(float x, float y, float radius) {
        float pulse = 0.8f + 0.2f * MathUtils.sin(wallTime * 5f);
        Draw.pixelCircle(batch, game.art.white, x, y, radius + 1.5f, 4, tmp.set(0.04f, 0.03f, 0.055f, 0.85f));
        Draw.pixelCircle(batch, game.art.white, x, y, radius, 3, tmp.set(1f, 0.84f, 0.5f, 0.72f + 0.28f * pulse));
    }

    private void drawNode(TreeDef.Node n) {
        RunState run = game.run;
        float x = nodeX(n), y = nodeY(n), R = NODE_R;
        // a medallion dragged out of the tree strip (under the panel or off screen) is not drawn at all
        if (x < treeLeft() || x > treeRight()) return;
        int lvl = TreeDef.level(levels, n.id);
        boolean owned = lvl > 0;
        boolean unlocked = TreeDef.unlocked(levels, n);
        boolean maxed = lvl >= n.maxLevel;
        boolean selected = n.id.equals(selectedId) && hoverNodeId == null && selectedSealId == null;
        boolean hovered = n.id.equals(hoverNodeId);
        SigilData sig = n.socket && owned ? CoreTree.socketed(run, n.id) : null;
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

        // level pips sit inside the top of the medallion (gold when maxed, branch colour while growing)
        int pipW = 4, pipGap = 2;
        int total = n.maxLevel * pipW + (n.maxLevel - 1) * pipGap;
        int sx = Math.round(x - total * 0.5f);
        int py = Math.round(y + R - 8f);
        for (int i = 0; i < n.maxLevel; i++) {
            boolean filled = i < lvl;
            Color pc = filled ? (maxed ? GOLD_HI : tmp.set(Math.min(1f, bc.r + 0.12f), Math.min(1f, bc.g + 0.12f), Math.min(1f, bc.b + 0.12f), 1f))
                    : tmp.set(0.25f, 0.22f, 0.28f, 0.95f);
            Draw.rect(batch, game.art.white, sx + i * (pipW + pipGap), py, pipW, 3f, pc);
        }

        // hover / selection rings go under the caption and the price tag, so they never cut through them
        if (hovered) Draw.pixelCircle(batch, game.art.white, x, y, R + 2.5f, 1, tmp.set(1f, 0.93f, 0.8f, 0.55f));
        if (selected) selectionRing(x, y, R + 2f);

        // the caption and the price tag belong to the medallion and pan with it; once the medallion is
        // dragged out of the strip they are not drawn at all (no labels or tags piling up at the panel edge)
        boolean inStrip = x >= treeLeft() + 4f && x <= treeRight() - 4f;
        if (inStrip) {
            String nodeName = game.loc.t(n.nameKey);
            layout.setText(game.fonts.tiny, nodeName);
            float half = layout.width * 0.5f;
            float lx = Math.max(treeLeft() + half + 1f, Math.min(panelX() - 2f - half, x));
            text(batch, game.fonts.tiny, nodeName, Math.round(lx - half), y + R + 15f, labelCol, owned || unlocked);
            // price tag tucked over the bottom edge of the medallion (nothing to pay when maxed)
            if (!maxed) drawNodeCostTag(run, n, x, y, R, !unlocked, owned);
        }

        // "you can buy / place here" badge (right shoulder of the medallion)
        boolean showPlus = false;
        if (!owned && unlocked) showPlus = TreeDef.canBuy(run, levels, n) == TreeDef.RESULT_OK;
        else if (n.socket && owned && sig == null) showPlus = !CoreTree.freeSigils(run).isEmpty();
        if (showPlus) {
            float bx = x + R * 0.86f, by = y + R * 0.3f;
            float bp = 0.7f + 0.3f * pulse;
            Draw.filledCircle(batch, game.art.white, bx, by, 6.5f, tmp.set(0.06f, 0.05f, 0.07f, 0.96f));
            Draw.pixelCircle(batch, game.art.white, bx, by, 6f, 1, tmp.set(1f, 0.84f, 0.5f, 0.55f + 0.45f * bp));
            int ix = Math.round(bx), iy = Math.round(by);
            Draw.rect(batch, game.art.white, ix - 2, iy, 5f, 1f, tmp.set(1f, 0.93f, 0.74f, 1f));
            Draw.rect(batch, game.art.white, ix, iy - 2, 1f, 5f, tmp.set(1f, 0.93f, 0.74f, 1f));
        }
    }

    /** Seal status: locked, available (can be cognized but not yet), known (cognized) or active in a battle slot. */
    private int sealStatus(String id) {
        int st = Seals.state(game.run, game.data, id);
        if (st == Seals.ST_KNOWN) {
            boolean inSlot = false;
            if (Teaching.spellOrNull(game.data, id) != null) {
                for (String x : Loadout.spellIds(game.run, game.data)) if (id.equals(x)) inSlot = true;
            } else {
                for (String x : Loadout.runeIds(game.run, game.data)) if (id.equals(x)) inSlot = true;
            }
            return inSlot ? SEAL_ST_INSLOT : SEAL_ST_KNOWN;
        }
        return st == Seals.ST_AVAILABLE ? SEAL_ST_AVAIL : SEAL_ST_LOCKED;
    }

    private String sealStateKey(int status) {
        switch (status) {
            case SEAL_ST_INSLOT: return "seal.state.inslot";
            case SEAL_ST_KNOWN: return "seal.state.known";
            case SEAL_ST_AVAIL: return "seal.state.avail";
            default: return "seal.state.locked";
        }
    }

    /** Status colour (written into out): grey = locked, amber = available, gold = cognized, green = in a slot. */
    private Color sealStateColor(int status, Color out) {
        switch (status) {
            case SEAL_ST_INSLOT: return out.set(GOOD);
            case SEAL_ST_KNOWN: return out.set(1f, 0.86f, 0.54f, 1f);
            case SEAL_ST_AVAIL: return out.set(1f, 0.82f, 0.46f, 1f);
            default: return out.set(0.62f, 0.58f, 0.6f, 1f);
        }
    }

    /** Small status icon (check / plus / lock / diamond) centred at (bx, by), about 7 px. */
    private void drawSealStateIcon(float bx, float by, int status, Color c, float pulse) {
        int x = Math.round(bx), y = Math.round(by);
        if (status == SEAL_ST_KNOWN) {
            // tick
            Draw.rect(batch, game.art.white, x - 3, y, 2f, 1f, c);
            Draw.rect(batch, game.art.white, x - 1, y - 1, 2f, 3f, c);
            Draw.rect(batch, game.art.white, x + 1, y + 1, 1f, 3f, c);
            Draw.rect(batch, game.art.white, x + 2, y + 2, 1f, 3f, c);
        } else if (status == SEAL_ST_INSLOT) {
            // bright diamond: the knowledge stands in a battle slot
            Draw.filledCircle(batch, game.art.white, x, y, 2.2f, c);
            Draw.rect(batch, game.art.white, x, y + 2, 1f, 2f, c);
            Draw.rect(batch, game.art.white, x, y - 3, 1f, 2f, c);
            Draw.rect(batch, game.art.white, x + 2, y, 2f, 1f, c);
            Draw.rect(batch, game.art.white, x - 3, y, 2f, 1f, c);
            Draw.rect(batch, game.art.white, x, y, 1f, 1f, tmp.set(0.06f, 0.05f, 0.07f, 0.9f));
        } else if (status == SEAL_ST_AVAIL) {
            Draw.rect(batch, game.art.white, x - 3, y, 7f, 1f, c);
            Draw.rect(batch, game.art.white, x, y - 3, 1f, 7f, c);
            Draw.rect(batch, game.art.white, x, y, 1f, 1f, tmp.set(1f, 0.97f, 0.86f, 0.6f + 0.4f * pulse));
        } else {
            // little padlock
            Draw.rect(batch, game.art.white, x - 2, y - 3, 5f, 4f, c);
            Draw.rect(batch, game.art.white, x - 1, y + 1, 3f, 1f, c);
            Draw.rect(batch, game.art.white, x - 1, y + 2, 1f, 1f, c);
            Draw.rect(batch, game.art.white, x + 1, y + 2, 1f, 1f, c);
            Draw.rect(batch, game.art.white, x, y - 2, 1f, 2f, tmp.set(0.06f, 0.05f, 0.07f, 0.95f));
        }
    }

    /** Chamfered square silhouette of a seal tablet: drawn twice in two sizes (frame, then body). */
    private void tabletShape(float cx, float cy, float half, float cut, Color c) {
        Draw.rect(batch, game.art.white, cx - half + cut, cy - half, (half - cut) * 2f, half * 2f, c);
        Draw.rect(batch, game.art.white, cx - half, cy - half + cut, half * 2f, (half - cut) * 2f, c);
    }

    /** Thin corner brackets around a tablet (hover / selection). */
    private void tabletCorners(float cx, float cy, float half, Color c) {
        int x0 = Math.round(cx - half), x1 = Math.round(cx + half), y0 = Math.round(cy - half), y1 = Math.round(cy + half);
        int arm = 6, t = 2;
        Draw.rect(batch, game.art.white, x0, y1 - arm, t, arm, c);
        Draw.rect(batch, game.art.white, x0, y1 - t, arm, t, c);
        Draw.rect(batch, game.art.white, x1 - arm, y1 - t, arm + 1, t, c);
        Draw.rect(batch, game.art.white, x1 - t + 1, y1 - arm, t, arm, c);
        Draw.rect(batch, game.art.white, x0, y0, t, arm, c);
        Draw.rect(batch, game.art.white, x0, y0, arm, t, c);
        Draw.rect(batch, game.art.white, x1 - arm, y0, arm + 1, t, c);
        Draw.rect(batch, game.art.white, x1 - t + 1, y0, t, arm, c);
    }

    /** One seal tablet on the shelf: square charm, the seal's own glyph inside, status frame and corner badge. */
    private void drawSealTablet(int i, String id, Seals.Seal seal, Color sealCol) {
        float x = sealX(i), y = SEAL_Y, h = SEAL_SZ * 0.5f;
        int status = sealStatus(id);
        boolean selected = id.equals(selectedSealId) && hoverSeal < 0;
        boolean hovered = hoverSeal == i;
        float pulse = 0.5f + 0.5f * MathUtils.sin(wallTime * (status == SEAL_ST_AVAIL ? 4.6f : 3.2f) + i * 0.7f);
        Color rim;
        Color glyph;
        switch (status) {
            case SEAL_ST_INSLOT:
                rim = sc1.set(0.84f, 0.95f, 0.62f, 1f);
                glyph = sc2.set(0.95f, 1f, 0.82f, 1f);
                break;
            case SEAL_ST_KNOWN:
                rim = sc1.set(1f, 0.86f, 0.54f, 0.96f);
                glyph = sc2.set(1f, 0.92f, 0.68f, 1f);
                break;
            case SEAL_ST_AVAIL:
                rim = sc1.set(sealCol.r, sealCol.g, sealCol.b, 0.72f + 0.28f * pulse);
                glyph = sc2.set(Math.min(1f, sealCol.r + 0.22f), Math.min(1f, sealCol.g + 0.2f), Math.min(1f, sealCol.b + 0.2f), 1f);
                break;
            default:
                rim = sc1.set(0.36f, 0.32f, 0.37f, 0.95f);
                glyph = sc2.set(0.44f, 0.4f, 0.45f, 0.95f);
                break;
        }
        // soft shadow, chamfered frame, body
        tabletShape(x + 1f, y - 1.5f, h + 1.5f, 5f, tmp.set(0f, 0f, 0f, 0.38f));
        tabletShape(x, y, h, 4.5f, rim);
        Color body = status == SEAL_ST_LOCKED ? tmp.set(0.07f, 0.063f, 0.085f, 0.98f) : tmp.set(0.095f, 0.078f, 0.11f, 0.98f);
        tabletShape(x, y, h - (status == SEAL_ST_LOCKED ? 1f : 2f), 3.5f, body);
        if (status != SEAL_ST_LOCKED) {
            Draw.filledCircle(batch, game.art.white, x, y, h - 5f, tmp.set(sealCol.r, sealCol.g, sealCol.b, status == SEAL_ST_AVAIL ? 0.2f : 0.13f));
        }
        Draw.pixelPath(batch, game.art.white, seal.glyph, seal.glyph.length, x, y, 15f, 1, glyph);
        // status badge in the top-right corner of the tablet
        float bx = x + h - 3f, by = y + h - 3f;
        Draw.filledCircle(batch, game.art.white, bx, by, 5.4f, tmp.set(0.055f, 0.045f, 0.065f, 0.97f));
        Color badgeCol = sealStateColor(status, sc1);
        if (status == SEAL_ST_AVAIL) badgeCol.a = 0.6f + 0.4f * pulse;
        if (status != SEAL_ST_LOCKED) Draw.pixelCircle(batch, game.art.white, bx, by, 4.6f, 1, badgeCol);
        drawSealStateIcon(bx, by, status, badgeCol, pulse);
        if (hovered) tabletCorners(x, y, h + 3.5f, tmp.set(1f, 0.93f, 0.8f, 0.6f));
        if (selected) {
            tabletCorners(x, y, h + 4f, tmp.set(0.04f, 0.03f, 0.055f, 0.85f));
            tabletCorners(x, y, h + 3f, tmp.set(1f, 0.86f, 0.5f, 0.78f + 0.22f * pulse));
        }
    }

    /** Colored state pill of a seal: icon + label (grey locked, amber available, gold cognized, green in slot). */
    private void drawSealStatePill(float x, float yTop, int status, String label) {
        layout.setText(game.fonts.tiny, label);
        float w = 20f + layout.width + 6f, h = 14f;
        float y0 = yTop - h;
        Color c = sealStateColor(status, sc1);
        Draw.rect(batch, game.art.white, x, y0, w, h, tmp.set(c.r * 0.16f, c.g * 0.14f, c.b * 0.16f, 0.92f));
        Draw.frame(batch, game.art.white, x, y0, w, h, 1f, tmp.set(c.r, c.g, c.b, 0.7f));
        drawSealStateIcon(x + 8f, y0 + 7f, status, c, 1f);
        text(batch, game.fonts.tiny, label, x + 15f, y0 + 11f, tmp.set(c.r, c.g, c.b, 1f), false);
        batch.setColor(Color.WHITE);
    }

    /** The shelf of knowledge seals under the tabs: square seal tablets + caption / hint / toast. */
    private void drawSealBelt() {
        RunState run = game.run;
        ArrayList<String> belt = beltSeals();
        if (belt.isEmpty()) return;
        Draw.rect(batch, game.art.white, 8f, SEAL_Y - 13f, treeRight() - 8f, 26f, tmp.set(0.045f, 0.038f, 0.06f, 0.74f));
        Draw.frame(batch, game.art.white, 8f, SEAL_Y - 13f, treeRight() - 8f, 26f, 1f, tmp.set(0.7f, 0.58f, 0.44f, 0.26f));
        for (int i = 0; i < belt.size(); i++) {
            String id = belt.get(i);
            Seals.Seal seal = Seals.forId(game.data, id);
            if (seal == null) continue;
            Color sealCol = sealColor(id, ca);
            drawSealTablet(i, id, seal, sealCol);
        }
        // caption to the right of the tablets: toast first, then the header + hint
        float capX = sealX(Math.max(0, belt.size() - 1)) + SEAL_SZ * 0.5f + 9f;
        float capW = treeRight() - capX - 4f;
        if (capW < 40f) return;
        if (toastTimer > 0f && toastText != null) {
            float a = Math.min(1f, toastTimer / 0.4f);
            Color c = toastGood ? tmp.set(GOOD.r, GOOD.g, GOOD.b, a) : tmp.set(BAD.r, BAD.g, BAD.b, a);
            wrapList(game.fonts.tiny, toastText, capW);
            int lines = Math.min(2, wrapTmp.size());
            float ty = lines == 1 ? SEAL_Y + 3f : SEAL_Y + 8f;
            for (int i = 0; i < lines; i++) {
                text(batch, game.fonts.tiny, wrapTmp.get(i), capX, ty, c, true);
                ty -= 11f;
            }
            return;
        }
        boolean ownDesk = (deskMode == DESK_WEAPON && activeTab == TAB_WEAPON) || (deskMode == DESK_RUNES && activeTab == TAB_RUNES);
        String head = game.loc.t(activeTab == TAB_WEAPON ? "seal.belt.spells" : "seal.belt.runes");
        if (deskMode != DESK_NONE) head += " · " + game.loc.t(deskMode == DESK_WEAPON ? "desk.weapon.short" : "desk.runes.short");
        text(batch, game.fonts.tiny, head, capX, SEAL_Y + 9f, ownDesk ? tmp.set(1f, 0.9f, 0.62f, 1f) : tmp.set(0.9f, 0.8f, 0.6f, 0.95f), true);
        String hintKey = ownDesk ? "seal.belt.deskOpen" : (activeTab == TAB_WEAPON ? "seal.belt.hint.spells" : "seal.belt.hint.runes");
        wrapList(game.fonts.tiny, game.loc.t(hintKey), capW);
        if (!wrapTmp.isEmpty()) {
            text(batch, game.fonts.tiny, wrapTmp.get(0), capX, SEAL_Y - 4f,
                    ownDesk ? tmp.set(0.86f, 0.92f, 0.7f, 0.95f) : tmp.set(0.68f, 0.64f, 0.66f, 0.92f), false);
        }
    }

    // ---- summary tab -----------------------------------------------------------------------

    private void drawSummary() {
        drawSummaryCentre();
        drawSummaryHero();
    }

    /** Centre block: the big weapon cell on top, the four battle slots in a row and the 4x3 bag under them. */
    private void drawSummaryCentre() {
        float bx = centreX();
        drawWeaponCell();
        text(batch, game.fonts.tiny, game.loc.t("hero.slots"), bx + 1f, slotsCaptionY(), tmp.set(0.9f, 0.8f, 0.6f, 0.95f), true);
        String[] ids = slotIds();
        for (int k = 0; k < 4; k++) drawSlotCard(k, ids[k]);
        ArrayList<Items.Cell> cells = Items.cells(game.run);
        text(batch, game.fonts.tiny, game.loc.f("hero.bag", cells.size(), Items.CAPACITY), bx + 1f, bagCaptionY(),
                tmp.set(0.9f, 0.8f, 0.6f, 0.95f), true);
        for (int i = 0; i < Items.CAPACITY; i++) drawBagCell(i, i < cells.size() ? cells.get(i) : null);
    }

    /** Right of the centre block: the big hero showcase, armour slots beside their body parts, HP/MP and enchantments. */
    private void drawSummaryHero() {
        RunState run = game.run;
        float bx = heroBoxX(), bw = heroBoxW(), bTop = heroBoxTop(), bBot = heroBoxBottom(), bh = bTop - bBot;
        Draw.rect(batch, game.art.white, bx, bBot, bw, bh, tmp.set(0.035f, 0.03f, 0.05f, 0.94f));
        Draw.frame(batch, game.art.white, bx, bBot, bw, bh, 1f, tmp.set(0.62f, 0.52f, 0.42f, 0.4f));
        Draw.rect(batch, game.art.white, bx + 1f, bTop - 2f, bw - 2f, 1f, tmp.set(1f, 0.9f, 0.72f, 0.12f));
        Draw.rect(batch, game.art.white, bx + 2f, bBot + 2f, bw - 4f, 2f, tmp.set(0.12f, 0.1f, 0.13f, 0.9f));
        float s = heroScale();
        float hw = 16f * s, hh = 20f * s;
        float hx = heroX(), hy = heroY();
        float hcx = hx + hw * 0.5f, hcy = hy + hh * 0.5f;
        batch.setColor(1f, 1f, 1f, 0.6f);
        batch.draw(game.art.shadow, hcx - hw * 0.42f, hy - 1f, hw * 0.84f, 7f);
        batch.setColor(Color.WHITE);
        float dx = mouseX - hcx, dy = mouseY - hcy;
        int dir;
        if (Math.abs(dx) > Math.abs(dy) * 0.85f) dir = dx >= 0f ? 2 : 1;
        else dir = dy >= 0f ? 3 : 0;
        batch.draw(game.art.hero[dir][0], hx, hy, hw, hh);
        batch.setColor(Color.WHITE);
        HeroLook.drawArmor(batch, game.art.white, hx, hy, s, run, tmp);
        // eyes look at the cursor
        float lx = Math.max(-1f, Math.min(1f, dx / 46f));
        float ly = Math.max(-1f, Math.min(1f, dy / 34f));
        float ex = Math.round(lx) * s * 0.5f, ey = Math.round(ly) * s * 0.5f;
        float ew = 2f * s;
        if (dir == 0) {
            drawEye(hx + 6f * s + ex, hy + 14f * s + ey, ew, ew);
            drawEye(hx + 9f * s + ex, hy + 14f * s + ey, ew, ew);
        } else if (dir == 1) {
            drawEye(hx + 5f * s + ex, hy + 14f * s + ey, ew, ew);
        } else if (dir == 2) {
            drawEye(hx + 9f * s + ex, hy + 14f * s + ey, ew, ew);
        }
        // chosen element in the corner of the showcase
        if (run.elementChosen) {
            int idx = TreeDef.ownIndex(run);
            Color ec = orbColor(idx);
            drawOrb(idx, bx + 9f, bTop - 8f, 11f, 1f, false);
            text(batch, game.fonts.tiny, game.loc.t("element." + run.elementId), bx + 16f, bTop - 3f,
                    tmp.set(Math.min(1f, ec.r * 0.85f + 0.22f), Math.min(1f, ec.g * 0.85f + 0.22f),
                            Math.min(1f, ec.b * 0.85f + 0.22f), 1f), true);
        }
        // armour slots beside the body parts they belong to, each with its enchantment gem beside it
        float ax = armorColX();
        for (int i = 0; i < 4; i++) {
            float[] r = armorCellRect(i);
            float cy = r[1] + r[3] * 0.5f;
            boolean hot = hoverGear == i || selectedGear == i;
            float lx0 = bx + bw + 1f, lx1 = ax - 1f;
            for (float lx2 = lx0; lx2 <= lx1; lx2 += 2f) {
                Draw.rect(batch, game.art.white, lx2, cy, 1f, 1f,
                        hot ? tmp.set(1f, 0.9f, 0.62f, 0.95f) : tmp.set(0.82f, 0.72f, 0.56f, 0.55f));
            }
            drawArmorCell(i);
            drawArmorEnchantMini(i);
        }
        // HP and mana bars under the showcase
        PlayerMods mods = PlayerMods.compute(run);
        float maxHp = 100f + Math.max(0, run.bonusMaxHp) + mods.maxHp;
        float maxMp = 100f + Math.max(0, run.bonusMaxMana) + mods.maxMana;
        float zw = heroZoneW(), barW = (float) Math.floor((zw - 8f) * 0.5f), barY = bBot - 25f;
        statBar(heroZoneX(), barY, barW, game.loc.t("hero.hp"), Math.round(maxHp), 1f, Colors.HP);
        statBar(treeRight() - barW, barY, barW, game.loc.t("hero.mp"), Math.round(maxMp), 1f, MANA_COLOR);
        // armour enchantments of the equipped pieces
        float ey2 = barY - 17f;
        text(batch, game.fonts.tiny, game.loc.t("hero.enchTitle"), heroZoneX() + 1f, ey2, tmp.set(0.9f, 0.8f, 0.6f, 0.95f), true);
        ey2 -= 14f;
        boolean any = false;
        for (int i = 0; i < 4; i++) {
            Items.Def d = Items.byId(Items.equippedArmor(run, i));
            if (d == null || d.effectKey == null || d.effectKey.isEmpty()) continue;
            any = true;
            Color gc = Colors.hex(d.tintHex);
            Draw.filledCircle(batch, game.art.white, heroZoneX() + 5f, ey2 - 4f, 3f, tmp.set(gc.r, gc.g, gc.b, 1f));
            Draw.filledCircle(batch, game.art.white, heroZoneX() + 4f, ey2 - 3f, 1.2f, tmp.set(1f, 1f, 1f, 0.7f));
            text(batch, game.fonts.tiny, game.loc.t(d.effectKey), heroZoneX() + 12f, ey2, tmp.set(1f, 0.9f, 0.7f, 0.96f), false);
            ey2 -= 11f;
        }
        if (!any) {
            wrapped(batch, game.fonts.tiny, game.loc.t("hero.enchNone"), heroZoneX() + 1f, ey2 + 1f, zw - 2f, 11f,
                    tmp.set(0.58f, 0.55f, 0.58f, 0.9f), false);
        }
    }

    /** Panel card: dark fill, thin gold frame and a faint top light line. */
    private void card(float x, float y, float w, float h) {
        Draw.rect(batch, game.art.white, x, y, w, h, tmp.set(0.06f, 0.05f, 0.075f, 0.9f));
        Draw.frame(batch, game.art.white, x, y, w, h, 1f, tmp.set(0.88f, 0.72f, 0.46f, 0.42f));
        Draw.rect(batch, game.art.white, x + 1f, y + h - 2f, w - 2f, 1f, tmp.set(1f, 0.9f, 0.72f, 0.08f));
    }

    /** Two pixel eyes with pupils shifted toward the cursor (white + dark pupil, crisp 4 px blocks). */
    private void drawEye(float x, float y, float w, float h) {
        Draw.rect(batch, game.art.white, x, y, w, h, tmp.set(1f, 0.97f, 0.9f, 0.95f));
        Draw.rect(batch, game.art.white, x + w * 0.25f, y + h * 0.25f, w * 0.5f, h * 0.5f, tmp.set(0.12f, 0.09f, 0.14f, 1f));
    }

    private void statBar(float x, float y, float w, String label, int value, float frac, Color fill) {
        layout.setText(game.fonts.tiny, label);
        text(batch, game.fonts.tiny, label, x, y + 20f, tmp.set(0.86f, 0.8f, 0.72f, 0.95f), true);
        String val = Integer.toString(value);
        layout.setText(game.fonts.small, val);
        text(batch, game.fonts.small, val, x + w - layout.width, y + 21f, tmp.set(1f, 0.94f, 0.82f, 1f), true);
        Draw.rect(batch, game.art.white, x, y, w, 9f, tmp.set(0.03f, 0.026f, 0.045f, 0.95f));
        Draw.rect(batch, game.art.white, x + 1f, y + 1f, (w - 2f) * Math.max(0f, Math.min(1f, frac)), 7f, tmp.set(fill.r, fill.g, fill.b, 1f));
        Draw.rect(batch, game.art.white, x + 1f, y + 6f, (w - 2f) * Math.max(0f, Math.min(1f, frac)), 2f, tmp.set(1f, 1f, 1f, 0.18f));
        Draw.frame(batch, game.art.white, x, y, w, 9f, 1f, tmp.set(0.5f, 0.42f, 0.4f, 0.5f));
    }

    /** One tiny "label ..... value" line of the hero card; returns the next y. */
    private float drawHeroStat(float x, float w, float y, String statId, PlayerMods mods) {
        float v = mods.total(statId);
        if (Math.round(v) == 0) return y;
        String label = PlayerMods.ST_PACE.equals(statId) ? game.loc.t("hero.stat.pace") : game.loc.t("tree.short." + statId);
        text(batch, game.fonts.tiny, label, x, y, tmp.set(0.76f, 0.72f, 0.68f, 0.92f), false);
        String val = statText(statId, v);
        layout.setText(game.fonts.tiny, val);
        text(batch, game.fonts.tiny, val, x + w - layout.width, y, statTextColor(statId, v), false);
        return y - 13f;
    }

    /** Fill + frame of an item cell; the hover outline sits outside the cell so selection and hover show together. */
    private void cellFrame(float x, float y, float w, float h, boolean sel, boolean hov) {
        Draw.rect(batch, game.art.white, x, y, w, h, sel ? tmp.set(0.16f, 0.12f, 0.135f, 0.96f)
                : tmp.set(0.07f, 0.058f, 0.088f, hov ? 0.96f : 0.86f));
        Draw.frame(batch, game.art.white, x, y, w, h, 1f, sel ? tmp.set(1f, 0.82f, 0.46f, 0.92f)
                : (hov ? tmp.set(0.84f, 0.76f, 0.62f, 0.7f) : tmp.set(0.52f, 0.45f, 0.42f, 0.34f)));
        if (hov) {
            Draw.frame(batch, game.art.white, x - 2f, y - 2f, w + 4f, h + 4f, 1f, tmp.set(1f, 0.93f, 0.8f, sel ? 0.55f : 0.4f));
        }
    }

    private void drawSlotCard(int k, String id) {
        float[] r = slotCardRect(k);
        float x = r[0], y = r[1], s = r[2], top = y + s;
        boolean sel = selectedSlot == k;
        boolean hov = hoverSlot == k;
        cellFrame(x, y, s, s, sel, hov);
        // hotkey number in the corner
        Draw.rect(batch, game.art.white, x + 2f, top - 13f, 11f, 11f, tmp.set(0.035f, 0.03f, 0.05f, 0.92f));
        ctext(batch, game.fonts.tiny, Integer.toString(k + 1), x + 7.5f, top - 3f,
                sel ? tmp.set(1f, 0.92f, 0.72f, 1f) : tmp.set(0.86f, 0.8f, 0.72f, 0.92f), false);
        if (id == null) {
            ctext(batch, game.fonts.small, "—", x + s * 0.5f, y + s * 0.5f + 3f, tmp.set(0.5f, 0.46f, 0.52f, 0.9f), false);
            return;
        }
        // the icon fills the square (the name and description live in the right panel on hover / selection)
        float icx = x + s * 0.5f, icy = y + s * 0.5f - 1f;
        SpellDef sp = Teaching.spellOrNull(game.data, id);
        RuneDef rn = sp == null ? Teaching.runeOrNull(game.data, id) : null;
        if (sp != null) {
            TextureRegion icon = spellSprite(sp);
            float scale = Math.min(2.6f, (s - 12f) / Math.max(1, Math.max(icon.getRegionWidth(), icon.getRegionHeight())));
            float iw = icon.getRegionWidth() * scale, ih = icon.getRegionHeight() * scale;
            batch.setColor(Color.WHITE);
            batch.draw(icon, Math.round(icx - iw * 0.5f), Math.round(icy - ih * 0.5f), iw, ih);
            batch.setColor(Color.WHITE);
        } else if (rn != null) {
            Draw.pixelPath(batch, game.art.white, rn.glyph, rn.glyph.length, icx, icy, s * 0.56f, 1, tmp.set(1f, 0.76f, 0.45f, 0.95f));
            Draw.pixelPath(batch, game.art.white, rn.glyph, rn.glyph.length, icx, icy, s * 0.56f, 1, tmp.set(1f, 0.9f, 0.66f, 0.9f));
        }
    }

    private void drawWeaponCell() {
        float[] r = weaponCellRect();
        boolean sel = selectedGear == 4, hov = hoverGear == 4;
        cellFrame(r[0], r[1], r[2], r[3], sel, hov);
        Items.Def w = Items.byId(Items.equippedWeapon(game.run));
        float is = r[3] - (compact() ? 18f : 20f);
        float plateX = r[0] + 5f, plateY = r[1] + 5f, plateW = is + 8f, plateH = r[3] - 10f;
        Draw.rect(batch, game.art.white, plateX, plateY, plateW, plateH, tmp.set(0.04f, 0.034f, 0.055f, 0.9f));
        Draw.frame(batch, game.art.white, plateX, plateY, plateW, plateH, 1f, tmp.set(0.62f, 0.52f, 0.42f, 0.28f));
        Color tint = w == null ? tmp.set(1f, 0.84f, 0.52f, 1f) : tmp.set(Colors.hex(w.tintHex));
        TreeIcons.drawScaled(batch, game.art.white, w == null ? "hands" : w.icon, Math.round(plateX + 4f), Math.round(plateY + 4f), is / 11f, tint,
                tmp2.set(Math.min(1f, tint.r * 1.2f + 0.12f), Math.min(1f, tint.g * 1.2f + 0.12f), Math.min(1f, tint.b * 1.2f + 0.12f), 1f));
        float tx = plateX + plateW + 7f;
        text(batch, game.fonts.tiny, game.loc.t("hero.kind.weapon"), tx, r[1] + r[3] - 6f, tmp.set(0.82f, 0.74f, 0.6f, 0.95f), false);
        // the full weapon name: small type when it fits, then tiny, then the short form when the cell is too narrow
        String full = w == null ? game.loc.t("item.hands.name") : game.loc.t(w.nameKey);
        String name = full;
        float avail = r[0] + r[2] - 4f - tx;
        BitmapFont nf = game.fonts.small;
        layout.setText(nf, name);
        if (layout.width > avail) {
            nf = game.fonts.tiny;
            layout.setText(nf, name);
            if (layout.width > avail && w != null) {
                name = game.loc.t(w.shortKey);
                layout.setText(game.fonts.small, name);
                nf = layout.width <= avail ? game.fonts.small : game.fonts.tiny;
            }
        }
        text(batch, nf, name, tx, nf == game.fonts.small ? r[1] + 24f : r[1] + 25f, tmp.set(0.96f, 0.92f, 0.84f, 0.98f), true);
    }

    private void drawArmorCell(int s) {
        float[] r = armorCellRect(s);
        boolean sel = selectedGear == s, hov = hoverGear == s;
        cellFrame(r[0], r[1], r[2], r[3], sel, hov);
        String id = Items.equippedArmor(game.run, s);
        Items.Def d = Items.byId(id);
        float is = r[2] - 7f;
        float ix = Math.round(r[0] + (r[2] - is) * 0.5f), iy = Math.round(r[1] + (r[3] - is) * 0.5f);
        if (d != null) {
            Color tint = tmp.set(Colors.hex(d.tintHex));
            TreeIcons.drawScaled(batch, game.art.white, d.icon, ix, iy, is / 11f, tint,
                    tmp2.set(Math.min(1f, tint.r * 1.2f + 0.12f), Math.min(1f, tint.g * 1.2f + 0.12f), Math.min(1f, tint.b * 1.2f + 0.12f), 1f));
        } else {
            // empty slot: a dim silhouette of the piece that belongs here (like empty armour slots in Minecraft)
            String hint = "head".equals(Items.ARMOR_SLOT_IDS[s]) ? "hood" : ("body".equals(Items.ARMOR_SLOT_IDS[s]) ? "robe"
                    : ("legs".equals(Items.ARMOR_SLOT_IDS[s]) ? "trousers" : "boots"));
            float a = hov || sel ? 0.72f : 0.5f;
            TreeIcons.drawScaled(batch, game.art.white, hint, ix, iy, is / 11f,
                    tmp.set(0.36f, 0.33f, 0.38f, a), tmp2.set(0.3f, 0.28f, 0.32f, a));
        }
    }

    /** Small square enchantment slot beside an armour cell: the piece's named effect glows as a gem. */
    private void drawArmorEnchantMini(int s) {
        float[] m = armorMiniRect(s);
        boolean sel = selectedGear == s;
        boolean hov = hoverGear == s;
        Draw.rect(batch, game.art.white, m[0], m[1], m[2], m[3], tmp.set(0.045f, 0.038f, 0.058f, 0.98f));
        String id = Items.equippedArmor(game.run, s);
        Items.Def d = Items.byId(id);
        Color gem = d != null && d.effectKey != null && !d.effectKey.isEmpty() ? Colors.hex(d.tintHex) : null;
        Color border = gem != null ? tmp.set(gem.r, gem.g, gem.b, 0.8f) : tmp.set(0.4f, 0.36f, 0.4f, 0.6f);
        if (sel) border = tmp.set(1f, 0.82f, 0.46f, 0.9f);
        else if (hov) border = gem != null ? tmp.set(Math.min(1f, gem.r + 0.2f), Math.min(1f, gem.g + 0.2f), Math.min(1f, gem.b + 0.2f), 0.95f)
                : tmp.set(0.84f, 0.76f, 0.62f, 0.65f);
        Draw.frame(batch, game.art.white, m[0], m[1], m[2], m[3], 1f, border);
        float cx = m[0] + m[2] * 0.5f, cy = m[1] + m[3] * 0.5f;
        if (gem != null) {
            Draw.filledCircle(batch, game.art.white, cx, cy, m[2] * 0.5f - 2.6f, tmp.set(0.035f, 0.03f, 0.045f, 0.95f));
            Draw.filledCircle(batch, game.art.white, cx, cy, m[2] * 0.5f - 3.4f, tmp.set(gem.r, gem.g, gem.b, 1f));
            Draw.filledCircle(batch, game.art.white, cx - 1f, cy + 1f, 1.3f, tmp.set(1f, 1f, 1f, 0.7f));
        } else {
            Draw.filledCircle(batch, game.art.white, cx, cy, 2.4f, tmp.set(0.035f, 0.03f, 0.045f, 0.9f));
            Draw.frame(batch, game.art.white, cx - 2.5f, cy - 2.5f, 5f, 5f, 1f, tmp.set(0.42f, 0.38f, 0.42f, 0.7f));
        }
    }

    private void drawBagCell(int i, Items.Cell cell) {
        float[] r = bagCellRect(i);
        float x = r[0], y = r[1], cs = r[2];
        boolean hov = hoverBag == i && cell != null;
        cellFrame(x, y, cs, cs, false, hov);
        if (cell == null) return;
        Items.Def d = Items.byId(cell.id);
        if (d == null) return;
        Color tint = tmp.set(Colors.hex(d.tintHex));
        float is = cs - 12f;
        TreeIcons.drawScaled(batch, game.art.white, d.icon, Math.round(x + (cs - is) * 0.5f), Math.round(y + (cs - is) * 0.5f + 1f), is / 11f, tint,
                tmp2.set(Math.min(1f, tint.r * 1.2f + 0.12f), Math.min(1f, tint.g * 1.2f + 0.12f), Math.min(1f, tint.b * 1.2f + 0.12f), 1f));
        if (cell.count > 1) {
            String cnt = "×" + cell.count;
            layout.setText(game.fonts.tiny, cnt);
            text(batch, game.fonts.tiny, cnt, x + cs - 3f - layout.width, y + 11f, tmp.set(1f, 0.95f, 0.84f, 1f), true);
        }
    }

    // ---- knowledge seal cognition overlay -------------------------------------------------

    private void drawCognition() {
        Seals.Seal seal = Seals.forId(game.data, cogId);
        if (seal == null) return;
        float cx = viewWidth * 0.5f, cy = COG_Y;
        Draw.rect(batch, game.art.white, 0f, 0f, viewWidth, VIEW_H, tmp.set(0.02f, 0.016f, 0.03f, 0.80f));
        Draw.rect(batch, game.art.white, 0f, 296f, viewWidth, 64f, tmp.set(0.03f, 0.024f, 0.042f, 0.92f));
        Draw.rect(batch, game.art.white, 0f, 296f, viewWidth, 1f, tmp.set(0.86f, 0.7f, 0.46f, 0.3f));
        ctext(batch, game.fonts.title, game.loc.t(Teaching.nameKey(game.data, cogId)), cx, 338f, tmp.set(1f, 0.86f, 0.56f, 1f), true);
        String sub = game.loc.t(seal.rune ? "seal.kind.rune" : "seal.kind.spell") + "  ·  "
                + game.loc.t("seal.difficulty") + " " + roman(seal.tier);
        ctext(batch, game.fonts.small, sub, cx, 312f, tmp.set(0.84f, 0.8f, 0.86f, 0.95f), true);
        if (seal.darkCost > 0) {
            ctext(batch, game.fonts.tiny, game.loc.f("seal.cost.dark", seal.darkCost), cx, 296f, tmp.set(0.86f, 0.74f, 0.98f, 0.95f), true);
        }
        Color sc = sealColor(cogId, ca);
        // plate
        Draw.filledCircle(batch, game.art.white, cx, cy, 102f, tmp.set(0.05f, 0.04f, 0.07f, 0.92f));
        Draw.filledCircle(batch, game.art.white, cx, cy, 96f, tmp.set(0.135f, 0.12f, 0.165f, 1f));
        Draw.pixelCircle(batch, game.art.white, cx, cy, 100f, 3, tmp.set(0.34f, 0.29f, 0.35f, 1f));
        Draw.pixelCircle(batch, game.art.white, cx, cy, 92f, 1, tmp.set(0.45f, 0.33f, 0.24f, 0.85f));
        boolean drawing = cogState == COG_DRAWING;
        float breathe = 0.5f + 0.5f * MathUtils.sin(wallTime * 2.4f);
        boolean won = cogState == COG_RESULT && cogSuccess;
        if (!won) {
            float ga = drawing ? 0.55f : 1f;
            Draw.pixelPath(batch, game.art.white, seal.glyph, seal.glyph.length, cx, cy, COG_SIZE, 8,
                    tmp.set(sc.r, sc.g, sc.b, (0.10f + 0.04f * breathe) * ga));
            Draw.pixelPath(batch, game.art.white, seal.glyph, seal.glyph.length, cx, cy, COG_SIZE, 3,
                    tmp.set(Math.min(1f, sc.r * 0.8f + 0.2f), Math.min(1f, sc.g * 0.8f + 0.2f), Math.min(1f, sc.b * 0.8f + 0.2f),
                            (0.26f + 0.08f * breathe) * ga));
        }
        // start spark, end gem and the guidance mote
        float sx = cogToX(seal.glyph[0][0]), sy = cogToY(seal.glyph[0][1]);
        float ex = cogToX(seal.glyph[seal.glyph.length - 1][0]), ey = cogToY(seal.glyph[seal.glyph.length - 1][1]);
        if (!drawing && !won) {
            Draw.pixelCircle(batch, game.art.white, ex, ey, 4.5f, 1, tmp.set(0.9f, 0.86f, 1f, 0.85f));
            Draw.rect(batch, game.art.white, Math.round(ex), Math.round(ey), 1f, 1f, tmp.set(0.97f, 0.95f, 1f, 0.9f));
            boolean near = dist2(mouseX, mouseY, sx, sy) <= 18f * 18f && cogState == COG_READY;
            float sp = 0.5f + 0.5f * MathUtils.sin(wallTime * 5f);
            batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
            batch.setColor(1f, 0.72f, 0.36f, 0.3f + 0.2f * sp + (near ? 0.2f : 0f));
            batch.draw(game.art.glow, sx - 22f, sy - 22f, 44f, 44f);
            batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
            Draw.pixelCircle(batch, game.art.white, sx, sy, 8.5f + sp * 2.4f + (near ? 1.6f : 0f), 2, tmp.set(1f, 0.86f, 0.52f, 0.95f));
        }
        Draw.filledCircle(batch, game.art.white, sx, sy, 3.2f, tmp.set(1f, 0.95f, 0.82f, 1f));
        if (cogState == COG_READY) {
            float[][] along = com.learnmagic.gameplay.RuneMatcher.resample(seal.glyph, 60);
            int idx = (int) ((wallTime * 0.42f % 1f) * (along.length - 1));
            float mx = cogToX(along[idx][0]), my = cogToY(along[idx][1]);
            batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
            batch.setColor(1f, 0.8f, 0.45f, 0.5f);
            batch.draw(game.art.glow, mx - 11f, my - 11f, 22f, 22f);
            batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
            Draw.filledCircle(batch, game.art.white, mx, my, 2.2f, tmp.set(1f, 0.96f, 0.84f, 0.95f));
        }
        // the traced stroke
        if ((drawing || cogState == COG_RESULT) && cogPoints.size() > 1) {
            if (won) {
                Draw.pixelPath(batch, game.art.white, seal.glyph, seal.glyph.length, cx, cy, COG_SIZE, 5, tmp.set(sc.r, sc.g, sc.b, 0.55f));
                Draw.pixelPath(batch, game.art.white, seal.glyph, seal.glyph.length, cx, cy, COG_SIZE, 2, tmp.set(1f, 0.95f, 0.8f, 0.9f));
            } else {
                stroke(cogPoints, 5, tmp.set(0.05f, 0.035f, 0.06f, 0.78f));
                stroke(cogPoints, 3, tmp.set(1f, 0.72f, 0.38f, 1f));
                stroke(cogPoints, 1, tmp.set(1f, 0.95f, 0.82f, 0.96f));
                if (drawing) {
                    float[] head = cogPoints.get(cogPoints.size() - 1);
                    Draw.filledCircle(batch, game.art.white, head[0], head[1], 3.4f, tmp.set(1f, 0.96f, 0.84f, 1f));
                }
            }
        }
        // timer bar under the plate
        if (drawing) {
            float left = Math.max(0f, 1f - (wallTime - cogStart) / seal.timeLimit);
            float bw = 180f, bh = 6f, bx = cx - bw * 0.5f, by = cy - 116f;
            Draw.rect(batch, game.art.white, bx, by, bw, bh, tmp.set(0.04f, 0.035f, 0.055f, 0.95f));
            Draw.rect(batch, game.art.white, bx + 1f, by + 1f, (bw - 2f) * left, bh - 2f,
                    tmp.set(1f, left > 0.35f ? 0.84f : 0.5f, left > 0.35f ? 0.5f : 0.36f, 1f));
            Draw.frame(batch, game.art.white, bx, by, bw, bh, 1f, tmp.set(0.6f, 0.5f, 0.4f, 0.5f));
        }
        // message / hint
        if (cogState == COG_RESULT) {
            String msg = game.loc.t(cogSuccess ? "seal.result.ok" : "seal.result.fail");
            ctext(batch, game.fonts.body, msg, cx, 50f, tmp.set(cogSuccess ? GOOD.r : BAD.r, cogSuccess ? GOOD.g : BAD.g, cogSuccess ? GOOD.b : BAD.b, 1f), true);
        } else if (!drawing) {
            ctext(batch, game.fonts.small, game.loc.t("seal.hint.trace"), cx, 46f, tmp.set(0.86f, 0.82f, 0.76f, 0.9f), true);
        }
    }

    private static float dist2(float x1, float y1, float x2, float y2) {
        float dx = x1 - x2, dy = y1 - y2;
        return dx * dx + dy * dy;
    }

    private void stroke(ArrayList<float[]> pts, int thickness, Color c) {
        for (int i = 1; i < pts.size(); i++) {
            float[] a = pts.get(i - 1), b = pts.get(i);
            Draw.pixelLine(batch, game.art.white, a[0], a[1], b[0], b[1], thickness, c);
        }
    }

    // ---- top bar / toast / cursor ----------------------------------------------------------

    private void drawBackButton() {
        float a = hoverBack ? 1f : 0.86f;
        Draw.rect(batch, game.art.white, BACK_X, BACK_Y, BACK_W, BACK_H, tmp.set(0.09f, 0.075f, 0.115f, 0.94f * a));
        Draw.frame(batch, game.art.white, BACK_X, BACK_Y, BACK_W, BACK_H, 1f,
                hoverBack ? tmp.set(1f, 0.84f, 0.5f, 0.8f) : tmp.set(0.8f, 0.72f, 0.62f, 0.45f));
        ctext(batch, game.fonts.small, "< " + game.loc.t("forge.back"), BACK_X + BACK_W * 0.5f, BACK_Y + BACK_H - 7f,
                tmp.set(1f, 0.93f, 0.78f, 1f), false);
    }

    private void drawTabs() {
        float w = tabW(), h = TAB_H, y = TAB_Y;
        for (int i = 0; i < TABS; i++) {
            float x = tabX(i);
            boolean active = i == activeTab;
            boolean hov = i == hoverTab;
            // at a school desk the matching hall tab is marked with a pulsing golden edge and an underline
            boolean ownDeskTab = (deskMode == DESK_WEAPON && i == TAB_WEAPON) || (deskMode == DESK_RUNES && i == TAB_RUNES);
            float dpulse = 0.5f + 0.5f * MathUtils.sin(wallTime * 3.4f + i);
            Draw.rect(batch, game.art.white, x, y, w, h, active ? tmp.set(0.17f, 0.125f, 0.14f, 0.96f)
                    : tmp.set(ownDeskTab ? 0.125f : 0.075f, ownDeskTab ? 0.095f : 0.062f, ownDeskTab ? 0.115f : 0.09f, hov ? 0.95f : 0.84f));
            Color border;
            if (active) border = tmp.set(1f, 0.82f, 0.46f, hov ? 1f : 0.85f);
            else if (ownDeskTab) border = tmp.set(1f, 0.84f, 0.5f, 0.5f + 0.32f * dpulse);
            else border = hov ? tmp.set(0.82f, 0.74f, 0.6f, 0.6f) : tmp.set(0.5f, 0.44f, 0.42f, 0.3f);
            Draw.frame(batch, game.art.white, x, y, w, h, 1f, border);
            if (ownDeskTab) Draw.rect(batch, game.art.white, x + 4f, y + 2f, w - 8f, 2f, tmp.set(1f, 0.84f, 0.5f, 0.55f + 0.4f * dpulse));
            Color tc = active ? tmp.set(1f, 0.94f, 0.78f, 1f) : (hov ? tmp.set(0.86f, 0.8f, 0.72f, 0.95f) : tmp.set(0.62f, 0.58f, 0.62f, 0.9f));
            String label = game.loc.t(tabTitleKey(i));
            ctext(batch, game.fonts.small, label, x + w * 0.5f, y + h - 7f, tc, false);
            if (i >= TAB_CORE && !active && !ownDeskTab && treeHasAffordable(i)) {
                // a pulsing ember dot in the corner: this tree has a node you can buy right now
                float dp = 0.65f + 0.35f * MathUtils.sin(wallTime * 4.5f + i * 1.3f);
                float dx = x + w - 6f;
                float dy = y + h - 5f;
                Draw.filledCircle(batch, game.art.white, dx, dy, 3.6f, tmp.set(0.06f, 0.05f, 0.07f, 0.95f));
                Draw.filledCircle(batch, game.art.white, dx, dy, 2.5f, tmp.set(1f, 0.84f, 0.48f, dp));
            }
        }
    }

    /** True when the tree of tab {@code i} (1 core, 2 weapons, 3 runes) has a node that can be bought right now. */
    private boolean treeHasAffordable(int i) {
        TreeDef.Def d = i == TAB_CORE ? CoreTree.DEF : (i == TAB_WEAPON ? WeaponTree.DEF : RuneTree.DEF);
        TreeMap<String, Integer> lv = i == TAB_CORE ? game.run.coreLevels : (i == TAB_WEAPON ? game.run.weaponLevels : game.run.runeLevels);
        if (lv == null) return false;
        for (TreeDef.Node n : d.nodes) {
            if (TreeDef.canBuy(game.run, lv, n) == TreeDef.RESULT_OK) return true;
        }
        return false;
    }

    /** Toast of the summary tab: a slim pill under the bag, so it never covers the weapon cell or the hero. */
    private void drawToast() {
        if (toastTimer <= 0f || toastText == null || !summaryTab()) return;
        float a = Math.min(1f, toastTimer / 0.4f);
        Color c = toastGood ? tmp.set(GOOD.r, GOOD.g, GOOD.b, a) : tmp.set(BAD.r, BAD.g, BAD.b, a);
        float x = centreX() + 1f, w = gridW() - 2f, h = 19f, y = 15f;
        Draw.rect(batch, game.art.white, x, y, w, h, tmp.set(0.045f, 0.038f, 0.06f, 0.88f * a));
        Draw.frame(batch, game.art.white, x, y, w, h, 1f, toastGood
                ? tmp.set(GOOD.r * 0.72f, GOOD.g * 0.72f, GOOD.b * 0.72f, 0.5f * a)
                : tmp.set(BAD.r, BAD.g, BAD.b, 0.5f * a));
        layout.setText(game.fonts.small, toastText);
        BitmapFont f = layout.width <= w - 8f ? game.fonts.small : game.fonts.tiny;
        ctext(batch, f, toastText, centreX() + gridW() * 0.5f, y + h - 5f, c, true);
    }

    /** Shortens a label with an ellipsis so it fits {@code maxW} in the given font. */
    private String fitText(BitmapFont font, String text, float maxW) {
        layout.setText(font, text);
        if (layout.width <= maxW) return text;
        String cut = text;
        while (cut.length() > 1) {
            cut = cut.substring(0, cut.length() - 1);
            layout.setText(font, cut + "…");
            if (layout.width <= maxW) return cut + "…";
        }
        return "…";
    }

    // =========================================================================
    // Right panel
    // =========================================================================

    private void drawPanel() {
        RunState run = game.run;
        float px = panelX(), py = PANEL_Y, pw = PANEL_W, ph = PANEL_H;
        Draw.rect(batch, game.art.white, px, py, pw, ph, tmp.set(0.06f, 0.05f, 0.075f, 0.94f));
        Draw.frame(batch, game.art.white, px, py, pw, ph, 1f, tmp.set(0.9f, 0.72f, 0.46f, 0.55f));
        Draw.rect(batch, game.art.white, px + 1f, py + ph - 2f, pw - 2f, 1f, tmp.set(1f, 0.9f, 0.72f, 0.1f));

        // orb tray in the top-right corner: exactly the HUD tray (sprites + counts, no captions; name on hover)
        float trayRight = px + pw - 4f, trayTop = py + ph - 4f;
        OrbTray.draw(batch, game.art, game.fonts, game.loc, game.data, run, run.elementId, trayRight, trayTop, wallTime, mouseX, mouseY);

        text(batch, game.fonts.title, game.loc.t(summaryTab() ? "hero.title" : def.titleKey), px + 12f, PANEL_TITLE_Y,
                tmp.set(1f, 0.86f, 0.56f, 1f), true);
        Draw.rect(batch, game.art.white, px + 10f, PANEL_DIV_Y, pw - 20f, 1f, tmp.set(0.9f, 0.72f, 0.46f, 0.25f));

        if (summaryTab()) drawSummaryPanel(px);
        else drawTreePanel(px);
        // the hovered orb name goes on top of the panel content
        OrbTray.drawHoverLabel(batch, game.art, game.fonts, game.loc, game.data, run, trayRight, trayTop, mouseX, mouseY);
        batch.setColor(Color.WHITE);
    }

    // ---- summary panel ----------------------------------------------------------------------

    private static final int ITEM_FROM_BAG = 0, ITEM_FROM_CELL = 1, ITEM_FROM_ROW = 2, ITEM_ROW_ACTIVE = 3;

    private void drawSummaryPanel(float px) {
        if (hoverBag >= 0) {
            String id = bagIdAt(hoverBag);
            if (id != null) {
                drawItemPanel(px, id, true, ITEM_FROM_BAG);
                return;
            }
        }
        if (hoverGear >= 0) {
            // the hover card always wins, even for the selected cell or an empty armour slot
            String id = hoverGear == 4 ? Items.equippedWeapon(game.run) : Items.equippedArmor(game.run, hoverGear);
            if (id != null && Items.byId(id) != null) drawItemPanel(px, id, true, ITEM_FROM_CELL);
            else drawEmptyGearPanel(px, hoverGear);
            return;
        }
        if (hoverSlot >= 0) {
            // hovering a battle slot shows what stands in it (click to pick the slot and change it)
            drawSlotPreviewPanel(px, hoverSlot);
            return;
        }
        if (hoverGearRow >= 0 && selectedGear >= 0) {
            // preview of the hovered weapon / armour row
            String id;
            if (selectedGear == 4) {
                ArrayList<String> rows = weaponRows();
                id = hoverGearRow < rows.size() ? rows.get(hoverGearRow) : null;
            } else {
                ArrayList<String> rows = armorRows(selectedGear);
                id = hoverGearRow < rows.size() ? rows.get(hoverGearRow) : null;
            }
            if (id != null) {
                boolean active = selectedGear == 4 ? id.equals(Items.equippedWeapon(game.run)) : id.equals(Items.equippedArmor(game.run, selectedGear));
                drawItemPanel(px, id, weaponOwnedOrArmorOwned(id), active ? ITEM_ROW_ACTIVE : ITEM_FROM_ROW);
                return;
            }
        }
        if (selectedSlot >= 0) {
            drawSlotPanel(px);
            return;
        }
        if (selectedGear >= 0) {
            if (selectedGear == 4) drawWeaponPanel(px);
            else drawArmorPanel(px, selectedGear);
            return;
        }
        drawTotalsPanel(px);
    }

    private boolean weaponOwnedOrArmorOwned(String id) {
        return Items.owns(game.run, id);
    }

    /** Sections of the hero's full sheet (summary tab, right panel). */
    private static final String[] SHEET_ATTACK = {
            CoreTree.ST_DAMAGE, CoreTree.ST_RADIUS, CoreTree.ST_CAST, WeaponTree.ST_QUICK_DMG, WeaponTree.ST_CHARGED_DMG,
            WeaponTree.ST_PROJ_SPEED, WeaponTree.ST_PIERCE, WeaponTree.ST_SECOND_BOLT, WeaponTree.ST_EXPL_RADIUS,
            WeaponTree.ST_BLAST_RADIUS, WeaponTree.ST_BLAST_RANGE, WeaponTree.ST_SECOND_BLAST, WeaponTree.ST_KNOCKBACK,
            CoreTree.ST_BURN};
    private static final String[] SHEET_DEFENSE = {CoreTree.ST_MAX_HP, CoreTree.ST_MAX_MANA, PlayerMods.ST_GUARD, CoreTree.ST_REGEN};
    private static final String[] SHEET_OTHER = {CoreTree.ST_MANA, WeaponTree.ST_CAST_ECO, PlayerMods.ST_PACE, WeaponTree.ST_DASH};

    /**
     * One section of a stat sheet: coloured caption + thin line, then one row per non-zero stat
     * ("name ..... value"). Sections without a single non-zero stat are skipped entirely.
     * Returns the next y; {@code shown} collects the printed stat ids.
     */
    private float drawSheetSection(float px, float y, String title, Color titleCol, String[] statIds,
                                   Map<String, Float> values, java.util.HashSet<String> shown, float minY) {
        ArrayList<String> ids = new ArrayList<>();
        for (String id : statIds) {
            if (shown.contains(id)) continue;
            float v = values.containsKey(id) ? values.get(id) : 0f;
            if (Math.round(v) == 0) continue;
            ids.add(id);
        }
        if (ids.isEmpty() || y < minY) return y;
        text(batch, game.fonts.small, title, px + 12f, y, titleCol, false);
        Draw.rect(batch, game.art.white, px + 12f, y - 14f, PANEL_W - 24f, 1f, tmp.set(titleCol.r, titleCol.g, titleCol.b, 0.3f));
        y -= 22f;
        for (int i = 0; i < ids.size(); i++) {
            if (y < minY) {
                text(batch, game.fonts.tiny, game.loc.f("tree.moreStats", ids.size() - i), px + 12f, Math.max(minY, y),
                        tmp.set(0.62f, 0.58f, 0.6f, 0.9f), false);
                y -= 12f;
                break;
            }
            String id = ids.get(i);
            shown.add(id);
            float v = values.get(id);
            text(batch, game.fonts.tiny, totalLabel(id), px + 12f, y, tmp.set(0.84f, 0.8f, 0.74f, 0.96f), false);
            String val = statText(id, v);
            layout.setText(game.fonts.tiny, val);
            text(batch, game.fonts.tiny, val, px + PANEL_W - 12f - layout.width, y, statTextColor(id, v), false);
            y -= 12f;
        }
        return y - 5f;
    }

    /** Full sheet of the hero (summary tab, right panel): attack, defence & resources, other modifiers. */
    private void drawTotalsPanel(float px) {
        RunState run = game.run;
        PlayerMods mods = PlayerMods.compute(run);
        float cy = PANEL_HEAD_Y;
        Map<String, Float> vals = new java.util.HashMap<>();
        for (String id : SHEET_ATTACK) vals.put(id, mods.total(id));
        for (String id : SHEET_DEFENSE) vals.put(id, mods.total(id));
        for (String id : SHEET_OTHER) vals.put(id, mods.total(id));
        java.util.HashSet<String> shown = new java.util.HashSet<>();
        float minY = 34f;
        cy = drawSheetSection(px, cy, game.loc.t("hero.sec.attack"), SEC_ATTACK, SHEET_ATTACK, vals, shown, minY);
        cy = drawSheetSection(px, cy, game.loc.t("hero.sec.defense"), SEC_DEFENSE, SHEET_DEFENSE, vals, shown, minY);
        cy = drawSheetSection(px, cy, game.loc.t("hero.sec.other"), SEC_OTHER, SHEET_OTHER, vals, shown, minY);
        if (shown.isEmpty()) {
            wrapped(batch, game.fonts.tiny, game.loc.t("hero.totalsEmpty"), px + 12f, PANEL_HEAD_Y, PANEL_W - 24f, 11.5f,
                    tmp.set(0.68f, 0.64f, 0.64f, 0.92f), false);
        }
    }

    /** Small muted hint pinned to the bottom of the right panel (text already wrapped into wrapTmp). */
    private void drawPanelFootHint(float px, float bottomY) {
        int lines = Math.min(3, wrapTmp.size());
        float y = bottomY + (lines - 1) * 11f;
        for (int i = 0; i < lines; i++) {
            text(batch, game.fonts.tiny, wrapTmp.get(i), px + 12f, y, tmp.set(0.56f, 0.53f, 0.58f, 0.9f), false);
            y -= 11f;
        }
    }

    /** Right panel preview for a hovered battle slot: what stands in it and what it does. */
    private void drawSlotPreviewPanel(float px, int k) {
        boolean runes = k >= 2;
        String cur = slotIds()[k];
        float cy = PANEL_HEAD_Y;
        text(batch, game.fonts.small, game.loc.f(runes ? "slots.slotRune" : "slots.slotSpell", k + 1), px + 12f, cy,
                tmp.set(0.88f, 0.78f, 0.58f, 0.95f), false);
        String nm = cur != null ? idName(cur) : game.loc.t("slots.empty");
        layout.setText(game.fonts.body, nm);
        BitmapFont f = layout.width <= PANEL_W - 24f ? game.fonts.body : game.fonts.small;
        text(batch, f, nm, px + 12f, cy - 20f, cur != null ? tmp.set(1f, 0.93f, 0.82f, 1f) : tmp.set(0.72f, 0.68f, 0.72f, 0.95f), true);
        cy -= 38f;
        if (cur == null) {
            wrapped(batch, game.fonts.tiny, game.loc.t(runes ? "slots.emptyRune" : "slots.emptySpell"), px + 12f, cy, PANEL_W - 24f, 11.5f,
                    tmp.set(0.78f, 0.74f, 0.72f, 0.95f), false);
        } else {
            cy = wrapped(batch, game.fonts.tiny, game.loc.t(Teaching.descKey(game.data, cur)), px + 12f, cy, PANEL_W - 24f, 11.5f,
                    tmp.set(0.86f, 0.82f, 0.76f, 0.95f), false);
            cy -= 4f;
            SpellDef sp = Teaching.spellOrNull(game.data, cur);
            RuneDef rn = sp == null ? Teaching.runeOrNull(game.data, cur) : null;
            String mana = sp != null ? game.loc.f("slots.mana2", Math.round(sp.quick.manaCost), Math.round(sp.charged.manaCost))
                    : game.loc.f("slots.mana1", Math.round(rn.manaCost));
            text(batch, game.fonts.small, mana, px + 12f, cy, tmp.set(0.96f, 0.88f, 0.68f, 0.96f), true);
        }
        String hintKey = selectedSlot == k ? "hero.slotPickedHint" : (cur == null ? "hero.slotHoverHintEmpty" : "hero.slotHoverHint");
        wrapList(game.fonts.tiny, game.loc.t(hintKey), PANEL_W - 24f);
        drawPanelFootHint(px, 23f);
    }

    /** Right panel: the selected battle slot — its current item and all learned items of its kind. */
    private void drawSlotPanel(float px) {
        int k = selectedSlot;
        boolean runes = k >= 2;
        String[] ids = slotIds();
        String cur = ids[k];
        float cy = PANEL_HEAD_Y;
        text(batch, game.fonts.small, game.loc.f(runes ? "slots.slotRune" : "slots.slotSpell", k + 1), px + 12f, cy,
                tmp.set(0.88f, 0.78f, 0.58f, 0.95f), false);
        // current spell / rune name: body type when it fits the panel, otherwise the small type
        String curName = cur != null ? idName(cur) : game.loc.t("slots.empty");
        layout.setText(game.fonts.body, curName);
        BitmapFont curFont = layout.width <= PANEL_W - 24f ? game.fonts.body : game.fonts.small;
        text(batch, curFont, curName, px + 12f, cy - 20f,
                cur != null ? tmp.set(1f, 0.93f, 0.82f, 1f) : tmp.set(0.72f, 0.68f, 0.72f, 0.95f), true);
        text(batch, game.fonts.tiny, game.loc.t("hero.slotPick"), px + 12f, PANEL_HEAD_Y - 44f, tmp.set(0.74f, 0.7f, 0.64f, 0.92f), false);
        ArrayList<String> known = knownFor(runes);
        for (int i = 0; i < known.size() && i < 5; i++) drawSlotRow(i, known.get(i), cur);
        if (known.size() < 2) {
            wrapped(batch, game.fonts.tiny, game.loc.t("hero.slotOnlyOne"), px + 12f, 60f, PANEL_W - 24f, 11.5f,
                    tmp.set(0.62f, 0.58f, 0.62f, 0.9f), false);
        }
    }

    private void drawSlotRow(int i, String id, String cur) {
        float[] r = slotRowRect(i);
        boolean hov = hoverSlotRow == i;
        boolean inSlot = id.equals(cur);
        Draw.rect(batch, game.art.white, r[0], r[1], r[2], r[3], hov ? tmp.set(0.17f, 0.125f, 0.14f, 0.96f)
                : (inSlot ? tmp.set(0.12f, 0.095f, 0.115f, 0.92f) : tmp.set(0.08f, 0.066f, 0.095f, 0.86f)));
        Draw.frame(batch, game.art.white, r[0], r[1], r[2], r[3], 1f, hov ? tmp.set(1f, 0.82f, 0.46f, 0.9f)
                : (inSlot ? tmp.set(1f, 0.82f, 0.46f, 0.5f) : tmp.set(0.55f, 0.47f, 0.42f, 0.3f)));
        float icx = r[0] + 14f, icy = r[1] + r[3] * 0.5f;
        SpellDef sp = Teaching.spellOrNull(game.data, id);
        RuneDef rn = sp == null ? Teaching.runeOrNull(game.data, id) : null;
        if (sp != null) {
            TextureRegion icon = spellSprite(sp);
            float scale = Math.min(1.6f, 15f / Math.max(1, Math.max(icon.getRegionWidth(), icon.getRegionHeight())));
            float iw = icon.getRegionWidth() * scale, ih = icon.getRegionHeight() * scale;
            batch.setColor(Color.WHITE);
            batch.draw(icon, Math.round(icx - iw * 0.5f), Math.round(icy - ih * 0.5f), iw, ih);
            batch.setColor(Color.WHITE);
        } else if (rn != null) {
            Draw.pixelPath(batch, game.art.white, rn.glyph, rn.glyph.length, icx, icy - 1f, 15f, 1, tmp.set(1f, 0.82f, 0.56f, 0.95f));
        }
        // name: small when it fits beside the "in slot" tag, tiny otherwise
        String tag = inSlot ? game.loc.t("slots.inslotShort") : null;
        float tagW = 0f;
        if (tag != null) {
            layout.setText(game.fonts.tiny, tag);
            tagW = layout.width;
        }
        String nm = idName(id);
        float avail = r[2] - 25f - (tag != null ? tagW + 12f : 8f);
        layout.setText(game.fonts.small, nm);
        BitmapFont f = layout.width <= avail ? game.fonts.small : game.fonts.tiny;
        nm = fitText(f, nm, avail);
        text(batch, f, nm, r[0] + 25f, f == game.fonts.small ? r[1] + 16f : r[1] + 15f,
                hov ? tmp.set(1f, 0.94f, 0.78f, 1f) : tmp.set(0.93f, 0.89f, 0.83f, 0.96f), hov);
        if (tag != null) {
            text(batch, game.fonts.tiny, tag, r[0] + r[2] - 6f - tagW, r[1] + 8f, tmp.set(1f, 0.86f, 0.56f, 0.95f), false);
        }
    }

    /** Right panel: the weapon switcher — the equipped weapon, all weapons and their state. */
    private void drawWeaponPanel(float px) {
        RunState run = game.run;
        Items.Def cur = Items.byId(Items.equippedWeapon(run));
        float cy = PANEL_HEAD_Y;
        text(batch, game.fonts.small, game.loc.t("weapon.panel.current"), px + 12f, cy, tmp.set(0.88f, 0.78f, 0.58f, 0.95f), false);
        text(batch, game.fonts.body, cur != null ? game.loc.t(cur.nameKey) : "?", px + 12f, cy - 19f, tmp.set(1f, 0.93f, 0.82f, 1f), true);
        if (cur != null) {
            wrapped(batch, game.fonts.tiny, game.loc.t(cur.descKey), px + 12f, cy - 35f, PANEL_W - 24f, 11.5f, tmp.set(0.72f, 0.68f, 0.7f, 0.92f), false);
        }
        text(batch, game.fonts.tiny, game.loc.t("weapon.panel.switch"), px + 12f, gearRowsTop() + 13f, tmp.set(0.86f, 0.76f, 0.56f, 0.95f), false);
        ArrayList<String> rows = weaponRows();
        // context 4 = the weapon list (equipped weapon shows "в руках", the rest "в сумке" / "нет")
        for (int i = 0; i < rows.size(); i++) drawGearRow(i, rows.get(i), 4);
    }

    private void drawArmorPanel(float px, int slot) {
        RunState run = game.run;
        float cy = PANEL_HEAD_Y;
        text(batch, game.fonts.small, game.loc.f("hero.panel.armorSlot", game.loc.t("hero.armor." + Items.ARMOR_SLOT_IDS[slot])),
                px + 12f, cy, tmp.set(0.88f, 0.78f, 0.58f, 0.95f), false);
        String eq = Items.equippedArmor(run, slot);
        Items.Def d = Items.byId(eq);
        text(batch, game.fonts.body, d != null ? game.loc.t(d.nameKey) : game.loc.t("slots.empty"), px + 12f, cy - 19f,
                d != null ? tmp.set(1f, 0.93f, 0.82f, 1f) : tmp.set(0.72f, 0.68f, 0.72f, 0.95f), true);
        if (d != null) {
            float y = cy - 36f;
            if (d.effectKey != null) {
                y = wrapped(batch, game.fonts.tiny, game.loc.t("hero.effectLine") + ": " + game.loc.t(d.effectKey), px + 12f, y, PANEL_W - 24f, 11.5f,
                        tmp.set(1f, 0.86f, 0.56f, 0.96f), false);
            }
            for (int i = 0; i < d.stats.length && i < d.values.length; i++) {
                if (y < PANEL_HEAD_Y - 43f) break;
                y = statLine(px + 12f, y, d.stats[i], d.values[i]);
            }
        }
        text(batch, game.fonts.tiny, game.loc.t("hero.panel.pick"), px + 12f, gearRowsTop() + 13f, tmp.set(0.86f, 0.76f, 0.56f, 0.95f), false);
        ArrayList<String> rows = armorRows(slot);
        if (rows.isEmpty()) {
            wrapped(batch, game.fonts.tiny, game.loc.t("hero.panel.noArmor"), px + 12f, gearRowsTop() - 4f, PANEL_W - 24f, 12f,
                    tmp.set(0.64f, 0.6f, 0.64f, 0.9f), false);
            return;
        }
        for (int i = 0; i < rows.size() && i < 4; i++) drawGearRow(i, rows.get(i), slot);
    }

    /** One row of the weapon / armour switcher panel; {@code context} = 4 for the weapon list, else the armour slot. */
    private void drawGearRow(int i, String id, int context) {
        float[] r = gearRowRect(i);
        boolean hov = hoverGearRow == i;
        Items.Def d = Items.byId(id);
        if (d == null) return;
        boolean active = context == 4 ? id.equals(Items.equippedWeapon(game.run)) : id.equals(Items.equippedArmor(game.run, context));
        boolean owned = context == 4 ? weaponOwned(id) : (active || Items.count(game.run, id) > 0);
        Draw.rect(batch, game.art.white, r[0], r[1], r[2], r[3], hov && owned ? tmp.set(0.17f, 0.125f, 0.14f, 0.96f)
                : (active ? tmp.set(0.13f, 0.1f, 0.12f, 0.94f) : tmp.set(0.08f, 0.066f, 0.095f, 0.84f)));
        Draw.frame(batch, game.art.white, r[0], r[1], r[2], r[3], 1f, active ? tmp.set(1f, 0.82f, 0.46f, 0.75f)
                : (hov && owned ? tmp.set(0.9f, 0.8f, 0.62f, 0.7f) : tmp.set(0.55f, 0.47f, 0.42f, 0.28f)));
        Color tint = owned ? tmp.set(Colors.hex(d.tintHex)) : tmp.set(0.45f, 0.42f, 0.46f, 0.8f);
        Color hi = owned ? tmp2.set(Math.min(1f, tint.r * 1.2f + 0.12f), Math.min(1f, tint.g * 1.2f + 0.12f), Math.min(1f, tint.b * 1.2f + 0.12f), 1f)
                : tmp2.set(0.55f, 0.52f, 0.56f, 0.8f);
        TreeIcons.draw(batch, game.art.white, d.icon, Math.round(r[0] + 5f), Math.round(r[1] + 5f), tint, hi);
        String tag = active ? game.loc.t(context == 4 ? "hero.tag.wielded" : "hero.tag.equipped")
                : (owned ? game.loc.t("hero.tag.inBag") : game.loc.t("hero.tag.notOwned"));
        layout.setText(game.fonts.tiny, tag);
        float tagW = layout.width;
        // the name gets the room left of the state tag: small font when it fits, tiny otherwise, then an ellipsis
        String name = game.loc.t(d.nameKey);
        float avail = r[2] - 21f - tagW - 10f;
        layout.setText(game.fonts.small, name);
        BitmapFont f = layout.width <= avail ? game.fonts.small : game.fonts.tiny;
        name = fitText(f, name, avail);
        text(batch, f, name, r[0] + 21f, f == game.fonts.small ? r[1] + 14f : r[1] + 13f,
                owned ? (hov ? tmp.set(1f, 0.94f, 0.78f, 1f) : tmp.set(0.93f, 0.89f, 0.83f, 0.96f)) : tmp.set(0.56f, 0.53f, 0.57f, 0.9f), owned && hov);
        Color tc = active ? tmp.set(1f, 0.86f, 0.56f, 0.95f) : (owned ? tmp.set(0.72f, 0.68f, 0.64f, 0.9f) : tmp.set(0.55f, 0.5f, 0.52f, 0.85f));
        text(batch, game.fonts.tiny, tag, r[0] + r[2] - 5f - tagW, r[1] + 14f, tc, false);
    }

    /** Right panel card of an empty armour cell (or bare hands): what is missing and how to fill it. */
    private void drawEmptyGearPanel(float px, int gear) {
        float cy = PANEL_HEAD_Y;
        String head = gear == 4 ? game.loc.t("hero.kind.weapon")
                : game.loc.f("hero.panel.armorSlot", game.loc.t("hero.armor." + Items.ARMOR_SLOT_IDS[gear]));
        text(batch, game.fonts.small, head, px + 12f, cy, tmp.set(0.88f, 0.78f, 0.58f, 0.95f), false);
        String nm = game.loc.t(gear == 4 ? "item.hands.name" : "hero.emptySlot");
        layout.setText(game.fonts.body, nm);
        BitmapFont f = layout.width <= PANEL_W - 24f ? game.fonts.body : game.fonts.small;
        text(batch, f, nm, px + 12f, cy - 20f, tmp.set(0.72f, 0.68f, 0.72f, 0.95f), true);
        wrapped(batch, game.fonts.tiny, game.loc.t("hero.hint.emptyGear"), px + 12f, cy - 42f, PANEL_W - 24f, 11.5f,
                tmp.set(0.78f, 0.74f, 0.72f, 0.95f), false);
    }

    /** Right panel: details of one bag / equipment item; {@code context} says how the item is reached. */
    private void drawItemPanel(float px, String id, boolean owned, int context) {
        Items.Def d = Items.byId(id);
        if (d == null) return;
        float cy = PANEL_HEAD_Y;
        // long item names drop to the small type instead of running past the panel border
        String itemName = game.loc.t(d.nameKey);
        layout.setText(game.fonts.body, itemName);
        BitmapFont nameFont = layout.width <= PANEL_W - 24f ? game.fonts.body : game.fonts.small;
        text(batch, nameFont, itemName, px + 12f, cy, tmp.set(1f, 0.93f, 0.82f, 1f), true);
        String kindKey = d.weapon() ? "hero.kind.weapon" : (d.armor() ? "hero.armor." + Items.ARMOR_SLOT_IDS[d.armorSlot] : "hero.kind.consumable");
        text(batch, game.fonts.tiny, game.loc.t(kindKey), px + 12f, cy - 17f, tmp.set(0.82f, 0.74f, 0.6f, 0.95f), false);
        cy -= 32f;
        if (d.effectKey != null) {
            cy = wrapped(batch, game.fonts.tiny, game.loc.t("hero.effectLine") + ": " + game.loc.t(d.effectKey), px + 12f, cy, PANEL_W - 24f, 11.5f,
                    tmp.set(1f, 0.86f, 0.56f, 0.96f), false);
            cy -= 2f;
        }
        for (int i = 0; i < d.stats.length && i < d.values.length; i++) {
            if (cy < 120f) break;
            cy = statLine(px + 12f, cy, d.stats[i], d.values[i]);
        }
        cy -= 3f;
        wrapped(batch, game.fonts.tiny, game.loc.t(d.descKey), px + 12f, cy, PANEL_W - 24f, 11.5f, tmp.set(0.72f, 0.68f, 0.7f, 0.92f), false);
        // bottom hint / state
        String foot;
        boolean good = true;
        if (context == ITEM_FROM_CELL) {
            foot = game.loc.t("hero.hint.openList");
        } else if (context == ITEM_ROW_ACTIVE && d.armor()) {
            foot = game.loc.t("hero.hint.unequip");
        } else if (context == ITEM_ROW_ACTIVE) {
            foot = game.loc.t("hero.hint.activeWeapon");
        } else if (d.weapon() || d.armor()) {
            if (owned) foot = game.loc.t(d.weapon() ? "hero.hint.equipWeapon" : "hero.hint.equipArmor");
            else foot = game.loc.t("hero.weaponNotOwned");
        } else {
            int left = Items.remainingUses(game.run, id);
            int have = Items.count(game.run, id);
            if (left <= 0) {
                foot = game.loc.t("hero.hint.noUse");
                good = false;
            } else {
                foot = game.loc.f("hero.hint.use", Items.APPLE.equals(id) ? Items.APPLE_HP : Items.BREAD_MANA, left, have);
            }
        }
        wrapList(game.fonts.tiny, foot, PANEL_W - 24f);
        float fy = 22f + (wrapTmp.size() - 1) * 11.5f;
        for (int i = 0; i < wrapTmp.size(); i++) {
            text(batch, game.fonts.tiny, wrapTmp.get(i), px + 12f, fy, good ? tmp.set(0.86f, 0.8f, 0.6f, 0.95f) : tmp.set(0.96f, 0.6f, 0.5f, 0.95f), false);
            fy -= 11.5f;
        }
    }

    private float statLine(float x, float y, String statId, float v) {
        text(batch, game.fonts.tiny, game.loc.t("tree.short." + statId), x, y, tmp.set(0.82f, 0.78f, 0.74f, 0.94f), false);
        String val = statText(statId, v);
        layout.setText(game.fonts.tiny, val);
        text(batch, game.fonts.tiny, val, panelX() + PANEL_W - 12f - layout.width, y, statTextColor(statId, v), true);
        return y - 12.5f;
    }

    // ---- tree panel -------------------------------------------------------------------------

    private void drawTreePanel(float px) {
        String fs = focusedSealId();
        if (fs != null) {
            drawSealPanel(px, fs);
            return;
        }
        TreeDef.Node fn = focusedNode();
        if (fn != null) {
            drawNodePanel(px, fn);
        } else if (rootFocused()) {
            drawRootPanel(px);
        } else {
            drawTreeTotals(px);
        }
    }

    private void drawRootPanel(float px) {
        RunState run = game.run;
        float cy = PANEL_HEAD_Y;
        if (activeTab == TAB_WEAPON) {
            drawWeaponPanel(px);
            return;
        }
        text(batch, game.fonts.body, game.loc.t(def.rootNameKey), px + 12f, cy, tmp.set(1f, 0.9f, 0.66f, 1f), true);
        cy = wrapped(batch, game.fonts.small, game.loc.t(def.rootDescKey), px + 12f, cy - 20f, PANEL_W - 24f, 16f,
                tmp.set(0.92f, 0.88f, 0.82f, 0.95f), false);
        cy -= 4f;
        wrapped(batch, game.fonts.tiny, game.loc.t(def.summaryHintKey), px + 12f, cy, PANEL_W - 24f, 12f,
                tmp.set(0.62f, 0.59f, 0.64f, 0.9f), false);
    }

    /** Seal details: what it is, what it asks and whether it can be cognized here and now. */
    private void drawSealPanel(float px, String id) {
        RunState run = game.run;
        Seals.Seal seal = Seals.forId(game.data, id);
        if (seal == null) return;
        int st = Seals.state(run, game.data, id);
        int status = sealStatus(id);
        float cy = PANEL_HEAD_Y;
        text(batch, game.fonts.body, game.loc.t(Teaching.nameKey(game.data, id)), px + 12f, cy, tmp.set(1f, 0.93f, 0.82f, 1f), true);
        String sub = game.loc.t(seal.rune ? "seal.kind.rune" : "seal.kind.spell") + " · " + game.loc.t("seal.difficulty") + " " + roman(seal.tier);
        Color sc = sealColor(id, ca);
        text(batch, game.fonts.tiny, sub, px + 12f, cy - 17f, tmp.set(Math.min(1f, sc.r * 0.9f + 0.15f), Math.min(1f, sc.g * 0.9f + 0.15f), Math.min(1f, sc.b * 0.9f + 0.15f), 0.96f), false);
        // one of the four clear states: cannot cognize / can cognize / cognized / active in a battle slot
        drawSealStatePill(px + 12f, cy - 23f, status, game.loc.t(sealStateKey(status)));
        cy -= 43f;
        cy = wrapped(batch, game.fonts.tiny, game.loc.t(Teaching.descKey(game.data, id)), px + 12f, cy, PANEL_W - 24f, 11.5f,
                tmp.set(0.86f, 0.82f, 0.76f, 0.95f), false);
        cy -= 3f;
        SpellDef sp = Teaching.spellOrNull(game.data, id);
        RuneDef rn = Teaching.runeOrNull(game.data, id);
        String mana = sp != null ? game.loc.f("slots.mana2", Math.round(sp.quick.manaCost), Math.round(sp.charged.manaCost))
                : game.loc.f("slots.mana1", Math.round(rn.manaCost));
        text(batch, game.fonts.small, mana, px + 12f, cy, tmp.set(0.96f, 0.88f, 0.68f, 0.96f), true);
        cy -= 17f;
        if (seal.darkCost > 0) {
            drawOrb(5, px + 17f, cy - 5f, 11f, st == Seals.ST_LOCKED && Seals.NEED_DARK.equals(Seals.needKey(run, game.data, id)) ? 0.6f : 1f, false);
            text(batch, game.fonts.tiny, game.loc.f("seal.cost.dark", seal.darkCost), px + 26f, cy, tmp.set(0.88f, 0.76f, 0.98f, 0.96f), false);
            cy -= 15f;
        }
        if (st == Seals.ST_KNOWN) {
            if (status == SEAL_ST_KNOWN) {
                wrapped(batch, game.fonts.tiny, game.loc.t("seal.state.hintSlot"), px + 12f, cy, PANEL_W - 24f, 11.5f,
                        tmp.set(0.74f, 0.7f, 0.7f, 0.95f), false);
            }
            return;
        }
        if (st == Seals.ST_AVAILABLE) {
            if (canCognizeHere(id)) {
                drawPanelButton(px, game.loc.t("seal.btn.cognize"), true, hoverButton, false, true);
            } else {
                wrapped(batch, game.fonts.tiny, game.loc.t(seal.rune ? "seal.need.desk.rune" : "seal.need.desk.spell"), px + 12f, cy, PANEL_W - 24f, 11.5f,
                        tmp.set(0.76f, 0.72f, 0.68f, 0.95f), false);
                drawPanelButton(px, game.loc.t("seal.btn.cognize"), false, false, false, false);
            }
            return;
        }
        String need = Seals.needKey(run, game.data, id);
        String msg;
        if (Seals.NEED_ELEMENT.equals(need)) msg = game.loc.t("seal.need.element");
        else if (Seals.NEED_PREV.equals(need)) {
            String pre = Seals.prereqId(game.data, id);
            msg = game.loc.f("seal.need.prev", pre == null ? "?" : game.loc.t(Teaching.nameKey(game.data, pre)));
        } else if (Seals.NEED_DARK.equals(need)) msg = game.loc.f("seal.need.dark", seal.darkCost, run.darkOrbs);
        else msg = game.loc.t("seal.need.unknown");
        wrapped(batch, game.fonts.small, msg, px + 12f, cy, PANEL_W - 24f, 15f, tmp.set(BAD.r, BAD.g, BAD.b, 1f), false);
    }

    /** Totals of the active tree, grouped by branch (each branch caption in its own colour). */
    private void drawTreeTotals(float px) {
        RunState run = game.run;
        float cy = PANEL_HEAD_Y;
        text(batch, game.fonts.small, game.loc.t(def.summaryKey), px + 12f, cy, tmp.set(0.88f, 0.78f, 0.58f, 0.95f), false);
        cy -= 19f;
        // values: the core tree sums PlayerMods (tree + socketed sigils); weapon / rune trees their own totals
        Map<String, Float> vals = new java.util.HashMap<>();
        Map<String, Float> own = def.sheetStatIds != null ? TreeDef.totals(def, levels) : null;
        if (own != null) {
            for (Map.Entry<String, Float> e : own.entrySet()) vals.put(e.getKey(), e.getValue());
        } else {
            PlayerMods mods = PlayerMods.compute(run);
            for (String id : CoreTree.STAT_IDS) vals.put(id, mods.total(id));
        }
        java.util.HashSet<String> shown = new java.util.HashSet<>();
        float top = cy;
        // leave the bottom strip free for the sigil counter (core) and the panning hint
        float minY = 74f;
        for (int b = 0; b < def.branchNameKeys.length; b++) {
            ArrayList<String> stats = new ArrayList<>();
            for (TreeDef.Node n : def.nodes) {
                if (n.branch != b) continue;
                for (String sid : n.stats) if (!stats.contains(sid)) stats.add(sid);
            }
            if (stats.isEmpty()) continue;
            cy = drawSheetSection(px, cy, game.loc.t(def.branchNameKeys[b]), branchColors[b],
                    stats.toArray(new String[0]), vals, shown, minY);
        }
        if (shown.isEmpty()) {
            wrapped(batch, game.fonts.tiny, game.loc.t(def.summaryHintKey), px + 12f, top, PANEL_W - 24f, 11.5f,
                    tmp.set(0.64f, 0.6f, 0.64f, 0.9f), false);
        } else if (own == null) {
            text(batch, game.fonts.tiny, game.loc.f("tree.sigils.count", run.sigils.size(), SigilForms.all().length),
                    px + 12f, 52f, tmp.set(0.74f, 0.7f, 0.64f, 0.94f), false);
        }
        wrapList(game.fonts.tiny, game.loc.t("tree.panHint"), PANEL_W - 24f);
        drawPanelFootHint(px, 23f);
    }

    private void drawNodePanel(float px, TreeDef.Node n) {
        RunState run = game.run;
        boolean socketOpened = n.socket && TreeDef.level(levels, n.id) >= 1;
        SigilData sig = socketOpened ? CoreTree.socketed(run, n.id) : null;
        text(batch, game.fonts.body, game.loc.t(n.nameKey), px + 12f, PANEL_HEAD_Y, tmp.set(1f, 0.93f, 0.82f, 1f), true);
        Color bc = branchColors[n.branch];
        String sub = game.loc.t(def.branchNameKeys[n.branch]) + " · "
                + (n.socket ? game.loc.t("tree.socketType") : game.loc.f("tree.level", TreeDef.level(levels, n.id), n.maxLevel));
        text(batch, game.fonts.tiny, sub, px + 12f, PANEL_HEAD_Y - 16f, tmp.set(bc.r * 0.92f, bc.g * 0.92f, bc.b * 0.92f, 0.95f), false);

        if (socketOpened) {
            if (sig != null) drawSocketCard(px, sig);
            else drawSocketEmpty(px, n);
            return;
        }

        float cy = wrapped(batch, game.fonts.small, game.loc.t(n.descKey), px + 12f, PANEL_HEAD_Y - 34f, PANEL_W - 24f, 16f,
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
        // price of the next level: in-game orb sprites (own element first, then extra elements, power)
        cy -= 3f;
        cy = drawCostRow(px, cy, n);
        if (!TreeDef.unlocked(levels, n)) {
            cy -= 1f;
            TreeDef.Node p = def.node(n.parent);
            String req = game.loc.f("tree.need", p != null ? game.loc.t(p.nameKey) : "?", n.parentLevel);
            wrapped(batch, game.fonts.small, req, px + 12f, cy, PANEL_W - 24f, 15f, tmp.set(0.96f, 0.6f, 0.48f, 1f), false);
        }
        drawActionButton(px, n);
    }

    /** Current total of a stat: core stats include socketed sigils (PlayerMods), the rest is tree-only. */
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

    /** "Цена:" row in the node panel: one orb sprite + "×N" per orb kind of one level. */
    private float drawCostRow(float px, float cy, TreeDef.Node n) {
        RunState run = game.run;
        String label = game.loc.t("tree.cost.label");
        float x0 = px + 12f, right = px + PANEL_W - 10f;
        text(batch, game.fonts.small, label, x0, cy, tmp.set(0.74f, 0.7f, 0.66f, 0.95f), false);
        layout.setText(game.fonts.small, label);
        float x = x0 + layout.width + 7f;
        float top = cy;
        int[] v = TreeDef.costVector(run, n);
        int own = TreeDef.ownIndex(run);
        for (int kind = 0; kind <= 4; kind++) {
            int cnt = kind < 4 ? v[kind] : n.costPower;
            if (cnt <= 0) continue;
            String num = "×" + cnt;
            layout.setText(game.fonts.small, num);
            float chipW = 13f + layout.width + 6f;
            if (x + chipW - 6f > right && x > x0 + 2f) {
                top -= 21f;
                x = x0 + 2f;
            }
            drawOrb(kind, x + 5.5f, top - 7f, 11f, 1f, false);
            boolean isOwn = kind == own;
            text(batch, game.fonts.small, num, x + 12f, top, isOwn ? tmp.set(1f, 0.93f, 0.76f, 1f) : tmp.set(0.94f, 0.9f, 0.84f, 0.96f), true);
            x += chipW;
        }
        if (n.hasExtraCost()) {
            top -= 14f;
            top = wrapped(batch, game.fonts.tiny, game.loc.t("tree.cost.mixed"), x0, top, PANEL_W - 24f, 12f,
                    tmp.set(0.62f, 0.59f, 0.64f, 0.9f), false);
        }
        return top - 2f;
    }

    private void drawActionButton(float px, TreeDef.Node n) {
        int act = panelAction(n);
        if (act == PA_NONE) return;
        String label;
        boolean enabled = false;
        boolean danger = false;
        switch (act) {
            case PA_BUY:
                enabled = true;
                label = game.loc.t(n.costPower > 0 && n.socket ? "tree.btn.open" : "tree.btn.upgrade");
                break;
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
        Color tc = enabled ? tmp.set(1f, 0.93f, 0.78f, 1f)
                : (danger ? tmp.set(0.9f, 0.62f, 0.55f, 0.9f) : tmp.set(0.6f, 0.57f, 0.58f, 0.85f));
        ctext(batch, game.fonts.small, label, x + w * 0.5f, y + h - 7f, tc, enabled && hov);
    }

    private void drawSocketEmpty(float px, TreeDef.Node n) {
        RunState run = game.run;
        text(batch, game.fonts.small, game.loc.t("tree.freeSigils"), px + 12f, PANEL_HEAD_Y - 34f, tmp.set(0.88f, 0.78f, 0.58f, 0.95f), false);
        ArrayList<SigilData> free = CoreTree.freeSigils(run);
        if (free.isEmpty()) {
            wrapped(batch, game.fonts.small, game.loc.t("tree.noFreeSigils"), px + 12f, PANEL_HEAD_Y - 53f, PANEL_W - 24f, 16f,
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
        text(batch, game.fonts.small, sigilName(s), r[0] + 26f, r[1] + 25f,
                hov ? tmp.set(1f, 0.94f, 0.78f, 1f) : tmp.set(0.93f, 0.89f, 0.83f, 0.96f), hov);
        text(batch, game.fonts.tiny, game.loc.t("forge.grade." + s.grade()) + " · " + s.score, r[0] + 26f, r[1] + 12f,
                tmp.set(gc.r, gc.g, gc.b, 0.92f), false);
    }

    private void drawSocketCard(float px, SigilData s) {
        Color gc = GRADE_COL[Math.max(0, Math.min(4, s.grade()))];
        float gx = px + 12f, gy = PANEL_HEAD_Y - 68f, gs = 38f;
        Draw.rect(batch, game.art.white, gx, gy, gs, gs, tmp.set(0.04f, 0.035f, 0.06f, 0.95f));
        Draw.frame(batch, game.art.white, gx, gy, gs, gs, 1f, tmp.set(gc.r, gc.g, gc.b, 0.55f));
        drawMiniGlyph(s.glyph, gx + 6f, gy + 6f, gs - 12f, tmp.set(gc.r, gc.g, gc.b, 0.98f),
                tmp2.set(Math.min(1f, gc.r + 0.22f), Math.min(1f, gc.g + 0.22f), Math.min(1f, gc.b + 0.22f), 1f));
        float cy = wrapped(batch, game.fonts.small, sigilName(s), px + 58f, PANEL_HEAD_Y - 30f, PANEL_W - 70f, 15f, tmp.set(1f, 0.93f, 0.82f, 1f), true);
        text(batch, game.fonts.tiny, game.loc.t("forge.grade." + s.grade()) + " · " + s.score, px + 58f, cy, tmp.set(gc.r, gc.g, gc.b, 0.95f), false);
        float sy = PANEL_HEAD_Y - 78f;
        for (int i = 0; i < SigilForms.STAT_COUNT; i++) {
            int v = s.stat(i);
            if (v == 0) continue;
            text(batch, game.fonts.tiny, sigilStatLine(i, v), px + 12f, sy, sigilStatColor(v), false);
            sy -= 13f;
        }
        sy -= 2f;
        wrapped(batch, game.fonts.tiny, game.loc.t("tree.socketActive"), px + 12f, sy, PANEL_W - 24f, 13f, tmp.set(0.64f, 0.6f, 0.64f, 0.9f), false);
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

    // ---- stat formatting -------------------------------------------------------------------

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
                || RuneTree.ST_SECOND_NOVA.equals(statId) || RuneTree.ST_WAVE_ECHO.equals(statId);
    }

    /** Formatting for any stat id: weapon/rune stats have flat, boolean and inverted kinds; the rest is core/gear. */
    private String statText(String statId, float v) {
        if (isBoolStat(statId)) return game.loc.t(v > 0.5f ? "tree.yes" : "tree.no");
        if (WeaponTree.statIndex(statId) >= 0 || RuneTree.statIndex(statId) >= 0) {
            long n = Math.round(v);
            if (WeaponTree.ST_PIERCE.equals(statId)) {
                if (n == 0) return "0";
                return (n > 0 ? "+" : "-") + Math.abs(n);
            }
            if (n == 0) return "0%";
            // "steady hand" lowers the success threshold and weapon "thrift" makes spells cheaper: a positive value is shown as a discount
            boolean inverted = RuneTree.ST_EASE.equals(statId) || WeaponTree.ST_CAST_ECO.equals(statId);
            return ((n > 0) != inverted ? "+" : "-") + Math.abs(n) + "%";
        }
        return statValue(statId, v);
    }

    private Color statTextColor(String statId, float v) {
        if (isBoolStat(statId)) {
            return v > 0.5f ? tmp.set(0.9f, 0.88f, 0.62f, 1f) : tmp.set(0.56f, 0.53f, 0.57f, 0.9f);
        }
        if (PlayerMods.ST_GUARD.equals(statId) || PlayerMods.ST_PACE.equals(statId)) return statValueColor(statId, v);
        if (WeaponTree.statIndex(statId) >= 0 || RuneTree.statIndex(statId) >= 0) {
            long n = Math.round(v);
            if (n == 0) return tmp.set(0.56f, 0.53f, 0.57f, 0.9f);
            return n > 0 ? tmp.set(0.9f, 0.88f, 0.62f, 1f) : tmp.set(0.96f, 0.52f, 0.44f, 1f);
        }
        return statValueColor(statId, v);
    }

    // ---- glyph helpers -----------------------------------------------------------------------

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

    private TextureRegion spellSprite(SpellDef sp) {
        if (sp.quick != null && sp.quick.sprite != null && !sp.quick.sprite.isEmpty()) return game.art.projectile(sp.quick.sprite);
        String el = sp.element == null ? "fire" : sp.element;
        return game.art.projectile("fire".equals(el) ? "fireball" : "fireball_" + el);
    }

    // ---- text helpers ------------------------------------------------------------------------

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
        PixelText.draw(batch, layout, font, s, x, y, color, shadow);
    }

    private void ctext(SpriteBatch batch, BitmapFont font, String s, float centerX, float y, Color color, boolean shadow) {
        PixelText.centered(batch, layout, font, s, centerX, y, color, shadow);
    }

    // ---- custom pixel cursor (the same arrow as everywhere else) ----------------------------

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

    private void ensureCleanWindowedSize() {
        // dev switches pass explicit sizes; the real window logic lives in the launcher defaults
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
