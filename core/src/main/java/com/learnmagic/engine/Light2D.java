package com.learnmagic.engine;

import com.badlogic.gdx.math.MathUtils;

/**
 * A point light for the scene lighting pass. The light map is cleared to the
 * scene ambient colour and lights are added on top with a two-lobe soft radial
 * falloff (a wide pool + a hot core for lamps/flames), then the world is
 * multiplied by the light map. Shadow-casting lights are masked by the
 * scene's occluders (see {@link Occluder}), so whatever blocks the light leaves
 * a shadow that only matches the ambient colour.
 */
public final class Light2D {
    /** Fraction of the radius that gets the extra hot-core pass (0 = single soft pass). */
    public static final float DEFAULT_CORE = 0.42f;

    public float x;
    public float y;
    public float radius;
    public float r;
    public float g;
    public float b;
    public float intensity;
    /** 0 = steady, >0 = two-sine warm flicker speed. */
    public float flickerSpeed;
    public float phase;
    /** When true the light is blocked by occluders (street lamps, braziers, orbs, hero...). */
    public boolean castShadows = true;
    /** Radius fraction of the hot core (0 disables the second pass). */
    public float core = DEFAULT_CORE;
    /** Occluders with this exact tag are ignored (owned footprint, self...) — null ignores nobody. */
    public Object ignoreTag;

    public Light2D(float x, float y, float radius, float r, float g, float b, float intensity) {
        this.x = x;
        this.y = y;
        this.radius = radius;
        this.r = r;
        this.g = g;
        this.b = b;
        this.intensity = intensity;
    }

    /** Two-sine flame/lamp flicker in [0.64, 1.0] range, stable phase per light. */
    public float intensityAt(float time) {
        if (flickerSpeed <= 0f) return intensity;
        float f = 0.82f + 0.18f * MathUtils.sin(time * 8.7f * flickerSpeed + phase)
                * MathUtils.sin(time * 5.9f * flickerSpeed + phase * 1.7f);
        return intensity * f;
    }
}
