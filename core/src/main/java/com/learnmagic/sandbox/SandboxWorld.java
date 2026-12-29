package com.learnmagic.sandbox;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import com.learnmagic.audio.Audio;
import com.learnmagic.core.RunState;
import com.learnmagic.data.EffectDef;
import com.learnmagic.data.ElementDef;
import com.learnmagic.data.EnemyDef;
import com.learnmagic.data.GameData;
import com.learnmagic.data.RuneDef;
import com.learnmagic.data.SpellDef;
import com.learnmagic.data.SpellStage;
import com.learnmagic.gameplay.Loadout;
import com.learnmagic.gameplay.OrbCrafting;
import com.learnmagic.gameplay.PlayerMods;
import com.learnmagic.gameplay.RuneMatcher;
import com.learnmagic.gameplay.RuneMods;
import com.learnmagic.gameplay.WeaponMods;
import com.learnmagic.gfx.Colors;
import com.learnmagic.gfx.Fx;
import com.learnmagic.i18n.Loc;

import java.util.Random;

/**
 * Self-contained combat simulation for the sandbox: hero, enemies, projectiles,
 * orbs, rune drawing, statuses, packs/respawns and all "juice" events. Rendering
 * and raw input live in SandboxScreen / WorldRenderer / Hud.
 */
public final class SandboxWorld {
    public static final float DASH_COST = 10f;
    public static final float DASH_SPEED = 340f;
    public static final float DASH_TIME = 0.15f;
    public static final float DASH_COOLDOWN = 0.36f;
    public static final float RUNE_SIZE = 116f;
    public static final float RUNE_OFFSET_Y = 30f;
    public static final float VIEW_W = 640f;
    public static final float VIEW_H = 360f;

    public final GameData data;
    public final Fx fx;
    public final Audio audio;
    public final Loc loc;
    public final Arena arena;
    public final RunState run;

    public final Player player = new Player();
    /** Build modifiers from the Core Tree + socketed sigils (recomputed on reset). */
    public PlayerMods mods = new PlayerMods();
    public final Array<Enemy> enemies = new Array<>();
    public final Array<SpawnPack> packs = new Array<>();
    public final Array<Projectile> projectiles = new Array<>();
    /** Delayed second detonations of charged blasts (Weapon Tree: "Сдвоенный взрыв"). */
    private final Array<PendingBlast> pendingBlasts = new Array<>();
    /** Alternates the fan side of the twin bolt on quick casts. */
    private int volleySide = 1;
    public final Array<Orb> orbs = new Array<>();
    public RuneDrawing runeDrawing;

    // --- pickup ticker: slots 0..3 = elements in data order, slot 4 = orb of power, slot 5 = dark orb ---
    public static final int PICKUP_SLOTS = 6;
    /** Dark location only: chance that a slain enemy also drops a corrupt dark orb (rough, not balanced). */
    public static final float DARK_DROP_CHANCE = 0.3f;
    public static final float PICKUP_HOLD = 1.5f;
    public final int[] pickupCounts = new int[PICKUP_SLOTS];
    public final float[] pickupTimers = new float[PICKUP_SLOTS];

    public boolean dead;
    public float respawnTimer;
    public float deadTime;

    public float worldTime;
    public float realTime;
    /** 1 normally, 0.5 while tracing a combat rune. */
    public float timeScale = 1f;

    // --- HUD feedback state ---------------------------------------------------
    public String toastText = "";
    public final Color toastColor = new Color(Colors.CREAM);
    public float toastTimer;
    public RuneMatcher.Result lastRune;
    public String lastRuneId = "";
    public float lastRuneTimer;
    public float manaDeniedFlash;
    public float hurtFlash;
    public float respawnFlash;
    /** Ephemeral spell-name caption shown briefly when switching slots (no permanent HUD hints). */
    public String announceKey = "";
    public float announceTimer;

    public float aimX;
    public float aimY;
    /** Camera centre and logical width of the previous frame; keeps the big rune overlay clear of HUD edges. */
    public float viewCenterX = 448f;
    public float viewCenterY = 294f;
    public float viewWidth = 640f;

    private int prevRuneHeld = -1;
    private float runeSparkAccum;
    private float flyTimer;
    private float leafTimer;
    private final Random rng = new Random(0xBEEF);
    private final Vector2 tmp = new Vector2();
    private final Color tmpColor = new Color();

    /**
     * Ultimate wave rune in flight: an expanding ring that damages and pushes every enemy it
     * rolls over once. {@code delay} > 0 keeps the wave dormant for a moment (the "echo" capstone).
     */
    public static final class Wave {
        public float x, y, maxRadius, speed, age, delay, damage, knockback, effectDuration, effectChance;
        public float cr, cg, cb;
        public String effectId;
        public final Array<Enemy> hit = new Array<>();
    }

    public final Array<Wave> waves = new Array<>();

    private static final class PendingBlast {
        final float x, y, radius, damage, effectDuration, effectChance, knockback, cr, cg, cb;
        final String effectId;
        float timer;

        PendingBlast(float x, float y, float radius, float damage, String effectId, float effectDuration, float effectChance,
                     float knockback, float timer, float cr, float cg, float cb) {
            this.x = x;
            this.y = y;
            this.radius = radius;
            this.damage = damage;
            this.effectId = effectId;
            this.effectDuration = effectDuration;
            this.effectChance = effectChance;
            this.knockback = knockback;
            this.timer = timer;
            this.cr = cr;
            this.cg = cg;
            this.cb = cb;
        }
    }

    public SandboxWorld(GameData data, Fx fx, Audio audio, Loc loc, Arena arena, RunState run) {
        this.data = data;
        this.fx = fx;
        this.audio = audio;
        this.loc = loc;
        this.arena = arena;
        this.run = run;
        initWorld(false);
    }

    // =========================================================================
    // Setup / reset
    // =========================================================================

    /** Dev reset (R): restarts the fight and clears the run's orbs. */
    public void reset() {
        initWorld(true);
    }

    private void initWorld(boolean clearOrbs) {
        fx.clear();
        projectiles.clear();
        pendingBlasts.clear();
        waves.clear();
        volleySide = 1;
        orbs.clear();
        packs.clear();
        enemies.clear();

        if (clearOrbs) run.clearOrbs();
        for (int i = 0; i < PICKUP_SLOTS; i++) {
            pickupCounts[i] = 0;
            pickupTimers[i] = 0f;
        }
        dead = false;
        respawnTimer = 0f;
        deadTime = 0f;
        worldTime = 0f;
        timeScale = 1f;
        runeDrawing = null;
        prevRuneHeld = -1;
        runeSparkAccum = 0f;
        flyTimer = 0.2f;
        leafTimer = 0.8f;
        toastTimer = 0f;
        toastText = "";
        lastRune = null;
        lastRuneId = "";
        lastRuneTimer = 0f;
        manaDeniedFlash = 0f;
        hurtFlash = 0f;
        respawnFlash = 0f;
        announceKey = "";
        announceTimer = 0f;

        Player p = player;
        mods = PlayerMods.compute(run);
        p.pos.set(arena.startX, arena.startY);
        p.facing = 0f;
        p.facingDir = 2;
        p.animDir = 2;
        p.elementId = run.elementId;
        // permanent-for-this-run bonuses: Marta's shop and the Core Tree (+ socketed sigils)
        p.maxHp = 100f + Math.max(0, run.bonusMaxHp) + mods.maxHp;
        p.hp = p.maxHp;
        p.maxMana = 100f + Math.max(0, run.bonusMaxMana) + mods.maxMana;
        p.mana = p.maxMana;
        p.manaRegen = 11f * mods.manaRegenMul();
        p.activeSpell = 0;
        p.charging = false;
        p.chargeElapsed = 0f;
        p.dashTimer = 0f;
        p.dashCooldown = 0f;
        p.invuln = 1.0f;
        p.hurtTimer = 0f;
        p.castFlash = 0f;
        p.walkTime = 0f;
        p.moving = false;
        p.knockVx = 0f;
        p.knockVy = 0f;
        p.chargeFxAccum = 0f;
        p.dashFxAccum = 0f;
        p.burnFxAccum = 0f;
        p.statuses.clear();
        // battle loadout picked in the tree screen (slots 1-2 spells, 3-4 runes); repaired from data order
        p.spells.clear();
        for (String id : Loadout.spellIds(run, data)) if (id != null) p.spells.add(id);
        p.runes.clear();
        for (String id : Loadout.runeIds(run, data)) if (id != null) p.runes.add(id);

        aimX = p.pos.x + 40f;
        aimY = p.pos.y + 10f;

        createPacks();

        for (int i = 0; i < arena.itemSpots.size; i++) {
            arena.itemSpots.get(i).timer = 0f;
            spawnSpotOrb(i);
        }
    }

    /** Seconds until a collected floor orb regrows; power and dark orbs take much longer. */
    public static final float SPOT_RESPAWN = 22f;
    public static final float POWER_SPOT_RESPAWN = 75f;
    public static final float DARK_SPOT_RESPAWN = 90f;

    private void spawnSpotOrb(int index) {
        Arena.ItemSpot s = arena.itemSpots.get(index);
        Orb o = spawnOrb(s.x, s.y, s.kind, 0f, 0f);
        if (o != null) o.spot = index;
    }

    /** Floor spots regrow their orbs after a while, so every element stays obtainable. */
    private void updateItemSpots(float dt) {
        for (int i = 0; i < arena.itemSpots.size; i++) {
            Arena.ItemSpot s = arena.itemSpots.get(i);
            if (s.timer <= 0f) continue;
            s.timer -= dt;
            if (s.timer <= 0f) {
                s.timer = 0f;
                spawnSpotOrb(i);
            }
        }
    }

    private void createPacks() {
        int animId = 0;
        for (int i = 0; i < arena.packs.size; i++) {
            Arena.SpawnDef sd = arena.packs.get(i);
            SpawnPack pack = new SpawnPack();
            pack.x = sd.x;
            pack.y = sd.y;
            pack.enemyIds = sd.enemies;
            pack.respawnDelay = sd.respawn;
            packs.add(pack);
            int n = sd.enemies.length;
            for (int j = 0; j < n; j++) {
                Enemy e = new Enemy();
                float a = -MathUtils.PI * 0.5f + j * MathUtils.PI2 / n;
                float ex = sd.x + MathUtils.cos(a) * 13f;
                float ey = sd.y + MathUtils.sin(a) * 13f;
                e.resetAt(ex, ey, data.enemy(sd.enemies[j]), i, animId++);
                pack.members.add(e);
                enemies.add(e);
            }
        }
    }

    private void revivePack(SpawnPack pack, int packIndex) {
        int n = pack.members.size;
        for (int j = 0; j < n; j++) {
            Enemy e = pack.members.get(j);
            int anim = e.animOffset;
            float a = -MathUtils.PI * 0.5f + j * MathUtils.PI2 / n;
            float ex = pack.x + MathUtils.cos(a) * 13f;
            float ey = pack.y + MathUtils.sin(a) * 13f;
            e.resetAt(ex, ey, data.enemy(pack.enemyIds[j]), packIndex, anim);
        }
        pack.waiting = false;
        pack.respawnTimer = 0f;
        fx.respawnBurst(pack.x, pack.y + 6f, Colors.ORANGE);
    }

    // =========================================================================
    // Main update
    // =========================================================================

    public void update(float realDt, InputState in) {
        realDt = Math.min(realDt, 0.05f); // avoid huge steps after a lag spike
        realTime += realDt;
        aimX = in.aimWorldX;
        aimY = in.aimWorldY;

        decay(realDt);
        if (in.selectSpell >= 0 && in.selectSpell < player.spells.size && in.selectSpell != player.activeSpell) {
            player.activeSpell = in.selectSpell;
            if (player.charging) player.charging = false;
            announceKey = data.spell(player.spells.get(player.activeSpell)).nameKey;
            announceTimer = 1.8f;
            audio.play("ui_switch", 0.7f, 0.95f + rng.nextFloat() * 0.1f);
        }

        if (dead) {
            deadTime += realDt;
            respawnTimer -= realDt;
            if (respawnTimer <= 0f) respawn();
            fx.update(realDt * 0.55f);
            timeScale = 1f;
            return;
        }

        updateRune(realDt, in);
        float ts = runeDrawing != null ? runeDrawing.slow : 1f;
        timeScale = ts;
        float dt = realDt * ts;
        worldTime += dt;

        updatePlayer(dt, in);
        updateEnemies(dt);
        separateEnemies();
        updateProjectiles(dt);
        updatePendingBlasts(dt);
        updateWaves(dt);
        updateOrbs(dt);
        updateItemSpots(dt);
        updatePacks(dt);
        updateAmbient(dt);
        fx.update(dt);
    }

    private void decay(float dt) {
        toastTimer = Math.max(0f, toastTimer - dt);
        lastRuneTimer = Math.max(0f, lastRuneTimer - dt);
        manaDeniedFlash = Math.max(0f, manaDeniedFlash - dt);
        hurtFlash = Math.max(0f, hurtFlash - dt);
        respawnFlash = Math.max(0f, respawnFlash - dt);
        announceTimer = Math.max(0f, announceTimer - dt);
        for (int i = 0; i < PICKUP_SLOTS; i++) {
            if (pickupTimers[i] > 0f) {
                pickupTimers[i] -= dt;
                if (pickupTimers[i] <= 0f) {
                    pickupTimers[i] = 0f;
                    pickupCounts[i] = 0;
                }
            }
        }
    }

    private void denyMana() {
        manaDeniedFlash = 0.45f;
        toast(loc.t("ui.notEnoughMana"), Color.valueOf("ff7a6a"));
        audio.play("ui_switch", 0.6f, 0.55f);
    }

    public void toast(String text, Color color) {
        toastText = text;
        toastColor.set(color);
        toastTimer = 1.7f;
    }

    // =========================================================================
    // Combat rune tracing
    // =========================================================================

    private void updateRune(float realDt, InputState in) {
        int held = in.runeHeld;
        if (runeDrawing == null) {
            if (held >= 0 && held < player.runes.size && held != prevRuneHeld) {
                startRune(held);
            }
        } else {
            RuneDrawing rd = runeDrawing;
            boolean tracing = in.pointerHeld;
            if (tracing) {
                rd.lmbEngaged = true;
                int before = rd.points.size();
                rd.addPointer(aimX, aimY, false);
                if (rd.started && rd.points.size() > before) {
                    runeSparkAccum += realDt;
                    while (runeSparkAccum >= 0.025f) {
                        runeSparkAccum -= 0.025f;
                        fx.runeSpark(aimX, aimY, Colors.EMBER);
                    }
                }
            }
            rd.elapsed += realDt;
            // LMB released after being held, rune key released, or the time ran out
            boolean lmbReleased = rd.lmbEngaged && !in.pointerHeld;
            if (lmbReleased || held != rd.slot || rd.elapsed >= rd.timeLimit) {
                finishRune();
            }
        }
        prevRuneHeld = held;
    }

    private void startRune(int slot) {
        RuneDef rune = data.rune(player.runes.get(slot));
        float manaCost = rune.manaCost * mods.manaCostMul();
        if (player.mana + 1e-3f < manaCost) {
            denyMana();
            return;
        }
        player.mana -= manaCost;
        player.charging = false;
        runeSparkAccum = 0f;
        // Bigger rune overlay: keep it clear of the HUD strip (bottom) and the title (top).
        float half = RUNE_SIZE * 0.5f;
        float halfViewW = viewWidth * 0.5f;
        float minX = viewCenterX - halfViewW + 28f + half;
        float maxX = viewCenterX + halfViewW - 28f - half;
        float minY = viewCenterY - VIEW_H * 0.5f + 66f + half;
        float maxY = viewCenterY + VIEW_H * 0.5f - 28f - half;
        float ox = MathUtils.clamp(player.pos.x, minX, Math.max(minX, maxX));
        float oy = MathUtils.clamp(player.pos.y + RUNE_OFFSET_Y, minY, Math.max(minY, maxY));
        RuneMods rm = mods.runes;
        runeDrawing = new RuneDrawing(rune, slot, ox, oy, RUNE_SIZE, MathUtils.cos(player.facing), MathUtils.sin(player.facing),
                rune.timeLimit * rm.traceTimeMul(), rm.threshold(rune.threshold), rm.traceSlow());
        audio.play("rune_draw", 0.9f, 1f);
    }

    private void finishRune() {
        RuneDrawing rd = runeDrawing;
        if (rd == null) return;
        runeDrawing = null;
        RuneMatcher.Result result = RuneMatcher.evaluate(rd.rune.glyph, rd.normalizedPath(), rd.elapsed,
                rd.timeLimit, rd.threshold);
        // the readout and the effect both use the effective power (Rune Tree "perfect stroke" included)
        if (result.success) result.power = mods.runes.runePower(result.power);
        lastRune = result;
        lastRuneId = rd.rune.id;
        lastRuneTimer = 2.8f;

        float cx = player.pos.x;
        float cy = player.pos.y + 10f;
        if (result.success) {
            audio.play("rune_success", 1f, 1f);
            fx.runeSuccess(cx, cy, Colors.EMBER);
            applyRuneEffect(rd, result.power);
        } else {
            audio.play("rune_fail", 0.9f, 1f);
            fx.runeFail(cx, cy);
        }
    }

    private void applyRuneEffect(RuneDrawing rd, float power) {
        RuneDef r = rd.rune;
        ElementDef el = data.visual(r.element);
        Color color = Colors.hex(el.color);
        RuneMods rm = mods.runes;
        float radius = r.radius * mods.radiusMul();
        float dur = mods.effectDuration(r.effect, r.effectDuration);
        if ("lance".equals(r.archetype)) {
            // Rune Tree "Копьё": flight speed, damage, flight distance and the fan of lances capstone
            float dmg = r.damage * power * mods.damageMul() * rm.lanceDmgMul();
            float speed = r.speed * rm.lanceSpeedMul();
            float life = r.lifetime * rm.lanceLifeMul();
            spawnLance(rd, 0f, speed, life, radius, dmg, dur, el, color, 1f);
            if (rm.tripleLance) {
                spawnLance(rd, 0.105f, speed, life, radius * 0.9f, dmg * 0.55f, dur, el, color, 0.9f);
                spawnLance(rd, -0.105f, speed, life, radius * 0.9f, dmg * 0.55f, dur, el, color, 0.9f);
            }
        } else if ("nova".equals(r.archetype)) {
            // Rune Tree "Кольцо": radius, damage, knockback and the second ring capstone
            float dmg = r.damage * power * mods.damageMul() * rm.novaDmgMul() * (rm.secondNova ? 1.2f : 1f);
            float nRadius = radius * rm.novaRadiusMul();
            float knock = r.knockback * rm.novaKnockMul();
            float nx = player.pos.x, ny = player.pos.y + 6f;
            explode(nx, ny, nRadius, dmg, r.effect, dur, r.effectChance, knock, true, color);
            if (rm.secondNova) {
                pendingBlasts.add(new PendingBlast(nx, ny, nRadius, dmg * 0.5f, r.effect, dur, r.effectChance, knock,
                        0.32f, color.r, color.g, color.b));
            }
        } else if ("wave".equals(r.archetype)) {
            // Rune Tree "Волна": the ultimate runes — pure rune craft, not tied to any weapon
            float wDmg = r.damage * power * mods.damageMul() * rm.waveDmgMul();
            float wRadius = radius * rm.waveRadiusMul();
            float wKnock = r.knockback * rm.waveKnockMul();
            float sx = player.pos.x, sy = player.pos.y + 6f;
            spawnWave(sx, sy, wRadius, wDmg, r.effect, dur, r.effectChance, wKnock, color, 0f);
            if (rm.waveEcho) {
                spawnWave(sx, sy, wRadius, wDmg * 0.6f, r.effect, dur, r.effectChance, wKnock * 0.8f, color, 0.34f);
            }
            fx.addShake(0.3f);
            fx.flash(color.r, color.g, color.b, 0.14f, 0.3f);
            audio.play("explosion", 0.9f, 0.82f);
        }
        fx.addShake(0.16f);
    }

    private void spawnWave(float x, float y, float radius, float damage, String effectId, float effectDuration,
                           float effectChance, float knockback, Color color, float delay) {
        Wave w = new Wave();
        w.x = x;
        w.y = y;
        w.maxRadius = Math.max(20f, radius);
        w.speed = Math.max(180f, radius / 0.46f);
        w.age = 0f;
        w.delay = delay;
        w.damage = damage;
        w.knockback = knockback;
        w.effectId = effectId;
        w.effectDuration = effectDuration;
        w.effectChance = effectChance;
        w.cr = color.r;
        w.cg = color.g;
        w.cb = color.b;
        waves.add(w);
    }

    private float waveSparkAccum;

    /** Expanding ultimate waves: the ring hurts and pushes every enemy it reaches, once. */
    private void updateWaves(float dt) {
        waveSparkAccum += dt;
        boolean sparks = waveSparkAccum >= 0.035f;
        if (sparks) waveSparkAccum = 0f;
        for (int i = waves.size - 1; i >= 0; i--) {
            Wave w = waves.get(i);
            if (w.delay > 0f) {
                w.delay -= dt;
                if (w.delay > 0f) continue;
            }
            w.age += dt;
            float r = Math.min(w.maxRadius, w.speed * w.age);
            for (int k = 0; k < enemies.size; k++) {
                Enemy e = enemies.get(k);
                if (!e.alive || w.hit.contains(e, true)) continue;
                float dx = e.x - w.x, dy = e.y - w.y;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                if (d <= r + e.radius + 6f) {
                    w.hit.add(e);
                    // full damage near the hero, slightly less at the very edge of the wave
                    float falloff = 1f - 0.22f * Math.min(1f, d / w.maxRadius);
                    damageEnemy(e, w.damage * falloff, w.x, w.y, w.knockback, w.effectId, w.effectDuration,
                            w.effectChance, false, Colors.CREAM, w.damage >= 24f);
                }
            }
            if (sparks) {
                int n = 5;
                for (int k = 0; k < n; k++) {
                    float a = rng.nextFloat() * MathUtils.PI2;
                    float px = w.x + MathUtils.cos(a) * r;
                    float py = w.y + MathUtils.sin(a) * r * 0.82f + 3f;
                    fx.ambient(px, py, MathUtils.cos(a) * 26f, MathUtils.sin(a) * 18f + 14f, rand(0.22f, 0.55f),
                            rand(1.4f, 2.6f), Math.min(1f, w.cr + 0.25f), Math.min(1f, w.cg + 0.22f),
                            Math.min(1f, w.cb + 0.25f), 0.85f, true);
                }
            }
            if (w.age * w.speed >= w.maxRadius + 26f) waves.removeIndex(i);
        }
    }

    /** One lance of the rune: rotated by {@code angle} radians relative to the captured aim direction. */
    private void spawnLance(RuneDrawing rd, float angle, float speed, float life, float radius, float dmg,
                            float dur, ElementDef el, Color color, float scale) {
        float c = MathUtils.cos(angle), sn = MathUtils.sin(angle);
        float ax = rd.aimX * c - rd.aimY * sn;
        float ay = rd.aimX * sn + rd.aimY * c;
        float ox = player.pos.x, oy = player.pos.y + 7f;
        float hx = ox + ax * 8f, hy = oy + ay * 6f;
        projectiles.add(newProjectile(hx, hy, ax * speed, ay * speed, radius, dmg, life, rd.rune.pierce, 0f, 0f,
                rd.rune.sprite, rd.rune.spriteScale * scale, rd.rune.effect, rd.rune.effectChance, dur, el,
                rd.rune.knockback, true));
        if (angle == 0f) fx.muzzle(ox + ax * 10f, oy + ay * 8f, player.facing, color);
    }

    // =========================================================================
    // Player
    // =========================================================================

    private void updatePlayer(float dt, InputState in) {
        Player p = player;
        p.dashCooldown = Math.max(0f, p.dashCooldown - dt);
        p.invuln = Math.max(0f, p.invuln - dt);
        p.hurtTimer = Math.max(0f, p.hurtTimer - dt);
        p.castFlash = Math.max(0f, p.castFlash - dt);
        p.idleTime += dt;

        float dot = p.statuses.update(dt);
        if (dot > 0f) {
            p.hp -= dot;
            fx.burnNumber(p.pos.x, p.pos.y + 22f, fmt(dot));
            if (p.hp <= 0f) {
                killPlayer();
                return;
            }
        }
        if (p.statuses.has("burn")) {
            p.burnFxAccum += dt;
            while (p.burnFxAccum >= 0.07f) {
                p.burnFxAccum -= 0.07f;
                fx.burnFlame(p.pos.x, p.pos.y + 12f, Colors.ORANGE);
            }
        }

        // mana: only passive regeneration
        p.mana = Math.min(p.maxMana, p.mana + p.manaRegen * dt);

        // aim + facing
        float ax = aimX - p.pos.x;
        float ay = aimY - (p.pos.y + 8f);
        if (ax * ax + ay * ay > 1f) {
            p.facing = MathUtils.atan2(ay, ax);
        }
        p.facingDir = dirFrom(MathUtils.cos(p.facing), MathUtils.sin(p.facing));

        // dash toward cursor
        if (in.dashPressed && p.dashCooldown <= 0f && p.dashTimer <= 0f && runeDrawing == null) {
            float dashCost = DASH_COST * mods.manaCostMul();
            if (p.mana + 1e-3f < dashCost) {
                denyMana();
            } else {
                float dx = aimX - p.pos.x;
                float dy = aimY - (p.pos.y + 6f);
                float len = (float) Math.sqrt(dx * dx + dy * dy);
                if (len < 2f) {
                    dx = MathUtils.cos(p.facing);
                    dy = MathUtils.sin(p.facing);
                    len = 1f;
                }
                p.mana -= dashCost;
                p.dashDirX = dx / len;
                p.dashDirY = dy / len;
                p.dashTimer = DASH_TIME;
                p.dashCooldown = DASH_COOLDOWN * mods.weapon.dashCooldownMul();
                p.dashFxAccum = 0f;
                p.invuln = Math.max(p.invuln, DASH_TIME + 0.08f);
                audio.play("dash", 0.8f, 0.95f + rng.nextFloat() * 0.1f);
                fx.dashDust(p.pos.x, p.pos.y + 5f, p.dashDirX, p.dashDirY);
            }
        }

        // movement
        float mx = in.moveX;
        float my = in.moveY;
        float mlen = (float) Math.sqrt(mx * mx + my * my);
        if (mlen > 1f) {
            mx /= mlen;
            my /= mlen;
            mlen = 1f;
        }
        float moveSpeed = p.speed * p.statuses.speedMult() * mods.moveSpeedMul();
        if (p.charging) moveSpeed *= 0.62f;
        if (runeDrawing != null) moveSpeed *= 0.45f;
        if (p.statuses.stunned()) moveSpeed = 0f;

        float kx = p.knockVx;
        float ky = p.knockVy;
        if (p.dashTimer > 0f) {
            p.dashTimer -= dt;
            p.dashFxAccum += dt;
            while (p.dashFxAccum >= 0.022f) {
                p.dashFxAccum -= 0.022f;
                fx.dashDust(p.pos.x, p.pos.y + 5f, p.dashDirX, p.dashDirY);
            }
            float dashSpeed = DASH_SPEED * mods.weapon.dashDistanceMul();
            moveWithCollision(p.pos, p.dashDirX * dashSpeed * dt + kx * dt, p.dashDirY * dashSpeed * dt + ky * dt, p.radius);
            if (p.dashTimer <= 0f) p.dashTimer = 0f;
        } else {
            p.moving = mlen > 0.05f && moveSpeed > 1f;
            if (p.moving) {
                p.walkTime += dt;
                p.animDir = dirFrom(mx, my);
            } else {
                p.animDir = p.facingDir;
            }
            moveWithCollision(p.pos, (mx * moveSpeed + kx) * dt, (my * moveSpeed + ky) * dt, p.radius);
        }
        float kd = (float) Math.exp(-9f * dt);
        p.knockVx *= kd;
        p.knockVy *= kd;

        // charging (RMB held)
        if (p.charging) {
            SpellDef spell = data.spell(p.spells.get(p.chargingSpell));
            boolean cancel = p.chargingSpell != p.activeSpell || runeDrawing != null;
            if (cancel) {
                p.charging = false;
            } else {
                p.chargeElapsed += dt;
                p.chargeFxAccum += dt;
                ElementDef el = data.visual(spell.element);
                Color c = Colors.hex(el.color);
                float hx = p.pos.x + MathUtils.cos(p.facing) * 8f;
                float hy = p.pos.y + 8f + MathUtils.sin(p.facing) * 8f;
                while (p.chargeFxAccum >= 0.035f) {
                    p.chargeFxAccum -= 0.035f;
                    fx.chargeMote(p.pos.x, p.pos.y + 8f, hx, hy, c);
                }
                if (!in.chargeHeld) {
                    p.charging = false;
                    float full = chargeTime(spell);
                    p.chargeFull = full;
                    float power = 0.55f + 0.45f * Math.min(1f, p.chargeElapsed / full);
                    castSpell(spell, true, power);
                } else {
                    p.chargeFull = chargeTime(spell);
                }
            }
        }
        if (in.chargePressed && !p.charging && runeDrawing == null && !p.statuses.stunned()) {
            SpellDef spell = data.spell(p.spells.get(p.activeSpell));
            if (p.mana + 1e-3f < spell.charged.manaCost * mods.manaCostMul()) {
                denyMana();
            } else {
                p.charging = true;
                p.chargingSpell = p.activeSpell;
                p.chargeElapsed = 0f;
                p.chargeFxAccum = 0f;
                p.chargeFull = chargeTime(spell);
                audio.play("charge_up", 0.55f, 0.95f + rng.nextFloat() * 0.1f);
            }
        }
        if (in.quickPressed && !p.charging && runeDrawing == null && !p.statuses.stunned()) {
            SpellDef spell = data.spell(p.spells.get(p.activeSpell));
            castSpell(spell, false, 1f);
        }
    }

    /** Full charge time of the spell's charged form with the current cast speed bonuses. */
    public float chargeTime(SpellDef spell) {
        return Math.max(0.05f, spell.charged.chargeTime / mods.castSpeedMul());
    }

    private void castSpell(SpellDef spell, boolean charged, float chargePower) {
        Player p = player;
        SpellStage st = charged ? spell.charged : spell.quick;
        float cost = st.manaCost * mods.manaCostMul();
        if (p.mana + 1e-3f < cost) {
            denyMana();
            return;
        }
        p.mana -= cost;
        p.castFlash = 0.12f;
        ElementDef el = data.visual(spell.element);
        Color color = Colors.hex(el.color);
        float originX = p.pos.x;
        float originY = p.pos.y + 7f;
        float dx = aimX - originX;
        float dy = aimY - originY;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        float dirX = MathUtils.cos(p.facing);
        float dirY = MathUtils.sin(p.facing);
        float hx = originX + dirX * 7f;
        float hy = originY + dirY * 7f;

        float effDur = mods.effectDuration(st.effect, st.effectDuration);
        WeaponMods wm = mods.weapon;
        float chance = st.effectChance;
        float dmgMul = mods.damageMul() * (charged ? wm.chargedDmgMul() : wm.quickDmgMul());
        if ("projectile".equals(spell.archetype)) {
            float dmg = st.damage * chargePower * dmgMul;
            float radius = st.radius * mods.radiusMul() * (charged ? (0.88f + 0.12f * chargePower) : 1f);
            float speed = st.projectileSpeed * wm.projSpeedMul();
            float explRad = st.explosionRadius * mods.radiusMul() * wm.explRadiusMul();
            float explDmg = st.explosionDamage * chargePower * dmgMul;
            float knock = (charged ? 95f : 45f) * wm.knockbackMul();
            int pierce = st.pierce + wm.pierce;
            Projectile pr = newProjectile(hx, hy, dirX * speed, dirY * speed,
                    radius, dmg, st.lifetime, pierce, explRad, explDmg,
                    st.sprite, st.spriteScale, st.effect, chance, effDur, el, knock, true);
            projectiles.add(pr);
            if (!charged && wm.secondBolt) {
                // «Двойная искра»: a lighter second bolt fans out to the other side on every quick cast
                volleySide = -volleySide;
                float ang = p.facing + 0.13f * volleySide;
                float sx = MathUtils.cos(ang), sy = MathUtils.sin(ang);
                projectiles.add(newProjectile(originX + sx * 7f, originY + sy * 7f, sx * speed, sy * speed, radius * 0.88f,
                        dmg * 0.65f, st.lifetime, pierce, explRad, explDmg * 0.65f,
                        st.sprite, st.spriteScale * 0.88f, st.effect, chance, effDur, el, knock * 0.65f, true));
            }
            fx.muzzle(hx, hy, p.facing, color);
        } else if ("blast".equals(spell.archetype)) {
            float range = st.range * wm.blastRangeMul();
            float tx;
            float ty;
            if (len > 0.5f) {
                float clamp = Math.min(len, range);
                tx = originX + dx / len * clamp;
                ty = originY + dy / len * clamp;
            } else {
                tx = originX + dirX * range * 0.5f;
                ty = originY + dirY * range * 0.5f;
            }
            float dmg = st.damage * chargePower * dmgMul;
            float radius = st.radius * mods.radiusMul() * wm.blastRadiusMul() * (charged ? (0.82f + 0.18f * chargePower) : 1f);
            float knock = 70f * wm.knockbackMul();
            fx.muzzle(hx, hy, p.facing, color);
            explode(tx, ty, radius, dmg, st.effect, effDur, chance, knock, true, color);
            if (charged && wm.secondBlast) {
                // «Сдвоенный взрыв»: a delayed second detonation at a bit over half damage
                pendingBlasts.add(new PendingBlast(tx, ty, radius, dmg * 0.55f, st.effect, effDur, chance, knock,
                        0.3f, color.r, color.g, color.b));
            }
        }

        if (charged) {
            audio.play("cast_charged", 0.9f, 0.95f + rng.nextFloat() * 0.1f);
        } else {
            audio.play("cast_quick", 0.7f, 0.94f + rng.nextFloat() * 0.12f);
        }
    }

    private Projectile newProjectile(float x, float y, float vx, float vy, float radius, float damage, float lifetime,
                                     int pierce, float explosionRadius, float explosionDamage, String sprite, float scale,
                                     String effectId, float effectChance, float effectDuration, ElementDef element,
                                     float knockback, boolean fromPlayer) {
        Projectile pr = new Projectile();
        pr.x = x;
        pr.y = y;
        pr.vx = vx;
        pr.vy = vy;
        pr.radius = radius;
        pr.damage = damage;
        pr.life = lifetime;
        pr.maxLife = lifetime;
        pr.pierceLeft = pierce;
        pr.explosionRadius = explosionRadius;
        pr.explosionDamage = explosionDamage;
        pr.sprite = sprite;
        pr.spriteScale = scale;
        pr.effectId = effectId;
        pr.effectChance = effectChance;
        pr.effectDuration = effectDuration;
        pr.knockback = knockback;
        pr.fromPlayer = fromPlayer;
        Color c = Colors.hex(element.color);
        pr.fr = c.r;
        pr.fg = c.g;
        pr.fb = c.b;
        return pr;
    }

    // =========================================================================
    // Enemies
    // =========================================================================

    private void updateEnemies(float dt) {
        Player p = player;
        float px = p.pos.x;
        float py = p.pos.y + 6f;
        for (int i = 0; i < enemies.size; i++) {
            Enemy e = enemies.get(i);
            if (!e.alive) continue;
            e.animTime += dt;
            e.cooldown = Math.max(0f, e.cooldown - dt);
            e.hitFlash = Math.max(0f, e.hitFlash - dt);
            e.hpShowTimer = Math.max(0f, e.hpShowTimer - dt);

            float dot = e.statuses.update(dt);
            if (dot > 0f) {
                e.hp -= dot;
                e.hpShowTimer = Math.max(e.hpShowTimer, 1.1f);
                fx.burnNumber(e.x, e.y + 9f, fmt(dot));
                if (e.hp <= 0f) {
                    killEnemy(e, false);
                    continue;
                }
            }
            if (e.statuses.has("burn")) {
                e.burnFxAccum += dt;
                while (e.burnFxAccum >= 0.07f) {
                    e.burnFxAccum -= 0.07f;
                    fx.burnFlame(e.x, e.y + 2f, Colors.ORANGE);
                }
            }

            // knockback impulse
            if (Math.abs(e.knockVx) + Math.abs(e.knockVy) > 0.5f) {
                float nx = e.x + e.knockVx * dt;
                float ny = e.y + e.knockVy * dt;
                if (!arena.collides(nx, e.y, e.radius)) e.x = nx;
                if (!arena.collides(e.x, ny, e.radius)) e.y = ny;
                float kd = (float) Math.exp(-8f * dt);
                e.knockVx *= kd;
                e.knockVy *= kd;
            }

            // stunned: interrupt windup, skip AI
            if (e.statuses.stunned()) {
                if (e.state == Enemy.WINDUP) {
                    e.state = Enemy.RECOVER;
                    e.stateTimer = 0.3f;
                    e.cooldown = Math.max(e.cooldown, 0.45f);
                }
                continue;
            }

            float dx = px - e.x;
            float dy = py - e.y;
            float dist = (float) Math.sqrt(dx * dx + dy * dy);
            float speed = e.def.speed * e.statuses.speedMult();

            if (dead) {
                // player is down: enemies just calm down
                if (e.state == Enemy.WINDUP) {
                    e.state = Enemy.RECOVER;
                    e.stateTimer = 0.3f;
                }
                continue;
            }

            if ("ranged".equals(e.def.ai)) {
                updateRanged(e, dx, dy, dist, speed, dt);
            } else {
                updateMelee(e, dx, dy, dist, speed, dt);
            }
        }
    }

    private void updateMelee(Enemy e, float dx, float dy, float dist, float speed, float dt) {
        EnemyDef def = e.def;
        switch (e.state) {
            case Enemy.IDLE:
                if (dist < def.aggroRange) e.state = Enemy.CHASE;
                break;
            case Enemy.CHASE:
                if (dist > def.aggroRange * 1.65f) {
                    e.state = Enemy.IDLE;
                    break;
                }
                if (dist <= def.attackRange + 3f) {
                    e.state = Enemy.WINDUP;
                    e.stateTimer = def.windup;
                    e.windupTotal = def.windup;
                    e.windupFxAccum = 0f;
                } else if (dist > 0.001f) {
                    moveEnemy(e, dx / dist * speed, dy / dist * speed, dt);
                }
                break;
            case Enemy.WINDUP:
                e.stateTimer -= dt;
                e.windupFxAccum += dt;
                while (e.windupFxAccum >= 0.07f) {
                    e.windupFxAccum -= 0.07f;
                    fx.ambient(e.x + rand(-4f, 4f), e.y + 4f + rand(-2f, 2f), rand(-6f, 6f), rand(10f, 22f),
                            0.3f, 2f, 1f, 0.6f, 0.25f, 0.9f, true);
                }
                if (e.stateTimer <= 0f) {
                    // lunge slightly toward the hero, then strike
                    Player p = player;
                    float cx = p.pos.x;
                    float cy = p.pos.y + 6f;
                    float ddx = cx - e.x;
                    float ddy = cy - e.y;
                    float dd = (float) Math.sqrt(ddx * ddx + ddy * ddy);
                    if (dd <= def.attackRange + 10f) {
                        moveEnemy(e, ddx / Math.max(0.001f, dd) * 90f, ddy / Math.max(0.001f, dd) * 90f, 0.08f);
                        fx.impact(cx - ddx / Math.max(0.001f, dd) * 6f, cy - ddy / Math.max(0.001f, dd) * 6f, Colors.FLAME);
                        damagePlayer(def.damage, e.x, e.y, def.effect, def.effectDuration, def.effectChance, 70f);
                    }
                    e.state = Enemy.RECOVER;
                    e.stateTimer = def.recover;
                }
                break;
            case Enemy.RECOVER:
            default:
                e.stateTimer -= dt;
                if (e.stateTimer <= 0f) e.state = Enemy.CHASE;
                break;
        }
    }

    private void updateRanged(Enemy e, float dx, float dy, float dist, float speed, float dt) {
        EnemyDef def = e.def;
        float nd = Math.max(dist, 0.001f);
        switch (e.state) {
            case Enemy.IDLE:
                if (dist < def.aggroRange) e.state = Enemy.CHASE;
                break;
            case Enemy.CHASE:
                if (dist > def.aggroRange * 1.65f) {
                    e.state = Enemy.IDLE;
                    break;
                }
                float vx = 0f;
                float vy = 0f;
                if (dist > def.attackRange) {
                    vx = dx / nd * speed;
                    vy = dy / nd * speed;
                } else if (dist < def.keepDistance) {
                    vx = -dx / nd * speed;
                    vy = -dy / nd * speed;
                } else {
                    vx = -dy / nd * speed * 0.42f * e.strafeSign;
                    vy = dx / nd * speed * 0.42f * e.strafeSign;
                    if (rng.nextFloat() < dt * 0.5f) e.strafeSign = -e.strafeSign;
                }
                moveEnemy(e, vx, vy, dt);
                if (dist <= def.attackRange && e.cooldown <= 0f) {
                    e.state = Enemy.WINDUP;
                    e.stateTimer = def.windup;
                    e.windupTotal = def.windup;
                    e.windupFxAccum = 0f;
                }
                break;
            case Enemy.WINDUP:
                e.stateTimer -= dt;
                e.windupFxAccum += dt;
                while (e.windupFxAccum >= 0.05f) {
                    e.windupFxAccum -= 0.05f;
                    fx.chargeMote(e.x, e.y, e.x, e.y, Colors.ORANGE);
                }
                if (e.stateTimer <= 0f) {
                    fireEnemyProjectile(e, dx, dy, nd);
                    e.cooldown = def.cooldown;
                    e.state = Enemy.RECOVER;
                    e.stateTimer = def.recover;
                }
                break;
            case Enemy.RECOVER:
            default:
                e.stateTimer -= dt;
                if (e.stateTimer <= 0f) e.state = Enemy.CHASE;
                break;
        }
    }

    private void fireEnemyProjectile(Enemy e, float dx, float dy, float dist) {
        EnemyDef def = e.def;
        ElementDef el = data.element("fire");
        Color c = Colors.hex(el.color);
        float speed = def.projectileSpeed;
        float vx = dx / Math.max(0.001f, dist) * speed;
        float vy = dy / Math.max(0.001f, dist) * speed;
        Projectile pr = newProjectile(e.x, e.y, vx, vy, def.projectileRadius, def.damage, def.projectileLifetime, 0, 0f, 0f,
                def.projectileSprite, 1f, def.effect, def.effectChance, def.effectDuration, el, 0f, false);
        projectiles.add(pr);
        fx.muzzle(e.x, e.y, MathUtils.atan2(vy, vx), c);
        audio.play("cast_quick", 0.35f, 0.62f);
    }

    private void moveEnemy(Enemy e, float vx, float vy, float dt) {
        float nx = e.x + vx * dt;
        float ny = e.y + vy * dt;
        if (!arena.collides(nx, e.y, e.radius)) e.x = nx;
        if (!arena.collides(e.x, ny, e.radius)) e.y = ny;
    }

    private void separateEnemies() {
        int n = enemies.size;
        for (int i = 0; i < n; i++) {
            Enemy a = enemies.get(i);
            if (!a.alive) continue;
            for (int j = i + 1; j < n; j++) {
                Enemy b = enemies.get(j);
                if (!b.alive) continue;
                float dx = b.x - a.x;
                float dy = b.y - a.y;
                float min = a.radius + b.radius + 1.5f;
                float d2 = dx * dx + dy * dy;
                if (d2 >= min * min || d2 < 1e-5f) continue;
                float d = (float) Math.sqrt(d2);
                float push = (min - d) * 0.5f;
                float ux = dx / d;
                float uy = dy / d;
                float ax = a.x - ux * push;
                float ay = a.y - uy * push;
                float bx = b.x + ux * push;
                float by = b.y + uy * push;
                if (!arena.collides(ax, ay, a.radius)) {
                    a.x = ax;
                    a.y = ay;
                }
                if (!arena.collides(bx, by, b.radius)) {
                    b.x = bx;
                    b.y = by;
                }
            }
        }
    }

    // =========================================================================
    // Projectiles, explosions, damage
    // =========================================================================

    private void updateProjectiles(float dt) {
        Player p = player;
        for (int i = projectiles.size - 1; i >= 0; i--) {
            Projectile pr = projectiles.get(i);
            pr.trailAccum += dt;
            while (pr.trailAccum >= 0.028f) {
                pr.trailAccum -= 0.028f;
                tmpColor.set(pr.fr, pr.fg, pr.fb, 1f);
                float sp = (float) Math.sqrt(pr.vx * pr.vx + pr.vy * pr.vy);
                if (sp > 0.01f) {
                    fx.fireTrail(pr.x - pr.vx / sp * 4f + rand(-1.5f, 1.5f), pr.y - pr.vy / sp * 4f + rand(-1.5f, 1.5f), tmpColor);
                }
            }
            pr.life -= dt;
            pr.x += pr.vx * dt;
            pr.y += pr.vy * dt;

            boolean remove = false;

            // world bounds / solid props
            if (pr.life <= 0f || pr.x < 3f || pr.x > Arena.WIDTH - 3f || pr.y < 3f || pr.y > Arena.HEIGHT - 3f
                    || arena.firstSolidHit(pr.x, pr.y, pr.radius * 0.75f) != null) {
                if (pr.explosionRadius > 0f) {
                    explode(pr.x, pr.y, pr.explosionRadius, pr.damage + pr.explosionDamage, pr.effectId, pr.effectDuration,
                            pr.effectChance, pr.knockback, pr.fromPlayer, pr.fr, pr.fg, pr.fb);
                } else {
                    tmpColor.set(pr.fr, pr.fg, pr.fb, 1f);
                    fx.impact(pr.x, pr.y, tmpColor);
                }
                projectiles.removeIndex(i);
                continue;
            }

            if (pr.fromPlayer) {
                for (int k = 0; k < enemies.size; k++) {
                    Enemy e = enemies.get(k);
                    if (!e.alive || pr.alreadyHit.contains(e, true)) continue;
                    float dx = e.x - pr.x;
                    float dy = e.y - pr.y;
                    float rr = pr.radius + e.radius;
                    if (dx * dx + dy * dy > rr * rr) continue;
                    if (pr.explosionRadius > 0f) {
                        explode(pr.x, pr.y, pr.explosionRadius, pr.damage + pr.explosionDamage, pr.effectId, pr.effectDuration,
                                pr.effectChance, pr.knockback, true, pr.fr, pr.fg, pr.fb);
                        remove = true;
                        break;
                    }
                    pr.alreadyHit.add(e);
                    damageEnemy(e, pr.damage, pr.x - pr.vx, pr.y - pr.vy, pr.knockback, pr.effectId, pr.effectDuration,
                            pr.effectChance, true, Colors.CREAM, pr.damage >= 20f);
                    if (pr.pierceLeft > 0) {
                        pr.pierceLeft--;
                    } else {
                        tmpColor.set(pr.fr, pr.fg, pr.fb, 1f);
                        fx.impact(pr.x, pr.y, tmpColor);
                        remove = true;
                        break;
                    }
                }
            } else if (!dead && !p.isInvulnerable()) {
                float dx = p.pos.x - pr.x;
                float dy = (p.pos.y + 6f) - pr.y;
                float rr = pr.radius + p.radius + 2f;
                if (dx * dx + dy * dy <= rr * rr) {
                    tmpColor.set(pr.fr, pr.fg, pr.fb, 1f);
                    fx.impact(pr.x, pr.y, tmpColor);
                    damagePlayer(pr.damage, pr.x - pr.vx, pr.y - pr.vy, pr.effectId, pr.effectDuration, pr.effectChance, 45f);
                    remove = true;
                }
            }
            if (remove) {
                projectiles.removeIndex(i);
            }
        }
    }

    public void explode(float x, float y, float radius, float damage, String effectId, float effectDuration,
                        float effectChance, float knockback, boolean fromPlayer, Color color) {
        explode(x, y, radius, damage, effectId, effectDuration, effectChance, knockback, fromPlayer, color.r, color.g, color.b);
    }

    public void explode(float x, float y, float radius, float damage, String effectId, float effectDuration,
                        float effectChance, float knockback, boolean fromPlayer, float cr, float cg, float cb) {
        // element-tinted explosion: the flash, sparks, embers and rings follow the spell colour
        fx.explosion(x, y, radius, cr, cg, cb);
        audio.play("explosion", 0.85f, 0.92f + rng.nextFloat() * 0.16f);
        if (fromPlayer) {
            for (int i = 0; i < enemies.size; i++) {
                Enemy e = enemies.get(i);
                if (!e.alive) continue;
                float dx = e.x - x;
                float dy = e.y - y;
                float rr = radius + e.radius;
                if (dx * dx + dy * dy <= rr * rr) {
                    damageEnemy(e, damage, x, y, knockback, effectId, effectDuration, effectChance, false, Colors.CREAM, damage >= 24f);
                }
            }
        } else if (!dead) {
            Player p = player;
            float dx = p.pos.x - x;
            float dy = (p.pos.y + 6f) - y;
            float rr = radius + p.radius;
            if (dx * dx + dy * dy <= rr * rr) {
                damagePlayer(damage, x, y, effectId, effectDuration, effectChance, knockback);
            }
        }
    }

    private void updatePendingBlasts(float dt) {
        for (int i = pendingBlasts.size - 1; i >= 0; i--) {
            PendingBlast b = pendingBlasts.get(i);
            b.timer -= dt;
            if (b.timer <= 0f) {
                pendingBlasts.removeIndex(i);
                explode(b.x, b.y, b.radius, b.damage, b.effectId, b.effectDuration, b.effectChance, b.knockback,
                        true, b.cr, b.cg, b.cb);
            }
        }
    }

    private void damageEnemy(Enemy e, float dmg, float srcX, float srcY, float knockback, String effectId,
                             float effectDuration, float effectChance, boolean playSound, Color numberColor, boolean big) {
        if (!e.alive) return;
        e.hp -= dmg;
        e.hitFlash = 0.09f;
        e.hpShowTimer = 2.6f;
        tmpColor.set(numberColor.r, numberColor.g, numberColor.b, 1f);
        fx.damageNumber(e.x, e.y + 10f, fmt(dmg), tmpColor, big);
        fx.impact(e.x, e.y + 2f, tmpColor);
        if (playSound) audio.play("hit_enemy", 0.6f, 0.92f + rng.nextFloat() * 0.18f);
        if (knockback > 0f) {
            float dx = e.x - srcX;
            float dy = e.y - srcY;
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (len > 0.001f) {
                e.knockVx += dx / len * knockback;
                e.knockVy += dy / len * knockback;
            }
        }
        applyEffectToEnemy(e, effectId, effectDuration, effectChance);
        if (e.hp <= 0f) killEnemy(e, false);
    }

    private void applyEffectToEnemy(Enemy e, String effectId, float duration, float chance) {
        if (effectId == null || effectId.isEmpty() || chance <= 0f) return;
        if (chance < 1f && rng.nextFloat() > chance) return;
        EffectDef def = data.effect(effectId);
        if (def == null) return;
        if (def.isInstant()) {
            float dx = e.x - player.pos.x;
            float dy = e.y - (player.pos.y + 6f);
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (len > 0.001f) {
                e.knockVx += dx / len * def.force;
                e.knockVy += dy / len * def.force;
            }
            return;
        }
        e.statuses.apply(def, duration > 0f ? duration : def.duration);
        if (def.isStun() && e.state == Enemy.WINDUP) {
            e.state = Enemy.RECOVER;
            e.stateTimer = 0.3f;
            e.cooldown = Math.max(e.cooldown, 0.45f);
        }
    }

    private void damagePlayer(float dmg, float srcX, float srcY, String effectId, float effectDuration,
                              float effectChance, float knockback) {
        if (dead) return;
        Player p = player;
        if (p.isInvulnerable()) return;
        // armour effects ("guard") scale every hit the hero takes
        dmg *= mods.damageTakenMul();
        p.hp -= dmg;
        p.invuln = 0.55f;
        p.hurtTimer = 0.28f;
        hurtFlash = 0.35f;
        fx.damageNumber(p.pos.x, p.pos.y + 24f, "-" + fmt(dmg), Colors.HP, true);
        fx.impact(p.pos.x, p.pos.y + 9f, Colors.HP);
        fx.addShake(0.3f);
        fx.flash(0.85f, 0.12f, 0.1f, 0.09f, 0.16f);
        audio.play("player_hurt", 0.85f, 0.95f + rng.nextFloat() * 0.12f);
        if (knockback > 0f) {
            float dx = p.pos.x - srcX;
            float dy = (p.pos.y + 6f) - srcY;
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (len > 0.001f) {
                p.knockVx += dx / len * knockback;
                p.knockVy += dy / len * knockback;
            }
        }
        if (effectId != null && !effectId.isEmpty() && effectChance > 0f && (effectChance >= 1f || rng.nextFloat() <= effectChance)) {
            EffectDef def = data.effect(effectId);
            if (def != null) {
                if (def.isInstant()) {
                    float dx = p.pos.x - srcX;
                    float dy = (p.pos.y + 6f) - srcY;
                    float len = (float) Math.sqrt(dx * dx + dy * dy);
                    if (len > 0.001f) {
                        p.knockVx += dx / len * def.force;
                        p.knockVy += dy / len * def.force;
                    }
                } else {
                    p.statuses.apply(def, effectDuration > 0f ? effectDuration : def.duration);
                }
            }
        }
        if (p.hp <= 0f) killPlayer();
    }

    private void killEnemy(Enemy e, boolean byDot) {
        if (!e.alive) return;
        e.alive = false;
        e.hp = 0f;
        e.statuses.clear();
        fx.enemyDeath(e.x, e.y, Colors.ORANGE);
        audio.play("enemy_die", byDot ? 0.45f : 0.75f, 0.9f + rng.nextFloat() * 0.2f);
        EnemyDef def = e.def;
        int count = def.orbsMin + (def.orbsMax > def.orbsMin ? rng.nextInt(def.orbsMax - def.orbsMin + 1) : 0);
        String kind = def.orbType == null || def.orbType.isEmpty() ? "fire" : def.orbType;
        String own = run.elementId;
        for (int i = 0; i < count; i++) {
            float a = rng.nextFloat() * MathUtils.PI2;
            float sp = 28f + rng.nextFloat() * 46f;
            // half of the elemental drops are orbs of the hero's OWN element, so any chosen
            // element can be farmed for its tree prices (the rest keep the enemy's flavour)
            String dropKind = rng.nextFloat() < 0.5f && own != null ? own : kind;
            spawnOrb(e.x, e.y, dropKind, MathUtils.cos(a) * sp, MathUtils.sin(a) * sp);
        }
        if (rng.nextFloat() < def.powerOrbChance) {
            float a = rng.nextFloat() * MathUtils.PI2;
            float sp = 34f + rng.nextFloat() * 30f;
            spawnOrb(e.x, e.y, OrbCrafting.POWER, MathUtils.cos(a) * sp, MathUtils.sin(a) * sp);
        }
        // corrupt dark orbs drop only in a dark location
        if (arena.darkZone && rng.nextFloat() < DARK_DROP_CHANCE) {
            float a = rng.nextFloat() * MathUtils.PI2;
            float sp = 30f + rng.nextFloat() * 30f;
            spawnOrb(e.x, e.y, OrbCrafting.DARK, MathUtils.cos(a) * sp, MathUtils.sin(a) * sp);
        }
    }

    private void killPlayer() {
        if (dead) return;
        Player p = player;
        dead = true;
        p.hp = 0f;
        p.charging = false;
        p.dashTimer = 0f;
        runeDrawing = null;
        respawnTimer = 2.4f;
        deadTime = 0f;
        projectiles.clear();
        fx.runeFail(p.pos.x, p.pos.y + 10f);
        fx.addShake(0.65f);
        fx.flash(0.08f, 0.06f, 0.12f, 0.55f, 0.55f);
        audio.play("death", 0.9f, 1f);
    }

    private void respawn() {
        Player p = player;
        dead = false;
        deadTime = 0f;
        respawnTimer = 0f;
        p.pos.set(arena.startX, arena.startY);
        p.hp = p.maxHp;
        p.mana = p.maxMana;
        p.statuses.clear();
        p.knockVx = 0f;
        p.knockVy = 0f;
        p.charging = false;
        p.dashTimer = 0f;
        p.dashCooldown = 0f;
        p.hurtTimer = 0f;
        p.invuln = 1.7f;
        p.facing = 0f;
        p.facingDir = 2;
        p.animDir = 2;
        runeDrawing = null;
        prevRuneHeld = -1;
        projectiles.clear();
        pendingBlasts.clear();
        for (int i = 0; i < packs.size; i++) revivePack(packs.get(i), i);
        fx.clear();
        fx.respawnBurst(p.pos.x, p.pos.y + 8f, Colors.AMBER);
        respawnFlash = 0.5f;
        audio.play("respawn", 0.9f, 1f);
        toast(loc.t("ui.respawn"), Colors.AMBER);
    }

    // =========================================================================
    // Orbs & packs & ambient life
    // =========================================================================

    private Orb spawnOrb(float x, float y, String kind, float vx, float vy) {
        // hard rule: a dark orb never spawns outside a dark location, whatever asked for it
        if (!OrbCrafting.dropsInZone(kind, arena.darkZone)) return null;
        if (orbs.size > 220) return null;
        Orb o = new Orb();
        o.x = x;
        o.y = y;
        o.vx = vx;
        o.vy = vy;
        o.kind = kind;
        o.phase = rng.nextFloat() * 6.28f;
        orbs.add(o);
        return o;
    }

    private void updateOrbs(float dt) {
        Player p = player;
        float px = p.pos.x;
        float py = p.pos.y + 6f;
        for (int i = orbs.size - 1; i >= 0; i--) {
            Orb o = orbs.get(i);
            o.age += dt;
            if (!o.magnet) {
                o.x += o.vx * dt;
                o.y += o.vy * dt;
                float d = (float) Math.exp(-4.5f * dt);
                o.vx *= d;
                o.vy *= d;
                o.x = Math.max(10f, Math.min(Arena.WIDTH - 10f, o.x));
                o.y = Math.max(10f, Math.min(Arena.HEIGHT - 10f, o.y));
            }
            float dx = px - o.x;
            float dy = py - o.y;
            float dist = (float) Math.sqrt(dx * dx + dy * dy);
            if (!dead && o.age > 0.35f && !o.magnet && dist < 62f) {
                o.magnet = true;
                o.magnetSpeed = 95f + rng.nextFloat() * 25f;
            }
            if (o.magnet) {
                if (dead) continue;
                o.magnetSpeed = Math.min(300f, o.magnetSpeed + 560f * dt);
                if (dist > 0.001f) {
                    o.x += dx / dist * o.magnetSpeed * dt;
                    o.y += dy / dist * o.magnetSpeed * dt;
                }
                if (dist < 9f) {
                    collectOrb(o);
                    orbs.removeIndex(i);
                }
            }
        }
    }

    private void collectOrb(Orb o) {
        if (o.spot >= 0 && o.spot < arena.itemSpots.size) {
            Arena.ItemSpot s = arena.itemSpots.get(o.spot);
            if (OrbCrafting.DARK.equals(o.kind)) s.timer = DARK_SPOT_RESPAWN;
            else if (OrbCrafting.POWER.equals(o.kind)) s.timer = POWER_SPOT_RESPAWN;
            else s.timer = SPOT_RESPAWN;
        }
        int slot;
        if (OrbCrafting.POWER.equals(o.kind)) {
            run.powerOrbs++;
            slot = 4;
            audio.play("orb_power", 0.85f, 1f);
            fx.orbPickup(o.x, o.y, Colors.hex(OrbCrafting.POWER_HEX));
        } else if (OrbCrafting.DARK.equals(o.kind)) {
            run.darkOrbs++;
            slot = 5;
            audio.play("orb_power", 0.8f, 0.68f);
            fx.orbPickup(o.x, o.y, Colors.hex(OrbCrafting.DARK_HEX));
        } else {
            int idx = elementIndex(o.kind);
            if (idx >= 0 && idx < run.elementOrbs.length) run.elementOrbs[idx]++;
            slot = Math.max(0, Math.min(3, idx));
            audio.play("orb_pickup", 0.75f, 0.96f + rng.nextFloat() * 0.1f);
            Color c = idx >= 0 ? Colors.hex(data.elements.get(idx).color) : Colors.ORANGE;
            fx.orbPickup(o.x, o.y, c);
        }
        // pickup ticker: "+1, +2, +3..." accumulates while orbs keep coming, then fades and restarts
        pickupCounts[slot]++;
        pickupTimers[slot] = PICKUP_HOLD;
    }

    /** Index of an element id in data.elements order (fire, water, earth, air), or -1. */
    public int elementIndex(String id) {
        for (int i = 0; i < data.elements.size(); i++) {
            if (data.elements.get(i).id.equals(id)) return i;
        }
        return -1;
    }

    private void updatePacks(float dt) {
        for (int i = 0; i < packs.size; i++) {
            SpawnPack pack = packs.get(i);
            if (pack.waiting) {
                pack.respawnTimer -= dt;
                if (pack.respawnTimer <= 0f) {
                    revivePack(pack, i);
                }
            } else {
                boolean anyAlive = false;
                for (Enemy e : pack.members) {
                    if (e.alive) {
                        anyAlive = true;
                        break;
                    }
                }
                if (!anyAlive) {
                    pack.waiting = true;
                    pack.respawnTimer = pack.respawnDelay;
                }
            }
        }
    }

    private void updateAmbient(float dt) {
        // drifting fireflies around the hero's view
        flyTimer -= dt;
        while (flyTimer <= 0f) {
            // fewer, dimmer fireflies: a quiet hint of life instead of visual noise
            flyTimer += 0.45f + rng.nextFloat() * 0.65f;
            float fx0 = player.pos.x + rand(-210f, 210f);
            float fy0 = player.pos.y + rand(-100f, 120f);
            if (fx0 > 12f && fx0 < Arena.WIDTH - 12f && fy0 > 12f && fy0 < Arena.HEIGHT - 12f) {
                fx.ambient(fx0, fy0, rand(-5f, 5f), rand(1f, 6f), rand(1.5f, 3.0f), 2f,
                        0.76f, 0.84f, 0.6f, 0.6f, true);
            }
        }
        // rare, muted drifting leaves
        leafTimer -= dt;
        while (leafTimer <= 0f) {
            leafTimer += 2.8f + rng.nextFloat() * 2.4f;
            float lx = player.pos.x + rand(-200f, 230f);
            float ly = player.pos.y + rand(40f, 150f);
            if (lx > 16f && lx < Arena.WIDTH - 16f && ly > 20f && ly < Arena.HEIGHT - 16f) {
                int k = rng.nextInt(3);
                float r = k == 0 ? 0.56f : (k == 1 ? 0.6f : 0.45f);
                float g = k == 0 ? 0.42f : (k == 1 ? 0.48f : 0.39f);
                float b = k == 0 ? 0.28f : (k == 1 ? 0.31f : 0.29f);
                fx.ambient(lx, ly, rand(-10f, -5f), rand(-8f, -3f), rand(3.0f, 4.4f), 2f, r, g, b, 0.55f, false);
            }
        }
        // violet motes drifting out of the return portal
        if (rng.nextFloat() < dt * 7f) {
            float px = arena.portalX + rand(-15f, 15f);
            float py = arena.portalY + rand(10f, 42f);
            fx.ambient(px, py, rand(-4f, 4f), rand(6f, 18f), rand(0.6f, 1.3f), 2f, 0.72f, 0.6f, 1f, 0.8f, true);
        }
        // brazier & lantern sparks (kept warm and readable against the calmer ground)
        for (com.learnmagic.engine.Light2D l : arena.lighting.lights) {
            if (l.radius >= 90f) {
                if (rng.nextFloat() < dt * 6.5f) fx.brazierEmber(l.x, l.y + 1f);
            } else if (l.radius < 60f && rng.nextFloat() < dt * 0.45f) {
                fx.ambient(l.x + rand(-2f, 2f), l.y + rand(-2f, 2f), rand(-3f, 3f), rand(6f, 12f), rand(0.5f, 0.9f), 2f,
                        1f, 0.84f, 0.5f, 0.6f, true);
            }
        }
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private void moveWithCollision(Vector2 pos, float dx, float dy, float r) {
        arena.slideMove(pos, dx, dy, r);
    }

    private static int dirFrom(float x, float y) {
        if (Math.abs(x) >= Math.abs(y)) return x >= 0f ? 2 : 1;
        return y >= 0f ? 3 : 0;
    }

    private static String fmt(float value) {
        return Integer.toString(Math.max(1, Math.round(value)));
    }

    private float rand(float min, float max) {
        return min + rng.nextFloat() * (max - min);
    }

    /** Nearest living enemy to a point, or null. Used by the demo driver and HUD helpers. */
    public Enemy nearestEnemy(float x, float y, float maxDist) {
        Enemy best = null;
        float bestD2 = maxDist * maxDist;
        for (Enemy e : enemies) {
            if (!e.alive) continue;
            float dx = e.x - x;
            float dy = e.y - y;
            float d2 = dx * dx + dy * dy;
            if (d2 < bestD2) {
                bestD2 = d2;
                best = e;
            }
        }
        return best;
    }

    public SpellDef activeSpellDef() {
        return data.spell(player.spells.get(player.activeSpell));
    }

    public RuneDef runeDef(int slot) {
        return slot >= 0 && slot < player.runes.size ? data.rune(player.runes.get(slot)) : null;
    }

    public int aliveEnemyCount() {
        int n = 0;
        for (Enemy e : enemies) if (e.alive) n++;
        return n;
    }

    /** Dev/screenshot helper: trigger the normal death flow. */
    public void debugKillPlayer() {
        killPlayer();
    }
}
