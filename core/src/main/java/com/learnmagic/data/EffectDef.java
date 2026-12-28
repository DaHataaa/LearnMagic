package com.learnmagic.data;

/** Status effect definition. Loaded from data/effects.json. */
public final class EffectDef {
    public String id;
    public String nameKey;
    /** "dot" (damage over time), "slow", "stun" or "instant" (knockback). */
    public String kind;
    public float duration;
    public float tickInterval;
    public float dps;
    public float speedMult = 1f;
    /** Instant force for "instant" effects. */
    public float force;
    public String color;

    public boolean isDot() {
        return "dot".equals(kind);
    }

    public boolean isSlow() {
        return "slow".equals(kind);
    }

    public boolean isStun() {
        return "stun".equals(kind);
    }

    public boolean isInstant() {
        return "instant".equals(kind);
    }
}
