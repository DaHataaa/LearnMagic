package com.learnmagic.gfx;

import com.badlogic.gdx.graphics.Color;

/** Small colour helpers shared by rendering and VFX code. */
public final class Colors {
    public static final Color INK = Color.valueOf("17111d");
    public static final Color CREAM = Color.valueOf("f6e7c8");
    public static final Color AMBER = Color.valueOf("f3b25e");
    public static final Color ORANGE = Color.valueOf("ff9a3d");
    public static final Color EMBER = Color.valueOf("ffce6b");
    public static final Color FLAME = Color.valueOf("e8572c");
    public static final Color TEAL = Color.valueOf("5fd0e6");
    public static final Color HP = Color.valueOf("e05c4a");
    public static final Color VIOLET = Color.valueOf("c9a7ff");

    private Colors() {
    }

    public static Color hex(String hex) {
        return Color.valueOf(hex);
    }

    public static Color hex(String hex, float alpha) {
        Color c = Color.valueOf(hex);
        c.a = alpha;
        return c;
    }

    /** Copy of {@code src} with a new alpha. */
    public static Color alpha(Color src, float alpha) {
        return new Color(src.r, src.g, src.b, alpha);
    }

    /** Linear interpolation between two colours, written into {@code out}. */
    public static Color lerp(Color a, Color b, float t, Color out) {
        out.r = a.r + (b.r - a.r) * t;
        out.g = a.g + (b.g - a.g) * t;
        out.b = a.b + (b.b - a.b) * t;
        out.a = a.a + (b.a - a.a) * t;
        return out;
    }
}
