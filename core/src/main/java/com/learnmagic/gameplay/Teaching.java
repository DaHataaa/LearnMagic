package com.learnmagic.gameplay;

import com.learnmagic.core.RunState;
import com.learnmagic.data.ElementDef;
import com.learnmagic.data.GameData;
import com.learnmagic.data.RuneDef;
import com.learnmagic.data.SpellDef;

import java.util.ArrayList;

/**
 * Knowledge of spells and runes. Every element has a data-driven kit: the bolt spell (awakened
 * by the ritual of the element at the Altar of the Elements in the school), the bloom spell,
 * the lance rune, the ring rune and the ultimate wave rune; dark magic is the spell / rune
 * whose element is {@code "dark"}. After the ritual all further knowledge is gained by
 * cognizing seals at the school desks ({@link Seals}): runes are traced as their own glyphs,
 * spells as their own knot-like seals, and the dark seals also ask for a tuition in dark orbs.
 * Orbs themselves are only invested in the trees / crucible, at any time.
 *
 * <p>Every kit is derived from the data files: for an element the first projectile spell is
 * its bolt, the first blast spell its bloom, the first lance / nova / wave rune its runes.
 */
public final class Teaching {
    /** Tuition of the dark seals, in dark orbs (mirrored by {@link Seals}). */
    public static final int DARK_SPELL_COST = Seals.DARK_SPELL_COST;
    public static final int DARK_RUNE_COST = Seals.DARK_RUNE_COST;
    /** Orbs of the own element granted by the ritual of the element. */
    public static final int RITUAL_GIFT = 2;

    private Teaching() {
    }

    // =========================================================================
    // Catalogue helpers
    // =========================================================================

    public static SpellDef spellOrNull(GameData data, String id) {
        if (data == null || id == null) return null;
        for (SpellDef s : data.spells) if (s != null && id.equals(s.id)) return s;
        return null;
    }

    public static RuneDef runeOrNull(GameData data, String id) {
        if (data == null || id == null) return null;
        for (RuneDef r : data.runes) if (r != null && id.equals(r.id)) return r;
        return null;
    }

    /** True when the id is a spell or a rune of the data catalogue. */
    public static boolean exists(GameData data, String id) {
        return spellOrNull(data, id) != null || runeOrNull(data, id) != null;
    }

    /** i18n key of the name of a spell or a rune, or null. */
    public static String nameKey(GameData data, String id) {
        SpellDef s = spellOrNull(data, id);
        if (s != null) return s.nameKey;
        RuneDef r = runeOrNull(data, id);
        return r != null ? r.nameKey : null;
    }

    /** i18n key of the description of a spell or a rune, or null. */
    public static String descKey(GameData data, String id) {
        SpellDef s = spellOrNull(data, id);
        if (s != null) return s.descKey;
        RuneDef r = runeOrNull(data, id);
        return r != null ? r.descKey : null;
    }

    // =========================================================================
    // Element kits (data-driven)
    // =========================================================================

    /** The basic projectile spell of an element (awakened by the ritual of the element). */
    public static String boltSpell(GameData data, String element) {
        if (data == null || element == null) return null;
        for (SpellDef s : data.spells) {
            if (s != null && element.equals(s.element) && "projectile".equals(s.archetype)) return s.id;
        }
        return null;
    }

    /** The blast spell of an element (first lesson of the director). */
    public static String bloomSpell(GameData data, String element) {
        if (data == null || element == null) return null;
        for (SpellDef s : data.spells) {
            if (s != null && element.equals(s.element) && "blast".equals(s.archetype)) return s.id;
        }
        return null;
    }

    /** The piercing battle rune of an element (second lesson of the director). */
    public static String lanceRune(GameData data, String element) {
        if (data == null || element == null) return null;
        for (RuneDef r : data.runes) {
            if (r != null && element.equals(r.element) && "lance".equals(r.archetype)) return r.id;
        }
        return null;
    }

    /** The ring battle rune of an element (third lesson of the director). */
    public static String ringRune(GameData data, String element) {
        if (data == null || element == null) return null;
        for (RuneDef r : data.runes) {
            if (r != null && element.equals(r.element) && "nova".equals(r.archetype)) return r.id;
        }
        return null;
    }

    /** The ultimate wave rune of an element (the third rune of every kit, pure rune craft). */
    public static String waveRune(GameData data, String element) {
        if (data == null || element == null) return null;
        for (RuneDef r : data.runes) {
            if (r != null && element.equals(r.element) && "wave".equals(r.archetype)) return r.id;
        }
        return null;
    }

    /** The corrupted dark spell taught by the dark mentor. */
    public static String darkSpell(GameData data) {
        if (data == null) return null;
        for (SpellDef s : data.spells) {
            if (s != null && "dark".equals(s.element)) return s.id;
        }
        return null;
    }

    /** The corrupted dark rune taught by the dark mentor. */
    public static String darkRune(GameData data) {
        if (data == null) return null;
        for (RuneDef r : data.runes) {
            if (r != null && "dark".equals(r.element)) return r.id;
        }
        return null;
    }

    /** Dark orbs a lesson costs (0 for the director's elemental lessons). */
    public static int lessonCost(GameData data, String id) {
        SpellDef s = spellOrNull(data, id);
        if (s != null) return "dark".equals(s.element) ? DARK_SPELL_COST : 0;
        RuneDef r = runeOrNull(data, id);
        if (r != null) return "dark".equals(r.element) ? DARK_RUNE_COST : 0;
        return 0;
    }

    /** True when the lesson belongs to the dark mentor (paid in dark orbs). */
    public static boolean isDarkLesson(GameData data, String id) {
        return lessonCost(data, id) > 0;
    }

    // =========================================================================
    // Knowledge of the run
    // =========================================================================

    public static boolean isLearned(RunState run, String id) {
        return run != null && id != null && run.learned != null && run.learned.contains(id);
    }

    /** Marks the knowledge as learned (orb tuition is handled by the caller). */
    public static boolean learn(RunState run, String id) {
        if (run == null || id == null) return false;
        if (run.learned == null) run.learned = new ArrayList<>();
        if (run.learned.contains(id)) return false;
        run.learned.add(id);
        return true;
    }

    /**
     * Repairs saved knowledge: drops unknown ids and makes sure a run that has already chosen
     * its element knows the bolt of that element. Returns the number of learned things.
     */
    public static int normalize(RunState run, GameData data) {
        if (run == null) return 0;
        if (run.learned == null) run.learned = new ArrayList<>();
        if (data != null) {
            // drop unknown ids and duplicates, keeping the learning order
            ArrayList<String> clean = new ArrayList<>();
            for (String id : run.learned) {
                if (id != null && exists(data, id) && !clean.contains(id)) clean.add(id);
            }
            run.learned = clean;
        }
        if (run.elementChosen && data != null) {
            String bolt = boltSpell(data, run.elementId);
            if (bolt != null && !run.learned.contains(bolt)) run.learned.add(bolt);
        }
        return run.learned.size();
    }

    /**
     * The ritual of the element: fixes the hero's own element, awakens its first spell (the
     * bolt) and grants a small gift of own-element orbs. Knowledge and the loadout of a
     * previous element are cleared. Returns false for an unknown element.
     */
    public static boolean chooseElement(RunState run, GameData data, String element) {
        if (run == null || data == null || element == null) return false;
        boolean known = false;
        for (ElementDef e : data.elements) {
            if (e != null && element.equals(e.id)) known = true;
        }
        if (!known) return false;
        run.elementId = element;
        run.elementChosen = true;
        if (run.learned == null) run.learned = new ArrayList<>();
        run.learned.clear();
        String bolt = boltSpell(data, element);
        if (bolt != null) run.learned.add(bolt);
        run.spellSlots = new ArrayList<>();
        run.runeSlots = new ArrayList<>();
        int idx = run.elementIndex();
        if (run.elementOrbs != null && idx >= 0 && idx < run.elementOrbs.length) run.elementOrbs[idx] += RITUAL_GIFT;
        return true;
    }

    /** Learns everything in the catalogue (dev flag for screenshots). */
    public static void learnAll(RunState run, GameData data) {
        if (run == null || data == null) return;
        if (run.learned == null) run.learned = new ArrayList<>();
        for (SpellDef s : data.spells) if (s != null && s.id != null && !run.learned.contains(s.id)) run.learned.add(s.id);
        for (RuneDef r : data.runes) if (r != null && r.id != null && !run.learned.contains(r.id)) run.learned.add(r.id);
    }
}
