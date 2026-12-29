package com.learnmagic.gameplay;

import com.learnmagic.core.RunState;
import com.learnmagic.data.GameData;
import com.learnmagic.data.RuneDef;
import com.learnmagic.data.SpellDef;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/**
 * Battle loadout: which learned spells go into slots 1-2 and which learned runes into
 * slots 3-4. Knowledge (spells and runes) is taught by mentors and is never bought with
 * orbs; the progression trees only take orbs and can be developed at any time. Today
 * every entry of data/spells.json and data/runes.json is known; future teachers only
 * need to add ids here. The chosen order lives in the run save
 * ({@link RunState#spellSlots} / {@link RunState#runeSlots}); slots that are empty,
 * unknown or duplicated are repaired from the known lists in data order, so old saves
 * keep working without a migration.
 */
public final class Loadout {
    public static final int SPELL_SLOTS = 2;
    public static final int RUNE_SLOTS = 2;

    private Loadout() {
    }

    /** Learned spells in data order. */
    public static ArrayList<String> knownSpells(GameData data) {
        ArrayList<String> out = new ArrayList<>();
        if (data != null) {
            for (SpellDef s : data.spells) {
                if (s != null && s.id != null && !out.contains(s.id)) out.add(s.id);
            }
        }
        return out;
    }

    /** Learned runes in data order. */
    public static ArrayList<String> knownRunes(GameData data) {
        ArrayList<String> out = new ArrayList<>();
        if (data != null) {
            for (RuneDef r : data.runes) {
                if (r != null && r.id != null && !out.contains(r.id)) out.add(r.id);
            }
        }
        return out;
    }

    /** Spell id per spell slot (index 0 = slot 1), repaired against the learned list; null = empty slot. */
    public static String[] spellIds(RunState run, GameData data) {
        return resolve(run == null ? null : run.spellSlots, knownSpells(data), SPELL_SLOTS);
    }

    /** Rune id per rune slot (index 0 = slot 3), repaired against the learned list; null = empty slot. */
    public static String[] runeIds(RunState run, GameData data) {
        return resolve(run == null ? null : run.runeSlots, knownRunes(data), RUNE_SLOTS);
    }

    /**
     * Resolves {@code slots} slots: saved picks that are known and not repeated stay where they
     * were, the remaining slots are filled with the still unused known ids in data order.
     */
    public static String[] resolve(List<String> saved, List<String> known, int slots) {
        String[] out = new String[Math.max(0, slots)];
        HashSet<String> used = new HashSet<>();
        if (saved != null) {
            for (int i = 0; i < out.length && i < saved.size(); i++) {
                String id = saved.get(i);
                if (id != null && known.contains(id) && used.add(id)) out[i] = id;
            }
        }
        int k = 0;
        for (int i = 0; i < out.length; i++) {
            if (out[i] != null) continue;
            while (k < known.size() && used.contains(known.get(k))) k++;
            if (k < known.size()) {
                out[i] = known.get(k);
                used.add(known.get(k));
                k++;
            }
        }
        return out;
    }

    /** Slot index (0-based) of the id in a resolved slot array, or -1. */
    public static int slotOf(String[] ids, String id) {
        if (ids == null || id == null) return -1;
        for (int i = 0; i < ids.length; i++) if (id.equals(ids[i])) return i;
        return -1;
    }

    /**
     * Places {@code spellId} into spell slot {@code slot} (0/1). If the spell sat in the other
     * spell slot the two swap; otherwise it replaces what was in the slot. Returns true when
     * the loadout changed (the run is updated in place, callers save it).
     */
    public static boolean setSpell(RunState run, GameData data, int slot, String spellId) {
        if (run == null) return false;
        if (run.spellSlots == null) run.spellSlots = new ArrayList<>();
        return assign(run.spellSlots, knownSpells(data), slot, spellId, SPELL_SLOTS);
    }

    /** Places {@code runeId} into rune slot {@code slot} (0/1 = slots 3/4), same swap rule. */
    public static boolean setRune(RunState run, GameData data, int slot, String runeId) {
        if (run == null) return false;
        if (run.runeSlots == null) run.runeSlots = new ArrayList<>();
        return assign(run.runeSlots, knownRunes(data), slot, runeId, RUNE_SLOTS);
    }

    private static boolean assign(ArrayList<String> saved, List<String> known, int slot, String id, int slots) {
        if (known == null || slot < 0 || slot >= slots || id == null || !known.contains(id)) return false;
        String[] cur = resolve(saved, known, slots);
        if (id.equals(cur[slot])) return false;
        int other = -1;
        for (int i = 0; i < slots; i++) {
            if (i != slot && id.equals(cur[i])) other = i;
        }
        if (other >= 0) cur[other] = cur[slot];
        cur[slot] = id;
        saved.clear();
        for (int i = 0; i < slots; i++) if (cur[i] != null) saved.add(cur[i]);
        return true;
    }
}
