package com.learnmagic.gameplay;

import com.learnmagic.core.RunState;

/**
 * The Rune Tree ("Древо рун") — mastery over every battle rune: the piercing lances, the
 * rings around the hero, the ultimate wave runes (not tied to any weapon: they are pure
 * rune craft) and the art of tracing itself. Four branches of four tiers:
 *
 *  - Lance ("Копьё"): flight speed, damage, flight distance and the "Веер копий" capstone
 *    (a successful lance rune throws two extra lances in a fan);
 *  - Ring ("Кольцо"): ring radius, ring damage, knockback and the "Второе кольцо" capstone
 *    (+20% damage and a delayed second ring at 50% damage);
 *  - Wave ("Волна"): the ultimate runes — radius, damage, knockback and the "Отголосок"
 *    capstone (the wave rolls over the field a second time at 60% damage);
 *  - Tracing ("Начертание"): more time to trace, a lower success threshold, stronger world
 *    slowdown while tracing and the "Безупречный штрих" capstone (any successful rune gets
 *    maximum power and +15% on top).
 *
 * Data + rules only (see {@link TreeDef}); progress lives in
 * {@code RunState.runeLevels} and is aggregated by {@link RuneMods}.
 */
public final class RuneTree {
    public static final int RESULT_OK = TreeDef.RESULT_OK;
    public static final int RESULT_LOCKED = TreeDef.RESULT_LOCKED;
    public static final int RESULT_MAXED = TreeDef.RESULT_MAXED;
    public static final int RESULT_NO_ORBS = TreeDef.RESULT_NO_ORBS;

    // ---- stat ids ------------------------------------------------------------------------
    public static final String ST_LANCE_SPEED = "lanceSpeed";
    public static final String ST_LANCE_DMG = "lanceDmg";
    public static final String ST_LANCE_LIFE = "lanceLife";
    public static final String ST_TRIPLE_LANCE = "tripleLance";
    public static final String ST_NOVA_RADIUS = "novaRadius";
    public static final String ST_NOVA_DMG = "novaDmg";
    public static final String ST_NOVA_KNOCK = "novaKnock";
    public static final String ST_SECOND_NOVA = "secondNova";
    public static final String ST_WAVE_RADIUS = "waveRadius";
    public static final String ST_WAVE_DMG = "waveDmg";
    public static final String ST_WAVE_KNOCK = "waveKnock";
    public static final String ST_WAVE_ECHO = "waveEcho";
    public static final String ST_TRACE_TIME = "traceTime";
    public static final String ST_EASE = "ease";
    public static final String ST_FOCUS = "focus";
    public static final String ST_PERFECT = "perfect";

    /** All rune stats in the order of the totals sheet. */
    public static final String[] STAT_IDS = {
            ST_LANCE_SPEED, ST_LANCE_DMG, ST_LANCE_LIFE, ST_TRIPLE_LANCE,
            ST_NOVA_RADIUS, ST_NOVA_DMG, ST_NOVA_KNOCK, ST_SECOND_NOVA,
            ST_WAVE_RADIUS, ST_WAVE_DMG, ST_WAVE_KNOCK, ST_WAVE_ECHO,
            ST_TRACE_TIME, ST_EASE, ST_FOCUS, ST_PERFECT
    };

    public static final int BRANCH_LANCE = 0;
    public static final int BRANCH_NOVA = 1;
    public static final int BRANCH_WAVE = 2;
    public static final int BRANCH_TRACE = 3;
    public static final String[] BRANCH_NAME_KEYS = {"rune.branch.lance", "rune.branch.nova", "rune.branch.wave", "rune.branch.trace"};
    public static final String[] BRANCH_COLORS = {"#ff9a3d", "#b596ff", "#ff6f61", "#f2c66a"};

    /** No extra elements: the node is paid with own-element orbs only. */
    private static final int[] NO_EXTRA = {0, 0, 0, 0};

    /** Extra-element price per level: {fire, water, earth, air} fixed element counts. */
    private static int[] e(int fire, int water, int earth, int air) {
        return new int[]{fire, water, earth, air};
    }

    /** Static content of the Rune Tree. */
    public static final TreeDef.Def DEF = build();

    private RuneTree() {
    }

    private static TreeDef.Def build() {
        TreeDef.Node[] nodes = {
                // ---- Копьё / Lance: the piercing rune (earth for the edge, air for reach) -----
                new TreeDef.Node("rune_lance_flight", BRANCH_LANCE, 1, TreeDef.ROOT, 0,
                        "rune.lance_flight.name", "rune.lance_flight.desc", 4, 2, NO_EXTRA, 0,
                        new String[]{ST_LANCE_SPEED}, new float[]{15f}, false, "lance_fast"),
                new TreeDef.Node("rune_lance_edge", BRANCH_LANCE, 2, "rune_lance_flight", 1,
                        "rune.lance_edge.name", "rune.lance_edge.desc", 4, 2, e(0, 0, 1, 0), 0,
                        new String[]{ST_LANCE_DMG}, new float[]{10f}, false, "lance_tip"),
                new TreeDef.Node("rune_lance_reach", BRANCH_LANCE, 3, "rune_lance_edge", 2,
                        "rune.lance_reach.name", "rune.lance_reach.desc", 3, 3, e(0, 0, 0, 1), 0,
                        new String[]{ST_LANCE_LIFE}, new float[]{12f}, false, "lance_long"),
                new TreeDef.Node("rune_lance_fan", BRANCH_LANCE, 4, "rune_lance_reach", 2,
                        "rune.lance_fan.name", "rune.lance_fan.desc", 1, 0, NO_EXTRA, 1,
                        new String[]{ST_TRIPLE_LANCE}, new float[]{1f}, false, "lance_fan"),
                // ---- Кольцо / Ring: the ring around the hero (earth for impact, air for knock) --
                new TreeDef.Node("rune_nova_girth", BRANCH_NOVA, 1, TreeDef.ROOT, 0,
                        "rune.nova_girth.name", "rune.nova_girth.desc", 4, 2, NO_EXTRA, 0,
                        new String[]{ST_NOVA_RADIUS}, new float[]{10f}, false, "nova_ring"),
                new TreeDef.Node("rune_nova_hit", BRANCH_NOVA, 2, "rune_nova_girth", 1,
                        "rune.nova_hit.name", "rune.nova_hit.desc", 4, 2, e(0, 0, 1, 0), 0,
                        new String[]{ST_NOVA_DMG}, new float[]{12f}, false, "impact"),
                new TreeDef.Node("rune_nova_knock", BRANCH_NOVA, 3, "rune_nova_hit", 2,
                        "rune.nova_knock.name", "rune.nova_knock.desc", 3, 3, e(0, 0, 0, 1), 0,
                        new String[]{ST_NOVA_KNOCK}, new float[]{25f}, false, "push"),
                new TreeDef.Node("rune_nova_second", BRANCH_NOVA, 4, "rune_nova_knock", 2,
                        "rune.nova_second.name", "rune.nova_second.desc", 1, 0, NO_EXTRA, 1,
                        new String[]{ST_SECOND_NOVA}, new float[]{1f}, false, "double_ring"),
                // ---- Волна / Wave: the ultimate runes, pure rune craft (fire for force, air for reach) --
                new TreeDef.Node("rune_wave_girth", BRANCH_WAVE, 1, TreeDef.ROOT, 0,
                        "rune.wave_girth.name", "rune.wave_girth.desc", 4, 2, NO_EXTRA, 0,
                        new String[]{ST_WAVE_RADIUS}, new float[]{8f}, false, "nova_ring"),
                new TreeDef.Node("rune_wave_power", BRANCH_WAVE, 2, "rune_wave_girth", 1,
                        "rune.wave_power.name", "rune.wave_power.desc", 4, 2, e(0, 0, 0, 1), 0,
                        new String[]{ST_WAVE_DMG}, new float[]{10f}, false, "impact"),
                new TreeDef.Node("rune_wave_surge", BRANCH_WAVE, 3, "rune_wave_power", 2,
                        "rune.wave_surge.name", "rune.wave_surge.desc", 3, 3, e(0, 0, 0, 1), 0,
                        new String[]{ST_WAVE_KNOCK}, new float[]{20f}, false, "push"),
                new TreeDef.Node("rune_wave_echo", BRANCH_WAVE, 4, "rune_wave_surge", 1,
                        "rune.wave_echo.name", "rune.wave_echo.desc", 1, 0, NO_EXTRA, 1,
                        new String[]{ST_WAVE_ECHO}, new float[]{1f}, false, "double_ring"),
                // ---- Начертание / Tracing: how forgiving the stroke is (water for the flow) --
                new TreeDef.Node("rune_trace_time", BRANCH_TRACE, 1, TreeDef.ROOT, 0,
                        "rune.trace_time.name", "rune.trace_time.desc", 4, 2, NO_EXTRA, 0,
                        new String[]{ST_TRACE_TIME}, new float[]{12f}, false, "hourglass"),
                new TreeDef.Node("rune_trace_ease", BRANCH_TRACE, 2, "rune_trace_time", 1,
                        "rune.trace_ease.name", "rune.trace_ease.desc", 3, 2, e(0, 1, 0, 0), 0,
                        new String[]{ST_EASE}, new float[]{3f}, false, "steady"),
                new TreeDef.Node("rune_trace_focus", BRANCH_TRACE, 3, "rune_trace_ease", 1,
                        "rune.trace_focus.name", "rune.trace_focus.desc", 3, 3, e(0, 1, 0, 0), 0,
                        new String[]{ST_FOCUS}, new float[]{6f}, false, "focus"),
                new TreeDef.Node("rune_trace_perfect", BRANCH_TRACE, 4, "rune_trace_focus", 2,
                        "rune.trace_perfect.name", "rune.trace_perfect.desc", 1, 0, NO_EXTRA, 1,
                        new String[]{ST_PERFECT}, new float[]{1f}, false, "perfect"),
        };
        return new TreeDef.Def("runes", "tree.tab.runes", "rune.title", "rune.summary", "rune.summary.hint",
                "rune.root.name", "rune.root.desc", "rune",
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
        return TreeDef.level(run == null ? null : run.runeLevels, nodeId);
    }

    public static boolean unlocked(RunState run, TreeDef.Node n) {
        return TreeDef.unlocked(run == null ? null : run.runeLevels, n);
    }

    public static int canBuy(RunState run, TreeDef.Node n) {
        return TreeDef.canBuy(run, run.runeLevels, n);
    }

    public static int buy(RunState run, TreeDef.Node n) {
        return TreeDef.buy(run, run.runeLevels, n);
    }
}
