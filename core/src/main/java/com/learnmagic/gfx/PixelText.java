package com.learnmagic.gfx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;

/**
 * The single text look of the whole game. Every label is drawn in its main colour with a
 * slightly darker, warmer lower edge one pixel below (the secondary tone) and an optional
 * dark drop shadow. The second tone separates the pixel letters from busy backdrops and
 * softens them a little, while staying crisp: nothing is blurred, nothing turns into soap.
 */
public final class PixelText {
    private static final Color SHADE = new Color();

    private PixelText() {
    }

    /** Secondary tone of a text colour: a darker warm version of it (written into {@code out}). */
    public static Color shade(Color c, Color out) {
        out.r = c.r * 0.60f + 0.055f;
        out.g = c.g * 0.52f + 0.032f;
        out.b = c.b * 0.54f + 0.050f;
        out.a = c.a;
        return out;
    }

    /**
     * Draws {@code s} with its top-left corner at rounded (x, y): optional dark shadow
     * (+1, -1), the warm lower edge (0, -1) and the main colour on top. The font colour is
     * reset to white afterwards.
     */
    public static void draw(SpriteBatch batch, GlyphLayout layout, BitmapFont font, String s, float x, float y,
                            Color color, boolean shadow) {
        if (s == null || s.isEmpty()) return;
        float rx = Math.round(x);
        float ry = Math.round(y);
        if (shadow) {
            font.setColor(0.035f, 0.026f, 0.05f, color.a * 0.92f);
            layout.setText(font, s);
            font.draw(batch, layout, rx + 1f, ry - 1f);
        }
        font.setColor(shade(color, SHADE));
        layout.setText(font, s);
        font.draw(batch, layout, rx, ry - 1f);
        font.setColor(color);
        layout.setText(font, s);
        font.draw(batch, layout, rx, ry);
        font.setColor(Color.WHITE);
    }

    /** Draws {@code s} centred on {@code centerX} (same style as {@link #draw}). */
    public static void centered(SpriteBatch batch, GlyphLayout layout, BitmapFont font, String s, float centerX, float y,
                                Color color, boolean shadow) {
        if (s == null || s.isEmpty()) return;
        layout.setText(font, s);
        draw(batch, layout, font, s, centerX - layout.width * 0.5f, y, color, shadow);
    }
}
