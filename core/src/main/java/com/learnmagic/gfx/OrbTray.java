package com.learnmagic.gfx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.learnmagic.core.RunState;
import com.learnmagic.data.GameData;
import com.learnmagic.i18n.Loc;

/**
 * The orb tray exactly as it looks in the game HUD: animated orb sprites in a single row
 * (fire, water, earth, air | orb of power | dark orb) with their counts underneath and NO
 * captions. The dark cell is always there — until the hero owns a dark orb it is a dim grey
 * orb with a "?" instead of a count, so the tray width never jumps. Drawn identically in
 * combat, the training hall, the hero window, the shop and the crucible (top-right corner).
 * In windows the name of the orb appears only while the pointer is over its cell.
 */
public final class OrbTray {
    /** Order of the orb kinds: 0..3 elements in data order, 4 = orb of power, 5 = dark orb. */
    public static final int POWER = 4, DARK = 5;
    /** Cells after the elements: the orb of power and the dark orb. */
    private static final int EXTRAS = 2;
    private static final float CELL_W = 30f, PAD = 6f, DIV = 9f, H = 36f;
    private static final Color TMP = new Color();
    private static final Color TMP2 = new Color();
    private static final GlyphLayout LAYOUT = new GlyphLayout();

    private OrbTray() {
    }

    /** Number of elements in the data (always 4 in the shipped game). */
    public static int elements(GameData data) {
        return Math.min(4, data.elements.size());
    }

    public static int count(RunState run, int kind) {
        if (kind == POWER) return run.powerOrbs;
        if (kind == DARK) return run.darkOrbs;
        return kind >= 0 && kind < run.elementOrbs.length ? run.elementOrbs[kind] : 0;
    }

    public static String spriteName(GameData data, int kind) {
        if (kind == POWER) return "power";
        if (kind == DARK) return "dark";
        return kind >= 0 && kind < elements(data) ? data.elements.get(kind).id : "fire";
    }

    /** Localized orb name: element name for 0..3, the special orb names otherwise. */
    public static String orbName(Loc loc, GameData data, int kind) {
        if (kind == POWER) return loc.t("ui.orb.power");
        if (kind == DARK) return loc.t("ui.orb.dark");
        return loc.t("element." + data.elements.get(Math.max(0, Math.min(elements(data) - 1, kind))).id);
    }

    /** Width of the tray (constant: the dark cell is always present). */
    public static float width(GameData data) {
        return PAD * 2f + (elements(data) + EXTRAS) * CELL_W + DIV;
    }

    public static float height() {
        return H;
    }

    /** Kind of orb under the logical point (mx, my) of a tray right-aligned at rightX with its top at topY, or -1. */
    public static int hit(GameData data, float rightX, float topY, float mx, float my) {
        float ow = width(data);
        float ox = Math.round(rightX - ow), oy = Math.round(topY - H);
        if (mx < ox || mx > ox + ow || my < oy || my > oy + H) return -1;
        int e = elements(data);
        float x = ox + PAD;
        for (int i = 0; i < e; i++) {
            if (mx <= x + CELL_W) return i;
            x += CELL_W;
        }
        x += DIV;
        for (int i = 0; i < EXTRAS; i++) {
            if (mx <= x + CELL_W) return i == 0 ? POWER : DARK;
            x += CELL_W;
        }
        return -1;
    }

    /** Centre x of the cell of orb {@code kind} in a tray right-aligned at rightX. */
    public static float cellCenterX(GameData data, float rightX, int kind) {
        int e = elements(data);
        float ox = Math.round(rightX - width(data));
        if (kind < e) return ox + PAD + kind * CELL_W + CELL_W * 0.5f;
        return ox + PAD + e * CELL_W + DIV + (kind == POWER ? 0 : 1) * CELL_W + CELL_W * 0.5f;
    }

    /** The HUD tray (no hover label: in combat the pointer aims, it does not inspect the tray). */
    public static float draw(SpriteBatch batch, Art art, Fonts fonts, GameData data, RunState run,
                             String ownElementId, float rightX, float topY, float time) {
        return draw(batch, art, fonts, null, data, run, ownElementId, rightX, topY, time, Float.NaN, Float.NaN);
    }

    /** The tray in a window: same pixels as the HUD tray, plus the hovered orb's name under it. */
    public static float draw(SpriteBatch batch, Art art, Fonts fonts, Loc loc, GameData data, RunState run,
                             String ownElementId, float rightX, float topY, float time, float mx, float my) {
        int e = elements(data);
        float ow = width(data), oh = H;
        float ox = Math.round(rightX - ow);
        float oy = Math.round(topY - oh);

        Draw.rect(batch, art.white, ox, oy, ow, oh, TMP.set(0.06f, 0.048f, 0.08f, 0.46f));
        Draw.frame(batch, art.white, ox, oy, ow, oh, 1f, TMP.set(0.65f, 0.52f, 0.42f, 0.22f));

        int frame = (int) (time * 6f);
        float iconY = oy + oh - 16f;
        float top = oy + oh - 18f;
        for (int i = 0; i < e + EXTRAS; i++) {
            int kind = i < e ? i : (i == e ? POWER : DARK);
            float cx = i < e ? ox + PAD + i * CELL_W : ox + PAD + e * CELL_W + DIV + (i - e) * CELL_W;
            boolean own = kind < e && ownElementId != null && ownElementId.equals(data.elements.get(kind).id);
            boolean lockedDark = kind == DARK && run.darkOrbs <= 0;
            float alpha = lockedDark ? 0.55f : (kind < e ? (own ? 1f : 0.75f) : 1f);
            if (lockedDark) batch.setColor(0.58f, 0.58f, 0.64f, alpha);
            else batch.setColor(1f, 1f, 1f, alpha);
            batch.draw(art.orbRegion(spriteName(data, kind), frame), Math.round(cx + (CELL_W - 12f) * 0.5f), Math.round(iconY), 12f, 12f);
            batch.setColor(Color.WHITE);
            String num = lockedDark ? "?" : "×" + count(run, kind);
            Color numCol = lockedDark ? TMP.set(0.66f, 0.63f, 0.68f, 0.85f)
                    : (own ? TMP.set(1f, 0.95f, 0.86f, 1f) : TMP.set(0.93f, 0.87f, 0.79f, 0.78f));
            PixelText.centered(batch, LAYOUT, fonts.small, num, cx + CELL_W * 0.5f, top, numCol, true);
            if (i == e - 1) {
                float dx = Math.round(ox + PAD + e * CELL_W + DIV * 0.5f);
                Draw.rect(batch, art.white, dx, oy + 5f, 1f, oh - 10f, TMP.set(0.9f, 0.72f, 0.46f, 0.18f));
            }
        }
        if (loc != null && !Float.isNaN(mx)) {
            drawHoverLabel(batch, art, fonts, loc, data, run, rightX, topY, mx, my);
        }
        batch.setColor(Color.WHITE);
        return ow;
    }

    /** Name of the orb under the pointer, shown in a small pill right under the tray (windows only). */
    public static void drawHoverLabel(SpriteBatch batch, Art art, Fonts fonts, Loc loc, GameData data, RunState run,
                                      float rightX, float topY, float mx, float my) {
        int kind = hit(data, rightX, topY, mx, my);
        if (kind < 0) return;
        boolean lockedDark = kind == DARK && run.darkOrbs <= 0;
        String name = lockedDark ? loc.t("ui.orb.darkLocked") : orbName(loc, data, kind);
        LAYOUT.setText(fonts.tiny, name);
        float ow = width(data);
        float w = Math.round(LAYOUT.width) + 12f, h = 15f;
        float ox = Math.round(rightX - ow), oy = Math.round(topY - H);
        float x = Math.round(cellCenterX(data, rightX, kind) - w * 0.5f);
        x = Math.max(ox, Math.min(ox + ow - w, x));
        float y = oy - 3f - h;
        Draw.rect(batch, art.white, x, y, w, h, TMP.set(0.035f, 0.03f, 0.05f, 0.97f));
        Draw.frame(batch, art.white, x, y, w, h, 1f, TMP.set(0.9f, 0.72f, 0.46f, 0.62f));
        Color c = lockedDark ? TMP2.set(0.76f, 0.74f, 0.8f, 1f)
                : (kind == DARK ? TMP2.set(0.9f, 0.76f, 1f, 1f) : TMP2.set(1f, 0.93f, 0.78f, 1f));
        PixelText.centered(batch, LAYOUT, fonts.tiny, name, x + w * 0.5f, y + h - 3f, c, false);
        batch.setColor(Color.WHITE);
    }
}
