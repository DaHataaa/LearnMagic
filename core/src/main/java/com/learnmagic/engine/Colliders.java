package com.learnmagic.engine;

import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;

/**
 * Reusable collision world for circle-shaped agents (the hero, enemies) against
 * axis-aligned rectangles and circles. Movement uses iterative push-out along
 * collider normals so the tangential part of the motion survives: walking
 * diagonally into a tree, lamp or wall slides along it instead of stopping.
 */
public final class Colliders {
    public static final class Rect {
        public float x, y, w, h;
    }

    public static final class Circle {
        public float x, y, r;
    }

    public final float minX, minY, maxX, maxY;
    public final Array<Rect> rects = new Array<>();
    public final Array<Circle> circles = new Array<>();

    public Colliders(float minX, float minY, float maxX, float maxY) {
        this.minX = minX;
        this.minY = minY;
        this.maxX = maxX;
        this.maxY = maxY;
    }

    public Rect addRect(float x, float y, float w, float h) {
        Rect r = new Rect();
        r.x = x;
        r.y = y;
        r.w = w;
        r.h = h;
        rects.add(r);
        return r;
    }

    public Circle addCircle(float x, float y, float radius) {
        Circle c = new Circle();
        c.x = x;
        c.y = y;
        c.r = radius;
        circles.add(c);
        return c;
    }

    /** Overlap test (no movement), useful for AI / projectile checks. */
    public boolean hits(float x, float y, float r) {
        if (x < minX + r || x > maxX - r || y < minY + r || y > maxY - r) return true;
        for (Rect rc : rects) {
            float cx = MathUtils.clamp(x, rc.x, rc.x + rc.w);
            float cy = MathUtils.clamp(y, rc.y, rc.y + rc.h);
            float dx = x - cx, dy = y - cy;
            if (dx * dx + dy * dy < r * r) return true;
        }
        for (Circle c : circles) {
            float dx = x - c.x, dy = y - c.y;
            float min = r + c.r;
            if (dx * dx + dy * dy < min * min) return true;
        }
        return false;
    }

    /** Moves the circle by (dx, dy), then resolves overlaps along normals (up to 4 passes). */
    public void slideMove(Vector2 pos, float dx, float dy, float r) {
        pos.x += dx;
        pos.y += dy;
        for (int iter = 0; iter < 4; iter++) {
            boolean touched = false;
            float nx = MathUtils.clamp(pos.x, minX + r, maxX - r);
            float ny = MathUtils.clamp(pos.y, minY + r, maxY - r);
            if (nx != pos.x || ny != pos.y) {
                pos.x = nx;
                pos.y = ny;
                touched = true;
            }
            for (Rect rc : rects) {
                float cx = MathUtils.clamp(pos.x, rc.x, rc.x + rc.w);
                float cy = MathUtils.clamp(pos.y, rc.y, rc.y + rc.h);
                float ddx = pos.x - cx;
                float ddy = pos.y - cy;
                float d2 = ddx * ddx + ddy * ddy;
                if (d2 >= r * r) continue;
                touched = true;
                if (d2 > 1e-5f) {
                    float d = (float) Math.sqrt(d2);
                    float push = r - d;
                    pos.x += ddx / d * push;
                    pos.y += ddy / d * push;
                } else {
                    // centre inside the rect: leave through the nearest side
                    float left = pos.x - rc.x;
                    float right = rc.x + rc.w - pos.x;
                    float bottom = pos.y - rc.y;
                    float top = rc.y + rc.h - pos.y;
                    float m = Math.min(Math.min(left, right), Math.min(bottom, top));
                    if (m == left) pos.x = rc.x - r;
                    else if (m == right) pos.x = rc.x + rc.w + r;
                    else if (m == bottom) pos.y = rc.y - r;
                    else pos.y = rc.y + rc.h + r;
                }
            }
            for (Circle c : circles) {
                if (pushOutOfCircle(pos, c.x, c.y, c.r, r)) touched = true;
            }
            if (!touched) break;
        }
    }

    private static boolean pushOutOfCircle(Vector2 pos, float cx, float cy, float cr, float r) {
        float dx = pos.x - cx;
        float dy = pos.y - cy;
        float min = cr + r;
        float d2 = dx * dx + dy * dy;
        if (d2 >= min * min) return false;
        if (d2 > 1e-5f) {
            float d = (float) Math.sqrt(d2);
            float push = min - d;
            pos.x += dx / d * push;
            pos.y += dy / d * push;
        } else {
            pos.x = cx;
            pos.y = cy + min;
        }
        return true;
    }
}
