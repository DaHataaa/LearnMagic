package com.learnmagic.gfx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.learnmagic.core.RunState;
import com.learnmagic.data.GameData;
import com.learnmagic.i18n.Loc;

import java.util.Locale;

/**
 * The one orb tray look of the whole game: in-game animated orb sprites in a single row
 * (fire, water, earth, air | orb of power | dark orb) with their counts underneath.
 *
 * <p>The battle HUD (clearing, dark lands, training hall) draws it without captions; every
 * window that shows the hero's orbs (hero window, shop, crucible) draws the same tray with a
 * tiny legend line under the counts that names each orb in its own colour. The hero's own
 * element is fully opaque and marked with a golden tick under its name; the other elements are
 * slightly dimmed, never greyed out.
 */
public final class OrbTray {
    /** Order of the orb kinds: 0..3 elements in data order, 4 = orb of power, 5 = dark orb. */
    public static final int POWER = 4, DARK = 5;

    private static final float CELL_W = 30f;
    private static final Color TMP = new Color();
    private static final GlyphLayout LAYOUT = new GlyphLayout();

    private OrbTray() {
    }

    /** Number of elements in the data (always 4 in the shipped game). */
    private static int elementCount(GameData data) {
        return Math.min(4, data.elements.size());
    }

    /** Extra cells after the elements: the orb of power always, the dark orb in windows or when owned. */
    private static int extras(RunState run, boolean alwaysDark) {
        return (alwaysDark || run.darkOrbs > 0) ? 2 : 1;
    }

    /** Kinds in draw order. */
    public static int[] kinds(RunState run, GameData data, boolean alwaysDark) {
        int e = elementCount(data);
        int n = e + extras(run, alwaysDark);
        int[] out = new int[n];
        for (int i = 0; i < e; i++) out[i] = i;
        out[e] = POWER;
        if (n > e + 1) out[e + 1] = DARK;
        return out;
    }

    public static int count(RunState run, int kind) {
        if (kind == POWER) return run.powerOrbs;
        if (kind == DARK) return run.darkOrbs;
        return kind >= 0 && kind < run.elementOrbs.length ? run.elementOrbs[kind] : 0;
    }

    public static String spriteName(GameData data, int kind) {
        if (kind == POWER) return "power";
        if (kind == DARK) return "dark";
        return kind >= 0 && kind < elementCount(data) ? data.elements.get(kind).id : "fire";
    }

    /** Localized orb name: element name for 0..3, the special orb names otherwise. */
    public static String orbName(Loc loc, GameData data, int kind) {
        if (kind == POWER) return loc.t("ui.orb.power");
        if (kind == DARK) return loc.t("ui.orb.dark");
        return loc.t("element." + data.elements.get(Math.max(0, Math.min(elementCount(data) - 1, kind))).id);
    }

    /** Width of the tray: the row of orb cells (same in the HUD and in windows); windows grow to fit the legend. */
    public static float width(Fonts fonts, Loc loc, GameData data, RunState run, boolean captions, boolean alwaysDark) {
        float row = 6f + 4f * CELL_W + 9f + extras(run, alwaysDark) * CELL_W + 6f;
        if (!captions || loc == null) return row;
        int[] ks = kinds(run, data, alwaysDark);
        int e = elementCount(data);
        float lw = Math.max(legendLineWidth(fonts, loc, data, ks, 0, e), legendLineWidth(fonts, loc, data, ks, e, ks.length));
        return Math.max(row, Math.round(lw) + 10f);
    }

    /** Height of the tray: HUD rows are 36 px; the captioned tray adds two tiny legend lines (52 px). */
    public static float height(boolean captions) {
        return captions ? 52f : 36f;
    }

    /** Width of one legend line (word · word · word) for kinds {@code from..to-1}. */
    private static float legendLineWidth(Fonts fonts, Loc loc, GameData data, int[] ks, int from, int to) {
        if (to <= from) return 0f;
        LAYOUT.setText(fonts.tiny, " · ");
        float sepW = LAYOUT.width;
        float total = 0f;
        for (int i = from; i < to; i++) {
            LAYOUT.setText(fonts.tiny, orbName(loc, data, ks[i]).toLowerCase(Locale.ROOT));
            total += LAYOUT.width + (i > from ? sepW : 0f);
        }
        return total;
    }

    /**
     * Draws the tray with its right edge at {@code rightX} and its top edge at {@code topY}.
     * Returns the tray width. {@code captions} adds the tiny legend under the counts (windows):
     * line one names the four elements, line two names the orb of power and the dark orb;
     * without captions the tray is exactly the HUD tray of the battle scenes.
     */
    public static float draw(SpriteBatch batch, Art art, Fonts fonts, Loc loc, GameData data, RunState run,
                             String ownElementId, float rightX, float topY, float time, boolean captions, boolean alwaysDark) {
        int e = elementCount(data);
        int[] ks = kinds(run, data, alwaysDark);
        float ow = width(fonts, loc, data, run, captions, alwaysDark);
        float oh = height(captions);
        float ox = Math.round(rightX - ow);
        float oy = Math.round(topY - oh);
        float rowTop = topY; // the orb row always sits at the top of the tray, exactly like the HUD

        if (captions) {
            // windows: a slightly darker plate with a warm frame so the tray reads as one block inside the panel
            Draw.rect(batch, art.white, ox, oy, ow, oh, TMP.set(0.035f, 0.03f, 0.052f, 0.96f));
            Draw.frame(batch, art.white, ox, oy, ow, oh, 1f, TMP.set(0.9f, 0.72f, 0.46f, 0.32f));
        } else {
            Draw.rect(batch, art.white, ox, oy, ow, oh, TMP.set(0.06f, 0.048f, 0.08f, 0.5f));
            Draw.frame(batch, art.white, ox, oy, ow, oh, 1f, TMP.set(0.65f, 0.52f, 0.42f, 0.24f));
        }

        int frame = (int) (time * 6f);
        float iconY = rowTop - 16f;
        float top = rowTop - 18f;
        float rowW = 6f + 4f * CELL_W + 9f + extras(run, alwaysDark) * CELL_W + 6f;
        float x = ox + Math.round((ow - rowW) * 0.5f) + 6f;
        for (int i = 0; i < ks.length; i++) {
            int kind = ks[i];
            boolean own = kind < e && ownElementId != null && ownElementId.equals(data.elements.get(kind).id);
            float alpha = kind < e ? (own ? 1f : 0.78f) : 1f;
            batch.setColor(1f, 1f, 1f, alpha);
            batch.draw(art.orbRegion(spriteName(data, kind), frame), Math.round(x + (CELL_W - 12f) * 0.5f), Math.round(iconY), 12f, 12f);
            batch.setColor(Color.WHITE);

            String num = "×" + count(run, kind);
            Color numCol = kind == DARK ? TMP.set(0.86f, 0.66f, 0.97f, 1f)
                    : (kind == POWER ? TMP.set(1f, 0.93f, 0.74f, 1f)
                    : (own ? TMP.set(1f, 0.95f, 0.86f, 1f) : TMP.set(0.93f, 0.87f, 0.79f, 0.82f)));
            PixelText.centered(batch, LAYOUT, fonts.small, num, x + CELL_W * 0.5f, top, numCol, true);
            x += CELL_W;
            if (i == e - 1) {
                Draw.rect(batch, art.white, Math.round(x + 4.5f), rowTop - 23f, 1f, 12f, TMP.set(0.9f, 0.72f, 0.46f, 0.22f));
                x += 9f;
            }
        }
        if (captions && loc != null) {
            drawLegendLine(batch, fonts, loc, data, ks, 0, e, ownElementId, ox + ow * 0.5f, rowTop - 31f);
            drawLegendLine(batch, fonts, loc, data, ks, e, ks.length, ownElementId, ox + ow * 0.5f, oy + 11f);
        }
        batch.setColor(Color.WHITE);
        return ow;
    }

    /** One centered legend line: words separated by dim middots, each word in its orb colour, own element gold + shadow. */
    private static void drawLegendLine(SpriteBatch batch, Fonts fonts, Loc loc, GameData data, int[] ks, int from, int to,
                                       String ownElementId, float centerX, float y) {
        if (to <= from) return;
        String sep = " · ";
        LAYOUT.setText(fonts.tiny, sep);
        float sepW = LAYOUT.width;
        String[] names = new String[to - from];
        float[] widths = new float[to - from];
        float total = 0f;
        for (int i = from; i < to; i++) {
            names[i - from] = orbName(loc, data, ks[i]).toLowerCase(Locale.ROOT);
            LAYOUT.setText(fonts.tiny, names[i - from]);
            widths[i - from] = LAYOUT.width;
            total += widths[i - from];
        }
        total += sepW * (to - from - 1);
        float x = Math.round(centerX - total * 0.5f);
        int e = elementCount(data);
        for (int i = from; i < to; i++) {
            int kind = ks[i];
            boolean own = kind < e && ownElementId != null && ownElementId.equals(data.elements.get(kind).id);
            if (i > from) {
                PixelText.draw(batch, LAYOUT, fonts.tiny, sep, x, y, TMP.set(0.55f, 0.5f, 0.48f, 0.9f), false);
                x += sepW;
            }
            // each orb name is written in the colour of its own orb, so the legend needs no guessing
            Color c;
            if (kind == DARK) {
                c = TMP.set(0.9f, 0.72f, 1f, 0.97f);
            } else if (kind == POWER) {
                c = TMP.set(1f, 0.95f, 0.8f, 0.97f);
            } else {
                Color ec = Colors.hex(data.elements.get(kind).color);
                c = TMP.set(Math.min(1f, ec.r * 0.78f + 0.3f), Math.min(1f, ec.g * 0.78f + 0.3f), Math.min(1f, ec.b * 0.78f + 0.3f),
                        own ? 1f : 0.94f);
            }
            PixelText.draw(batch, LAYOUT, fonts.tiny, names[i - from], x, y, c, own);
            x += widths[i - from];
        }
    }
}
