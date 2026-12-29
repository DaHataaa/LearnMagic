package com.learnmagic.gameplay;

import com.learnmagic.core.RunState;

/**
 * Aggregated modifiers of the Rune Tree for the current run. Recomputed from
 * {@link RunState#runeLevels} when the combat world (or the training dummy)
 * restarts. Multipliers are clamped so no combination turns extreme.
 */
public final class RuneMods {
    /** Flight speed of the lance rune (+%). */
    public float lanceSpeedPct;
    /** Damage of the lance rune (+%). */
    public float lanceDmgPct;
    /** Flight distance (lifetime) of the lance rune (+%). */
    public float lanceLifePct;
    /** Lance rune throws two extra lances in a fan (55% damage). */
    public boolean tripleLance;
    /** Radius of the ring rune (+%). */
    public float novaRadiusPct;
    /** Damage of the ring rune (+%). */
    public float novaDmgPct;
    /** Knockback of the ring rune (+%). */
    public float novaKnockPct;
    /** Ring rune deals +20% damage and repeats as a second ring at 50%. */
    public boolean secondNova;
    /** Radius of the ultimate wave runes (+%). */
    public float waveRadiusPct;
    /** Damage of the ultimate wave runes (+%). */
    public float waveDmgPct;
    /** Knockback of the ultimate wave runes (+%). */
    public float waveKnockPct;
    /** The wave rolls over the field a second time at 60% damage. */
    public boolean waveEcho;
    /** Extra trace time of every rune (+%). */
    public float traceTimePct;
    /** Success threshold reduction in percentage points (3 = -0.03). */
    public float easePts;
    /** Extra slowdown while tracing a rune, in percentage points (6 = 0.06 slower). */
    public float focusPts;
    /** Any successful rune gets the maximum power and +15% on top. */
    public boolean perfect;

    public RuneMods() {
    }

    public static RuneMods compute(RunState run) {
        RuneMods m = new RuneMods();
        if (run == null) return m;
        for (TreeDef.Node n : RuneTree.all()) {
            if (n.stats.length == 0) continue;
            int lvl = TreeDef.level(run.runeLevels, n.id);
            if (lvl <= 0) continue;
            for (int i = 0; i < n.stats.length; i++) m.add(n.stats[i], n.perLevel[i] * lvl);
        }
        return m;
    }

    private void add(String statId, float v) {
        switch (statId) {
            case RuneTree.ST_LANCE_SPEED: lanceSpeedPct += v; break;
            case RuneTree.ST_LANCE_DMG: lanceDmgPct += v; break;
            case RuneTree.ST_LANCE_LIFE: lanceLifePct += v; break;
            case RuneTree.ST_TRIPLE_LANCE: tripleLance = tripleLance || v > 0f; break;
            case RuneTree.ST_NOVA_RADIUS: novaRadiusPct += v; break;
            case RuneTree.ST_NOVA_DMG: novaDmgPct += v; break;
            case RuneTree.ST_NOVA_KNOCK: novaKnockPct += v; break;
            case RuneTree.ST_SECOND_NOVA: secondNova = secondNova || v > 0f; break;
            case RuneTree.ST_WAVE_RADIUS: waveRadiusPct += v; break;
            case RuneTree.ST_WAVE_DMG: waveDmgPct += v; break;
            case RuneTree.ST_WAVE_KNOCK: waveKnockPct += v; break;
            case RuneTree.ST_WAVE_ECHO: waveEcho = waveEcho || v > 0f; break;
            case RuneTree.ST_TRACE_TIME: traceTimePct += v; break;
            case RuneTree.ST_EASE: easePts += v; break;
            case RuneTree.ST_FOCUS: focusPts += v; break;
            case RuneTree.ST_PERFECT: perfect = perfect || v > 0f; break;
            default: break;
        }
    }

    /** Current total of one rune stat (for the tree panel totals and deltas). */
    public float total(String statId) {
        switch (statId) {
            case RuneTree.ST_LANCE_SPEED: return lanceSpeedPct;
            case RuneTree.ST_LANCE_DMG: return lanceDmgPct;
            case RuneTree.ST_LANCE_LIFE: return lanceLifePct;
            case RuneTree.ST_TRIPLE_LANCE: return tripleLance ? 1f : 0f;
            case RuneTree.ST_NOVA_RADIUS: return novaRadiusPct;
            case RuneTree.ST_NOVA_DMG: return novaDmgPct;
            case RuneTree.ST_NOVA_KNOCK: return novaKnockPct;
            case RuneTree.ST_SECOND_NOVA: return secondNova ? 1f : 0f;
            case RuneTree.ST_WAVE_RADIUS: return waveRadiusPct;
            case RuneTree.ST_WAVE_DMG: return waveDmgPct;
            case RuneTree.ST_WAVE_KNOCK: return waveKnockPct;
            case RuneTree.ST_WAVE_ECHO: return waveEcho ? 1f : 0f;
            case RuneTree.ST_TRACE_TIME: return traceTimePct;
            case RuneTree.ST_EASE: return easePts;
            case RuneTree.ST_FOCUS: return focusPts;
            case RuneTree.ST_PERFECT: return perfect ? 1f : 0f;
            default: return 0f;
        }
    }

    // ---- values used by the combat world ---------------------------------------------

    public float lanceSpeedMul() {
        return Math.max(0.35f, 1f + lanceSpeedPct / 100f);
    }

    public float lanceDmgMul() {
        return Math.max(0.2f, 1f + lanceDmgPct / 100f);
    }

    public float lanceLifeMul() {
        return Math.max(0.35f, 1f + lanceLifePct / 100f);
    }

    public float novaRadiusMul() {
        return Math.max(0.3f, 1f + novaRadiusPct / 100f);
    }

    public float novaDmgMul() {
        return Math.max(0.2f, 1f + novaDmgPct / 100f);
    }

    public float novaKnockMul() {
        return Math.max(0.2f, 1f + novaKnockPct / 100f);
    }

    public float waveRadiusMul() {
        return Math.max(0.3f, 1f + waveRadiusPct / 100f);
    }

    public float waveDmgMul() {
        return Math.max(0.2f, 1f + waveDmgPct / 100f);
    }

    public float waveKnockMul() {
        return Math.max(0.2f, 1f + waveKnockPct / 100f);
    }

    public float traceTimeMul() {
        return Math.max(0.5f, 1f + traceTimePct / 100f);
    }

    /** Success threshold (0..1) after the "steady hand" reduction; never below 0.3. */
    public float threshold(float base) {
        return Math.max(0.3f, base - Math.max(0f, easePts) / 100f);
    }

    /** World time scale while tracing a rune: 0.5 by default, slower with "focus". */
    public float traceSlow() {
        return Math.max(0.25f, 0.5f - Math.max(0f, focusPts) / 100f);
    }

    /** Power of a successful rune: "perfect stroke" forces the maximum 1.15 and adds 15%. */
    public float runePower(float evaluatedPower) {
        if (!perfect) return evaluatedPower;
        return Math.max(evaluatedPower, 1.15f) * 1.15f;
    }
}
