package com.learnmagic.gameplay;

import com.learnmagic.core.RunState;

import java.util.Map;
import java.util.TreeMap;

/**
 * Generic description of a progression tree + the pure rules shared by every
 * tree (core, weapons, runes...). A tree is data only: branches of tiered
 * nodes with costs, parent requirements and per-level stat effects. Progress
 * lives in a {@code TreeMap<nodeId, level>} inside {@link RunState}, so one
 * screen and one rule set serve every tree; the trees themselves only supply
 * their {@link Def} (see {@link CoreTree}, {@link WeaponTree}).
 *
 * <p>Prices: the bulk of every regular node is paid with elemental orbs of the
 * hero's OWN element ({@link RunState#elementId} and {@link Node#costOwn});
 * thematically fitting nodes also ask for a small amount of one other element
 * ({@link Node#costExtra}, fixed elements in {@link #ELEMENTS} order: fire,
 * water, earth, air). Branch capstones / sockets cost an orb of power. Orbs
 * can be invested at any time; the trees are not gated behind teachers.
 */
public final class TreeDef {
    public static final int RESULT_OK = 0;
    /** The parent node is not developed enough yet. */
    public static final int RESULT_LOCKED = 1;
    public static final int RESULT_MAXED = 2;
    public static final int RESULT_NO_ORBS = 3;

    /** Pseudo node id of the free root of every tree. */
    public static final String ROOT = "root";

    /** Element ids in data.elements order: the index is the orb kind (4 = orb of power in cost rows). */
    public static final String[] ELEMENTS = {"fire", "water", "earth", "air"};
    public static final int POWER_SLOT = 4;

    public static final class Node {
        public final String id;
        public final int branch;
        /** 1..4: position in its branch (the root sits at tier 0). */
        public final int tier;
        /** Parent node id ({@link #ROOT} for tier 1). */
        public final String parent;
        /** Required level of the parent node to unlock this one (0 = none). */
        public final int parentLevel;
        public final String nameKey;
        public final String descKey;
        public final int maxLevel;
        /** Elemental orbs of the hero's own element per level (the bulk of every price). */
        public final int costOwn;
        /** Extra orbs of specific other elements per level, fixed {fire, water, earth, air} counts. */
        public final int[] costExtra;
        /** Orbs of power per level (branch capstones / sockets). */
        public final int costPower;
        /** Stats granted per level (may be empty for sockets). */
        public final String[] stats;
        public final float[] perLevel;
        /** Sigil socket: max level 1, holds one forged sigil once opened. */
        public final boolean socket;
        /** Icon id for the tree screen icons. */
        public final String icon;

        public Node(String id, int branch, int tier, String parent, int parentLevel, String nameKey, String descKey,
                    int maxLevel, int costOwn, int[] costExtra, int costPower, String[] stats, float[] perLevel,
                    boolean socket, String icon) {
            this.id = id;
            this.branch = branch;
            this.tier = tier;
            this.parent = parent;
            this.parentLevel = parentLevel;
            this.nameKey = nameKey;
            this.descKey = descKey;
            this.maxLevel = maxLevel;
            this.costOwn = costOwn;
            this.costExtra = costExtra == null ? new int[4] : costExtra.clone();
            this.costPower = costPower;
            this.stats = stats;
            this.perLevel = perLevel;
            this.socket = socket;
            this.icon = icon;
        }

        /** True when the node also asks for orbs of other elements on top of the hero's own element. */
        public boolean hasExtraCost() {
            for (int v : costExtra) if (v > 0) return true;
            return false;
        }
    }

    /** Static content of one tree. */
    public static final class Def {
        public final String id;
        public final String titleKey;
        public final String summaryKey;
        public final String summaryHintKey;
        public final String tabKey;
        public final String rootNameKey;
        public final String rootDescKey;
        public final String rootIcon;
        public final String[] branchNameKeys;
        /** Hex colours of the branches (same palette family as the rest of the UI, no blue). */
        public final String[] branchColors;
        public final Node[] nodes;
        /**
         * Stats shown in the tree's "totals" sheet, in display order (summed from the node
         * levels). Null for trees whose sheet is built from {@link PlayerMods} (the core).
         */
        public final String[] sheetStatIds;

        public Def(String id, String tabKey, String titleKey, String summaryKey, String summaryHintKey,
                   String rootNameKey, String rootDescKey, String rootIcon,
                   String[] branchNameKeys, String[] branchColors, Node[] nodes, String[] sheetStatIds) {
            this.id = id;
            this.tabKey = tabKey;
            this.titleKey = titleKey;
            this.summaryKey = summaryKey;
            this.summaryHintKey = summaryHintKey;
            this.rootNameKey = rootNameKey;
            this.rootDescKey = rootDescKey;
            this.rootIcon = rootIcon;
            this.branchNameKeys = branchNameKeys;
            this.branchColors = branchColors;
            this.nodes = nodes;
            this.sheetStatIds = sheetStatIds;
        }

        public Node node(String nodeId) {
            if (nodeId == null) return null;
            for (Node n : nodes) if (n.id.equals(nodeId)) return n;
            return null;
        }

        public Node[] branch(int branch) {
            Node[] out = new Node[4];
            int k = 0;
            for (Node n : nodes) if (n.branch == branch && k < out.length) out[k++] = n;
            return out;
        }
    }

    private TreeDef() {
    }

    // =========================================================================
    // Rules shared by every tree
    // =========================================================================

    public static int level(TreeMap<String, Integer> levels, String nodeId) {
        if (levels == null || nodeId == null) return 0;
        Integer v = levels.get(nodeId);
        return v == null ? 0 : Math.max(0, v);
    }

    /** True when the parent requirement of the node is met (tier 1 nodes are always open). */
    public static boolean unlocked(TreeMap<String, Integer> levels, Node n) {
        if (n == null) return false;
        if (ROOT.equals(n.parent) || n.parentLevel <= 0) return true;
        return level(levels, n.parent) >= n.parentLevel;
    }

    /** Index (0..3) of the hero's own element in {@link #ELEMENTS} order. */
    public static int ownIndex(RunState run) {
        String id = run == null ? null : run.elementId;
        for (int i = 0; i < ELEMENTS.length; i++) if (ELEMENTS[i].equals(id)) return i;
        return 0;
    }

    /**
     * Elemental price of one level as {fire, water, earth, air} counts: the hero's own
     * element gets {@link Node#costOwn}, the fixed {@link Node#costExtra} counts are added
     * on top (if the own element is one of them, the counts simply add up).
     */
    public static int[] costVector(RunState run, Node n) {
        int[] v = new int[4];
        if (n == null) return v;
        int own = ownIndex(run);
        for (int i = 0; i < 4; i++) {
            v[i] = (i == own ? n.costOwn : 0) + (i < n.costExtra.length ? Math.max(0, n.costExtra[i]) : 0);
        }
        return v;
    }

    /** Total elemental orbs (all elements together) of one level. */
    public static int totalElementCost(RunState run, Node n) {
        int sum = 0;
        for (int v : costVector(run, n)) sum += v;
        return sum;
    }

    /** True when every element of {@link #costVector} and the power orbs are in stock. */
    public static boolean affordable(RunState run, Node n) {
        if (run == null || n == null) return false;
        int[] v = costVector(run, n);
        for (int i = 0; i < 4; i++) {
            if (orbCount(run, i) < v[i]) return false;
        }
        return run.powerOrbs >= n.costPower;
    }

    private static int orbCount(RunState run, int i) {
        return run.elementOrbs != null && i < run.elementOrbs.length ? Math.max(0, run.elementOrbs[i]) : 0;
    }

    public static int canBuy(RunState run, TreeMap<String, Integer> levels, Node n) {
        if (n == null) return RESULT_LOCKED;
        if (level(levels, n.id) >= n.maxLevel) return RESULT_MAXED;
        if (!unlocked(levels, n)) return RESULT_LOCKED;
        if (!affordable(run, n)) return RESULT_NO_ORBS;
        return RESULT_OK;
    }

    /** Buys one level of the node (spends the exact element/power price immediately). Returns a RESULT_* code. */
    public static int buy(RunState run, TreeMap<String, Integer> levels, Node n) {
        int res = canBuy(run, levels, n);
        if (res != RESULT_OK) return res;
        int[] v = costVector(run, n);
        for (int i = 0; i < 4; i++) run.elementOrbs[i] -= v[i];
        run.powerOrbs -= n.costPower;
        levels.put(n.id, level(levels, n.id) + 1);
        return RESULT_OK;
    }

    /** Sums the stat effects of all bought levels for a tree definition (sheet order kept). */
    public static Map<String, Float> totals(Def def, TreeMap<String, Integer> levels) {
        Map<String, Float> out = new java.util.LinkedHashMap<>();
        if (def == null) return out;
        if (def.sheetStatIds != null) for (String s : def.sheetStatIds) out.put(s, 0f);
        for (Node n : def.nodes) {
            if (n.stats.length == 0) continue;
            int lvl = level(levels, n.id);
            if (lvl <= 0) continue;
            for (int i = 0; i < n.stats.length; i++) {
                String s = n.stats[i];
                Float cur = out.get(s);
                out.put(s, (cur == null ? 0f : cur) + n.perLevel[i] * lvl);
            }
        }
        return out;
    }

    /**
     * Orbs invested into a tree per kind, in {@link #ELEMENTS} order plus power at
     * {@link #POWER_SLOT}: {fire, water, earth, air, power}. Used for the refund preview and the reset,
     * so a reset returns exactly the orbs that were paid.
     */
    public static int[] spent(Def def, TreeMap<String, Integer> levels, RunState run) {
        int[] out = new int[5];
        if (def == null) return out;
        for (Node n : def.nodes) {
            int lvl = level(levels, n.id);
            if (lvl <= 0) continue;
            int[] v = costVector(run, n);
            for (int i = 0; i < 4; i++) out[i] += v[i] * lvl;
            out[POWER_SLOT] += n.costPower * lvl;
        }
        return out;
    }

    /** Sum of all elemental orbs in a {@link #spent} vector (power excluded). */
    public static int elementalTotal(int[] spent) {
        int sum = 0;
        for (int i = 0; i < 4 && i < spent.length; i++) sum += spent[i];
        return sum;
    }

    /** Sum of all orbs in a {@link #spent} vector (elemental + power). */
    public static int total(int[] spent) {
        int sum = 0;
        for (int v : spent) sum += v;
        return sum;
    }

    /** True when any of the three progression trees has a node the hero can buy right now. */
    public static boolean anyTreeAffordable(RunState run) {
        if (run == null) return false;
        return anyAffordable(run, CoreTree.DEF, run.coreLevels)
                || anyAffordable(run, WeaponTree.DEF, run.weaponLevels)
                || anyAffordable(run, RuneTree.DEF, run.runeLevels);
    }

    private static boolean anyAffordable(RunState run, Def def, TreeMap<String, Integer> levels) {
        if (def == null || levels == null) return false;
        for (Node n : def.nodes) if (canBuy(run, levels, n) == RESULT_OK) return true;
        return false;
    }

    /** Removes unknown nodes, non-positive and over-max levels from a loaded save. */
    public static void normalize(TreeMap<String, Integer> levels, Def def) {
        if (levels == null || def == null) return;
        java.util.Iterator<Map.Entry<String, Integer>> it = levels.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Integer> e = it.next();
            Node n = def.node(e.getKey());
            int v = e.getValue() == null ? 0 : e.getValue();
            if (n == null || v <= 0) {
                it.remove();
            } else if (v > n.maxLevel) {
                e.setValue(n.maxLevel);
            }
        }
    }
}
