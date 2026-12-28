package com.learnmagic.sandbox;

import com.badlogic.gdx.utils.Array;

/** Flying projectile (player or enemy owned). */
public final class Projectile {
    public float x;
    public float y;
    public float vx;
    public float vy;
    public float radius;
    public float damage;
    public float life;
    public float maxLife;
    public float explosionRadius;
    public float explosionDamage;
    public float knockback;
    public int pierceLeft;
    public String effectId;
    public float effectDuration;
    public float effectChance;
    public boolean fromPlayer;
    public String sprite;
    public float spriteScale = 1f;
    public boolean alive = true;
    public float trailAccum;
    public int hitCount;
    public final Array<Enemy> alreadyHit = new Array<>(6);
    /** Hex colour for FX (element main colour). */
    public float fr, fg, fb;
}
