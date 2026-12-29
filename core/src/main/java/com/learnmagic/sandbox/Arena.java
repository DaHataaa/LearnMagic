package com.learnmagic.sandbox;

import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import com.learnmagic.engine.Colliders;
import com.learnmagic.engine.Light2D;
import com.learnmagic.engine.Lighting;

import java.util.Random;

/**
 * The hand-tuned combat clearing used by the sandbox (and later as a template
 * for zone clearings): tile look, props with colliders, brazier lights, orb
 * spots and enemy packs. Deterministic so every launch / screenshot matches.
 */
public final class Arena {
    public static final int TILE = 16;
    public static final int COLS = 56;
    public static final int ROWS = 36;
    public static final float WIDTH = COLS * TILE;
    public static final float HEIGHT = ROWS * TILE;

    public static final int PROP_TREE1 = 0;
    public static final int PROP_TREE2 = 1;
    public static final int PROP_BUSH = 2;
    public static final int PROP_ROCK_SMALL = 3;
    public static final int PROP_ROCK_BIG = 4;
    public static final int PROP_BRAZIER = 5;
    public static final int PROP_PILLAR = 6;
    public static final int PROP_LANTERN = 7;

    public static final class Prop {
        public int kind;
        public float x;
        public float y;
        public float radius;
        public boolean solid;
    }

    public static final class SpawnDef {
        public float x;
        public float y;
        public String[] enemies;
        public float respawn = 9f;
    }

    public static final class ItemSpot {
        public float x;
        public float y;
        public String kind;
        /** Seconds until the spot grows a new orb (0 = orb is waiting on the ground). */
        public float timer;
    }

    public final int[][] ground = new int[COLS][ROWS];
    public final Array<Prop> props = new Array<>();
    /** Engine lighting: dusk ambient + brazier / lantern / portal point lights. */
    public final Lighting lighting = new Lighting();
    /** Engine collision world: one solid circle per solid prop. */
    public final Colliders colliders = new Colliders(6f, 6f, WIDTH - 6f, HEIGHT - 6f);
    public final Array<SpawnDef> packs = new Array<>();
    public final Array<ItemSpot> itemSpots = new Array<>();

    /**
     * True for the dark location: a darker violet night, dark-orb floor spots and dark-orb
     * drops from enemies. Outside a dark location dark orbs never spawn.
     */
    public final boolean darkZone;
    public final float centerX;
    public final float centerY;
    public final float startX;
    public final float startY;
    /** Return portal to Hearthglen (arch base centre); walking into it travels back to town. */
    public static final float PORTAL_OFFSET_Y = 68f;
    public final float portalX;
    public final float portalY;

    private final Random rng = new Random(20260214L);

    public Arena() {
        this(false);
    }

    /** @param darkZone true builds the dark location variant (dark orbs drop only there). */
    public Arena(boolean darkZone) {
        this.darkZone = darkZone;
        centerX = WIDTH * 0.5f;
        centerY = HEIGHT * 0.5f;
        startX = centerX;
        startY = centerY;
        portalX = centerX;
        portalY = centerY + PORTAL_OFFSET_Y;
        buildPacks();
        buildItemSpots();
        buildGround();
        buildProps();
        for (Prop p : props) {
            if (p.solid && p.radius > 0f) colliders.addCircle(p.x, p.y + 2f, p.radius);
            // shadow occluders: trees, pillars and big rocks block brazier / lantern / orb light
            // occluder circles match the sprite silhouettes (tree1 32x40 canopy y+25 r13,
            // tree2 28x44 canopy y+30 r13, pillar 16x38 shaft y+12 r6, rock_big 24x18 body y+6 r8)
            if (p.kind == PROP_TREE1) {
                lighting.addCircle(p.x, p.y + 25f, 13f);
            } else if (p.kind == PROP_TREE2) {
                lighting.addCircle(p.x, p.y + 30f, 13f);
            } else if (p.kind == PROP_PILLAR) {
                lighting.addCircle(p.x, p.y + 12f, 6f);
            } else if (p.kind == PROP_ROCK_BIG) {
                lighting.addCircle(p.x, p.y + 6f, 8f);
            }
        }
        if (darkZone) {
            // dark location: a heavy violet night instead of dusk
            lighting.setAmbient(0.27f, 0.22f, 0.38f);
        } else {
            lighting.setAmbient(0.52f, 0.52f, 0.66f);
        }
        // violet portal light (the breathing pulse is added as a dynamic light every frame)
        lighting.add(portalX, portalY + 27f, 88f, 0.62f, 0.48f, 1f, darkZone ? 0.75f : 0.55f);
    }

    private void buildPacks() {
        SpawnDef left = new SpawnDef();
        left.x = centerX - 236f;
        left.y = centerY;
        left.enemies = new String[]{"cinder_imp", "cinder_imp"};
        packs.add(left);

        SpawnDef right = new SpawnDef();
        right.x = centerX + 236f;
        right.y = centerY;
        right.enemies = new String[]{"cinder_imp", "cinder_imp"};
        packs.add(right);

        SpawnDef top = new SpawnDef();
        top.x = centerX;
        top.y = centerY + 190f;
        top.enemies = new String[]{"cinder_imp", "ash_wisp", "ash_wisp"};
        packs.add(top);

        SpawnDef bottom = new SpawnDef();
        bottom.x = centerX;
        bottom.y = centerY - 190f;
        bottom.enemies = new String[]{"cinder_imp", "cinder_imp", "ash_wisp"};
        packs.add(bottom);
    }

    private void buildItemSpots() {
        // offsets from the central circle keep the layout identical if the arena is resized again.
        // The hero's own element (fire) is the most common drop; the other three elements grow
        // at a handful of spots so off-element prices of the trees can be paid.
        addItem(centerX - 330f, centerY + 112f, "fire");
        addItem(centerX + 330f, centerY + 116f, "fire");
        addItem(centerX - 338f, centerY - 108f, "fire");
        addItem(centerX + 322f, centerY - 128f, "fire");
        addItem(centerX - 176f, centerY + 172f, "water");
        addItem(centerX + 160f, centerY - 192f, "water");
        addItem(centerX - 366f, centerY + 8f, "earth");
        addItem(centerX + 360f, centerY + 14f, "earth");
        addItem(centerX, centerY + 214f, "power");
        addItem(centerX - 128f, centerY - 196f, "air");
        addItem(centerX + 140f, centerY + 186f, "air");
        if (darkZone) {
            // dark orbs grow ONLY in the dark location (plus rare drops from its enemies)
            addItem(centerX - 252f, centerY + 34f, "dark");
            addItem(centerX + 252f, centerY - 34f, "dark");
        }
    }

    private void addItem(float x, float y, String kind) {
        ItemSpot s = new ItemSpot();
        s.x = x;
        s.y = y;
        s.kind = kind;
        itemSpots.add(s);
    }

    private static int hash(int x, int y, int seed) {
        int h = x * 374761393 + y * 668265263 + seed * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        return (h ^ (h >>> 16)) & 0x7fffffff;
    }

    private static float dist(float x1, float y1, float x2, float y2) {
        float dx = x1 - x2;
        float dy = y1 - y2;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private boolean nearPack(float x, float y, float pad) {
        for (SpawnDef p : packs) {
            if (dist(x, y, p.x, p.y) < pad) return true;
        }
        return false;
    }

    private boolean nearItem(float x, float y, float pad) {
        for (ItemSpot s : itemSpots) {
            if (dist(x, y, s.x, s.y) < pad) return true;
        }
        return false;
    }

    /** Dirt path mask (horizontal + vertical cross with a gentle wobble). */
    private boolean isPath(float px, float py) {
        float wobbleY = (float) (Math.sin(px * 0.045) * 3.5 + Math.cos(px * 0.11) * 1.5);
        float wobbleX = (float) (Math.sin(py * 0.05) * 3.5 + Math.cos(py * 0.09) * 1.5);
        boolean h = Math.abs(py - centerY - wobbleY) < 11.5f;
        boolean v = Math.abs(px - centerX - wobbleX) < 11.5f;
        return h || v;
    }

    private boolean inClearing(float px, float py) {
        if (dist(px, py, centerX, centerY) < 54f) return true;
        if (dist(px, py, portalX, portalY) < 30f) return true;
        for (SpawnDef p : packs) {
            if (dist(px, py, p.x, p.y) < 30f) return true;
        }
        return false;
    }

    private void buildGround() {
        // 1) base grass + stone circle + paths + pack clearings
        for (int x = 0; x < COLS; x++) {
            for (int y = 0; y < ROWS; y++) {
                float px = x * TILE + 8f;
                float py = y * TILE + 8f;
                float dc = dist(px, py, centerX, centerY);
                int tile;
                if (dc <= 57f) {
                    // stone circle in the middle (two rings)
                    tile = 6;
                } else if (isPath(px, py) || inClearing(px, py)) {
                    int h = hash(x, y, 7) % 8;
                    tile = h <= 5 ? 4 : (h == 6 ? 5 : 7);
                } else {
                    // calm grass: mostly plain variants, flowers/leaves are rare accents
                    int h = hash(x, y, 3) % 26;
                    if (h <= 12) tile = 0;
                    else if (h <= 22) tile = 1;
                    else if (h == 23) tile = 3;
                    else if (h == 24) tile = 2;
                    else tile = 0;
                }
                ground[x][y] = tile;
            }
        }
        // 2) a few subtle dirt patches near the edges for variety (kept low-contrast)
        addPatch(14, 8, 3.6f);
        addPatch(COLS - 16, ROWS - 9, 3.4f);
        addPatch(11, ROWS - 10, 3.0f);
    }

    private void addPatch(int cx, int cy, float r) {
        int ir = (int) Math.ceil(r);
        for (int x = cx - ir; x <= cx + ir; x++) {
            for (int y = cy - ir; y <= cy + ir; y++) {
                if (x < 0 || y < 0 || x >= COLS || y >= ROWS) continue;
                if (dist(x, y, cx, cy) > r) continue;
                if (ground[x][y] == 6) continue;
                int h = hash(x, y, 11) % 6;
                ground[x][y] = h == 0 ? 5 : (h == 1 ? 7 : 4);
            }
        }
    }

    private boolean canPlaceProp(float x, float y, float radius, float spacing, boolean allowNearCenter) {
        if (x < 14 || y < 14 || x > WIDTH - 14 || y > HEIGHT - 14) return false;
        if (radius > 0 && dist(x, y, centerX, centerY) < 64 + radius) return false;
        if (dist(x, y, portalX, portalY) < 36 + radius) return false;
        if (nearPack(x, y, 44 + radius)) return false;
        if (nearItem(x, y, 20 + radius)) return false;
        if (!allowNearCenter && isPath(x, y) && dist(x, y, centerX, centerY) > 60) {
            // keep paths walkable: trees are not allowed on the path mask itself
            return false;
        }
        for (Prop p : props) {
            if (dist(x, y, p.x, p.y) < spacing) return false;
        }
        return true;
    }

    private void addProp(int kind, float x, float y, float radius, boolean solid, float spacing) {
        if (!canPlaceProp(x, y, radius, spacing, false)) return;
        Prop p = new Prop();
        p.kind = kind;
        p.x = x;
        p.y = y;
        p.radius = radius;
        p.solid = solid;
        props.add(p);
    }

    private void addBrazier(float x, float y) {
        Prop p = new Prop();
        p.kind = PROP_BRAZIER;
        p.x = x;
        p.y = y;
        p.radius = 5f;
        p.solid = true;
        props.add(p);
        Light2D l = lighting.add(x, y + 19f, 94f, 1.0f, 0.6f, 0.28f, 0.72f);
        l.flickerSpeed = 1.0f;
        l.phase = x * 0.07f + y * 0.03f;
    }

    private void addLantern(float x, float y) {
        Prop p = new Prop();
        p.kind = PROP_LANTERN;
        p.x = x;
        p.y = y;
        p.radius = 3f;
        p.solid = true;
        props.add(p);
        Light2D l = lighting.add(x - 4f, y + 14f, 54f, 1.0f, 0.76f, 0.42f, 0.66f);
        l.flickerSpeed = 0.8f;
        l.phase = x * 0.11f;
    }

    private void buildProps() {
        // braziers around the central stone circle
        addBrazier(centerX - 50f, centerY - 36f);
        addBrazier(centerX + 50f, centerY - 36f);
        addBrazier(centerX - 50f, centerY + 38f);
        addBrazier(centerX + 50f, centerY + 38f);

        // ruined pillars at the diagonals
        Prop pillar;
        pillar = new Prop();
        pillar.kind = PROP_PILLAR;
        pillar.x = centerX - 82f;
        pillar.y = centerY + 62f;
        pillar.radius = 6f;
        pillar.solid = true;
        props.add(pillar);
        pillar = new Prop();
        pillar.kind = PROP_PILLAR;
        pillar.x = centerX + 82f;
        pillar.y = centerY - 64f;
        pillar.radius = 6f;
        pillar.solid = true;
        props.add(pillar);
        pillar = new Prop();
        pillar.kind = PROP_PILLAR;
        pillar.x = centerX - 72f;
        pillar.y = centerY - 70f;
        pillar.radius = 6f;
        pillar.solid = true;
        props.add(pillar);
        pillar = new Prop();
        pillar.kind = PROP_PILLAR;
        pillar.x = centerX + 72f;
        pillar.y = centerY + 70f;
        pillar.radius = 6f;
        pillar.solid = true;
        props.add(pillar);

        // lanterns along the paths
        addLantern(centerX - 96f, centerY + 15f);
        addLantern(centerX + 96f, centerY - 17f);
        addLantern(centerX + 15f, centerY - 92f);
        addLantern(centerX - 15f, centerY + 92f);

        // border trees: a dense dark frame that also hides the map edge
        for (int i = 0; i < 170; i++) {
            float x = 10f + rng.nextFloat() * (WIDTH - 20f);
            float y = 10f + rng.nextFloat() * (HEIGHT - 20f);
            boolean border = x < 34f || x > WIDTH - 34f || y < 34f || y > HEIGHT - 34f;
            if (!border) continue;
            int kind = rng.nextFloat() < 0.68f ? PROP_TREE1 : PROP_TREE2;
            addProp(kind, x, y, 5.5f, true, 24f);
        }
        // a few trees inside, in the grassy corners
        for (int i = 0; i < 105; i++) {
            float x = 40f + rng.nextFloat() * (WIDTH - 80f);
            float y = 40f + rng.nextFloat() * (HEIGHT - 80f);
            float dc = dist(x, y, centerX, centerY);
            if (dc < 120f) continue;
            int kind = rng.nextFloat() < 0.5f ? PROP_TREE1 : PROP_TREE2;
            addProp(kind, x, y, 5.5f, true, 34f);
        }
        // bushes + rocks decoration
        for (int i = 0; i < 85; i++) {
            float x = 18f + rng.nextFloat() * (WIDTH - 36f);
            float y = 18f + rng.nextFloat() * (HEIGHT - 36f);
            addProp(PROP_BUSH, x, y, 0f, false, 20f);
        }
        for (int i = 0; i < 56; i++) {
            float x = 22f + rng.nextFloat() * (WIDTH - 44f);
            float y = 22f + rng.nextFloat() * (HEIGHT - 44f);
            addProp(PROP_ROCK_SMALL, x, y, 0f, false, 18f);
        }
        for (int i = 0; i < 36; i++) {
            float x = 30f + rng.nextFloat() * (WIDTH - 60f);
            float y = 30f + rng.nextFloat() * (HEIGHT - 60f);
            if (dist(x, y, centerX, centerY) < 100f) continue;
            addProp(PROP_ROCK_BIG, x, y, 8f, true, 30f);
        }
    }

    /** True when a circle at (x,y) overlaps world bounds or a solid prop. */
    public boolean collides(float x, float y, float r) {
        return colliders.hits(x, y, r);
    }

    /**
     * Smooth sliding movement, resolved by the engine Colliders world: the
     * tangential part of the motion survives, so brushing a tree or pillar at an
     * angle slides around it instead of stopping dead.
     */
    public void slideMove(Vector2 pos, float dx, float dy, float r) {
        colliders.slideMove(pos, dx, dy, r);
    }

    public Prop firstSolidHit(float x, float y, float r) {
        for (Prop p : props) {
            if (!p.solid) continue;
            float rr = r + p.radius;
            float dx = x - p.x;
            float dy = y - (p.y + 2f);
            if (dx * dx + dy * dy < rr * rr) return p;
        }
        return null;
    }

    public float distToNearestPack(float x, float y) {
        float best = Float.MAX_VALUE;
        for (SpawnDef p : packs) best = Math.min(best, dist(x, y, p.x, p.y));
        return best;
    }
}
