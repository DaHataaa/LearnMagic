package com.learnmagic.town;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;
import com.learnmagic.core.LearnMagicGame;
import com.learnmagic.gfx.Draw;

import java.util.ArrayList;

/**
 * Bottom-screen town dialogue: a short greeting plus a list of topics (mouse
 * click or number keys 1..9) and paged replies that advance on click / Enter /
 * Space. Everything is resolved from {@link TownDialogues} at open time and
 * refreshed after every action, so quest state changes are reflected
 * immediately. Shared by the town square and every interior room.
 */
public final class DialogueBox {
    public static final class Option {
        public final String titleKey;
        /** Optional already-localized title (overrides titleKey), e.g. "Урок: Огненный всполох". */
        public String title;
        public final String[] lineKeys;
        /** Optional already-localized lines that override lineKeys. */
        public final String[] literalLines;
        /** Optional action id handled by {@link TownDialogues#apply}. */
        public final String action;

        public Option(String titleKey, String[] lineKeys, String action) {
            this.titleKey = titleKey;
            this.lineKeys = lineKeys;
            this.literalLines = null;
            this.action = action;
        }

        /** Option with pre-localized lines (e.g. text composed from the current run state). */
        public Option(String titleKey, String[] literalLines, String action, boolean literal) {
            this.titleKey = titleKey;
            this.lineKeys = new String[0];
            this.literalLines = literalLines;
            this.action = action;
        }
    }

    private static final int CLOSED = 0;
    private static final int TOPICS = 1;
    private static final int PAGES = 2;
    private static final int LINES_PER_PAGE = 2;
    private static final float PANEL_Y = 12f;
    private static final float ROW_H = 27f;

    private int mode = CLOSED;
    private String npcId;
    private String nameKey;
    private float anchorX, anchorY;
    private float time;
    private String greetingKey;
    private final ArrayList<Option> options = new ArrayList<>();
    private boolean pagesFromMenu;
    private String[] pageLines;
    private int pageStart;
    private String[] pendingNotice;
    private String pendingScreen;

    // scratch
    private final GlyphLayout measure = new GlyphLayout();
    private final Color tmp = new Color();
    private final ArrayList<String> wrapped = new ArrayList<>();
    private final ArrayList<String> wrapTmp = new ArrayList<>();
    private final ArrayList<String> greetLines = new ArrayList<>();

    // layout of the last computed panel
    private float lx, ly, lw, lh;
    private float rowsTop;
    private int rowCount;

    // =========================================================================
    // State control
    // =========================================================================

    public boolean isOpen() {
        return mode != CLOSED;
    }

    public boolean isChoosing() {
        return mode == TOPICS;
    }

    public String npcId() {
        return npcId;
    }

    public void open(LearnMagicGame game, String npcId, String nameKey, float anchorX, float anchorY) {
        this.npcId = npcId;
        this.nameKey = nameKey;
        this.anchorX = anchorX;
        this.anchorY = anchorY;
        this.time = 0f;
        this.pagesFromMenu = false;
        this.pageLines = null;
        this.pageStart = 0;
        this.pendingNotice = null;
        this.pendingScreen = null;
        refresh(game);
        this.mode = TOPICS;
    }

    private void refresh(LearnMagicGame game) {
        greetingKey = TownDialogues.greetingKey(game, npcId);
        options.clear();
        options.addAll(TownDialogues.options(game, npcId));
    }

    public void close() {
        mode = CLOSED;
        pageLines = null;
        pagesFromMenu = false;
        pendingNotice = null;
        pendingScreen = null;
    }

    /** Closes the dialogue automatically when the hero walks away from the speaker. */
    public void update(float dt, float playerX, float playerY) {
        if (mode == CLOSED) return;
        time += dt;
        float dx = playerX - anchorX, dy = playerY - anchorY;
        if (dx * dx + dy * dy > 66f * 66f) close();
    }

    /** Pages mode: next page; topics mode: nothing. */
    public void advance(LearnMagicGame game) {
        if (mode != PAGES) return;
        pageStart += LINES_PER_PAGE;
        if (pageStart >= pageLines.length) finishPages(game);
    }

    private void finishPages(LearnMagicGame game) {
        if (pagesFromMenu) {
            pagesFromMenu = false;
            pageLines = null;
            pageStart = 0;
            refresh(game);
            mode = TOPICS;
        } else {
            close();
        }
    }

    /** Chooses a topic row ({@code options.size()} = the "leave" row). */
    public void choose(LearnMagicGame game, int index) {
        if (mode != TOPICS || index < 0 || index > options.size()) return;
        if (index == options.size()) {
            close();
            return;
        }
        Option o = options.get(index);
        if (o.action != null) {
            TownDialogues.Result r = TownDialogues.apply(game, o.action);
            if (r != null) {
                if (r.notice != null) pendingNotice = r.notice;
                if (r.openScreen != null) pendingScreen = r.openScreen;
                if (r.noticeText != null) pendingNoticeText = r.noticeText;
            }
        }
        String[] lines;
        if (o.literalLines != null) {
            lines = o.literalLines;
        } else {
            lines = new String[o.lineKeys.length];
            for (int i = 0; i < lines.length; i++) lines[i] = game.loc.t(o.lineKeys[i]);
        }
        if (lines.length == 0) {
            refresh(game);
            mode = TOPICS;
            return;
        }
        pageLines = lines;
        pageStart = 0;
        pagesFromMenu = true;
        mode = PAGES;
    }

    /** True while the pages of a chosen topic are still being read (an action's notice has to wait). */
    private boolean readingPages() {
        return mode == PAGES && pagesFromMenu;
    }

    /** Reward / status notice produced by the last chosen action (consumed once after its pages are read). */
    public String[] pollNotice() {
        if (readingPages()) return null;
        String[] n = pendingNotice;
        pendingNotice = null;
        return n;
    }

    private String pendingNoticeText;

    /** Already-localized body of the last notice (consumed once after its pages are read), or null. */
    public String pollNoticeText() {
        if (readingPages()) return null;
        String s = pendingNoticeText;
        pendingNoticeText = null;
        return s;
    }

    /** Screen requested by the last chosen action ("shop", "training", ...) or null (consumed once). */
    public String pollScreen() {
        String s = pendingScreen;
        pendingScreen = null;
        return s;
    }

    // =========================================================================
    // Layout helpers (logical pixels, y up; Tiny5 text y = top of the glyph row)
    // =========================================================================

    private float panelWidth(float viewWidth) {
        return Math.min(620f, viewWidth - 40f);
    }

    private float panelX(float viewWidth) {
        return Math.round(viewWidth * 0.5f - panelWidth(viewWidth) * 0.5f);
    }

    /** Greedy word-wrap; result goes to {@link #wrapTmp}. */
    private void wrapAll(BitmapFont font, String text, float maxW) {
        wrapTmp.clear();
        if (text == null || text.isEmpty()) return;
        String[] words = text.split(" ");
        StringBuilder cur = new StringBuilder();
        for (String w : words) {
            String cand = cur.length() == 0 ? w : cur + " " + w;
            measure.setText(font, cand);
            if (measure.width <= maxW || cur.length() == 0) {
                cur.setLength(0);
                cur.append(cand);
            } else {
                wrapTmp.add(cur.toString());
                cur.setLength(0);
                cur.append(w);
            }
        }
        if (cur.length() > 0) wrapTmp.add(cur.toString());
    }

    private void layoutTopics(LearnMagicGame game, float viewWidth) {
        lw = panelWidth(viewWidth);
        lx = panelX(viewWidth);
        float pad = 16f;
        wrapAll(game.fonts.small, game.loc.t(greetingKey), lw - pad * 2f);
        greetLines.clear();
        greetLines.addAll(wrapTmp);
        rowCount = options.size() + 1; // + "leave" row
        lh = 12f + 24f + greetLines.size() * 17f + 8f + rowCount * ROW_H + 8f;
        ly = PANEL_Y;
        rowsTop = ly + lh - 38f - greetLines.size() * 17f;
    }

    private void layoutPages(LearnMagicGame game, float viewWidth) {
        lw = panelWidth(viewWidth);
        lx = panelX(viewWidth);
        float pad = 16f;
        wrapped.clear();
        if (pageLines != null) {
            int end = Math.min(pageLines.length, pageStart + LINES_PER_PAGE);
            for (int i = pageStart; i < end; i++) {
                wrapAll(game.fonts.small, pageLines[i], lw - pad * 2f);
                wrapped.addAll(wrapTmp);
            }
        }
        // the bottom band is reserved for the page counter and the blinking "next" marker
        lh = 12f + 24f + wrapped.size() * 18f + 20f;
        ly = PANEL_Y;
    }

    /** Row index under the pointer (-1 none). Only meaningful in topics mode. */
    public int hoverOption(LearnMagicGame game, float mx, float my, float viewWidth) {
        if (mode != TOPICS) return -1;
        layoutTopics(game, viewWidth);
        for (int i = 0; i < rowCount; i++) {
            float top = rowsTop - i * ROW_H;
            if (mx >= lx + 8f && mx <= lx + lw - 8f && my <= top && my >= top - (ROW_H - 3f)) return i;
        }
        return -1;
    }

    // =========================================================================
    // Drawing
    // =========================================================================

    public void draw(SpriteBatch batch, LearnMagicGame game, TextureRegion white, float viewWidth,
                     float mouseX, float mouseY, float wallTime) {
        if (mode == CLOSED) return;
        if (mode == TOPICS) drawTopics(batch, game, white, viewWidth, mouseX, mouseY);
        else drawPages(batch, game, white, viewWidth, wallTime);
        batch.setColor(Color.WHITE);
    }

    private void drawPanel(SpriteBatch batch, TextureRegion white) {
        Draw.rect(batch, white, lx, ly, lw, lh, tmp.set(0.055f, 0.045f, 0.075f, 0.90f));
        Draw.frame(batch, white, lx, ly, lw, lh, 1f, tmp.set(0.9f, 0.72f, 0.46f, 0.48f));
        Draw.rect(batch, white, lx + 1f, ly + lh - 2f, lw - 2f, 1f, tmp.set(1f, 0.9f, 0.72f, 0.1f));
    }

    private void drawTopics(SpriteBatch batch, LearnMagicGame game, TextureRegion white, float viewWidth, float mouseX, float mouseY) {
        layoutTopics(game, viewWidth);
        drawPanel(batch, white);
        float pad = 16f;
        int hover = hoverOption(game, mouseX, mouseY, viewWidth);
        float y = ly + lh - 12f;
        text(batch, game.fonts.body, game.loc.t(nameKey), lx + pad, y, tmp.set(1f, 0.84f, 0.52f, 1f), true);
        y -= 24f;
        for (String gl : greetLines) {
            text(batch, game.fonts.small, gl, lx + pad, y, tmp.set(0.96f, 0.91f, 0.84f, 0.96f), true);
            y -= 17f;
        }
        for (int i = 0; i < rowCount; i++) {
            boolean leave = i == options.size();
            float top = rowsTop - i * ROW_H;
            float rx = lx + 10f, rw = lw - 20f, rh = ROW_H - 4f, ry = top - rh;
            boolean hov = i == hover;
            Draw.rect(batch, white, rx, ry, rw, rh,
                    hov ? tmp.set(0.17f, 0.125f, 0.14f, 0.94f) : tmp.set(0.085f, 0.07f, 0.11f, 0.78f));
            Draw.frame(batch, white, rx, ry, rw, rh, 1f,
                    hov ? tmp.set(1f, 0.82f, 0.46f, 0.85f) : tmp.set(0.55f, 0.47f, 0.42f, 0.28f));
            if (hov) {
                Draw.rect(batch, white, rx + 5f, ry + rh * 0.5f - 1.5f, 4f, 4f, tmp.set(1f, 0.82f, 0.46f, 0.95f));
            }
            if (!leave) {
                text(batch, game.fonts.small, (i + 1) + ".", rx + 18f, ry + rh - 6f,
                        hov ? tmp.set(1f, 0.86f, 0.56f, 0.95f) : tmp.set(0.62f, 0.58f, 0.62f, 0.9f), false);
            }
            Color tc = leave
                    ? (hov ? tmp.set(0.96f, 0.9f, 0.82f, 0.95f) : tmp.set(0.7f, 0.66f, 0.66f, 0.85f))
                    : (hov ? tmp.set(1f, 0.94f, 0.78f, 1f) : tmp.set(0.93f, 0.89f, 0.83f, 0.96f));
            DialogueBox.Option opt = leave ? null : options.get(i);
        String rowTitle = leave ? game.loc.t("dlg.leave") : (opt.title != null ? opt.title : game.loc.t(opt.titleKey));
        text(batch, game.fonts.body, rowTitle, rx + 36f, ry + rh - 4f,
                    tc, true);
        }
    }

    private void drawPages(SpriteBatch batch, LearnMagicGame game, TextureRegion white, float viewWidth, float wallTime) {
        layoutPages(game, viewWidth);
        drawPanel(batch, white);
        float pad = 16f;
        float y = ly + lh - 12f;
        text(batch, game.fonts.body, game.loc.t(nameKey), lx + pad, y, tmp.set(1f, 0.84f, 0.52f, 1f), true);
        y -= 24f;
        for (String gl : wrapped) {
            text(batch, game.fonts.small, gl, lx + pad, y, tmp.set(0.96f, 0.91f, 0.84f, 0.96f), true);
            y -= 18f;
        }
        int totalPages = pageLines == null ? 1 : Math.max(1, (pageLines.length + LINES_PER_PAGE - 1) / LINES_PER_PAGE);
        int curPage = pageStart / LINES_PER_PAGE + 1;
        String ind = curPage + " / " + totalPages;
        measure.setText(game.fonts.tiny, ind);
        text(batch, game.fonts.tiny, ind, lx + lw - 36f - measure.width, ly + 22f, tmp.set(0.7f, 0.66f, 0.62f, 0.85f), false);
        // blinking "next" marker
        float blink = 0.55f + 0.45f * MathUtils.sin(wallTime * 6f);
        int ax = Math.round(lx + lw - 20f);
        int ay = Math.round(ly + 18f) + (((int) (wallTime * 3f)) & 1);
        Draw.rect(batch, white, ax - 1, ay + 2, 3f, 1f, tmp.set(1f, 0.82f, 0.46f, blink));
        Draw.rect(batch, white, ax, ay + 1, 1f, 1f, tmp.set(1f, 0.82f, 0.46f, blink));
    }

    private void text(SpriteBatch batch, BitmapFont font, String s, float x, float y, Color color, boolean shadow) {
        if (s == null || s.isEmpty()) return;
        float rx = Math.round(x);
        float ry = Math.round(y);
        if (shadow) {
            font.setColor(0.04f, 0.03f, 0.06f, color.a * 0.9f);
            measure.setText(font, s);
            font.draw(batch, measure, rx + 1f, ry - 1f);
        }
        font.setColor(color);
        measure.setText(font, s);
        font.draw(batch, measure, rx, ry);
        font.setColor(Color.WHITE);
    }
}
