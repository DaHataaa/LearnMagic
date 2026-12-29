package com.learnmagic.gameplay;

import com.learnmagic.core.RunState;

/**
 * Orb crafting ("Плавильня орбов" / Orb Crucible in Bran's forge): the ONLY place where orbs
 * are turned into other orbs — never "on the hands" from the HUD or an inventory screen.
 * Two recipes:
 *
 *  - orb of power (the LIGHT kind, a radiant pale-gold pearl):
 *      1 fire + 1 water + 1 earth + 1 air  ->  1 orb of power;
 *  - dark orb (the CORRUPTED kind, meant for dark magic):
 *      10 orbs of power  ->  1 dark orb.
 *
 * In the world dark orbs drop only in dark locations — the drop rule lives in
 * {@link #dropsInZone(String, boolean)} and is enforced by the clearing's spawner; anywhere
 * else the only way to get them is the crucible. Balance is intentionally rough for now.
 */
public final class OrbCrafting {
    /** Orb kind ids for the two special orbs (elemental kinds are the four element ids). */
    public static final String POWER = "power";
    public static final String DARK = "dark";

    public static final int RESULT_OK = 0;
    public static final int RESULT_MISSING = 1;

    /** Orbs of EACH element (fire, water, earth, air) needed for one orb of power. */
    public static final int POWER_EACH = 1;
    public static final int POWER_OUT = 1;
    /** Orbs of power needed for one dark orb. */
    public static final int DARK_POWER_COST = 10;
    public static final int DARK_OUT = 1;

    /** UI colours: the orb of power is light (pale gold / white), the dark orb is corrupted violet-magenta. */
    public static final String POWER_HEX = "#ffe7a6";
    public static final String POWER_RIM_HEX = "#c29a52";
    public static final String DARK_HEX = "#a03cd0";
    public static final String DARK_CORE_HEX = "#ff5a8a";
    public static final String DARK_RIM_HEX = "#2a1238";

    private OrbCrafting() {
    }

    /** How many orbs of power can be fused right now (limited by the scarcest element). */
    public static int maxPowerCrafts(RunState run) {
        if (run == null || run.elementOrbs == null || run.elementOrbs.length < 4) return 0;
        int m = Integer.MAX_VALUE;
        for (int i = 0; i < 4; i++) m = Math.min(m, Math.max(0, run.elementOrbs[i]));
        return m / POWER_EACH;
    }

    /** How many dark orbs can be tempered right now (10 orbs of power each). */
    public static int maxDarkCrafts(RunState run) {
        if (run == null) return 0;
        return Math.max(0, run.powerOrbs) / DARK_POWER_COST;
    }

    /**
     * Fuses ONE orb of power: spends {@link #POWER_EACH} orb of every element and adds
     * {@link #POWER_OUT} orb of power. Atomic: returns {@link #RESULT_MISSING} and changes
     * nothing when at least one element is short.
     */
    public static int craftPower(RunState run) {
        if (maxPowerCrafts(run) < 1) return RESULT_MISSING;
        for (int i = 0; i < 4; i++) run.elementOrbs[i] -= POWER_EACH;
        run.powerOrbs += POWER_OUT;
        return RESULT_OK;
    }

    /**
     * Tempers ONE dark orb: spends {@link #DARK_POWER_COST} orbs of power and adds
     * {@link #DARK_OUT} dark orb. Atomic, returns {@link #RESULT_MISSING} when short.
     */
    public static int craftDark(RunState run) {
        if (maxDarkCrafts(run) < 1) return RESULT_MISSING;
        run.powerOrbs -= DARK_POWER_COST;
        run.darkOrbs += DARK_OUT;
        return RESULT_OK;
    }

    /** Fuses as many orbs of power as possible in one go; returns how many were crafted. */
    public static int craftAllPower(RunState run) {
        int n = 0;
        while (craftPower(run) == RESULT_OK) n++;
        return n;
    }

    /** Tempers as many dark orbs as possible in one go; returns how many were crafted. */
    public static int craftAllDark(RunState run) {
        int n = 0;
        while (craftDark(run) == RESULT_OK) n++;
        return n;
    }

    /**
     * Loot rule: a dark orb only ever drops in a dark location; every other orb kind may drop
     * anywhere the loot tables allow it. The clearing's spawner refuses any drop for which
     * this returns false.
     */
    public static boolean dropsInZone(String kind, boolean darkZone) {
        return !DARK.equals(kind) || darkZone;
    }

    /** True when the kind is one of the two crafted special orbs (power / dark). */
    public static boolean isSpecial(String kind) {
        return POWER.equals(kind) || DARK.equals(kind);
    }
}
