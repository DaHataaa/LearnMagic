package com.learnmagic.gfx;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator.FreeTypeFontParameter;
import com.badlogic.gdx.utils.Disposable;

/**
 * Pixel fonts rendered from the OFL "Tiny5" TTF via gdx-freetype in monochrome
 * mode (no anti-aliasing) with nearest filtering, so text stays crisp at the
 * 480x270 internal resolution. Charset includes full Russian + English.
 */
public final class Fonts implements Disposable {
    private static final String EXTRA = "АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯабвгдеёжзийклмнопрстуфхцчшщъыьэюя"
            + "«»—–…·×→←↑↓%№";
    private static final String CHARS = FreeTypeFontGenerator.DEFAULT_CHARS + EXTRA;

    public final BitmapFont tiny;
    public final BitmapFont small;
    public final BitmapFont body;
    public final BitmapFont title;
    public final BitmapFont big;
    public final BitmapFont huge;

    public Fonts() {
        FreeTypeFontGenerator generator = new FreeTypeFontGenerator(Gdx.files.internal("fonts/Tiny5-Regular.ttf"));
        try {
            // Slightly larger sizes than the first pass: Tiny5 has a small x-height and needs room to breathe.
            tiny = make(generator, 10);
            small = make(generator, 14);
            body = make(generator, 17);
            title = make(generator, 24);
            big = make(generator, 36);
            huge = make(generator, 56);
        } finally {
            generator.dispose();
        }
    }

    private static BitmapFont make(FreeTypeFontGenerator generator, int size) {
        FreeTypeFontParameter p = new FreeTypeFontParameter();
        p.size = size;
        // NOTE: gdx-freetype's monochrome mode produces broken advance widths for Tiny5;
        // grayscale rendering with nearest filtering keeps the pixel look and stays legible.
        p.mono = false;
        p.color = Color.WHITE;
        p.characters = CHARS;
        p.hinting = FreeTypeFontGenerator.Hinting.Full;
        p.minFilter = TextureFilter.Nearest;
        p.magFilter = TextureFilter.Nearest;
        p.genMipMaps = false;
        p.kerning = true;
        BitmapFont font = generator.generateFont(p);
        font.setUseIntegerPositions(true);
        font.getRegion().getTexture().setFilter(TextureFilter.Nearest, TextureFilter.Nearest);
        return font;
    }

    @Override
    public void dispose() {
        tiny.dispose();
        small.dispose();
        body.dispose();
        title.dispose();
        big.dispose();
        huge.dispose();
    }
}
