package com.learnmagic.gameplay;

/**
 * Pure geometry/scoring logic for combat rune drawing. A stroke is compared to
 * a contour (both in normalized 0..1 space) and scored for accuracy (how well
 * it follows the shape) and speed (how quickly it was drawn). No libGDX
 * dependencies so it is easy to unit test.
 */
public final class RuneMatcher {
    public static final int SAMPLES = 40;
    /** Distance tolerance for "covered by the stroke" checks, in normalized units. */
    private static final float COVERAGE_TOL = 0.17f;

    private RuneMatcher() {
    }

    public static final class Result {
        public float accuracy;
        public float speed;
        public float score;
        public float power;
        public boolean success;
    }

    public static Result evaluate(float[][] glyph, float[][] drawn, float elapsed, float timeLimit, float threshold) {
        Result res = new Result();
        float templateLength = polylineLength(glyph);
        float drawnLength = polylineLength(drawn);
        if (glyph == null || glyph.length < 2 || drawn == null || drawn.length < 2 || templateLength <= 1e-5f
                || drawnLength <= 1e-5f || timeLimit <= 0f) {
            res.power = 0.85f;
            return res;
        }

        float[][] tmpl = resample(glyph, SAMPLES);
        float[][] stroke = resample(drawn, SAMPLES);

        float meanForward = meanDistance(tmpl, stroke, false);
        float meanReverse = meanDistance(tmpl, stroke, true);
        // Following the contour in either direction is fine; take the best alignment.
        float meanDist = Math.min(meanForward, meanReverse);

        float shape = clamp01(1f - meanDist / 0.30f);

        int drawCovered = 0;
        for (float[] p : stroke) {
            if (distanceToPolyline(p[0], p[1], tmpl) <= COVERAGE_TOL) drawCovered++;
        }
        int templateCovered = 0;
        for (float[] p : tmpl) {
            if (distanceToPolyline(p[0], p[1], stroke) <= COVERAGE_TOL) templateCovered++;
        }
        float coverage = Math.min(drawCovered / (float) SAMPLES, templateCovered / (float) SAMPLES);

        res.accuracy = clamp01(shape * (0.55f + 0.45f * coverage));

        float grace = Math.min(0.5f, timeLimit * 0.25f);
        if (elapsed > timeLimit) {
            res.speed = 0f;
        } else {
            res.speed = clamp01(1f - Math.max(0f, elapsed - grace) / (timeLimit - grace));
        }

        res.score = res.accuracy * 0.72f + res.speed * 0.28f;
        float lengthRatio = drawnLength / templateLength;
        res.success = elapsed <= timeLimit
                && lengthRatio >= 0.55f && lengthRatio <= 2.4f
                && coverage >= 0.55f
                && res.accuracy >= 0.45f
                && res.score >= threshold;
        res.power = 0.85f + 0.30f * res.score;
        return res;
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    public static float polylineLength(float[][] pts) {
        if (pts == null || pts.length < 2) return 0f;
        float len = 0f;
        for (int i = 1; i < pts.length; i++) {
            float dx = pts[i][0] - pts[i - 1][0];
            float dy = pts[i][1] - pts[i - 1][1];
            len += (float) Math.sqrt(dx * dx + dy * dy);
        }
        return len;
    }

    /** Resamples a polyline into {@code n} points evenly spaced by arc length. */
    public static float[][] resample(float[][] pts, int n) {
        float[][] out = new float[n][2];
        if (pts == null || pts.length == 0) return out;
        if (pts.length == 1) {
            for (float[] p : out) {
                p[0] = pts[0][0];
                p[1] = pts[0][1];
            }
            return out;
        }
        float total = polylineLength(pts);
        if (total <= 1e-6f) {
            for (float[] p : out) {
                p[0] = pts[0][0];
                p[1] = pts[0][1];
            }
            return out;
        }
        int seg = 1;
        float segStart = 0f;
        float segLen = segmentLength(pts[0], pts[1]);
        for (int k = 0; k < n; k++) {
            float target = total * k / (n - 1);
            while (seg < pts.length - 1 && target > segStart + segLen) {
                segStart += segLen;
                seg++;
                segLen = segmentLength(pts[seg - 1], pts[seg]);
            }
            float t = segLen <= 1e-8f ? 0f : clamp01((target - segStart) / segLen);
            out[k][0] = pts[seg - 1][0] + (pts[seg][0] - pts[seg - 1][0]) * t;
            out[k][1] = pts[seg - 1][1] + (pts[seg][1] - pts[seg - 1][1]) * t;
        }
        return out;
    }

    private static float segmentLength(float[] a, float[] b) {
        float dx = b[0] - a[0];
        float dy = b[1] - a[1];
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private static float meanDistance(float[][] a, float[][] b, boolean reverseB) {
        float sum = 0f;
        int n = a.length;
        for (int i = 0; i < n; i++) {
            float[] q = b[reverseB ? n - 1 - i : i];
            float dx = a[i][0] - q[0];
            float dy = a[i][1] - q[1];
            sum += (float) Math.sqrt(dx * dx + dy * dy);
        }
        return sum / n;
    }

    /** Shortest distance from a point to any segment of the polyline. */
    public static float distanceToPolyline(float x, float y, float[][] poly) {
        float best = Float.MAX_VALUE;
        for (int i = 1; i < poly.length; i++) {
            float d = distanceToSegment(x, y, poly[i - 1][0], poly[i - 1][1], poly[i][0], poly[i][1]);
            if (d < best) best = d;
        }
        return best;
    }

    public static float distanceToSegment(float px, float py, float ax, float ay, float bx, float by) {
        float vx = bx - ax;
        float vy = by - ay;
        float wx = px - ax;
        float wy = py - ay;
        float len2 = vx * vx + vy * vy;
        float t = len2 <= 1e-12f ? 0f : clamp01((wx * vx + wy * vy) / len2);
        float cx = ax + vx * t;
        float cy = ay + vy * t;
        float dx = px - cx;
        float dy = py - cy;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }
}
