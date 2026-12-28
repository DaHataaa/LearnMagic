package com.learnmagic.town;

import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Array;
import com.learnmagic.engine.Colliders;
import com.learnmagic.engine.Light2D;
import com.learnmagic.engine.Lighting;
import com.learnmagic.engine.TileMap;
import com.learnmagic.gfx.Art;

import java.util.Random;

/**
 * Hearthglen town: a wide, lively dusk hub built on the Learn Magic engine
 * (TileMap ground, Colliders movement, Lighting description). The portal sits
 * at the north end of the cobbled plaza, the school closes the plaza from the
 * south, a long cobbled street crosses the town from west to east with a
 * shop, training hall, market stalls, library, forge and nine houses.
 *
 * Lamps are placed sparingly and with intent: pairs at the portal and school,
 * four around the plaza, a few along the long street and one beside the shop,
 * training hall, forge and library. Every lamp, window, lantern and the portal
 * is a real point light for the engine's lighting pass, so the streets between
 * them stay genuinely dark instead of being evenly lit.
 */
public final class TownMap {
    public static final int TILE = 16;
    public static final int COLS = 92;
    public static final int ROWS = 38;
    public static final float WIDTH = COLS * TILE;   // 1472 (wide town, lots of room to stroll)
    public static final float HEIGHT = ROWS * TILE;  // 608 (extra room to walk behind the roofs)

    public final float centerX = WIDTH * 0.5f;       // 736
    public final float centerY = HEIGHT * 0.5f;      // 304
    public final float portalX = centerX;
    public final float portalY = 138f;   // arch base centre
    public final float spawnX = centerX;
    public final float spawnY = 104f;

    /** Dusk ambient multiplier: anything outside light pools is dark. */
    public static final float AMBIENT_R = 0.46f;
    public static final float AMBIENT_G = 0.47f;
    public static final float AMBIENT_B = 0.63f;

    public static final float LAMP_RADIUS = 92f;
    public static final float LAMP_INTENSITY = 0.98f;

    public static final class Building {
        public String id;
        public float x;      // base centre
        public float y;
        public TextureRegion region;
        /** Only the ground footprint of the facade blocks movement, so the hero can walk behind the roof. */
        public Rectangle solid;
        /** Whole sprite bounds (roof included) used for hover highlight, tooltip and prop avoidance. */
        public Rectangle spriteBounds;
        public String nameKey;
        public String noticeKey;
    }

    public static final class Prop {
        public TextureRegion region;
        public float x;
        public float y;      // base centre
        public float sortY;
        public float circleR; // 0 = no collision
    }

    public static final class Npc {
        public TextureRegion region;
        public float x;
        public float y;      // feet
        public float circleR = 5f;
        /** Dialogue content id for TownDialogues ("director", "villager", ...). */
        public String dialogueId;
        public String nameKey;
        public String[] lineKeys;
        public boolean talked;   // ignore until the player walks away
    }

    public final TileMap groundMap = new TileMap(COLS, ROWS, TILE);
    public final Colliders colliders = new Colliders(8f, 8f, WIDTH - 8f, HEIGHT - 8f);
    public final Lighting lighting = new Lighting();
    public final Array<Building> buildings = new Array<>();
    public final Array<Prop> props = new Array<>();
    public final Array<Npc> npcs = new Array<>();
    public final Rectangle portalTrigger = new Rectangle();

    private final Art art;
    private final Random rng = new Random(0x48EA27);

    public TownMap(Art art) {
        this.art = art;
        lighting.setAmbient(AMBIENT_R, AMBIENT_G, AMBIENT_B);
        buildBuildings();
        buildNpcs();
        buildGround();
        buildLamps();
        buildLifeProps();
        buildNature();
        buildLights();
        portalTrigger.set(portalX - 12f, portalY + 2f, 24f, 22f);
    }

    // =========================================================================
    // Layout
    // =========================================================================

    private void addBuilding(String id, float x, float y, TextureRegion region, String nameKey, String noticeKey) {
        Building b = new Building();
        b.id = id;
        b.x = x;
        b.y = y;
        b.region = region;
        int w = region.getRegionWidth();
        int h = region.getRegionHeight();
        // slim ground footprint at the base: walking behind the roof is allowed and the roof hides the hero
        b.solid = new Rectangle(x - w * 0.40f, y - 2f, w * 0.80f, 24f);
        b.spriteBounds = new Rectangle(x - w * 0.5f, y, w, h);
        b.nameKey = nameKey;
        b.noticeKey = noticeKey;
        buildings.add(b);
        colliders.addRect(b.solid.x, b.solid.y, b.solid.width, b.solid.height);
    }

    private void buildBuildings() {
        // landmarks around the plaza and the long street (bases at y; sprites grow upwards)
        addBuilding("school", centerX, 436f, art.townSchool, "bld.school.name", "bld.school.notice");
        addBuilding("library", 330f, 384f, art.townLibrary, "bld.library.name", "bld.library.notice");
        addBuilding("forge", 1142f, 364f, art.townForge, "bld.forge.name", "bld.forge.notice");
        addBuilding("shop", 236f, 196f, art.townShop, "bld.shop.name", "bld.shop.notice");
        addBuilding("training", 1236f, 194f, art.townTraining, "bld.training.name", "bld.training.notice");
        // houses: four corners, two flanking the portal road, three along the southern lane
        addBuilding("house1", 86f, 84f, art.townHouse1, "bld.house.name", "bld.house.notice");
        addBuilding("house2", 1386f, 92f, art.townHouse2, "bld.house.name", "bld.house.notice");
        addBuilding("house3", 86f, 474f, art.townHouse1, "bld.house.name", "bld.house.notice");
        addBuilding("house4", 1386f, 478f, art.townHouse2, "bld.house.name", "bld.house.notice");
        addBuilding("house5", 470f, 86f, art.townHouse2, "bld.house.name", "bld.house.notice");
        addBuilding("house6", 1000f, 90f, art.townHouse1, "bld.house.name", "bld.house.notice");
        addBuilding("house7", 590f, 500f, art.townHouse2, "bld.house.name", "bld.house.notice");
        addBuilding("house8", 884f, 498f, art.townHouse1, "bld.house.name", "bld.house.notice");
        addBuilding("house9", 1228f, 512f, art.townHouse2, "bld.house.name", "bld.house.notice");
    }

    private void buildNpcs() {
        addNpc(art.npcDirector, centerX, 414f, "director", "npc.director.name");
        addNpc(art.npcVillager, centerX + 78f, 284f, "villager", "npc.villager.name");
        addNpc(art.npcMerchant, centerX - 134f, 282f, "merchant", "npc.merchant.name");
        addNpc(art.npcSmith, 1114f, 342f, "smith", "npc.smith.name");
    }

    private void addNpc(TextureRegion region, float x, float y, String dialogueId, String nameKey, String... lines) {
        Npc n = new Npc();
        n.region = region;
        n.x = x;
        n.y = y;
        n.dialogueId = dialogueId;
        n.nameKey = nameKey;
        n.lineKeys = lines;
        npcs.add(n);
        colliders.addCircle(x, y + 3f, n.circleR);
        // people block lamp light too, so they cast soft shadows away from lamps
        lighting.addCircle(x, y + 9f, 5.5f);
    }

    private static int hash(int x, int y, int seed) {
        int h = x * 374761393 + y * 668265263 + seed * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        return (h ^ (h >>> 16)) & 0x7fffffff;
    }

    private static boolean inRect(float x, float y, float x0, float y0, float x1, float y1) {
        return x >= x0 && x <= x1 && y >= y0 && y <= y1;
    }

    private void buildGround() {
        for (int x = 0; x < COLS; x++) {
            for (int y = 0; y < ROWS; y++) {
                float px = x * TILE + 8f;
                float py = y * TILE + 8f;
                int h = hash(x, y, 5);
                int tile;
                boolean plaza = inRect(px, py, centerX - 120f, 166f, centerX + 120f, 336f);
                boolean roadSouth = inRect(px, py, centerX - 14f, 0f, centerX + 14f, 168f);
                boolean schoolWay = inRect(px, py, centerX - 22f, 336f, centerX + 22f, 440f);
                boolean sideStreet = inRect(px, py, 0f, 236f, WIDTH, 260f) && !plaza;
                boolean toShop = Math.abs(px - 236f) <= 11f && py >= 196f && py <= 240f;
                boolean toTraining = Math.abs(px - 1236f) <= 11f && py >= 196f && py <= 240f;
                boolean toLibrary = Math.abs(px - 330f) <= 11f && py >= 260f && py <= 388f;
                boolean toForge = Math.abs(px - 1142f) <= 11f && py >= 260f && py <= 368f;
                boolean libraryApron = inRect(px, py, 292f, 368f, 368f, 390f);
                boolean forgeApron = inRect(px, py, 1104f, 348f, 1180f, 370f);
                boolean shopApron = inRect(px, py, 212f, 180f, 288f, 200f);
                boolean trainingApron = inRect(px, py, 1188f, 176f, 1264f, 200f);
                if (plaza) {
                    boolean edge = px < centerX - 112f || px > centerX + 112f || py < 174f || py > 328f;
                    tile = edge ? 7 : (h % 5 == 0 ? 4 : 3);
                } else if (roadSouth || schoolWay) {
                    tile = h % 6 == 0 ? 4 : 3;
                } else if (toShop || toTraining || toLibrary || toForge) {
                    tile = h % 4 == 0 ? 4 : 3;
                } else if (libraryApron || forgeApron || shopApron || trainingApron) {
                    tile = 7;
                } else if (sideStreet) {
                    tile = h % 6 == 0 ? 6 : 5;
                } else {
                    int g = h % 24;
                    if (g <= 11) tile = 0;
                    else if (g <= 20) tile = 1;
                    else if (g == 21) tile = 2;
                    else if (g == 22) tile = 2;
                    else tile = 0;
                }
                groundMap.set(x, y, tile);
            }
        }
    }

    private boolean isGrassAt(float x, float y) {
        int tx = (int) (x / TILE);
        int ty = (int) (y / TILE);
        if (tx < 0 || ty < 0 || tx >= COLS || ty >= ROWS) return false;
        int t = groundMap.get(tx, ty);
        return t == 0 || t == 1 || t == 2;
    }

    private boolean nearBuilding(float x, float y, float margin) {
        for (Building b : buildings) {
            Rectangle r = b.spriteBounds; // keep props off the whole sprite (roof included)
            if (x > r.x - margin && x < r.x + r.width + margin && y > r.y - margin && y < r.y + r.height + margin) return true;
        }
        return false;
    }

    /** Building whose sprite is under a world point (roof included), or null. */
    public Building buildingAt(float x, float y) {
        for (int i = buildings.size - 1; i >= 0; i--) {
            Building b = buildings.get(i);
            if (b.spriteBounds.contains(x, y)) return b;
        }
        return null;
    }

    /** NPC whose sprite is under a world point, or null. */
    public Npc npcAt(float x, float y) {
        for (Npc n : npcs) {
            if (x > n.x - 10f && x < n.x + 10f && y > n.y - 4f && y < n.y + 22f) return n;
        }
        return null;
    }

    /** True when the world point is over the portal arch sprite. */
    public boolean portalAt(float x, float y) {
        return x > portalX - 24f && x < portalX + 24f && y > portalY && y < portalY + 60f;
    }

    private boolean nearNpcOrPortal(float x, float y, float margin) {
        if (Math.abs(x - portalX) < 34f + margin && y > portalY - 40f && y < portalY + 62f + margin) return true;
        for (Npc n : npcs) {
            if (dist(x, y, n.x, n.y) < 26f + margin) return true;
        }
        return false;
    }

    private boolean nearLight(float x, float y, float margin) {
        for (Light2D l : lighting.lights) {
            if (dist(x, y, l.x, l.y - 16f) < 20f + margin) return true;
        }
        return false;
    }

    private float dist(float x1, float y1, float x2, float y2) {
        float dx = x1 - x2;
        float dy = y1 - y2;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private boolean canPlaceProp(float x, float y, float spacing, boolean solid) {
        if (x < 12 || y < 12 || x > WIDTH - 12 || y > HEIGHT - 12) return false;
        if (nearBuilding(x, y, 8f)) return false;
        if (nearNpcOrPortal(x, y, 6f)) return false;
        if (nearLight(x, y, 6f)) return false;
        for (Prop p : props) {
            if (dist(x, y, p.x, p.y) < spacing) return false;
        }
        return true;
    }

    private Prop addProp(TextureRegion region, float x, float y, float circleR, float sortOffset) {
        Prop p = new Prop();
        p.region = region;
        p.x = x;
        p.y = y;
        p.circleR = circleR;
        p.sortY = y + sortOffset;
        props.add(p);
        if (circleR > 0f) colliders.addCircle(x, y + 3f, circleR);
        // light occluders: tree canopies, market stalls and wells cast real shadows.
        // low furniture right under lanterns (barrels, crates) is deliberately not an occluder:
        // lantern light comes from above, so it should pool around them instead of being sliced
        // silhouettes are measured from the generated sprites:
        //   tree1 32x40: canopy centre y+25, radius ~13;  tree2 28x44: canopy centre y+30, radius ~13
        //   stall 46x40: counter + goods block x-20..x+20, y+1..y+15;  well 24x28: body centre y+7, radius 9
        if (region == art.tree1) {
            lighting.addCircle(x, y + 25f, 13f);
        } else if (region == art.tree2) {
            lighting.addCircle(x, y + 30f, 13f);
        } else if (region == art.townWell) {
            lighting.addCircle(x, y + 7f, 9f);
        } else if (region == art.townStall) {
            lighting.addRect(x - 20f, y + 1f, 40f, 14f);
        }
        return p;
    }

    // =========================================================================
    // Lamps: sparse, purposeful placement. Each one is a real warm point light.
    // =========================================================================

    private void addLamp(float x, float y) {
        addProp(art.townLamp, x, y, 3f, 0f);
        Light2D l = lighting.addWarm(x, y + 18f, LAMP_RADIUS, LAMP_INTENSITY, 1f);
        l.phase = x * 0.11f + y * 0.05f;
        // street lamps are the main shadow casters: trees, stalls, furniture, people and the hero
        // cut real wedges of shadow out of their pool
        l.castShadows = true;
    }

    private void buildLamps() {
        // pair flanking the portal road
        addLamp(centerX - 40f, 70f);
        addLamp(centerX + 40f, 70f);
        // four corners of the plaza (wide pools, dark middle where the well/benches are)
        addLamp(centerX - 104f, 174f);
        addLamp(centerX + 104f, 174f);
        addLamp(centerX - 104f, 330f);
        addLamp(centerX + 104f, 330f);
        // pair at the school courtyard
        addLamp(centerX - 46f, 400f);
        addLamp(centerX + 46f, 400f);
        // long side street: four lamps with long dark stretches between them
        addLamp(150f, 232f);
        addLamp(480f, 232f);
        addLamp(990f, 232f);
        addLamp(1340f, 232f);
        // one lamp beside each outlying landmark (windows/lanterns/furnace add their own light)
        addLamp(292f, 214f);    // shop
        addLamp(1176f, 214f);   // training hall
        addLamp(1196f, 344f);   // forge
        addLamp(268f, 400f);    // library
    }

    // =========================================================================
    // Life props: market stalls, barrels, crates, signpost, well, benches
    // =========================================================================

    private void buildLifeProps() {
        // marketplace on the west side of the plaza
        addStall(centerX - 160f, 300f);
        addStall(centerX - 160f, 196f);
        addProp(art.townBarrel, centerX - 190f, 290f, 5f, 0f);
        addProp(art.townCrate, centerX - 188f, 314f, 5f, 0f);
        addProp(art.townCrate, centerX - 188f, 220f, 5f, 0f);

        // well + benches around the plaza
        addProp(art.townWell, centerX + 92f, 308f, 9f, 0f);
        addProp(art.townBench, centerX - 76f, 318f, 0f, 0f);
        addProp(art.townBench, centerX + 72f, 186f, 0f, 0f);
        addProp(art.townBench, centerX - 84f, 190f, 0f, 0f);
        addProp(art.townCrate, centerX + 60f, 322f, 5f, 0f);

        // signpost at the plaza / street corner
        addProp(art.townSignpost, centerX + 132f, 234f, 3f, 0f);

        // little clusters of barrels and crates near the shop, forge and training hall
        addProp(art.townBarrel, 180f, 198f, 5f, 0f);
        addProp(art.townBarrel, 168f, 200f, 5f, 0f);
        addProp(art.townCrate, 156f, 198f, 5f, 0f);
        addProp(art.townBarrel, 1196f, 372f, 5f, 0f);
        addProp(art.townCrate, 1296f, 200f, 5f, 0f);
        addProp(art.townCrate, centerX + 38f, 124f, 5f, 0f);
        addProp(art.townBarrel, centerX - 38f, 124f, 5f, 0f);
        addProp(art.townBarrel, 302f, 376f, 5f, 0f);
    }

    private void addStall(float x, float y) {
        // counter front: two small circles approximate the 46px wide stall footprint
        addProp(art.townStall, x, y, 11f, 0f);
        colliders.addCircle(x - 13f, y + 6f, 6f);
        colliders.addCircle(x + 13f, y + 6f, 6f);
    }

    // =========================================================================
    // Nature: a dense border frame, a few trees and bushes; almost no rocks
    // =========================================================================

    private void buildNature() {
        // border trees: dense frame that hides the map edge (only on grass, never on roads)
        for (int i = 0; i < 520; i++) {
            float x = 10f + rng.nextFloat() * (WIDTH - 20f);
            float y = 10f + rng.nextFloat() * (HEIGHT - 20f);
            // the top band is kept very thin so the strip behind the top-row roofs stays walkable
            boolean border = x < 34f || x > WIDTH - 34f || y < 34f || y > HEIGHT - 14f;
            if (!border) continue;
            if (!isGrassAt(x, y)) continue;
            if (!canPlaceProp(x, y, 24f, true)) continue;
            addProp(rng.nextFloat() < 0.66f ? art.tree1 : art.tree2, x, y, 5.5f, 0f);
        }
        // hand-placed groves (west park, east garden, south lane) give the town a planned silhouette
        float[][] groves = {
                {150f, 360f, 70f, 6}, {180f, 440f, 60f, 4}, {1290f, 350f, 64f, 5},
                {430f, 360f, 54f, 4}, {1030f, 370f, 60f, 5}, {700f, 540f, 90f, 5},
                {300f, 540f, 70f, 4}, {1100f, 540f, 70f, 4}
        };
        for (float[] g : groves) {
            for (int k = 0; k < (int) g[3]; k++) {
                for (int attempt = 0; attempt < 24; attempt++) {
                    double a = rng.nextDouble() * Math.PI * 2.0;
                    float r = (float) Math.sqrt(rng.nextDouble()) * g[2];
                    float x = g[0] + (float) Math.cos(a) * r;
                    float y = g[1] + (float) Math.sin(a) * r;
                    if (!isGrassAt(x, y)) continue;
                    if (!canPlaceProp(x, y, 30f, true)) continue;
                    addProp(rng.nextFloat() < 0.5f ? art.tree1 : art.tree2, x, y, 5.5f, 0f);
                    break;
                }
            }
        }
        // a handful of lone trees on free grass
        for (int i = 0; i < 90; i++) {
            float x = 40f + rng.nextFloat() * (WIDTH - 80f);
            float y = 40f + rng.nextFloat() * (HEIGHT - 80f);
            if (!isGrassAt(x, y)) continue;
            if (dist(x, y, centerX, centerY) < 170f) continue;
            if (!canPlaceProp(x, y, 54f, true)) continue;
            addProp(rng.nextFloat() < 0.5f ? art.tree1 : art.tree2, x, y, 5.5f, 0f);
        }
        // soft bushes only (non-solid decoration on grass); rocks are deliberately very rare
        for (int i = 0; i < 130; i++) {
            float x = 20f + rng.nextFloat() * (WIDTH - 40f);
            float y = 20f + rng.nextFloat() * (HEIGHT - 40f);
            if (!isGrassAt(x, y)) continue;
            if (!canPlaceProp(x, y, 24f, false)) continue;
            addProp(art.bush, x, y, 0f, 0f);
        }
        for (int i = 0; i < 10; i++) {
            float x = 30f + rng.nextFloat() * (WIDTH - 60f);
            float y = 30f + rng.nextFloat() * (HEIGHT - 60f);
            if (!isGrassAt(x, y)) continue;
            if (!canPlaceProp(x, y, 40f, false)) continue;
            addProp(art.rockSmall, x, y, 0f, 0f);
        }
    }

    // =========================================================================
    // Lights: every lit window, lantern, the forge furnace and the portal
    // =========================================================================

    private void addWindowLight(float x, float y, float radius, float intensity, float flicker) {
        Light2D l = lighting.addWarm(x, y, radius, intensity, flicker);
        l.phase = x * 0.07f + y * 0.03f;
        // windows and lanterns are emissive spots on the wall itself: they wash the facade and the
        // pavement in front of them without being blocked by the prop standing under them
        l.castShadows = false;
    }

    private void buildLights() {
        for (Building b : buildings) {
            switch (b.id) {
                case "school": {
                    // two big arched windows, two narrow ones and the round gable window
                    addWindowLight(b.x - 34f, b.y + 43f, 42f, 0.78f, 0.5f);
                    addWindowLight(b.x + 34f, b.y + 43f, 42f, 0.78f, 0.5f);
                    addWindowLight(b.x - 11f, b.y + 51f, 28f, 0.55f, 0.6f);
                    addWindowLight(b.x + 11f, b.y + 51f, 28f, 0.55f, 0.6f);
                    addWindowLight(b.x, b.y + 104f, 26f, 0.62f, 0.4f);
                    // door lanterns
                    addWindowLight(b.x - 18f, b.y + 22f, 44f, 0.95f, 1.1f);
                    addWindowLight(b.x + 18f, b.y + 22f, 44f, 0.95f, 1.1f);
                    break;
                }
                case "library": {
                    addWindowLight(b.x - 24f, b.y + 40f, 36f, 0.7f, 0.5f);
                    addWindowLight(b.x + 19f, b.y + 40f, 36f, 0.7f, 0.5f);
                    addWindowLight(b.x - 2f, b.y + 50f, 26f, 0.5f, 0.6f);
                    addWindowLight(b.x, b.y + 12f, 30f, 0.55f, 0.9f);
                    break;
                }
                case "forge": {
                    // furnace: strong, hot, flickering orange glow
                    Light2D furnace = lighting.add(b.x - 24f, b.y + 35f, 68f, 1f, 0.5f, 0.22f, 1.05f);
                    furnace.flickerSpeed = 1.7f;
                    furnace.phase = 1.7f;
                    furnace.castShadows = false;
                    addWindowLight(b.x, b.y + 13f, 34f, 0.6f, 0.9f);
                    break;
                }
                case "shop": {
                    addWindowLight(b.x - 4f, b.y + 25f, 44f, 0.85f, 0.45f);
                    addWindowLight(b.x + 24f, b.y + 12f, 28f, 0.5f, 0.9f);
                    break;
                }
                case "training": {
                    addWindowLight(b.x - 27f, b.y + 34f, 36f, 0.7f, 0.5f);
                    addWindowLight(b.x + 27f, b.y + 34f, 36f, 0.7f, 0.5f);
                    addWindowLight(b.x, b.y + 12f, 30f, 0.55f, 0.9f);
                    break;
                }
                default: {
                    // houses: two warm windows + a small pool by the door; corners are dimmer than the plaza
                    boolean narrow = b.region == art.townHouse2;
                    float wx = narrow ? 14f : 16f;
                    float wy = narrow ? 27f : 30f;
                    addWindowLight(b.x - wx, b.y + wy, 30f, 0.62f, 0.5f);
                    addWindowLight(b.x + wx, b.y + wy, 30f, 0.62f, 0.5f);
                    addWindowLight(b.x, b.y + 10f, 24f, 0.42f, 0.9f);
                    break;
                }
            }
        }
        // the portal on the plaza: violet light, gently pulsing (the pulse is added per-frame as a dynamic light)
        Light2D portal = lighting.add(portalX, portalY + 28f, 74f, 0.62f, 0.48f, 1f, 0.62f);
        portal.flickerSpeed = 0f;
    }

    // =========================================================================
    // Collision: everything resolved by the engine Colliders world
    // =========================================================================

    /** Moves a circle by (dx, dy) with push-out sliding along collider normals. */
    public void moveWithSlide(com.badlogic.gdx.math.Vector2 pos, float dx, float dy, float r) {
        colliders.slideMove(pos, dx, dy, r);
    }

    public boolean collides(float x, float y, float r) {
        return colliders.hits(x, y, r);
    }

    /** True when the circle overlaps the town portal trigger area. */
    public boolean inPortal(float x, float y) {
        return portalTrigger.contains(x, y);
    }

    /** Finds a building by id (for future interiors / triggers). */
    public Building building(String id) {
        for (Building b : buildings) if (b.id.equals(id)) return b;
        return null;
    }

    public float distTo(float x1, float y1, float x2, float y2) {
        return dist(x1, y1, x2, y2);
    }
}
