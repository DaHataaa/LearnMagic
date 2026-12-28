package com.learnmagic.gameplay;

import java.util.Arrays;

/**
 * Pure evaluation of a freehand sigil trace against a sample form.
 *
 * Three independent qualities (all 0..1) are measured in normalized sample
 * coordinates (0..1, y up):
 *   shape    - bidirectional Chamfer distance between the drawn stroke and the
 *              sample: covers accuracy, completeness and "no wild scribbles";
 *   smoothness - median deviation of the stroke from its own smoothed version
 *              (robust hand-tremor metric; intentional corners of a star do not
 *              count as shaking);
 *   finish   - how close the release point is to the sample's end plus the
 *              length ratio.
 *
 * score = 100 * (0.52 * shape + 0.22 * smoothness + 0.26 * finish), grade 0..4.
 * Very sloppy or tiny traces cannot reach a good grade: "сильно неровно нельзя".
 */
public final class SigilEvaluator {
    public static final int REF_SAMPLES = 64;
    public static final int PLAYER_SAMPLES = 48;
    public static final float SHAPE_TOL = 0.125f;
    public static final float END_TOL = 0.16f;
    public static final float ROUGH_TOL = 0.020f;

    public static final float GRADE_MASTER = 86f;
    public static final float GRADE_SKILLED = 72f;
    public static final float GRADE_SOUND = 55f;
    public static final float GRADE_ROUGH = 34f;

    public static final int GRADE_CRACKED = 0;
    public static final int GRADE_ROUGH_ID = 1;
    public static final int GRADE_SOUND_ID = 2;
    public static final int GRADE_SKILLED_ID = 3;
    public static final int GRADE_MASTER_ID = 4;

    public static final class Result {
        /** True when the stroke was too tiny/short to count at all (not forged, slot stays free). */
        public boolean aborted;
        public float score;
        public int grade;
        public float shape;
        public float smooth;
        public float finish;
        /** Raw tremor metric (median deviation from the smoothed stroke). */
        public float roughness;
        public float endDist;
        public float lengthRatio;
        public float sizeRatio;
        /** Average drawing speed in normalized units per second. */
        public float speed;
        public float duration;
        public float rawLength;
        /** Player's stroke resampled by arc length (PLAYER_SAMPLES * 2 floats). */
        public float[] resampled;
    }

    private SigilEvaluator() {
    }

    public static int gradeFor(float score) {
        if (score >= GRADE_MASTER) return GRADE_MASTER_ID;
        if (score >= GRADE_SKILLED) return GRADE_SKILLED_ID;
        if (score >= GRADE_SOUND) return GRADE_SOUND_ID;
        if (score >= GRADE_ROUGH) return GRADE_ROUGH_ID;
        return GRADE_CRACKED;
    }

    /** Evaluates a drawn stroke. {@code rawPts} = flattened normalized x,y pairs; duration in seconds. */
    public static Result evaluate(float[][] ref, float[] rawPts, float durationSec) {
        Result r = new Result();
        r.duration = Math.max(0.001f, durationSec);
        float[] refFlat = flatten(ref);
        float refLen = polylineLength(refFlat);
        float rawLen = rawPts == null ? 0f : polylineLength(rawPts);
        r.rawLength = rawLen;
        if (rawPts == null || rawPts.length < 8 || rawLen < Math.max(0.10f, 0.18f * refLen) || durationSec < 0.12f) {
            r.aborted = true;
            return r;
        }

        float[] player = resample(rawPts, PLAYER_SAMPLES);
        float[] refSamples = resample(refFlat, REF_SAMPLES);
        r.resampled = player;

        // --- shape: symmetric Chamfer distance PLUS progress-aligned error.
        // Chamfer alone forgives a stroke that is shifted sideways along the sample
        // (it just "slides" along parallel stretches); pairing points by arc-length
        // fraction catches shifts, wrong proportions and stray wiggles.
        float sumRef = 0f;
        for (int i = 0; i < REF_SAMPLES; i++) {
            sumRef += distToPolyline(refSamples[i * 2], refSamples[i * 2 + 1], player);
        }
        float sumPlayer = 0f;
        for (int i = 0; i < PLAYER_SAMPLES; i++) {
            sumPlayer += distToPolyline(player[i * 2], player[i * 2 + 1], refFlat);
        }
        float chamfer = 0.5f * (sumRef / REF_SAMPLES + sumPlayer / PLAYER_SAMPLES);
        float[] player64 = resample(rawPts, REF_SAMPLES);
        float sumProgress = 0f;
        for (int i = 0; i < REF_SAMPLES; i++) {
            sumProgress += dist(refSamples[i * 2], refSamples[i * 2 + 1], player64[i * 2], player64[i * 2 + 1]);
        }
        float progressErr = sumProgress / REF_SAMPLES;
        float shapeErr = 0.4f * chamfer + 0.6f * progressErr;
        r.shape = clamp01(1f - shapeErr / SHAPE_TOL);

        // --- smoothness: median distance between the resampled stroke and its own smoothed copy
        float[] smoothed = smooth(player, PLAYER_SAMPLES);
        float[] dev = new float[PLAYER_SAMPLES];
        for (int i = 0; i < PLAYER_SAMPLES; i++) {
            float dx = player[i * 2] - smoothed[i * 2];
            float dy = player[i * 2 + 1] - smoothed[i * 2 + 1];
            dev[i] = (float) Math.sqrt(dx * dx + dy * dy);
        }
        r.roughness = median(dev);
        r.smooth = clamp01(1f - r.roughness / ROUGH_TOL);

        // --- finish: release point near the sample end + length ratio close to 1
        float ex = rawPts[rawPts.length - 2];
        float ey = rawPts[rawPts.length - 1];
        r.endDist = dist(ex, ey, refSamples[(REF_SAMPLES - 1) * 2], refSamples[(REF_SAMPLES - 1) * 2 + 1]);
        float endScore = clamp01(1f - r.endDist / END_TOL);
        r.lengthRatio = rawLen / Math.max(1e-5f, refLen);
        float lenScore = clamp01(1f - Math.abs(r.lengthRatio - 1f) / 0.5f);
        r.finish = 0.70f * endScore + 0.30f * lenScore;

        r.score = 100f * (0.52f * r.shape + 0.22f * r.smooth + 0.26f * r.finish);
        r.grade = gradeFor(r.score);

        // --- style features (used for the unpredictable epithet bias, not for the score)
        r.speed = rawLen / r.duration;
        float[] rb = bbox(refFlat);
        float[] pb = bbox(rawPts);
        float refDiag = diag(rb);
        r.sizeRatio = diag(pb) / Math.max(1e-4f, refDiag);
        return r;
    }

    // =========================================================================
    // Geometry helpers (public for tests / UI)
    // =========================================================================

    public static float[] flatten(float[][] pts) {
        float[] out = new float[pts.length * 2];
        for (int i = 0; i < pts.length; i++) {
            out[i * 2] = pts[i][0];
            out[i * 2 + 1] = pts[i][1];
        }
        return out;
    }

    public static float polylineLength(float[] pts) {
        float len = 0f;
        for (int i = 2; i < pts.length; i += 2) {
            len += dist(pts[i - 2], pts[i - 1], pts[i], pts[i + 1]);
        }
        return len;
    }

    /** Resamples an open polyline into {@code n} points evenly spaced by arc length. */
    public static float[] resample(float[] pts, int n) {
        int count = pts.length / 2;
        float[] out = new float[n * 2];
        if (count == 0) return out;
        if (count == 1) {
            for (int i = 0; i < n; i++) {
                out[i * 2] = pts[0];
                out[i * 2 + 1] = pts[1];
            }
            return out;
        }
        float total = polylineLength(pts);
        if (total <= 1e-7f) {
            for (int i = 0; i < n; i++) {
                out[i * 2] = pts[0];
                out[i * 2 + 1] = pts[1];
            }
            return out;
        }
        float step = total / (n - 1);
        int seg = 1;
        float segStart = 0f;
        float segLen = dist(pts[0], pts[1], pts[2], pts[3]);
        for (int i = 0; i < n; i++) {
            float target = Math.min(total, i * step);
            while (seg < count - 1 && segStart + segLen < target) {
                segStart += segLen;
                seg++;
                segLen = dist(pts[(seg - 1) * 2], pts[(seg - 1) * 2 + 1], pts[seg * 2], pts[seg * 2 + 1]);
            }
            float u = segLen <= 1e-7f ? 0f : clamp01((target - segStart) / segLen);
            out[i * 2] = lerp(pts[(seg - 1) * 2], pts[seg * 2], u);
            out[i * 2 + 1] = lerp(pts[(seg - 1) * 2 + 1], pts[seg * 2 + 1], u);
        }
        return out;
    }

    /** Distance from a point to an open polyline (flattened x,y pairs). */
    public static float distToPolyline(float x, float y, float[] pts) {
        int count = pts.length / 2;
        if (count == 0) return Float.MAX_VALUE;
        if (count == 1) return dist(x, y, pts[0], pts[1]);
        float best = Float.MAX_VALUE;
        for (int i = 1; i < count; i++) {
            float ax = pts[(i - 1) * 2], ay = pts[(i - 1) * 2 + 1];
            float bx = pts[i * 2], by = pts[i * 2 + 1];
            float vx = bx - ax, vy = by - ay;
            float wx = x - ax, wy = y - ay;
            float vv = vx * vx + vy * vy;
            float t = vv <= 1e-9f ? 0f : clamp01((wx * vx + wy * vy) / vv);
            float px = ax + vx * t, py = ay + vy * t;
            float dx = x - px, dy = y - py;
            float d2 = dx * dx + dy * dy;
            if (d2 < best) best = d2;
        }
        return (float) Math.sqrt(best);
    }

    /** 5-point binomial smoothing with clamped ends (keeps open ends in place). */
    private static float[] smooth(float[] pts, int n) {
        float[] out = new float[n * 2];
        for (int i = 0; i < n; i++) {
            float sx = 0f, sy = 0f;
            int wsum = 0;
            for (int k = -2; k <= 2; k++) {
                int j = Math.max(0, Math.min(n - 1, i + k));
                int w = 3 - Math.abs(k);
                sx += pts[j * 2] * w;
                sy += pts[j * 2 + 1] * w;
                wsum += w;
            }
            out[i * 2] = sx / wsum;
            out[i * 2 + 1] = sy / wsum;
        }
        return out;
    }

    private static float[] bbox(float[] pts) {
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (int i = 0; i < pts.length; i += 2) {
            minX = Math.min(minX, pts[i]);
            maxX = Math.max(maxX, pts[i]);
            minY = Math.min(minY, pts[i + 1]);
            maxY = Math.max(maxY, pts[i + 1]);
        }
        return new float[]{minX, minY, maxX, maxY};
    }

    private static float diag(float[] b) {
        return dist(b[0], b[1], b[2], b[3]);
    }

    private static float median(float[] values) {
        float[] copy = Arrays.copyOf(values, values.length);
        Arrays.sort(copy);
        int n = copy.length;
        if (n == 0) return 0f;
        return (n & 1) == 1 ? copy[n / 2] : 0.5f * (copy[n / 2 - 1] + copy[n / 2]);
    }

    private static float dist(float x1, float y1, float x2, float y2) {
        float dx = x1 - x2, dy = y1 - y2;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }
}
