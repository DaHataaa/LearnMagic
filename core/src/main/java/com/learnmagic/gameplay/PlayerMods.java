package com.learnmagic.gameplay;

import com.learnmagic.core.RunState;

/**
 * Aggregated build modifiers for the current run: the Core Tree plus the sigils placed into
 * its sockets, the Weapon and Rune trees, and the equipped gear (weapon and the four armour
 * pieces). Pure data, recomputed from {@link RunState} whenever the combat world (or the
 * training dummy) is (re)started, so saves and the hero window always agree.
 *
 * <p>Percentage stats: positive cost-reduction means cheaper spells; flaws from cracked
 * sigils can push a percentage below zero (the multipliers clamp the extreme cases so
 * nothing breaks or turns into a free/negative cost).
 */
public final class PlayerMods {
    /** Positive = the hero takes less damage from enemies (armour effects). */
    public static final String ST_GUARD = "guard";
    /** Positive = the hero moves faster (armour effects). */
    public static final String ST_PACE = "pace";
    /** Stat ids shown in the "Оснастка" totals (everything that can be changed by trees or gear). */
    public static final String[] GEAR_STAT_IDS = {ST_GUARD, ST_PACE};

    public float damagePct;
    public float radiusPct;
    public float castSpeedPct;
    /** Positive = cheaper spells. */
    public float manaCostPct;
    public float burnPct;
    public float maxHp;
    public float maxMana;
    public float manaRegenPct;
    public float guardPct;
    public float pacePct;
    /** Weapon Tree modifiers (projectiles, blasts, casts, dash incl. gear bonuses). */
    public WeaponMods weapon = new WeaponMods();
    /** Rune Tree modifiers (lance / nova / wave combat runes, tracing). */
    public RuneMods runes = new RuneMods();

    public PlayerMods() {
    }

    public static PlayerMods compute(RunState run) {
        PlayerMods m = new PlayerMods();
        if (run == null) return m;
        m.weapon = WeaponMods.compute(run);
        m.runes = RuneMods.compute(run);
        // equipped gear: the weapon and the four armour slots
        addItem(m, Items.equippedWeapon(run));
        for (int slot = 0; slot < Items.ARMOR_SLOTS; slot++) addItem(m, Items.equippedArmor(run, slot));
        // core tree nodes
        for (TreeDef.Node n : CoreTree.all()) {
            if (n.socket || n.stats.length == 0) continue;
            int lvl = CoreTree.level(run, n.id);
            if (lvl <= 0) continue;
            for (int i = 0; i < n.stats.length; i++) m.add(n.stats[i], n.perLevel[i] * lvl);
        }
        // socketed sigils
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
        // the weapon tree's "thrift" stat is a spell-cost discount, so it joins the core mana cost
        m.manaCostPct += m.weapon.manaCostPct;
        return m;
    }

    private static void addItem(PlayerMods m, String id) {
        Items.Def d = Items.byId(id);
        if (d == null) return;
        for (int i = 0; i < d.stats.length && i < d.values.length; i++) m.add(d.stats[i], d.values[i]);
    }

    private void add(String statId, float value) {
        if (WeaponTree.statIndex(statId) >= 0) {
            weapon.add(statId, value);
            return;
        }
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
            case ST_GUARD:
                guardPct += value;
                break;
            case ST_PACE:
                pacePct += value;
                break;
            default:
                break;
        }
    }

    /** Current total of one stat id (for the hero window deltas and totals). */
    public float total(String statId) {
        if (WeaponTree.statIndex(statId) >= 0) return weapon.total(statId);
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
            case ST_GUARD:
                return guardPct;
            case ST_PACE:
                return pacePct;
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

    /** Incoming damage multiplier: "guard" reduces what enemies deal to the hero. */
    public float damageTakenMul() {
        return Math.max(0.4f, Math.min(1.6f, 1f - guardPct / 100f));
    }

    /** Movement speed multiplier: "pace" makes the hero walk faster. */
    public float moveSpeedMul() {
        return Math.max(0.5f, Math.min(1.6f, 1f + pacePct / 100f));
    }

    /** Scales the duration of burn applications only (other effects stay untouched). */
    public float effectDuration(String effectId, float duration) {
        return "burn".equals(effectId) ? duration * burnDurationMul() : duration;
    }
}
