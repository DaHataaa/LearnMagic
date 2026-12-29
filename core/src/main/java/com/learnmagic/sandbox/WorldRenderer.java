package com.learnmagic.sandbox;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Array;
import com.learnmagic.data.ElementDef;
import com.learnmagic.data.SpellDef;
import com.learnmagic.engine.Light2D;
import com.learnmagic.gfx.Art;
import com.learnmagic.gfx.Colors;
import com.learnmagic.gfx.Draw;
import com.learnmagic.gfx.Fx;
import com.learnmagic.gfx.HeroLook;

/** Draws the sandbox world in pixel-perfect 480x270 world space. */
public final class WorldRenderer {
    private static final int K_PROP = 0;
    private static final int K_PLAYER = 1;
    private static final int K_ENEMY = 2;
    private static final int K_ORB = 3;
    private static final int K_PORTAL = 4;

    private static final class Item {
        int kind;
        float sortY;
        Arena.Prop prop;
        Enemy enemy;
        Orb orb;
    }

    private final Art art;
    private final Fx fx;
    private final Array<Item> items = new Array<>();
    private final Array<Item> itemPool = new Array<>();
    private final Color tmp = new Color();
    private final Color tmp2 = new Color();

    public WorldRenderer(Art art, Fx fx) {
        this.art = art;
        this.fx = fx;
    }

    /**
     * Lit world pass: tiles, ground decals, shadows, y-sorted sprites, projectiles
     * and normal particles. Rendered into the engine's low-res world framebuffer
     * and then multiplied by the light map; emissive overlays live in
     * {@link #renderOverlay}.
     */
    public void renderLit(SpriteBatch batch, SandboxWorld world, OrthographicCamera cam) {
        float cx = cam.position.x;
        float cy = cam.position.y;
        float halfW = cam.viewportWidth * 0.5f;
        float halfH = cam.viewportHeight * 0.5f;
        float left = cx - halfW - 26f;
        float right = cx + halfW + 26f;
        float bottom = cy - halfH - 26f;
        float top = cy + halfH + 26f;
        float time = world.realTime;

        batch.setProjectionMatrix(cam.combined);
        batch.setColor(Color.WHITE);

        drawTiles(batch, world.arena, left, right, bottom, top);
        fx.drawGround(batch);

        // ---- soft shadows under props and characters -------------------------
        for (Arena.Prop p : world.arena.props) {
            if (p.x < left - 30 || p.x > right + 30 || p.y < bottom - 50 || p.y > top + 50) continue;
            float w;
            float h;
            switch (p.kind) {
                case Arena.PROP_TREE1:
                    w = 26f; h = 11f; break;
                case Arena.PROP_TREE2:
                    w = 22f; h = 10f; break;
                case Arena.PROP_BUSH:
                    w = 16f; h = 7f; break;
                case Arena.PROP_ROCK_BIG:
                    w = 24f; h = 10f; break;
                case Arena.PROP_ROCK_SMALL:
                    w = 12f; h = 6f; break;
                case Arena.PROP_PILLAR:
                    w = 18f; h = 8f; break;
                default:
                    w = 14f; h = 6f; break;
            }
            batch.setColor(1f, 1f, 1f, 0.9f);
            batch.draw(art.shadow, p.x - w * 0.5f, p.y - h * 0.5f + 2f, w, h);
        }
        Player pl = world.player;
        if (!world.dead) {
            batch.setColor(1f, 1f, 1f, 0.9f);
            batch.draw(art.shadow, pl.pos.x - 7f, pl.pos.y - 3f, 14f, 6f);
        }
        for (Enemy e : world.enemies) {
            if (!e.alive) continue;
            batch.setColor(1f, 1f, 1f, 0.85f);
            batch.draw(art.shadow, e.x - 6f, e.y - 9f + e.def.drawOffsetY, 12f, 5f);
        }
        for (Orb o : world.orbs) {
            if (o.x < left - 12 || o.x > right + 12 || o.y < bottom - 12 || o.y > top + 12) continue;
            batch.setColor(1f, 1f, 1f, 0.75f);
            batch.draw(art.shadow, o.x - 5f, o.y - 10f, 10f, 4f);
        }
        batch.setColor(1f, 1f, 1f, 0.85f);
        batch.draw(art.shadow, world.arena.portalX - 27f, world.arena.portalY - 5f, 54f, 12f);
        batch.setColor(Color.WHITE);

        // ---- y-sorted sprites ---------------------------------------------------
        items.clear();
        for (Arena.Prop p : world.arena.props) {
            if (p.x < left - 40 || p.x > right + 40 || p.y < bottom - 30 || p.y > top + 60) continue;
            Item it = obtain();
            it.kind = K_PROP;
            it.prop = p;
            it.enemy = null;
            it.orb = null;
            it.sortY = p.y;
            items.add(it);
        }
        for (Enemy e : world.enemies) {
            if (!e.alive) continue;
            if (e.x < left - 30 || e.x > right + 30 || e.y < bottom - 30 || e.y > top + 30) continue;
            Item it = obtain();
            it.kind = K_ENEMY;
            it.enemy = e;
            it.prop = null;
            it.orb = null;
            it.sortY = e.y - 7f + e.def.drawOffsetY;
            items.add(it);
        }
        for (Orb o : world.orbs) {
            if (o.x < left - 12 || o.x > right + 12 || o.y < bottom - 12 || o.y > top + 12) continue;
            Item it = obtain();
            it.kind = K_ORB;
            it.orb = o;
            it.prop = null;
            it.enemy = null;
            it.sortY = o.y - 5f;
            items.add(it);
        }
        // return portal to Hearthglen (arch base at arena.portalY)
        Item portalItem = obtain();
        portalItem.kind = K_PORTAL;
        portalItem.prop = null;
        portalItem.enemy = null;
        portalItem.orb = null;
        portalItem.sortY = world.arena.portalY;
        items.add(portalItem);
        if (!world.dead) {
            Item it = obtain();
            it.kind = K_PLAYER;
            it.prop = null;
            it.enemy = null;
            it.orb = null;
            it.sortY = pl.pos.y;
            items.add(it);
        }
        items.sort((a, b) -> Float.compare(b.sortY, a.sortY));

        for (Item it : items) {
            switch (it.kind) {
                case K_PROP:
                    drawProp(batch, it.prop);
                    break;
                case K_PLAYER:
                    drawPlayer(batch, pl, world, time);
                    break;
                case K_ENEMY:
                    drawEnemy(batch, it.enemy, time);
                    break;
                case K_ORB:
                    drawOrb(batch, it.orb, time);
                    break;
                case K_PORTAL:
                    batch.setColor(Color.WHITE);
                    batch.draw(art.townPortal, Math.round(world.arena.portalX - art.townPortal.getRegionWidth() * 0.5f),
                            Math.round(world.arena.portalY));
                    break;
                default:
                    break;
            }
        }
        recycleItems();

        // ---- projectiles (above everything sorted) ---------------------------
        batch.setColor(Color.WHITE);
        for (Projectile pr : world.projectiles) {
            TextureRegion reg = art.projectile(pr.sprite);
            if (reg == null) continue;
            float w = reg.getRegionWidth() * pr.spriteScale;
            float h = reg.getRegionHeight() * pr.spriteScale;
            float angle = MathUtils.atan2(pr.vy, pr.vx) * MathUtils.radiansToDegrees;
            batch.setColor(Color.WHITE);
            batch.draw(reg, pr.x - w * 0.5f, pr.y - h * 0.5f, w * 0.5f, h * 0.5f, w, h, 1f, 1f, angle);
        }
        batch.setColor(Color.WHITE);

        // non-additive particles (smoke, dust, grey sparks) belong to the lit world
        fx.drawNormal(batch);
    }

    /**
     * Unlit overlay pass drawn straight to the backbuffer after the lighting
     * composite: additive light blooms, spell / orb / projectile glows, enemy
     * bars, telegraphs, the rune overlay, damage numbers and the aim reticle.
     */
    public void renderOverlay(SpriteBatch batch, SandboxWorld world, OrthographicCamera cam) {
        float cx = cam.position.x;
        float cy = cam.position.y;
        float halfW = cam.viewportWidth * 0.5f;
        float halfH = cam.viewportHeight * 0.5f;
        float left = cx - halfW - 26f;
        float right = cx + halfW + 26f;
        float bottom = cy - halfH - 26f;
        float top = cy + halfH + 26f;
        float time = world.realTime;

        // ---- additive pass: lights, glows, bright particles -------------------
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        drawLights(batch, world, left, right, bottom, top, time);
        drawGlows(batch, world, time);
        if (world.runeDrawing != null) {
            drawRuneGlow(batch, world.runeDrawing);
        }
        drawWaves(batch, world);
        fx.drawAdditive(batch);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        batch.setColor(Color.WHITE);

        // ---- overlays: HP bars, telegraphs, rune contour, damage numbers --------
        for (Enemy e : world.enemies) {
            if (!e.alive) continue;
            if (e.x < left - 20 || e.x > right + 20 || e.y < bottom - 20 || e.y > top + 20) continue;
            drawEnemyOverlay(batch, e, time);
        }
        if (world.runeDrawing != null) {
            drawRuneOverlay(batch, world.runeDrawing);
        }
        fx.drawText(batch);

        // aim reticle
        drawReticle(batch, world, time);
        batch.setColor(Color.WHITE);
    }

    /** Ultimate wave runes: expanding glowing rings (additive pass). */
    private void drawWaves(SpriteBatch batch, SandboxWorld world) {
        for (int i = 0; i < world.waves.size; i++) {
            SandboxWorld.Wave w = world.waves.get(i);
            if (w.delay > 0f) continue;
            drawWaveRing(batch, w.x, w.y, Math.min(w.maxRadius, w.speed * w.age),
                    Math.min(1f, w.age * w.speed / w.maxRadius), w.cr, w.cg, w.cb);
        }
        batch.setColor(Color.WHITE);
    }

    /** One glowing ultimate-wave ring of radius {@code r} fading over {@code t} (0..1), additive pass. */
    public void drawWaveRing(SpriteBatch batch, float x, float y, float r, float t, float cr, float cg, float cb) {
        float a = 1f - 0.72f * t;
        // wide soft band, crisp outer edge, hot inner line
        Draw.pixelCircle(batch, art.white, x, y, r, 7, tmp.set(cr, cg, cb, 0.16f * a));
        Draw.pixelCircle(batch, art.white, x, y, r - 2f, 4, tmp.set(cr, cg, cb, 0.34f * a));
        Draw.pixelCircle(batch, art.white, x, y, r - 5f, 2, tmp.set(Math.min(1f, cr + 0.2f), Math.min(1f, cg + 0.18f),
                Math.min(1f, cb + 0.2f), 0.6f * a));
        Draw.pixelCircle(batch, art.white, x, y, r - 8f, 1, tmp.set(1f, 0.95f, 0.84f, 0.5f * a));
    }

    private Item obtain() {
        if (itemPool.size > 0) return itemPool.pop();
        return new Item();
    }

    private void recycleItems() {
        for (Item it : items) {
            it.prop = null;
            it.enemy = null;
            it.orb = null;
            itemPool.add(it);
        }
        items.clear();
    }

    // =========================================================================
    // Ground & props
    // =========================================================================

    private void drawTiles(SpriteBatch batch, Arena arena, float left, float right, float bottom, float top) {
        int x0 = Math.max(0, (int) Math.floor(left / Arena.TILE));
        int x1 = Math.min(Arena.COLS - 1, (int) Math.floor(right / Arena.TILE));
        int y0 = Math.max(0, (int) Math.floor(bottom / Arena.TILE));
        int y1 = Math.min(Arena.ROWS - 1, (int) Math.floor(top / Arena.TILE));
        batch.setColor(Color.WHITE);
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                int t = arena.ground[x][y];
                batch.draw(art.tiles[t], x * Arena.TILE, y * Arena.TILE, Arena.TILE, Arena.TILE);
            }
        }
    }

    private void drawProp(SpriteBatch batch, Arena.Prop p) {
        TextureRegion reg;
        switch (p.kind) {
            case Arena.PROP_TREE1: reg = art.tree1; break;
            case Arena.PROP_TREE2: reg = art.tree2; break;
            case Arena.PROP_BUSH: reg = art.bush; break;
            case Arena.PROP_ROCK_SMALL: reg = art.rockSmall; break;
            case Arena.PROP_ROCK_BIG: reg = art.rockBig; break;
            case Arena.PROP_BRAZIER: reg = art.brazier; break;
            case Arena.PROP_PILLAR: reg = art.pillar; break;
            case Arena.PROP_LANTERN: reg = art.lantern; break;
            default: return;
        }
        batch.setColor(Color.WHITE);
        float dx = Math.round(p.x - reg.getRegionWidth() * 0.5f);
        float dy = Math.round(p.y);
        batch.draw(reg, dx, dy);
        // brazier coals pulse slightly
        if (p.kind == Arena.PROP_BRAZIER) {
            // (flame is drawn by particles + additive light)
        }
    }

    private void drawPlayer(SpriteBatch batch, Player p, SandboxWorld world, float time) {
        // flicker during post-respawn invulnerability
        if (p.invuln > 0.35f && ((int) (time * 14f) & 1) == 0) return;
        int row = p.moving ? p.animDir : p.facingDir;
        int col;
        if (p.moving) {
            col = 2 + ((int) (p.walkTime * 10f) & 3); // 4-frame walk cycle
        } else {
            col = (time % 3.6f) < 0.12f ? 1 : 0;      // quick natural blink while standing
        }
        TextureRegion reg = art.hero[row][col];
        // fractional world coordinates: the hero moves smoothly on the sub-pixel camera
        float x = p.pos.x - 8f;
        float y = p.pos.y - 2f;
        if (p.hurtTimer > 0f) {
            batch.setColor(1f, 0.55f, 0.55f, 1f);
        } else if (p.castFlash > 0f) {
            batch.setColor(1f, 0.93f, 0.8f, 1f);
        } else {
            batch.setColor(Color.WHITE);
        }
        batch.draw(reg, x, y);
        batch.setColor(Color.WHITE);
        // armour pieces on top of the hero sprite (the same overlay as in the hero window)
        HeroLook.drawArmor(batch, art.white, x, y, 1f, world.run, tmp);
    }

    private void drawEnemy(SpriteBatch batch, Enemy e, float time) {
        int frames = Math.max(1, e.def.frames);
        int frame = ((int) (e.animTime * e.def.animFps) + e.animOffset) % frames;
        TextureRegion reg = art.enemyRegion(e.def.sprite, frame);
        float x = e.x - reg.getRegionWidth() * 0.5f;
        float y = e.y - reg.getRegionHeight() * 0.5f + e.def.drawOffsetY;
        // slight windup crouch/stretch
        if (e.state == Enemy.WINDUP) {
            float pr = 1f - Math.max(0f, Math.min(1f, e.stateTimer / Math.max(0.01f, e.windupTotal)));
            y -= pr * 1.5f;
            if (((int) (time * 24f) & 1) == 0) batch.setColor(1f, 0.82f, 0.82f, 1f);
            else batch.setColor(Color.WHITE);
        } else {
            batch.setColor(Color.WHITE);
        }
        batch.draw(reg, x, y);
        if (e.hitFlash > 0f) {
            // brief white flash
            batch.setColor(1f, 1f, 1f, Math.min(1f, e.hitFlash / 0.09f) * 0.85f);
            batch.draw(art.glow, e.x - 12f, e.y - 10f, 24f, 24f);
        }
        batch.setColor(Color.WHITE);
    }

    private void drawOrb(SpriteBatch batch, Orb o, float time) {
        int frame = (int) (time * 6f + o.phase * 2f);
        TextureRegion reg = art.orbRegion(o.kind, frame);
        float bob = MathUtils.sin(time * 2.6f + o.phase) * 1.6f;
        batch.setColor(Color.WHITE);
        batch.draw(reg, o.x - 6f, o.y - 6f + bob);
    }

    // =========================================================================
    // Lights & additive glows
    // =========================================================================

    private void drawLights(SpriteBatch batch, SandboxWorld world, float left, float right, float bottom, float top, float time) {
        for (Light2D l : world.arena.lighting.lights) {
            if (l.x + l.radius < left || l.x - l.radius > right || l.y + l.radius < bottom || l.y - l.radius > top) continue;
            // bloom drawn in the unlit overlay; the actual light pool comes from the engine light map
            float flicker = l.intensityAt(time);
            // mild air bloom only; the light on surfaces is produced by the light map
            float bloom = l.radius * 0.72f;
            float alpha = l.radius >= 90f ? 0.2f : 0.12f;
            batch.setColor(l.r, l.g, l.b, flicker * alpha);
            batch.draw(art.glow, l.x - bloom, l.y - bloom, bloom * 2f, bloom * 2f);
        }
    }

    private void drawGlows(SpriteBatch batch, SandboxWorld world, float time) {
        // return portal: violet swirl glow
        float portalCx = world.arena.portalX;
        float portalCy = world.arena.portalY + 27f;
        float pp = 0.5f + 0.5f * MathUtils.sin(time * 2.4f);
        batch.setColor(0.52f, 0.4f, 1f, 0.28f + 0.12f * pp);
        batch.draw(art.glow, portalCx - 40f, portalCy - 40f, 80f, 80f);
        batch.setColor(0.8f, 0.7f, 1f, 0.28f + 0.16f * MathUtils.sin(time * 5.2f));
        batch.draw(art.glow, portalCx - 20f, portalCy - 24f, 40f, 44f);

        // orbs: pulsing halo tinted by the orb's own element; the orb of power is LIGHT (warm
        // white-gold), the dark orb is CORRUPTED (violet-magenta shimmer)
        for (Orb o : world.orbs) {
            float pulse = 0.44f + 0.12f * MathUtils.sin(time * 4.2f + o.phase);
            boolean power = "power".equals(o.kind);
            boolean dark = "dark".equals(o.kind);
            float cr;
            float cg;
            float cb;
            if (power) {
                cr = 1f;
                cg = 0.91f;
                cb = 0.68f;
            } else if (dark) {
                cr = 0.66f;
                cg = 0.26f;
                cb = 0.84f;
            } else {
                int idx = world.elementIndex(o.kind);
                Color ec = Colors.hex(world.data.elements.get(Math.max(0, idx)).color);
                cr = ec.r;
                cg = ec.g;
                cb = ec.b;
            }
            if (power || dark) {
                batch.setColor(cr, cg, cb, pulse + 0.08f);
                batch.draw(art.glow, o.x - 19f, o.y - 19f, 38f, 38f);
                batch.setColor(dark ? 0.95f : 1f, dark ? 0.42f : 0.97f, dark ? 0.62f : 0.86f,
                        0.28f + 0.1f * MathUtils.sin(time * 3f + o.phase));
                batch.draw(art.glow, o.x - 11f, o.y - 11f, 22f, 22f);
            } else {
                batch.setColor(cr, cg, cb, pulse);
                batch.draw(art.glow, o.x - 15f, o.y - 15f, 30f, 30f);
                batch.setColor(1f, 0.9f, 0.76f, 0.18f + 0.07f * MathUtils.sin(time * 3.3f + o.phase));
                batch.draw(art.glow, o.x - 9f, o.y - 9f, 18f, 18f);
            }
        }

        Player p = world.player;
        if (!world.dead) {
            float fx0 = p.pos.x + MathUtils.cos(p.facing) * 8f;
            float fy0 = p.pos.y + 8f + MathUtils.sin(p.facing) * 8f;
            ElementDef el = world.activeSpellDef().element == null ? null : world.data.visual(world.activeSpellDef().element);
            Color col = el == null ? Colors.ORANGE : Colors.hex(el.color);
            // subtle idle hand glow
            batch.setColor(col.r, col.g, col.b, 0.22f + 0.05f * MathUtils.sin(time * 4f));
            batch.draw(art.glow, fx0 - 7f, fy0 - 7f, 14f, 14f);

            if (p.charging) {
                SpellDef spell = world.data.spell(p.spells.get(p.chargingSpell));
                ElementDef sel = world.data.visual(spell.element);
                Color sc = Colors.hex(sel.color);
                float full = Math.max(0.05f, p.chargeFull);
                float pr = Math.min(1f, p.chargeElapsed / full);
                float size = 16f + 30f * pr + MathUtils.sin(time * 22f) * 1.5f;
                batch.setColor(sc.r, sc.g, sc.b, 0.5f + 0.3f * pr);
                batch.draw(art.glow, fx0 - size * 0.5f, fy0 - size * 0.5f, size, size);
            }
            if (p.castFlash > 0f) {
                float a = Math.min(1f, p.castFlash / 0.12f);
                batch.setColor(col.r, col.g, col.b, 0.7f * a);
                batch.draw(art.glow, fx0 - 16f, fy0 - 16f, 32f, 32f);
            }
        }

        // enemies: windup telegraph glow + burn halo
        for (Enemy e : world.enemies) {
            if (!e.alive) continue;
            if (e.state == Enemy.WINDUP) {
                float pr = 1f - Math.max(0f, Math.min(1f, e.stateTimer / Math.max(0.01f, e.windupTotal)));
                float size = 18f + 22f * pr;
                batch.setColor(1f, 0.55f, 0.25f, 0.45f + 0.35f * pr);
                batch.draw(art.glow, e.x - size * 0.5f, e.y - size * 0.5f, size, size);
            }
            if (e.statuses.has("burn")) {
                float s = 22f + 5f * MathUtils.sin(time * 13f + e.animOffset);
                batch.setColor(1f, 0.5f, 0.2f, 0.22f);
                batch.draw(art.glow, e.x - s * 0.5f, e.y - s * 0.5f, s, s);
            }
        }

        // projectile glow
        for (Projectile pr : world.projectiles) {
            float size = Math.max(16f, pr.radius * 6f + pr.spriteScale * 10f);
            batch.setColor(pr.fr, pr.fg, pr.fb, 0.42f);
            batch.draw(art.glow, pr.x - size * 0.5f, pr.y - size * 0.5f, size, size);
        }
    }

    // =========================================================================
    // Enemy overlays
    // =========================================================================

    private void drawEnemyOverlay(SpriteBatch batch, Enemy e, float time) {
        // HP bar (only after taking damage)
        if (e.hpShowTimer > 0f || e.hp < e.maxHp) {
            float a = e.hpShowTimer > 0f ? Math.min(1f, e.hpShowTimer / 0.4f) : 0.6f;
            int x = Math.round(e.x - 10f);
            int y = Math.round(e.y + 11f + e.def.drawOffsetY);
            Draw.rect(batch, art.white, x, y, 20f, 5f, tmp.set(0.06f, 0.045f, 0.08f, 0.85f * a));
            float frac = Math.max(0f, Math.min(1f, e.hp / e.maxHp));
            tmp.set(0.88f, 0.36f, 0.29f, a);
            if (frac > 0f) Draw.rect(batch, art.white, x + 1f, y + 1f, Math.max(1f, 18f * frac), 2f, tmp);
            if (e.statuses.has("burn")) {
                Draw.rect(batch, art.white, x + 1f, y + 1f, Math.max(1f, 18f * frac), 1f, tmp2.set(1f, 0.72f, 0.32f, a));
            }
        }

        // windup marker "!" (kept above the HP bar so the two never merge)
        if (e.state == Enemy.WINDUP) {
            float pr = 1f - Math.max(0f, Math.min(1f, e.stateTimer / Math.max(0.01f, e.windupTotal)));
            int ix = Math.round(e.x - 1f);
            int iy = Math.round(e.y + 23f + e.def.drawOffsetY + MathUtils.sin(time * 30f) * 0.8f);
            if (((int) (time * 26f) & 1) == 0) tmp.set(1f, 0.86f, 0.45f, 1f);
            else tmp.set(1f, 0.42f, 0.28f, 1f);
            Draw.rect(batch, art.white, ix, iy + 2f, 2f, 5f, tmp);
            Draw.rect(batch, art.white, ix, iy - 2f, 2f, 2f, tmp);
            // thin timer bar under the marker
            Draw.rect(batch, art.white, ix - 6f, iy + 9f, 14f, 2f, tmp.set(0.06f, 0.045f, 0.08f, 0.7f));
            Draw.rect(batch, art.white, ix - 5f, iy + 9f, 12f * pr, 2f, tmp.set(1f, 0.62f, 0.3f, 0.95f));
        } else if (e.state == Enemy.RECOVER) {
            // small dim bar for recover
            float pr = 1f - Math.max(0f, Math.min(1f, e.stateTimer / Math.max(0.01f, e.def.recover)));
            int ix = Math.round(e.x - 7f);
            int iy = Math.round(e.y + 23f + e.def.drawOffsetY);
            Draw.rect(batch, art.white, ix, iy, 14f, 2f, tmp.set(0.06f, 0.045f, 0.08f, 0.55f));
            Draw.rect(batch, art.white, ix + 1f, iy, 12f * pr, 2f, tmp.set(0.62f, 0.58f, 0.7f, 0.75f));
        }

        // stun stars
        if (e.statuses.stunned()) {
            for (int k = 0; k < 2; k++) {
                float a = time * 9f + k * MathUtils.PI;
                int sx = Math.round(e.x + MathUtils.cos(a) * 6f - 1f);
                int sy = Math.round(e.y + 20f + e.def.drawOffsetY + MathUtils.sin(a) * 2.5f);
                Draw.rect(batch, art.white, sx, sy, 2f, 2f, tmp.set(1f, 0.9f, 0.45f, 0.95f));
            }
        }
        batch.setColor(Color.WHITE);
    }

    // =========================================================================
    // Combat rune overlay
    // =========================================================================

    public void drawRuneGlow(SpriteBatch batch, RuneDrawing rd) {
        float[][] glyph = rd.rune.glyph;
        float pulse = 0.5f + 0.5f * MathUtils.sin(rd.elapsed * 6f);
        float size = rd.size;

        // big warm halo behind the rune so the whole overlay reads as a spotlight
        float halo = size * 1.38f + pulse * 10f;
        batch.setColor(1f, 0.72f, 0.38f, 0.17f + 0.06f * pulse);
        batch.draw(art.glow, rd.originX - halo * 0.5f, rd.originY - halo * 0.5f, halo, halo);

        // glowing contour underlay
        Color c = tmp.set(1f, 0.72f, 0.36f, 0.34f + 0.10f * pulse);
        for (int i = 1; i < glyph.length; i++) {
            Draw.pixelLine(batch, art.white,
                    rd.worldX(glyph[i - 1][0]), rd.worldY(glyph[i - 1][1]),
                    rd.worldX(glyph[i][0]), rd.worldY(glyph[i][1]), 8, c);
        }
        // glowing traced path
        if (rd.points.size() > 1) {
            Color tc = tmp.set(1f, 0.8f, 0.42f, 0.42f);
            for (int i = 1; i < rd.points.size(); i++) {
                float[] a = rd.points.get(i - 1);
                float[] b = rd.points.get(i);
                Draw.pixelLine(batch, art.white, rd.worldX(a[0]), rd.worldY(a[1]), rd.worldX(b[0]), rd.worldY(b[1]), 10, tc);
            }
        }
        // start beacon glow
        float sx = rd.worldX(glyph[0][0]);
        float sy = rd.worldY(glyph[0][1]);
        float beacon = rd.started ? 20f : 30f + pulse * 9f;
        batch.setColor(1f, 0.86f, 0.55f, rd.started ? 0.34f : 0.55f);
        batch.draw(art.glow, sx - beacon * 0.5f, sy - beacon * 0.5f, beacon, beacon);
    }

    public void drawRuneOverlay(SpriteBatch batch, RuneDrawing rd) {
        float[][] glyph = rd.rune.glyph;
        float pulse = 0.5f + 0.5f * MathUtils.sin(rd.elapsed * 7f);
        float size = rd.size;
        float half = size * 0.5f;

        // dark backdrop disc + corner brackets: the rune is the focus while the world is slowed
        Draw.filledCircle(batch, art.white, Math.round(rd.originX), Math.round(rd.originY), half + 9f,
                tmp.set(0.035f, 0.028f, 0.055f, 0.52f));

        int fsize = Math.round(size) + 16;
        int fx0 = Math.round(rd.originX - fsize * 0.5f);
        int fy0 = Math.round(rd.originY - fsize * 0.5f);
        int arm = 18;
        int t = 2;
        Color bracket = tmp.set(1f, 0.86f, 0.56f, 0.7f + 0.28f * pulse);
        Color faint = tmp.set(1f, 0.86f, 0.56f, 0.14f);
        Draw.rect(batch, art.white, fx0 + arm, fy0, fsize - arm * 2, 1f, faint);
        Draw.rect(batch, art.white, fx0 + arm, fy0 + fsize - 1, fsize - arm * 2, 1f, faint);
        Draw.rect(batch, art.white, fx0, fy0 + arm, 1f, fsize - arm * 2, faint);
        Draw.rect(batch, art.white, fx0 + fsize - 1, fy0 + arm, 1f, fsize - arm * 2, faint);
        Draw.rect(batch, art.white, fx0, fy0 + fsize - t, arm, t, bracket);
        Draw.rect(batch, art.white, fx0, fy0 + fsize - arm, t, arm, bracket);
        Draw.rect(batch, art.white, fx0 + fsize - arm, fy0 + fsize - t, arm, t, bracket);
        Draw.rect(batch, art.white, fx0 + fsize - t, fy0 + fsize - arm, t, arm, bracket);
        Draw.rect(batch, art.white, fx0, fy0, arm, t, bracket);
        Draw.rect(batch, art.white, fx0, fy0, t, arm, bracket);
        Draw.rect(batch, art.white, fx0 + fsize - arm, fy0, arm, t, bracket);
        Draw.rect(batch, art.white, fx0 + fsize - t, fy0, t, arm, bracket);

        // contour: dark underlay -> warm outer stroke -> crisp core
        Color shadow = tmp.set(0.04f, 0.03f, 0.055f, 0.88f);
        for (int i = 1; i < glyph.length; i++) {
            Draw.pixelLine(batch, art.white,
                    rd.worldX(glyph[i - 1][0]), rd.worldY(glyph[i - 1][1]),
                    rd.worldX(glyph[i][0]), rd.worldY(glyph[i][1]), 6, shadow);
        }
        Color outer = tmp.set(1f, 0.7f, 0.33f, 0.94f);
        for (int i = 1; i < glyph.length; i++) {
            Draw.pixelLine(batch, art.white,
                    rd.worldX(glyph[i - 1][0]), rd.worldY(glyph[i - 1][1]),
                    rd.worldX(glyph[i][0]), rd.worldY(glyph[i][1]), 4, outer);
        }
        Color core = tmp.set(1f, 0.94f, 0.72f, 0.8f + 0.2f * pulse);
        for (int i = 1; i < glyph.length; i++) {
            Draw.pixelLine(batch, art.white,
                    rd.worldX(glyph[i - 1][0]), rd.worldY(glyph[i - 1][1]),
                    rd.worldX(glyph[i][0]), rd.worldY(glyph[i][1]), 1, core);
        }

        // end marker
        float[] endPt = glyph[glyph.length - 1];
        int ex = Math.round(rd.worldX(endPt[0]));
        int ey = Math.round(rd.worldY(endPt[1]));
        Draw.rect(batch, art.white, ex - 3, ey - 3, 6f, 6f, tmp.set(0.04f, 0.03f, 0.055f, 0.7f));
        Draw.rect(batch, art.white, ex - 2, ey - 2, 4f, 4f, tmp.set(1f, 0.78f, 0.46f, 0.78f));

        // animated guidance motes travelling along the contour (shows the direction to trace)
        for (int k = 0; k < 3; k++) {
            float tt = Math.floorMod((int) ((rd.elapsed * 0.42f + k / 3f) * 1000f), 1000) / 1000f;
            float[] pt = pointOnPolyline(glyph, tt);
            float mx = rd.worldX(pt[0]);
            float my = rd.worldY(pt[1]);
            Draw.filledCircle(batch, art.white, Math.round(mx), Math.round(my), 2.8f, tmp.set(0.05f, 0.035f, 0.06f, 0.75f));
            Draw.filledCircle(batch, art.white, Math.round(mx), Math.round(my), 1.7f, tmp.set(1f, 0.95f, 0.78f, 0.94f));
        }

        // start marker: bright beacon with pulsing rings; bigger and louder while waiting for LMB
        int sx = Math.round(rd.worldX(glyph[0][0]));
        int sy = Math.round(rd.worldY(glyph[0][1]));
        float ringA = (rd.started ? 8f : 10f) + pulse * 2.8f;
        Draw.pixelCircle(batch, art.white, sx, sy, ringA + 2f, 2, tmp.set(0.04f, 0.03f, 0.055f, 0.7f));
        Draw.pixelCircle(batch, art.white, sx, sy, ringA, 2, tmp.set(1f, 0.9f, 0.62f, 0.96f));
        Draw.pixelCircle(batch, art.white, sx, sy, 4f, 1, tmp.set(1f, 0.96f, 0.8f, 0.9f));
        Draw.filledCircle(batch, art.white, sx, sy, 3.0f, tmp.set(1f, 0.97f, 0.85f, 1f));

        // traced stroke: dark underlay -> warm core -> bright inner line
        if (rd.points.size() > 1) {
            Color under = tmp.set(0.07f, 0.04f, 0.05f, 0.85f);
            for (int i = 1; i < rd.points.size(); i++) {
                float[] a = rd.points.get(i - 1);
                float[] b = rd.points.get(i);
                Draw.pixelLine(batch, art.white, rd.worldX(a[0]), rd.worldY(a[1]), rd.worldX(b[0]), rd.worldY(b[1]), 6, under);
            }
            Color midc = tmp.set(1f, 0.78f, 0.4f, 1f);
            for (int i = 1; i < rd.points.size(); i++) {
                float[] a = rd.points.get(i - 1);
                float[] b = rd.points.get(i);
                Draw.pixelLine(batch, art.white, rd.worldX(a[0]), rd.worldY(a[1]), rd.worldX(b[0]), rd.worldY(b[1]), 4, midc);
            }
            Color hi = tmp.set(1f, 0.96f, 0.82f, 0.95f);
            for (int i = 1; i < rd.points.size(); i++) {
                float[] a = rd.points.get(i - 1);
                float[] b = rd.points.get(i);
                Draw.pixelLine(batch, art.white, rd.worldX(a[0]), rd.worldY(a[1]), rd.worldX(b[0]), rd.worldY(b[1]), 1, hi);
            }
            float[] head = rd.points.get(rd.points.size() - 1);
            int hx = Math.round(rd.worldX(head[0]));
            int hy = Math.round(rd.worldY(head[1]));
            Draw.filledCircle(batch, art.white, hx, hy, 5f, tmp.set(0.06f, 0.04f, 0.05f, 0.85f));
            Draw.filledCircle(batch, art.white, hx, hy, 3.4f, tmp.set(1f, 0.95f, 0.8f, 1f));
        }

        // timer bar under the rune
        float frac = Math.max(0f, Math.min(1f, rd.timeLeft() / Math.max(0.05f, rd.timeLimit)));
        int bw = Math.round(size);
        int bx = Math.round(rd.originX - bw * 0.5f);
        int by = Math.round(rd.originY - half - 20f);
        Draw.rect(batch, art.white, bx - 1, by - 1, bw + 2, 10f, tmp.set(0.03f, 0.025f, 0.045f, 0.9f));
        Draw.rect(batch, art.white, bx, by, bw, 8f, tmp.set(0.13f, 0.1f, 0.15f, 1f));
        Color fillCol;
        if (frac > 0.5f) fillCol = tmp.set(1f, 0.82f, 0.46f, 1f);
        else if (frac > 0.25f) fillCol = tmp.set(1f, 0.64f, 0.32f, 1f);
        else fillCol = tmp.set(0.94f, 0.36f, 0.28f, 1f);
        Draw.rect(batch, art.white, bx + 1, by + 1, Math.max(1f, (bw - 2) * frac), 6f, fillCol);
        Draw.rect(batch, art.white, bx + 1, by + 6, Math.max(1f, (bw - 2) * frac), 1f, tmp.set(1f, 0.95f, 0.8f, 0.35f));
        for (int k = 1; k < 4; k++) {
            Draw.rect(batch, art.white, bx + Math.round(bw * k / 4f), by + 1, 1f, 6f, tmp.set(0.04f, 0.03f, 0.055f, 0.5f));
        }
        batch.setColor(Color.WHITE);
    }

    /** Point at arc-length fraction {@code t} (0..1) along a normalized polyline. */
    public static float[] pointOnPolyline(float[][] path, float t) {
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

    // =========================================================================
    // Aim reticle
    // =========================================================================

    private void drawReticle(SpriteBatch batch, SandboxWorld world, float time) {
        if (world.aimX < 0 || world.aimX > Arena.WIDTH || world.aimY < 0 || world.aimY > Arena.HEIGHT) return;
        if (world.runeDrawing != null) {
            drawAimReticle(batch, world.aimX, world.aimY, null, false, 0f, true);
            return;
        }

        Player p = world.player;
        Color c = new Color(1f, 0.72f, 0.38f, 1f);
        boolean charging = false;
        float chargeProgress = 0f;
        if (world.dead) {
            c.set(0.75f, 0.7f, 0.75f, 0.65f);
        } else if (p.charging) {
            charging = true;
            c.set(1f, 0.9f, 0.62f, 1f);
            chargeProgress = Math.min(1f, p.chargeElapsed / Math.max(0.05f, p.chargeFull));
        } else {
            SpellDef sp = world.activeSpellDef();
            ElementDef el = world.data.visual(sp.element);
            c.set(Colors.hex(el.color));
        }

        // targeting preview for blast spells (crisp pixel circles)
        if (!world.dead) {
            SpellDef sp = world.activeSpellDef();
            if ("blast".equals(sp.archetype)) {
                boolean chargingThis = p.charging && p.chargingSpell == p.activeSpell;
                float pr = 1f;
                if (chargingThis) pr = Math.min(1f, p.chargeElapsed / Math.max(0.05f, p.chargeFull));
                float radius;
                float maxRange;
                if (chargingThis) {
                    float power = 0.55f + 0.45f * pr;
                    radius = sp.charged.radius * (0.82f + 0.18f * power);
                    maxRange = sp.charged.range;
                } else {
                    radius = sp.quick.radius;
                    maxRange = sp.quick.range;
                }
                drawBlastPreview(batch, p.pos.x, p.pos.y + 7f, world.aimX, world.aimY, radius, maxRange, pr, chargingThis, c);
            }
        }
        drawAimReticle(batch, world.aimX, world.aimY, c, charging, chargeProgress, false);
        batch.setColor(Color.WHITE);
    }

    /** Aim crosshair (4 ticks around the pointer) or a small crisp dot while tracing a rune. */
    public void drawAimReticle(SpriteBatch batch, float aimX, float aimY, Color c, boolean charging, float chargeProgress, boolean tracing) {
        int x = Math.round(aimX);
        int y = Math.round(aimY);
        if (tracing) {
            // crisp pointer dot while tracing (symmetric 3x3 core inside a 5x5 dark outline)
            Draw.rect(batch, art.white, x - 2, y - 2, 5f, 5f, tmp.set(0.04f, 0.03f, 0.055f, 0.8f));
            Draw.rect(batch, art.white, x - 1, y - 1, 3f, 3f, tmp.set(1f, 0.94f, 0.76f, 1f));
            batch.setColor(Color.WHITE);
            return;
        }
        Color outline = new Color(0.045f, 0.033f, 0.06f, 0.86f);
        // symmetric pixel crosshair: 4 ticks at equal distance from the centre pixel
        int len = 4;
        int d = 5 + (charging ? 1 + Math.round(chargeProgress * 2f) : 0);
        // dark outline (3px thick blocks)
        Draw.rect(batch, art.white, x - d - len - 1, y - 1, len + 2, 3f, outline);
        Draw.rect(batch, art.white, x + d, y - 1, len + 2, 3f, outline);
        Draw.rect(batch, art.white, x - 1, y - d - len - 1, 3f, len + 2, outline);
        Draw.rect(batch, art.white, x - 1, y + d, 3f, len + 2, outline);
        Draw.rect(batch, art.white, x - 1, y - 1, 3f, 3f, outline);
        // bright 1px cores
        Draw.rect(batch, art.white, x - d - len, y, len, 1f, c);
        Draw.rect(batch, art.white, x + d + 1, y, len, 1f, c);
        Draw.rect(batch, art.white, x, y - d - len, 1f, len, c);
        Draw.rect(batch, art.white, x, y + d + 1, 1f, len, c);
        Draw.rect(batch, art.white, x, y, 1f, 1f, c);
        batch.setColor(Color.WHITE);
    }

    /** Blast-spell landing preview: a soft disc + ring where the blast would land (clamped to the spell range). */
    public void drawBlastPreview(SpriteBatch batch, float ox, float oy, float aimX, float aimY, float radius, float maxRange,
                                 float pr, boolean chargingThis, Color c) {
        float dx = aimX - ox;
        float dy = aimY - oy;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        float tx = ox;
        float ty = oy;
        if (len > 0.5f) {
            float cl = Math.min(len, maxRange);
            tx = ox + dx / len * cl;
            ty = oy + dy / len * cl;
        }
        int txi = Math.round(tx);
        int tyi = Math.round(ty);
        float rr = Math.round(radius);
        float a = chargingThis ? (0.10f + 0.10f * pr) : 0.065f;
        Draw.filledCircle(batch, art.white, txi, tyi, rr, new Color(c.r, c.g, c.b, a));
        Draw.pixelCircle(batch, art.white, txi, tyi, rr, 2, new Color(0.045f, 0.033f, 0.06f, 0.55f));
        Draw.pixelCircle(batch, art.white, txi, tyi, rr, 1, new Color(c.r, c.g, c.b, 0.88f));
        if (chargingThis) {
            Draw.pixelCircle(batch, art.white, txi, tyi, Math.max(4f, rr * pr), 1, new Color(1f, 0.92f, 0.72f, 0.65f));
        }
        batch.setColor(Color.WHITE);
    }
}
