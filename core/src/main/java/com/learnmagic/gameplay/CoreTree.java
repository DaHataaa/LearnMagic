package com.learnmagic.gameplay;

import com.learnmagic.core.RunState;

/**
 * The Core Tree ("Древо ядра") — the first of the three progression trees
 * (core / weapons / runes). Its nodes, costs, requirements and effects are
 * data ( {@link #DEF} ), the rules are shared in {@link TreeDef}:
 *
 *  - three branches (Flame, Source, Form) of four tiers each grow from the
 *    free root node; tier 1 has no requirement, every other node needs a
 *    minimum level of its parent;
 *  - nodes are bought with elemental orbs (any elements, largest stacks are
 *    spent first, see {@link RunState#spendElementOrbs}) or with orbs of power;
 *  - the last node of every branch is a sigil socket: once opened, a forged
 *    sigil can be placed into it and its rolled stats start to work (the
 *    aggregation lives in {@link PlayerMods}).
 *
 * State is stored in the run save: {@code RunState.coreLevels} (node id ->
 * bought levels) and {@code RunState.coreSockets} (socket node id -> sigil
 * form id). Levels are never lost; socketed sigils can be taken out freely.
 */
public final class CoreTree {
    public static final int RESULT_OK = TreeDef.RESULT_OK;
    public static final int RESULT_LOCKED = TreeDef.RESULT_LOCKED;
    public static final int RESULT_MAXED = TreeDef.RESULT_MAXED;
    public static final int RESULT_NO_ORBS = TreeDef.RESULT_NO_ORBS;
    public static final String ROOT = TreeDef.ROOT;

    // ---- stat ids shared by node effects and PlayerMods -------------------------------
    public static final String ST_DAMAGE = "damage";
    public static final String ST_RADIUS = "radius";
    public static final String ST_CAST = "castSpeed";
    public static final String ST_MANA = "manaCost";
    public static final String ST_BURN = "burn";
    public static final String ST_MAX_HP = "maxHp";
    public static final String ST_MAX_MANA = "maxMana";
    public static final String ST_REGEN = "manaRegen";

    /** All stats in display order (totals sheet). */
    public static final String[] STAT_IDS = {ST_DAMAGE, ST_RADIUS, ST_CAST, ST_MANA, ST_BURN, ST_MAX_HP, ST_MAX_MANA, ST_REGEN};
    /** Flat stats are added as plain numbers, the rest are percentages. */
    public static final boolean[] STAT_FLAT = {false, false, false, false, false, true, true, false};

    // ---- branches -----------------------------------------------------------------------
    public static final int BRANCHES = 3;
    public static final int BRANCH_FLAME = 0;
    public static final int BRANCH_SOURCE = 1;
    public static final int BRANCH_FORM = 2;
    public static final String[] BRANCH_NAME_KEYS = {"tree.branch.flame", "tree.branch.source", "tree.branch.form"};
    /** Warm ember / gold / violet: the same palette family as the rest of the UI (no blue). */
    public static final String[] BRANCH_COLORS = {"#ff9a3d", "#f2c66a", "#b596ff"};

    private static final String SOCKET_DESC = "tree.socket.desc";
    private static final String[] NO_STATS = {};
    private static final float[] NO_VALUES = {};
    /** No extra elements: the node is paid with own-element orbs only. */
    private static final int[] NO_EXTRA = {0, 0, 0, 0};

    /** Extra-element price per level: {fire, water, earth, air} fixed element counts. */
    private static int[] e(int fire, int water, int earth, int air) {
        return new int[]{fire, water, earth, air};
    }

    /** Static content of the Core Tree. */
    public static final TreeDef.Def DEF = build();

    private CoreTree() {
    }

    private static TreeDef.Def build() {
        TreeDef.Node[] nodes = {
                // ---- Пламя / Flame: damage and burn (air feeds the flame) --------------------------
                new TreeDef.Node("flame_heat", BRANCH_FLAME, 1, ROOT, 0,
                        "tree.flame_heat.name", "tree.flame_heat.desc", 4, 2, NO_EXTRA, 0,
                        new String[]{ST_DAMAGE}, new float[]{5f}, false, "flame"),
                new TreeDef.Node("flame_embers", BRANCH_FLAME, 2, "flame_heat", 1,
                        "tree.flame_embers.name", "tree.flame_embers.desc", 4, 2, e(0, 0, 0, 1), 0,
                        new String[]{ST_BURN}, new float[]{10f}, false, "embers"),
                new TreeDef.Node("flame_blaze", BRANCH_FLAME, 3, "flame_embers", 2,
                        "tree.flame_blaze.name", "tree.flame_blaze.desc", 3, 3, e(0, 0, 0, 1), 0,
                        new String[]{ST_DAMAGE}, new float[]{6f}, false, "blaze"),
                new TreeDef.Node("socket_flame", BRANCH_FLAME, 4, "flame_blaze", 1,
                        "tree.socket_flame.name", SOCKET_DESC, 1, 0, NO_EXTRA, 1,
                        NO_STATS, NO_VALUES, true, "socket"),
                // ---- Исток / Source: health, mana and cast speed (water for the flow) ------------
                new TreeDef.Node("source_well", BRANCH_SOURCE, 1, ROOT, 0,
                        "tree.source_well.name", "tree.source_well.desc", 4, 2, NO_EXTRA, 0,
                        new String[]{ST_MAX_HP, ST_MAX_MANA}, new float[]{6f, 4f}, false, "well"),
                new TreeDef.Node("source_flow", BRANCH_SOURCE, 2, "source_well", 1,
                        "tree.source_flow.name", "tree.source_flow.desc", 4, 2, e(0, 1, 0, 0), 0,
                        new String[]{ST_REGEN}, new float[]{8f}, false, "flow"),
                new TreeDef.Node("source_swift", BRANCH_SOURCE, 3, "source_flow", 2,
                        "tree.source_swift.name", "tree.source_swift.desc", 3, 3, e(0, 0, 0, 1), 0,
                        new String[]{ST_CAST}, new float[]{6f}, false, "swift"),
                new TreeDef.Node("socket_source", BRANCH_SOURCE, 4, "source_swift", 1,
                        "tree.socket_source.name", SOCKET_DESC, 1, 0, NO_EXTRA, 1,
                        NO_STATS, NO_VALUES, true, "socket"),
                // ---- Форма / Form: radius and mana economy (earth gives the shape) ---------------
                new TreeDef.Node("form_span", BRANCH_FORM, 1, ROOT, 0,
                        "tree.form_span.name", "tree.form_span.desc", 4, 2, NO_EXTRA, 0,
                        new String[]{ST_RADIUS}, new float[]{4f}, false, "span"),
                new TreeDef.Node("form_thrift", BRANCH_FORM, 2, "form_span", 1,
                        "tree.form_thrift.name", "tree.form_thrift.desc", 4, 2, e(0, 0, 1, 0), 0,
                        new String[]{ST_MANA}, new float[]{3f}, false, "thrift"),
                new TreeDef.Node("form_expanse", BRANCH_FORM, 3, "form_thrift", 2,
                        "tree.form_expanse.name", "tree.form_expanse.desc", 3, 3, e(0, 0, 1, 0), 0,
                        new String[]{ST_RADIUS}, new float[]{5f}, false, "expanse"),
                new TreeDef.Node("socket_form", BRANCH_FORM, 4, "form_expanse", 1,
                        "tree.socket_form.name", SOCKET_DESC, 1, 0, NO_EXTRA, 1,
                        NO_STATS, NO_VALUES, true, "socket"),
        };
        return new TreeDef.Def("core", "tree.tab.core", "tree.core.title", "tree.summary", "tree.summary.hint",
                "tree.root.name", "tree.root.desc", "root",
                BRANCH_NAME_KEYS, BRANCH_COLORS, nodes, null);
    }

    public static TreeDef.Node[] all() {
        return DEF.nodes;
    }

    public static TreeDef.Node byId(String id) {
        return DEF.node(id);
    }

    public static TreeDef.Node[] branch(int branch) {
        return DEF.branch(branch);
    }

    public static int statIndex(String statId) {
        for (int i = 0; i < STAT_IDS.length; i++) if (STAT_IDS[i].equals(statId)) return i;
        return -1;
    }

    // =========================================================================
    // Levels, requirements, purchases (state: run.coreLevels)
    // =========================================================================

    public static int level(RunState run, String nodeId) {
        return TreeDef.level(run == null ? null : run.coreLevels, nodeId);
    }

    public static boolean unlocked(RunState run, TreeDef.Node n) {
        return TreeDef.unlocked(run == null ? null : run.coreLevels, n);
    }

    public static int canBuy(RunState run, TreeDef.Node n) {
        return TreeDef.canBuy(run, run.coreLevels, n);
    }

    public static int buy(RunState run, TreeDef.Node n) {
        return TreeDef.buy(run, run.coreLevels, n);
    }

    // =========================================================================
    // Sigil sockets (core only)
    // =========================================================================

    /** Sigil placed in the socket node, or null when the socket is empty/not opened. */
    public static SigilData socketed(RunState run, String socketId) {
        if (run == null || run.coreSockets == null || run.sigils == null) return null;
        String formId = run.coreSockets.get(socketId);
        if (formId == null) return null;
        for (SigilData s : run.sigils) if (formId.equals(s.formId)) return s;
        return null;
    }

    public static boolean isSocketed(RunState run, SigilData sigil) {
        if (run == null || run.coreSockets == null || sigil == null) return false;
        for (String formId : run.coreSockets.values()) {
            if (formId != null && formId.equals(sigil.formId)) return true;
        }
        return false;
    }

    /** Forged sigils that are not placed in any socket (in forging order). */
    public static java.util.ArrayList<SigilData> freeSigils(RunState run) {
        java.util.ArrayList<SigilData> out = new java.util.ArrayList<>();
        if (run == null || run.sigils == null) return out;
        for (SigilData s : run.sigils) {
            if (s != null && s.formId != null && !isSocketed(run, s)) out.add(s);
        }
        return out;
    }

    public static int socketedCount(RunState run) {
        int n = 0;
        if (run == null || run.sigils == null) return 0;
        for (SigilData s : run.sigils) if (isSocketed(run, s)) n++;
        return n;
    }

    /** Opens the socket (must be bought first) and places the sigil into it. */
    public static boolean socket(RunState run, TreeDef.Node socketNode, SigilData sigil) {
        if (run == null || socketNode == null || !socketNode.socket || sigil == null || sigil.formId == null) return false;
        if (level(run, socketNode.id) < 1) return false;
        if (isSocketed(run, sigil)) return false;
        run.coreSockets.put(socketNode.id, sigil.formId);
        return true;
    }

    /** Takes the sigil out of the socket; returns it or null when the socket was empty. */
    public static SigilData unsocket(RunState run, String socketId) {
        SigilData s = socketed(run, socketId);
        if (run != null && run.coreSockets != null) run.coreSockets.remove(socketId);
        return s;
    }
}
