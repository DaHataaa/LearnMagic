package com.learnmagic.engine;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.utils.Array;

/**
 * Scene lighting description: ambient colour (multiplier for everything that
 * is not lit), any number of static point lights, shadow-casting occluders and
 * a pooled per-frame layer for dynamic lights (glowing orbs, projectiles,
 * pulsing portal) and dynamic occluders (the hero, enemies). Call
 * {@link #beginFrame()} once per frame before adding dynamic entries.
 */
public final class Lighting {
    /** Multiplier applied to every world pixel where no light reaches (dusk / night tint). */
    public final Color ambient = new Color(0.44f, 0.45f, 0.62f, 1f);
    /** Static scene lights (lamps, windows, portal, furnace, braziers...). */
    public final Array<Light2D> lights = new Array<>();
    /** Temporary lights added for the current frame only. */
    public final Array<Light2D> dynamic = new Array<>();
    /** Static shadow occluders (buildings, trees, props, NPCs...). */
    public final Array<Occluder> occluders = new Array<>();
    /** Temporary shadow occluders for the current frame (hero, enemies). */
    public final Array<Occluder> dynamicOccluders = new Array<>();

    private final Array<Light2D> lightPool = new Array<>();
    private final Array<Occluder> occluderPool = new Array<>();

    public void setAmbient(float r, float g, float b) {
        ambient.set(r, g, b, 1f);
    }

    /** Adds a static light. */
    public Light2D add(float x, float y, float radius, float r, float g, float b, float intensity) {
        Light2D l = new Light2D(x, y, radius, r, g, b, intensity);
        lights.add(l);
        return l;
    }

    /** Adds a static warm lamp/window light with two-sine flicker. */
    public Light2D addWarm(float x, float y, float radius, float intensity, float flickerSpeed) {
        Light2D l = new Light2D(x, y, radius, 1f, 0.7f, 0.38f, intensity);
        l.flickerSpeed = flickerSpeed;
        l.phase = x * 0.07f + y * 0.03f;
        lights.add(l);
        return l;
    }

    /** Starts a new frame: recycles the previous frame's dynamic lights and occluders. */
    public void beginFrame() {
        for (int i = 0; i < dynamic.size; i++) lightPool.add(dynamic.get(i));
        dynamic.clear();
        for (int i = 0; i < dynamicOccluders.size; i++) occluderPool.add(dynamicOccluders.get(i));
        dynamicOccluders.clear();
    }

    /** Adds a pooled light for the current frame only. Casts shadows unless changed by the caller. */
    public Light2D addDynamic(float x, float y, float radius, float r, float g, float b, float intensity) {
        Light2D l = lightPool.size > 0 ? lightPool.pop() : new Light2D(0f, 0f, 1f, 1f, 1f, 1f, 1f);
        l.x = x;
        l.y = y;
        l.radius = radius;
        l.r = r;
        l.g = g;
        l.b = b;
        l.intensity = intensity;
        l.flickerSpeed = 0f;
        l.phase = 0f;
        l.castShadows = true;
        l.core = Light2D.DEFAULT_CORE;
        l.ignoreTag = null;
        dynamic.add(l);
        return l;
    }

    /** Adds a static solid occluder. Light is blocked behind it (away from the light). */
    public Occluder addCircle(float cx, float cy, float radius) {
        Occluder o = Occluder.circle(cx, cy, radius);
        occluders.add(o);
        return o;
    }

    /** Adds a static axis-aligned occluder (footprint of a building, stall, ...). */
    public Occluder addRect(float x, float y, float w, float h) {
        Occluder o = Occluder.rect(x, y, w, h);
        occluders.add(o);
        return o;
    }

    /** Adds a pooled circle occluder for the current frame only (hero, enemies). */
    public Occluder addDynamicCircle(float cx, float cy, float radius) {
        Occluder o = occluderPool.size > 0 ? occluderPool.pop() : Occluder.circle(0f, 0f, 1f);
        o.setCircle(cx, cy, radius);
        o.enabled = true;
        o.tag = null;
        dynamicOccluders.add(o);
        return o;
    }

    public void clear() {
        lights.clear();
        dynamic.clear();
        occluders.clear();
        dynamicOccluders.clear();
        lightPool.clear();
        occluderPool.clear();
    }
}
