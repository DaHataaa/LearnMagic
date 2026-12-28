package com.learnmagic.gameplay;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-logic checks for the sigil forge: trace evaluation and unpredictable-but-capped bonus rolls. */
class SigilForgeTest {

    private static float[][] ref(SigilForms.Form f) {
        return f.glyph;
    }

    /** Stroke following the sample exactly, with optional gaussian noise per recorded point. */
    private static float[] trace(float[][] glyph, int n, float noise, long seed) {
        float[] base = SigilEvaluator.resample(SigilEvaluator.flatten(glyph), n);
        Random rnd = new Random(seed);
        float[] out = Arrays.copyOf(base, base.length);
        if (noise > 0f) {
            for (int i = 0; i < out.length; i += 2) {
                out[i] += (float) rnd.nextGaussian() * noise;
                out[i + 1] += (float) rnd.nextGaussian() * noise;
            }
        }
        return out;
    }

    private static float[] offset(float[] pts, float dx, float dy) {
        float[] out = Arrays.copyOf(pts, pts.length);
        for (int i = 0; i < out.length; i += 2) {
            out[i] += dx;
            out[i + 1] += dy;
        }
        return out;
    }

    private static SigilEvaluator.Result eval(float[] stroke, float seconds) {
        return SigilEvaluator.evaluate(ref(SigilForms.byId("spark")), stroke, seconds);
    }

    @Test
    void perfectTraceIsMasterwork() {
        SigilEvaluator.Result r = eval(trace(ref(SigilForms.byId("spark")), 80, 0.0015f, 1), 1.6f);
        System.out.println("[sigil test] perfect spark: score=" + r.score + " shape=" + r.shape + " smooth=" + r.smooth
                + " rough=" + r.roughness + " finish=" + r.finish + " speed=" + r.speed);
        assertFalse(r.aborted);
        assertTrue(r.score >= SigilEvaluator.GRADE_MASTER, "perfect trace should be masterwork, got " + r.score);
        assertEquals(4, r.grade);
    }

    @Test
    void slightWobbleIsStillGoodButNotPerfect() {
        SigilEvaluator.Result r = eval(trace(ref(SigilForms.byId("spark")), 80, 0.006f, 2), 2.0f);
        System.out.println("[sigil test] wobbly spark: score=" + r.score + " smooth=" + r.smooth + " rough=" + r.roughness);
        assertTrue(r.score > 72f && r.score < 97f);
    }

    @Test
    void offsetStrokeIsPunished() {
        SigilEvaluator.Result small = eval(offset(trace(ref(SigilForms.byId("spark")), 80, 0.002f, 3), 0.03f, 0.02f), 1.8f);
        SigilEvaluator.Result far = eval(offset(trace(ref(SigilForms.byId("spark")), 80, 0.002f, 3), 0.13f, 0.10f), 1.8f);
        System.out.println("[sigil test] offset small: score=" + small.score + " shape=" + small.shape
                + " | far: score=" + far.score + " shape=" + far.shape + " grade=" + far.grade);
        assertTrue(small.score < 95f && small.score > 40f);
        assertTrue(far.score < SigilEvaluator.GRADE_ROUGH, "far-off stroke must crack: " + far.score);
        assertEquals(SigilEvaluator.GRADE_CRACKED, far.grade);
    }

    @Test
    void shakyHandIsNotAllowed() {
        SigilEvaluator.Result calm = eval(trace(ref(SigilForms.byId("spark")), 120, 0.003f, 4), 1.8f);
        // high-frequency tremor: alternating sideways wiggle on top of the path
        float[] calmPts = trace(ref(SigilForms.byId("spark")), 120, 0f, 4);
        float[] shaky = Arrays.copyOf(calmPts, calmPts.length);
        Random rnd = new Random(5);
        for (int i = 0; i < shaky.length; i += 2) {
            shaky[i] += (i % 4 == 0 ? 1 : -1) * (0.020f + 0.006f * (float) rnd.nextGaussian());
            shaky[i + 1] += (i % 4 == 2 ? 1 : -1) * (0.020f + 0.006f * (float) rnd.nextGaussian());
        }
        SigilEvaluator.Result sh = eval(shaky, 1.8f);
        System.out.println("[sigil test] calm score=" + calm.score + " smooth=" + calm.smooth
                + " | shaky score=" + sh.score + " smooth=" + sh.smooth + " rough=" + sh.roughness + " grade=" + sh.grade);
        assertTrue(calm.smooth > 0.8f);
        assertTrue(sh.smooth < 0.35f, "strong tremor must crush smoothness, got " + sh.smooth);
        assertTrue(sh.score < calm.score - 15f);
        assertTrue(sh.grade <= SigilEvaluator.GRADE_SOUND_ID, "shaky trace cannot be skilled: " + sh.grade);
    }

    @Test
    void scribbleCracks() {
        Random rnd = new Random(9);
        float[] pts = new float[120];
        float x = 0.2f, y = 0.2f;
        for (int i = 0; i < 60; i++) {
            x = clamp01(x + (float) rnd.nextGaussian() * 0.09f);
            y = clamp01(y + (float) rnd.nextGaussian() * 0.09f);
            pts[i * 2] = x;
            pts[i * 2 + 1] = y;
        }
        SigilEvaluator.Result r = eval(pts, 1.5f);
        System.out.println("[sigil test] scribble: score=" + r.score + " shape=" + r.shape + " smooth=" + r.smooth + " grade=" + r.grade);
        assertFalse(r.aborted);
        assertEquals(SigilEvaluator.GRADE_CRACKED, r.grade);
    }

    @Test
    void tinyStrokeAbortsWithoutForging() {
        float[][] g = ref(SigilForms.byId("spark"));
        float[] tiny = new float[]{g[0][0], g[0][1], g[0][0] + 0.01f, g[0][1] + 0.01f, g[0][0] + 0.02f, g[0][1]};
        SigilEvaluator.Result r = eval(tiny, 0.5f);
        assertTrue(r.aborted);
    }

    @Test
    void allFormsAreForgable() {
        for (SigilForms.Form f : SigilForms.all()) {
            float[] stroke = trace(f.glyph, 100, 0.002f, 11);
            SigilEvaluator.Result r = SigilEvaluator.evaluate(f.glyph, stroke, 2.2f);
            System.out.println("[sigil test] form " + f.id + ": score=" + r.score + " shape=" + r.shape
                    + " smooth=" + r.smooth + " (rough=" + r.roughness + ") finish=" + r.finish + " size=" + r.sizeRatio);
            assertFalse(r.aborted, f.id);
            assertTrue(r.score >= SigilEvaluator.GRADE_SKILLED, f.id + " clean trace should be skilled+: " + r.score);
        }
    }

    @Test
    void rollIsDeterministicPerRunSeedAndVariesAcrossRuns() {
        SigilEvaluator.Result r = eval(trace(ref(SigilForms.byId("spark")), 80, 0.002f, 1), 1.6f);
        SigilData a = SigilRoller.forge(123456789L, "spark", "fire", r);
        SigilData b = SigilRoller.forge(123456789L, "spark", "fire", r);
        assertEquals(a.epithetId, b.epithetId);
        assertTrue(Arrays.equals(a.stats, b.stats), "same run seed must reproduce the same roll (no save-scumming)");
        assertEquals(a.grade, b.grade);
        Set<String> variety = new HashSet<>();
        for (long seed = 1; seed <= 40; seed++) {
            SigilData s = SigilRoller.forge(seed * 7919L, "spark", "fire", r);
            variety.add(s.epithetId + Arrays.toString(s.stats));
        }
        System.out.println("[sigil test] distinct master rolls over 40 seeds: " + variety.size());
        assertTrue(variety.size() >= 20, "rolls must be unpredictable, only " + variety.size() + " distinct");
    }

    @Test
    void budgetIsCappedAndGradesPayOffInExpectation() {
        float[][] refs = new float[5][];
        for (int g = 0; g < 5; g++) refs[g] = new float[0];
        // build a Result per grade from real traces
        SigilEvaluator.Result[] results = new SigilEvaluator.Result[5];
        SigilForms.Form spark = SigilForms.byId("spark");
        results[4] = SigilEvaluator.evaluate(spark.glyph, trace(spark.glyph, 80, 0.0015f, 1), 1.6f);
        results[3] = SigilEvaluator.evaluate(spark.glyph, trace(spark.glyph, 80, 0.008f, 2), 2.2f);
        results[1] = SigilEvaluator.evaluate(spark.glyph, offset(trace(spark.glyph, 80, 0.006f, 3), 0.11f, 0.075f), 1.8f);
        results[0] = SigilEvaluator.evaluate(spark.glyph, offset(trace(spark.glyph, 80, 0.012f, 4), 0.16f, 0.12f), 1.8f);
        // force exact grades for the statistical check (sound = average of synthetic result)
        results[2] = new SigilEvaluator.Result();
        results[2].grade = 2;
        results[2].score = 60f;
        results[2].smooth = 0.6f;
        results[2].speed = 0.8f;
        results[2].sizeRatio = 1.0f;
        results[2].roughness = 0.008f;
        results[2].resampled = results[1].resampled;
        for (int g = 0; g < 5; g++) {
            if (results[g].aborted) throw new AssertionError("test trace for grade " + g + " aborted");
            results[g].grade = g;
        }
        double[] netSum = new double[5];
        double[] posSum = new double[5];
        int runs = 400;
        for (int g = 0; g < 5; g++) {
            for (int k = 0; k < runs; k++) {
                SigilData s = SigilRoller.forge(1000L + k * 104729L, "spark", "fire", results[g]);
                int pos = 0, net = 0;
                for (int i = 0; i < SigilForms.STAT_COUNT; i++) {
                    int v = s.stat(i);
                    assertTrue(v >= SigilRoller.MIN_SINGLE_STAT && v <= SigilRoller.MAX_SINGLE_STAT,
                            "stat out of caps: " + v);
                    if (v > 0) pos += v;
                    net += v;
                }
                assertTrue(pos <= SigilRoller.MAX_POSITIVE_SUM, "positive sum over cap: " + pos);
                posSum[g] += pos;
                netSum[g] += net;
            }
        }
        for (int g = 0; g < 5; g++) {
            netSum[g] /= runs;
            posSum[g] /= runs;
            System.out.println("[sigil test] grade " + g + " avg net=" + String.format("%.2f", netSum[g])
                    + " avg positive=" + String.format("%.2f", posSum[g]));
        }
        for (int g = 1; g < 5; g++) {
            assertTrue(netSum[g] > netSum[g - 1], "grade " + g + " must be better in expectation than " + (g - 1));
        }
        assertTrue(netSum[0] < 1.0, "cracked sigils should be junk on average: " + netSum[0]);
        assertTrue(netSum[4] >= 22.0, "masterwork should be clearly rewarding: " + netSum[4]);
        assertTrue(netSum[1] <= 12.0, "rough sigils must not be a cheap jackpot: " + netSum[1]);
    }

    @Test
    void styleFeaturesBiasEpithetsSoftly() {
        SigilForms.Form spark = SigilForms.byId("spark");
        float[] fast = trace(spark.glyph, 80, 0.002f, 1);     // short duration below -> fast speed
        SigilEvaluator.Result fastR = SigilEvaluator.evaluate(spark.glyph, fast, 0.55f);
        SigilEvaluator.Result slowR = SigilEvaluator.evaluate(spark.glyph, trace(spark.glyph, 80, 0.002f, 1), 3.2f);
        SigilEvaluator.Result wideR = SigilEvaluator.evaluate(spark.glyph, scaleOffset(trace(spark.glyph, 80, 0.002f, 1), 1.25f), 1.6f);
        float[] fFast = SigilRoller.featureScores(fastR);
        float[] fSlow = SigilRoller.featureScores(slowR);
        float[] fWide = SigilRoller.featureScores(wideR);
        System.out.println("[sigil test] features fast=" + Arrays.toString(fFast) + " slow=" + Arrays.toString(fSlow)
                + " wide=" + Arrays.toString(fWide));
        assertTrue(fFast[0] > 0.5f, "fast stroke should raise 'swift'");
        assertTrue(fSlow[1] > 0.4f, "slow steady stroke should raise 'patient'");
        assertTrue(fWide[2] > 0.4f, "oversized stroke should raise 'broad'");
        // ...but it is only a bias: even a fast stroke sometimes gets other epithets
        Set<String> eps = new HashSet<>();
        for (long seed = 1; seed <= 30; seed++) eps.add(SigilRoller.forge(seed * 31337L, "spark", "fire", fastR).epithetId);
        assertTrue(eps.size() >= 2, "fast stroke must not force a single epithet, got " + eps);
    }

    @Test
    void allFormsForAllGradesStayWithinCaps() {
        for (SigilForms.Form f : SigilForms.all()) {
            for (int g = 0; g < 5; g++) {
                SigilEvaluator.Result r = new SigilEvaluator.Result();
                r.grade = g;
                r.score = 50f + g * 10f;
                r.shape = 0.8f;
                r.smooth = 0.8f;
                r.finish = 0.8f;
                r.speed = 0.8f;
                r.sizeRatio = 1.0f;
                r.roughness = 0.004f;
                r.resampled = SigilEvaluator.resample(SigilEvaluator.flatten(f.glyph), SigilEvaluator.PLAYER_SAMPLES);
                for (int k = 0; k < 60; k++) {
                    SigilData s = SigilRoller.forge(9000L + k * 7L, f.id, "fire", r);
                    int pos = 0;
                    for (int i = 0; i < SigilForms.STAT_COUNT; i++) {
                        int v = s.stat(i);
                        assertTrue(v >= SigilRoller.MIN_SINGLE_STAT && v <= SigilRoller.MAX_SINGLE_STAT);
                        if (v > 0) pos += v;
                    }
                    assertTrue(pos <= SigilRoller.MAX_POSITIVE_SUM);
                    assertTrue(s.glyph.length == SigilEvaluator.PLAYER_SAMPLES * 2);
                    assertTrue(s.epithetId != null && SigilForms.byId(s.formId) == f);
                }
            }
        }
    }

    private static float[] scaleOffset(float[] pts, float s) {
        float[] out = Arrays.copyOf(pts, pts.length);
        for (int i = 0; i < out.length; i += 2) {
            out[i] = 0.5f + (out[i] - 0.5f) * s;
            out[i + 1] = 0.5f + (out[i + 1] - 0.5f) * s;
        }
        return out;
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }
}
