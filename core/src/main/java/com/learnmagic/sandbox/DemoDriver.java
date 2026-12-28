package com.learnmagic.sandbox;

import com.badlogic.gdx.math.MathUtils;
import com.learnmagic.data.RuneDef;

/**
 * Dev-only autopilot used by --demo and the screenshot harness. Feeds the same
 * InputState as real controls: kites enemies, casts quick/charged spells,
 * switches slots, dashes and occasionally traces combat runes on-contour.
 */
public final class DemoDriver {
    private final InputState in = new InputState();
    private final SandboxWorld world;

    private float t;
    private float castTimer = 0.7f;
    private float switchTimer = 6f;
    private float runeCooldown = 4.0f;
    private float dashTimer = 2.2f;
    private float strafeSign = 1f;
    private float strafeFlip = 6f;
    private int castCounter;

    private boolean charging;
    private float chargeTime;
    private float chargeDuration = 0.65f;

    private int runeSlot = -1;
    private float runeDrawDuration = 1.5f;
    private int runeFrames;
    private float jitterSeed;

    public DemoDriver(SandboxWorld world) {
        this.world = world;
    }

    public InputState update(float dt, SandboxWorld w) {
        t += dt;
        in.clearEdges();
        in.runeHeld = -1;
        in.pointerHeld = false;
        in.chargeHeld = false;
        in.moveX = 0f;
        in.moveY = 0f;
        in.aimWorldX = w.aimX;
        in.aimWorldY = w.aimY;

        Player p = w.player;
        if (w.dead) {
            charging = false;
            runeSlot = -1;
            return in;
        }

        float px = p.pos.x;
        float py = p.pos.y + 6f;
        Enemy target = w.nearestEnemy(px, py, 420f);
        float aimX;
        float aimY;
        if (target != null) {
            aimX = target.x;
            aimY = target.y + 1f;
        } else {
            aimX = px + MathUtils.cos(p.facing) * 60f;
            aimY = py + MathUtils.sin(p.facing) * 60f;
        }

        // ---- rune tracing (overrides aim: the pointer follows the contour) ----
        if (runeSlot >= 0) {
            if (w.runeDrawing != null) {
                RuneDrawing rd = w.runeDrawing;
                if (rd.slot != runeSlot) {
                    runeSlot = -1;
                } else {
                    float progress = Math.min(1f, (rd.elapsed + dt) / runeDrawDuration);
                    float[] pt = pointOnPath(rd.rune.glyph, progress);
                    // tiny natural wobble so the traced stroke is not mathematically perfect
                    float jx = MathUtils.sin(progress * 23f + jitterSeed) * 0.012f;
                    float jy = MathUtils.cos(progress * 19f + jitterSeed) * 0.012f;
                    in.aimWorldX = rd.worldX(pt[0] + jx);
                    in.aimWorldY = rd.worldY(pt[1] + jy);
                    in.runeHeld = runeSlot;
                    in.pointerHeld = true;
                    in.moveX = 0f;
                    in.moveY = 0f;
                    if (progress >= 1f) {
                        // release LMB (and the rune key): the world evaluates the rune
                        in.pointerHeld = false;
                        in.runeHeld = -1;
                        runeSlot = -1;
                        runeFrames = 0;
                        runeCooldown = 7.5f + (castCounter % 3) * 1.5f;
                        castTimer = 0.5f;
                    }
                    return in;
                }
            } else {
                runeFrames++;
                if (runeFrames > 2) {
                    // start was rejected (e.g. not enough mana) or rune already finished
                    runeSlot = -1;
                    runeFrames = 0;
                    runeCooldown = 2f;
                } else {
                    in.runeHeld = runeSlot;
                    in.pointerHeld = true;
                    in.aimWorldX = aimX;
                    in.aimWorldY = aimY;
                    return in;
                }
            }
        }

        in.aimWorldX = aimX;
        in.aimWorldY = aimY;

        // ---- movement: orbit / kite around the nearest enemy ----
        float mx;
        float my;
        if (target != null) {
            float dx = target.x - px;
            float dy = target.y - py;
            float dist = Math.max(0.001f, (float) Math.sqrt(dx * dx + dy * dy));
            float nx = dx / dist;
            float ny = dy / dist;
            strafeFlip -= dt;
            if (strafeFlip <= 0f) {
                strafeFlip = 4f + (t % 3f);
                strafeSign = -strafeSign;
            }
            float radial = MathUtils.clamp((dist - 82f) / 38f, -1f, 1f);
            if (dist < 42f) radial = -1f;
            mx = nx * radial - ny * strafeSign * 0.85f;
            my = ny * radial + nx * strafeSign * 0.85f;
        } else {
            // stroll around the stone circle
            float ox = w.arena.centerX + MathUtils.cos(t * 0.55f) * 56f;
            float oy = w.arena.centerY + MathUtils.sin(t * 0.4f) * 38f;
            mx = ox - px;
            my = oy - (py - 6f);
        }
        float ml = (float) Math.sqrt(mx * mx + my * my);
        if (ml > 0.05f) {
            mx /= ml;
            my /= ml;
            if (blocked(w, p, mx, my)) {
                float rx = -my;
                float ry = mx;
                if (!blocked(w, p, rx, ry)) {
                    mx = rx;
                    my = ry;
                } else if (!blocked(w, p, -rx, -ry)) {
                    mx = -rx;
                    my = -ry;
                } else {
                    mx = 0f;
                    my = 0f;
                }
            }
        } else {
            mx = 0f;
            my = 0f;
        }
        in.moveX = mx;
        in.moveY = my;

        // ---- switch active spell now and then ----
        switchTimer -= dt;
        if (switchTimer <= 0f && !charging) {
            switchTimer = 7f + (t % 3f);
            in.selectSpell = 1 - p.activeSpell;
        }

        // ---- dash sometimes, especially when something is close ----
        dashTimer -= dt;
        float distToTarget = target == null ? 999f : (float) Math.sqrt((target.x - px) * (target.x - px) + (target.y - py) * (target.y - py));
        if (dashTimer <= 0f && !charging && p.mana > 30f) {
            if (distToTarget < 52f || (t % 9f) < 0.2f) {
                in.dashPressed = true;
                dashTimer = 3.2f + (t % 2f);
            } else {
                dashTimer = 0.3f;
            }
        }

        // ---- casting ----
        if (charging) {
            chargeTime += dt;
            in.chargeHeld = true;
            if (chargeTime >= chargeDuration) {
                charging = false;
                in.chargeHeld = false;
                castTimer = 0.45f + (castCounter % 2) * 0.12f;
            }
            return in;
        }

        runeCooldown -= dt;
        castTimer -= dt;
        if (castTimer <= 0f && target != null) {
            float dist = distToTarget;
            float targetMana = p.mana;
            if (runeCooldown <= 0f && w.runeDrawing == null && dist > 45f && dist < 170f && targetMana > 40f) {
                int slot = (castCounter % 2 == 0) ? 0 : 1;
                RuneDef rd = w.runeDef(slot);
                if (rd != null && targetMana >= rd.manaCost) {
                    runeSlot = slot;
                    runeFrames = 0;
                    runeDrawDuration = MathUtils.clamp(rd.timeLimit * w.mods.runes.traceTimeMul() * 0.55f, 1.25f, 1.7f);
                    jitterSeed = t * 3.1f;
                    in.runeHeld = slot;
                    in.aimWorldX = aimX;
                    in.aimWorldY = aimY;
                    castCounter++;
                    return in;
                }
            }
            if (dist < 190f) {
                if (castCounter % 3 == 2 && targetMana > 30f) {
                    charging = true;
                    chargeTime = 0f;
                    chargeDuration = 0.55f + (castCounter % 2) * 0.15f;
                    in.chargePressed = true;
                    in.chargeHeld = true;
                    castCounter++;
                } else if (targetMana > 12f) {
                    in.quickPressed = true;
                    castCounter++;
                    castTimer = 0.30f + (castCounter % 3) * 0.05f;
                } else {
                    castTimer = 0.4f;
                }
            } else {
                castTimer = 0.25f;
            }
        }
        return in;
    }

    private boolean blocked(SandboxWorld w, Player p, float mx, float my) {
        return w.arena.collides(p.pos.x + mx * 16f, p.pos.y + my * 16f, p.radius + 1.5f);
    }

    /** Point at arc-length fraction {@code t} (0..1) along a normalized polyline. */
    private static float[] pointOnPath(float[][] path, float t) {
        if (path == null || path.length == 0) return new float[]{0.5f, 0.5f};
        if (path.length == 1) return new float[]{path[0][0], path[0][1]};
        float total = 0f;
        for (int i = 1; i < path.length; i++) {
            float dx = path[i][0] - path[i - 1][0];
            float dy = path[i][1] - path[i - 1][1];
            total += (float) Math.sqrt(dx * dx + dy * dy);
        }
        float target = MathUtils.clamp(t, 0f, 1f) * total;
        float acc = 0f;
        for (int i = 1; i < path.length; i++) {
            float dx = path[i][0] - path[i - 1][0];
            float dy = path[i][1] - path[i - 1][1];
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (acc + len >= target || i == path.length - 1) {
                float u = len <= 1e-6f ? 0f : MathUtils.clamp((target - acc) / len, 0f, 1f);
                return new float[]{path[i - 1][0] + dx * u, path[i - 1][1] + dy * u};
            }
            acc += len;
        }
        return new float[]{path[path.length - 1][0], path[path.length - 1][1]};
    }
}
