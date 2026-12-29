package com.learnmagic.gameplay;

import com.learnmagic.core.RunState;
import com.learnmagic.data.GameData;
import com.learnmagic.data.RuneDef;
import com.learnmagic.data.SpellDef;

import java.util.ArrayList;

/**
 * Seals of knowledge ("печати познания"): every spell and rune that can be learned has a
 * seal to trace at the school desks. A rune's seal is the rune's own glyph; a spell's seal is
 * a different, longer knot-like glyph. The harder (later) the knowledge, the longer the
 * stroke and the tighter the time and accuracy limits (see {@link #tier}).
 *
 * <p>State of a seal for a run: already KNOWN, AVAILABLE to cognize right now (element
 * chosen, previous seal of the chain known, dark tuition covered) or LOCKED with a reason
 * ({@link #needKey}). Cognizing happens at the matching school desk (weapon hall for spells,
 * rune hall for runes) inside the hero window; the dark seals charge their tuition in dark
 * orbs only when the stroke succeeds.
 */
public final class Seals {
    public static final int ST_KNOWN = 0, ST_AVAILABLE = 1, ST_LOCKED = 2;
    public static final int DARK_SPELL_COST = 2, DARK_RUNE_COST = 3;

    /** Why a seal is locked (i18n keys). */
    public static final String NEED_UNKNOWN = "seal.need.unknown";
    public static final String NEED_ELEMENT = "seal.need.element";
    public static final String NEED_PREV = "seal.need.prev";
    public static final String NEED_DARK = "seal.need.dark";

    public static final class Seal {
        public final String id;
        public final float[][] glyph;
        public final float timeLimit;
        public final float threshold;
        /** 0..3: the later / stronger the knowledge, the higher the tier. */
        public final int tier;
        public final boolean rune;
        public final int darkCost;

        Seal(String id, float[][] glyph, float timeLimit, float threshold, int tier, boolean rune, int darkCost) {
            this.id = id;
            this.glyph = glyph;
            this.timeLimit = timeLimit;
            this.threshold = threshold;
            this.tier = tier;
            this.rune = rune;
            this.darkCost = darkCost;
        }
    }

    private Seals() {
    }

    // =========================================================================
    // Seal geometry
    // =========================================================================

    /** The seal of a spell or a rune; never null for a catalogue id. */
    public static Seal forId(GameData data, String id) {
        RuneDef r = Teaching.runeOrNull(data, id);
        if (r != null) {
            boolean dark = "dark".equals(r.element);
            float[][] glyph = r.glyph;
            return new Seal(id, glyph, r.timeLimit > 0f ? r.timeLimit : 4.2f, r.threshold > 0f ? r.threshold : 0.62f,
                    runeTier(data, r), true, dark ? DARK_RUNE_COST : 0);
        }
        SpellDef s = Teaching.spellOrNull(data, id);
        if (s != null) {
            int tier = spellTier(s);
            float time = tier <= 0 ? 4.2f : (tier == 1 ? 4.8f : 5.2f);
            float thr = tier <= 0 ? 0.60f : (tier == 1 ? 0.62f : 0.65f);
            boolean dark = "dark".equals(s.element);
            return new Seal(id, spellGlyph(id, tier), time, thr, tier, false, dark ? DARK_SPELL_COST : 0);
        }
        return null;
    }

    /** Difficulty tier of a spell: bolt 0, bloom 1, dark spark 2. */
    public static int spellTier(SpellDef s) {
        if (s == null) return 0;
        if ("dark".equals(s.element)) return 2;
        if ("blast".equals(s.archetype)) return 1;
        return 0;
    }

    /** Difficulty tier of a rune: lance 1, ring 2, wave (ultimate) 3, dark rift 3. */
    public static int runeTier(GameData data, RuneDef r) {
        if (r == null) return 1;
        if ("dark".equals(r.element)) return 3;
        if ("wave".equals(r.archetype)) return 3;
        if ("nova".equals(r.archetype)) return 2;
        return 1;
    }

    /**
     * A spell's seal: a flowing knot instead of an angular rune. Tier 0 is a short arc, tier 1 a
     * trefoil knot of about one and a quarter turns, tier 2 a tight double spiral coiled inward.
     * The variant offset is derived from the spell id so every spell has its own seal.
     */
    private static float[][] spellGlyph(String id, int tier) {
        long h = fnv1a(id == null ? "spell" : id);
        // continuous per-spell variation (every spell gets its own start angle and a small radial drift)
        float u = (float) (Math.floorMod(h >>> 13, 4096)) / 4095f;
        float w = (float) (Math.floorMod(h >>> 31, 4096)) / 4095f;
        double start = -Math.PI * (0.55 + 0.2 * u);
        int n;
        double turns;
        if (tier <= 0) {
            n = 9;
            turns = 0.66;
        } else if (tier == 1) {
            n = 27;
            turns = 1.28;
        } else {
            n = 31;
            turns = 2.10;
        }
        float[][] pts = new float[n][2];
        for (int i = 0; i < n; i++) {
            double t = i / (double) (n - 1);
            double a = start + turns * Math.PI * 2.0 * t;
            double r;
            if (tier <= 0) {
                r = 0.23 + 0.035 * Math.sin(a * 2.0 + 0.9);
            } else if (tier == 1) {
                r = 0.32 + 0.095 * Math.cos(3.0 * a) + 0.025 * Math.sin(a * 2.0 + w * 6.0);
            } else {
                r = 0.415 - 0.325 * t + 0.02 * Math.sin(a * 2.0 + w * 6.0);
            }
            pts[i][0] = (float) (0.5 + Math.cos(a) * r);
            pts[i][1] = (float) (0.5 + Math.sin(a) * r);
        }
        return pts;
    }

    private static long fnv1a(String s) {
        long h = 0xcbf29ce484222325L;
        for (int i = 0; i < s.length(); i++) {
            h ^= s.charAt(i);
            h *= 0x100000001b3L;
        }
        return h;
    }

    // =========================================================================
    // Chains, state, cognition
    // =========================================================================

    /** Previous seal of the learning chain that must be known first, or null. */
    public static String prereqId(GameData data, String id) {
        RuneDef r = Teaching.runeOrNull(data, id);
        if (r != null) {
            if ("dark".equals(r.element)) return Teaching.darkSpell(data);
            if ("nova".equals(r.archetype)) return Teaching.lanceRune(data, r.element);
            if ("wave".equals(r.archetype)) return Teaching.ringRune(data, r.element);
            return null;
        }
        SpellDef s = Teaching.spellOrNull(data, id);
        if (s != null) {
            if ("dark".equals(s.element)) return null;
            if ("blast".equals(s.archetype)) return Teaching.boltSpell(data, s.element);
            return null;
        }
        return null;
    }

    /** Dark-orb tuition of the seal (paid only on a successful stroke); 0 for the light seals. */
    public static int darkCost(GameData data, String id) {
        RuneDef r = Teaching.runeOrNull(data, id);
        if (r != null) return "dark".equals(r.element) ? DARK_RUNE_COST : 0;
        SpellDef s = Teaching.spellOrNull(data, id);
        if (s != null) return "dark".equals(s.element) ? DARK_SPELL_COST : 0;
        return 0;
    }

    /** i18n key of the requirement that still blocks the seal, or null when it is available. */
    public static String needKey(RunState run, GameData data, String id) {
        if (run == null || data == null || !Teaching.exists(data, id)) return NEED_UNKNOWN;
        if (!run.elementChosen) return NEED_ELEMENT;
        String pre = prereqId(data, id);
        if (pre != null && !Teaching.isLearned(run, pre)) return NEED_PREV;
        int cost = darkCost(data, id);
        if (cost > 0 && run.darkOrbs < cost) return NEED_DARK;
        return null;
    }

    public static int state(RunState run, GameData data, String id) {
        if (run != null && Teaching.isLearned(run, id)) return ST_KNOWN;
        return needKey(run, data, id) == null ? ST_AVAILABLE : ST_LOCKED;
    }

    /** Pays the dark tuition (if any) and adds the knowledge to the run. */
    public static boolean cognize(RunState run, GameData data, String id) {
        if (run == null || data == null) return false;
        if (state(run, data, id) != ST_AVAILABLE) return false;
        int cost = darkCost(data, id);
        if (cost > 0) {
            if (run.darkOrbs < cost) return false;
            run.darkOrbs -= cost;
        }
        return Teaching.learn(run, id);
    }

    /** Seals of the Weapon tab (spells): own bolt, own bloom and the dark spark. */
    public static ArrayList<String> weaponSeals(RunState run, GameData data) {
        ArrayList<String> out = new ArrayList<>();
        if (data == null) return out;
        if (run != null && run.elementChosen) {
            add(out, Teaching.boltSpell(data, run.elementId));
            add(out, Teaching.bloomSpell(data, run.elementId));
        }
        add(out, Teaching.darkSpell(data));
        return out;
    }

    /** Seals of the Rune tab: own lance, own ring, own ultimate wave and the dark rift. */
    public static ArrayList<String> runeSeals(RunState run, GameData data) {
        ArrayList<String> out = new ArrayList<>();
        if (data == null) return out;
        if (run != null && run.elementChosen) {
            add(out, Teaching.lanceRune(data, run.elementId));
            add(out, Teaching.ringRune(data, run.elementId));
            add(out, Teaching.waveRune(data, run.elementId));
        }
        add(out, Teaching.darkRune(data));
        return out;
    }

    private static void add(ArrayList<String> out, String id) {
        if (id != null && !out.contains(id)) out.add(id);
    }
}
