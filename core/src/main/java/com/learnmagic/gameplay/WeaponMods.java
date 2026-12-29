package com.learnmagic.gameplay;

import com.learnmagic.core.RunState;

/**
 * Aggregated modifiers of the Weapon Tree (plus the equipped weapon's and armour's weapon
 * stats) for the current run. Recomputed from {@link RunState} when the combat world or the
 * training dummy restarts. All percentage multipliers are clamped so no combination can turn
 * into a zero / negative value.
 */
public final class WeaponMods {
    /** Projectile flight speed (+%). */
    public float projSpeedPct;
    /** Extra enemies a projectile passes through (flat). */
    public int pierce;
    /** Radius of the impact explosion of charged projectiles (+%). */
    public float explRadiusPct;
    /** Quick projectile casts also throw a lighter second bolt. */
    public boolean secondBolt;
    /** Blast spell radius (+%). */
    public float blastRadiusPct;
    /** Blast spell cast range (+%). */
    public float blastRangePct;
    /** Knockback of player projectiles, blasts and explosions (+%). */
    public float knockbackPct;
    /** Charged blasts detonate a second time shortly after the first hit. */
    public boolean secondBlast;
    /** Quick cast damage (+%). */
    public float quickDmgPct;
    /** Charged cast damage (+%). */
    public float chargedDmgPct;
    /** Spell cost discount (+% = cheaper casts); added to {@link PlayerMods#manaCostPct}. */
    public float manaCostPct;
    /** Dash mastery: cooldown -30% and distance +15% per 30 points. */
    public float dashPts;

    public WeaponMods() {
    }

    /** Weapon Tree nodes only (what the tree sheet shows). */
    public static WeaponMods compute(RunState run) {
        WeaponMods m = new WeaponMods();
        if (run == null) return m;
        for (TreeDef.Node n : WeaponTree.all()) {
            if (n.stats.length == 0) continue;
            int lvl = TreeDef.level(run.weaponLevels, n.id);
            if (lvl <= 0) continue;
            for (int i = 0; i < n.stats.length; i++) m.add(n.stats[i], n.perLevel[i] * lvl);
        }
        return m;
    }

    void add(String statId, float v) {
        switch (statId) {
            case WeaponTree.ST_PROJ_SPEED: projSpeedPct += v; break;
            case WeaponTree.ST_PIERCE: pierce += Math.round(v); break;
            case WeaponTree.ST_EXPL_RADIUS: explRadiusPct += v; break;
            case WeaponTree.ST_SECOND_BOLT: secondBolt = secondBolt || v > 0f; break;
            case WeaponTree.ST_BLAST_RADIUS: blastRadiusPct += v; break;
            case WeaponTree.ST_BLAST_RANGE: blastRangePct += v; break;
            case WeaponTree.ST_KNOCKBACK: knockbackPct += v; break;
            case WeaponTree.ST_SECOND_BLAST: secondBlast = secondBlast || v > 0f; break;
            case WeaponTree.ST_QUICK_DMG: quickDmgPct += v; break;
            case WeaponTree.ST_CHARGED_DMG: chargedDmgPct += v; break;
            case WeaponTree.ST_CAST_ECO: manaCostPct += v; break;
            case WeaponTree.ST_DASH: dashPts += v; break;
            default: break;
        }
    }

    /** Current total of one weapon stat (for the tree panel totals and deltas). */
    public float total(String statId) {
        switch (statId) {
            case WeaponTree.ST_PROJ_SPEED: return projSpeedPct;
            case WeaponTree.ST_PIERCE: return pierce;
            case WeaponTree.ST_EXPL_RADIUS: return explRadiusPct;
            case WeaponTree.ST_SECOND_BOLT: return secondBolt ? 1f : 0f;
            case WeaponTree.ST_BLAST_RADIUS: return blastRadiusPct;
            case WeaponTree.ST_BLAST_RANGE: return blastRangePct;
            case WeaponTree.ST_KNOCKBACK: return knockbackPct;
            case WeaponTree.ST_SECOND_BLAST: return secondBlast ? 1f : 0f;
            case WeaponTree.ST_QUICK_DMG: return quickDmgPct;
            case WeaponTree.ST_CHARGED_DMG: return chargedDmgPct;
            case WeaponTree.ST_CAST_ECO: return manaCostPct;
            case WeaponTree.ST_DASH: return dashPts;
            default: return 0f;
        }
    }

    // ---- multipliers used by the combat world and the training dummy ----------------

    public float projSpeedMul() {
        return Math.max(0.35f, 1f + projSpeedPct / 100f);
    }

    public float explRadiusMul() {
        return Math.max(0.3f, 1f + explRadiusPct / 100f);
    }

    public float blastRadiusMul() {
        return Math.max(0.3f, 1f + blastRadiusPct / 100f);
    }

    public float blastRangeMul() {
        return Math.max(0.3f, 1f + blastRangePct / 100f);
    }

    public float knockbackMul() {
        return Math.max(0.2f, 1f + knockbackPct / 100f);
    }

    public float quickDmgMul() {
        return Math.max(0.2f, 1f + quickDmgPct / 100f);
    }

    public float chargedDmgMul() {
        return Math.max(0.2f, 1f + chargedDmgPct / 100f);
    }

    /** Spell cost multiplier of the weapon tree alone (thrift); the combined value is PlayerMods.manaCostMul(). */
    public float manaCostMul() {
        return Math.max(0.35f, 1f - manaCostPct / 100f);
    }

    public float dashCooldownMul() {
        return Math.max(0.25f, 1f - 0.01f * dashPts);
    }

    public float dashDistanceMul() {
        return Math.max(0.5f, 1f + 0.005f * dashPts);
    }
}
