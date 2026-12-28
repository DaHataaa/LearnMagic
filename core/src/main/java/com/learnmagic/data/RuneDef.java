package com.learnmagic.data;

/**
 * Combat rune definition: drawn in battle (keys 3/4) along a contour while the
 * world is slowed. Loaded from data/runes.json.
 */
public final class RuneDef {
    public String id;
    public String element;
    /** "element", "common" or "dark". */
    public String kind;
    public String nameKey;
    public String descKey;
    /** "lance" (piercing projectile) or "nova" (burst around the hero). */
    public String archetype;
    public String fx;
    public float manaCost;
    public float damage;
    public float speed;
    public float radius;
    public float lifetime;
    public float explosionRadius;
    public float knockback;
    public int pierce;
    public String sprite;
    public float spriteScale = 1f;
    public String effect;
    public float effectChance;
    public float effectDuration;
    /** Real-time seconds allowed for drawing. */
    public float timeLimit;
    /** Combined accuracy/speed score needed to succeed. */
    public float threshold;
    /** Contour polyline in normalized 0..1 coordinates, y up. */
    public float[][] glyph;
}
