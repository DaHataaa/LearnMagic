package com.learnmagic.gameplay;

import java.util.Arrays;
import java.util.Random;

/**
 * Deterministic-but-unpredictable bonus roll for a freshly forged sigil.
 *
 * What the player controls (in expectation only):
 *   - grade (cracked..masterwork) sets the reliable base budget, the number
 *     and size range of random bonus lines, and how likely a flaw ("огрех") is;
 *   - the style of the stroke (fast/slow, wide/compact, shaky/steady) softly
 *     biases which epithet the sigil takes, and the epithet adds a small bonus
 *     to its favoured stat.
 *
 * What nobody can predict or force:
 *   - which stats the random bonus lines land on, their exact values, whether
 *     a flaw appears and where, and which epithet wins the weighted roll.
 *
 * The random stream is seeded from the hidden per-run seed and the form id, so
 * reloading the save gives the exact same roll (no save-scumming) while the
 * seed itself is never shown. Every result is clamped to a hard budget, so no
 * luck roll can exceed the caps.
 */
public final class SigilRoller {
    public static final int MAX_POSITIVE_SUM = 32;
    public static final int MAX_SINGLE_STAT = 16;
    public static final int MIN_SINGLE_STAT = -12;

    public static final String[] EPITHETS = {"swift", "patient", "broad", "keen", "wild"};
    /** Stat favoured by each epithet (same order as EPITHETS). */
    public static final int[] EPITHET_STAT = {
            SigilForms.STAT_CAST, SigilForms.STAT_MANA, SigilForms.STAT_RADIUS,
            SigilForms.STAT_DAMAGE, SigilForms.STAT_BURN
    };

    private static final int[] BASE_TOTAL = {2, 6, 10, 14, 18};
    private static final int[] BONUS_COUNT = {0, 1, 2, 2, 3};
    private static final int[][] BONUS_RANGE = {{0, 0}, {2, 3}, {2, 4}, {3, 5}, {4, 7}};
    private static final float[] FLAW_CHANCE = {1.0f, 0.55f, 0.22f, 0.07f, 0.0f};

    private SigilRoller() {
    }

    /**
     * Forges the sigil: grade/score from the evaluation, random bonuses & flaws
     * from the hidden run seed. Same (runSeed, formId, result) always gives the
     * same sigil.
     */
    public static SigilData forge(long runSeed, String formId, String elementId, SigilEvaluator.Result r) {
        SigilForms.Form form = SigilForms.byId(formId);
        int grade = Math.max(0, Math.min(4, r.grade));
        Random rnd = new Random(mix(runSeed ^ fnv1a(form.id) ^ 0x51A7C0DE9E3779B9L));

        SigilData s = new SigilData();
        s.formId = form.id;
        s.elementId = elementId;
        s.grade = grade;
        s.score = Math.round(r.score);
        int[] stats = new int[SigilForms.STAT_COUNT];

        // --- reliable base budget, split between the form's two primary stats with random emphasis
        int total = BASE_TOTAL[grade];
        float split = 0.55f + rnd.nextFloat() * 0.25f;
        int pa = Math.round(total * split);
        int pb = total - pa;
        stats[form.primaryA] += pct(pa, form.primaryA);
        stats[form.primaryB] += pct(pb, form.primaryB);

        // --- epithet: style features softly bias a weighted random pick
        float[] feat = featureScores(r);
        float[] w = new float[EPITHETS.length];
        float wsum = 0f;
        for (int i = 0; i < w.length; i++) {
            w[i] = 0.28f + 2.2f * feat[i];
            wsum += w[i];
        }
        float pick = rnd.nextFloat() * wsum;
        int ep = EPITHETS.length - 1;
        for (int i = 0; i < w.length; i++) {
            pick -= w[i];
            if (pick <= 0f) {
                ep = i;
                break;
            }
        }
        s.epithetId = EPITHETS[ep];
        int epStat = EPITHET_STAT[ep];
        int epPoints = 1 + grade / 2;
        stats[epStat] += pct(epPoints, epStat);

        // --- random bonus lines: count and size range grow with the grade, targets are weighted-random
        int bonusCount = BONUS_COUNT[grade];
        for (int k = 0; k < bonusCount; k++) {
            int stat = pickWeighted(rnd, form.weights);
            int lo = BONUS_RANGE[grade][0], hi = BONUS_RANGE[grade][1];
            int pts = lo + rnd.nextInt(hi - lo + 1);
            stats[stat] += pct(pts, stat);
        }

        // --- flaws ("огрехи"): sloppy traces risk a penalty line, masterwork never
        int flaws = 0;
        if (rnd.nextFloat() < FLAW_CHANCE[grade]) flaws++;
        if (grade == 0 && rnd.nextFloat() < 0.45f) flaws++;
        for (int k = 0; k < flaws; k++) {
            int stat = pickFlawStat(rnd, form.weights);
            int pts = grade == 0 ? 3 + rnd.nextInt(3) : 2 + rnd.nextInt(3);
            stats[stat] -= pct(pts, stat);
        }

        // --- hard caps: nobody can exceed the budget, no matter how lucky the roll is
        applyCaps(stats);
        s.stats = stats;
        s.glyph = r.resampled != null ? Arrays.copyOf(r.resampled, r.resampled.length) : new float[0];
        return s;
    }

    /** Expectation of the positive stat sum for a grade (used by balance tests). */
    public static int maxPositive(int grade) {
        return BASE_TOTAL[Math.max(0, Math.min(4, grade))];
    }

    /**
     * Style features 0..1 in EPITHETS order: swift (fast hand), patient (slow and
     * steady), broad (oversized stroke), keen (compact stroke), wild (shaky hand).
     */
    public static float[] featureScores(SigilEvaluator.Result r) {
        float fast = clamp01((r.speed - 1.25f) / 0.70f);
        float slow = clamp01((0.70f - r.speed) / 0.35f) * (0.45f + 0.55f * r.smooth);
        float wide = clamp01((r.sizeRatio - 1.10f) / 0.25f);
        float compact = clamp01((0.93f - r.sizeRatio) / 0.20f);
        float shaky = clamp01((r.roughness - 0.010f) / 0.018f);
        return new float[]{fast, slow, wide, compact, shaky};
    }

    private static void applyCaps(int[] stats) {
        for (int i = 0; i < stats.length; i++) {
            stats[i] = Math.max(MIN_SINGLE_STAT, Math.min(MAX_SINGLE_STAT, stats[i]));
        }
        int pos = 0;
        for (int v : stats) if (v > 0) pos += v;
        if (pos <= MAX_POSITIVE_SUM) return;
        float f = MAX_POSITIVE_SUM / (float) pos;
        for (int i = 0; i < stats.length; i++) {
            if (stats[i] > 0) stats[i] = Math.max(1, (int) Math.floor(stats[i] * f));
        }
        // rounding floors may leave the sum slightly above the cap for tiny stats; trim the largest
        while (true) {
            pos = 0;
            int largest = -1;
            for (int i = 0; i < stats.length; i++) {
                if (stats[i] > 0) {
                    pos += stats[i];
                    if (largest < 0 || stats[i] > stats[largest]) largest = i;
                }
            }
            if (pos <= MAX_POSITIVE_SUM || largest < 0 || stats[largest] <= 1) break;
            stats[largest]--;
        }
    }

    private static int pct(int points, int stat) {
        if (points <= 0) return 0;
        return Math.max(1, Math.round(points * SigilForms.STAT_UNIT[stat]));
    }

    private static int pickWeighted(Random rnd, float[] weights) {
        float sum = 0f;
        for (float w : weights) sum += w;
        float pick = rnd.nextFloat() * sum;
        for (int i = 0; i < weights.length; i++) {
            pick -= weights[i];
            if (pick <= 0f) return i;
        }
        return weights.length - 1;
    }

    /** Flaws prefer the stats a form does NOT favour naturally. */
    private static int pickFlawStat(Random rnd, float[] weights) {
        float[] inv = new float[weights.length];
        for (int i = 0; i < weights.length; i++) inv[i] = 1.0f / (0.35f + weights[i]);
        return pickWeighted(rnd, inv);
    }

    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    private static long fnv1a(String s) {
        long h = 0xcbf29ce484222325L;
        for (int i = 0; i < s.length(); i++) {
            h ^= s.charAt(i);
            h *= 0x100000001b3L;
        }
        return h;
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }
}
