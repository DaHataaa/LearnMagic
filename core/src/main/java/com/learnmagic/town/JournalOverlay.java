package com.learnmagic.town;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.learnmagic.core.LearnMagicGame;
import com.learnmagic.core.RunState;
import com.learnmagic.gameplay.Quests;
import com.learnmagic.gameplay.SigilData;
import com.learnmagic.gfx.Colors;
import com.learnmagic.gfx.Draw;

import java.util.ArrayList;

/**
 * Journal overlay (J in Hearthglen and its interiors). Left column: active quests
 * with step checkboxes and hints, plus completed quests. Right column: the sigils
 * forged this run and the knowledge read in the library. Everything is derived
 * live from {@link RunState}; no separate journal save.
 */
public final class JournalOverlay {
    private static final Color[] GRADE_COL = {
            Colors.hex("#d0705c"), Colors.hex("#b79a7c"), Colors.hex("#d9b56a"),
            Colors.hex("#f0c05a"), Colors.hex("#ffe6a0")
    };
    private static final float LINE_SMALL = 17f;
    private static final float LINE_TINY = 13f;

    private final GlyphLayout layout = new GlyphLayout();
    private final Color tmp = new Color();
    private final ArrayList<String> wrapped = new ArrayList<>();

    public void draw(SpriteBatch batch, LearnMagicGame game, float viewWidth) {
        RunState run = game.run;
        float w = Math.min(600f, viewWidth - 36f);
        float h = 340f;
        float x = Math.round(viewWidth * 0.5f - w * 0.5f);
        float y = 10f;
        Draw.rect(batch, game.art.white, 0f, 0f, viewWidth, 360f, tmp.set(0.02f, 0.016f, 0.03f, 0.62f));
        Draw.rect(batch, game.art.white, x, y, w, h, tmp.set(0.06f, 0.05f, 0.082f, 0.96f));
        Draw.frame(batch, game.art.white, x, y, w, h, 1f, tmp.set(0.9f, 0.72f, 0.46f, 0.55f));
        Draw.rect(batch, game.art.white, x + 1f, y + h - 2f, w - 2f, 1f, tmp.set(1f, 0.9f, 0.72f, 0.1f));

        text(batch, game.fonts.title, game.loc.t("dlg.journal.title"), x + 18f, y + h - 14f,
                tmp.set(1f, 0.86f, 0.56f, 1f), true);
        String close = game.loc.t("dlg.journal.close");
        layout.setText(game.fonts.small, close);
        text(batch, game.fonts.small, close, x + w - 16f - layout.width, y + h - 30f, tmp.set(0.68f, 0.64f, 0.62f, 0.85f), false);
        Draw.rect(batch, game.art.white, x + 16f, y + h - 44f, w - 32f, 1f, tmp.set(0.9f, 0.72f, 0.46f, 0.25f));

        // two columns so the full end-state (quest + sigils + knowledge) always fits the panel
        float top = y + h - 56f;
        float usable = w - 36f;
        float leftX = x + 18f;
        float leftW = Math.round(usable * 0.48f);
        float sepX = leftX + leftW + 11f;
        float rightX = sepX + 11f;
        float rightW = x + w - 16f - rightX;
        Draw.rect(batch, game.art.white, sepX, y + 16f, 1f, h - 68f, tmp.set(0.9f, 0.72f, 0.46f, 0.16f));

        drawQuests(batch, game, run, leftX, top, leftW);
        drawSigilsAndKnowledge(batch, game, run, rightX, top, rightW);
        batch.setColor(Color.WHITE);
    }

    // =========================================================================
    // Left column: quests
    // =========================================================================

    private void drawQuests(SpriteBatch batch, LearnMagicGame game, RunState run, float x, float top, float colW) {
        float cy = top;
        text(batch, game.fonts.small, game.loc.t("dlg.journal.quests"), x, cy, tmp.set(0.86f, 0.76f, 0.56f, 0.95f), false);
        cy -= 20f;
        boolean any = false;
        for (Quests.Def q : Quests.all()) {
            if (!Quests.isActive(run, q.id)) continue;
            any = true;
            text(batch, game.fonts.body, game.loc.t(q.titleKey), x + 4f, cy, tmp.set(1f, 0.93f, 0.78f, 1f), true);
            cy -= 18f;
            cy = wrapped(batch, game.fonts.tiny, game.loc.t(q.summaryKey), x + 4f, cy, colW - 4f, LINE_TINY,
                    tmp.set(0.72f, 0.69f, 0.74f, 0.9f), false);
            cy -= 3f;
            boolean hintShown = false;
            for (Quests.Step s : q.steps) {
                boolean done = Quests.stepDone(run, s);
                checkbox(batch, game, x + 5f, cy, done);
                cy = wrapped(batch, game.fonts.small, game.loc.t(s.textKey), x + 21f, cy, colW - 21f, LINE_SMALL,
                        done ? tmp.set(0.78f, 0.9f, 0.62f, 0.95f) : tmp.set(0.94f, 0.9f, 0.84f, 0.96f), true);
                if (!done && !hintShown) {
                    hintShown = true;
                    cy = wrapped(batch, game.fonts.tiny, game.loc.t(s.hintKey), x + 21f, cy, colW - 21f, LINE_TINY,
                            tmp.set(0.68f, 0.66f, 0.72f, 0.85f), false);
                }
            }
            cy -= 7f;
        }
        if (!any) {
            // a brand-new run starts with the ritual of the element, so the journal points to the rune circle first
            String empty = game.loc.t(run.elementChosen ? "dlg.journal.noquests" : "dlg.journal.noquests.ritual");
            cy = wrapped(batch, game.fonts.small, empty, x + 4f, cy, colW - 4f, LINE_SMALL,
                    tmp.set(0.72f, 0.68f, 0.7f, 0.88f), false);
        }

        if (!run.questsDone.isEmpty()) {
            cy -= 6f;
            text(batch, game.fonts.small, game.loc.t("dlg.journal.done"), x, cy, tmp.set(0.86f, 0.76f, 0.56f, 0.95f), false);
            cy -= 19f;
            for (String id : run.questsDone) {
                Quests.Def q = Quests.def(id);
                if (q == null) continue;
                checkbox(batch, game, x + 5f, cy, true);
                cy = wrapped(batch, game.fonts.small, game.loc.t(q.titleKey), x + 21f, cy, colW - 21f, LINE_SMALL,
                        tmp.set(0.76f, 0.84f, 0.66f, 0.9f), false);
            }
        }
    }

    // =========================================================================
    // Right column: sigils + knowledge
    // =========================================================================

    private void drawSigilsAndKnowledge(SpriteBatch batch, LearnMagicGame game, RunState run, float x, float top, float colW) {
        float cy = top;
        text(batch, game.fonts.small, game.loc.t("dlg.journal.sigils"), x, cy, tmp.set(0.86f, 0.76f, 0.56f, 0.95f), false);
        cy -= 20f;
        if (run.sigils == null || run.sigils.isEmpty()) {
            text(batch, game.fonts.small, game.loc.t("dlg.journal.nosigils"), x + 4f, cy, tmp.set(0.72f, 0.68f, 0.7f, 0.88f), false);
            cy -= LINE_SMALL;
        } else {
            int shown = 0;
            for (SigilData s : run.sigils) {
                if (shown++ >= 3) break;
                Color gc = GRADE_COL[Math.max(0, Math.min(4, s.grade()))];
                String line = game.loc.t("sigil.epithet." + s.epithetId()) + " " + game.loc.t("sigil.form." + s.formId());
                float nameTop = cy;
                float next = wrapped(batch, game.fonts.small, line, x + 12f, cy, colW - 12f, LINE_SMALL, tmp.set(gc.r, gc.g, gc.b, 0.97f), true);
                Draw.rect(batch, game.art.white, x + 3f, nameTop - 9f, 4f, 4f, tmp.set(gc.r, gc.g, gc.b, 0.95f));
                String sub = game.loc.t("forge.grade." + s.grade()) + " · " + s.score;
                text(batch, game.fonts.tiny, sub, x + 12f, next, tmp.set(gc.r * 0.88f, gc.g * 0.88f, gc.b * 0.88f, 0.9f), false);
                cy = next - LINE_TINY - 3f;
            }
        }

        // ---------- knowledge (chapters read in the library)
        cy -= 8f;
        int learned = 0;
        LibraryBook.Chapter[] chs = LibraryBook.chapters();
        for (LibraryBook.Chapter c : chs) if (run.learned(c.id)) learned++;
        String kHead = game.loc.t("dlg.journal.knowledge") + "   " + game.loc.f("dlg.journal.knowledge.count", learned, chs.length);
        text(batch, game.fonts.small, kHead, x, cy, tmp.set(0.86f, 0.76f, 0.56f, 0.95f), false);
        cy -= 20f;
        if (learned == 0) {
            wrapped(batch, game.fonts.small, game.loc.t("dlg.journal.knowledge.none"), x + 4f, cy, colW - 4f, LINE_SMALL,
                    tmp.set(0.72f, 0.68f, 0.7f, 0.88f), false);
        } else {
            for (LibraryBook.Chapter c : chs) {
                boolean read = run.learned(c.id);
                checkbox(batch, game, x + 5f, cy, read);
                cy = wrapped(batch, game.fonts.small, game.loc.t(c.titleKey), x + 21f, cy, colW - 21f, 16f,
                        read ? tmp.set(0.9f, 0.86f, 0.78f, 0.95f) : tmp.set(0.56f, 0.53f, 0.58f, 0.85f), read);
            }
        }
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    /** Greedy word-wrap of {@code s} inside {@code maxW}; returns the y of the line after the block. */
    private float wrapped(SpriteBatch batch, BitmapFont font, String s, float x, float y, float maxW, float lineH,
                          Color color, boolean shadow) {
        wrappedList(font, s, maxW);
        for (String line : wrapped) {
            text(batch, font, line, x, y, color, shadow);
            y -= lineH;
        }
        return y;
    }

    private void wrappedList(BitmapFont font, String s, float maxW) {
        wrapped.clear();
        if (s == null || s.isEmpty()) return;
        String[] words = s.split(" ");
        StringBuilder cur = new StringBuilder();
        for (String word : words) {
            String cand = cur.length() == 0 ? word : cur + " " + word;
            layout.setText(font, cand);
            if (layout.width <= maxW || cur.length() == 0) {
                cur.setLength(0);
                cur.append(cand);
            } else {
                wrapped.add(cur.toString());
                cur.setLength(0);
                cur.append(word);
            }
        }
        if (cur.length() > 0) wrapped.add(cur.toString());
    }

    /** Small pixel checkbox: empty frame when pending, gold-filled when done. */
    private void checkbox(SpriteBatch batch, LearnMagicGame game, float x, float yTop, boolean done) {
        float y = yTop - 9f;
        Color c = done ? tmp.set(1f, 0.82f, 0.46f, 0.95f) : tmp.set(0.6f, 0.56f, 0.6f, 0.8f);
        Draw.frame(batch, game.art.white, x, y, 8f, 8f, 1f, c);
        if (done) Draw.rect(batch, game.art.white, x + 2f, y + 2f, 4f, 4f, c);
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
