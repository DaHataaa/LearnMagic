package com.learnmagic.sandbox;

import com.learnmagic.data.EffectDef;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Status effects on an entity. Rules from the design:
 *  - burn (fire) and slow (water) replace each other;
 *  - stagger (earth) and other statuses coexist;
 *  - knockback (air) is an instant impulse handled by the combat code, not stored here.
 */
public final class StatusSet {
    public static final class Active {
        public EffectDef def;
        public float remaining;
        public float tickTimer;
    }

    private final LinkedHashMap<String, Active> active = new LinkedHashMap<>();

    public void apply(EffectDef def, float duration) {
        if (def == null || def.isInstant()) return;
        if (duration <= 0f) duration = def.duration;
        if ("burn".equals(def.id)) active.remove("slow");
        if ("slow".equals(def.id)) active.remove("burn");
        Active a = active.get(def.id);
        if (a == null) {
            a = new Active();
            a.def = def;
            a.remaining = duration;
            a.tickTimer = def.tickInterval > 0f ? def.tickInterval : 0.5f;
            active.put(def.id, a);
        } else {
            a.def = def;
            a.remaining = Math.max(a.remaining, duration);
        }
    }

    /** Advances timers; returns the damage-over-time accumulated during this step. */
    public float update(float dt) {
        float dot = 0f;
        if (active.isEmpty()) return 0f;
        Iterator<Map.Entry<String, Active>> it = active.entrySet().iterator();
        while (it.hasNext()) {
            Active a = it.next().getValue();
            a.remaining -= dt;
            if (a.remaining <= 0f) {
                it.remove();
                continue;
            }
            if (a.def.isDot()) {
                float interval = a.def.tickInterval > 0f ? a.def.tickInterval : 0.5f;
                a.tickTimer -= dt;
                while (a.tickTimer <= 0f) {
                    dot += a.def.dps * interval;
                    a.tickTimer += interval;
                }
            }
        }
        return dot;
    }

    public boolean has(String id) {
        return active.containsKey(id);
    }

    public float remaining(String id) {
        Active a = active.get(id);
        return a == null ? 0f : a.remaining;
    }

    public boolean stunned() {
        for (Active a : active.values()) {
            if (a.def.isStun()) return true;
        }
        return false;
    }

    public float speedMult() {
        float m = 1f;
        for (Active a : active.values()) {
            if (a.def.speedMult < m) m = a.def.speedMult;
        }
        return Math.max(0f, m);
    }

    public Iterable<Active> active() {
        return active.values();
    }

    public void clear() {
        active.clear();
    }
}
