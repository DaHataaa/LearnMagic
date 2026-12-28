package com.learnmagic.core;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;
import com.learnmagic.gfx.Colors;
import com.learnmagic.gfx.Draw;

import java.util.ArrayList;
import java.util.Locale;

/**
 * "Обновления" modal (opened from the pause menu with U or the --updates dev
 * flag). Shows the current version, the state of the GitHub release check,
 * release notes, download progress and offers one primary action: check,
 * download &amp; update, or restart into the downloaded build. Also draws the
 * small "update available" corner banner.
 */
public final class UpdateOverlay {
    private static final float PH = 250f;
    private static final int P_NONE = 0, P_CHECK = 1, P_DOWNLOAD = 2, P_RESTART = 3;

    private static final Color CREAM = Colors.hex("#f1e6d2");
    private static final Color GOLD = Colors.hex("#ffd27a");
    private static final Color GOLD_HI = Colors.hex("#ffe6a0");
    private static final Color GREEN = Colors.hex("#d1ee9e");
    private static final Color RED = Colors.hex("#f58a70");
    private static final Color DIM = Colors.hex("#a79ca6");

    private final LearnMagicGame game;
    private final GlyphLayout layout = new GlyphLayout();
    private final Color tmp = new Color();
    private final Color tmp2 = new Color();
    private final ArrayList<String> wrapTmp = new ArrayList<>();

    private boolean open;
    private float time;
    private int hoverButton = -1;
    private float mouseX, mouseY;
    private boolean prevLmb = true;
    private float shownProgress;
    private int bannerSeenState = -1;

    public UpdateOverlay(LearnMagicGame game) {
        this.game = game;
    }

    public boolean isOpen() {
        return open;
    }

    /** Opens the modal and kicks off a check when nothing is known yet (or the last check failed). */
    public void open() {
        open = true;
        time = 0f;
        hoverButton = -1;
        prevLmb = true;
        shownProgress = game.updates != null ? game.updates.downloaded : 0f;
        UpdateManager u = game.updates;
        if (u != null && (u.state == UpdateManager.S_IDLE
                || (u.state == UpdateManager.S_ERROR && !"download".equals(u.errorStage)))) {
            u.checkAsync(true);
        }
    }

    public void close() {
        open = false;
    }

    // =========================================================================
    // Layout
    // =========================================================================

    private float panelW(float viewWidth) {
        return Math.min(460f, viewWidth - 28f);
    }

    private float panelX(float viewWidth) {
        return Math.round((viewWidth - panelW(viewWidth)) * 0.5f);
    }

    private float panelY() {
        return Math.round((360f - PH) * 0.5f);
    }

    private float[] primaryRect(float viewWidth) {
        float px = panelX(viewWidth), pw = panelW(viewWidth), py = panelY();
        float closeW = 96f;
        float primaryW = Math.min(196f, pw - 32f - closeW - 8f);
        return new float[]{px + pw - 16f - closeW - 8f - primaryW, py + 14f, primaryW, 26f};
    }

    private float[] closeRect(float viewWidth) {
        float px = panelX(viewWidth), pw = panelW(viewWidth), py = panelY();
        return new float[]{px + pw - 16f - 96f, py + 14f, 96f, 26f};
    }

    private static boolean inRect(float mx, float my, float[] r) {
        return mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3];
    }

    private int primaryKind() {
        UpdateManager u = game.updates;
        if (u == null) return P_NONE;
        switch (u.state) {
            case UpdateManager.S_IDLE:
            case UpdateManager.S_UP_TO_DATE:
                return P_CHECK;
            case UpdateManager.S_AVAILABLE:
                return P_DOWNLOAD;
            case UpdateManager.S_DOWNLOADED:
                return P_RESTART;
            case UpdateManager.S_ERROR:
                return "download".equals(u.errorStage) && u.latest != null ? P_DOWNLOAD : P_CHECK;
            default:
                return P_NONE;
        }
    }

    private String primaryLabel() {
        UpdateManager u = game.updates;
        if (u == null) return "";
        switch (primaryKind()) {
            case P_CHECK:
                return game.loc.t(u.state == UpdateManager.S_ERROR ? "update.btn.recheck" : "update.btn.check");
            case P_DOWNLOAD:
                return game.loc.t(u.state == UpdateManager.S_ERROR ? "update.btn.retry" : "update.btn.download");
            case P_RESTART:
                return game.loc.t("update.btn.restart");
            default:
                return game.loc.t(u.state == UpdateManager.S_CHECKING ? "update.btn.checking" : "update.btn.downloading");
        }
    }

    // =========================================================================
    // Input
    // =========================================================================

    /**
     * Call every frame while the overlay is open. {@code clicked} is a left-click edge,
     * {@code esc} is Esc pressed this frame. Returns true while the overlay stays open.
     */
    public boolean update(float dt, float mx, float my, boolean lmbDown, boolean clicked, boolean esc, boolean enter,
                          boolean retryKey, float viewWidth) {
        if (!open) return false;
        time += dt;
        mouseX = mx;
        mouseY = my;
        UpdateManager u = game.updates;
        if (u != null) {
            float target = u.downloaded;
            if (u.state == UpdateManager.S_DOWNLOADED) target = Math.max(target, u.downloaded);
            shownProgress += (target - shownProgress) * Math.min(1f, dt * 8f);
        }
        hoverButton = -1;
        if (inRect(mx, my, closeRect(viewWidth))) hoverButton = 1;
        else if (primaryKind() != P_NONE && inRect(mx, my, primaryRect(viewWidth))) hoverButton = 0;

        if (esc) {
            close();
            return false;
        }
        if (clicked && hoverButton == 1) {
            close();
        } else if ((clicked && hoverButton == 0) || (enter && primaryKind() != P_NONE)) {
            triggerPrimary();
        }
        if (retryKey && u != null && !u.busy() && u.state != UpdateManager.S_DOWNLOADED) {
            u.checkAsync(true);
        }
        return open;
    }

    private void triggerPrimary() {
        UpdateManager u = game.updates;
        if (u == null) return;
        int kind = primaryKind();
        if (kind == P_CHECK) {
            game.audio.play("ui_switch", 0.4f, 1.05f);
            u.checkAsync(true);
        } else if (kind == P_DOWNLOAD) {
            game.audio.play("ui_switch", 0.45f, 1.1f);
            u.downloadAsync();
        } else if (kind == P_RESTART) {
            game.audio.play("ui_switch", 0.5f, 1.2f);
            if (u.restartToApply()) Gdx.app.exit();
        }
    }

    // =========================================================================
    // Drawing
    // =========================================================================

    public void draw(SpriteBatch batch, TextureRegion white, float viewWidth) {
        if (!open) return;
        UpdateManager u = game.updates;
        float px = panelX(viewWidth), pw = panelW(viewWidth), py = panelY();
        Draw.rect(batch, white, 0f, 0f, viewWidth, 360f, tmp.set(0.02f, 0.016f, 0.03f, 0.66f));
        Draw.rect(batch, white, px, py, pw, PH, tmp.set(0.06f, 0.05f, 0.075f, 0.97f));
        Draw.frame(batch, white, px, py, pw, PH, 1f, tmp.set(0.9f, 0.72f, 0.46f, 0.55f));
        Draw.rect(batch, white, px + 1f, py + PH - 2f, pw - 2f, 1f, tmp.set(1f, 0.9f, 0.72f, 0.1f));

        ctext(batch, game.fonts.title, game.loc.t("update.title"), px + pw * 0.5f, py + PH - 14f, tmp.set(1f, 0.86f, 0.56f, 1f), true);
        ctext(batch, game.fonts.small, game.loc.f("update.installed", u != null ? u.currentVersion() : AppInfo.VERSION),
                px + pw * 0.5f, py + PH - 40f, tmp.set(0.72f, 0.68f, 0.7f, 0.9f), false);
        Draw.rect(batch, white, px + 16f, py + PH - 52f, pw - 32f, 1f, tmp.set(0.9f, 0.72f, 0.46f, 0.25f));

        float cx = px + pw * 0.5f;
        float textX = px + 24f, textW = pw - 48f;
        float cy = py + PH - 70f;
        int state = u != null ? u.state : UpdateManager.S_IDLE;
        String headline;
        Color headCol;
        switch (state) {
            case UpdateManager.S_CHECKING:
                headline = game.loc.t("update.checking");
                headCol = tmp2.set(0.9f, 0.86f, 0.78f, 1f);
                break;
            case UpdateManager.S_UP_TO_DATE:
                headline = game.loc.t("update.upToDate");
                headCol = tmp2.set(GREEN.r, GREEN.g, GREEN.b, 1f);
                break;
            case UpdateManager.S_AVAILABLE:
                headline = game.loc.f("update.available", u.latest != null ? u.latest.version : "");
                headCol = tmp2.set(GOLD_HI.r, GOLD_HI.g, GOLD_HI.b, 1f);
                break;
            case UpdateManager.S_DOWNLOADING: {
                int pct = progressPct(u);
                headline = game.loc.f("update.downloading", pct);
                headCol = tmp2.set(GOLD.r, GOLD.g, GOLD.b, 1f);
                break;
            }
            case UpdateManager.S_DOWNLOADED:
                headline = game.loc.t("update.downloaded");
                headCol = tmp2.set(GREEN.r, GREEN.g, GREEN.b, 1f);
                break;
            case UpdateManager.S_ERROR:
                headline = game.loc.t("download".equals(u.errorStage) ? "update.errorDownload" : "update.errorCheck");
                headCol = tmp2.set(RED.r, RED.g, RED.b, 1f);
                break;
            default:
                headline = game.loc.t("update.idle");
                headCol = tmp2.set(0.86f, 0.82f, 0.76f, 0.95f);
        }
        ctext(batch, game.fonts.body, headline, cx, cy, headCol, true);
        cy -= 24f;

        // ---- state specific content
        if (state == UpdateManager.S_AVAILABLE || state == UpdateManager.S_DOWNLOADING || state == UpdateManager.S_DOWNLOADED) {
            UpdateManager.Release rel = u.latest;
            if (rel != null) {
                String size = fmtSize(rel.assetSize);
                String asset = game.loc.f("update.asset", rel.assetName + (rel.assetSize > 0 ? "  ·  " + size : ""));
                text(batch, game.fonts.tiny, asset, textX, cy, tmp.set(0.7f, 0.66f, 0.68f, 0.9f), false);
            }
            cy -= 16f;
            if (state == UpdateManager.S_AVAILABLE) {
                text(batch, game.fonts.tiny, game.loc.t("update.notes"), textX, cy, tmp.set(0.86f, 0.76f, 0.56f, 0.95f), false);
                cy -= 15f;
                String notes = rel != null ? cleanNotes(rel.notes) : "";
                if (notes.isEmpty()) notes = game.loc.t("update.noNotes");
                wrapList(game.fonts.small, notes, textW);
                int shown = 0;
                for (String line : wrapTmp) {
                    if (shown >= 4) {
                        text(batch, game.fonts.small, "...", textX, cy, tmp.set(0.8f, 0.76f, 0.72f, 0.9f), false);
                        break;
                    }
                    text(batch, game.fonts.small, line, textX, cy, tmp.set(0.93f, 0.89f, 0.83f, 0.96f), false);
                    cy -= 16f;
                    shown++;
                }
            } else if (state == UpdateManager.S_DOWNLOADING) {
                float frac = progressFrac(u);
                float bw = textW, bh = 10f;
                Draw.rect(batch, white, textX, cy - 8f, bw, bh, tmp.set(0.03f, 0.025f, 0.045f, 0.95f));
                Draw.rect(batch, white, textX + 1f, cy - 7f, bw - 2f, bh - 2f, tmp.set(0.13f, 0.11f, 0.16f, 1f));
                if (frac > 0f) {
                    Draw.rect(batch, white, textX + 1f, cy - 7f, Math.max(1f, (bw - 2f) * frac), bh - 2f, tmp.set(GOLD.r, GOLD.g, GOLD.b, 1f));
                }
                cy -= 28f;
                String bytes = fmtSize(u.downloaded) + (u.latest != null && u.latest.assetSize > 0 ? " / " + fmtSize(u.latest.assetSize) : "");
                ctext(batch, game.fonts.tiny, bytes, cx, cy, tmp.set(0.72f, 0.68f, 0.7f, 0.9f), false);
            } else {
                String path = u.downloadedPath != null ? u.downloadedPath : "";
                wrapList(game.fonts.tiny, game.loc.f("update.savedTo", path), textW);
                for (int i = 0; i < Math.min(2, wrapTmp.size()); i++) {
                    text(batch, game.fonts.tiny, wrapTmp.get(i), textX, cy, tmp.set(0.72f, 0.68f, 0.7f, 0.9f), false);
                    cy -= 13f;
                }
                cy -= 2f;
                wrapList(game.fonts.small, game.loc.t("update.hintDownloaded"), textW);
                for (int i = 0; i < Math.min(2, wrapTmp.size()); i++) {
                    text(batch, game.fonts.small, wrapTmp.get(i), textX, cy, tmp.set(0.9f, 0.86f, 0.8f, 0.95f), false);
                    cy -= 16f;
                }
            }
        } else if (state == UpdateManager.S_ERROR) {
            String err = u.error != null ? u.error : "";
            wrapList(game.fonts.tiny, err, textW);
            for (int i = 0; i < Math.min(2, wrapTmp.size()); i++) {
                text(batch, game.fonts.tiny, wrapTmp.get(i), textX, cy, tmp.set(0.78f, 0.6f, 0.56f, 0.95f), false);
                cy -= 13f;
            }
            cy -= 2f;
            wrapList(game.fonts.small, game.loc.t("update.hintCheck"), textW);
            for (int i = 0; i < Math.min(2, wrapTmp.size()); i++) {
                text(batch, game.fonts.small, wrapTmp.get(i), textX, cy, tmp.set(0.9f, 0.86f, 0.8f, 0.95f), false);
                cy -= 16f;
            }
        } else if (state == UpdateManager.S_UP_TO_DATE) {
            wrapList(game.fonts.small, game.loc.t("update.hintLatest"), textW);
            for (int i = 0; i < Math.min(2, wrapTmp.size()); i++) {
                text(batch, game.fonts.small, wrapTmp.get(i), textX, cy, tmp.set(0.9f, 0.86f, 0.8f, 0.95f), false);
                cy -= 16f;
            }
        } else if (state == UpdateManager.S_CHECKING) {
            // animated dots so the modal never looks frozen
            int dots = (int) (time * 3f) % 4;
            StringBuilder sb = new StringBuilder(game.loc.t("update.wait"));
            for (int i = 0; i < dots; i++) sb.append(". ");
            ctext(batch, game.fonts.small, sb.toString().trim(), cx, cy, tmp.set(0.78f, 0.74f, 0.7f, 0.9f), false);
            cy -= 16f;
        }
        if (state != UpdateManager.S_DOWNLOADED) {
            ctext(batch, game.fonts.tiny, game.loc.t("update.repo"), cx, py + 48f, tmp.set(0.56f, 0.53f, 0.58f, 0.9f), false);
        }

        // ---- buttons
        float[] pr = primaryRect(viewWidth);
        float[] cr = closeRect(viewWidth);
        int kind = primaryKind();
        boolean primaryEnabled = kind != P_NONE;
        boolean primaryHover = primaryEnabled && hoverButton == 0;
        drawButton(batch, pr, primaryLabel(), primaryEnabled, primaryHover, true);
        drawButton(batch, cr, game.loc.t(state == UpdateManager.S_DOWNLOADED ? "update.btn.later" : "update.btn.close"),
                true, hoverButton == 1, false);
        batch.setColor(Color.WHITE);
    }

    private static int progressPct(UpdateManager u) {
        if (u.latest != null && u.latest.assetSize > 0) {
            return (int) Math.max(0, Math.min(100, Math.round(100.0 * u.downloaded / u.latest.assetSize)));
        }
        return 0;
    }

    private float progressFrac(UpdateManager u) {
        if (u.latest != null && u.latest.assetSize > 0) {
            return Math.max(0f, Math.min(1f, (float) (shownProgress / u.latest.assetSize)));
        }
        return 0f;
    }

    private String fmtSize(long bytes) {
        if (bytes <= 0) return "?";
        double mb = bytes / (1024.0 * 1024.0);
        return String.format(Locale.ROOT, "%.1f %s", mb, game.loc.t("update.unit.mb"));
    }

    private void drawButton(SpriteBatch batch, float[] r, String label, boolean enabled, boolean hover, boolean primary) {
        Draw.rect(batch, game.art.white, r[0], r[1], r[2], r[3], tmp.set(0.09f, 0.075f, 0.115f, 0.94f * (enabled ? (hover ? 1f : 0.92f) : 0.8f)));
        Color border;
        if (!enabled) border = tmp.set(0.45f, 0.42f, 0.46f, 0.4f);
        else if (primary) border = tmp.set(1f, 0.84f, 0.5f, hover ? 0.95f : 0.75f);
        else border = tmp.set(0.8f, 0.72f, 0.62f, hover ? 0.85f : 0.45f);
        Draw.frame(batch, game.art.white, r[0], r[1], r[2], r[3], 1f, border);
        if (hover) Draw.rect(batch, game.art.white, r[0] + 3f, r[1] + r[3] - 5f, r[2] - 6f, 1f, tmp.set(1f, 0.9f, 0.66f, 0.35f));
        Color tc = enabled ? tmp.set(1f, 0.93f, 0.78f, 1f) : tmp.set(0.6f, 0.57f, 0.58f, 0.85f);
        ctext(batch, game.fonts.small, label, r[0] + r[2] * 0.5f, r[1] + r[3] - 7f, tc, hover);
    }

    // =========================================================================
    // Corner banner ("update available")
    // =========================================================================

    /** True while the small update-available banner should be visible. */
    public boolean bannerVisible() {
        UpdateManager u = game.updates;
        return !open && u != null && u.hasUpdate() && u.noticeTimer > 0f;
    }

    /** Draws the banner with its top-left corner at (x, yTop) in logical HUD coordinates. */
    public void drawBanner(SpriteBatch batch, TextureRegion white, float x, float yTop) {
        UpdateManager u = game.updates;
        if (u == null || u.latest == null) return;
        float a = Math.min(1f, u.noticeTimer / 0.6f);
        String s = game.loc.f("update.banner", u.latest.version);
        layout.setText(game.fonts.small, s);
        float w = layout.width + 22f;
        Draw.rect(batch, white, x, yTop - 24f, w, 24f, tmp.set(0.07f, 0.055f, 0.08f, 0.9f * a));
        Draw.frame(batch, white, x, yTop - 24f, w, 24f, 1f, tmp.set(1f, 0.82f, 0.46f, (0.55f + 0.25f * MathUtils.sin(time * 4f)) * a));
        text(batch, game.fonts.small, s, x + 11f, yTop - 7f, tmp.set(1f, 0.88f, 0.58f, a), true);
        batch.setColor(Color.WHITE);
    }

    // =========================================================================
    // Cursor (same pixel arrow as everywhere else)
    // =========================================================================

    private static final String[] CURSOR_ROWS = {
            "#...........", "##..........", "#w#.........", "#wo#........", "#woo#.......", "#wooo#......",
            "#woooo#.....", "#wooooo#....", "#woooooo#...", "#wooooooo#..", "#wooooo####.", "#woo#oo#....",
            "#wo#.#so#...", "#b#..#so#...", "##....#so#..", "#......#s#..", ".......##..."
    };
    private static final Color CUR_OUTLINE = Colors.hex("#181320");
    private static final Color CUR_HI = Colors.hex("#fff8e8");
    private static final Color CUR_FILL = Colors.hex("#f1e1c0");
    private static final Color CUR_SHADE = Colors.hex("#c4aa7c");
    private static final Color CUR_GEM = Colors.hex("#e3a04c");
    private static final Color CUR_HI_ACTIVE = Colors.hex("#fff7dc");
    private static final Color CUR_FILL_ACTIVE = Colors.hex("#ffd584");
    private static final Color CUR_SHADE_ACTIVE = Colors.hex("#d5974c");
    private static final Color CUR_GEM_ACTIVE = Colors.hex("#fff0b8");

    public void drawCursor(SpriteBatch batch, TextureRegion white) {
        if (!open) return;
        int tx = Math.round(mouseX), ty = Math.round(mouseY);
        boolean active = hoverButton >= 0;
        Color hi = active ? CUR_HI_ACTIVE : CUR_HI;
        Color fill = active ? CUR_FILL_ACTIVE : CUR_FILL;
        Color shade = active ? CUR_SHADE_ACTIVE : CUR_SHADE;
        Color gem = active ? CUR_GEM_ACTIVE : CUR_GEM;
        for (int row = 0; row < CURSOR_ROWS.length; row++) {
            String line = CURSOR_ROWS[row];
            for (int col = 0; col < line.length(); col++) {
                char ch = line.charAt(col);
                Color c;
                switch (ch) {
                    case '#': c = CUR_OUTLINE; break;
                    case 'w': c = hi; break;
                    case 'o': c = fill; break;
                    case 's': c = shade; break;
                    case 'b': c = gem; break;
                    default: continue;
                }
                Draw.rect(batch, white, tx + col, ty - row, 1f, 1f, c);
            }
        }
        Draw.rect(batch, white, tx + 2, ty - 3, 1f, 1f, hi);
        if (active) {
            int sx = tx + 14, sy = ty - 1;
            Color dark = tmp.set(0.05f, 0.035f, 0.06f, 0.85f);
            Draw.rect(batch, white, sx, sy + 2, 1f, 1f, dark);
            Draw.rect(batch, white, sx - 1, sy + 1, 3f, 1f, dark);
            Draw.rect(batch, white, sx - 2, sy, 5f, 1f, dark);
            Draw.rect(batch, white, sx - 1, sy - 1, 3f, 1f, dark);
            Draw.rect(batch, white, sx, sy - 2, 1f, 1f, dark);
            Color gold = tmp.set(1f, 0.82f, 0.46f, 1f);
            Draw.rect(batch, white, sx, sy + 1, 1f, 1f, gold);
            Draw.rect(batch, white, sx - 1, sy, 3f, 1f, gold);
            Draw.rect(batch, white, sx, sy - 1, 1f, 1f, gold);
            Draw.rect(batch, white, sx, sy, 1f, 1f, tmp.set(1f, 0.97f, 0.84f, 1f));
        }
        batch.setColor(Color.WHITE);
    }

    // =========================================================================
    // Text helpers
    // =========================================================================

    /** Strips simple markdown so release notes read as plain text. */
    public static String cleanNotes(String notes) {
        if (notes == null) return "";
        StringBuilder sb = new StringBuilder();
        for (String raw : notes.split("\\r?\\n")) {
            String line = raw.trim();
            while (line.startsWith("#")) line = line.substring(1).trim();
            line = line.replace("**", "").replace("__", "").replace("`", "");
            if (line.isEmpty()) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(line);
        }
        return sb.toString();
    }

    private void wrapList(BitmapFont font, String text, float maxW) {
        wrapTmp.clear();
        if (text == null || text.isEmpty()) return;
        for (String paragraph : text.split("\\n")) {
            String[] words = paragraph.split(" ");
            StringBuilder cur = new StringBuilder();
            for (String w : words) {
                String cand = cur.length() == 0 ? w : cur + " " + w;
                layout.setText(font, cand);
                if (layout.width <= maxW || cur.length() == 0) {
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

    private void ctext(SpriteBatch batch, BitmapFont font, String s, float centerX, float y, Color color, boolean shadow) {
        if (s == null || s.isEmpty()) return;
        layout.setText(font, s);
        text(batch, font, s, centerX - layout.width * 0.5f, y, color, shadow);
    }
}
