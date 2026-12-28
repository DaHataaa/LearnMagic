package com.learnmagic.gameplay;

/**
 * The sample forms ("образы") used in the sigil forge. Each form is an open
 * stroke defined by a normalized polyline (0..1, y up) with a clear start and
 * end, plus a stat profile that biases which bonuses it tends to roll.
 *
 * Stat indices are shared with {@link SigilData} and {@link SigilRoller}:
 *   0 damage (+%), 1 radius (+%), 2 cast speed (+%), 3 mana cost (+% = cheaper), 4 burn (+%).
 */
public final class SigilForms {
    public static final int STAT_DAMAGE = 0;
    public static final int STAT_RADIUS = 1;
    public static final int STAT_CAST = 2;
    public static final int STAT_MANA = 3;
    public static final int STAT_BURN = 4;
    public static final int STAT_COUNT = 5;
    /** i18n suffix for each stat: "stat." + STAT_IDS[i]. */
    public static final String[] STAT_IDS = {"damage", "radius", "castSpeed", "manaCost", "burn"};
    /** Percent value produced by one "point" of every stat (cheap stats get fewer percent). */
    public static final float[] STAT_UNIT = {1.0f, 0.8f, 0.7f, 0.9f, 1.0f};

    public static final class Form {
        public final String id;
        public final float[][] glyph;
        public final int difficulty;      // 1..3
        /** Selection weights for random bonuses: damage, radius, cast speed, mana cost, burn. */
        public final float[] weights;
        /** Base stats that reliably grow with the trace grade. */
        public final int primaryA;
        public final int primaryB;

        Form(String id, float[][] glyph, int difficulty, float[] weights, int primaryA, int primaryB) {
            this.id = id;
            this.glyph = glyph;
            this.difficulty = difficulty;
            this.weights = weights;
            this.primaryA = primaryA;
            this.primaryB = primaryB;
        }
    }

    private static final Form[] ALL = build();

    public static Form[] all() {
        return ALL;
    }

    public static Form byId(String id) {
        for (Form f : ALL) if (f.id.equals(id)) return f;
        return ALL[0];
    }

    private static Form[] build() {
        Form spark = new Form("spark",
                new float[][]{
                        {0.26f, 0.14f}, {0.40f, 0.32f}, {0.50f, 0.50f}, {0.42f, 0.68f},
                        {0.52f, 0.86f}, {0.66f, 0.64f}, {0.61f, 0.42f}, {0.75f, 0.16f}
                },
                1, new float[]{4.0f, 1.5f, 2.0f, 1.0f, 3.0f}, STAT_DAMAGE, STAT_BURN);
        Form coil = new Form("coil", spiral(), 2,
                new float[]{1.5f, 3.0f, 1.0f, 4.0f, 2.0f}, STAT_MANA, STAT_RADIUS);
        Form star = new Form("star",
                new float[][]{
                        {0.50f, 0.90f}, {0.277f, 0.213f}, {0.861f, 0.637f}, {0.139f, 0.637f}, {0.723f, 0.213f}
                },
                3, new float[]{3.0f, 4.0f, 2.0f, 1.0f, 1.5f}, STAT_RADIUS, STAT_DAMAGE);
        return new Form[]{spark, coil, star};
    }

    /** Coil: a spiral of 1.55 turns from the bottom going right/up/left/down and coiling inward. */
    private static float[][] spiral() {
        int n = 13;
        float[][] pts = new float[n][2];
        double start = -Math.PI * 0.5;
        double sweep = Math.toRadians(560);
        for (int i = 0; i < n; i++) {
            double t = i / (double) (n - 1);
            double a = start + sweep * t;
            double r = 0.37 - (0.37 - 0.11) * t;
            pts[i][0] = (float) (0.5 + Math.cos(a) * r);
            pts[i][1] = (float) (0.5 + Math.sin(a) * r);
        }
        return pts;
    }
}
