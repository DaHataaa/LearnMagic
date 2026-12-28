package com.learnmagic.gfx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;

/** Tiny immediate-mode drawing helpers for pixel-art UI and world overlays. */
public final class Draw {
    private Draw() {
    }

    public static void rect(SpriteBatch batch, TextureRegion white, float x, float y, float w, float h, Color color) {
        batch.setColor(color);
        batch.draw(white, x, y, w, h);
    }

    /** 1px-ish border (drawn inside the given rect). */
    public static void frame(SpriteBatch batch, TextureRegion white, float x, float y, float w, float h, float t, Color color) {
        rect(batch, white, x, y, w, t, color);
        rect(batch, white, x, y + h - t, w, t, color);
        rect(batch, white, x, y + t, t, h - 2 * t, color);
        rect(batch, white, x + w - t, y + t, t, h - 2 * t, color);
    }

    public static void line(SpriteBatch batch, TextureRegion white, float x1, float y1, float x2, float y2,
                            float thickness, Color color) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len <= 0.0001f) return;
        float angle = MathUtils.atan2(dy, dx) * MathUtils.radiansToDegrees;
        batch.setColor(color);
        batch.draw(white, x1, y1 - thickness * 0.5f, 0f, thickness * 0.5f, len, thickness, 1f, 1f, angle);
    }

    /** Crisp pixel-stepped line (DDA) for rune contours, trails and tactical markers. */
    public static void pixelLine(SpriteBatch batch, TextureRegion white, float x1, float y1, float x2, float y2,
                                 int thickness, Color color) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        int steps = (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dy)));
        if (steps <= 0) {
            rect(batch, white, Math.round(x1) - thickness / 2, Math.round(y1) - thickness / 2, thickness, thickness, color);
            return;
        }
        batch.setColor(color);
        int off = -(thickness / 2);
        int lastX = Integer.MIN_VALUE;
        int lastY = Integer.MIN_VALUE;
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            int px = Math.round(x1 + dx * t) + off;
            int py = Math.round(y1 + dy * t) + off;
            if (px == lastX && py == lastY) continue;
            batch.draw(white, px, py, thickness, thickness);
            lastX = px;
            lastY = py;
        }
    }

    /** Crisp pixel-stepped polyline. */
    public static void pixelPath(SpriteBatch batch, TextureRegion white, float[][] pts, int count, float ox, float oy,
                                 float size, int thickness, Color color) {
        for (int i = 1; i < count; i++) {
            pixelLine(batch, white,
                    ox + (pts[i - 1][0] - 0.5f) * size, oy + (pts[i - 1][1] - 0.5f) * size,
                    ox + (pts[i][0] - 0.5f) * size, oy + (pts[i][1] - 0.5f) * size,
                    thickness, color);
        }
    }

    /** Unfilled circle as a pixel polyline. */
    public static void circle(SpriteBatch batch, TextureRegion white, float cx, float cy, float radius,
                              float thickness, Color color, int segments) {
        float step = MathUtils.PI2 / segments;
        float px = cx + radius;
        float py = cy;
        for (int i = 1; i <= segments; i++) {
            float a = i * step;
            float nx = cx + MathUtils.cos(a) * radius;
            float ny = cy + MathUtils.sin(a) * radius;
            line(batch, white, px, py, nx, ny, thickness, color);
            px = nx;
            py = ny;
        }
    }

    /** Crisp symmetric pixel circle (stamped blocks around the circumference). */
    public static void pixelCircle(SpriteBatch batch, TextureRegion white, float cx, float cy, float radius,
                                   int thickness, Color color) {
        if (radius <= 0.25f) return;
        int t = Math.max(1, thickness);
        int icx = Math.round(cx);
        int icy = Math.round(cy);
        int steps = Math.max(16, Math.min(240, (int) Math.ceil(radius * 5f)));
        int off = -(t / 2);
        int lastX = Integer.MIN_VALUE;
        int lastY = Integer.MIN_VALUE;
        batch.setColor(color);
        for (int i = 0; i < steps; i++) {
            float a = MathUtils.PI2 * i / steps;
            int px = icx + Math.round(MathUtils.cos(a) * radius) + off;
            int py = icy + Math.round(MathUtils.sin(a) * radius) + off;
            if (px == lastX && py == lastY) continue;
            batch.draw(white, px, py, t, t);
            lastX = px;
            lastY = py;
        }
        // close the loop between the last and first stamped block
        int fx = icx + Math.round(radius) + off;
        int fy = icy + off;
        if (fx != lastX || fy != lastY) batch.draw(white, fx, fy, t, t);
        batch.setColor(Color.WHITE);
    }

    /** Filled circle built from horizontal pixel strips (no ShapeRenderer/GL state switch needed). */
    public static void filledCircle(SpriteBatch batch, TextureRegion white, float cx, float cy, float radius, Color color) {
        if (radius <= 0f) return;
        int r = MathUtils.ceil(radius);
        batch.setColor(color);
        for (int dy = -r; dy <= r; dy++) {
            float half = (float) Math.sqrt(Math.max(0f, radius * radius - dy * dy));
            float w = half * 2f;
            if (w < 0.5f) continue;
            batch.draw(white, cx - half, cy + dy, w, 1f);
        }
    }
}
