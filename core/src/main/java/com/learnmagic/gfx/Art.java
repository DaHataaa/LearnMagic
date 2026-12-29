package com.learnmagic.gfx;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.ObjectMap;

/**
 * Texture atlas built from generated PNG files in assets/art plus a few tiny
 * procedural textures (pixel, soft glow, shadow, vignette) used by VFX/UI.
 */
public final class Art implements Disposable {
    private final Array<Texture> textures = new Array<>();

    public final TextureRegion white;
    public final TextureRegion glow;
    public final TextureRegion shadow;
    public final TextureRegion vignette;

    /** [direction 0 down, 1 left, 2 right, 3 up][0 idle, 1 blink, 2..5 four walk frames] */
    public final TextureRegion[][] hero = new TextureRegion[4][6];
    public final TextureRegion[] impFrames = new TextureRegion[2];
    public final TextureRegion[] wispFrames = new TextureRegion[4];
    public final TextureRegion[] fireOrbFrames = new TextureRegion[4];
    public final TextureRegion[] waterOrbFrames = new TextureRegion[4];
    public final TextureRegion[] earthOrbFrames = new TextureRegion[4];
    public final TextureRegion[] airOrbFrames = new TextureRegion[4];
    public final TextureRegion[] powerOrbFrames = new TextureRegion[4];
    public final TextureRegion[] darkOrbFrames = new TextureRegion[4];
    /** Every projectile sprite by name (base + element-recoloured variants). */
    private final ObjectMap<String, TextureRegion> projectiles = new ObjectMap<>();

    public final TextureRegion bolt;
    public final TextureRegion fireball;
    public final TextureRegion lance;
    public final TextureRegion ember;

    public final TextureRegion[] tiles = new TextureRegion[8];

    public final TextureRegion tree1;
    public final TextureRegion tree2;
    public final TextureRegion bush;
    public final TextureRegion rockSmall;
    public final TextureRegion rockBig;
    public final TextureRegion brazier;
    public final TextureRegion pillar;
    public final TextureRegion lantern;

    // --- Hearthglen town ---------------------------------------------------------
    public final TextureRegion[] townTiles = new TextureRegion[8];
    public final TextureRegion townSchool;
    public final TextureRegion townLibrary;
    public final TextureRegion townForge;
    public final TextureRegion townShop;
    public final TextureRegion townTraining;
    public final TextureRegion townHouse1;
    public final TextureRegion townHouse2;
    public final TextureRegion townPortal;
    public final TextureRegion townLamp;
    public final TextureRegion townWell;
    public final TextureRegion townBench;
    public final TextureRegion npcDirector;
    public final TextureRegion npcVillager;
    public final TextureRegion npcMerchant;
    public final TextureRegion npcSmith;
    public final TextureRegion npcLibrarian;
    public final TextureRegion npcTrainer;
    public final TextureRegion townStall;
    public final TextureRegion townBarrel;
    public final TextureRegion townCrate;
    public final TextureRegion townSignpost;

    // --- Hearthglen interiors -------------------------------------------------
    /** Theme tilesheets in InteriorMap theme order: shop, forge, library, school, training (8 tiles each). */
    public final TextureRegion[][] interiorTiles = new TextureRegion[5][8];
    /** Every generated interior sprite by name (without ".png"), see tools/gen_interior_art.py. */
    public final ObjectMap<String, TextureRegion> interior = new ObjectMap<>();
    private static final String[] INTERIOR_NAMES = {
            "window_arch", "window_wide", "window_small", "moon_shaft", "door_front", "mat", "sconce",
            "hanging_lamp", "rug_red", "rug_teal", "runering",
            "shop_counter", "shop_shelves", "shop_hearth", "shop_barrel", "shop_crates", "shop_cloth",
            "shop_cat", "shop_basket",
            "forge_hearth", "forge_anvil", "forge_runeplate", "forge_bellows", "forge_tools", "forge_quench",
            "forge_coal", "forge_rack", "forge_crucible",
            "lib_shelf_a", "lib_shelf_b", "lib_ladder", "lib_table", "lib_globe", "lib_scrollrack",
            "lib_pedestal", "lib_bookpile",
            "school_desk", "school_pupit", "school_board", "school_banner", "school_cabinet",
            "school_stairs", "school_hearth", "school_partition", "school_altar",
            "hall_banner_weapon", "hall_banner_rune",
            "train_dummy", "train_target", "train_rack", "train_bench", "train_banner", "train_emblem",
            "train_mat",
            "plant", "stool", "crate_small", "barrel", "sack", "chest", "broom", "coat_rack",
            "painting_a", "painting_b", "painting_c", "clock",
            "shop_herbs", "shop_sign", "forge_grindstone", "forge_ingots", "lib_chandelier", "lib_map",
            "school_arms", "train_trophies", "train_sandbag",
            "npc_librarian", "npc_trainer", "npc_dark"
    };
    private static final String[] INTERIOR_THEMES = {"shop", "forge", "library", "school", "training"};

    public Art() {
        // --- procedural basics --------------------------------------------
        Pixmap px = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        px.setColor(Color.WHITE);
        px.fill();
        Texture whiteTex = new Texture(px);
        whiteTex.setFilter(TextureFilter.Nearest, TextureFilter.Nearest);
        px.dispose();
        textures.add(whiteTex);
        white = new TextureRegion(whiteTex);

        glow = new TextureRegion(owned(radialGlow(64), TextureFilter.Linear));
        shadow = new TextureRegion(owned(ellipseShadow(48, 24), TextureFilter.Linear));
        vignette = new TextureRegion(owned(vignette(640, 360), TextureFilter.Linear));

        // --- sheets ---------------------------------------------------------
        Texture heroSheet = sheet("hero.png");
        TextureRegion[][] heroSplit = TextureRegion.split(heroSheet, 16, 20);
        for (int d = 0; d < 4; d++) {
            for (int c = 0; c < 6; c++) {
                hero[d][c] = heroSplit[d][c];
            }
        }

        TextureRegion[][] impSplit = TextureRegion.split(sheet("imp.png"), 16, 16);
        for (int i = 0; i < 2; i++) impFrames[i] = impSplit[0][i];

        TextureRegion[][] wispSplit = TextureRegion.split(sheet("wisp.png"), 16, 16);
        for (int i = 0; i < 4; i++) wispFrames[i] = wispSplit[0][i];

        TextureRegion[][] orbSplit = TextureRegion.split(sheet("orbs.png"), 12, 12);
        for (int i = 0; i < 4; i++) {
            fireOrbFrames[i] = orbSplit[0][i];
            waterOrbFrames[i] = orbSplit[0][4 + i];
            earthOrbFrames[i] = orbSplit[0][8 + i];
            airOrbFrames[i] = orbSplit[0][12 + i];
            powerOrbFrames[i] = orbSplit[0][16 + i];
            darkOrbFrames[i] = orbSplit[0][20 + i];
        }

        bolt = single("bolt.png");
        fireball = single("fireball.png");
        lance = single("lance.png");
        ember = single("ember.png");
        projectiles.put("bolt", bolt);
        projectiles.put("fireball", fireball);
        projectiles.put("lance", lance);
        projectiles.put("ember", ember);
        // element-recoloured projectiles (see tools/gen_art.py build_projectiles)
        for (String el : new String[]{"water", "earth", "air", "dark"}) {
            projectiles.put("bolt_" + el, single("bolt_" + el + ".png"));
            projectiles.put("fireball_" + el, single("fireball_" + el + ".png"));
            projectiles.put("lance_" + el, single("lance_" + el + ".png"));
        }

        TextureRegion[][] tileSplit = TextureRegion.split(sheet("tiles.png"), 16, 16);
        for (int i = 0; i < 8; i++) tiles[i] = tileSplit[0][i];

        tree1 = single("tree1.png");
        tree2 = single("tree2.png");
        bush = single("bush.png");
        rockSmall = single("rock_small.png");
        rockBig = single("rock_big.png");
        brazier = single("brazier.png");
        pillar = single("pillar.png");
        lantern = single("lantern.png");

        // --- town -------------------------------------------------------------
        TextureRegion[][] townTileSplit = TextureRegion.split(sheet("town/tiles.png"), 16, 16);
        for (int i = 0; i < 8; i++) townTiles[i] = townTileSplit[0][i];
        townSchool = single("town/school.png");
        townLibrary = single("town/library.png");
        townForge = single("town/forge.png");
        townShop = single("town/shop.png");
        townTraining = single("town/training.png");
        townHouse1 = single("town/house1.png");
        townHouse2 = single("town/house2.png");
        townPortal = single("town/portal.png");
        townLamp = single("town/lamp.png");
        townWell = single("town/well.png");
        townBench = single("town/bench.png");
        npcDirector = single("town/npc_director.png");
        npcVillager = single("town/npc_villager.png");
        npcMerchant = single("town/npc_merchant.png");
        npcSmith = single("town/npc_smith.png");
        npcLibrarian = single("interior/npc_librarian.png");
        npcTrainer = single("interior/npc_trainer.png");
        // --- interiors ---------------------------------------------------------
        for (int t = 0; t < INTERIOR_THEMES.length; t++) {
            TextureRegion[][] split = TextureRegion.split(sheet("interior/" + INTERIOR_THEMES[t] + "_tiles.png"), 16, 16);
            for (int i = 0; i < 8; i++) interiorTiles[t][i] = split[0][i];
        }
        for (String n : INTERIOR_NAMES) {
            interior.put(n, single("interior/" + n + ".png"));
        }
        townStall = single("town/stall.png");
        townBarrel = single("town/barrel.png");
        townCrate = single("town/crate.png");
        townSignpost = single("town/signpost.png");
    }

    private Texture sheet(String name) {
        Texture tex = new Texture(Gdx.files.internal("art/" + name));
        tex.setFilter(TextureFilter.Nearest, TextureFilter.Nearest);
        textures.add(tex);
        return tex;
    }

    private TextureRegion single(String name) {
        return new TextureRegion(sheet(name));
    }

    private Texture owned(Pixmap pixmap, TextureFilter filter) {
        Texture tex = new Texture(pixmap);
        tex.setFilter(filter, filter);
        pixmap.dispose();
        textures.add(tex);
        return tex;
    }

    /** Projectile sprite by name ("bolt", "fireball_water", "lance_dark", ...); white if unknown. */
    public TextureRegion projectile(String sprite) {
        if (sprite == null) return white;
        TextureRegion r = projectiles.get(sprite);
        return r != null ? r : white;
    }

    /** Interior sprite by name; falls back to the white pixel if missing. */
    public TextureRegion interior(String name) {
        TextureRegion r = interior.get(name);
        return r != null ? r : white;
    }

    public TextureRegion orbRegion(String kind, int frame) {
        int f = Math.floorMod(frame, 4);
        if ("dark".equals(kind)) return darkOrbFrames[f];
        if ("power".equals(kind)) return powerOrbFrames[f];
        if ("water".equals(kind)) return waterOrbFrames[f];
        if ("earth".equals(kind)) return earthOrbFrames[f];
        if ("air".equals(kind)) return airOrbFrames[f];
        return fireOrbFrames[f];
    }

    public TextureRegion enemyRegion(String sprite, int frame) {
        if ("imp".equals(sprite)) return impFrames[Math.floorMod(frame, impFrames.length)];
        if ("wisp".equals(sprite)) return wispFrames[Math.floorMod(frame, wispFrames.length)];
        return white;
    }

    private static Pixmap radialGlow(int size) {
        Pixmap p = new Pixmap(size, size, Pixmap.Format.RGBA8888);
        float c = (size - 1) / 2f;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float dx = (x - c) / c;
                float dy = (y - c) / c;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                float a = Math.max(0f, 1f - d);
                a = a * a * (3f - 2f * a);
                p.setColor(1f, 1f, 1f, a);
                p.drawPixel(x, y);
            }
        }
        return p;
    }

    private static Pixmap ellipseShadow(int w, int h) {
        Pixmap p = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        float cx = (w - 1) / 2f;
        float cy = (h - 1) / 2f;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                float dx = (x - cx) / cx;
                float dy = (y - cy) / cy;
                float d = dx * dx + dy * dy;
                float a = Math.max(0f, 1f - d);
                a = a * a * 0.62f;
                p.setColor(0.04f, 0.03f, 0.07f, a);
                p.drawPixel(x, y);
            }
        }
        return p;
    }

    private static Pixmap vignette(int w, int h) {
        Pixmap p = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        float cx = (w - 1) / 2f;
        float cy = (h - 1) / 2f;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                float dx = (x - cx) / cx;
                float dy = (y - cy) / cy;
                float r = (float) Math.sqrt(dx * dx + dy * dy);
                float t = Math.max(0f, Math.min(1f, (r - 0.52f) / 0.80f));
                float a = (float) Math.pow(t, 1.7) * 0.8f;
                p.setColor(0.045f, 0.035f, 0.075f, a);
                p.drawPixel(x, y);
            }
        }
        return p;
    }

    @Override
    public void dispose() {
        for (Texture t : textures) t.dispose();
        textures.clear();
    }
}
