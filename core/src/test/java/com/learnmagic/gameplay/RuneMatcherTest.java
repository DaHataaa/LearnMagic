package com.learnmagic.gameplay;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RuneMatcherTest {
    // zig-zag contour similar to the Ember Lance rune
    private static final float[][] GLYPH = {
            {0.22f, 0.10f}, {0.42f, 0.36f}, {0.29f, 0.46f},
            {0.60f, 0.58f}, {0.47f, 0.68f}, {0.80f, 0.90f}
    };

    private static float[][] trace(float[][] path, int points) {
        float[][] sampled = RuneMatcher.resample(path, points);
        float[][] out = new float[sampled.length][2];
        for (int i = 0; i < sampled.length; i++) {
            out[i][0] = sampled[i][0] + 0.01f;
            out[i][1] = sampled[i][1] - 0.01f;
        }
        return out;
    }

    private static float[][] reversed(float[][] path) {
        float[][] out = new float[path.length][2];
        for (int i = 0; i < path.length; i++) {
            out[i][0] = path[path.length - 1 - i][0];
            out[i][1] = path[path.length - 1 - i][1];
        }
        return out;
    }

    @Test
    void accurateAndFastTraceSucceeds() {
        RuneMatcher.Result r = RuneMatcher.evaluate(GLYPH, trace(GLYPH, 40), 1.4f, 2.8f, 0.62f);
        assertTrue(r.success, "expected success: " + r.score);
        assertTrue(r.accuracy > 0.85f, "accuracy=" + r.accuracy);
        assertTrue(r.score >= 0.62f, "score=" + r.score);
        assertTrue(r.power > 1.0f, "power=" + r.power);
    }

    @Test
    void followingContourBackwardsAlsoWorks() {
        RuneMatcher.Result r = RuneMatcher.evaluate(GLYPH, reversed(trace(GLYPH, 40)), 1.6f, 2.8f, 0.62f);
        assertTrue(r.success, "reversed trace should succeed: " + r.score);
    }

    @Test
    void scribbleFails() {
        float[][] scribble = new float[30][2];
        for (int i = 0; i < scribble.length; i++) {
            scribble[i][0] = i / 29f;
            scribble[i][1] = 0.5f + (i % 2 == 0 ? 0.3f : -0.3f);
        }
        RuneMatcher.Result r = RuneMatcher.evaluate(GLYPH, scribble, 0.8f, 2.8f, 0.62f);
        assertFalse(r.success);
    }

    @Test
    void tooSlowFails() {
        RuneMatcher.Result r = RuneMatcher.evaluate(GLYPH, trace(GLYPH, 40), 3.1f, 2.8f, 0.62f);
        assertFalse(r.success);
        assertTrue(r.speed == 0f);
    }

    @Test
    void tinyDotFails() {
        float[][] dot = {{0.2f, 0.1f}, {0.21f, 0.11f}, {0.205f, 0.105f}};
        RuneMatcher.Result r = RuneMatcher.evaluate(GLYPH, dot, 0.5f, 2.8f, 0.62f);
        assertFalse(r.success);
    }

    @Test
    void halfTraceFailsCoverage() {
        float[][] firstHalf = {{0.22f, 0.10f}, {0.42f, 0.36f}, {0.29f, 0.46f}, {0.41f, 0.51f}};
        RuneMatcher.Result r = RuneMatcher.evaluate(GLYPH, trace(firstHalf, 30), 1.0f, 2.8f, 0.62f);
        assertFalse(r.success);
    }

    @Test
    void resamplePreservesEndpoints() {
        float[][] s = RuneMatcher.resample(GLYPH, 25);
        assertTrue(Math.abs(s[0][0] - GLYPH[0][0]) < 1e-4f);
        assertTrue(Math.abs(s[24][1] - GLYPH[GLYPH.length - 1][1]) < 1e-4f);
    }
}
