package com.learnmagic.sandbox;

import com.badlogic.gdx.utils.Array;

/** A group of enemies that respawns together after all its members die. */
public final class SpawnPack {
    public float x;
    public float y;
    public String[] enemyIds;
    public float respawnDelay = 9f;
    public final Array<Enemy> members = new Array<>();
    public boolean waiting;
    public float respawnTimer;
}
