package com.learnmagic.interior;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Cursor;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.ScreenUtils;
import com.learnmagic.core.LaunchOptions;
import com.learnmagic.core.LearnMagicGame;
import com.learnmagic.gameplay.SigilData;
import com.learnmagic.gameplay.SigilEvaluator;
import com.learnmagic.gameplay.SigilForms;
import com.learnmagic.gameplay.SigilRoller;
import com.learnmagic.gfx.Colors;
import com.learnmagic.gfx.Draw;
import com.learnmagic.gfx.Fx;
import com.learnmagic.gfx.PixelViewport;

import java.util.ArrayList;
import java.util.Random;

/**
 * The Sigil Forge ("Кузница печатей"): opened from the rune plate in the forge.
 *
 * The player picks one of three sample forms (each forgeable once per run),
 * sees a soft contour-free ghost of the sample, holds LMB at the pulsing spark
 * and traces the form freehand to the gem. On release the stroke is scored
 * (shape / smoothness / finish) and the sigil is rolled: the grade sets the
 * reliable base budget, while the exact bonuses, epithet and possible flaw are
 * deterministic for the hidden run seed and therefore can't be predicted or
 * re-rolled. Sloppy or shaky traces crack and give junk — masterwork never has
 * flaws. The drawn glyph is stored with the sigil for future progression nodes.
 */
public final class SigilForgeScreen extends ScreenAdapter {
    private static final int VIEW_W = 640;
    private static final int VIEW_H = 360;

    private static final int STATE_IDLE = 0;
    private static final int STATE_DRAWING = 1;
    private static final int STATE_REVEAL = 2;

    // layout (logical pixels)
    private static final float PLATE_CY = 172f;
    private static final float PLATE_R = 98f;
    private static final float GLYPH_SIZE = 146f;
    private static final float START_RADIUS = 24f;
    private static final float CARD_X = 16f;
    private static final float CARD_W = 168f;
    private static final float CARD_H = 58f;
    private static final float CARD_Y0 = 222f;
    private static final float CARD_STEP = 63f;
    private static final float BACK_X = 12f, BACK_Y = 326f, BACK_W = 100f, BACK_H = 24f;
    private static final float PANEL_W = 170f, PANEL_Y0 = 10f, PANEL_H = 296f;
    private static final float ENTRY_H = 89f;

    private static final Color[] GRADE_COL = {
            Colors.hex("#d0705c"), Colors.hex("#b79a7c"), Colors.hex("#d9b56a"),
            Colors.hex("#f0c05a"), Colors.hex("#ffe6a0")
    };

    private final LearnMagicGame game;
    private final LaunchOptions options;
    private final float returnX, returnY;
    private final OrthographicCamera cam = new OrthographicCamera(VIEW_W, VIEW_H);
    private final PixelViewport viewport;
    private final SpriteBatch batch;
    private final Fx fx;
    private final GlyphLayout layout = new GlyphLayout();
    private final ArrayList<String> wrapTmp = new ArrayList<>();
    private final Color tmp = new Color();
    private final Color tmp2 = new Color();
    private final Random rng = new Random(0xF0A6E);

    private float viewWidth = VIEW_W;
    private float wallTime;
    /** Set by leave(): the screen was switched and disposed, the current render() must stop at once. */
    private boolean left;
    private int state = STATE_IDLE;
    private int selected = 0;
    private final ArrayList<float[]> points = new ArrayList<>();
    private float drawStartTime;
    private boolean prevLmb;
    private float emberTimer = 0.1f;
    private float sparkTimer = 0f;

    private SigilData reveal;
    private SigilEvaluator.Result revealResult;

    // demo autopilot (--forgeDemo): scripted smooth trace for visual checks
    private boolean demoStarted;
    private boolean demoActive;
    private float demoReleaseAt;
    private float demoDuration = 2.0f;

    // mouse / hover
    private float mouseX, mouseY;
    private float forcedMouseX = Float.NaN, forcedMouseY = Float.NaN;
    private int hoverForm = -1;
    private boolean hoverBack, hoverTake, nearStart;

    private boolean shotTaken;
    private boolean cursorHidden;
    private int windowedWidth = 1280, windowedHeight = 720;

    public SigilForgeScreen(LearnMagicGame game, LaunchOptions options, float returnX, float returnY) {
        this.game = game;
        this.options = options;
        this.returnX = returnX;
        this.returnY = returnY;
        this.viewport = new PixelViewport(VIEW_H, cam);
        this.batch = new SpriteBatch();
        this.fx = new Fx(game.art, game.fonts);
        if (options.uiMouse != null) {
            String[] xy = options.uiMouse.split(",");
            if (xy.length == 2) {
                try {
                    forcedMouseX = Float.parseFloat(xy[0].trim());
                    forcedMouseY = Float.parseFloat(xy[1].trim());
                } catch (NumberFormatException ignored) {
                }
            }
        }
        selectFirstUnforged();
        windowedWidth = options.windowWidth;
        windowedHeight = options.windowHeight;
        ensureCleanWindowedSize();
    }

    @Override
    public void show() {
        hideSystemCursor();
        viewWidth = viewport.updateToWindow(Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), false);
    }

    @Override
    public void resize(int w, int h) {
        if (w > 0 && h > 0) viewWidth = viewport.updateToWindow(w, h, false);
    }

    // =========================================================================
    // Logic
    // =========================================================================

    private float cx() {
        return viewWidth * 0.5f;
    }

    private static float gx0(float cx) {
        return cx - GLYPH_SIZE * 0.5f;
    }

    private static float gy0() {
        return PLATE_CY - GLYPH_SIZE * 0.5f;
    }

    private float toLogicalX(float nx, float cx) {
        return gx0(cx) + nx * GLYPH_SIZE;
    }

    private float toLogicalY(float ny) {
        return gy0() + ny * GLYPH_SIZE;
    }

    private SigilForms.Form form() {
        return SigilForms.all()[selected];
    }

    private void selectFirstUnforged() {
        for (int i = 0; i < SigilForms.all().length; i++) {
            if (!game.run.hasSigilForm(SigilForms.all()[i].id)) {
                selected = i;
                return;
            }
        }
        selected = 0;
    }

    private void updateMouse() {
        if (!Float.isNaN(forcedMouseX)) {
            mouseX = forcedMouseX;
            mouseY = forcedMouseY;
            return;
        }
        float gw = Math.max(1, Gdx.graphics.getWidth());
        float gh = Math.max(1, Gdx.graphics.getHeight());
        mouseX = Gdx.input.getX() * viewWidth / gw;
        mouseY = VIEW_H * (1f - Gdx.input.getY() / gh);
    }

    private void updateHover() {
        hoverForm = -1;
        hoverBack = mouseX >= BACK_X && mouseX <= BACK_X + BACK_W && mouseY >= BACK_Y && mouseY <= BACK_Y + BACK_H;
        for (int i = 0; i < SigilForms.all().length; i++) {
            float y = CARD_Y0 - i * CARD_STEP;
            if (mouseX >= CARD_X && mouseX <= CARD_X + CARD_W && mouseY >= y && mouseY <= y + CARD_H) hoverForm = i;
        }
        float cx = viewWidth * 0.5f;
        hoverTake = state == STATE_REVEAL && mouseX >= cx - 60f && mouseX <= cx + 60f && mouseY >= 70f && mouseY <= 100f;
        float sx = toLogicalX(form().glyph[0][0], cx());
        float sy = toLogicalY(form().glyph[0][1]);
        nearStart = state == STATE_IDLE && !game.run.hasSigilForm(form().id) && dist(mouseX, mouseY, sx, sy) <= START_RADIUS;
    }

    private static float dist(float x1, float y1, float x2, float y2) {
        float dx = x1 - x2, dy = y1 - y2;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    @Override
    public void render(float delta) {
        float dt = Math.min(delta, 0.05f);
        wallTime += dt;
        viewWidth = viewport.updateToWindow(Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), false);
        updateMouse();
        updateHover();

        if (options.autoClose > 0f && wallTime >= options.autoClose) {
            Gdx.app.exit();
            return;
        }
        if (options.autoBackAt > 0f && wallTime >= options.autoBackAt) {
            leave();
            return;
        }
        handleInput(dt);
        if (left) return; // leave() switched screens and disposed this instance
        updateAmbient(dt);
        fx.update(dt);
        renderFrame();
        handleScreenshot();
    }

    private void handleInput(float dt) {
        if (Gdx.input.isKeyJustPressed(Input.Keys.F1)) {
            game.toggleLanguage();
            game.audio.play("ui_switch", 0.6f, 1.15f);
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.F11)
                || (Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT) && Gdx.input.isKeyJustPressed(Input.Keys.ENTER))) {
            toggleFullscreen();
        }
        if (options.forgeDemo) {
            updateDemo();
            boolean lmbNow = Gdx.input.isButtonPressed(Input.Buttons.LEFT);
            prevLmb = lmbNow;
            return;
        }

        boolean lmb = Gdx.input.isButtonPressed(Input.Buttons.LEFT);
        boolean clicked = lmb && !prevLmb;
        boolean released = !lmb && prevLmb;
        prevLmb = lmb;

        boolean esc = Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE);
        boolean enter = Gdx.input.isKeyJustPressed(Input.Keys.ENTER) || Gdx.input.isKeyJustPressed(Input.Keys.SPACE);

        if (state == STATE_REVEAL) {
            if (clicked || enter || esc) closeReveal();
            return;
        }
        if (state == STATE_DRAWING) {
            if (esc) {
                state = STATE_IDLE;
                points.clear();
                game.audio.play("ui_switch", 0.4f, 0.7f);
                return;
            }
            if (lmb) {
                addDrawPoint(mouseX, mouseY);
                sparkTimer -= dt;
                while (sparkTimer <= 0f) {
                    sparkTimer += 0.045f;
                    fx.ambient(mouseX + rand(-3f, 3f), mouseY + rand(-3f, 3f), rand(-8f, 8f), rand(6f, 22f),
                            rand(0.25f, 0.55f), 2f, 1f, rand(0.6f, 0.85f), 0.32f, 0.85f, true);
                }
            }
            if (released) finishStroke(wallTime - drawStartTime, true);
            return;
        }

        // STATE_IDLE
        if (esc) {
            leave();
            return;
        }
        if (!clicked) return;
        if (hoverBack) {
            game.audio.play("ui_switch", 0.5f, 0.95f);
            leave();
            return;
        }
        if (hoverForm >= 0) {
            if (hoverForm != selected) {
                selected = hoverForm;
                game.audio.play("ui_switch", 0.45f, 1.08f);
            }
            return;
        }
        if (nearStart) {
            SigilForms.Form f = form();
            state = STATE_DRAWING;
            points.clear();
            points.add(new float[]{mouseX, mouseY});
            drawStartTime = wallTime;
            sparkTimer = 0f;
            game.audio.play("rune_draw", 0.45f, 1.15f);
            fx.ambient(toLogicalX(f.glyph[0][0], cx()), toLogicalY(f.glyph[0][1]), rand(-20f, 20f), rand(10f, 30f),
                    0.5f, 2f, 1f, 0.8f, 0.45f, 0.9f, true);
        }
    }

    private void addDrawPoint(float x, float y) {
        if (points.isEmpty()) {
            points.add(new float[]{x, y});
            return;
        }
        float[] last = points.get(points.size() - 1);
        if (dist(last[0], last[1], x, y) >= 1.4f) points.add(new float[]{x, y});
    }

    private void finishStroke(float duration, boolean addMouse) {
        SigilForms.Form f = form();
        // in real input the release point is the last recorded pointer position;
        // the demo autopilot already holds the complete scripted stroke
        if (addMouse) points.add(new float[]{mouseX, mouseY});
        if (points.size() < 4) {
            state = STATE_IDLE;
            points.clear();
            return;
        }
        float ox = gx0(cx());
        float oy = gy0();
        float[] raw = new float[points.size() * 2];
        for (int i = 0; i < points.size(); i++) {
            raw[i * 2] = (points.get(i)[0] - ox) / GLYPH_SIZE;
            raw[i * 2 + 1] = (points.get(i)[1] - oy) / GLYPH_SIZE;
        }
        SigilEvaluator.Result r = SigilEvaluator.evaluate(f.glyph, raw, duration);
        if (r.aborted) {
            state = STATE_IDLE;
            points.clear();
            game.audio.play("ui_switch", 0.35f, 0.6f);
            return;
        }
        // one-shot: the form is consumed; the roll is deterministic for the hidden run seed
        SigilData s = SigilRoller.forge(game.run.runSeed, f.id, game.run.elementId, r);
        game.run.sigils.add(s);
        game.run.save();
        reveal = s;
        revealResult = r;
        state = STATE_REVEAL;
        game.audio.play(r.grade >= 2 ? "rune_success" : "rune_fail", 0.75f, 0.9f + 0.05f * r.grade);
        // burst of sparks along the cooled stroke
        for (int i = 0; i < 26; i++) {
            float[] p = points.get(rng.nextInt(points.size()));
            fx.ambient(p[0] + rand(-4f, 4f), p[1] + rand(-4f, 4f), rand(-26f, 26f), rand(8f, 46f),
                    rand(0.4f, 0.9f), 2f, 1f, rand(0.55f, 0.85f), 0.35f, 0.9f, true);
        }
    }

    private void closeReveal() {
        state = STATE_IDLE;
        points.clear();
        reveal = null;
        revealResult = null;
        game.audio.play("orb_pickup", 0.55f, 1.05f);
        selectFirstUnforged();
    }

    private void leave() {
        if (left) return;
        left = true;
        game.run.save();
        game.switchScreen(new InteriorScreen(game, options, "forge", returnX, returnY));
    }

    // ---- demo autopilot --------------------------------------------------------
    private void updateDemo() {
        if (state == STATE_IDLE && !demoStarted && wallTime > 0.6f) {
            if (game.run.hasSigilForm(form().id)) selectFirstUnforged();
            SigilForms.Form f = form();
            if (game.run.hasSigilForm(f.id)) return;
            demoStarted = true;
            demoActive = true;
            float ox = gx0(cx());
            float oy = gy0();
            int n = 84;
            float[] flat = SigilEvaluator.flatten(f.glyph);
            float[] along = SigilEvaluator.resample(flat, n);
            points.clear();
            for (int i = 0; i < n; i++) {
                float nx = along[i * 2];
                float ny = along[i * 2 + 1];
                // gentle organic wobble (well within skilled range, not perfect)
                float wob = 0.0055f * MathUtils.sin(i * 0.55f) + 0.0028f * MathUtils.cos(i * 1.31f);
                float wob2 = 0.0045f * MathUtils.sin(i * 0.47f + 1.1f);
                points.add(new float[]{ox + (nx + wob) * GLYPH_SIZE, oy + (ny + wob2) * GLYPH_SIZE});
            }
            state = STATE_DRAWING;
            drawStartTime = wallTime;
            demoReleaseAt = wallTime + 1.25f;
            game.audio.play("rune_draw", 0.45f, 1.15f);
        } else if (state == STATE_DRAWING && demoActive) {
            if (wallTime >= demoReleaseAt) {
                demoActive = false;
                finishStroke(demoDuration, false);
            }
        } else if (state == STATE_REVEAL && demoActive) {
            demoActive = false;
        } else if (state == STATE_REVEAL && wallTime > demoReleaseAt + 1.2f) {
            closeReveal();
        }
    }

    // ---- ambience: drifting embers & heat glow ------------------------------------
    private void updateAmbient(float dt) {
        emberTimer -= dt;
        while (emberTimer <= 0f) {
            emberTimer += 0.12f + rng.nextFloat() * 0.12f;
            float a = rng.nextFloat() * MathUtils.PI2;
            float r = PLATE_R + 8f + rng.nextFloat() * 46f;
            fx.ambient(cx() + MathUtils.cos(a) * r, PLATE_CY + MathUtils.sin(a) * r * 0.7f - 10f,
                    rand(-6f, 6f), rand(12f, 34f), rand(0.6f, 1.3f), 2f, 1f, rand(0.5f, 0.8f), 0.28f,
                    0.75f, true);
        }
    }

    private float rand(float min, float max) {
        return min + rng.nextFloat() * (max - min);
    }

    // =========================================================================
    // Rendering
    // =========================================================================

    private void renderFrame() {
        float cx = cx();
        ScreenUtils.clear(0.030f, 0.026f, 0.045f, 1f);
        cam.position.set(viewWidth * 0.5f, VIEW_H * 0.5f, 0f);
        cam.update();
        batch.setProjectionMatrix(cam.combined);
        batch.begin();

        // --- forge warmth backdrop
        float pulse = 0.5f + 0.5f * MathUtils.sin(wallTime * 2.1f);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        batch.setColor(1f, 0.5f, 0.24f, 0.15f + 0.035f * pulse);
        batch.draw(game.art.glow, cx - 230f, PLATE_CY - 230f, 460f, 460f);
        batch.setColor(1f, 0.62f, 0.3f, 0.16f + 0.04f * pulse);
        batch.draw(game.art.glow, cx - 120f, PLATE_CY - 120f, 240f, 240f);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        batch.setColor(1f, 1f, 1f, 0.6f);
        batch.draw(game.art.vignette, cx - viewWidth * 0.5f, 0f, viewWidth, VIEW_H);
        batch.setColor(Color.WHITE);

        // --- plate
        Draw.filledCircle(batch, game.art.white, cx, PLATE_CY, PLATE_R + 4f, tmp.set(0.05f, 0.04f, 0.07f, 0.85f));
        Draw.filledCircle(batch, game.art.white, cx, PLATE_CY, PLATE_R, tmp.set(0.145f, 0.13f, 0.175f, 1f));
        Draw.pixelCircle(batch, game.art.white, cx, PLATE_CY, PLATE_R, 3, tmp.set(0.34f, 0.29f, 0.35f, 1f));
        Draw.filledCircle(batch, game.art.white, cx, PLATE_CY, PLATE_R - 10f, tmp.set(0.175f, 0.155f, 0.205f, 1f));
        Draw.pixelCircle(batch, game.art.white, cx, PLATE_CY, PLATE_R - 12f, 1, tmp.set(0.45f, 0.33f, 0.24f, 0.9f));
        Draw.pixelCircle(batch, game.art.white, cx, PLATE_CY, PLATE_R - 22f, 1, tmp.set(0.30f, 0.24f, 0.26f, 0.9f));
        // engraved cardinal marks on the rim
        for (int k = 0; k < 4; k++) {
            float a = k * MathUtils.PI * 0.5f + MathUtils.PI * 0.25f;
            int mx = Math.round(cx + MathUtils.cos(a) * (PLATE_R - 6f));
            int my = Math.round(PLATE_CY + MathUtils.sin(a) * (PLATE_R - 6f));
            Draw.rect(batch, game.art.white, mx - 1, my, 3f, 1f, tmp.set(0.75f, 0.55f, 0.32f, 0.85f));
            Draw.rect(batch, game.art.white, mx, my - 1, 1f, 3f, tmp.set(0.75f, 0.55f, 0.32f, 0.85f));
        }
        if (state == STATE_DRAWING) {
            float hot = 0.25f + 0.25f * MathUtils.sin(wallTime * 7f);
            Draw.pixelCircle(batch, game.art.white, cx, PLATE_CY, PLATE_R - 12f, 2, tmp.set(1f, 0.62f, 0.3f, hot));
        }

        SigilForms.Form f = form();
        boolean forged = game.run.hasSigilForm(f.id);

        // --- sample ghost (soft, contour-free) or the cooled forged glyph
        if (forged) {
            SigilData sd = sigilOf(f.id);
            if (sd != null) {
                Color gc = GRADE_COL[sd.grade()];
                drawGlyph(batch, sd.glyph, gx0(cx), gy0(), GLYPH_SIZE, gc, tmpColor(sd.grade()));
            }
        } else {
            float g = state == STATE_DRAWING ? 0.55f : 1f;
            float breathe = 0.5f + 0.5f * MathUtils.sin(wallTime * 2.4f);
            drawRefPolyline(batch, f.glyph, cx, 10, tmp.set(1f, 0.76f, 0.42f, (0.085f + 0.035f * breathe) * g));
            drawRefPolyline(batch, f.glyph, cx, 4, tmp.set(1f, 0.84f, 0.58f, (0.18f + 0.07f * breathe) * g));
            // end gem marker
            float ex = toLogicalX(f.glyph[f.glyph.length - 1][0], cx);
            float ey = toLogicalY(f.glyph[f.glyph.length - 1][1]);
            Draw.pixelCircle(batch, game.art.white, ex, ey, 4.5f, 1, tmp.set(0.84f, 0.8f, 1f, 0.85f));
            Draw.rect(batch, game.art.white, Math.round(ex), Math.round(ey), 1f, 1f, tmp.set(0.95f, 0.92f, 1f, 0.9f));
            // start spark
            float sx = toLogicalX(f.glyph[0][0], cx);
            float sy = toLogicalY(f.glyph[0][1]);
            float sp = 0.5f + 0.5f * MathUtils.sin(wallTime * 5f);
            float baseA = state == STATE_DRAWING ? 0.4f : 1f;
            if (state != STATE_DRAWING) {
                batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
                batch.setColor(1f, 0.72f, 0.36f, (0.3f + 0.2f * sp + (nearStart ? 0.2f : 0f)) * baseA);
                batch.draw(game.art.glow, sx - 22f, sy - 22f, 44f, 44f);
                batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
                Draw.pixelCircle(batch, game.art.white, sx, sy, 8.5f + sp * 2.4f + (nearStart ? 1.6f : 0f), 2,
                        tmp.set(1f, 0.86f, 0.52f, 0.95f));
            }
            Draw.filledCircle(batch, game.art.white, sx, sy, 3.2f, tmp.set(1f, 0.95f, 0.82f, 1f));
            // guidance mote running along the sample (idle only)
            if (state == STATE_IDLE) {
                float[] flat = SigilEvaluator.flatten(f.glyph);
                float t = (wallTime * 0.42f) % 1f;
                float[] pt = pointOnPolyline(flat, t);
                float mx = toLogicalX(pt[0], cx);
                float my = toLogicalY(pt[1]);
                batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
                batch.setColor(1f, 0.8f, 0.45f, 0.5f);
                batch.draw(game.art.glow, mx - 11f, my - 11f, 22f, 22f);
                batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
                Draw.filledCircle(batch, game.art.white, mx, my, 2.2f, tmp.set(1f, 0.96f, 0.84f, 0.95f));
            }
        }

        // --- the player's stroke while drawing (hot metal)
        if (state == STATE_DRAWING && points.size() > 1) {
            drawStroke(batch, points, 6, tmp.set(0.05f, 0.035f, 0.06f, 0.78f));
            drawStroke(batch, points, 4, tmp.set(1f, 0.72f, 0.38f, 1f));
            drawStroke(batch, points, 1, tmp.set(1f, 0.95f, 0.82f, 0.96f));
            float[] head = points.get(points.size() - 1);
            Draw.filledCircle(batch, game.art.white, head[0], head[1], 3.6f, tmp.set(1f, 0.96f, 0.84f, 1f));
        }

        // --- particles (unlit overlay, below UI panels)
        fx.drawNormal(batch);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        fx.drawAdditive(batch);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);

        // --- header
        ctext(batch, game.fonts.title, game.loc.t("forge.title"), cx, 338f, tmp.set(1f, 0.86f, 0.56f, 1f), true);
        String sub = game.loc.t("sigil.form." + f.id) + "  ·  " + game.loc.f("forge.difficulty", f.difficulty);
        ctext(batch, game.fonts.small, sub, cx, 311f, tmp.set(0.82f, 0.78f, 0.88f, 0.9f), true);

        // back button
        drawButton(batch, BACK_X, BACK_Y, BACK_W, BACK_H, "< " + game.loc.t("forge.back"), hoverBack, false);

        if (state != STATE_REVEAL) {
            // --- form cards
            ctext(batch, game.fonts.small, game.loc.t("forge.forms"), CARD_X + CARD_W * 0.5f, 301f,
                    tmp.set(0.82f, 0.76f, 0.62f, 0.9f), false);
            SigilForms.Form[] all = SigilForms.all();
            for (int i = 0; i < all.length; i++) {
                drawFormCard(batch, i, all[i]);
            }
            // --- forged collection panel
            drawCollection(batch, cx);
            // --- hint line
            String hint;
            if (forged) hint = game.loc.t("forge.hintForged");
            else if (allForged()) hint = game.loc.t("forge.hintDone");
            else if (state == STATE_DRAWING) hint = "";
            else hint = game.loc.t("forge.hint");
            if (!hint.isEmpty()) {
                ctext(batch, game.fonts.small, hint, cx, 18f, tmp.set(0.86f, 0.82f, 0.76f, state == STATE_DRAWING ? 0.0f : 0.86f), true);
            }
        } else {
            // --- reveal modal
            Draw.rect(batch, game.art.white, 0f, 0f, viewWidth, VIEW_H, tmp.set(0.02f, 0.016f, 0.03f, 0.55f));
            drawReveal(batch, cx);
        }

        drawCursor(batch);
        batch.end();
    }

    private boolean allForged() {
        for (SigilForms.Form f : SigilForms.all()) if (!game.run.hasSigilForm(f.id)) return false;
        return true;
    }

    private SigilData sigilOf(String formId) {
        for (SigilData s : game.run.sigils) if (formId.equals(s.formId)) return s;
        return null;
    }

    private void drawButton(SpriteBatch batch, float x, float y, float w, float h, String label, boolean hover, boolean primary) {
        float a = hover ? 1f : 0.86f;
        Draw.rect(batch, game.art.white, x, y, w, h, tmp.set(0.09f, 0.075f, 0.115f, 0.94f * a));
        Draw.frame(batch, game.art.white, x, y, w, h, 1f,
                primary ? tmp.set(1f, 0.84f, 0.5f, hover ? 0.95f : 0.7f) : tmp.set(0.8f, 0.72f, 0.62f, hover ? 0.8f : 0.45f));
        ctext(batch, game.fonts.small, label, x + w * 0.5f, y + h - 7f,
                primary ? tmp.set(1f, 0.93f, 0.78f, 1f) : tmp.set(0.9f, 0.86f, 0.8f, 0.95f), false);
    }

    private void drawFormCard(SpriteBatch batch, int index, SigilForms.Form f) {
        float x = CARD_X;
        float y = CARD_Y0 - index * CARD_STEP;
        boolean sel = index == selected;
        boolean forged = game.run.hasSigilForm(f.id);
        boolean hov = hoverForm == index;
        Color border;
        if (sel) border = tmp.set(1f, 0.82f, 0.46f, 0.95f);
        else if (hov) border = tmp.set(0.9f, 0.78f, 0.6f, 0.65f);
        else border = tmp.set(0.55f, 0.5f, 0.58f, 0.35f);
        Draw.rect(batch, game.art.white, x, y, CARD_W, CARD_H, tmp.set(0.075f, 0.062f, 0.098f, sel ? 0.96f : 0.84f));
        if (sel) Draw.rect(batch, game.art.white, x + 1f, y + CARD_H - 3f, CARD_W - 2f, 1f, tmp.set(1f, 0.86f, 0.56f, 0.16f));
        Draw.frame(batch, game.art.white, x, y, CARD_W, CARD_H, sel ? 2f : 1f, border);

        // mini glyph preview
        float bx = x + 8f, by = y + 9f, bs = 40f;
        Draw.rect(batch, game.art.white, bx, by, bs, bs, tmp.set(0.04f, 0.035f, 0.06f, 0.9f));
        SigilData sd = sigilOf(f.id);
        if (forged && sd != null) {
            drawGlyph(batch, sd.glyph, bx + 5f, by + 5f, bs - 10f, GRADE_COL[sd.grade()], tmpColor(sd.grade()));
        } else {
            float gs = bs - 10f;
            float ox = bx + 5f, oy = by + 5f;
            float[][] gl = f.glyph;
            for (int i = 1; i < gl.length; i++) {
                Draw.pixelLine(batch, game.art.white, ox + gl[i - 1][0] * gs, oy + gl[i - 1][1] * gs,
                        ox + gl[i][0] * gs, oy + gl[i][1] * gs, 2, tmp.set(1f, 0.82f, 0.55f, sel ? 0.95f : 0.7f));
            }
        }
        // text
        text(batch, game.fonts.body, game.loc.t("sigil.form." + f.id), x + 56f, y + CARD_H - 16f,
                forged ? tmp.set(0.8f, 0.76f, 0.72f, 0.95f) : tmp.set(1f, 0.93f, 0.82f, 1f), false);
        // difficulty diamonds
        for (int d = 0; d < 3; d++) {
            boolean on = d < f.difficulty;
            Draw.rect(batch, game.art.white, x + 57f + d * 8f, y + 22f, 5f, 5f,
                    on ? tmp.set(1f, 0.78f, 0.42f, 0.95f) : tmp.set(0.35f, 0.32f, 0.4f, 0.9f));
        }
        if (forged && sd != null) {
            text(batch, game.fonts.tiny, game.loc.t("forge.grade." + sd.grade()), x + 86f, y + 29f,
                    tmp.set(GRADE_COL[sd.grade()].r, GRADE_COL[sd.grade()].g, GRADE_COL[sd.grade()].b, 0.95f), false);
            text(batch, game.fonts.tiny, game.loc.t("forge.done"), x + 57f, y + 11f, tmp.set(0.7f, 0.66f, 0.62f, 0.85f), false);
        } else {
            text(batch, game.fonts.tiny, game.loc.t("sigil.form." + f.id + ".desc"), x + 57f, y + 11f,
                    tmp.set(0.7f, 0.67f, 0.74f, 0.8f), false);
        }
        batch.setColor(Color.WHITE);
    }

    private Color tmpColor(int grade) {
        Color c = GRADE_COL[grade];
        return tmp2.set(Math.min(1f, c.r + 0.2f), Math.min(1f, c.g + 0.2f), Math.min(1f, c.b + 0.2f), 0.95f);
    }

    private void drawCollection(SpriteBatch batch, float cx) {
        float x0 = viewWidth - (PANEL_W + 14f);
        Draw.rect(batch, game.art.white, x0, PANEL_Y0, PANEL_W, PANEL_H, tmp.set(0.06f, 0.052f, 0.082f, 0.86f));
        Draw.frame(batch, game.art.white, x0, PANEL_Y0, PANEL_W, PANEL_H, 1f, tmp.set(0.6f, 0.5f, 0.42f, 0.4f));
        ctext(batch, game.fonts.small, game.loc.t("forge.collection"), x0 + PANEL_W * 0.5f, PANEL_Y0 + PANEL_H - 16f,
                tmp.set(0.88f, 0.78f, 0.58f, 0.95f), false);
        if (game.run.sigils.isEmpty()) {
            ctext(batch, game.fonts.small, game.loc.t("forge.empty"), x0 + PANEL_W * 0.5f, PANEL_Y0 + PANEL_H - 60f,
                    tmp.set(0.62f, 0.58f, 0.64f, 0.8f), false);
            return;
        }
        float top = PANEL_Y0 + PANEL_H - 28f;
        int shown = 0;
        for (int i = game.run.sigils.size() - 1; i >= 0 && shown < 3; i--, shown++) {
            SigilData s = game.run.sigils.get(i);
            float ey = top - shown * ENTRY_H;
            float ex = x0 + 6f, ew = PANEL_W - 12f, eh = ENTRY_H - 4f;
            Draw.rect(batch, game.art.white, ex, ey - eh, ew, eh, tmp.set(0.10f, 0.085f, 0.125f, 0.9f));
            Draw.frame(batch, game.art.white, ex, ey - eh, ew, eh, 1f,
                    tmp.set(GRADE_COL[s.grade()].r, GRADE_COL[s.grade()].g, GRADE_COL[s.grade()].b, 0.4f));
            // mini glyph
            float gs = 28f;
            float gx = ex + 6f, gy = ey - 10f - gs;
            Draw.rect(batch, game.art.white, gx - 2f, gy - 2f, gs + 4f, gs + 4f, tmp.set(0.04f, 0.035f, 0.06f, 0.9f));
            drawGlyph(batch, s.glyph, gx, gy, gs, GRADE_COL[s.grade()], tmpColor(s.grade()));
            // texts: name (wraps up to 2 lines), grade · score, then up to 5 stat lines
            float tx = ex + 6f + gs + 8f;
            float tw = ew - 6f - gs - 14f;
            wrapList(game.fonts.tiny, locEpithet(s) + " " + game.loc.t("sigil.form." + s.formId()), tw);
            int lines = Math.min(2, Math.max(1, wrapTmp.size()));
            float ny = ey - 11f;
            for (int li = 0; li < lines; li++) {
                text(batch, game.fonts.tiny, wrapTmp.get(li), tx, ny, tmp.set(0.96f, 0.9f, 0.8f, 1f), false);
                ny -= 10f;
            }
            text(batch, game.fonts.tiny, game.loc.t("forge.grade." + s.grade()) + " · " + s.score, tx, ny,
                    tmp.set(GRADE_COL[s.grade()].r, GRADE_COL[s.grade()].g, GRADE_COL[s.grade()].b, 0.95f), false);
            float sy = ny - 10f;
            for (int k = 0; k < SigilForms.STAT_COUNT; k++) {
                int v = s.stat(k);
                if (v == 0) continue;
                text(batch, game.fonts.tiny, statLine(k, v), tx, sy, statColor(k, v), false);
                sy -= 9.5f;
            }
        }
        batch.setColor(Color.WHITE);
    }

    private void wrapList(BitmapFont font, String text, float maxW) {
        wrapTmp.clear();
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
                wrapTmp.add(cur.toString());
                cur.setLength(0);
                cur.append(w);
            }
        }
        if (cur.length() > 0) wrapTmp.add(cur.toString());
    }

    private String locEpithet(SigilData s) {
        return game.loc.t("sigil.epithet." + s.epithetId());
    }

    /** Display value: for mana cost a positive stat means a cheaper spell, shown with a minus. */
    private String statLine(int idx, int value) {
        int disp = idx == SigilForms.STAT_MANA ? -value : value;
        String sign = disp >= 0 ? "+" : "-";
        return sign + Math.abs(disp) + "% " + game.loc.t("stat." + SigilForms.STAT_IDS[idx]);
    }

    private Color statColor(int idx, int value) {
        // a positive stat value is always a benefit (for mana cost it means a cheaper spell)
        if (value < 0) return tmp.set(0.96f, 0.52f, 0.44f, 1f);
        return tmp.set(0.82f, 0.93f, 0.62f, 1f);
    }

    private void drawReveal(SpriteBatch batch, float cx) {
        SigilData s = reveal;
        if (s == null) return;
        float w = 340f, h = 232f;
        float x0 = cx - w * 0.5f, y0 = 62f;
        boolean cracked = s.grade() == 0;
        Color gc = GRADE_COL[Math.max(0, Math.min(4, s.grade()))];
        Draw.rect(batch, game.art.white, x0, y0, w, h, tmp.set(0.065f, 0.052f, 0.085f, 0.97f));
        Draw.frame(batch, game.art.white, x0, y0, w, h, 2f,
                tmp.set(gc.r, gc.g, gc.b, 0.85f));
        Draw.frame(batch, game.art.white, x0 + 3f, y0 + 3f, w - 6f, h - 6f, 1f, tmp.set(gc.r, gc.g, gc.b, 0.22f));
        // title
        ctext(batch, game.fonts.title, game.loc.t(cracked ? "forge.crackedTitle" : "forge.forgedTitle"), cx, y0 + h - 14f,
                tmp.set(gc.r, gc.g, gc.b, 1f), true);
        Draw.rect(batch, game.art.white, x0 + 16f, y0 + h - 40f, w - 32f, 1f, tmp.set(gc.r, gc.g, gc.b, 0.28f));

        // glyph plaque
        float gx = x0 + 16f, gy = y0 + 92f, gs = 82f;
        Draw.rect(batch, game.art.white, gx, gy, gs, gs, tmp.set(0.035f, 0.03f, 0.052f, 0.95f));
        Draw.frame(batch, game.art.white, gx, gy, gs, gs, 1f, tmp.set(gc.r, gc.g, gc.b, 0.55f));
        drawGlyph(batch, s.glyph, gx + 9f, gy + 9f, gs - 18f, gc, tmpColor(s.grade()));

        // name + grade/score
        float tx = x0 + 112f;
        text(batch, game.fonts.body, locEpithet(s) + " " + game.loc.t("sigil.form." + s.formId()), tx, y0 + h - 52f,
                tmp.set(1f, 0.94f, 0.82f, 1f), true);
        String sub = game.loc.t("forge.grade." + s.grade()) + "  ·  " + s.score + (revealResult != null ? " / 100" : "");
        text(batch, game.fonts.small, sub, tx, y0 + h - 70f, tmp.set(gc.r, gc.g, gc.b, 1f), false);

        // stat lines
        float sy = y0 + h - 92f;
        for (int k = 0; k < SigilForms.STAT_COUNT; k++) {
            int v = s.stat(k);
            if (v == 0) continue;
            String line = statLine(k, v);
            text(batch, game.fonts.small, line, tx, sy, statColor(k, v), true);
            sy -= 19f;
        }

        // take button
        float bw = 116f, bh = 26f, bx = cx - bw * 0.5f, by = y0 + 10f;
        drawButton(batch, bx, by, bw, bh, game.loc.t("forge.take"), hoverTake, true);
        ctext(batch, game.fonts.small, game.loc.t("forge.takeHint"), cx, 44f, tmp.set(0.84f, 0.8f, 0.74f, 0.85f), true);
    }

    // ---- glyph drawing helpers ----------------------------------------------------

    private void drawRefPolyline(SpriteBatch batch, float[][] glyph, float cx, int thickness, Color color) {
        for (int i = 1; i < glyph.length; i++) {
            Draw.pixelLine(batch, game.art.white, toLogicalX(glyph[i - 1][0], cx), toLogicalY(glyph[i - 1][1]),
                    toLogicalX(glyph[i][0], cx), toLogicalY(glyph[i][1]), thickness, color);
        }
    }

    /** Draws a normalized stroke inside the box (ox, oy, size) with dark underlay, grade mid and bright core. */
    private void drawGlyph(SpriteBatch batch, float[] flat, float ox, float oy, float size, Color mid, Color core) {
        if (flat == null || flat.length < 4) return;
        int n = flat.length / 2;
        for (int i = 1; i < n; i++) {
            Draw.pixelLine(batch, game.art.white, ox + flat[(i - 1) * 2] * size, oy + flat[(i - 1) * 2 + 1] * size,
                    ox + flat[i * 2] * size, oy + flat[i * 2 + 1] * size, 4, tmp.set(0.045f, 0.032f, 0.055f, 0.85f));
        }
        for (int i = 1; i < n; i++) {
            Draw.pixelLine(batch, game.art.white, ox + flat[(i - 1) * 2] * size, oy + flat[(i - 1) * 2 + 1] * size,
                    ox + flat[i * 2] * size, oy + flat[i * 2 + 1] * size, 2, mid);
        }
        for (int i = 1; i < n; i++) {
            Draw.pixelLine(batch, game.art.white, ox + flat[(i - 1) * 2] * size, oy + flat[(i - 1) * 2 + 1] * size,
                    ox + flat[i * 2] * size, oy + flat[i * 2 + 1] * size, 1, core);
        }
    }

    private void drawStroke(SpriteBatch batch, ArrayList<float[]> pts, int thickness, Color color) {
        for (int i = 1; i < pts.size(); i++) {
            float[] a = pts.get(i - 1), b = pts.get(i);
            Draw.pixelLine(batch, game.art.white, a[0], a[1], b[0], b[1], thickness, color);
        }
    }

    /** Point at arc-length fraction t (0..1) along a flattened polyline. */
    private static float[] pointOnPolyline(float[] flat, float t) {
        int n = flat.length / 2;
        if (n == 0) return new float[]{0.5f, 0.5f};
        float total = SigilEvaluator.polylineLength(flat);
        float target = MathUtils.clamp(t, 0f, 1f) * total;
        float acc = 0f;
        for (int i = 1; i < n; i++) {
            float dx = flat[i * 2] - flat[(i - 1) * 2];
            float dy = flat[i * 2 + 1] - flat[(i - 1) * 2 + 1];
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (acc + len >= target || i == n - 1) {
                float u = len <= 1e-6f ? 0f : MathUtils.clamp((target - acc) / len, 0f, 1f);
                return new float[]{flat[(i - 1) * 2] + dx * u, flat[(i - 1) * 2 + 1] + dy * u};
            }
            acc += len;
        }
        return new float[]{flat[flat.length - 2], flat[flat.length - 1]};
    }

    // ---- text helpers ---------------------------------------------------------------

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

    // ---- custom pixel cursor (same arrow as the town / interiors) --------------------

    private static final String[] CURSOR_ROWS = {
            "#...........",
            "##..........",
            "#w#.........",
            "#wo#........",
            "#woo#.......",
            "#wooo#......",
            "#woooo#.....",
            "#wooooo#....",
            "#woooooo#...",
            "#wooooooo#..",
            "#wooooo####.",
            "#woo#oo#....",
            "#wo#.#so#...",
            "#b#..#so#...",
            "##....#so#..",
            "#......#s#..",
            ".......##..."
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

    private void drawCursor(SpriteBatch batch) {
        int tx = Math.round(mouseX);
        int ty = Math.round(mouseY);
        boolean active = hoverBack || hoverForm >= 0 || (state == STATE_IDLE && nearStart) || state == STATE_REVEAL;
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
                Draw.rect(batch, game.art.white, tx + col, ty - row, 1f, 1f, c);
            }
        }
        Draw.rect(batch, game.art.white, tx + 2, ty - 3, 1f, 1f, hi);
        if (active) {
            int sx = tx + 14, sy = ty - 1;
            Color dark = tmp.set(0.05f, 0.035f, 0.06f, 0.85f);
            Draw.rect(batch, game.art.white, sx, sy + 2, 1f, 1f, dark);
            Draw.rect(batch, game.art.white, sx - 1, sy + 1, 3f, 1f, dark);
            Draw.rect(batch, game.art.white, sx - 2, sy, 5f, 1f, dark);
            Draw.rect(batch, game.art.white, sx - 1, sy - 1, 3f, 1f, dark);
            Draw.rect(batch, game.art.white, sx, sy - 2, 1f, 1f, dark);
            Color gold = tmp.set(1f, 0.82f, 0.46f, 1f);
            Draw.rect(batch, game.art.white, sx, sy + 1, 1f, 1f, gold);
            Draw.rect(batch, game.art.white, sx - 1, sy, 3f, 1f, gold);
            Draw.rect(batch, game.art.white, sx, sy - 1, 1f, 1f, gold);
            Draw.rect(batch, game.art.white, sx, sy, 1f, 1f, tmp.set(1f, 0.97f, 0.84f, 1f));
        }
        batch.setColor(Color.WHITE);
    }

    // =========================================================================
    // Window / cursor / screenshot helpers
    // =========================================================================

    private void toggleFullscreen() {
        Graphics g = Gdx.graphics;
        if (g.isFullscreen()) {
            g.setWindowedMode(windowedWidth, windowedHeight);
        } else {
            Graphics.DisplayMode mode = g.getDisplayMode();
            int[] size = bestCleanWindowedSize(mode);
            windowedWidth = size[0];
            windowedHeight = size[1];
            g.setFullscreenMode(mode);
        }
        // the chosen mode is remembered for the next launch (settings.json), like in the main menu
        game.rememberFullscreen(g.isFullscreen());
    }

    private void ensureCleanWindowedSize() {
        if (options.windowWidth != 1280 || options.windowHeight != 720) return;
        Graphics.DisplayMode mode = Gdx.graphics.getDisplayMode();
        int k = windowedWidth / VIEW_W;
        boolean clean = k >= 1 && windowedWidth == VIEW_W * k && windowedHeight == VIEW_H * k
                && windowedWidth <= mode.width - 28 && windowedHeight <= mode.height - 80;
        if (clean) return;
        int[] size = bestCleanWindowedSize(mode);
        windowedWidth = size[0];
        windowedHeight = size[1];
    }

    private int[] bestCleanWindowedSize(Graphics.DisplayMode mode) {
        for (int k = 4; k >= 1; k--) {
            int w = VIEW_W * k;
            int h = VIEW_H * k;
            if (w <= mode.width - 28 && h <= mode.height - 80) return new int[]{w, h};
        }
        return new int[]{VIEW_W, VIEW_H};
    }

    private void hideSystemCursor() {
        try {
            Gdx.graphics.setSystemCursor(Cursor.SystemCursor.None);
            cursorHidden = true;
        } catch (Exception e) {
            cursorHidden = false;
        }
    }

    private void restoreCursor() {
        if (!cursorHidden) return;
        try {
            Gdx.graphics.setSystemCursor(Cursor.SystemCursor.Arrow);
        } catch (Exception ignored) {
        }
        cursorHidden = false;
    }

    private void handleScreenshot() {
        if (options.screenshot == null || shotTaken || wallTime < options.screenshotAfter) return;
        shotTaken = true;
        try {
            int w = Gdx.graphics.getBackBufferWidth();
            int h = Gdx.graphics.getBackBufferHeight();
            byte[] pixels = ScreenUtils.getFrameBufferPixels(0, 0, w, h, true);
            Pixmap pm = new Pixmap(w, h, Pixmap.Format.RGBA8888);
            BufferUtils.copy(pixels, 0, pm.getPixels(), pixels.length);
            PixmapIO.writePNG(Gdx.files.absolute(options.screenshot), pm);
            pm.dispose();
            Gdx.app.log("LearnMagic", "Screenshot saved: " + options.screenshot + " (" + w + "x" + h + ")");
        } catch (Exception e) {
            Gdx.app.error("LearnMagic", "Screenshot failed", e);
        }
        if (options.exitAfterShot) {
            Gdx.app.exit();
        }
    }

    @Override
    public void hide() {
        restoreCursor();
    }

    @Override
    public void dispose() {
        restoreCursor();
        batch.dispose();
    }
}
