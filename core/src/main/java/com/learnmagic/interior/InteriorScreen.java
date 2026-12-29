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
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.ScreenUtils;
import com.learnmagic.core.LaunchOptions;
import com.learnmagic.core.LearnMagicGame;
import com.learnmagic.core.MainMenuScreen;
import com.learnmagic.core.RunState;
import com.learnmagic.data.ElementDef;
import com.learnmagic.data.SpellDef;
import com.learnmagic.data.SpellStage;
import com.learnmagic.gameplay.Items;
import com.learnmagic.gameplay.Loadout;
import com.learnmagic.gameplay.PlayerMods;
import com.learnmagic.engine.Light2D;
import com.learnmagic.engine.SceneRenderer;
import com.learnmagic.gfx.Colors;
import com.learnmagic.gfx.PixelText;
import com.learnmagic.gfx.Draw;
import com.learnmagic.gfx.HeroLook;
import com.learnmagic.gfx.Fx;
import com.learnmagic.gfx.PixelViewport;
import com.learnmagic.sandbox.Hud;
import com.learnmagic.sandbox.Player;
import com.learnmagic.sandbox.SandboxScreen;
import com.learnmagic.town.BookOverlay;
import com.learnmagic.town.DialogueBox;
import com.learnmagic.town.JournalOverlay;
import com.learnmagic.town.ShopScreen;
import com.learnmagic.town.TownScreen;
import com.learnmagic.tree.TreeScreen;

import java.util.ArrayList;
import java.util.Random;

/**
 * Hearthglen interior scene: one cozy room built on the engine (tiles, colliders,
 * lighting with shadows, y-sorted furniture). Reuses the town's proximity
 * interaction language: thin outline + big golden spark for everything in
 * reach, bold brackets + tooltip with the action for the hovered target; the
 * front door leads back to the town street in front of the matching building.
 */
public final class InteriorScreen extends ScreenAdapter {
    private static final int VIEW_W = 640;
    private static final int VIEW_H = 360;

    private static final int K_PROP = 0;
    private static final int K_NPC = 1;
    private static final int K_PLAYER = 2;

    private static final class Item {
        int kind;
        float sortY;
        InteriorMap.Prop prop;
        InteriorMap.Npc npc;
    }

    private final LearnMagicGame game;
    private final LaunchOptions options;
    private final InteriorMap map;
    private final Player player = new Player();
    private final Fx fx;
    private final Hud hud;
    private final OrthographicCamera worldCam = new OrthographicCamera(VIEW_W, VIEW_H);
    private final OrthographicCamera hudCam = new OrthographicCamera(VIEW_W, VIEW_H);
    private final PixelViewport viewport;
    private final SpriteBatch batch;
    private final SceneRenderer sceneRenderer;
    private final Color clearColor = new Color(0.03f, 0.026f, 0.045f, 1f);
    private final GlyphLayout layout = new GlyphLayout();
    private final Color tmp = new Color();
    private final Color tmp2 = new Color();
    private final Random rng = new Random(0x1A7E);
    private final Array<Item> items = new Array<>();
    private final Array<Item> itemPool = new Array<>();

    private float viewWidth = VIEW_W;
    private float camX;
    private float camY;
    private float wallTime;
    private float exitCooldown = 0.8f;
    private float dustTimer = 0.2f;
    private float fxTimer = 0.4f;
    private boolean paused;
    private boolean shotTaken;
    private int windowedWidth = 1280;
    private int windowedHeight = 720;
    private boolean cursorHidden;

    private final DialogueBox dialogue = new DialogueBox();
    private final JournalOverlay journal = new JournalOverlay();
    private final BookOverlay book = new BookOverlay();
    private boolean journalOpen;
    private String noticeTextOverride;
    private final ArrayList<String> noticeLines = new ArrayList<>();

    // --- training dummy practice (training hall only) -------------------------------------
    private static final float DUMMY_X = 204f, DUMMY_Y = 190f, DUMMY_HIT_R = 15f;
    // the school rune circle (floor decal 104x64 at 300,104): the in-world entrance to the Core Tree
    private PlayerMods trainMods = new PlayerMods();
    private static final class Bolt {
        float x, y, vx, vy, life, dmg, expDmg;
        boolean charged;
        TextureRegion region;
        float scale;
        /** Element colour of the spell that fired the bolt (trail, impact, blast). */
        float r = 1f, g = 0.62f, b = 0.24f;
    }
    private boolean training;
    private int trainSpell;
    private float trainMana = 100f, trainMaxMana = 100f;
    private float trainCooldown;
    private boolean trainCharging;
    private float trainCharge;
    private int trainChargeSpell;
    private float trainStart, trainTotal, trainLast, trainFlash;
    private final ArrayList<float[]> trainHits = new ArrayList<>();
    private final ArrayList<Bolt> bolts = new ArrayList<>();
    private boolean prevRmb;
    private float trainDemoQuick = 0.45f, trainDemoCharge = 1.3f;
    // Weapon Tree "Сдвоенный взрыв": a delayed second blast on the dummy
    private boolean trainSecond;
    private float trainSecondTimer, trainSecondX, trainSecondY, trainSecondHit, trainSecondRadius;
    private float trainSecondR = 1f, trainSecondG = 0.62f, trainSecondB = 0.24f;
    private int trainVolleySide = 1;

    private boolean devDialogOpened;
    private boolean devDialogChosen;
    private float devDialogTime;
    private String noticeSpeakerKey;
    private String noticeTextKey;
    private float noticeTimer;

    private InteriorMap.Prop hoverProp;
    private InteriorMap.Npc hoverNpc;
    private boolean hoverExit;
    private float mouseLogicalX;
    private float mouseLogicalY;
    private float mouseWorldX;
    private float mouseWorldY;
    private boolean prevLmb;
    private float forcedMouseX = Float.NaN;
    private float forcedMouseY = Float.NaN;
    private int devClickIdx;
    private boolean scriptedClickFrame;

    /**
     * Dev harness: fires the scripted clicks (--clicks) that are due, moving the forced
     * cursor to each click position. Returns true on the frame a click should be handled.
     */
    private boolean devClick(float time) {
        if (options.devClickTimes == null) return false;
        boolean fired = false;
        while (devClickIdx < options.devClickTimes.length && time >= options.devClickTimes[devClickIdx]) {
            forcedMouseX = options.devClickX[devClickIdx];
            forcedMouseY = options.devClickY[devClickIdx];
            devClickIdx++;
            fired = true;
        }
        if (fired) updateMouseCoords();
        return fired;
    }

    public InteriorScreen(LearnMagicGame game, LaunchOptions options, String id) {
        this(game, options, id, Float.NaN, Float.NaN);
    }

    /** Opens the room with the hero at an explicit spot (e.g. right where he stood at the forge plate). */
    public InteriorScreen(LearnMagicGame game, LaunchOptions options, String id, float atX, float atY) {
        this.game = game;
        this.options = options;
        this.map = new InteriorMap(game.art, id);
        game.run.visit(id);
        if (options.devBook && "library".equals(id)) book.openBook(game);
        this.fx = new Fx(game.art, game.fonts);
        this.hud = new Hud(game.art, game.fonts, game.data);
        this.viewport = new PixelViewport(VIEW_H, worldCam);
        this.batch = new SpriteBatch();
        this.sceneRenderer = new SceneRenderer(game.art);

        player.pos.set(map.spawnX, map.spawnY);
        player.radius = 5f;
        player.speed = 82f * PlayerMods.compute(game.run).moveSpeedMul();
        player.facingDir = 3;
        player.animDir = 3;
        player.elementId = game.run.elementId;
        if (!Float.isNaN(atX) && !Float.isNaN(atY)) player.pos.set(atX, atY);
        if (options.spawn != null) {
            String[] xy = options.spawn.split(",");
            if (xy.length == 2) {
                try {
                    player.pos.set(Float.parseFloat(xy[0].trim()), Float.parseFloat(xy[1].trim()));
                } catch (NumberFormatException ignored) {
                }
            }
        }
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
        hudCam.position.set(VIEW_W * 0.5f, VIEW_H * 0.5f, 0f);
        hudCam.update();
        camX = map.width * 0.5f;
        camY = VIEW_H * 0.5f;
        if (options.devJournal) journalOpen = true;
        if (options.openUpdates || options.openPaused) paused = true;
        windowedWidth = options.windowWidth;
        windowedHeight = options.windowHeight;
        ensureCleanWindowedSize();
        // a click that opened this room (e.g. "Back" in the forge screens) is still held on the first frames:
        // start from the real button state so the same press is never read as a new click on the HUD button
        prevLmb = Gdx.input.isButtonPressed(Input.Buttons.LEFT);
        // the training hall is a practice room: entering it starts practice at the dummy right away
        // (Esc or "Закончить" ends practice; leaving and re-entering starts it again)
        if ("training".equals(id) && !options.devJournal && !options.openUpdates && !options.openPaused) {
            startTraining();
        }
    }

    @Override
    public void show() {
        hideSystemCursor();
        viewWidth = viewport.updateToWindow(Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), false);
    }

    @Override
    public void resize(int width, int height) {
        if (width > 0 && height > 0) viewWidth = viewport.updateToWindow(width, height, false);
    }

    @Override
    public void render(float delta) {
        float dt = Math.min(delta, 0.05f);
        wallTime += dt;
        viewWidth = viewport.updateToWindow(Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), false);
        updateMouseCoords();
        if (options.autoClose > 0f && wallTime >= options.autoClose) {
            Gdx.app.exit();
            return;
        }

        boolean lmb = Gdx.input.isButtonPressed(Input.Buttons.LEFT);
        boolean scripted = devClick(wallTime);
        boolean clicked = (lmb && !prevLmb) || scripted;
        scriptedClickFrame = scripted;
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE) && !game.updateOverlay.isOpen()) {
            scriptedClickFrame = false;
            if (training) {
                stopTraining();
            } else if (dialogue.isOpen()) {
                dialogue.close();
            } else if (book.isOpen()) {
                book.close();
            } else if (journalOpen) {
                journalOpen = false;
            } else {
                paused = !paused;
                game.audio.play("ui_switch", 0.5f, paused ? 0.7f : 1.1f);
            }
            prevLmb = lmb;
            clicked = false;
        }
        if (!paused && !journalOpen && !book.isOpen() && !training && !dialogue.isOpen()
                && Gdx.input.isKeyJustPressed(Input.Keys.J)) {
            journalOpen = true;
            game.audio.play("ui_switch", 0.5f, 1.0f);
            prevLmb = lmb;
            clicked = false;
        }
        if (!paused && !journalOpen && !book.isOpen() && !training && !dialogue.isOpen()
                && (Gdx.input.isKeyJustPressed(Input.Keys.F) || Gdx.input.isKeyJustPressed(Input.Keys.T))) {
            prevLmb = lmb;
            openHero(TreeScreen.TAB_SUMMARY, TreeScreen.DESK_NONE);
            return;
        }

        if (book.isOpen()) {
            // reading the Book of Knowledge: only the overlay reacts
            scriptedClickFrame = false;
            if (clicked) {
                int ch = book.chapterAt(mouseLogicalX, mouseLogicalY, viewWidth);
                if (ch >= 0) book.select(game, ch);
                else if (book.isOverClose(mouseLogicalX, mouseLogicalY, viewWidth)
                        || !book.contains(mouseLogicalX, mouseLogicalY, viewWidth)) book.close();
            }
            if (Gdx.input.isKeyJustPressed(Input.Keys.LEFT) || Gdx.input.isKeyJustPressed(Input.Keys.A)) book.step(game, -1);
            if (Gdx.input.isKeyJustPressed(Input.Keys.RIGHT) || Gdx.input.isKeyJustPressed(Input.Keys.D)) book.step(game, 1);
            if (Gdx.input.isKeyJustPressed(Input.Keys.J)) {
                game.audio.play("ui_switch", 0.4f, 0.95f);
                book.close();
            }
            prevLmb = lmb;
        } else if (!paused && !journalOpen) {
            updateDevDialog(dt);
            updatePlayer(dt);
            updateCamera(dt);
            updateMouseCoords();
            if (training) {
                if (updateTraining(dt)) return; // the trees button already switched the screen
            } else {
                if (updateDialog(dt)) return; // opened the shop
                handleDialogueKeys();
                // the notice timer waits for the conversation to end: "Выучено: ..." stays on screen for its full time
                if (!dialogue.isOpen()) updateNotice(dt);
                if (handleMouse()) return; // exit / forge already switched the screen
                if (updateExit(dt)) return; // screen already switched and old screen disposed
            }
            updateAmbient(dt);
            fx.update(dt);
        } else if (paused) {
            scriptedClickFrame = false;
            boolean escOnly = Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE);
            boolean uKey = Gdx.input.isKeyJustPressed(Input.Keys.U);
            boolean escKey = escOnly || uKey;
            if (game.updateOverlay.isOpen()) {
                if (scripted) updateMouseCoords();
                boolean clickedNow = (lmb && !prevLmb) || scripted;
                prevLmb = lmb && !scripted;
                game.updateOverlay.update(dt, mouseLogicalX, mouseLogicalY, lmb, clickedNow, escKey,
                        Gdx.input.isKeyJustPressed(Input.Keys.ENTER) || Gdx.input.isKeyJustPressed(Input.Keys.SPACE),
                        Gdx.input.isKeyJustPressed(Input.Keys.R), viewWidth);
                if (Gdx.input.isKeyJustPressed(Input.Keys.F1)) game.toggleLanguage();
            } else {
                prevLmb = lmb;
                if (uKey) {
                    game.audio.play("ui_switch", 0.5f, 1.05f);
                    game.updateOverlay.open();
                }
                if (Gdx.input.isKeyJustPressed(Input.Keys.F) || Gdx.input.isKeyJustPressed(Input.Keys.T)) {
                    openHero(TreeScreen.TAB_SUMMARY, TreeScreen.DESK_NONE);
                    return;
                }
                if (Gdx.input.isKeyJustPressed(Input.Keys.F1)) game.toggleLanguage();
                if (Gdx.input.isKeyJustPressed(Input.Keys.Q)) {
                    Gdx.app.exit();
                    return;
                }
                if (Gdx.input.isKeyJustPressed(Input.Keys.M)) {
                    // back to the main menu: the room is saved as the last place (demo runs never save)
                    if (!options.demo) {
                        game.run.savedAt = "int_" + map.id;
                        game.run.save();
                    }
                    game.audio.play("ui_switch", 0.5f, 1.0f);
                    game.switchScreen(new MainMenuScreen(game, options));
                    return;
                }
                if (Gdx.input.isKeyJustPressed(Input.Keys.F11)
                        || (Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT) && Gdx.input.isKeyJustPressed(Input.Keys.ENTER))) {
                    toggleFullscreen();
                }
            }
        }

        // lit world -> light + shadow map -> composite
        ScreenUtils.clear(0.022f, 0.018f, 0.032f, 1f);
        sceneRenderer.beginWorld(clearColor);
        batch.setProjectionMatrix(worldCam.combined);
        batch.begin();
        renderWorld(batch);
        batch.end();
        sceneRenderer.endWorld();

        map.lighting.beginFrame();
        Light2D aura = map.lighting.addDynamic(player.pos.x, player.pos.y + 8f, 42f, 1f, 0.84f, 0.62f, 0.2f);
        aura.castShadows = false;
        aura.core = 0.5f;
        map.lighting.addDynamicCircle(player.pos.x, player.pos.y + 8f, 4.6f);
        sceneRenderer.renderLighting(batch, map.lighting, worldCam, wallTime);
        sceneRenderer.composite();

        // unlit overlay: gentle lamp haze, additive particles, text, interaction markers, vignette
        batch.setProjectionMatrix(worldCam.combined);
        batch.begin();
        renderOverlay(batch);
        batch.end();

        hudCam.viewportWidth = viewWidth;
        hudCam.viewportHeight = VIEW_H;
        hudCam.position.set(viewWidth * 0.5f, VIEW_H * 0.5f, 0f);
        hudCam.update();
        batch.setProjectionMatrix(hudCam.combined);
        batch.begin();
        if (!journalOpen) {
            hud.drawOrbsOnly(batch, game.run, game.run.elementId, wallTime, viewWidth);
            if (!book.isOpen()) hud.drawTreeButton(batch, game.loc, game.run, viewWidth, false, treeButtonHover(), wallTime);
        }
        if (book.isOpen()) {
            book.draw(batch, game, game.art.white, viewWidth, mouseLogicalX, mouseLogicalY, wallTime);
        } else if (journalOpen) {
            journal.draw(batch, game, viewWidth);
        } else {
            if (dialogue.isOpen()) {
                dialogue.draw(batch, game, game.art.white, viewWidth, mouseLogicalX, mouseLogicalY, wallTime);
            } else if (noticeTimer > 0f && noticeSpeakerKey != null && !training) {
                drawNotice(batch);
            }
            if (paused && !game.updateOverlay.isOpen()) {
                hud.drawPause(batch, game.loc, viewWidth, true, game.updates != null ? game.updates.availableBadge() : null);
            } else if (!paused && training) drawTrainingPanel(batch);
            else if (!paused && !dialogue.isOpen()) drawTooltip(batch);
        }
        if (game.updateOverlay.isOpen()) {
            game.updateOverlay.draw(batch, game.art.white, viewWidth);
            game.updateOverlay.drawCursor(batch, game.art.white);
        } else {
            if (game.updateOverlay.bannerVisible()) game.updateOverlay.drawBanner(batch, game.art.white, 10f, 320f);
            drawCursor(batch);
        }
        batch.end();

        handleScreenshot();
    }

    // =========================================================================
    // Update
    // =========================================================================

    private void updatePlayer(float dt) {
        boolean up = Gdx.input.isKeyPressed(Input.Keys.W) || Gdx.input.isKeyPressed(Input.Keys.UP);
        boolean down = Gdx.input.isKeyPressed(Input.Keys.S) || Gdx.input.isKeyPressed(Input.Keys.DOWN);
        boolean left = Gdx.input.isKeyPressed(Input.Keys.A) || Gdx.input.isKeyPressed(Input.Keys.LEFT);
        boolean right = Gdx.input.isKeyPressed(Input.Keys.D) || Gdx.input.isKeyPressed(Input.Keys.RIGHT);
        float mx = (right ? 1f : 0f) - (left ? 1f : 0f);
        float my = (up ? 1f : 0f) - (down ? 1f : 0f);
        float len = (float) Math.sqrt(mx * mx + my * my);
        if (len > 1f) {
            mx /= len;
            my /= len;
            len = 1f;
        }
        player.moving = len > 0.05f;
        if (player.moving) {
            player.walkTime += dt;
            player.animDir = dirFrom(mx, my);
            player.facingDir = player.animDir;
            map.colliders.slideMove(player.pos, mx * player.speed * dt, my * player.speed * dt, player.radius);
        } else {
            player.animDir = player.facingDir;
        }
    }

    private static int dirFrom(float x, float y) {
        if (Math.abs(x) >= Math.abs(y)) return x >= 0f ? 2 : 1;
        return y >= 0f ? 3 : 0;
    }

    /** Dev harness: --dlg opens a conversation and --dlgChoose picks a topic (screenshots). */
    private void updateDevDialog(float dt) {
        if (options.devDialog == null) return;
        if (!devDialogOpened) {
            devDialogOpened = true;
            for (InteriorMap.Npc n : map.npcs) {
                if (options.devDialog.equals(n.dialogueId)) {
                    openDialog(n);
                    break;
                }
            }
        }
        if (dialogue.isOpen()) {
            devDialogTime += dt;
            if (options.devDialogChoose >= 0 && !devDialogChosen && devDialogTime > 0.2f) {
                devDialogChosen = true;
                dialogue.choose(game, options.devDialogChoose);
            }
        }
    }

    private void openDialog(InteriorMap.Npc n) {
        dialogue.open(game, n.dialogueId, n.nameKey, n.x, n.y);
        noticeTimer = 0f;
        game.audio.play("ui_switch", 0.5f, 1.05f);
    }

    private static final int[] NUM_KEYS = {Input.Keys.NUM_1, Input.Keys.NUM_2, Input.Keys.NUM_3, Input.Keys.NUM_4, Input.Keys.NUM_5,
            Input.Keys.NUM_6, Input.Keys.NUM_7, Input.Keys.NUM_8, Input.Keys.NUM_9};
    private static final int[] PAD_KEYS = {Input.Keys.NUMPAD_1, Input.Keys.NUMPAD_2, Input.Keys.NUMPAD_3, Input.Keys.NUMPAD_4,
            Input.Keys.NUMPAD_5, Input.Keys.NUMPAD_6, Input.Keys.NUMPAD_7, Input.Keys.NUMPAD_8, Input.Keys.NUMPAD_9};

    private void handleDialogueKeys() {
        if (!dialogue.isOpen()) return;
        if (!dialogue.isChoosing()) {
            if (Gdx.input.isKeyJustPressed(Input.Keys.ENTER) || Gdx.input.isKeyJustPressed(Input.Keys.SPACE)) {
                dialogue.advance(game);
            }
            return;
        }
        for (int k = 0; k < NUM_KEYS.length; k++) {
            if (Gdx.input.isKeyJustPressed(NUM_KEYS[k]) || Gdx.input.isKeyJustPressed(PAD_KEYS[k])) {
                dialogue.choose(game, k);
                break;
            }
        }
    }

    /** Returns true when a dialogue action switched to another screen (the shop). */
    private boolean updateDialog(float dt) {
        dialogue.update(dt, player.pos.x, player.pos.y);
        String[] n = dialogue.pollNotice();
        String literal = dialogue.pollNoticeText();
        if (n != null) {
            noticeSpeakerKey = n[0];
            noticeTextKey = n[1];
            noticeTextOverride = literal;
            noticeTimer = 5.0f;
        }
        String scr = dialogue.pollScreen();
        if (scr != null) {
            dialogue.close();
            if ("shop".equals(scr)) {
                game.run.save();
                game.audio.play("ui_switch", 0.6f, 1.1f);
                game.switchScreen(new ShopScreen(game, options, true, player.pos.x, player.pos.y));
                return true;
            }
            if ("training".equals(scr)) {
                startTraining();
            }
            if ("dark_lands".equals(scr)) {
                // the dark mentor opens the way to the dark clearing: dark orbs drop only there
                game.run.savedAt = "clearing_dark";
                game.run.save();
                game.audio.play("ui_switch", 0.8f, 0.8f);
                game.switchScreen(new SandboxScreen(game, options, true));
                return true;
            }
        }
        return false;
    }

    private void updateNotice(float dt) {
        if (noticeTimer > 0f) {
            noticeTimer -= dt;
            if (noticeTimer <= 0f) {
                noticeTimer = 0f;
                noticeSpeakerKey = null;
                noticeTextKey = null;
                noticeTextOverride = null;
            }
        }
    }

    private void updateMouseCoords() {
        if (!Float.isNaN(forcedMouseX)) {
            mouseLogicalX = forcedMouseX;
            mouseLogicalY = forcedMouseY;
        } else {
            float gw = Math.max(1, Gdx.graphics.getWidth());
            float gh = Math.max(1, Gdx.graphics.getHeight());
            mouseLogicalX = Gdx.input.getX() * viewWidth / gw;
            mouseLogicalY = VIEW_H * (1f - Gdx.input.getY() / gh);
        }
        mouseWorldX = camX + (mouseLogicalX - viewWidth * 0.5f);
        mouseWorldY = camY + (mouseLogicalY - VIEW_H * 0.5f);
    }

    // ---- proximity rules -------------------------------------------------------
    /**
     * Talk range from the hero to an interior NPC. NPCs often stand behind a desk, counter or
     * anvil (the director's desk is 36 px deep together with the hero radius, Marta's counter
     * even deeper), so the circle has to reach across the furniture from the guest side.
     */
    private boolean nearNpc(InteriorMap.Npc n) {
        return map.dist(player.pos.x, player.pos.y, n.x, n.y) <= 60f;
    }

    private boolean nearProp(InteriorMap.Prop p) {
        return map.dist(player.pos.x, player.pos.y, p.x, p.y + 8f) <= 46f;
    }

    private boolean nearExit() {
        return map.doorTrigger.contains(player.pos.x, player.pos.y)
                || map.dist(player.pos.x, player.pos.y, map.doorX, 18f) <= 50f;
    }

    private boolean hoverInRange() {
        if (hoverNpc != null) return nearNpc(hoverNpc);
        if (hoverProp != null) return nearProp(hoverProp);
        return hoverExit && nearExit();
    }

    /** Opens the Ritual of the Element screen (the Altar of the Elements before an element is chosen). */
    private void openRitual() {
        game.run.save();
        game.audio.play("ui_switch", 0.6f, 1.05f);
        game.switchScreen(new ElementRitualScreen(game, options, map.id, player.pos.x, player.pos.y));
    }

    /** Opens the hero window (F / T / HUD button): always lands on the summary tab. */
    private void openHero(int startTab, int deskMode) {
        game.run.save();
        game.audio.play("ui_switch", 0.6f, 1.1f);
        game.switchScreen(new TreeScreen(game, options, map.id, player.pos.x, player.pos.y, startTab, deskMode));
    }

    /**
     * Sits down at a school desk: the hero window opens on the matching tab (weapon hall = spells,
     * rune hall = runes) in cognition mode, and coming back puts the hero right at the desk.
     */
    private void openDesk(boolean runes, InteriorMap.Prop desk) {
        game.run.save();
        game.audio.play("ui_switch", 0.6f, 1.1f);
        float atX = desk != null ? desk.x : player.pos.x;
        float atY = desk != null ? Math.max(30f, desk.y - 15f) : player.pos.y;
        game.switchScreen(new TreeScreen(game, options, map.id, atX, atY,
                runes ? TreeScreen.TAB_RUNES : TreeScreen.TAB_WEAPON,
                runes ? TreeScreen.DESK_RUNES : TreeScreen.DESK_WEAPON));
    }

    /** Hover detection + click interaction. Returns true when the door led back to town. */
    private boolean handleMouse() {
        boolean lmb = Gdx.input.isButtonPressed(Input.Buttons.LEFT);
        boolean clicked = (lmb && !prevLmb) || scriptedClickFrame;
        prevLmb = lmb && !scriptedClickFrame;
        scriptedClickFrame = false;
        if (dialogue.isOpen()) {
            if (clicked) {
                if (dialogue.isChoosing()) {
                    int hov = dialogue.hoverOption(game, mouseLogicalX, mouseLogicalY, viewWidth);
                    if (hov >= 0) dialogue.choose(game, hov);
                } else {
                    dialogue.advance(game);
                }
            }
            hoverProp = null;
            hoverNpc = null;
            hoverExit = false;
            return false;
        }
        hoverProp = null;
        hoverNpc = null;
        hoverExit = false;
        if (hud.treeButtonHover(mouseLogicalX, mouseLogicalY, viewWidth, false)) {
            // the HUD hero button swallows the pointer: no world target / tooltip underneath it
            if (clicked) {
                openHero(TreeScreen.TAB_SUMMARY, TreeScreen.DESK_NONE);
                return true;
            }
            return false;
        }
        for (int i = map.npcs.size - 1; i >= 0; i--) {
            InteriorMap.Npc n = map.npcs.get(i);
            if (mouseWorldX > n.x - 10f && mouseWorldX < n.x + 10f && mouseWorldY > n.y - 4f && mouseWorldY < n.y + 22f) {
                hoverNpc = n;
                break;
            }
        }
        if (hoverNpc == null) {
            for (int i = map.props.size - 1; i >= 0; i--) {
                InteriorMap.Prop p = map.props.get(i);
                if (!p.clickable) continue;
                if (mouseWorldX > p.x - p.halfW && mouseWorldX < p.x + p.halfW
                        && mouseWorldY > p.y - 2f && mouseWorldY < p.y + p.height) {
                    hoverProp = p;
                    break;
                }
            }
        }
        if (hoverNpc == null && hoverProp == null) {
            hoverExit = Math.abs(mouseWorldX - map.doorX) <= 24f && mouseWorldY <= 34f && mouseWorldY >= 0f;
        }

        if (!clicked) return false;

        if (hoverExit && nearExit()) {
            exitToTown();
            return true;
        }
        if (hoverNpc != null && nearNpc(hoverNpc)) {
            openDialog(hoverNpc);
            return false;
        }
        if (hoverProp != null && nearProp(hoverProp)) {
            if ("forge_runeplate".equals(hoverProp.name)) {
                // the rune plate opens the Sigil Forge
                game.run.save();
                game.audio.play("ui_switch", 0.6f, 1.1f);
                game.switchScreen(new SigilForgeScreen(game, options, player.pos.x, player.pos.y));
                return true;
            }
            if ("forge_crucible".equals(hoverProp.name)) {
                // the crucible opens the Orb Crucible: the only place where orbs are fused into other orbs
                game.run.save();
                game.audio.play("ui_switch", 0.6f, 1.1f);
                game.switchScreen(new OrbCrucibleScreen(game, options, player.pos.x, player.pos.y));
                return true;
            }
            if ("lib_pedestal".equals(hoverProp.name)) {
                // the glowing book opens the Book of Knowledge overlay
                game.audio.play("ui_switch", 0.5f, 1.05f);
                book.openBook(game);
                return false;
            }
            if ("train_dummy".equals(hoverProp.name)) {
                startTraining();
                return false;
            }
            if (hoverProp.name != null && hoverProp.name.startsWith("chest_")) {
                openChest(hoverProp.name, hoverProp);
                return false;
            }
            if ("desk_weapon".equals(hoverProp.name)) {
                openDesk(false, hoverProp);
                return true;
            }
            if ("desk_rune".equals(hoverProp.name)) {
                openDesk(true, hoverProp);
                return true;
            }
            if ("school_altar".equals(hoverProp.name)) {
                if (!game.run.elementChosen) {
                    openRitual();
                    return true;
                }
                // the ritual is already done: remind the hero which element the altar answered with
                noticeSpeakerKey = "prop.altar.name";
                noticeTextKey = "prop.altar.notice";
                noticeTextOverride = game.loc.f("prop.altar.chosen", game.loc.t("element." + game.run.elementId));
                noticeTimer = 5.0f;
                game.audio.play("ui_switch", 0.5f, 0.9f);
                return false;
            }
            noticeSpeakerKey = hoverProp.nameKey;
            noticeTextKey = hoverProp.noticeKey;
            noticeTextOverride = null;
            noticeTimer = 4.6f;
            if ("school_cabinet".equals(hoverProp.name)) {
                RunState r = game.run;
                noticeTextOverride = game.loc.f("prop.cabinet.notice2",
                        r.elementOrbs[0], r.elementOrbs[1], r.elementOrbs[2], r.elementOrbs[3], r.powerOrbs);
                if (r.darkOrbs > 0) noticeTextOverride += game.loc.f("prop.cabinet.dark", r.darkOrbs);
                noticeTimer = 6.0f;
            }
            game.audio.play("ui_switch", 0.5f, 0.9f);
            return false;
        }
        if (hoverNpc != null || hoverProp != null || hoverExit) {
            game.audio.play("ui_switch", 0.3f, 0.55f); // too far away: muted click
        }
        return false;
    }

    /**
     * One-time loot chests of the interiors: the find goes straight into the bag and the chest
     * stays open. Unknown or full cases are explained in a notice.
     */
    private void openChest(String chestName, InteriorMap.Prop chest) {
        String item = "chest_forge".equals(chestName) ? "crystal_focus"
                : ("chest_training".equals(chestName) ? "warden_coat" : "rune_greaves");
        noticeSpeakerKey = "prop.chest.name";
        noticeTextOverride = null;
        noticeTimer = 4.6f;
        if (game.run.hasFlag(chestName)) {
            noticeTextKey = "prop.chest.empty";
            game.audio.play("ui_switch", 0.35f, 0.7f);
            return;
        }
        if (!Items.add(game.run, item)) {
            noticeTextKey = "notice.chest.full";
            game.audio.play("ui_switch", 0.3f, 0.55f);
            return;
        }
        game.run.setFlag(chestName);
        game.run.save();
        noticeTextKey = "notice.chest.found";
        noticeTextOverride = game.loc.f("notice.chest.found", game.loc.t(Items.byId(item).nameKey));
        game.audio.play("orb_power", 0.65f, 1.08f);
        for (int i = 0; i < 18; i++) {
            fx.ambient(chest.x + rand(-10f, 10f), chest.y + 10f + rand(-6f, 12f), rand(-26f, 26f), rand(14f, 46f),
                    rand(0.4f, 0.8f), 2f, 1f, 0.86f, 0.5f, 0.95f, true);
        }
    }

    /** Where the hero appears on the town street after leaving this interior. */
    public static float[] townSpawnFor(String id) {
        switch (id) {
            case "shop": return new float[]{236f, 166f};
            case "forge": return new float[]{1142f, 334f};
            case "library": return new float[]{330f, 354f};
            case "school": return new float[]{736f, 404f};
            default: return new float[]{1236f, 164f};
        }
    }

    private void exitToTown() {
        float[] sp = townSpawnFor(map.id);
        game.run.savedAt = "town";
        game.run.save();
        game.audio.play("ui_switch", 0.8f, 0.95f);
        game.switchScreen(new TownScreen(game, options, sp[0], sp[1]));
    }

    /** Walking into the front door also leaves the room. */
    private boolean updateExit(float dt) {
        exitCooldown = Math.max(0f, exitCooldown - dt);
        if (exitCooldown > 0f) return false;
        if (!map.doorTrigger.contains(player.pos.x, player.pos.y)) return false;
        exitToTown();
        return true;
    }

    private void updateCamera(float dt) {
        // every interior is 368 px tall: bottom-aligned view (0..360) keeps the door and the wall band visible;
        // only wider rooms (704 / 672 px) scroll horizontally, smoothly, following the hero
        float halfW = viewWidth * 0.5f;
        boolean centerX = map.width <= viewWidth + 26f;
        float tx = centerX ? map.width * 0.5f : MathUtils.clamp(player.pos.x, halfW, map.width - halfW);
        float k = 1f - (float) Math.exp(-6.5f * dt);
        camX += (tx - camX) * k;
        camX = centerX ? map.width * 0.5f : MathUtils.clamp(camX, halfW, map.width - halfW);
        camY = VIEW_H * 0.5f;
        worldCam.position.set(camX, camY, 0f);
        worldCam.update();
    }

    private float rand(float min, float max) {
        return min + rng.nextFloat() * (max - min);
    }

    private void updateAmbient(float dt) {
        // dust motes drifting through the cool window shafts
        dustTimer -= dt;
        while (dustTimer <= 0f) {
            dustTimer += 0.2f + rng.nextFloat() * 0.2f;
            float[] s = shaftPoint();
            if (s != null) {
                fx.ambient(s[0] + rand(-14f, 14f), s[1] + rand(-30f, 30f), rand(-2.5f, 2.5f), rand(1.5f, 5f),
                        rand(1.8f, 3.2f), 2f, 0.62f, 0.74f, 1f, 0.5f, true);
            }
        }
        // room-specific life: hearth smoke / steam / embers
        fxTimer -= dt;
        if (fxTimer <= 0f) {
            switch (map.id) {
                case "shop": {
                    fxTimer += 0.3f + rng.nextFloat() * 0.15f;
                    // steam curling out of the pot on the small hearth
                    fx.ambient(176f + rand(-3f, 3f), 342f, rand(-3f, 3f), rand(8f, 13f), rand(1.2f, 2f), 2.6f,
                            0.64f, 0.62f, 0.68f, 0.34f, false);
                    break;
                }
                case "forge": {
                    fxTimer += 0.09f;
                    // sparks & embers dancing above the coals
                    fx.ambient(382f + rand(-16f, 16f), 330f + rand(-6f, 3f), rand(-9f, 9f), rand(16f, 34f),
                            rand(0.5f, 1.1f), 2f, 1f, rand(0.55f, 0.82f), 0.3f, 0.9f, true);
                    if (rng.nextFloat() < 0.35f) {
                        fx.ambient(382f + rand(-8f, 8f), 336f, rand(-2f, 2f), rand(10f, 18f), rand(1.4f, 2.2f), 3.2f,
                                0.34f, 0.3f, 0.34f, 0.34f, false);
                    }
                    if (rng.nextFloat() < 0.25f) {
                        // a wisp of steam over the quench barrel
                        fx.ambient(566f + rand(-5f, 5f), 144f, rand(-3f, 3f), rand(7f, 12f), rand(1.2f, 2f), 2.4f,
                                0.7f, 0.74f, 0.82f, 0.3f, false);
                    }
                    break;
                }
                case "school": {
                    fxTimer += 0.18f;
                    if (rng.nextFloat() < 0.6f) {
                        fx.ambient(102f + rand(-12f, 12f), 354f + rand(-4f, 3f), rand(-7f, 7f), rand(14f, 26f),
                                rand(0.5f, 1f), 2f, 1f, rand(0.55f, 0.8f), 0.3f, 0.85f, true);
                    }
                    if (rng.nextFloat() < 0.3f) {
                        fx.ambient(102f + rand(-6f, 6f), 358f, rand(-2f, 2f), rand(8f, 14f), rand(1.4f, 2.2f), 3f,
                                0.34f, 0.32f, 0.38f, 0.3f, false);
                    }
                    break;
                }
                default: {
                    fxTimer += 0.5f;
                    break;
                }
            }
        }
    }

    /** Random point inside one of the room's moonlight shafts (for dust motes). */
    private float[] shaftPoint() {
        switch (map.id) {
            case "shop": return new float[]{94f + rand(-14f, 14f), 240f + rand(-34f, 34f)};
            case "forge": return new float[]{88f + rand(-10f, 10f), 236f + rand(-30f, 30f)};
            case "library": {
                float[] xs = {196f, 350f};
                return new float[]{xs[rng.nextInt(2)] + rand(-14f, 14f), 220f + rand(-34f, 34f)};
            }
            case "school": return new float[]{204f + rand(-14f, 14f), 220f + rand(-34f, 34f)};
            default: {
                float[] xs = {128f, 396f};
                return new float[]{xs[rng.nextInt(2)] + rand(-14f, 14f), 212f + rand(-32f, 32f)};
            }
        }
    }

    // =========================================================================
    // Rendering — lit world
    // =========================================================================

    private Item obtain() {
        return itemPool.size > 0 ? itemPool.pop() : new Item();
    }

    private void recycleItems() {
        for (Item it : items) {
            it.prop = null;
            it.npc = null;
            itemPool.add(it);
        }
        items.clear();
    }

    private void renderWorld(SpriteBatch batch) {
        float cx = worldCam.position.x;
        float cy = worldCam.position.y;
        float halfW = worldCam.viewportWidth * 0.5f;
        float halfH = worldCam.viewportHeight * 0.5f;
        float left = cx - halfW - 36f;
        float right = cx + halfW + 36f;
        float bottom = cy - halfH - 36f;
        float top = cy + halfH + 36f;
        float time = wallTime;

        // 1) tiles
        map.tiles.draw(batch, game.art.interiorTiles[map.theme], worldCam, 40f);

        // 2) wall decor (windows, boards, banners, shelves mounted on the back wall)
        for (InteriorMap.WallDecor w : map.wallDecor) {
            TextureRegion reg = w.region;
            int rw = reg.getRegionWidth();
            int rh = reg.getRegionHeight();
            if (w.x + rw < left || w.x - rw > right || w.y > top || w.y + rh < bottom) continue;
            batch.setColor(Color.WHITE);
            batch.draw(reg, Math.round(w.x - rw * 0.5f), Math.round(w.y));
        }

        // 3) floor decals (rugs, moonlight shafts, rune ring, arena sand, door + mat)
        for (InteriorMap.Decal d : map.decals) {
            TextureRegion reg = d.region;
            batch.setColor(1f, 1f, 1f, d.alpha);
            batch.draw(reg, Math.round(d.x), Math.round(d.y));
        }

        // 4) soft shadow blobs under solid props, NPCs, the hero and the front door
        for (InteriorMap.Prop p : map.props) {
            int rw = p.region.getRegionWidth();
            if (p.x + rw < left || p.x - rw > right || p.y > top + 20 || p.y + 120 < bottom) continue;
            float w = Math.min(rw * 0.86f, 110f);
            float h = Math.min(14f, w * 0.34f);
            batch.setColor(1f, 1f, 1f, 0.72f);
            batch.draw(game.art.shadow, p.x - w * 0.5f, p.y - h * 0.5f + 2f, w, h);
        }
        for (InteriorMap.Npc n : map.npcs) {
            batch.setColor(1f, 1f, 1f, 0.82f);
            batch.draw(game.art.shadow, n.x - 6f, n.y - 4f, 12f, 5f);
        }
        batch.setColor(1f, 1f, 1f, 0.9f);
        batch.draw(game.art.shadow, player.pos.x - 7f, player.pos.y - 3f, 14f, 6f);
        batch.setColor(Color.WHITE);

        // 5) y-sorted props / NPCs / hero
        items.clear();
        for (InteriorMap.Prop p : map.props) {
            if (p.x + 80 < left || p.x - 80 > right || p.y > top + 30 || p.y + 110 < bottom) continue;
            Item it = obtain();
            it.kind = K_PROP;
            it.prop = p;
            it.npc = null;
            it.sortY = p.sortY;
            items.add(it);
        }
        for (InteriorMap.Npc n : map.npcs) {
            Item it = obtain();
            it.kind = K_NPC;
            it.npc = n;
            it.prop = null;
            it.sortY = n.y;
            items.add(it);
        }
        {
            Item it = obtain();
            it.kind = K_PLAYER;
            it.prop = null;
            it.npc = null;
            it.sortY = player.pos.y;
            items.add(it);
        }
        items.sort((a, b) -> Float.compare(b.sortY, a.sortY));

        for (Item it : items) {
            switch (it.kind) {
                case K_PROP: {
                    InteriorMap.Prop p = it.prop;
                    TextureRegion reg = p.region;
                    batch.setColor(Color.WHITE);
                    batch.draw(reg, Math.round(p.x - reg.getRegionWidth() * 0.5f), Math.round(p.y));
                    break;
                }
                case K_NPC: {
                    InteriorMap.Npc n = it.npc;
                    TextureRegion reg = n.region;
                    batch.setColor(Color.WHITE);
                    batch.draw(reg, Math.round(n.x - reg.getRegionWidth() * 0.5f), Math.round(n.y - 2f));
                    break;
                }
                default: {
                    int row = player.moving ? player.animDir : player.facingDir;
                    int col = player.moving ? 2 + ((int) (player.walkTime * 10f) & 3)
                            : ((time % 3.6f) < 0.12f ? 1 : 0);
                    batch.setColor(Color.WHITE);
                    batch.draw(game.art.hero[row][col], player.pos.x - 8f, player.pos.y - 2f);
                    HeroLook.drawArmor(batch, game.art.white, player.pos.x - 8f, player.pos.y - 2f, 1f, game.run, tmp);
                    break;
                }
            }
        }
        recycleItems();
        batch.setColor(Color.WHITE);

        // 6) non-additive particles (smoke, steam)
        fx.drawNormal(batch);
    }

    /** Unlit overlay: faint haze around lamps, additive sparks/dust/motes, bolts, text, markers, vignette. */
    private void renderOverlay(SpriteBatch batch) {
        float cx = worldCam.position.x;
        float cy = worldCam.position.y;
        float halfW = worldCam.viewportWidth * 0.5f;
        float halfH = worldCam.viewportHeight * 0.5f;
        float left = cx - halfW - 26f;
        float right = cx + halfW + 26f;
        float bottom = cy - halfH - 26f;
        float top = cy + halfH + 26f;
        float time = wallTime;

        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        for (Light2D l : map.lighting.lights) {
            if (!l.castShadows) continue; // only real lamps/candles get a soft air glow
            float bloom = l.radius * 0.46f;
            if (l.x + bloom < left || l.x - bloom > right || l.y + bloom < bottom || l.y - bloom > top) continue;
            float flick = l.intensityAt(time);
            batch.setColor(l.r, l.g, l.b, 0.07f * flick + 0.012f);
            batch.draw(game.art.glow, l.x - bloom, l.y - bloom, bloom * 2f, bloom * 2f);
            batch.setColor(1f, 0.86f, 0.6f, 0.09f * flick);
            batch.draw(game.art.glow, l.x - 6f, l.y - 6f, 12f, 12f);
        }
        if (training) {
            // dummy hit flash + projectile halos
            if (trainFlash > 0f) {
                float a = Math.min(1f, trainFlash / 0.2f);
                batch.setColor(1f, 0.66f, 0.32f, 0.5f * a);
                batch.draw(game.art.glow, DUMMY_X - 26f, DUMMY_Y - 26f, 52f, 52f);
            }
            for (Bolt b : bolts) {
                float s = b.charged ? 30f : 20f;
                batch.setColor(1f, 0.62f, 0.3f, 0.5f);
                batch.draw(game.art.glow, b.x - s * 0.5f, b.y - s * 0.5f, s, s);
            }
            if (trainCharging) {
                float full = trainFullCharge();
                float pr = Math.min(1f, trainCharge / full);
                float s = 22f + 26f * pr + MathUtils.sin(time * 22f) * 2f;
                batch.setColor(1f, 0.62f, 0.3f, 0.45f + 0.3f * pr);
                batch.draw(game.art.glow, player.pos.x + 8f - s * 0.5f, player.pos.y + 8f - s * 0.5f, s, s);
            }
        }
        fx.drawAdditive(batch);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        batch.setColor(Color.WHITE);
        // training projectiles
        for (Bolt b : bolts) {
            if (b.region == null) continue;
            float w = b.region.getRegionWidth() * b.scale;
            float h = b.region.getRegionHeight() * b.scale;
            float ang = MathUtils.atan2(b.vy, b.vx) * MathUtils.radiansToDegrees;
            batch.setColor(Color.WHITE);
            batch.draw(b.region, b.x - w * 0.5f, b.y - h * 0.5f, w * 0.5f, h * 0.5f, w, h, 1f, 1f, ang);
        }
        if (training && trainCharging) {
            float full = trainFullCharge();
            float pr = Math.min(1f, trainCharge / full);
            Draw.pixelCircle(batch, game.art.white, Math.round(player.pos.x), Math.round(player.pos.y + 8f), 10f + 8f * pr, 2,
                    tmp.set(1f, 0.86f, 0.52f, 0.6f + 0.35f * pr));
        }
        batch.setColor(Color.WHITE);
        fx.drawText(batch);
        if (!training && !book.isOpen() && !journalOpen) drawHoverHighlight(batch);
        // cozy vignette framing the room
        batch.setColor(1f, 1f, 1f, 0.62f);
        batch.draw(game.art.vignette, camX - halfW, camY - halfH, halfW * 2f, halfH * 2f);
        batch.setColor(Color.WHITE);
    }

    // =========================================================================
    // Hover highlight, markers, tooltip, dialogue, notice, cursor
    // =========================================================================

    private void drawHoverHighlight(SpriteBatch batch) {
        float pulse = 0.75f + 0.25f * MathUtils.sin(wallTime * 6f);
        Color thin = tmp.set(1f, 0.86f, 0.56f, 0.34f + 0.16f * pulse);
        boolean hn = hoverNpc != null && nearNpc(hoverNpc);
        boolean hp = hoverProp != null && nearProp(hoverProp);
        boolean hx = hoverExit && nearExit();

        for (InteriorMap.Npc n : map.npcs) {
            if (!nearNpc(n)) continue;
            if (hn && n == hoverNpc) {
                int x = Math.round(n.x);
                int y = Math.round(n.y);
                bracket(batch, x - 12, y - 6, x + 12, y + 24, tmp.set(1f, 0.84f, 0.5f, 0.72f + 0.28f * pulse));
            } else {
                Draw.frame(batch, game.art.white, Math.round(n.x) - 9, Math.round(n.y) - 4, 18f, 27f, 1f, thin);
            }
            drawInteractSpark(batch, n.x, n.y + 31f);
        }
        // the view is bottom-aligned (world y 0..360): tall wall props (the school orb cabinet) must keep their
        // outline, corner brackets and spark inside the visible part of the room instead of above the screen edge
        int viewTop = Math.round(camY + VIEW_H * 0.5f);
        for (InteriorMap.Prop p : map.props) {
            if (!p.clickable || !nearProp(p)) continue;
            int x0 = Math.round(p.x - p.halfW);
            int y0 = Math.round(p.y - 2f);
            int x1 = Math.round(p.x + p.halfW);
            int y1 = Math.min(Math.round(p.y + p.height), viewTop - 4);
            if (hp && p == hoverProp) {
                bracket(batch, x0 - 3, y0 - 2, x1 + 3, y1 + 3, tmp.set(1f, 0.84f, 0.5f, 0.72f + 0.28f * pulse));
            } else {
                Draw.frame(batch, game.art.white, x0 - 1, y0 - 1, (x1 - x0) + 2, (y1 - y0) + 2, 1f, thin);
            }
            drawInteractSpark(batch, p.x, Math.min(p.y + p.height + 9f, viewTop - 12f));
        }
        if (nearExit()) {
            if (hx) {
                bracket(batch, Math.round(map.doorX) - 24, 0, Math.round(map.doorX) + 24, 32,
                        tmp.set(0.8f, 0.72f, 1f, 0.72f + 0.28f * pulse));
            } else {
                Draw.frame(batch, game.art.white, Math.round(map.doorX) - 21, 1f, 42f, 30f, 1f, thin);
            }
            drawInteractSpark(batch, map.doorX, 44f);
        }
        batch.setColor(Color.WHITE);
    }

    /** Bigger bobbing pixel rune-spark (11x9) shown over objects the hero is close enough to click. */
    private void drawInteractSpark(SpriteBatch batch, float wx, float wy) {
        int ix = Math.round(wx);
        int iy = Math.round(wy + MathUtils.sin(wallTime * 4.2f + wx * 0.05f) * 2.6f);
        float pulse = 0.8f + 0.2f * MathUtils.sin(wallTime * 6.5f + wx * 0.1f);
        Color dark = tmp.set(0.05f, 0.035f, 0.06f, 0.86f);
        int[] halfD = {0, 1, 2, 3, 4, 3, 2, 1, 0};
        for (int k = 0; k < halfD.length; k++) {
            int dy = 4 - k;
            int hw = halfD[k];
            Draw.rect(batch, game.art.white, ix - hw, iy + dy, hw * 2 + 1, 1f, dark);
        }
        Color gold = tmp.set(1f, 0.82f, 0.46f, pulse);
        int[] halfG = {0, 1, 2, 3, 2, 1, 0};
        for (int k = 0; k < halfG.length; k++) {
            int dy = 3 - k;
            int hw = halfG[k];
            Draw.rect(batch, game.art.white, ix - hw, iy + dy, hw * 2 + 1, 1f, gold);
        }
        Color core = tmp.set(1f, 0.95f, 0.8f, pulse);
        Draw.rect(batch, game.art.white, ix, iy + 1, 1f, 1f, core);
        Draw.rect(batch, game.art.white, ix - 1, iy, 3f, 1f, core);
        Draw.rect(batch, game.art.white, ix, iy - 1, 1f, 1f, core);
        Draw.rect(batch, game.art.white, ix, iy, 1f, 1f, tmp.set(1f, 1f, 0.95f, pulse));
    }

    /** Bold corner brackets with a dark underlay for the currently chosen interaction target. */
    private void bracket(SpriteBatch batch, int x0, int y0, int x1, int y1, Color color) {
        int arm = 15;
        Color under = tmp2.set(0.04f, 0.03f, 0.055f, 0.8f * color.a);
        for (int pass = 0; pass < 2; pass++) {
            int t = pass == 0 ? 5 : 3;
            int pad = pass == 0 ? 1 : 0;
            int armLen = pass == 0 ? arm + 2 : arm;
            Color c = pass == 0 ? under : color;
            Draw.rect(batch, game.art.white, x0 - pad, y1 - armLen - pad, t, armLen + pad * 2, c);
            Draw.rect(batch, game.art.white, x0 - pad, y1 - t + 1 - pad, armLen + pad * 2, t, c);
            Draw.rect(batch, game.art.white, x1 - armLen + 1 - pad, y1 - t + 1 - pad, armLen + pad * 2, t, c);
            Draw.rect(batch, game.art.white, x1 - t + 1 - pad, y1 - armLen - pad, t, armLen + pad * 2, c);
            Draw.rect(batch, game.art.white, x0 - pad, y0 - pad, t, armLen + pad * 2, c);
            Draw.rect(batch, game.art.white, x0 - pad, y0 - pad, armLen + pad * 2, t, c);
            Draw.rect(batch, game.art.white, x1 - t + 1 - pad, y0 - pad, t, armLen + pad * 2, c);
            Draw.rect(batch, game.art.white, x1 - armLen + 1 - pad, y0 - pad, armLen + pad * 2, t, c);
        }
    }

    private void drawNotice(SpriteBatch batch) {
        float W = viewWidth;
        float bw = Math.min(620f, W - 40f);
        float bx = Math.round(W * 0.5f - bw * 0.5f);
        float a = Math.min(1f, noticeTimer / 0.35f);
        String body = noticeTextOverride != null ? noticeTextOverride : game.loc.t(noticeTextKey);
        // wrap long notices (the orb cabinet lists the whole bag) so the text never leaves the panel
        wrapNotice(game.fonts.small, body, bw - 36f);
        int lines = Math.min(5, Math.max(1, noticeLines.size()));
        float bh = 46f + lines * 17f;
        float by = 12f;
        Draw.rect(batch, game.art.white, bx, by, bw, bh, tmp.set(0.055f, 0.045f, 0.075f, 0.86f * a));
        Draw.frame(batch, game.art.white, bx, by, bw, bh, 1f, tmp.set(0.9f, 0.72f, 0.46f, 0.45f * a));
        text(batch, game.fonts.body, game.loc.t(noticeSpeakerKey), bx + 18f, by + bh - 12f, tmp.set(1f, 0.84f, 0.52f, a), true);
        float ly = by + bh - 42f;
        for (int i = 0; i < lines; i++) {
            text(batch, game.fonts.small, noticeLines.get(i), bx + 18f, ly, tmp.set(0.96f, 0.91f, 0.84f, 0.95f * a), true);
            ly -= 17f;
        }
        batch.setColor(Color.WHITE);
    }

    private void wrapNotice(BitmapFont font, String s, float maxW) {
        noticeLines.clear();
        if (s == null || s.isEmpty()) return;
        String[] words = s.split(" ");
        StringBuilder cur = new StringBuilder();
        for (String w : words) {
            String cand = cur.length() == 0 ? w : cur + " " + w;
            layout.setText(font, cand);
            if (layout.width <= maxW || cur.length() == 0) {
                cur.setLength(0);
                cur.append(cand);
            } else {
                noticeLines.add(cur.toString());
                cur.setLength(0);
                cur.append(w);
            }
        }
        if (cur.length() > 0) noticeLines.add(cur.toString());
    }

    private void drawTooltip(SpriteBatch batch) {
        String nameKey = null;
        String actionKey = null;
        boolean inRange = false;
        if (hoverNpc != null) {
            nameKey = hoverNpc.nameKey;
            actionKey = "act.talk";
            inRange = nearNpc(hoverNpc);
        } else if (hoverProp != null) {
            nameKey = hoverProp.nameKey;
            actionKey = "school_altar".equals(hoverProp.name) && game.run.elementChosen ? "act.altar.chosen" : hoverProp.actionKey;
            inRange = nearProp(hoverProp);
        } else if (hoverExit) {
            nameKey = "int.exit";
            actionKey = "act.exit";
            inRange = nearExit();
        }
        if (nameKey == null) return;
        String s = inRange ? game.loc.t(nameKey) + " · " + game.loc.t(actionKey) : game.loc.t(nameKey);
        layout.setText(game.fonts.small, s);
        float tw = layout.width;
        float bx = Math.round(mouseLogicalX + 15f);
        float by = Math.round(mouseLogicalY - 26f);
        if (bx + tw + 16f > viewWidth - 4f) bx = Math.round(mouseLogicalX - tw - 20f);
        if (bx < 4f) bx = 4f;
        if (by < 64f) by = Math.round(mouseLogicalY + 16f);
        if (by + 26f > VIEW_H - 4f) by = VIEW_H - 30f;
        float a = inRange ? 1f : 0.72f;
        Draw.rect(batch, game.art.white, bx, by, tw + 14f, 24f, tmp.set(0.05f, 0.04f, 0.065f, 0.88f * a));
        Draw.frame(batch, game.art.white, bx, by, tw + 14f, 24f, 1f,
                inRange ? tmp.set(1f, 0.82f, 0.46f, 0.7f) : tmp.set(0.8f, 0.72f, 0.65f, 0.35f));
        text(batch, game.fonts.small, s, bx + 7f, by + 18f,
                inRange ? tmp.set(1f, 0.94f, 0.8f, 1f) : tmp.set(0.86f, 0.82f, 0.78f, 0.8f), false);
        batch.setColor(Color.WHITE);
    }

    // pixel-art arrow cursor (hotspot at the top-left tip), parchment + warm ember inlay;
    // the active palette turns it gold with a sparkle when pointing at something in reach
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
        int tx = Math.round(mouseLogicalX);
        int ty = Math.round(mouseLogicalY);
        boolean active;
        if (paused || journalOpen) active = false;
        else if (book.isOpen()) active = book.chapterAt(mouseLogicalX, mouseLogicalY, viewWidth) >= 0
                || book.isOverClose(mouseLogicalX, mouseLogicalY, viewWidth);
        else if (training) active = trainingUiHover() || treeButtonHover();
        else if (dialogue.isOpen()) active = dialogue.isChoosing() && dialogue.hoverOption(game, mouseLogicalX, mouseLogicalY, viewWidth) >= 0;
        else active = hoverInRange() || treeButtonHover();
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
            int sx = tx + 14;
            int sy = ty - 1;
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

    private void ctext(SpriteBatch batch, BitmapFont font, String s, float centerX, float y, Color color, boolean shadow) {
        PixelText.centered(batch, layout, font, s, centerX, y, color, shadow);
    }

    private void text(SpriteBatch batch, BitmapFont font, String s, float x, float y, Color color, boolean shadow) {
        PixelText.draw(batch, layout, font, s, x, y, color, shadow);
    }

    // =========================================================================
    // Training dummy practice (training hall): cast real spells at the dummy
    // =========================================================================

    /** Spells available in practice: the battle loadout picked for slots 1-2 (repaired against data order). */
    private String[] trainSpellIds() {
        return Loadout.spellIds(game.run, game.data);
    }

    private int trainSpellCount() {
        int n = 0;
        for (String id : trainSpellIds()) if (id != null) n++;
        return n;
    }

    /** Spell of practice chip {@code slot} (0/1), or null when the slot is empty. */
    private SpellDef trainSpellDef(int slot) {
        String[] ids = trainSpellIds();
        if (slot < 0 || slot >= ids.length || ids[slot] == null) return null;
        return game.data.spell(ids[slot]);
    }

    private void startTraining() {
        if (!game.run.elementChosen) {
            // before the ritual the hero knows no spells at all: send him to the Altar of the Elements first
            training = false;
            noticeSpeakerKey = "prop.altar.name";
            noticeTextKey = "notice.ritual.training";
            noticeTextOverride = null;
            noticeTimer = 5.0f;
            game.audio.play("ui_switch", 0.3f, 0.55f);
            return;
        }
        training = true;
        noticeTimer = 0f;
        noticeSpeakerKey = null;
        noticeTextKey = null;
        noticeTextOverride = null;
        trainMods = PlayerMods.compute(game.run);
        trainMana = trainMaxMana = 100f + Math.max(0, game.run.bonusMaxMana) + trainMods.maxMana;
        trainSpell = 0;
        trainCooldown = 0f;
        trainCharging = false;
        trainCharge = 0f;
        trainStart = wallTime;
        trainTotal = 0f;
        trainLast = 0f;
        trainFlash = 0f;
        trainHits.clear();
        bolts.clear();
        trainSecond = false;
        trainSecondTimer = 0f;
        trainDemoQuick = 0.45f;
        trainDemoCharge = 1.3f;
        prevLmb = Gdx.input.isButtonPressed(Input.Buttons.LEFT);
        prevRmb = Gdx.input.isButtonPressed(Input.Buttons.RIGHT);
        game.audio.play("ui_switch", 0.5f, 1.05f);
    }

    private void stopTraining() {
        training = false;
        trainCharging = false;
        trainCharge = 0f;
        bolts.clear();
        game.audio.play("ui_switch", 0.45f, 0.9f);
    }

    private float[] trainPanelRect() {
        float pw = Math.min(600f, viewWidth - 36f);
        float px = Math.round(viewWidth * 0.5f - pw * 0.5f);
        return new float[]{px, 8f, pw, 86f};
    }

    private float[] trainEndRect() {
        float[] p = trainPanelRect();
        return new float[]{p[0] + p[2] - 160f, p[1] + 36f, 148f, 26f};
    }

    private float[] trainChipRect(int i) {
        float[] p = trainPanelRect();
        return new float[]{p[0] + 12f + i * 182f, p[1] + 36f, 174f, 26f};
    }

    private boolean inRect(float mx, float my, float[] r) {
        return mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3];
    }

    private boolean trainingUiHover() {
        if (!training) return false;
        if (inRect(mouseLogicalX, mouseLogicalY, trainEndRect())) return true;
        for (int i = 0; i < 2 && trainSpellDef(i) != null; i++) {
            if (inRect(mouseLogicalX, mouseLogicalY, trainChipRect(i))) return true;
        }
        return false;
    }

    /** True when the pointer is over the bottom training panel (so clicks there don't cast). */
    private boolean inTrainingPanel() {
        float[] p = trainPanelRect();
        return mouseLogicalX >= p[0] - 6f && mouseLogicalX <= p[0] + p[2] + 6f
                && mouseLogicalY >= p[1] - 12f && mouseLogicalY <= p[1] + p[3] + 8f;
    }

    /** True when the global trees button is hovered and clickable right now. */
    private boolean treeButtonHover() {
        return !paused && !journalOpen && !book.isOpen() && !dialogue.isOpen() && !game.updateOverlay.isOpen()
                && hud.treeButtonHover(mouseLogicalX, mouseLogicalY, viewWidth, false);
    }

    /** Returns true when the trees button was clicked and the screen was switched. */
    private boolean updateTraining(float dt) {
        trainCooldown = Math.max(0f, trainCooldown - dt);
        trainMana = Math.min(trainMaxMana, trainMana + 11f * dt);
        if (trainFlash > 0f) trainFlash -= dt;

        if (Gdx.input.isKeyJustPressed(Input.Keys.NUM_1) || Gdx.input.isKeyJustPressed(Input.Keys.NUMPAD_1)) trainSpell = 0;
        if ((Gdx.input.isKeyJustPressed(Input.Keys.NUM_2) || Gdx.input.isKeyJustPressed(Input.Keys.NUMPAD_2))
                && trainSpellDef(1) != null) trainSpell = 1;

        boolean lmb = Gdx.input.isButtonPressed(Input.Buttons.LEFT);
        boolean rmb = Gdx.input.isButtonPressed(Input.Buttons.RIGHT);
        boolean lmbClick = (lmb && !prevLmb) || scriptedClickFrame; // scripted clicks (--clicks) count as clicks here too
        boolean rmbPress = rmb && !prevRmb;
        prevLmb = lmb && !scriptedClickFrame;
        prevRmb = rmb;
        scriptedClickFrame = false;
        int spells = trainSpellCount();
        boolean overHud = mouseLogicalX >= viewWidth - 225f && mouseLogicalY >= 306f; // orb HUD at the top right

        if (lmbClick) {
            if (hud.treeButtonHover(mouseLogicalX, mouseLogicalY, viewWidth, false)) {
                openHero(TreeScreen.TAB_SUMMARY, TreeScreen.DESK_NONE);
                return true;
            }
            if (inRect(mouseLogicalX, mouseLogicalY, trainEndRect())) {
                stopTraining();
                return false;
            }
            for (int i = 0; i < spells; i++) {
                if (inRect(mouseLogicalX, mouseLogicalY, trainChipRect(i))) {
                    trainSpell = i;
                    game.audio.play("ui_switch", 0.3f, 1.1f);
                    lmbClick = false;
                }
            }
        }

        if (options.trainDemo) {
            // scripted practice for screenshots: quick bolts + charged blasts at the dummy
            trainMana = trainMaxMana;
            trainDemoQuick -= dt;
            if (trainDemoQuick <= 0f) {
                trainDemoQuick = 0.48f;
                trainSpell = 0;
                castTrainingSpell(false, 1f, DUMMY_X, DUMMY_Y + rand(-4f, 4f));
            }
            trainDemoCharge -= dt;
            if (trainDemoCharge <= 0f) {
                trainDemoCharge = 2.0f;
                if (spells > 1) trainSpell = 1;
                castTrainingSpell(true, 1f, DUMMY_X + rand(-14f, 14f), DUMMY_Y + rand(-8f, 8f));
                trainSpell = 0;
            }
        } else {
            if (lmbClick && !inTrainingPanel() && !overHud && trainCooldown <= 0f) {
                castTrainingSpell(false, 1f, mouseWorldX, mouseWorldY);
            }
            if (rmbPress && !inTrainingPanel() && !overHud) {
                trainCharging = true;
                trainCharge = 0f;
                trainChargeSpell = trainSpell;
                game.audio.play("charge_up", 0.3f, 1.0f);
            }
            if (trainCharging) {
                if (trainChargeSpell != trainSpell) {
                    trainCharging = false;
                    trainCharge = 0f;
                } else if (rmb && !inTrainingPanel()) {
                    trainCharge = Math.min(trainFullCharge(), trainCharge + dt);
                } else if (!rmb) {
                    float frac = Math.min(1f, trainCharge / trainFullCharge());
                    trainCharging = false;
                    castTrainingSpell(true, frac, mouseWorldX, mouseWorldY);
                }
            }
        }
        updateBolts(dt);
        if (trainSecond) {
            trainSecondTimer -= dt;
            if (trainSecondTimer <= 0f) {
                trainSecond = false;
                fx.explosion(trainSecondX, trainSecondY, trainSecondRadius * 1.7f, trainSecondR, trainSecondG, trainSecondB);
                game.audio.play("explosion", 0.5f, 0.86f);
                if (trainSecondHit > 0f) applyDummyHit(trainSecondHit, true, trainSecondR, trainSecondG, trainSecondB);
            }
        }
        return false;
    }

    /** Full charge time of the selected training spell with the Core Tree cast speed bonuses. */
    private float trainFullCharge() {
        SpellDef sp = trainSpellDef(trainSpell);
        if (sp == null) return 0.1f;
        return Math.max(0.05f, sp.charged.chargeTime / trainMods.castSpeedMul());
    }

    private void castTrainingSpell(boolean charged, float frac, float aimX, float aimY) {
        SpellDef sp = trainSpellDef(trainSpell);
        if (sp == null) return;
        SpellStage st = charged ? sp.charged : sp.quick;
        // the training dummy uses the same build modifiers as the real clearing fight
        float cost = (charged ? st.manaCost * Math.max(0.35f, 0.45f + 0.55f * frac) : st.manaCost) * trainMods.manaCostMul();
        if (trainMana < cost) {
            game.audio.play("ui_switch", 0.3f, 0.5f);
            return;
        }
        trainMana -= cost;
        ElementDef el = game.data.visual(sp.element);
        Color col = Colors.hex(el.color);
        float power = charged ? 0.45f + 0.55f * frac : 1f;
        float hx = player.pos.x, hy = player.pos.y + 8f;
        float dx = aimX - hx, dy = aimY - hy;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 0.001f) {
            dx = 1f;
            dy = 0f;
            len = 1f;
        }
        float ang = MathUtils.atan2(dy, dx);
        // face the cast direction
        player.facingDir = dirFrom(dx, dy);
        player.animDir = player.facingDir;
        // Weapon Tree: quick / charged damage are separate, blasts and bolts have their own modifiers
        float dmgMul = trainMods.damageMul() * (charged ? trainMods.weapon.chargedDmgMul() : trainMods.weapon.quickDmgMul());
        if ("projectile".equals(sp.archetype)) {
            float speed = st.projectileSpeed * trainMods.weapon.projSpeedMul();
            Bolt b = new Bolt();
            b.x = hx + dx / len * 10f;
            b.y = hy + dy / len * 10f;
            b.vx = dx / len * speed;
            b.vy = dy / len * speed;
            b.life = st.lifetime;
            b.dmg = st.damage * power * dmgMul;
            b.expDmg = st.explosionRadius > 0f ? st.explosionDamage * power * dmgMul : 0f;
            b.charged = charged;
            b.r = col.r;
            b.g = col.g;
            b.b = col.b;
            b.region = game.art.projectile(st.sprite);
            b.scale = st.spriteScale * (charged ? 1.15f : 1f);
            bolts.add(b);
            if (!charged && trainMods.weapon.secondBolt) {
                // twin spark: a lighter second bolt fans out on the other side
                trainVolleySide = -trainVolleySide;
                float fan = ang + 0.13f * trainVolleySide;
                Bolt b2 = new Bolt();
                b2.x = b.x;
                b2.y = b.y;
                b2.vx = MathUtils.cos(fan) * speed;
                b2.vy = MathUtils.sin(fan) * speed;
                b2.life = st.lifetime;
                b2.dmg = b.dmg * 0.65f;
                b2.expDmg = b.expDmg * 0.65f;
                b2.charged = false;
                b2.r = col.r;
                b2.g = col.g;
                b2.b = col.b;
                b2.region = b.region;
                b2.scale = st.spriteScale * 0.88f;
                bolts.add(b2);
            }
            fx.muzzle(b.x, b.y, ang, col);
            game.audio.play(charged ? "cast_charged" : "cast_quick", 0.5f, 1.0f);
            trainCooldown = 0.2f;
        } else {
            float ox = player.pos.x, oy = player.pos.y + 7f;
            float ddx = aimX - ox, ddy = aimY - oy;
            float dlen = (float) Math.sqrt(ddx * ddx + ddy * ddy);
            float range = Math.max(10f, st.range * trainMods.weapon.blastRangeMul());
            float tx = ox, ty = oy;
            if (dlen > 0.01f) {
                float cl = Math.min(dlen, range);
                tx = ox + ddx / dlen * cl;
                ty = oy + ddy / dlen * cl;
            }
            float radius = st.radius * (0.8f + 0.2f * power) * trainMods.radiusMul() * trainMods.weapon.blastRadiusMul();
            float dmg = st.damage * power * dmgMul;
            fx.explosion(tx, ty, radius * 1.7f, col.r, col.g, col.b);
            game.audio.play(charged ? "explosion" : "cast_quick", 0.5f, charged ? 0.9f : 1.12f);
            float dist = dist(tx, ty, DUMMY_X, DUMMY_Y);
            if (dist <= radius + 12f) {
                float fall = dist <= radius * 0.55f ? 1f
                        : Math.max(0.45f, 1f - 0.55f * (dist - radius * 0.55f) / (radius * 0.45f + 12f));
                applyDummyHit(dmg * fall, charged, col.r, col.g, col.b);
            }
            if (charged && trainMods.weapon.secondBlast) {
                trainSecond = true;
                trainSecondTimer = 0.3f;
                trainSecondX = tx;
                trainSecondY = ty;
                trainSecondRadius = radius;
                trainSecondR = col.r;
                trainSecondG = col.g;
                trainSecondB = col.b;
                trainSecondHit = 0f;
                if (dist <= radius + 12f) {
                    float fall2 = dist <= radius * 0.55f ? 1f
                            : Math.max(0.45f, 1f - 0.55f * (dist - radius * 0.55f) / (radius * 0.45f + 12f));
                    trainSecondHit = dmg * 0.55f * fall2;
                }
            }
            trainCooldown = 0.24f;
        }
    }

    private static float dist(float x1, float y1, float x2, float y2) {
        float dx = x1 - x2, dy = y1 - y2;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private void updateBolts(float dt) {
        for (int i = bolts.size() - 1; i >= 0; i--) {
            Bolt b = bolts.get(i);
            b.x += b.vx * dt;
            b.y += b.vy * dt;
            b.life -= dt;
            tmp.set(b.r, b.g, b.b, 1f);
            fx.fireTrail(b.x, b.y, tmp);
            float hd = dist(b.x, b.y, DUMMY_X, DUMMY_Y);
            if (hd <= DUMMY_HIT_R) {
                fx.impact(b.x, b.y, tmp);
                if (b.expDmg > 0f) {
                    fx.explosion(b.x, b.y, 26f, b.r, b.g, b.b);
                    applyDummyHit(b.dmg + b.expDmg, b.charged, b.r, b.g, b.b);
                } else {
                    applyDummyHit(b.dmg, b.charged, b.r, b.g, b.b);
                }
                bolts.remove(i);
                continue;
            }
            if (b.life <= 0f || b.x < 10f || b.x > map.width - 10f || b.y < 14f || b.y > map.floorTop - 2f) {
                bolts.remove(i);
            }
        }
    }

    private void applyDummyHit(float dmg, boolean big, float r, float g, float b) {
        float v = dmg * (0.92f + rng.nextFloat() * 0.16f);
        trainTotal += v;
        trainLast = v;
        trainFlash = 0.2f;
        trainHits.add(new float[]{wallTime, v});
        if (trainHits.size() > 48) trainHits.remove(0);
        tmp.set(r, g, b, 1f);
        fx.damageNumber(DUMMY_X + rand(-4f, 4f), DUMMY_Y + 26f, String.valueOf(Math.round(v)), tmp, big);
        fx.impact(DUMMY_X + rand(-4f, 4f), DUMMY_Y + rand(-6f, 6f), tmp);
        game.audio.play("hit_enemy", 0.4f, 0.95f + rng.nextFloat() * 0.15f);
    }

    private float trainDps() {
        float since = Math.max(1f, Math.min(5f, wallTime - trainStart));
        float sum = 0f;
        for (float[] h : trainHits) if (wallTime - h[0] <= 5f) sum += h[1];
        return sum / since;
    }

    private void drawTrainingPanel(SpriteBatch batch) {
        float[] p = trainPanelRect();
        float px = p[0], py = p[1], pw = p[2];
        float mx = mouseLogicalX, my = mouseLogicalY;
        Draw.rect(batch, game.art.white, px, py, pw, p[3], tmp.set(0.055f, 0.045f, 0.075f, 0.90f));
        Draw.frame(batch, game.art.white, px, py, pw, p[3], 1f, tmp.set(0.9f, 0.72f, 0.46f, 0.48f));
        Draw.rect(batch, game.art.white, px + 1f, py + p[3] - 2f, pw - 2f, 1f, tmp.set(1f, 0.9f, 0.72f, 0.1f));
        text(batch, game.fonts.small, game.loc.t("train.title"), px + 12f, py + 76f, tmp.set(1f, 0.84f, 0.52f, 1f), true);

        // spell chips
        int spells = trainSpellCount();
        for (int i = 0; i < spells; i++) {
            SpellDef sp = trainSpellDef(i);
            if (sp == null) continue;
            float[] r = trainChipRect(i);
            boolean act = i == trainSpell;
            boolean hov = inRect(mx, my, r);
            Draw.rect(batch, game.art.white, r[0], r[1], r[2], r[3], act ? tmp.set(0.17f, 0.125f, 0.14f, 0.94f) : tmp.set(0.085f, 0.07f, 0.11f, 0.82f));
            Draw.frame(batch, game.art.white, r[0], r[1], r[2], r[3], 1f,
                    act ? tmp.set(1f, 0.82f, 0.46f, 0.85f) : (hov ? tmp.set(0.8f, 0.72f, 0.6f, 0.5f) : tmp.set(0.55f, 0.47f, 0.42f, 0.26f)));
            text(batch, game.fonts.tiny, (i + 1) + " · " + game.loc.t(sp.nameKey), r[0] + 7f, r[1] + r[3] - 7f,
                    act ? tmp.set(1f, 0.94f, 0.78f, 1f) : tmp.set(0.82f, 0.78f, 0.74f, 0.9f), false);
        }
        // end button
        float[] er = trainEndRect();
        boolean eh = inRect(mx, my, er);
        Draw.rect(batch, game.art.white, er[0], er[1], er[2], er[3], tmp.set(0.09f, 0.075f, 0.115f, 0.94f));
        Draw.frame(batch, game.art.white, er[0], er[1], er[2], er[3], 1f, tmp.set(1f, 0.84f, 0.5f, eh ? 0.95f : 0.65f));
        ctext(batch, game.fonts.small, game.loc.t("train.end"), er[0] + er[2] * 0.5f, er[1] + er[3] - 7f,
                tmp.set(1f, 0.93f, 0.78f, 1f), false);

        // mana bar + stats
        float frac = Math.max(0f, Math.min(1f, trainMana / trainMaxMana));
        Draw.rect(batch, game.art.white, px + 11f, py + 9f, 122f, 9f, tmp.set(0.03f, 0.025f, 0.045f, 0.95f));
        Draw.rect(batch, game.art.white, px + 12f, py + 10f, 120f, 7f, tmp.set(0.12f, 0.14f, 0.24f, 1f));
        if (frac > 0f) Draw.rect(batch, game.art.white, px + 12f, py + 10f, Math.max(1f, 120f * frac), 7f, tmp.set(0.35f, 0.6f, 0.9f, 1f));
        text(batch, game.fonts.small, game.loc.f("train.mana", Math.round(trainMana), Math.round(trainMaxMana)),
                px + 142f, py + 22f, tmp.set(0.82f, 0.84f, 0.9f, 0.9f), false);
        String stats = game.loc.f("train.stats", Math.round(trainLast), String.format(java.util.Locale.ROOT, "%.1f", trainDps()), Math.round(trainTotal));
        layout.setText(game.fonts.small, stats);
        text(batch, game.fonts.small, stats, px + pw - 12f - layout.width, py + 22f, tmp.set(0.96f, 0.9f, 0.8f, 0.96f), true);
        batch.setColor(Color.WHITE);
    }

    // =========================================================================
    // Window / fullscreen / cursor / screenshot helpers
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
        sceneRenderer.dispose();
        batch.dispose();
    }
}
