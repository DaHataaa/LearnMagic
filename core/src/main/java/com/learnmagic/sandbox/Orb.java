package com.learnmagic.sandbox;

/** Collectible upgrade orb ("fire"/"water"/"earth"/"air"/"power"/"dark"). */
public final class Orb {
    public float x;
    public float y;
    public float vx;
    public float vy;
    public String kind = "fire";
    public boolean alive = true;
    public boolean magnet;
    public float age;
    public float phase;
    public float magnetSpeed;
    /** Index of the arena item spot this orb came from, or -1 for enemy drops / fallen orbs. */
    public int spot = -1;
}
