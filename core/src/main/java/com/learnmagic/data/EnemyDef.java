package com.learnmagic.data;

/** Enemy archetype. Loaded from data/enemies.json. */
public final class EnemyDef {
    public String id;
    public String nameKey;
    /** "melee" or "ranged". */
    public String ai;
    public float maxHp;
    public float speed;
    public float radius;
    public float damage;
    public float aggroRange;
    public float attackRange;
    /** Ranged enemies try to stay at least this far away. */
    public float keepDistance;
    public float windup;
    public float recover;
    public float cooldown;
    public float projectileSpeed;
    public float projectileRadius;
    public float projectileLifetime;
    public String projectileSprite;
    public String sprite;
    public int frames = 1;
    public float animFps = 6f;
    public float drawOffsetY;
    public String orbType;
    public int orbsMin;
    public int orbsMax;
    public float powerOrbChance;
    public String effect;
    public float effectChance;
    public float effectDuration;
}
