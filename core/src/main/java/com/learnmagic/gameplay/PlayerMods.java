package com.learnmagic.gameplay;

import com.learnmagic.core.RunState;

/**
 * Aggregated build modifiers for the current run: everything bought in the
 * Core Tree plus the stats of the sigils placed into its sockets. Pure data,
 * recomputed from {@link RunState} whenever the combat world (or the training
 * dummy) is (re)started, so saves and the tree screen always agree.
 *
 * Percentage stats: positive cost-reduction means cheaper spells; flaws from
 * cracked sigils can push a percentage below zero (the multipliers clamp the
 * extreme cases so nothing breaks or turns into a free/negative cost).
 */
public final class PlayerMods {
    public float damagePct;
    public float radiusPct;
    public float castSpeedPct;
    /** Positive = cheaper spells. */
    public float manaCostPct;
    public float burnPct;
    public float maxHp;
    public float maxMana;
    public float manaRegenPct;
    /** Weapon Tree modifiers (projectiles, blasts, casts, dash). */
    public WeaponMods weapon = new WeaponMods();
    /** Rune Tree modifiers (lance / nova combat runes, tracing). */
    public RuneMods runes = new RuneMods();

    public PlayerMods() {
    }

    public static PlayerMods compute(RunState run) {
        PlayerMods m = new PlayerMods();
        if (run == null) return m;
        m.weapon = WeaponMods.compute(run);
        m.runes = RuneMods.compute(run);
        for (TreeDef.Node n : CoreTree.all()) {
            if (n.socket || n.stats.length == 0) continue;
            int lvl = CoreTree.level(run, n.id);
            if (lvl <= 0) continue;
            for (int i = 0; i < n.stats.length; i++) m.add(n.stats[i], n.perLevel[i] * lvl);
        }
        for (TreeDef.Node n : CoreTree.all()) {
            if (!n.socket || CoreTree.level(run, n.id) < 1) continue;
            SigilData s = CoreTree.socketed(run, n.id);
            if (s == null) continue;
            m.add(CoreTree.ST_DAMAGE, s.stat(SigilForms.STAT_DAMAGE));
            m.add(CoreTree.ST_RADIUS, s.stat(SigilForms.STAT_RADIUS));
            m.add(CoreTree.ST_CAST, s.stat(SigilForms.STAT_CAST));
            m.add(CoreTree.ST_MANA, s.stat(SigilForms.STAT_MANA));
            m.add(CoreTree.ST_BURN, s.stat(SigilForms.STAT_BURN));
        }
        return m;
    }

    private void add(String statId, float value) {
        switch (statId) {
            case CoreTree.ST_DAMAGE:
                damagePct += value;
                break;
            case CoreTree.ST_RADIUS:
                radiusPct += value;
                break;
            case CoreTree.ST_CAST:
                castSpeedPct += value;
                break;
            case CoreTree.ST_MANA:
                manaCostPct += value;
                break;
            case CoreTree.ST_BURN:
                burnPct += value;
                break;
            case CoreTree.ST_MAX_HP:
                maxHp += value;
                break;
            case CoreTree.ST_MAX_MANA:
                maxMana += value;
                break;
            case CoreTree.ST_REGEN:
                manaRegenPct += value;
                break;
            default:
                break;
        }
    }

    /** Current total of one stat id (for the tree panel deltas and the totals sheet). */
    public float total(String statId) {
        switch (statId) {
            case CoreTree.ST_DAMAGE:
                return damagePct;
            case CoreTree.ST_RADIUS:
                return radiusPct;
            case CoreTree.ST_CAST:
                return castSpeedPct;
            case CoreTree.ST_MANA:
                return manaCostPct;
            case CoreTree.ST_BURN:
                return burnPct;
            case CoreTree.ST_MAX_HP:
                return maxHp;
            case CoreTree.ST_MAX_MANA:
                return maxMana;
            case CoreTree.ST_REGEN:
                return manaRegenPct;
            default:
                return 0f;
        }
    }

    // ---- multipliers used by the combat world and the training dummy ----------------

    public float damageMul() {
        return Math.max(0.2f, 1f + damagePct / 100f);
    }

    public float radiusMul() {
        return Math.max(0.35f, 1f + radiusPct / 100f);
    }

    public float castSpeedMul() {
        return Math.max(0.4f, 1f + castSpeedPct / 100f);
    }

    public float manaCostMul() {
        return Math.max(0.35f, 1f - manaCostPct / 100f);
    }

    public float burnDurationMul() {
        return Math.max(0.25f, 1f + burnPct / 100f);
    }

    public float manaRegenMul() {
        return Math.max(0.2f, 1f + manaRegenPct / 100f);
    }

    /** Scales the duration of burn applications only (other effects stay untouched). */
    public float effectDuration(String effectId, float duration) {
        return "burn".equals(effectId) ? duration * burnDurationMul() : duration;
    }
}
