package com.learnmagic.engine;

/**
 * A shape that blocks light in the engine's shadow pass. Rects are axis-aligned
 * world footprints (buildings, stalls); circles are trees, props, pillars and
 * characters. Every shadow-casting light renders the wedges behind occluders
 * into the stencil buffer, so light only reaches what it can actually see.
 */
public final class Occluder {
    public static final int RECT = 0;
    public static final int CIRCLE = 1;

    public final int type;
    public boolean enabled = true;
    /** Optional owner (e.g. a Building) so lights can ignore their own occluder. */
    public Object tag;

    public float x, y, w, h;   // RECT: bottom-left + size
    public float cx, cy, r;    // CIRCLE: centre + radius

    private Occluder(int type) {
        this.type = type;
    }

    public static Occluder rect(float x, float y, float w, float h) {
        Occluder o = new Occluder(RECT);
        o.x = x;
        o.y = y;
        o.w = w;
        o.h = h;
        return o;
    }

    public static Occluder circle(float cx, float cy, float r) {
        Occluder o = new Occluder(CIRCLE);
        o.cx = cx;
        o.cy = cy;
        o.r = r;
        return o;
    }

    Occluder setRect(float x, float y, float w, float h) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        return this;
    }

    Occluder setCircle(float cx, float cy, float r) {
        this.cx = cx;
        this.cy = cy;
        this.r = r;
        return this;
    }
}
