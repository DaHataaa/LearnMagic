package com.learnmagic.town;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.learnmagic.core.LearnMagicGame;
import com.learnmagic.gfx.Draw;

import java.util.ArrayList;

/**
 * "Книга знаний" overlay opened from the pedestal in the library: a list of
 * chapters on the left, the selected page on the right. Opening a chapter marks
 * it as read in the run state; read chapters are listed in the journal.
 */
public final class BookOverlay {
    private static final float PANEL_Y = 22f;
    private static final float PANEL_H = 316f;
    private static final float LEFT_W = 190f;
    private static final float ROW_H = 32f;

    private boolean open;
    private int selected;
    private final GlyphLayout layout = new GlyphLayout();
    private final Color tmp = new Color();
    private final ArrayList<String> wrapped = new ArrayList<>();
    private final ArrayList<String> wrapTmp = new ArrayList<>();

    // cached layout of the last computed panel
    private float px, py, pw, ph, listTop, textX, textW;

    public boolean isOpen() {
        return open;
    }

    public void openBook(LearnMagicGame game) {
        open = true;
        selected = 0;
        LibraryBook.Chapter[] chs = LibraryBook.chapters();
        for (int i = 0; i < chs.length; i++) {
            if (!game.run.learned(chs[i].id)) {
                selected = i;
                break;
            }
        }
        // the page you open and see counts as read
        LibraryBook.Chapter c = chs[selected];
        if (!game.run.learned(c.id)) {
            game.run.learn(c.id);
            game.run.save();
        }
    }

    public void close() {
        open = false;
    }

    /** Selects a chapter, marks it as read (and saves on first read). */
    public void select(LearnMagicGame game, int index) {
        LibraryBook.Chapter[] ch = LibraryBook.chapters();
        if (index < 0 || index >= ch.length) return;
        selected = index;
        boolean first = !game.run.learned(ch[index].id);
        if (first) {
            game.run.learn(ch[index].id);
            game.run.save();
            game.audio.play("orb_pickup", 0.4f, 1.3f);
        } else {
            game.audio.play("ui_switch", 0.35f, 1.05f);
        }
    }

    public void step(LearnMagicGame game, int dir) {
        int n = LibraryBook.chapters().length;
        select(game, Math.floorMod(selected + dir, n));
    }

    // =========================================================================
    // Layout
    // =========================================================================

    private void layoutPanel(float viewWidth) {
        pw = Math.min(600f, viewWidth - 36f);
        ph = PANEL_H;
        px = Math.round(viewWidth * 0.5f - pw * 0.5f);
        py = PANEL_Y;
        listTop = py + ph - 56f;
        textX = px + 18f + LEFT_W + 16f;
        textW = pw - (18f + LEFT_W + 16f) - 18f;
    }

    public int chapterAt(float mx, float my, float viewWidth) {
        if (!open) return -1;
        layoutPanel(viewWidth);
        for (int i = 0; i < LibraryBook.chapters().length; i++) {
            float top = listTop - i * ROW_H;
            if (mx >= px + 12f && mx <= px + 12f + LEFT_W && my <= top && my >= top - (ROW_H - 4f)) return i;
        }
        return -1;
    }

    public boolean isOverClose(float mx, float my, float viewWidth) {
        layoutPanel(viewWidth);
        return mx >= px + pw - 190f && mx <= px + pw - 12f && my >= py + ph - 42f && my <= py + ph - 10f;
    }

    public boolean contains(float mx, float my, float viewWidth) {
        layoutPanel(viewWidth);
        return mx >= px && mx <= px + pw && my >= py && my <= py + ph;
    }

    // =========================================================================
    // Drawing
    // =========================================================================

    public void draw(SpriteBatch batch, LearnMagicGame game, TextureRegion white, float viewWidth,
                     float mouseX, float mouseY, float wallTime) {
        if (!open) return;
        layoutPanel(viewWidth);
        Draw.rect(batch, white, 0f, 0f, viewWidth, 360f, tmp.set(0.02f, 0.016f, 0.03f, 0.62f));
        Draw.rect(batch, white, px, py, pw, ph, tmp.set(0.068f, 0.052f, 0.062f, 0.97f));
        Draw.frame(batch, white, px, py, pw, ph, 1f, tmp.set(0.9f, 0.72f, 0.46f, 0.55f));
        Draw.rect(batch, white, px + 1f, py + ph - 2f, pw - 2f, 1f, tmp.set(1f, 0.9f, 0.72f, 0.1f));
        // page / spine shading
        Draw.rect(batch, white, px + 18f + LEFT_W + 4f, py + 14f, 1f, ph - 28f, tmp.set(0.9f, 0.72f, 0.46f, 0.22f));
        Draw.rect(batch, white, px + 18f + LEFT_W + 8f, py + 14f, 2f, ph - 28f, tmp.set(0f, 0f, 0f, 0.28f));

        // long titles ("Book of Knowledge") step down to the body size instead of running into the page spine
        String titleText = game.loc.t("book.title");
        BitmapFont titleFont = game.fonts.title;
        boolean bigTitle = true;
        layout.setText(titleFont, titleText);
        if (layout.width > LEFT_W) {
            titleFont = game.fonts.body;
            bigTitle = false;
        }
        text(batch, titleFont, titleText, px + 18f, py + ph - (bigTitle ? 14f : 17f), tmp.set(1f, 0.86f, 0.56f, 1f), true);
        String close = game.loc.t("book.close");
        layout.setText(game.fonts.small, close);
        text(batch, game.fonts.small, close, px + pw - 16f - layout.width, py + ph - 30f,
                tmp.set(0.68f, 0.64f, 0.62f, 0.85f), false);
        Draw.rect(batch, white, px + 16f, py + ph - 44f, pw - 32f, 1f, tmp.set(0.9f, 0.72f, 0.46f, 0.25f));

        // chapter list
        LibraryBook.Chapter[] chs = LibraryBook.chapters();
        int hover = chapterAt(mouseX, mouseY, viewWidth);
        for (int i = 0; i < chs.length; i++) {
            LibraryBook.Chapter c = chs[i];
            float top = listTop - i * ROW_H;
            boolean sel = i == selected;
            boolean hov = i == hover;
            float rx = px + 12f, rw = LEFT_W, rh = ROW_H - 4f, ry = top - rh;
            if (sel || hov) {
                Draw.rect(batch, white, rx, ry, rw, rh, sel ? tmp.set(0.16f, 0.12f, 0.14f, 0.94f) : tmp.set(0.11f, 0.09f, 0.115f, 0.85f));
                Draw.frame(batch, white, rx, ry, rw, rh, 1f,
                        sel ? tmp.set(1f, 0.82f, 0.46f, 0.8f) : tmp.set(0.8f, 0.7f, 0.56f, 0.45f));
            }
            boolean read = game.run.learned(c.id);
            checkbox(batch, white, rx + 8f, top - 7f, read);
            text(batch, game.fonts.small, game.loc.t(c.titleKey), rx + 24f, ry + rh - 6f,
                    sel ? tmp.set(1f, 0.94f, 0.8f, 1f) : (read ? tmp.set(0.88f, 0.84f, 0.78f, 0.95f) : tmp.set(0.72f, 0.68f, 0.7f, 0.9f)),
                    sel);
        }
        // footer hint
        text(batch, game.fonts.tiny, game.loc.t("book.hint"), px + 14f, py + 14f, tmp.set(0.62f, 0.58f, 0.6f, 0.8f), false);

        // page
        LibraryBook.Chapter cur = chs[Math.max(0, Math.min(chs.length - 1, selected))];
        float ty = py + ph - 56f;
        text(batch, game.fonts.body, game.loc.t(cur.titleKey), textX, ty, tmp.set(1f, 0.88f, 0.6f, 1f), true);
        Draw.rect(batch, white, textX, ty - 20f, 44f, 1f, tmp.set(0.9f, 0.72f, 0.46f, 0.4f));
        float y = ty - 34f;
        wrapAll(game.fonts.small, game.loc.t(cur.bodyKey), textW);
        for (String line : wrapped) {
            text(batch, game.fonts.small, line, textX, y, tmp.set(0.95f, 0.91f, 0.84f, 0.96f), true);
            y -= 20f;
        }
        // page mark
        String mark = game.loc.t("book.page") + " " + (selected + 1) + " / " + chs.length;
        layout.setText(game.fonts.tiny, mark);
        text(batch, game.fonts.tiny, mark, textX + textW - layout.width, py + 16f, tmp.set(0.66f, 0.62f, 0.6f, 0.85f), false);
        if (game.run.learned(cur.id)) {
            text(batch, game.fonts.tiny, game.loc.t("book.read"), textX, py + 16f, tmp.set(0.78f, 0.9f, 0.62f, 0.9f), false);
        }
        batch.setColor(Color.WHITE);
    }

    private void checkbox(SpriteBatch batch, TextureRegion white, float x, float yTop, boolean done) {
        float y = yTop - 9f;
        Color c = done ? tmp.set(1f, 0.82f, 0.46f, 0.95f) : tmp.set(0.6f, 0.56f, 0.6f, 0.8f);
        Draw.frame(batch, white, x, y, 8f, 8f, 1f, c);
        if (done) Draw.rect(batch, white, x + 2f, y + 2f, 4f, 4f, c);
    }

    private void wrapAll(BitmapFont font, String text, float maxW) {
        wrapped.clear();
        if (text == null || text.isEmpty()) return;
        String[] words = text.split(" ");
        StringBuilder cur = new StringBuilder();
        for (String w : words) {
            String cand = cur.length() == 0 ? w : cur + " " + w;
            layout.setText(font, cand);
            if (layout.width <= maxW || cur.length() == 0) {
                cur.setLength(0);
                cur.append(cand);
            } else {
                wrapped.add(cur.toString());
                cur.setLength(0);
                cur.append(w);
            }
        }
        if (cur.length() > 0) wrapped.add(cur.toString());
    }

    private void text(SpriteBatch batch, BitmapFont font, String s, float x, float y, Color color, boolean shadow) {
        if (s == null || s.isEmpty()) return;
        float rx = Math.round(x);
        float ry = Math.round(y);
        if (shadow) {
            font.setColor(0.04f, 0.03f, 0.06f, color.a * 0.9f);
            layout.setText(font, s);
            font.draw(batch, layout, rx + 1f, ry - 1f);
        }
        font.setColor(color);
        layout.setText(font, s);
        font.draw(batch, layout, rx, ry);
        font.setColor(Color.WHITE);
    }
}
