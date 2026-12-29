package com.learnmagic.sandbox;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;
import com.learnmagic.core.RunState;
import com.learnmagic.data.ElementDef;
import com.learnmagic.data.GameData;
import com.learnmagic.data.RuneDef;
import com.learnmagic.data.SpellDef;
import com.learnmagic.gameplay.RuneMatcher;
import com.learnmagic.gameplay.TreeDef;
import com.learnmagic.gfx.Art;
import com.learnmagic.gfx.PixelText;
import com.learnmagic.gfx.Colors;
import com.learnmagic.gfx.Draw;
import com.learnmagic.gfx.Fonts;
import com.learnmagic.i18n.Loc;

/**
 * Minimal in-game HUD in 640x360 logical space. Deliberately has NO control
 * hints, no title overlay and no tutorial boxes during gameplay: only corner
 * status panels and a compact slot bar at the bottom, so the world stays open.
 */
public final class Hud {
    /** Logical width follows the window aspect (adaptive canvas); height stays 360. */
    private float W = 640f;
    private static final float H = 360f;

    private final Art art;
    private final Fonts fonts;
    private final GameData data;
    private final GlyphLayout layout = new GlyphLayout();
    private final Color tmp = new Color();
    private final CombatHud combat = new CombatHud();

    /**
     * Everything the battle HUD shows: HP/MP, the two spell slots, the two rune slots and the
     * charge / trace state. The clearing fills it from {@link SandboxWorld}; the training hall
     * fills it from its own live practice, so both scenes draw the exact same battle HUD.
     */
    public static final class CombatHud {
        public float hp = 100f, maxHp = 100f, mana = 100f, maxMana = 100f, manaDeniedFlash;
        public final String[] spellIds = new String[2];
        public final String[] runeIds = new String[2];
        public int activeSpell;
        public boolean charging;
        public int chargingSpell;
        public float chargeElapsed, chargeFull = 0.7f;
        public int tracingSlot = -1;
        public float manaCostMul = 1f;

        public void reset() {
            hp = maxHp = mana = maxMana = 100f;
            manaDeniedFlash = 0f;
            spellIds[0] = spellIds[1] = null;
            runeIds[0] = runeIds[1] = null;
            activeSpell = 0;
            charging = false;
            chargingSpell = 0;
            chargeElapsed = 0f;
            chargeFull = 0.7f;
            tracingSlot = -1;
            manaCostMul = 1f;
        }
    }

    public Hud(Art art, Fonts fonts, GameData data) {
        this.art = art;
        this.fonts = fonts;
        this.data = data;
    }

    /**
     * Battle HUD of any combat scene: top-left HP/MP panel, top-right orb tray and the
     * bottom-centre slot bar (spells 1/2, runes 3/4). The hero button goes under the HP/MP
     * panel ({@code drawTreeButton(..., sandbox = true, ...)}).
     */
    public void drawCombatHud(SpriteBatch batch, CombatHud c, RunState run, float viewWidth, float time) {
        this.W = viewWidth;
        drawStatus(batch, c, time);
        drawOrbPanel(batch, run, run.elementId, time);
        drawSlots(batch, c, time);
        batch.setColor(Color.WHITE);
    }

    /** Peaceful scenes (town) only show the orb tray in the top-right corner. */
    public void drawOrbsOnly(SpriteBatch batch, RunState run, String selectedElementId, float time, float viewWidth) {
        this.W = viewWidth;
        drawOrbPanel(batch, run, selectedElementId, time);
        batch.setColor(Color.WHITE);
    }

    // =========================================================================
    // Global "Trees" button (top-left in town / interiors, under the HP/MP panel in combat)
    // =========================================================================

    public static final float TREE_BTN_W = 104f, TREE_BTN_H = 26f;

    /** Logical HUD rect {x, y, w, h} of the trees button; {@code sandbox} moves it under the HP/MP panel. */
    public float[] treeButtonRect(float viewWidth, boolean sandbox) {
        return new float[]{10f, sandbox ? 275f : 324f, TREE_BTN_W, TREE_BTN_H};
    }

    public boolean treeButtonHover(float mx, float my, float viewWidth, boolean sandbox) {
        float[] r = treeButtonRect(viewWidth, sandbox);
        return mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3];
    }

    /**
     * The always-available entry point to the progression trees and the battle loadout:
     * a small dark pill with a golden mini-tree icon. It only lights up on hover; a pulsing
     * ember dot appears when at least one tree node can be bought right now.
     */
    public void drawTreeButton(SpriteBatch batch, Loc loc, RunState run, float viewWidth, boolean sandbox, boolean hover, float time) {
        this.W = viewWidth;
        float[] r = treeButtonRect(viewWidth, sandbox);
        float x = r[0], y = r[1], w = r[2], h = r[3];
        Draw.rect(batch, art.white, x, y, w, h, tmp.set(0.075f, 0.06f, 0.09f, hover ? 0.95f : 0.86f));
        Draw.frame(batch, art.white, x, y, w, h, 1f,
                hover ? tmp.set(1f, 0.86f, 0.52f, 0.95f) : tmp.set(0.78f, 0.66f, 0.48f, 0.5f));
        // mini tree: a golden root with three branch nodes (ember, gold, violet)
        float ix = x + 15f, iy = y + h * 0.5f - 1f;
        Draw.pixelLine(batch, art.white, ix, iy - 3f, ix - 5.5f, iy + 4.5f, 1, tmp.set(1f, 0.66f, 0.32f, 0.9f));
        Draw.pixelLine(batch, art.white, ix, iy - 3f, ix + 5.5f, iy + 3.5f, 1, tmp.set(0.82f, 0.7f, 1f, 0.9f));
        Draw.pixelLine(batch, art.white, ix, iy - 3f, ix + 0.5f, iy + 6.5f, 1, tmp.set(0.96f, 0.82f, 0.5f, 0.9f));
        Draw.filledCircle(batch, art.white, ix, iy - 4f, 2.6f, tmp.set(1f, 0.86f, 0.52f, 1f));
        Draw.filledCircle(batch, art.white, ix - 6f, iy + 5f, 2f, tmp.set(1f, 0.6f, 0.28f, 1f));
        Draw.filledCircle(batch, art.white, ix + 0.5f, iy + 7f, 2.2f, tmp.set(1f, 0.86f, 0.52f, 1f));
        Draw.filledCircle(batch, art.white, ix + 6f, iy + 4f, 2f, tmp.set(0.78f, 0.62f, 1f, 1f));
        Draw.rect(batch, art.white, Math.round(ix) - 1, Math.round(iy - 5f), 2f, 2f, tmp.set(1f, 0.98f, 0.86f, 0.9f));
        text(batch, fonts.small, loc.t("hud.trees"), x + 27f, y + h - 7f,
                hover ? tmp.set(1f, 0.94f, 0.78f, 1f) : tmp.set(0.94f, 0.87f, 0.74f, 0.96f), true);
        if (TreeDef.anyTreeAffordable(run)) {
            float p = 0.62f + 0.38f * MathUtils.sin(time * 4.6f);
            float dx = x + w - 10f, dy = y + h * 0.5f;
            Draw.filledCircle(batch, art.white, dx, dy, 4.4f, tmp.set(0.06f, 0.05f, 0.07f, 0.95f));
            Draw.filledCircle(batch, art.white, dx, dy, 3.1f, tmp.set(1f, 0.84f, 0.48f, p));
        }
        batch.setColor(Color.WHITE);
    }


    public void draw(SpriteBatch batch, SandboxWorld w, Color flashRgba, float viewWidth) {
        this.W = viewWidth;
        float time = w.realTime;

        // ---- full-screen mood overlays ---------------------------------------
        batch.setColor(Color.WHITE);
        batch.draw(art.vignette, 0, 0, W, H);

        if (w.runeDrawing != null) {
            // barely-there darkening + a stronger vignette: keeps colours saturated while focusing on the rune
            Draw.rect(batch, art.white, 0, 0, W, H, tmp.set(0.02f, 0.02f, 0.035f, 0.10f));
            batch.setColor(1f, 1f, 1f, 0.6f);
            batch.draw(art.vignette, 0, 0, W, H);
        }
        if (flashRgba.a > 0f) {
            Draw.rect(batch, art.white, 0, 0, W, H, flashRgba);
        }
        if (w.hurtFlash > 0f) {
            // subtle edge-of-screen hurt tint; never a full pink wash over the world
            Draw.rect(batch, art.white, 0, 0, W, H, tmp.set(0.78f, 0.08f, 0.08f, 0.07f * (w.hurtFlash / 0.35f)));
            batch.setColor(1f, 1f, 1f, 0.5f * (w.hurtFlash / 0.35f));
            batch.draw(art.vignette, 0, 0, W, H);
        }
        if (w.respawnFlash > 0f) {
            Draw.rect(batch, art.white, 0, 0, W, H, tmp.set(1f, 0.88f, 0.62f, 0.2f * (w.respawnFlash / 0.5f)));
        }

        fillCombat(combat, w);
        drawStatus(batch, combat, time);
        drawOrbPanel(batch, w.run, w.player.elementId, time);
        drawSlots(batch, combat, time);
        drawMessages(batch, w);

        if (w.dead) {
            drawDeath(batch, w);
        }
        batch.setColor(Color.WHITE);
    }

    /** Pause menu: dimmed world + a small keyboard-driven panel (the only place with key hints). */
    public void drawPause(SpriteBatch batch, Loc loc, float viewWidth) {
        drawPause(batch, loc, viewWidth, false);
    }

    /** Pause panel; {@code showJournal} adds the journal key line (town and interiors only). */
    public void drawPause(SpriteBatch batch, Loc loc, float viewWidth, boolean showJournal) {
        drawPause(batch, loc, viewWidth, showJournal, null);
    }

    /**
     * Pause panel; {@code showJournal} adds the journal key line (town and interiors only),
     * {@code updateBadge} (a version string, may be null) marks an available update in the
     * "U - updates" line. The version is printed in small type at the bottom of the panel.
     */
    public void drawPause(SpriteBatch batch, Loc loc, float viewWidth, boolean showJournal, String updateBadge) {
        this.W = viewWidth;
        Draw.rect(batch, art.white, 0, 0, W, H, tmp.set(0.025f, 0.02f, 0.04f, 0.66f));
        float pw = 392f;
        // title + divider + one body line per entry + version caption at the bottom
        int lines = showJournal ? 7 : 6;
        float ph = 78f + lines * 29f + 22f;
        float px = Math.round(W * 0.5f - pw * 0.5f);
        float py = Math.round(H * 0.5f - ph * 0.5f);
        Draw.rect(batch, art.white, px, py, pw, ph, tmp.set(0.06f, 0.048f, 0.08f, 0.94f));
        Draw.frame(batch, art.white, px, py, pw, ph, 1f, tmp.set(0.9f, 0.72f, 0.46f, 0.45f));
        Draw.rect(batch, art.white, px + 1, py + ph - 2, pw - 2, 1f, tmp.set(1f, 0.9f, 0.72f, 0.1f));

        textCentered(batch, fonts.title, loc.t("pause.title"), W * 0.5f, py + ph - 18f, tmp.set(0.98f, 0.86f, 0.64f, 1f), true);
        Draw.rect(batch, art.white, W * 0.5f - 48f, py + ph - 52f, 96f, 1f, tmp.set(0.9f, 0.72f, 0.46f, 0.35f));
        int row = 0;
        float top = py + ph - 68f;
        textCentered(batch, fonts.body, loc.t("pause.resume"), W * 0.5f, top - row++ * 29f, tmp.set(0.96f, 0.9f, 0.82f, 0.95f), true);
        textCentered(batch, fonts.body, loc.t("pause.tree"), W * 0.5f, top - row++ * 29f, tmp.set(1f, 0.9f, 0.64f, 1f), true);
        textCentered(batch, fonts.body, loc.t("pause.lang"), W * 0.5f, top - row++ * 29f, tmp.set(0.96f, 0.9f, 0.82f, 0.95f), true);
        if (showJournal) {
            textCentered(batch, fonts.body, loc.t("pause.journal"), W * 0.5f, top - row++ * 29f, tmp.set(0.96f, 0.9f, 0.82f, 0.95f), true);
        }
        textCentered(batch, fonts.body, loc.t("pause.quit"), W * 0.5f, top - row++ * 29f, tmp.set(0.84f, 0.78f, 0.76f, 0.92f), true);
        String upd = loc.t("pause.updates") + (updateBadge != null ? "  ·  " + updateBadge : "");
        textCentered(batch, fonts.body, upd, W * 0.5f, top - row++ * 29f,
                updateBadge != null ? tmp.set(1f, 0.86f, 0.56f, 1f) : tmp.set(0.96f, 0.9f, 0.82f, 0.95f), true);
        textCentered(batch, fonts.body, loc.t("pause.menu"), W * 0.5f, top - row++ * 29f, tmp.set(0.86f, 0.8f, 0.78f, 0.9f), true);
        textCentered(batch, fonts.tiny, "Learn Magic  v" + com.learnmagic.core.AppInfo.VERSION, W * 0.5f, py + 11f,
                tmp.set(0.56f, 0.53f, 0.58f, 0.9f), false);
        batch.setColor(Color.WHITE);
    }

    // =========================================================================
    // Top-left: HP / MP
    // =========================================================================

    /** Fills the shared battle HUD state from the clearing world. */
    private void fillCombat(CombatHud c, SandboxWorld w) {
        c.reset();
        Player p = w.player;
        c.hp = p.hp;
        c.maxHp = p.maxHp;
        c.mana = p.mana;
        c.maxMana = p.maxMana;
        c.manaDeniedFlash = w.manaDeniedFlash;
        for (int i = 0; i < 2 && i < p.spells.size; i++) c.spellIds[i] = p.spells.get(i);
        for (int i = 0; i < 2 && i < p.runes.size; i++) c.runeIds[i] = p.runes.get(i);
        c.activeSpell = p.activeSpell;
        c.charging = p.charging;
        c.chargingSpell = p.chargingSpell;
        c.chargeElapsed = p.chargeElapsed;
        c.chargeFull = p.chargeFull;
        c.tracingSlot = w.runeDrawing != null ? w.runeDrawing.slot : -1;
        c.manaCostMul = w.mods.manaCostMul();
    }

    private void drawStatus(SpriteBatch batch, CombatHud c, float time) {
        float px = 10f;
        float py = H - 10f - 42f; // 308
        float pw = 180f;
        float ph = 42f;
        Draw.rect(batch, art.white, px, py, pw, ph, tmp.set(0.06f, 0.048f, 0.08f, 0.74f));
        Draw.frame(batch, art.white, px, py, pw, ph, 1f, tmp.set(0.86f, 0.68f, 0.45f, 0.36f));
        Draw.rect(batch, art.white, px + 1f, py + ph - 2f, pw - 2f, 1f, tmp.set(1f, 0.9f, 0.72f, 0.08f));

        float cap = fonts.small.getCapHeight();

        // HP row (integer coordinates keep bars crisp)
        float hpBarX = px + 30f;
        float hpBarY = 333f;
        float hpBarW = 74f;
        float hpBarH = 8f;
        float hpFrac = Math.max(0f, Math.min(1f, c.hp / c.maxHp));
        text(batch, fonts.small, "HP", px + 8f, 337f + cap * 0.5f, Colors.CREAM, true);
        Draw.rect(batch, art.white, hpBarX - 1f, hpBarY - 1f, hpBarW + 2f, hpBarH + 2f, tmp.set(0.03f, 0.025f, 0.045f, 0.95f));
        Draw.rect(batch, art.white, hpBarX, hpBarY, hpBarW, hpBarH, tmp.set(0.16f, 0.1f, 0.12f, 1f));
        if (hpFrac > 0f) {
            float fillW = Math.max(1f, hpBarW * hpFrac);
            float pulse = hpFrac < 0.3f ? (0.72f + 0.28f * MathUtils.sin(time * 11f)) : 1f;
            Draw.rect(batch, art.white, hpBarX + 1f, hpBarY + 1f, Math.max(0f, fillW - 2f), hpBarH - 2f,
                    tmp.set(0.88f * pulse, 0.35f * pulse, 0.28f * pulse, 1f));
            Draw.rect(batch, art.white, hpBarX + 1f, hpBarY + hpBarH - 3f, Math.max(0f, fillW - 2f), 1f, tmp.set(1f, 0.62f, 0.5f, 0.45f));
        }
        for (int i = 1; i < 4; i++) {
            Draw.rect(batch, art.white, hpBarX + Math.round(hpBarW * i / 4f), hpBarY + 1f, 1f, hpBarH - 2f, tmp.set(0.05f, 0.04f, 0.07f, 0.55f));
        }
        textRight(batch, fonts.small, Math.round(c.hp) + "/" + Math.round(c.maxHp), px + pw - 8f, 337f + cap * 0.5f, Colors.CREAM, true);

        // MP row
        float mpBarX = px + 30f;
        float mpBarY = 320f;
        float mpBarW = 74f;
        float mpBarH = 7f;
        float mpFrac = Math.max(0f, Math.min(1f, c.mana / c.maxMana));
        text(batch, fonts.small, "MP", px + 8f, 323.5f + cap * 0.5f, Colors.CREAM, true);
        float denied = c.manaDeniedFlash > 0f ? c.manaDeniedFlash / 0.45f : 0f;
        float shake = denied > 0f ? Math.round(MathUtils.sin(time * 70f) * 1.2f * denied) : 0f;
        Draw.rect(batch, art.white, mpBarX - 1f + shake, mpBarY - 1f, mpBarW + 2f, mpBarH + 2f, tmp.set(0.03f, 0.025f, 0.045f, 0.95f));
        Draw.rect(batch, art.white, mpBarX + shake, mpBarY, mpBarW, mpBarH, tmp.set(0.1f, 0.12f, 0.16f, 1f));
        if (mpFrac > 0f) {
            float fillW = Math.max(1f, mpBarW * mpFrac);
            float r = 0.32f + 0.55f * denied;
            float g = 0.76f - 0.5f * denied;
            float b = 0.86f - 0.55f * denied;
            Draw.rect(batch, art.white, mpBarX + 1f + shake, mpBarY + 1f, Math.max(0f, fillW - 2f), mpBarH - 2f, tmp.set(r, g, b, 1f));
            Draw.rect(batch, art.white, mpBarX + 1f + shake, mpBarY + mpBarH - 3f, Math.max(0f, fillW - 2f), 1f, tmp.set(0.72f, 0.95f, 1f, 0.45f));
        }
        textRight(batch, fonts.small, Math.round(c.mana) + "/" + Math.round(c.maxMana), px + pw - 8f, 323.5f + cap * 0.5f, Colors.CREAM, true);
    }

    // =========================================================================
    // Top-right: orb spheres
    // =========================================================================

    /**
     * Compact orb tray: all four elemental orbs (fixed order fire, water, earth, air) + the universal
     * orb of power, as small 12x12 spheres with counts underneath. The player's own element and the
     * orb of power are fully opaque; the other three elements are only slightly transparent (~75%),
     * so every orb still reads as a real, useful resource. No underline or other marker: the chosen
     * element simply stands out as the fully opaque elemental sphere, while the fixed order + hue
     * identify every orb on any player's HUD.
     */
    private void drawOrbPanel(SpriteBatch batch, RunState run, String selectedElementId, float time) {
        int elements = Math.min(4, data.elements.size());
        // the dark orb is a rare resource: its cell appears in the tray once the hero owns at least one
        boolean showDark = run.darkOrbs > 0;
        float cellW = 30f;
        float padX = 6f;
        float divGap = 9f;
        float ow = padX + elements * cellW + divGap + (showDark ? 2f : 1f) * cellW + padX;
        float oh = 36f;
        float ox = W - 8f - ow;
        float oy = H - 8f - oh;
        Draw.rect(batch, art.white, ox, oy, ow, oh, tmp.set(0.06f, 0.048f, 0.08f, 0.46f));
        Draw.frame(batch, art.white, ox, oy, ow, oh, 1f, tmp.set(0.65f, 0.52f, 0.42f, 0.22f));

        int frame = (int) (time * 6f);
        float iconY = oy + oh - 4f - 12f; // 12x12 icon, 4 px top padding
        float countTop = iconY - 2f;      // count sits right under the sphere

        for (int i = 0; i < elements; i++) {
            ElementDef def = data.elements.get(i);
            int count = i < run.elementOrbs.length ? run.elementOrbs[i] : 0;
            boolean selected = def.id.equals(selectedElementId);
            // own element = fully opaque; other elements = mild transparency, never greyed out
            float alpha = selected ? 1f : 0.75f;
            float cx = ox + padX + i * cellW;
            batch.setColor(1f, 1f, 1f, alpha);
            batch.draw(art.orbRegion(def.id, frame), cx + (cellW - 12f) * 0.5f, iconY, 12f, 12f);
            batch.setColor(Color.WHITE);
            Color countCol = selected ? tmp.set(1f, 0.95f, 0.86f, 1f) : tmp.set(0.93f, 0.87f, 0.79f, 0.78f);
            textCentered(batch, fonts.small, "×" + count, cx + cellW * 0.5f, countTop, countCol, true);
        }

        // divider + special orbs: the orb of power is the LIGHT one (always shown, warm ivory-gold),
        // the corrupted dark orb appears next to it once the hero owns at least one
        float dividerX = Math.round(ox + padX + elements * cellW + divGap * 0.5f);
        Draw.rect(batch, art.white, dividerX, oy + 5f, 1f, oh - 10f, tmp.set(0.9f, 0.72f, 0.46f, 0.18f));
        float px = ox + padX + elements * cellW + divGap;
        batch.setColor(Color.WHITE);
        batch.draw(art.orbRegion("power", frame), px + (cellW - 12f) * 0.5f, iconY, 12f, 12f);
        textCentered(batch, fonts.small, "×" + run.powerOrbs, px + cellW * 0.5f, countTop,
                tmp.set(1f, 0.93f, 0.74f, 1f), true);
        if (showDark) {
            float dx = px + cellW;
            batch.setColor(Color.WHITE);
            batch.draw(art.orbRegion("dark", frame), dx + (cellW - 12f) * 0.5f, iconY, 12f, 12f);
            textCentered(batch, fonts.small, "×" + run.darkOrbs, dx + cellW * 0.5f, countTop,
                    tmp.set(0.84f, 0.62f, 0.95f, 1f), true);
        }
        batch.setColor(Color.WHITE);
    }

    /** Sprite shown for a spell in a slot: its quick projectile, or the element's ball for blasts. */
    private TextureRegion spellSprite(SpellDef spell) {
        if (spell.quick != null && spell.quick.sprite != null && !spell.quick.sprite.isEmpty()) {
            return art.projectile(spell.quick.sprite);
        }
        String el = spell.element == null ? "fire" : spell.element;
        return art.projectile("fire".equals(el) ? "fireball" : "fireball_" + el);
    }

    // =========================================================================
    // Bottom-centre: compact slots only (no hint text)
    // =========================================================================

    private void drawSlots(SpriteBatch batch, CombatHud c, float time) {
        float spellSize = 36f;
        float spellGap = 5f;
        float runeSize = 32f;
        float runeGap = 5f;
        float groupGap = 11f;
        float spellsW = spellSize * 2f + spellGap;
        float runesW = runeSize * 2f + runeGap;
        float totalW = spellsW + groupGap + runesW;
        float startX = Math.round(W * 0.5f - totalW * 0.5f); // 241
        float spellY = 9f;
        float runeY = 11f;
        float runeStart = startX + spellsW + groupGap;

        // small translucent backdrop; the rest of the bottom is open world
        Draw.rect(batch, art.white, startX - 7f, 4f, totalW + 14f, 48f, tmp.set(0.045f, 0.037f, 0.058f, 0.4f));
        Draw.rect(batch, art.white, startX - 7f, 51.5f, totalW + 14f, 1f, tmp.set(0.9f, 0.72f, 0.46f, 0.16f));

        // ---- spell slots (1/2) ----------------------------------------------
        for (int i = 0; i < 2; i++) {
            if (c.spellIds[i] == null) continue;
            SpellDef spell = data.spell(c.spellIds[i]);
            float sx = startX + i * (spellSize + spellGap);
            boolean active = c.activeSpell == i;
            boolean chargingThis = c.charging && c.chargingSpell == i && active;
            boolean affordable = c.mana + 1e-3f >= spell.quick.manaCost;

            Draw.rect(batch, art.white, sx, spellY, spellSize, spellSize, tmp.set(0.07f, 0.055f, 0.09f, 0.86f));
            if (active) {
                float pulse = 0.85f + 0.15f * MathUtils.sin(time * 8f);
                Color border = chargingThis ? tmp.set(1f, 0.92f, 0.7f, pulse) : tmp.set(0.95f, 0.7f, 0.37f, 1f);
                Draw.frame(batch, art.white, sx, spellY, spellSize, spellSize, 2f, border);
                Draw.rect(batch, art.white, sx + 1f, spellY + spellSize - 1f, spellSize - 2f, 1f, tmp.set(1f, 0.82f, 0.55f, 0.25f));
            } else {
                Draw.frame(batch, art.white, sx, spellY, spellSize, spellSize, 1f, tmp.set(0.42f, 0.36f, 0.46f, 0.88f));
            }
            // the slot shows the spell's own quick-cast sprite (element-recoloured); blast
            // spells have no projectile, so they show the orb ball of their element
            TextureRegion icon = spellSprite(spell);
            float iconScale = Math.min(3f, 24f / Math.max(1, Math.max(icon.getRegionWidth(), icon.getRegionHeight())));
            float iw = icon.getRegionWidth() * iconScale;
            float ih = icon.getRegionHeight() * iconScale;
            batch.setColor(1f, 1f, 1f, affordable ? 1f : 0.45f);
            batch.draw(icon, Math.round(sx + spellSize * 0.5f - iw * 0.5f), Math.round(spellY + spellSize * 0.5f - ih * 0.5f), iw, ih);
            batch.setColor(Color.WHITE);
            // key badge (slot number, not a tutorial hint)
            Draw.rect(batch, art.white, sx + 2f, spellY + spellSize - 13f, 12f, 11f, tmp.set(0.04f, 0.03f, 0.06f, 0.82f));
            textCentered(batch, fonts.tiny, Integer.toString(i + 1), sx + 7.5f, spellY + spellSize - 3f,
                    active ? tmp.set(1f, 0.9f, 0.68f, 1f) : tmp.set(0.9f, 0.85f, 0.8f, 0.82f), false);
            if (chargingThis) {
                float full = Math.max(0.05f, c.chargeFull);
                float pr = Math.min(1f, c.chargeElapsed / full);
                Draw.rect(batch, art.white, sx + 3f, spellY + 3f, spellSize - 6f, 4f, tmp.set(0.04f, 0.03f, 0.06f, 0.9f));
                Draw.rect(batch, art.white, sx + 4f, spellY + 4f, Math.max(1f, (spellSize - 8f) * pr), 2f, tmp.set(1f, 0.82f, 0.46f, 1f));
            }
        }

        // ---- rune slots (3/4) -------------------------------------------------
        for (int i = 0; i < 2; i++) {
            if (c.runeIds[i] == null) continue;
            RuneDef rune = data.rune(c.runeIds[i]);
            float sx = runeStart + i * (runeSize + runeGap);
            boolean tracing = c.tracingSlot == i;
            boolean affordable = c.mana + 1e-3f >= rune.manaCost * c.manaCostMul;
            Color glyphCol;
            Draw.rect(batch, art.white, sx, runeY, runeSize, runeSize, tmp.set(0.065f, 0.05f, 0.085f, 0.86f));
            if (tracing) {
                float pulse = 0.8f + 0.2f * MathUtils.sin(time * 12f);
                Draw.frame(batch, art.white, sx, runeY, runeSize, runeSize, 2f, tmp.set(1f, 0.86f, 0.55f, pulse));
                glyphCol = tmp.set(1f, 0.9f, 0.62f, 1f);
            } else {
                Draw.frame(batch, art.white, sx, runeY, runeSize, runeSize, 1f,
                        affordable ? tmp.set(0.55f, 0.45f, 0.4f, 0.88f) : tmp.set(0.25f, 0.22f, 0.3f, 0.88f));
                glyphCol = affordable ? tmp.set(1f, 0.76f, 0.45f, 0.95f) : tmp.set(0.45f, 0.4f, 0.45f, 0.7f);
            }
            Draw.pixelPath(batch, art.white, rune.glyph, rune.glyph.length, sx + runeSize * 0.5f, runeY + runeSize * 0.5f - 1f,
                    21f, 1, glyphCol);
            Draw.rect(batch, art.white, sx + 2f, runeY + runeSize - 12f, 11f, 10f, tmp.set(0.04f, 0.03f, 0.06f, 0.82f));
            textCentered(batch, fonts.tiny, Integer.toString(i + 3), sx + 7f, runeY + runeSize - 3f,
                    tracing ? tmp.set(1f, 0.9f, 0.68f, 1f) : tmp.set(0.88f, 0.82f, 0.78f, 0.82f), false);
        }
        batch.setColor(Color.WHITE);
    }

    // =========================================================================
    // Messages / overlays (only gameplay feedback, no tutorials)
    // =========================================================================

    private void drawMessages(SpriteBatch batch, SandboxWorld w) {
        // rune evaluation readout
        if (w.lastRune != null && w.lastRuneTimer > 0f) {
            drawRuneReadout(batch, w.loc, w.data, w.lastRune, w.lastRuneId, Math.min(1f, w.lastRuneTimer / 0.45f));
        }
        // short toast (not enough mana, respawn); hidden while a rune is active
        boolean hasToast = w.toastTimer > 0f && w.toastText != null && !w.toastText.isEmpty() && w.runeDrawing == null;
        boolean hasTicker = w.runeDrawing == null && !w.dead && hasActivePickups(w);
        if (hasToast) {
            float a = Math.min(1f, w.toastTimer / 0.4f);
            boxTextCentered(batch, fonts.small, w.toastText, W * 0.5f, 84f,
                    tmp.set(w.toastColor.r, w.toastColor.g, w.toastColor.b, a));
        } else if (hasTicker) {
            drawPickupTicker(batch, w, 84f);
        }
        // ephemeral spell name when switching slots (appears for ~1.8 s, then disappears)
        if (w.announceTimer > 0f && w.announceKey != null && !w.announceKey.isEmpty() && w.runeDrawing == null && !w.dead
                && !hasToast && !hasTicker) {
            float a = Math.min(1f, w.announceTimer / 0.45f) * Math.min(1f, (1.8f - w.announceTimer) / 0.12f + 0.2f);
            boxTextCentered(batch, fonts.small, w.loc.t(w.announceKey), W * 0.5f, 72f, tmp.set(0.96f, 0.9f, 0.82f, a * 0.95f));
        }
    }

    /** Rune verdict after a trace: name + success/fail, power/accuracy/speed (also shown in the training hall). */
    public void drawRuneReadout(SpriteBatch batch, Loc loc, GameData data, RuneMatcher.Result r, String runeId, float a) {
        String name = loc.t(data.rune(runeId).nameKey);
        int accPct = Math.round(r.accuracy * 100f);
        int spdPct = Math.round(r.speed * 100f);
        if (r.success) {
            int bonus = Math.round((r.power - 1f) * 100f);
            String l1 = name + " · " + loc.t("rune.success");
            String l2 = loc.f("rune.power", bonus) + " · " + loc.f("rune.accuracy", accPct) + " · " + loc.f("rune.speed", spdPct);
            boxTextCentered(batch, fonts.body, l1, W * 0.5f, 134f, tmp.set(1f, 0.86f, 0.55f, a));
            boxTextCentered(batch, fonts.small, l2, W * 0.5f, 112f, tmp.set(0.96f, 0.92f, 0.84f, a));
        } else {
            String l1 = name + " · " + loc.t("rune.fail");
            String l2 = loc.f("rune.accuracy", accPct) + " · " + loc.f("rune.speed", spdPct) + " · " + loc.t("rune.fail.sub");
            boxTextCentered(batch, fonts.small, l1, W * 0.5f, 128f, tmp.set(1f, 0.62f, 0.55f, a));
            boxTextCentered(batch, fonts.small, l2, W * 0.5f, 110f, tmp.set(0.86f, 0.78f, 0.8f, a));
        }
    }

    private boolean hasActivePickups(SandboxWorld w) {
        for (int i = 0; i < SandboxWorld.PICKUP_SLOTS; i++) {
            if (w.pickupCounts[i] > 0 && w.pickupTimers[i] > 0f) return true;
        }
        return false;
    }

    /**
     * Pickup ticker: "Огонь +2 · Сила +1" style line, one coloured token per orb kind.
     * Repeated pickups of the same kind keep bumping its counter (+1, +2, +3...) while the
     * shared hold timer keeps resetting; after a pause the counter clears and starts from +1.
     */
    private void drawPickupTicker(SpriteBatch batch, SandboxWorld w, float topY) {
        int[] slots = new int[SandboxWorld.PICKUP_SLOTS];
        int n = 0;
        float minTimer = Float.MAX_VALUE;
        for (int i = 0; i < SandboxWorld.PICKUP_SLOTS; i++) {
            if (w.pickupCounts[i] > 0 && w.pickupTimers[i] > 0f) {
                slots[n++] = i;
                minTimer = Math.min(minTimer, w.pickupTimers[i]);
            }
        }
        if (n == 0) return;
        float alpha = Math.max(0f, Math.min(1f, minTimer / 0.3f));

        String[] texts = new String[n];
        Color[] cols = new Color[n];
        float total = 0f;
        String sep = " · ";
        layout.setText(fonts.small, sep);
        float sepW = layout.width;
        for (int k = 0; k < n; k++) {
            int slot = slots[k];
            if (slot < data.elements.size()) {
                ElementDef def = data.elements.get(slot);
                texts[k] = w.loc.t(def.nameKey) + " +" + w.pickupCounts[slot];
                Color glow = Colors.hex(def.glow);
                cols[k] = new Color(glow.r, glow.g, glow.b, alpha);
            } else if (slot == 4) {
                // orb of power: light, warm ivory-gold token
                texts[k] = w.loc.t("ui.orb.power") + " +" + w.pickupCounts[slot];
                cols[k] = new Color(1f, 0.93f, 0.74f, alpha);
            } else {
                // dark orb: corrupted violet-magenta token
                texts[k] = w.loc.t("ui.orb.dark") + " +" + w.pickupCounts[slot];
                cols[k] = new Color(0.86f, 0.6f, 0.97f, alpha);
            }
            layout.setText(fonts.small, texts[k]);
            total += layout.width + (k > 0 ? sepW : 0f);
        }

        float h = fonts.small.getLineHeight();
        float bx = Math.round(W * 0.5f - total * 0.5f) - 6f;
        float by = Math.round(topY) - h - 3f;
        float bw = Math.round(total) + 12f;
        float bh = Math.round(h) + 6f;
        Draw.rect(batch, art.white, bx, by, bw, bh, tmp.set(0.045f, 0.035f, 0.06f, 0.62f * alpha));
        Draw.frame(batch, art.white, bx, by, bw, bh, 1f, tmp.set(0.9f, 0.72f, 0.46f, 0.2f * alpha));

        float x = Math.round(W * 0.5f - total * 0.5f);
        float y = Math.round(topY);
        for (int k = 0; k < n; k++) {
            if (k > 0) {
                text(batch, fonts.small, sep, x, y, tmp.set(0.85f, 0.8f, 0.75f, 0.62f * alpha), true);
                x += sepW;
            }
            text(batch, fonts.small, texts[k], x, y, cols[k], true);
            layout.setText(fonts.small, texts[k]);
            x += layout.width;
        }
    }

    private void drawDeath(SpriteBatch batch, SandboxWorld w) {
        float a = Math.min(1f, w.deadTime / 0.55f);
        Draw.rect(batch, art.white, 0, 0, W, H, tmp.set(0.035f, 0.025f, 0.055f, 0.68f * a));
        textCentered(batch, fonts.big, w.loc.t("ui.dead.title"), W * 0.5f, 228f, tmp.set(0.98f, 0.9f, 0.78f, a), true);
        textCentered(batch, fonts.body, w.loc.t("ui.dead.sub"), W * 0.5f, 178f, tmp.set(0.9f, 0.84f, 0.8f, a * 0.95f), true);
        Draw.rect(batch, art.white, W * 0.5f - 40f, 164f, 80f, 1f, tmp.set(0.95f, 0.7f, 0.4f, 0.45f * a));
    }

    // =========================================================================
    // Text helpers (y is the top of the text line)
    // =========================================================================

    private void text(SpriteBatch batch, BitmapFont font, String s, float x, float y, Color color, boolean shadow) {
        PixelText.draw(batch, layout, font, s, x, y, color, shadow);
    }

    private void textCentered(SpriteBatch batch, BitmapFont font, String s, float cx, float y, Color color, boolean shadow) {
        PixelText.centered(batch, layout, font, s, cx, y, color, shadow);
    }

    private void textRight(SpriteBatch batch, BitmapFont font, String s, float rightX, float y, Color color, boolean shadow) {
        if (s == null || s.isEmpty()) return;
        layout.setText(font, s);
        text(batch, font, s, Math.round(rightX - layout.width), y, color, shadow);
    }

    /** Centered text with a dark pixel backdrop. */
    public void boxTextCentered(SpriteBatch batch, BitmapFont font, String s, float cx, float topY, Color color) {
        if (s == null || s.isEmpty()) return;
        float cr = color.r;
        float cg = color.g;
        float cb = color.b;
        float a = color.a;
        layout.setText(font, s);
        float w = layout.width;
        float h = layout.height;
        float x = Math.round(cx - w * 0.5f);
        float y = Math.round(topY);
        float bx = Math.round(cx - w * 0.5f) - 6f;
        float by = y - h - 4f;
        float bw = Math.round(w) + 12f;
        float bh = Math.round(h) + 8f;
        Draw.rect(batch, art.white, bx, by, bw, bh, tmp.set(0.045f, 0.035f, 0.06f, 0.62f * a));
        Draw.frame(batch, art.white, bx, by, bw, bh, 1f, tmp.set(0.9f, 0.72f, 0.46f, 0.2f * a));
        Color c = tmp.set(cr, cg, cb, a);
        text(batch, font, s, x, y, c, true);
    }
}
