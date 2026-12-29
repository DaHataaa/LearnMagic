package com.learnmagic.interior;

import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Array;
import com.learnmagic.engine.Colliders;
import com.learnmagic.engine.Light2D;
import com.learnmagic.engine.Lighting;
import com.learnmagic.engine.TileMap;
import com.learnmagic.gfx.Art;

/**
 * Hearthglen interior rooms (shop, forge, library, school, training hall) built
 * on the same engine pieces as the town: TileMap (4 floor variants + wall,
 * wainscot and cornice rows), Colliders, Lighting with occluders, Y-sorted props
 * and interactables. Every room is 23 tiles tall (64 px wall band + 304 px
 * floor) and 40-44 tiles wide, so the whole wall is visible on a 16:9 screen.
 */
public final class InteriorMap {
    public static final int TILE = 16;
    public static final int WALL_ROWS = 4;
    public static final float WALL_H = WALL_ROWS * TILE;
    public static final int ROWS = 23;
    /** Top of the walkable floor (world y where the back wall starts). */
    public static final float FLOOR_TOP = ROWS * TILE - WALL_H; // 304

    /** Supported room ids, in theme tilesheet order. */
    public static final String[] IDS = {"shop", "forge", "library", "school", "training"};

    public static boolean isInterior(String id) {
        if (id == null) return false;
        for (String s : IDS) if (s.equals(id)) return true;
        return false;
    }

    public static int themeIndex(String id) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return i;
        return 0;
    }

    public static final class Prop {
        public String name;
        public TextureRegion region;
        public float x;          // centre
        public float y;          // base bottom
        public float sortY;
        public float halfW;      // hover footprint half width
        public float height;     // hover footprint height
        public String nameKey;
        public String actionKey;
        public String noticeKey;
        public boolean clickable;
    }

    public static final class WallDecor {
        public TextureRegion region;
        public float x, y;       // centre x, base y
        public boolean clickable;
        public float halfW, height;
        public String nameKey, actionKey, noticeKey;
    }

    public static final class Decal {
        public TextureRegion region;
        public float x, y;       // bottom-left
        public float alpha = 1f;
    }

    public static final class Npc {
        public TextureRegion region;
        public float x, y;       // feet
        public float circleR = 5f;
        /** Dialogue content id for TownDialogues ("merchant", "smith", ...). */
        public String dialogueId;
        public String nameKey;
        public String[] lineKeys;
        public boolean talked;
    }

    public final String id;
    public final int theme;
    public final int cols, rows = ROWS;
    public final float width, height;
    public final float floorTop = FLOOR_TOP;
    public final TileMap tiles;
    public final Colliders colliders;
    public final Lighting lighting = new Lighting();
    public final Array<Decal> decals = new Array<>();
    public final Array<WallDecor> wallDecor = new Array<>();
    public final Array<Prop> props = new Array<>();
    public final Array<Npc> npcs = new Array<>();

    public float doorX;
    public final Rectangle doorTrigger = new Rectangle();
    public float spawnX, spawnY;

    private final Art art;

    public static float dist(float x1, float y1, float x2, float y2) {
        float dx = x1 - x2;
        float dy = y1 - y2;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    public InteriorMap(Art art, String id) {
        this.art = art;
        this.id = id;
        this.theme = themeIndex(id);
        cols = "library".equals(id) || "school".equals(id) ? 44 : ("training".equals(id) ? 42 : 40);
        width = cols * TILE;
        height = rows * TILE;
        tiles = new TileMap(cols, rows, TILE);
        colliders = new Colliders(8f, 8f, width - 8f, height - 8f);
        buildTiles();
        switch (id) {
            case "shop": buildShop(); break;
            case "forge": buildForge(); break;
            case "library": buildLibrary(); break;
            case "school": buildSchool(); break;
            default: buildTraining(); break;
        }
        // north wall band is solid: the hero walks on the floor only
        colliders.addRect(0f, floorTop, width, WALL_H + 2f);
        doorTrigger.set(doorX - 15f, 0f, 30f, 24f);
        spawnX = doorX;
        spawnY = 46f;
    }

    // =========================================================================
    // Building blocks
    // =========================================================================

    private void buildTiles() {
        int floorRows = rows - WALL_ROWS;
        for (int x = 0; x < cols; x++) {
            for (int y = 0; y < rows; y++) {
                int t;
                int h = (x * 7 + y * 13 + x * y * 3) & 15;
                if (y < floorRows) {
                    t = h < 5 ? 0 : (h < 10 ? 1 : (h < 14 ? 2 : 3));
                } else if (y == rows - 1) {
                    t = 7;
                } else if (y == floorRows) {
                    t = 6;
                } else {
                    t = ((x + y) & 1) == 0 ? 4 : 5;
                }
                tiles.set(x, y, t);
            }
        }
    }

    private void decal(String name, float x, float y) {
        Decal d = new Decal();
        d.region = art.interior(name);
        d.x = x;
        d.y = y;
        decals.add(d);
    }

    private WallDecor wall(String name, float cx, float baseY) {
        WallDecor w = new WallDecor();
        w.region = art.interior(name);
        w.x = cx;
        w.y = baseY;
        wallDecor.add(w);
        return w;
    }

    /** Wall-mounted clickable note (e.g. the school chalk board): same tooltip / notice language as props. */
    private WallDecor wallClickable(WallDecor w, float halfW, float height, String nameKey, String actionKey, String noticeKey) {
        w.clickable = true;
        w.halfW = halfW;
        w.height = height;
        w.nameKey = nameKey;
        w.actionKey = actionKey;
        w.noticeKey = noticeKey;
        return w;
    }

    private Prop prop(String name, float x, float y) {
        Prop p = new Prop();
        p.name = name;
        p.region = art.interior(name);
        p.x = x;
        p.y = y;
        p.sortY = y;
        p.halfW = p.region.getRegionWidth() * 0.5f;
        p.height = p.region.getRegionHeight();
        props.add(p);
        return p;
    }

    /** Solid deco prop: rectangle collider (w x depth) at its base, optional light occluder. */
    private Prop solid(Prop p, float w, float depth, float dy, boolean occluder) {
        colliders.addRect(p.x - w * 0.5f, p.y + dy, w, depth);
        if (occluder) lighting.addRect(p.x - w * 0.5f, p.y + dy, w, Math.max(depth, 12f));
        return p;
    }

    private Prop solidCircle(Prop p, float r, float dy, boolean occluder) {
        colliders.addCircle(p.x, p.y + dy + 2f, r);
        if (occluder) lighting.addCircle(p.x, p.y + dy + 8f, r + 2f);
        return p;
    }

    private Prop clickable(Prop p, float halfW, float height, String nameKey, String noticeKey) {
        p.clickable = true;
        p.halfW = halfW;
        p.height = height;
        p.nameKey = nameKey;
        p.actionKey = "act.inspect";
        p.noticeKey = noticeKey;
        return p;
    }

    private Npc npc(String name, float x, float y, String dialogueId, String nameKey, String... lines) {
        addNpcRegion(art.interior(name), x, y, dialogueId, nameKey, lines);
        return npcs.peek();
    }

    /** Adds an NPC (interior sprite or a town-atlas region such as merchant / smith / director). */
    private void addNpcRegion(TextureRegion region, float x, float y, String dialogueId, String nameKey, String... lines) {
        Npc n = new Npc();
        n.region = region;
        n.x = x;
        n.y = y;
        n.dialogueId = dialogueId;
        n.nameKey = nameKey;
        n.lineKeys = lines;
        npcs.add(n);
        colliders.addCircle(x, y + 3f, n.circleR);
        lighting.addCircle(x, y + 9f, 5.5f);
    }

    private Light2D lamp(float x, float y, float radius, float intensity, float flicker) {
        Light2D l = lighting.addWarm(x, y, radius, intensity, flicker);
        l.castShadows = true;
        return l;
    }

    private Light2D glow(float x, float y, float radius, float r, float g, float b, float intensity, float flicker) {
        Light2D l = lighting.add(x, y, radius, r, g, b, intensity);
        l.flickerSpeed = flicker;
        l.castShadows = false;
        return l;
    }

    private Light2D windowLight(float x, float y, float radius, float intensity) {
        return glow(x, y, radius, 0.55f, 0.68f, 1.0f, intensity, 0f);
    }

    private void addDoor(float x) {
        doorX = x;
        decal("door_front", x - 20f, 0f);
        decal("mat", x - 22f, 21f);
    }

    // =========================================================================
    // SHOP — "У Марты": warm wood, cream plaster, teal/red accents
    // =========================================================================

    private void buildShop() {
        lighting.setAmbient(0.44f, 0.38f, 0.44f);
        addDoor(92f);
        decal("rug_teal", 156f, 62f);
        decal("moon_shaft", 62f, 176f);

        wall("window_wide", 100f, 314f);
        wall("painting_a", 136f, 324f);
        wall("sconce", 219f, 306f);
        solid(prop("shop_hearth", 176f, 306f), 48f, 14f, -2f, false);
        wall("shop_shelves", 300f, 306f);
        wall("shop_cloth", 396f, 306f);
        wall("shop_sign", 462f, 322f);
        wall("painting_b", 512f, 324f);
        wall("clock", 552f, 324f);

        // counter with goods + Marta behind it
        Prop counter = prop("shop_counter", 400f, 150f);
        solid(counter, 98f, 16f, -2f, true);
        addNpcRegion(art.npcMerchant, 412f, 198f, "merchant", "npc.merchant.name");

        // hanging lamp over the counter + bundles of herbs drying from the ceiling
        prop("hanging_lamp", 400f, 270f);
        prop("shop_herbs", 252f, 268f);
        // barrel of apples (Marta lets you take one), crates, baskets, the cat on the rug (purr it)
        Prop apples = solidCircle(prop("shop_barrel", 610f, 292f), 6f, 0f, true);
        clickable(apples, 12f, 26f, "prop.barrel.name", "prop.barrel.notice");
        apples.actionKey = "act.take";
        solid(prop("shop_crates", 168f, 40f), 40f, 12f, -2f, false);
        solid(prop("shop_crates", 566f, 40f), 40f, 12f, -2f, false);
        prop("shop_basket", 40f, 200f);
        prop("shop_basket", 470f, 64f);
        Prop cat = prop("shop_cat", 192f, 66f);
        clickable(cat, 14f, 16f, "prop.cat.name", "prop.cat.notice");
        cat.actionKey = "act.pet";
        // more life: plant by the window, stool beside the counter, chest and sack by the wall
        solidCircle(prop("plant", 44f, 278f), 4f, 0f, false);
        solidCircle(prop("stool", 330f, 176f), 4f, 0f, false);
        solid(prop("chest", 528f, 184f), 24f, 10f, -2f, true);
        solidCircle(prop("sack", 596f, 240f), 5f, 0f, false);
        solidCircle(prop("barrel", 618f, 58f), 5f, 0f, false);

        // lights: hanging lamp, candle on the counter, hearth, cool moonlight, wall sconce
        lamp(400f, 284f, 112f, 1.02f, 1.0f);
        Light2D candle = lamp(420f, 176f, 48f, 0.55f, 1.3f);
        candle.castShadows = false;
        glow(176f, 330f, 150f, 1.0f, 0.62f, 0.34f, 1.0f, 1.5f);          // small hearth
        windowLight(104f, 238f, 88f, 0.55f);                               // moonlight pool
        glow(219f, 326f, 54f, 1.0f, 0.72f, 0.42f, 0.52f, 1.2f);            // wall sconce
    }

    // =========================================================================
    // FORGE — soot, stone, glowing coals
    // =========================================================================

    private void buildForge() {
        lighting.setAmbient(0.37f, 0.32f, 0.41f);
        addDoor(88f);
        decal("moon_shaft", 58f, 180f);

        wall("window_small", 86f, 316f);
        wall("forge_tools", 246f, 320f);
        wall("painting_c", 191f, 324f);
        wall("painting_a", 476f, 324f);
        wall("sconce", 522f, 306f);

        // big hearth + bellows at the back, rack by the left wall
        solid(prop("forge_hearth", 380f, 302f), 86f, 14f, -2f, false);
        prop("forge_bellows", 310f, 304f);
        solid(prop("forge_rack", 146f, 304f), 46f, 12f, -2f, true);

        // anvil on a stump, Bran beside it
        solid(prop("forge_anvil", 404f, 178f), 26f, 10f, -2f, true);
        addNpcRegion(art.npcSmith, 456f, 190f, "smith", "npc.smith.name");

        // rune plate pedestal (interactive)
        Prop plate = prop("forge_runeplate", 288f, 150f);
        solid(plate, 30f, 10f, -2f, false);
        clickable(plate, 26f, 26f, "prop.runeplate.name", "prop.runeplate.notice");
        plate.actionKey = "act.forge";

        // orb crucible (interactive): the ONLY place where orbs are fused into orbs of power / dark orbs
        Prop crucible = prop("forge_crucible", 178f, 172f);
        solid(crucible, 20f, 8f, -2f, false);
        clickable(crucible, 20f, 30f, "prop.crucible.name", "prop.crucible.notice");
        crucible.actionKey = "act.melt";

        // quench barrel (hisses with steam), coal pit (stoke it), grindstone (throw sparks), ingots
        Prop quench = solidCircle(prop("forge_quench", 566f, 118f), 7f, 0f, true);
        clickable(quench, 12f, 28f, "prop.quench.name", "prop.quench.notice");
        quench.actionKey = "act.inspect";
        Prop coalpit = prop("forge_coal", 566f, 236f);
        coalpit.name = "forge_coalpit";
        clickable(coalpit, 18f, 16f, "prop.coalpit.name", "prop.coalpit.notice");
        coalpit.actionKey = "act.stoke";
        Prop grind = solid(prop("forge_grindstone", 494f, 244f), 24f, 10f, -2f, true);
        clickable(grind, 15f, 24f, "prop.grindstone.name", "prop.grindstone.notice");
        grind.actionKey = "act.inspect";
        prop("forge_ingots", 432f, 212f);
        prop("forge_coal", 52f, 138f);
        prop("hanging_lamp", 186f, 262f);
        // more life: Bran's cloak on a rack, tool chest, crate, spare barrel, coal sack, broom, stool
        solidCircle(prop("coat_rack", 40f, 288f), 4f, 0f, false);
        Prop forgeChest = prop("chest", 514f, 290f);
        forgeChest.name = "chest_forge";
        solid(forgeChest, 26f, 10f, -2f, true);
        clickable(forgeChest, 16f, 26f, "prop.chest.name", "prop.chest.notice");
        forgeChest.actionKey = "act.chest";
        solid(prop("crate_small", 54f, 258f), 16f, 8f, -2f, false);
        solidCircle(prop("barrel", 618f, 244f), 5f, 0f, false);
        solidCircle(prop("sack", 612f, 92f), 5f, 0f, false);
        prop("broom", 114f, 294f);
        solidCircle(prop("stool", 438f, 158f), 4f, 0f, false);

        // lights: hearth (shadow-casting, reaches across the room), ember fill, rune plate glow, lamp, window
        Light2D fire = lighting.add(382f, 326f, 250f, 1.0f, 0.56f, 0.26f, 1.3f);
        fire.flickerSpeed = 1.6f;
        fire.phase = 1.1f;
        glow(382f, 196f, 150f, 1.0f, 0.62f, 0.36f, 0.36f, 1.6f);         // warm bounce on the floor
        glow(380f, 290f, 96f, 1.0f, 0.74f, 0.38f, 0.62f, 2.0f);
        glow(288f, 170f, 78f, 1.0f, 0.72f, 0.42f, 0.62f, 0.5f);
        lamp(186f, 276f, 96f, 0.8f, 1.1f);
        glow(522f, 326f, 54f, 1.0f, 0.72f, 0.42f, 0.5f, 1.2f);            // wall sconce by the ingots
        windowLight(90f, 238f, 70f, 0.42f);
    }

    // =========================================================================
    // LIBRARY — deep indigo, books, candle-lit reading tables
    // =========================================================================

    private void buildLibrary() {
        lighting.setAmbient(0.34f, 0.33f, 0.49f);
        addDoor(352f);
        decal("rug_red", 304f, 62f);
        decal("moon_shaft", 172f, 176f);
        decal("moon_shaft", 326f, 176f);

        // back wall: five tall shelves + two arched windows (the top-right corner stays calm for the HUD)
        float[][] shelves = {{66f, 0}, {114f, 1}, {162f, 0}, {264f, 1}, {312f, 0}};
        for (float[] sh : shelves) {
            Prop p = prop(sh[1] == 0f ? "lib_shelf_a" : "lib_shelf_b", sh[0], 304f);
            solid(p, 38f, 12f, -2f, true);
        }
        wall("window_arch", 212f, 312f);
        wall("window_arch", 366f, 312f);
        wall("lib_map", 404f, 324f);
        wall("painting_b", 438f, 324f);

        // freestanding shelves forming aisles on the left + ladder
        solid(prop("lib_shelf_b", 122f, 226f), 38f, 12f, -2f, true);
        solid(prop("lib_shelf_a", 230f, 226f), 38f, 12f, -2f, true);
        solid(prop("lib_shelf_b", 86f, 204f), 38f, 12f, -2f, true);
        prop("lib_ladder", 158f, 226f);

        // right side: reading corner with shelves, scroll cabinet, globe
        solid(prop("lib_shelf_a", 596f, 226f), 38f, 12f, -2f, true);
        solid(prop("lib_shelf_b", 648f, 164f), 38f, 12f, -2f, true);
        Prop scrolls = solid(prop("lib_scrollrack", 654f, 256f), 26f, 10f, -2f, false);
        clickable(scrolls, 16f, 26f, "prop.scrollrack.name", "prop.scrollrack.notice");
        scrolls.actionKey = "act.inspect";
        Prop globe = solidCircle(prop("lib_globe", 548f, 268f), 6f, 0f, true);
        clickable(globe, 11f, 26f, "prop.globe.name", "prop.globe.notice");
        globe.actionKey = "act.spin";

        // reading table with two candles
        Prop table = prop("lib_table", 424f, 150f);
        solid(table, 62f, 14f, -2f, true);
        lamp(412f, 174f, 58f, 0.72f, 1.3f);
        lamp(442f, 176f, 56f, 0.68f, 1.5f);

        // pedestal with the glowing book
        Prop ped = prop("lib_pedestal", 352f, 120f);
        solid(ped, 24f, 10f, -2f, false);
        clickable(ped, 20f, 38f, "prop.pedestal.name", "prop.pedestal.notice");
        ped.actionKey = "act.read";

        // book piles
        prop("lib_bookpile", 78f, 52f);
        prop("lib_bookpile", 648f, 92f);
        prop("lib_bookpile", 286f, 58f);
        prop("lib_bookpile", 162f, 92f);
        // more life: plants in the corners, a stool by the pedestal, a sack and a broom
        solidCircle(prop("plant", 48f, 280f), 4f, 0f, false);
        solidCircle(prop("plant", 658f, 278f), 4f, 0f, false);
        solidCircle(prop("stool", 322f, 116f), 4f, 0f, false);
        solidCircle(prop("sack", 518f, 286f), 5f, 0f, false);
        prop("broom", 690f, 58f);

        // librarian
        npc("npc_librarian", 292f, 142f, "librarian", "int.lib.name");

        // lights: two warm hanging lamps (shadow-casting), pedestal violet, two cool windows
        prop("hanging_lamp", 250f, 262f);
        prop("hanging_lamp", 500f, 258f);
        prop("lib_chandelier", 378f, 286f);
        lamp(250f, 276f, 104f, 1.0f, 1.1f);
        lamp(500f, 272f, 104f, 0.96f, 1.2f);
        glow(378f, 270f, 92f, 1.0f, 0.82f, 0.56f, 0.4f, 1.3f);            // candle chandelier fill
        glow(352f, 150f, 66f, 0.62f, 0.54f, 1.0f, 0.62f, 0.5f);
        windowLight(204f, 228f, 76f, 0.48f);
        windowLight(360f, 228f, 76f, 0.48f);
    }

    // =========================================================================
    // SCHOOL — two halls under one roof: the weapon hall (spell seals) on the left,
    // the rune hall (rune seals) on the right, the headmaster's apse and the Altar of
    // the Elements between them. The old rune circle is gone.
    // =========================================================================

    private void buildSchool() {
        lighting.setAmbient(0.39f, 0.37f, 0.50f);
        addDoor(352f);
        decal("rug_red", 300f, 64f);
        decal("moon_shaft", 206f, 186f);
        decal("moon_shaft", 492f, 186f);

        // ---- back wall: weapon hall (left) ----
        glazedHearth(56f);
        wall("window_arch", 122f, 312f);
        wall("hall_banner_weapon", 182f, 312f);
        WallDecor board = wall("school_board", 250f, 318f);
        wallClickable(board, 36f, 38f, "prop.board.name", "act.read", "prop.board.notice");
        // ---- back wall: headmaster's apse (centre) ----
        wall("school_banner", 352f, 312f);
        wall("clock", 322f, 324f);
        // ---- back wall: rune hall (right) ----
        wall("window_arch", 452f, 312f);
        wall("school_arms", 482f, 318f);
        wall("hall_banner_rune", 508f, 312f);
        Prop cabinet = prop("school_cabinet", 566f, 302f);
        solid(cabinet, 40f, 12f, -2f, true);
        clickable(cabinet, 23f, 66f, "prop.cabinet.name", "prop.cabinet.notice");
        // stairs to the dark upper floor + the hooded dark mentor beside them
        solid(prop("school_stairs", 650f, 300f), 48f, 14f, -2f, false);
        addNpcRegion(art.interior("npc_dark"), 650f, 262f, "dark", "npc.dark.name");

        // ---- partition walls splitting the room into the two halls and the apse ----
        for (float px : new float[]{300f, 404f}) {
            Prop part = prop("school_partition", px, 196f);
            part.sortY = 197f;
            colliders.addRect(px - 12f, 194f, 24f, 112f);
            lighting.addRect(px - 12f, 194f, 24f, 112f);
        }

        // ---- Altar of the Elements (centre aisle): the ritual of the element starts here ----
        Prop altar = prop("school_altar", 352f, 132f);
        solidCircle(altar, 11f, 1f, false);
        clickable(altar, 23f, 50f, "prop.altar.name", "prop.altar.notice");
        altar.actionKey = "act.altar";

        // ---- headmaster's desk + director Silas behind it (centre apse) ----
        Prop desk = prop("school_desk", 352f, 222f);
        solid(desk, 64f, 14f, -2f, true);
        addNpcRegion(art.npcDirector, 352f, 258f, "director", "npc.director.name");
        Light2D deskCandle = lamp(362f, 254f, 52f, 0.58f, 1.2f);
        deskCandle.castShadows = false;

        // ---- the desks of the two halls: three columns in two rows on each side ----
        float[] rows = {182f, 102f};
        float[] weaponCols = {88f, 164f, 240f};
        float[] runeCols = {464f, 540f, 616f};
        for (float y : rows) {
            for (float x : weaponCols) addHallDesk("desk_weapon", x, y);
            for (float x : runeCols) addHallDesk("desk_rune", x, y);
        }

        // ---- more life: plants, a coat rack on the left wall, crates by the board ----
        solidCircle(prop("plant", 20f, 286f), 4f, 0f, false);
        solidCircle(prop("plant", 686f, 286f), 4f, 0f, false);
        solidCircle(prop("coat_rack", 24f, 250f), 4f, 0f, false);
        solid(prop("crate_small", 284f, 270f), 14f, 8f, -2f, false);
        solidCircle(prop("sack", 424f, 272f), 5f, 0f, false);
        Prop schoolChest = prop("chest", 612f, 286f);
        schoolChest.name = "chest_school";
        solid(schoolChest, 26f, 10f, -2f, true);
        clickable(schoolChest, 16f, 26f, "prop.chest.name", "prop.chest.notice");
        schoolChest.actionKey = "act.chest";
        prop("broom", 686f, 120f);

        // ---- lights ----
        glow(56f, 350f, 172f, 1.0f, 0.6f, 0.32f, 1.05f, 1.5f);              // weapon hall hearth
        glow(352f, 166f, 86f, 1.0f, 0.9f, 0.72f, 0.62f, 0.6f);              // altar glow
        glow(404f, 150f, 54f, 0.62f, 0.52f, 1.0f, 0.34f, 0.5f);            // faint violet by the rune hall arch
        glow(566f, 352f, 62f, 0.62f, 0.6f, 1.0f, 0.58f, 0.5f);             // orb cabinet
        windowLight(126f, 230f, 74f, 0.48f);
        windowLight(456f, 230f, 74f, 0.48f);
        prop("hanging_lamp", 150f, 252f);
        prop("hanging_lamp", 554f, 252f);
        lamp(150f, 266f, 104f, 0.96f, 1.1f);
        lamp(554f, 266f, 104f, 0.96f, 1.1f);
    }

    /** One pupil desk of the school halls: weapon-hall desks teach spells, rune-hall desks teach runes. */
    private void addHallDesk(String kind, float x, float y) {
        Prop p = prop("school_pupit", x, y);
        p.name = kind;
        solid(p, 30f, 11f, -2f, true);
        clickable(p, 19f, 34f, kind.equals("desk_weapon") ? "prop.desk_weapon.name" : "prop.desk_rune.name",
                "prop.desk.notice");
        p.actionKey = kind.equals("desk_weapon") ? "act.desk_weapon" : "act.desk_rune";
    }

    private void glazedHearth(float x) {
        Prop hearth = solid(prop("school_hearth", x, 304f), 50f, 14f, -2f, false);
        clickable(hearth, 22f, 30f, "prop.hearth.name", "prop.hearth.notice");
        hearth.actionKey = "act.inspect";
    }

    // =========================================================================
    // TRAINING HALL — wood, sand arena, red banners
    // =========================================================================

    private void buildTraining() {
        lighting.setAmbient(0.41f, 0.36f, 0.43f);
        addDoor(336f);
        decal("train_mat", 261f, 108f);
        decal("moon_shaft", 88f, 174f);
        decal("moon_shaft", 358f, 174f);

        wall("window_wide", 128f, 310f);
        wall("window_wide", 398f, 310f);
        wall("train_banner", 190f, 308f);
        wall("train_trophies", 236f, 310f);
        wall("train_banner", 282f, 308f);
        wall("train_emblem", 336f, 318f);
        wall("clock", 92f, 318f);
        wall("sconce", 566f, 306f);

        // weapon rack by the wall, target at the right edge — both can be inspected up close
        Prop rack = solid(prop("train_rack", 64f, 302f), 40f, 12f, -2f, true);
        clickable(rack, 26f, 52f, "prop.rack.name", "prop.rack.notice");
        rack.actionKey = "act.inspect";
        Prop target = solidCircle(prop("train_target", 606f, 286f), 6f, 1f, true);
        clickable(target, 15f, 30f, "prop.target.name", "prop.target.notice");
        target.actionKey = "act.inspect";

        // sand arena: two straw dummies, both can be hit; a hanging sandbag beside them
        Prop dummy = prop("train_dummy", 204f, 172f);
        solidCircle(dummy, 5f, 0f, true);
        Prop dummy2 = prop("train_dummy", 468f, 172f);
        solidCircle(dummy2, 5f, 0f, true);
        Prop sandbag = prop("train_sandbag", 556f, 244f);
        clickable(sandbag, 10f, 32f, "prop.sandbag.name", "prop.sandbag.notice");
        sandbag.actionKey = "act.hit";

        // bench with towel & bucket
        solid(prop("train_bench", 86f, 108f), 34f, 10f, -2f, true);
        // more life: sandbag, crates, barrel, spare chest, stool, broom, plant
        solidCircle(prop("sack", 54f, 192f), 5f, 0f, false);
        solid(prop("crate_small", 44f, 60f), 16f, 8f, -2f, false);
        solid(prop("crate_small", 64f, 62f), 16f, 8f, -2f, false);
        solidCircle(prop("barrel", 632f, 170f), 5f, 0f, false);
        Prop trainChest = prop("chest", 516f, 286f);
        trainChest.name = "chest_training";
        solid(trainChest, 26f, 10f, -2f, true);
        clickable(trainChest, 16f, 26f, "prop.chest.name", "prop.chest.notice");
        trainChest.actionKey = "act.chest";
        solidCircle(prop("stool", 118f, 126f), 4f, 0f, false);
        solidCircle(prop("plant", 642f, 282f), 4f, 0f, false);
        prop("broom", 158f, 290f);

        // trainer
        npc("npc_trainer", 336f, 224f, "trainer", "int.train.name");

        // lights: two shadow-casting hanging lamps, cool windows
        prop("hanging_lamp", 250f, 246f);
        prop("hanging_lamp", 410f, 246f);
        lamp(250f, 260f, 108f, 1.0f, 1.0f);
        lamp(410f, 260f, 108f, 0.98f, 1.1f);
        glow(566f, 326f, 54f, 1.0f, 0.72f, 0.42f, 0.5f, 1.2f);            // wall sconce by the target
        windowLight(132f, 216f, 74f, 0.46f);
        windowLight(394f, 216f, 74f, 0.46f);
    }
}
