package com.learnmagic.gfx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;

import java.util.ArrayList;
import java.util.Random;

/**
 * Reusable pixel VFX: pooled particles, glow flashes, pixel shockwave rings,
 * ground scorch decals, floating damage numbers, camera trauma and screen
 * flashes. Every spell calls into the same emitters, so new content gets the
 * same "breathing" feel for free.
 */
public final class Fx {
    private static final int MAX_PARTICLES = 1400;

    private final Art art;
    private final Fonts fonts;
    private final Random rng = new Random(0xC0FFEE);
    private final GlyphLayout layout = new GlyphLayout();
    private final Color tmp = new Color();

    // ---- pooled pixel / glow particles ---------------------------------------
    private static final class Particle {
        float x, y, vx, vy, life, maxLife, size0, size1, drag, gravity;
        float r0, g0, b0, a0, r1, g1, b1, a1;
        boolean additive, glow;
    }

    private final Particle[] parts = new Particle[MAX_PARTICLES];
    private final Particle[] pool = new Particle[MAX_PARTICLES];
    private int partCount;
    private int poolCount = MAX_PARTICLES;

    private static final class Ring {
        float x, y, r0, r1, life, maxLife, thickness;
        float r, g, b, a;
        boolean additive;
    }

    private static final class Decal {
        float x, y, rx, ry, life, maxLife, alpha;
    }

    private static final class DmgText {
        float x, y, vy, life, maxLife;
        String text;
        final Color color = new Color();
        boolean big;
    }

    private final ArrayList<Ring> rings = new ArrayList<>();
    private final ArrayList<Decal> decals = new ArrayList<>();
    private final ArrayList<DmgText> texts = new ArrayList<>();

    // ---- screen effects -------------------------------------------------------
    /** 0..1 camera trauma; shake offset grows quadratically. */
    public float trauma;
    public final Color flashColor = new Color(1f, 0.8f, 0.5f, 0f);
    private float flashDecay;

    public Fx(Art art, Fonts fonts) {
        this.art = art;
        this.fonts = fonts;
        for (int i = 0; i < MAX_PARTICLES; i++) pool[i] = new Particle();
    }

    // =========================================================================
    // Emitters
    // =========================================================================

    /** Classic fire-coloured explosion (fire spells and anything without its own element tint). */
    public void fireExplosion(float x, float y, float radius) {
        explosion(x, y, radius, 1f, 0.62f, 0.24f);
    }

    /**
     * Element-tinted explosion: (tr, tg, tb) is the element colour (fire orange, water blue,
     * earth amber, air pale mint, dark violet). Flash, sparks, embers, rings and the screen
     * flash all follow the tint, so a water blast never looks like a fire blast.
     */
    public void explosion(float x, float y, float radius, float tr, float tg, float tb) {
        float r = Math.max(8f, radius);
        // soft flash core: hot centre mixed towards white, tinted halo
        glow(x, y, r * 1.2f, r * 2.7f, 0.22f, mix(tr, 0.35f), mix(tg, 0.35f), mix(tb, 0.35f), 0.9f,
                tr, tg, tb, 0f, true);
        int sparks = Math.min(52, 16 + (int) (r * 0.75f));
        for (int i = 0; i < sparks; i++) {
            float a = rnd() * MathUtils.PI2;
            float sp = rand(26f, 80f + r * 2.9f);
            float px = x + MathUtils.cos(a) * rand(0f, r * 0.3f);
            float py = y + MathUtils.sin(a) * rand(0f, r * 0.3f);
            float[] c = tintColor(tr, tg, tb);
            pixel(px, py, MathUtils.cos(a) * sp, MathUtils.sin(a) * sp, rand(0.24f, 0.58f),
                    rnd() < 0.45f ? 3f : 2f, 1f, 3.2f, 0f, c[0], c[1], c[2], 1f,
                    mix(tr, 0.4f), mix(tg, 0.7f), mix(tb, 0.55f), 0f, true);
        }
        // floating embers / motes in the element colour, cooling to a darker shade
        int motes = 6 + (int) (r * 0.12f);
        for (int i = 0; i < motes; i++) {
            pixel(x + rand(-r * 0.5f, r * 0.5f), y + rand(-r * 0.35f, r * 0.45f),
                    rand(-10f, 10f), rand(14f, 38f), rand(0.5f, 0.95f), 2f, 1f, 1.1f, -6f,
                    mix(tr, 0.25f), mix(tg, 0.25f), mix(tb, 0.25f), 0.95f,
                    mix(tr, 0f) * 0.5f, mix(tg, 0f) * 0.5f, mix(tb, 0f) * 0.5f, 0f, true);
        }
        // smoke puffs (soft glow sprites, normal blending)
        int puffs = 4 + (int) (r * 0.09f);
        for (int i = 0; i < puffs; i++) {
            Particle smoke = glow(x + rand(-r * 0.35f, r * 0.35f), y + rand(-r * 0.2f, r * 0.25f),
                    rand(8f, 12f), rand(20f, 30f), rand(0.55f, 0.95f),
                    0.24f, 0.18f, 0.22f, 0.34f, 0.14f + 0.14f * tr, 0.12f + 0.14f * tg, 0.17f + 0.16f * tb, 0f, false);
            if (smoke != null) smoke.vy = rand(9f, 22f);
        }
        ring(x, y, r * 0.25f, r * 1.32f, 0.28f, 2.2f, mix(tr, 0.3f), mix(tg, 0.3f), mix(tb, 0.3f), 0.95f, true);
        ring(x, y, r * 0.10f, r * 0.9f, 0.36f, 1.2f, mix(tr, 0.6f), mix(tg, 0.6f), mix(tb, 0.6f), 0.5f, true);
        scorch(x, y, r * 0.82f, 4.8f);
        addShake(Math.min(0.8f, 0.14f + r * 0.011f));
        if (r >= 34f) flash(mix(tr, 0.45f), mix(tg, 0.45f), mix(tb, 0.45f), 0.08f, 0.14f);
    }

    /** Small hit reaction: sparks + soft flash. */
    public void impact(float x, float y, Color color) {
        glow(x, y, 10f, 30f, 0.14f, color.r, color.g, color.b, 0.75f, color.r, color.g, color.b, 0f, true);
        for (int i = 0; i < 7; i++) {
            float a = rnd() * MathUtils.PI2;
            float sp = rand(35f, 115f);
            pixel(x, y, MathUtils.cos(a) * sp, MathUtils.sin(a) * sp, rand(0.14f, 0.3f), 2f, 1f, 3f, 30f,
                    1f, 0.88f, 0.6f, 1f, color.r, color.g, color.b, 0f, true);
        }
    }

    /** Hand/cannon muzzle sparks in the given direction. */
    public void muzzle(float x, float y, float angle, Color color) {
        glow(x, y, 8f, 24f, 0.12f, 1f, 0.88f, 0.6f, 0.85f, color.r, color.g, color.b, 0f, true);
        for (int i = 0; i < 5; i++) {
            float a = angle + rand(-0.55f, 0.55f);
            float sp = rand(40f, 105f);
            pixel(x, y, MathUtils.cos(a) * sp, MathUtils.sin(a) * sp, rand(0.12f, 0.24f), 2f, 1f, 4f, 0f,
                    1f, 0.92f, 0.66f, 1f, color.r, color.g, color.b, 0f, true);
        }
    }

    public void fireTrail(float x, float y, Color color) {
        pixel(x + rand(-1.5f, 1.5f), y + rand(-1.5f, 1.5f), rand(-8f, 8f), rand(-4f, 10f), rand(0.18f, 0.34f),
                2f, 1f, 2.2f, -4f, 1f, 0.86f, 0.5f, 0.85f, color.r, color.g, color.b, 0f, true);
    }

    public void burnFlame(float x, float y, Color color) {
        pixel(x + rand(-4f, 4f), y + rand(-2f, 4f), rand(-8f, 8f), rand(14f, 30f), rand(0.3f, 0.55f),
                2f, 1f, 1.0f, -4f, 1f, 0.86f, 0.46f, 0.95f, color.r, color.g, color.b, 0f, true);
    }

    public void dashDust(float x, float y, float dirX, float dirY) {
        for (int i = 0; i < 3; i++) {
            pixel(x + rand(-5f, 5f), y + rand(-2f, 5f), -dirX * rand(10f, 30f) + rand(-8f, 8f),
                    -dirY * rand(10f, 30f) + rand(4f, 16f), rand(0.25f, 0.45f), 2f, 1f, 3f, 0f,
                    0.86f, 0.8f, 0.7f, 0.5f, 0.6f, 0.55f, 0.52f, 0f, false);
        }
    }

    public void runeSpark(float x, float y, Color color) {
        pixel(x + rand(-1.5f, 1.5f), y + rand(-1.5f, 1.5f), rand(-10f, 10f), rand(4f, 20f), rand(0.24f, 0.46f),
                2f, 1f, 1.6f, -3f, 1f, 0.95f, 0.72f, 0.95f, color.r, color.g, color.b, 0f, true);
        if (rnd() < 0.25f) {
            glow(x, y, 4f, 14f, 0.16f, 1f, 0.9f, 0.65f, 0.5f, color.r, color.g, color.b, 0f, true);
        }
    }

    public void runeSuccess(float x, float y, Color color) {
        glow(x, y, 18f, 66f, 0.38f, 1f, 0.92f, 0.72f, 0.7f, color.r, color.g, color.b, 0f, true);
        ring(x, y, 8f, 42f, 0.46f, 2.2f, 1f, 0.9f, 0.62f, 0.95f, true);
        ring(x, y, 4f, 30f, 0.34f, 1.2f, color.r, color.g, color.b, 0.6f, true);
        for (int i = 0; i < 22; i++) {
            float a = rnd() * MathUtils.PI2;
            float sp = rand(45f, 150f);
            pixel(x, y, MathUtils.cos(a) * sp, MathUtils.sin(a) * sp, rand(0.3f, 0.7f), 3f, 1f, 2.6f, 10f,
                    1f, 0.9f, 0.6f, 1f, color.r, color.g, color.b, 0f, true);
        }
        for (int i = 0; i < 9; i++) {
            pixel(x + rand(-10f, 10f), y + rand(-6f, 6f), rand(-8f, 8f), rand(18f, 42f), rand(0.5f, 0.9f),
                    2f, 1f, 1.0f, -8f, 1f, 0.9f, 0.55f, 0.95f, color.r, color.g, color.b, 0f, true);
        }
        addShake(0.2f);
    }

    public void runeFail(float x, float y) {
        for (int i = 0; i < 7; i++) {
            Particle smoke = glow(x + rand(-8f, 8f), y + rand(-6f, 6f), rand(6f, 9f), rand(15f, 22f), rand(0.45f, 0.8f),
                    0.38f, 0.33f, 0.44f, 0.34f, 0.2f, 0.18f, 0.26f, 0f, false);
            if (smoke != null) smoke.vy = rand(6f, 16f);
        }
        for (int i = 0; i < 8; i++) {
            pixel(x + rand(-10f, 10f), y + rand(-4f, 8f), rand(-18f, 18f), rand(-6f, 20f), rand(0.35f, 0.65f),
                    2f, 1f, 2.0f, 55f, 0.62f, 0.52f, 0.75f, 0.9f, 0.35f, 0.3f, 0.42f, 0f, false);
        }
    }

    public void orbPickup(float x, float y, Color color) {
        glow(x, y, 10f, 28f, 0.22f, 1f, 0.95f, 0.82f, 0.65f, color.r, color.g, color.b, 0f, true);
        for (int i = 0; i < 7; i++) {
            float a = rnd() * MathUtils.PI2;
            float sp = rand(22f, 72f);
            pixel(x, y, MathUtils.cos(a) * sp, MathUtils.sin(a) * sp, rand(0.24f, 0.45f), 2f, 1f, 3f, 12f,
                    1f, 0.94f, 0.76f, 1f, color.r, color.g, color.b, 0f, true);
        }
    }

    public void enemyDeath(float x, float y, Color color) {
        glow(x, y, 16f, 40f, 0.26f, 1f, 0.86f, 0.58f, 0.8f, color.r, color.g, color.b, 0f, true);
        ring(x, y, 5f, 26f, 0.26f, 1.6f, 1f, 0.86f, 0.56f, 0.85f, true);
        for (int i = 0; i < 16; i++) {
            float a = rnd() * MathUtils.PI2;
            float sp = rand(28f, 112f);
            float[] c = fireColor();
            pixel(x, y, MathUtils.cos(a) * sp, MathUtils.sin(a) * sp, rand(0.3f, 0.62f), 3f, 1f, 3f, 26f,
                    c[0], c[1], c[2], 1f, 0.9f, 0.35f, 0.2f, 0f, true);
        }
        for (int i = 0; i < 5; i++) {
            Particle smoke = glow(x + rand(-5f, 5f), y + rand(-4f, 4f), rand(7f, 10f), rand(17f, 25f), rand(0.45f, 0.8f),
                    0.24f, 0.19f, 0.24f, 0.36f, 0.15f, 0.12f, 0.18f, 0f, false);
            if (smoke != null) smoke.vy = rand(8f, 18f);
        }
        addShake(0.12f);
    }

    public void respawnBurst(float x, float y, Color color) {
        glow(x, y, 18f, 54f, 0.4f, 1f, 0.95f, 0.8f, 0.65f, color.r, color.g, color.b, 0f, true);
        ring(x, y, 6f, 36f, 0.45f, 2f, 1f, 0.94f, 0.8f, 0.9f, true);
        for (int i = 0; i < 16; i++) {
            pixel(x + rand(-12f, 12f), y + rand(-8f, 8f), rand(-10f, 10f), rand(18f, 48f), rand(0.45f, 0.85f),
                    2f, 1f, 1.2f, -6f, 1f, 0.9f, 0.6f, 0.95f, color.r, color.g, color.b, 0f, true);
        }
    }

    /** A mote spiralling toward the caster's hands while charging a spell. */
    public void chargeMote(float x, float y, float targetX, float targetY, Color color) {
        float a = rnd() * MathUtils.PI2;
        float sx = targetX + MathUtils.cos(a) * rand(14f, 24f);
        float sy = targetY + MathUtils.sin(a) * rand(10f, 18f);
        float dist = (float) Math.sqrt((targetX - sx) * (targetX - sx) + (targetY - sy) * (targetY - sy));
        float life = rand(0.22f, 0.34f);
        float sp = dist / life * 0.9f;
        pixel(sx, sy, (targetX - sx) / dist * sp, (targetY - sy) / dist * sp, life, 2f, 1f, 0.8f, 0f,
                1f, 0.9f, 0.62f, 0.95f, color.r, color.g, color.b, 0f, true);
    }

    /** Generic rising/spreading dot for ambient life (fireflies, drifting leaves, brazier embers). */
    public void ambient(float x, float y, float vx, float vy, float life, float size, float r, float g, float b,
                        float alpha, boolean additive) {
        pixel(x, y, vx, vy, life, size, size * 0.7f, 0.4f, 0f, r, g, b, alpha, r, g, b, 0f, additive);
    }

    public void brazierEmber(float x, float y) {
        pixel(x + rand(-3.5f, 3.5f), y, rand(-7f, 7f), rand(16f, 34f), rand(0.5f, 1.1f), 2f, 1f, 0.5f, -10f,
                1f, 0.82f, 0.42f, 0.95f, 0.95f, 0.35f, 0.14f, 0f, true);
    }

    public void damageNumber(float x, float y, String text, Color color, boolean big) {
        if (texts.size() > 60) texts.remove(0);
        DmgText t = new DmgText();
        t.x = x + rand(-4f, 4f);
        t.y = y;
        t.vy = big ? 28f : 21f;
        t.life = big ? 0.9f : 0.72f;
        t.maxLife = t.life;
        t.text = text;
        t.color.set(color);
        t.big = big;
        texts.add(t);
    }

    public void burnNumber(float x, float y, String text) {
        if (texts.size() > 60) texts.remove(0);
        DmgText t = new DmgText();
        t.x = x + rand(-3f, 3f);
        t.y = y;
        t.vy = 13f;
        t.life = 0.5f;
        t.maxLife = t.life;
        t.text = text;
        t.color.set(Colors.ORANGE);
        t.big = false;
        texts.add(t);
    }

    /** False disables screen shake (the "screen shake" setting in the main menu). */
    public boolean shakeEnabled = true;

    public void addShake(float amount) {
        if (!shakeEnabled) return;
        trauma = Math.min(1f, trauma + amount);
    }

    public void flash(float r, float g, float b, float alpha, float duration) {
        if (alpha >= flashColor.a) {
            flashColor.set(r, g, b, alpha);
            flashDecay = alpha / Math.max(0.02f, duration);
        }
    }

    public void clear() {
        while (partCount > 0) {
            pool[poolCount++] = parts[--partCount];
        }
        rings.clear();
        decals.clear();
        texts.clear();
        trauma = 0f;
        flashColor.a = 0f;
    }

    // =========================================================================
    // Update
    // =========================================================================

    public void update(float dt) {
        for (int i = 0; i < partCount; ) {
            Particle p = parts[i];
            p.life -= dt;
            if (p.life <= 0f) {
                pool[poolCount++] = p;
                parts[i] = parts[--partCount];
                parts[partCount] = null;
                continue;
            }
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            if (p.drag > 0f) {
                float d = (float) Math.exp(-p.drag * dt);
                p.vx *= d;
                p.vy *= d;
            }
            p.vy += p.gravity * dt;
            i++;
        }
        for (int i = 0; i < rings.size(); ) {
            Ring r = rings.get(i);
            r.life -= dt;
            if (r.life <= 0f) {
                rings.remove(i);
                continue;
            }
            i++;
        }
        for (int i = 0; i < decals.size(); ) {
            Decal d = decals.get(i);
            d.life -= dt;
            if (d.life <= 0f) {
                decals.remove(i);
                continue;
            }
            i++;
        }
        for (int i = 0; i < texts.size(); ) {
            DmgText t = texts.get(i);
            t.life -= dt;
            if (t.life <= 0f) {
                texts.remove(i);
                continue;
            }
            t.y += t.vy * dt;
            t.vy *= (float) Math.exp(-2.2 * dt);
            i++;
        }
        trauma = Math.max(0f, trauma - dt * 1.7f);
        if (flashColor.a > 0f) {
            flashColor.a = Math.max(0f, flashColor.a - flashDecay * dt);
        }
    }

    // =========================================================================
    // Drawing (world pass, before the additive pass, then overlay text)
    // =========================================================================

    public void drawGround(SpriteBatch batch) {
        for (Decal d : decals) {
            float fade = Math.min(1f, d.life / 1.4f);
            batch.setColor(1f, 1f, 1f, d.alpha * fade);
            batch.draw(art.shadow, d.x - d.rx, d.y - d.ry, d.rx * 2f, d.ry * 2f);
        }
        batch.setColor(Color.WHITE);
    }

    /** Non-additive particles and rings, drawn after entities. */
    public void drawNormal(SpriteBatch batch) {
        drawParticles(batch, false);
        for (Ring r : rings) if (!r.additive) drawRing(batch, r);
        batch.setColor(Color.WHITE);
    }

    /** Additive particles and rings. Caller must have set additive blending. */
    public void drawAdditive(SpriteBatch batch) {
        drawParticles(batch, true);
        for (Ring r : rings) if (r.additive) drawRing(batch, r);
        batch.setColor(Color.WHITE);
    }

    private void drawParticles(SpriteBatch batch, boolean additive) {
        for (int i = 0; i < partCount; i++) {
            Particle p = parts[i];
            if (p.additive != additive) continue;
            float t = 1f - Math.max(0f, Math.min(1f, p.life / p.maxLife));
            tmp.set(p.r0 + (p.r1 - p.r0) * t, p.g0 + (p.g1 - p.g0) * t,
                    p.b0 + (p.b1 - p.b0) * t, p.a0 + (p.a1 - p.a0) * t);
            float size = p.size0 + (p.size1 - p.size0) * t;
            if (size < 1f) size = 1f;
            if (p.glow) {
                batch.setColor(tmp);
                batch.draw(art.glow, p.x - size * 0.5f, p.y - size * 0.5f, size, size);
            } else {
                int s = Math.max(1, Math.round(size));
                batch.setColor(tmp);
                batch.draw(art.white, Math.round(p.x - s * 0.5f), Math.round(p.y - s * 0.5f), s, s);
            }
        }
    }

    private void drawRing(SpriteBatch batch, Ring r) {
        float t = 1f - Math.max(0f, Math.min(1f, r.life / r.maxLife));
        float e = 1f - (1f - t) * (1f - t);
        float radius = r.r0 + (r.r1 - r.r0) * e;
        float alpha = r.a * (1f - t);
        tmp.set(r.r, r.g, r.b, alpha);
        Draw.pixelCircle(batch, art.white, r.x, r.y, radius, Math.max(1, Math.round(r.thickness)), tmp);
    }

    public void drawText(SpriteBatch batch) {
        for (DmgText t : texts) {
            float a = Math.max(0f, Math.min(1f, t.life / (t.maxLife * 0.55f)));
            tmp.set(t.color.r, t.color.g, t.color.b, t.color.a * a);
            if (t.big) {
                fonts.body.setColor(tmp);
                layout.setText(fonts.body, t.text);
                fonts.body.draw(batch, layout, t.x - layout.width * 0.5f, t.y);
            } else {
                fonts.small.setColor(tmp);
                layout.setText(fonts.small, t.text);
                fonts.small.draw(batch, layout, t.x - layout.width * 0.5f, t.y);
            }
        }
        fonts.body.setColor(Color.WHITE);
        fonts.small.setColor(Color.WHITE);
    }

    // =========================================================================
    // Low-level spawn helpers
    // =========================================================================

    private Particle nextParticle() {
        if (poolCount <= 0) return null;
        return pool[--poolCount];
    }

    private void release(Particle p) {
        if (p != null && poolCount < MAX_PARTICLES) pool[poolCount++] = p;
    }

    private Particle pixel(float x, float y, float vx, float vy, float life, float size0, float size1,
                           float drag, float gravity,
                           float r0, float g0, float b0, float a0,
                           float r1, float g1, float b1, float a1, boolean additive) {
        Particle p = nextParticle();
        if (p == null) return null;
        init(p, x, y, vx, vy, life, size0, size1, drag, gravity, r0, g0, b0, a0, r1, g1, b1, a1, additive, false);
        parts[partCount++] = p;
        return p;
    }

    private Particle glow(float x, float y, float size0, float size1, float life,
                          float r0, float g0, float b0, float a0,
                          float r1, float g1, float b1, float a1, boolean additive) {
        Particle p = nextParticle();
        if (p == null) return null;
        init(p, x, y, 0f, 0f, life, size0, size1, 0f, 0f, r0, g0, b0, a0, r1, g1, b1, a1, additive, true);
        parts[partCount++] = p;
        return p;
    }

    private static void init(Particle p, float x, float y, float vx, float vy, float life, float size0, float size1,
                             float drag, float gravity,
                             float r0, float g0, float b0, float a0,
                             float r1, float g1, float b1, float a1, boolean additive, boolean glow) {
        p.x = x;
        p.y = y;
        p.vx = vx;
        p.vy = vy;
        p.life = life;
        p.maxLife = life;
        p.size0 = size0;
        p.size1 = size1;
        p.drag = drag;
        p.gravity = gravity;
        p.r0 = r0;
        p.g0 = g0;
        p.b0 = b0;
        p.a0 = a0;
        p.r1 = r1;
        p.g1 = g1;
        p.b1 = b1;
        p.a1 = a1;
        p.additive = additive;
        p.glow = glow;
    }

    private void ring(float x, float y, float r0, float r1, float life, float thickness,
                      float r, float g, float b, float a, boolean additive) {
        if (rings.size() > 80) return;
        Ring ring = new Ring();
        ring.x = x;
        ring.y = y;
        ring.r0 = r0;
        ring.r1 = r1;
        ring.life = life;
        ring.maxLife = life;
        ring.thickness = thickness;
        ring.r = r;
        ring.g = g;
        ring.b = b;
        ring.a = a;
        ring.additive = additive;
        rings.add(ring);
    }

    private void scorch(float x, float y, float radiusX, float life) {
        if (decals.size() > 48) decals.remove(0);
        Decal d = new Decal();
        d.x = x;
        d.y = y;
        d.rx = radiusX;
        d.ry = radiusX * 0.58f;
        d.life = life;
        d.maxLife = life;
        d.alpha = 0.55f;
        decals.add(d);
    }

    private float rnd() {
        return rng.nextFloat();
    }

    private float rand(float min, float max) {
        return min + rng.nextFloat() * (max - min);
    }

    private float[] fireColor() {
        int k = rng.nextInt(3);
        if (k == 0) return new float[]{1f, 0.86f, 0.48f};
        if (k == 1) return new float[]{1f, 0.62f, 0.25f};
        return new float[]{0.94f, 0.36f, 0.2f};
    }


    /** t mixed towards white: 0 = pure tint, 1 = white. */
    private static float mix(float t, float white) {
        return t + (1f - t) * white;
    }

    private final float[] tint = new float[3];

    /** Random spark colour around an element tint: hot (mixed to white) or deep shade. */
    private float[] tintColor(float tr, float tg, float tb) {
        float k = 0.2f + rnd() * 0.75f;
        tint[0] = mix(tr, k * 0.75f);
        tint[1] = mix(tg, k * 0.75f);
        tint[2] = mix(tb, k * 0.75f);
        return tint;
    }
}
