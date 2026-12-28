package com.learnmagic.sandbox;

import com.learnmagic.data.EnemyDef;

/** Runtime instance of an enemy archetype. Position is the visual centre. */
public final class Enemy {
    public static final int IDLE = 0;
    public static final int CHASE = 1;
    public static final int WINDUP = 2;
    public static final int RECOVER = 3;

    public EnemyDef def;
    public float x;
    public float y;
    public float homeX;
    public float homeY;
    public float hp;
    public float maxHp;
    public float radius;
    public boolean alive;

    public final StatusSet statuses = new StatusSet();

    public int state = IDLE;
    public float stateTimer;
    public float cooldown;
    public float windupTotal;
    public float windupFxAccum;
    public float hitFlash;
    public float hpShowTimer;
    public float animTime;
    public float burnFxAccum;
    public float knockVx;
    public float knockVy;
    public float strafeSign = 1f;

    public int packIndex;
    public int animOffset;

    public void resetAt(float x, float y, EnemyDef def, int packIndex, int animOffset) {
        this.def = def;
        this.x = x;
        this.y = y;
        this.homeX = x;
        this.homeY = y;
        this.maxHp = def.maxHp;
        this.hp = def.maxHp;
        this.radius = def.radius;
        this.packIndex = packIndex;
        this.animOffset = animOffset;
        this.alive = true;
        this.state = IDLE;
        this.stateTimer = 0f;
        this.cooldown = 0f;
        this.windupTotal = def.windup;
        this.windupFxAccum = 0f;
        this.hitFlash = 0f;
        this.hpShowTimer = 0f;
        this.animTime = 0f;
        this.burnFxAccum = 0f;
        this.knockVx = 0f;
        this.knockVy = 0f;
        this.strafeSign = (animOffset % 2 == 0) ? 1f : -1f;
        this.statuses.clear();
    }
}
