package com.learnmagic.gameplay;

/**
 * A forged sigil ("печать"): the form it was forged from, the player's drawn
 * stroke, its grade and the final rolled stat bonuses. Stored in the run save;
 * can never be reforged.
 */
public final class SigilData {
    public String formId;
    public String elementId;
    public String epithetId;
    /** 0 cracked, 1 rough, 2 sound, 3 skilled, 4 masterwork. */
    public int grade;
    /** Trace quality 0..100 shown on the card. */
    public int score;
    /** Final percentages: damage, radius, cast speed, mana cost (positive = cheaper), burn. */
    public int[] stats = new int[SigilForms.STAT_COUNT];
    /** Flattened normalized x,y pairs of the player's drawn stroke (resampled). */
    public float[] glyph = new float[0];

    public int stat(int i) {
        return stats != null && i >= 0 && i < stats.length ? stats[i] : 0;
    }

    public String formId() {
        return formId != null ? formId : "spark";
    }

    public String epithetId() {
        return epithetId != null ? epithetId : "keen";
    }

    public int grade() {
        return Math.max(0, Math.min(4, grade));
    }
}
