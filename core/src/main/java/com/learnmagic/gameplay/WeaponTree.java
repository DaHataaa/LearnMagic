package com.learnmagic.gameplay;

import com.learnmagic.core.RunState;

/**
 * The Weapon Tree ("Древо оружия") — the branch of the hero's CURRENT weapon (bare hands,
 * a wand, a staff or a focus). The root of the tree is the equipped weapon itself; its base
 * bonuses come from the weapon item ({@link Items}) and the three branches below are the
 * channel mastery that works with any weapon:
 *
 *  - Bolts ("Снаряды"): projectile spells — flight speed, piercing targets, bigger impact
 *    explosions, and a twin bolt on quick casts at the branch end;
 *  - Blasts ("Всполохи"): blast spells — blast radius, cast range, stronger knockback, and a
 *    delayed second detonation on charged blasts at the branch end;
 *  - Grip ("Хватка"): how the casts are delivered — quick / charged cast damage, a spell-cost
 *    discount and a stronger dash at the branch end.
 *
 * Data + rules only (see {@link TreeDef}); progress lives in
 * {@code RunState.weaponLevels} and is aggregated by {@link WeaponMods}.
 */
public final class WeaponTree {
    public static final int RESULT_OK = TreeDef.RESULT_OK;
    public static final int RESULT_LOCKED = TreeDef.RESULT_LOCKED;
    public static final int RESULT_MAXED = TreeDef.RESULT_MAXED;
    public static final int RESULT_NO_ORBS = TreeDef.RESULT_NO_ORBS;

    // ---- stat ids ------------------------------------------------------------------------
    public static final String ST_PROJ_SPEED = "projSpeed";
    public static final String ST_PIERCE = "pierce";
    public static final String ST_EXPL_RADIUS = "explRadius";
    public static final String ST_SECOND_BOLT = "secondBolt";
    public static final String ST_BLAST_RADIUS = "blastRadius";
    public static final String ST_BLAST_RANGE = "blastRange";
    public static final String ST_KNOCKBACK = "knockback";
    public static final String ST_SECOND_BLAST = "secondBlast";
    public static final String ST_QUICK_DMG = "quickDmg";
    public static final String ST_CHARGED_DMG = "chargedDmg";
    /** Spell-cost discount (+% = cheaper casts); folded into {@link PlayerMods#manaCostPct}. */
    public static final String ST_CAST_ECO = "castEco";
    public static final String ST_DASH = "dash";

    /** All weapon stats in the order of the totals sheet. */
    public static final String[] STAT_IDS = {
            ST_PROJ_SPEED, ST_PIERCE, ST_EXPL_RADIUS, ST_SECOND_BOLT,
            ST_BLAST_RADIUS, ST_BLAST_RANGE, ST_KNOCKBACK, ST_SECOND_BLAST,
            ST_QUICK_DMG, ST_CHARGED_DMG, ST_CAST_ECO, ST_DASH
    };

    public static final int BRANCH_BOLTS = 0;
    public static final int BRANCH_BLASTS = 1;
    public static final int BRANCH_GRIP = 2;
    public static final String[] BRANCH_NAME_KEYS = {"weapon.branch.bolts", "weapon.branch.blasts", "weapon.branch.grip"};
    public static final String[] BRANCH_COLORS = {"#ff9a3d", "#f2c66a", "#b596ff"};

    /** No extra elements: the node is paid with own-element orbs only. */
    private static final int[] NO_EXTRA = {0, 0, 0, 0};

    /** Extra-element price per level: {fire, water, earth, air} fixed element counts. */
    private static int[] e(int fire, int water, int earth, int air) {
        return new int[]{fire, water, earth, air};
    }

    /** Static content of the Weapon Tree. */
    public static final TreeDef.Def DEF = build();

    private WeaponTree() {
    }

    private static TreeDef.Def build() {
        TreeDef.Node[] nodes = {
                // ---- Снаряды / Bolts: projectile spells (air for flight, earth for shards) ----
                new TreeDef.Node("bolt_swift", BRANCH_BOLTS, 1, TreeDef.ROOT, 0,
                        "weapon.bolt_swift.name", "weapon.bolt_swift.desc", 4, 2, NO_EXTRA, 0,
                        new String[]{ST_PROJ_SPEED}, new float[]{12f}, false, "streak"),
                new TreeDef.Node("bolt_pierce", BRANCH_BOLTS, 2, "bolt_swift", 1,
                        "weapon.bolt_pierce.name", "weapon.bolt_pierce.desc", 2, 2, e(0, 0, 0, 1), 0,
                        new String[]{ST_PIERCE}, new float[]{1f}, false, "pierce"),
                new TreeDef.Node("bolt_shards", BRANCH_BOLTS, 3, "bolt_pierce", 1,
                        "weapon.bolt_shards.name", "weapon.bolt_shards.desc", 3, 3, e(0, 0, 1, 0), 0,
                        new String[]{ST_EXPL_RADIUS}, new float[]{25f}, false, "shards"),
                new TreeDef.Node("bolt_twin", BRANCH_BOLTS, 4, "bolt_shards", 2,
                        "weapon.bolt_twin.name", "weapon.bolt_twin.desc", 1, 0, NO_EXTRA, 1,
                        new String[]{ST_SECOND_BOLT}, new float[]{1f}, false, "twin"),
                // ---- Всполохи / Blasts: blast spells (air for reach, earth for force) ---------
                new TreeDef.Node("blast_wide", BRANCH_BLASTS, 1, TreeDef.ROOT, 0,
                        "weapon.blast_wide.name", "weapon.blast_wide.desc", 4, 2, NO_EXTRA, 0,
                        new String[]{ST_BLAST_RADIUS}, new float[]{5f}, false, "wide"),
                new TreeDef.Node("blast_range", BRANCH_BLASTS, 2, "blast_wide", 1,
                        "weapon.blast_range.name", "weapon.blast_range.desc", 4, 2, e(0, 0, 0, 1), 0,
                        new String[]{ST_BLAST_RANGE}, new float[]{10f}, false, "range"),
                new TreeDef.Node("blast_push", BRANCH_BLASTS, 3, "blast_range", 2,
                        "weapon.blast_push.name", "weapon.blast_push.desc", 3, 3, e(0, 0, 1, 0), 0,
                        new String[]{ST_KNOCKBACK}, new float[]{25f}, false, "push"),
                new TreeDef.Node("blast_twin", BRANCH_BLASTS, 4, "blast_push", 2,
                        "weapon.blast_twin.name", "weapon.blast_twin.desc", 1, 0, NO_EXTRA, 1,
                        new String[]{ST_SECOND_BLAST}, new float[]{1f}, false, "twin_blast"),
                // ---- Хватка / Grip: how the casts are delivered (earth for weight, water for flow) --
                new TreeDef.Node("grip_quick", BRANCH_GRIP, 1, TreeDef.ROOT, 0,
                        "weapon.grip_quick.name", "weapon.grip_quick.desc", 4, 2, NO_EXTRA, 0,
                        new String[]{ST_QUICK_DMG}, new float[]{5f}, false, "quick"),
                new TreeDef.Node("grip_charged", BRANCH_GRIP, 2, "grip_quick", 1,
                        "weapon.grip_charged.name", "weapon.grip_charged.desc", 4, 2, e(0, 0, 1, 0), 0,
                        new String[]{ST_CHARGED_DMG}, new float[]{5f}, false, "charge"),
                // the id stays "grip_ignite" so saves from older builds keep their levels
                new TreeDef.Node("grip_ignite", BRANCH_GRIP, 3, "grip_charged", 2,
                        "weapon.grip_thrift.name", "weapon.grip_thrift.desc", 3, 3, e(0, 1, 0, 0), 0,
                        new String[]{ST_CAST_ECO}, new float[]{3f}, false, "thrift"),
                new TreeDef.Node("grip_dash", BRANCH_GRIP, 4, "grip_ignite", 2,
                        "weapon.grip_dash.name", "weapon.grip_dash.desc", 1, 0, NO_EXTRA, 1,
                        new String[]{ST_DASH}, new float[]{30f}, false, "dash"),
        };
        return new TreeDef.Def("weapon", "tree.tab.weapon", "weapon.title", "weapon.summary", "weapon.summary.hint",
                "weapon.root.name", "weapon.root.desc", "hands",
                BRANCH_NAME_KEYS, BRANCH_COLORS, nodes, STAT_IDS);
    }

    public static TreeDef.Node[] all() {
        return DEF.nodes;
    }

    public static TreeDef.Node byId(String id) {
        return DEF.node(id);
    }

    public static int statIndex(String statId) {
        for (int i = 0; i < STAT_IDS.length; i++) if (STAT_IDS[i].equals(statId)) return i;
        return -1;
    }

    public static int level(RunState run, String nodeId) {
        return TreeDef.level(run == null ? null : run.weaponLevels, nodeId);
    }

    public static boolean unlocked(RunState run, TreeDef.Node n) {
        return TreeDef.unlocked(run == null ? null : run.weaponLevels, n);
    }

    public static int canBuy(RunState run, TreeDef.Node n) {
        return TreeDef.canBuy(run, run.weaponLevels, n);
    }

    public static int buy(RunState run, TreeDef.Node n) {
        return TreeDef.buy(run, run.weaponLevels, n);
    }
}
