package com.learnmagic.data;

/** Parameters of the quick (LMB) or charged (RMB) form of a spell. */
public final class SpellStage {
    public float manaCost;
    public float damage;
    public float castTime;
    /** Seconds needed to reach full charge (charged form only). */
    public float chargeTime;
    /** Blast radius for "blast" spells. */
    public float radius;
    /** Max cursor distance from the caster for "blast" spells. */
    public float range;
    /** Projectile speed for "projectile" spells. */
    public float projectileSpeed;
    /** Projectile lifetime in seconds. */
    public float lifetime;
    /** Extra explosion on impact; 0 disables it. */
    public float explosionRadius;
    public float explosionDamage;
    public int pierce;
    public String sprite;
    public float spriteScale = 1f;
    public String effect;
    /** 0..1 probability to apply the effect. */
    public float effectChance;
    public float effectDuration;
}
