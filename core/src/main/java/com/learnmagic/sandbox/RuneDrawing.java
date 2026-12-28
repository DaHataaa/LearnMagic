package com.learnmagic.sandbox;

import com.learnmagic.data.RuneDef;

import java.util.ArrayList;

/** State of an in-progress combat rune trace (keys 3/4 held). */
public final class RuneDrawing {
    public final RuneDef rune;
    public final int slot;
    public final float originX;
    public final float originY;
    public final float size;
    /** Aim direction captured when tracing started. */
    public final float aimX;
    public final float aimY;
    /** Effective trace time limit (base time limit multiplied by the Rune Tree bonus). */
    public final float timeLimit;
    /** Effective success threshold (0..1) after the Rune Tree "steady hand" reduction. */
    public final float threshold;
    /** World time scale while this rune is being traced (0.5 by default, slower with "focus"). */
    public final float slow;
    /** Real seconds since the rune key was pressed (includes reaching the start point). */
    public float elapsed;
    /** True once the pointer has touched the contour start/end and tracing began. */
    public boolean started;
    /** True once LMB was held during this rune; releasing LMB afterwards finishes the rune. */
    public boolean lmbEngaged;
    public final ArrayList<float[]> points = new ArrayList<>();

    /** Plain rune with its own time limit, threshold and the standard 0.5x tracing slowdown. */
    public RuneDrawing(RuneDef rune, int slot, float originX, float originY, float size, float aimX, float aimY) {
        this(rune, slot, originX, originY, size, aimX, aimY, rune.timeLimit, rune.threshold, 0.5f);
    }

    public RuneDrawing(RuneDef rune, int slot, float originX, float originY, float size, float aimX, float aimY,
                       float timeLimit, float threshold, float slow) {
        this.rune = rune;
        this.slot = slot;
        this.originX = originX;
        this.originY = originY;
        this.size = size;
        this.aimX = aimX;
        this.aimY = aimY;
        this.timeLimit = timeLimit;
        this.threshold = threshold;
        this.slow = slow;
    }

    public float normX(float wx) {
        return (wx - originX) / size + 0.5f;
    }

    public float normY(float wy) {
        return (wy - originY) / size + 0.5f;
    }

    public float worldX(float nx) {
        return originX + (nx - 0.5f) * size;
    }

    public float worldY(float ny) {
        return originY + (ny - 0.5f) * size;
    }

    public void addPointer(float wx, float wy, boolean force) {
        if (points.size() >= 480 || rune.glyph == null || rune.glyph.length < 2) return;
        float nx = Math.max(-0.35f, Math.min(1.35f, normX(wx)));
        float ny = Math.max(-0.35f, Math.min(1.35f, normY(wy)));
        if (!started) {
            // The pen only touches the "paper" near one of the contour's endpoints.
            float[] first = rune.glyph[0];
            float[] last = rune.glyph[rune.glyph.length - 1];
            float df = dist2(nx, ny, first[0], first[1]);
            float dl = dist2(nx, ny, last[0], last[1]);
            float startTol = 0.22f;
            if (Math.min(df, dl) <= startTol * startTol) {
                started = true;
                points.add(df <= dl ? new float[]{first[0], first[1]} : new float[]{last[0], last[1]});
            }
            return;
        }
        if (!force && !points.isEmpty()) {
            float[] last = points.get(points.size() - 1);
            float dx = nx - last[0];
            float dy = ny - last[1];
            if (dx * dx + dy * dy < 0.00032f) return; // < ~0.018 normalized (~1.1 px at 64 px)
        }
        points.add(new float[]{nx, ny});
    }

    private static float dist2(float ax, float ay, float bx, float by) {
        float dx = ax - bx;
        float dy = ay - by;
        return dx * dx + dy * dy;
    }

    public float[][] normalizedPath() {
        float[][] out = new float[points.size()][2];
        for (int i = 0; i < points.size(); i++) {
            float[] p = points.get(i);
            out[i][0] = p[0];
            out[i][1] = p[1];
        }
        return out;
    }

    public float timeLeft() {
        return Math.max(0f, timeLimit - elapsed);
    }
}
