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
import com.learnmagic.data.RuneDef;
import com.learnmagic.data.SpellDef;
import com.learnmagic.data.SpellStage;
import com.learnmagic.gameplay.Items;
import com.learnmagic.gameplay.Loadout;
import com.learnmagic.gameplay.PlayerMods;
import com.learnmagic.gameplay.RuneMatcher;
import com.learnmagic.gameplay.RuneMods;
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
import com.learnmagic.sandbox.RuneDrawing;
import com.learnmagic.sandbox.SandboxScreen;
import com.learnmagic.sandbox.SandboxWorld;
import com.learnmagic.sandbox.WorldRenderer;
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

    // --- training hall: live practice with the same combat rules and HUD as the clearing ---
    // Both straw dummies can be hit. There is no start / finish: while the hero is in the hall he
    // fights with his real slots, spells, runes, dash and mana rules; stepping out ends it.
    private static final float[][] DUMMIES = {{204f, 190f}, {468f, 190f}};
    private static final float DUMMY_HIT_R = 15f;
    private final boolean trainingHall;
    private final WorldRenderer combatRenderer;
    private final Hud.CombatHud combatHud = new Hud.CombatHud();
    private PlayerMods trainMods = new PlayerMods();
    private float trainMana = 100f, trainMaxMana = 100f, manaDeniedFlash;
    private int activeSpell;
    private boolean trainCharging;
    private float trainCharge, trainChargeFull = 0.7f, trainChargeFx;
    private int trainChargeSpell;
    private final float[] dummyFlash = new float[2];
    private final ArrayList<Bolt> bolts = new ArrayList<>();
    private boolean prevRmb, prevSpace;
    private float dashCooldown, dashTimer, dashDirX, dashDirY, dashFxAccum;
    private float trainDemoQuick = 0.45f, trainDemoCharge = 1.3f, trainDemoRune = 3.0f;
    private int trainVolleySide = 1;
    private int demoTarget;
    private String trainToast;
    private float trainToastTimer;
    private final Color trainToastColor = new Color();

    private static final class Bolt {
        float x, y, vx, vy, life, dmg, expDmg, expRadius;
        boolean charged;
        TextureRegion region;
        float scale;
        /** Element colour of the spell that fired the bolt (trail, impact, blast). */
        float r = 1f, g = 0.62f, b = 0.24f;
        /** Dummies already hit (one bit per dummy) and how many more targets a rune lance passes through. */
        int hitMask, pierceLeft;
    }

    /** Weapon Tree "Сдвоенный взрыв" / Rune Tree "Второе кольцо": a delayed second detonation at the same spot. */
    private static final class DelayedBlast {
        float timer, x, y, radius, dmg, r, g, b;
    }
    private final ArrayList<DelayedBlast> delayedBlasts = new ArrayList<>();

    /** Ultimate wave rune rolling through the hall: the ring hits every dummy it reaches, once. */
    private static final class TrainWave {
        float x, y, maxRadius, speed, age, delay, damage, cr, cg, cb;
        int hitMask;
    }
    private final ArrayList<TrainWave> waves = new ArrayList<>();

    // combat rune tracing (keys 3/4 held), identical to the clearing
    private RuneDrawing runeDrawing;
    private int prevRuneHeld = -1;
    private float runeSparkAccum, waveSparkAccum;
    private RuneMatcher.Result lastRune;
    private String lastRuneId;
    private float lastRuneTimer;
    // --trainDemo autopilot: follows the active rune contour like the clearing demo pilot
    private int demoRuneSlot = -1;
    private float demoRuneDuration = 1.3f, demoJitter;

    private boolean devDialogOpened;
    private boolean devDialogChosen;
    private float devDialogTime;
    private String noticeSpeakerKey;
    private String noticeTextKey;
    private float noticeTimer;

    private InteriorMap.Prop hoverProp;
    private InteriorMap.Npc hoverNpc;
    private InteriorMap.WallDecor hoverWall;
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
        this.trainingHall = "training".equals(id);
        this.combatRenderer = trainingHall ? new WorldRenderer(game.art, fx) : null;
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
        if (trainingHall) {
            // the training hall is a live practice room: the hero is ready to fight from the first frame
            prevRmb = Gdx.input.isButtonPressed(Input.Buttons.RIGHT);
            prevSpace = Gdx.input.isKeyPressed(Input.Keys.SPACE);
            resetPractice();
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
            if (dialogue.isOpen()) {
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
        if (!paused && !journalOpen && !book.isOpen() && !dialogue.isOpen()
                && Gdx.input.isKeyJustPressed(Input.Keys.J)) {
            journalOpen = true;
            game.audio.play("ui_switch", 0.5f, 1.0f);
            prevLmb = lmb;
            clicked = false;
            scriptedClickFrame = false;
        }
        if (!paused && !journalOpen && !book.isOpen() && !dialogue.isOpen()
                && (Gdx.input.isKeyJustPressed(Input.Keys.F) || Gdx.input.isKeyJustPressed(Input.Keys.T))) {
            prevLmb = lmb;
            scriptedClickFrame = false;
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
            // while a rune is traced the world slows down, exactly like in the clearing
            float timeScale = trainingHall && runeDrawing != null ? runeDrawing.slow : 1f;
            updatePlayer(dt * timeScale);
            updateCamera(dt);
            updateMouseCoords();
            if (updateDialog(dt)) return; // opened the shop / the dark lands
            handleDialogueKeys();
            // the notice timer waits for the conversation to end: "Выучено: ..." stays on screen for its full time
            if (!dialogue.isOpen()) updateNotice(dt);
            if (trainingHall) {
                // live practice: the hero button, door, NPCs and props react to clicks, the rest is combat
                updateHover();
                if (updateTraining(dt, lmb, clicked)) return; // screen already switched and old screen disposed
            } else {
                if (handleMouse(lmb, clicked)) return; // exit / forge already switched the screen
                prevLmb = lmb && !scriptedClickFrame;
                scriptedClickFrame = false;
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
        if (trainingHall) {
            // the hall wears the battle HUD of the clearing: HP/MP panel, orb tray, slot bar, hero button
            if (!journalOpen) {
                fillCombatHud();
                hud.drawCombatHud(batch, combatHud, game.run, viewWidth, wallTime);
                if (!paused) hud.drawTreeButton(batch, game.loc, game.run, viewWidth, true, treeButtonHover(), wallTime);
            }
        } else if (!journalOpen) {
            hud.drawOrbsOnly(batch, game.run, game.run.elementId, wallTime, viewWidth);
            if (!book.isOpen()) hud.drawTreeButton(batch, game.loc, game.run, viewWidth, false, treeButtonHover(), wallTime);
        }
        if (book.isOpen()) {
            book.draw(batch, game, game.art.white, viewWidth, mouseLogicalX, mouseLogicalY, wallTime);
        } else if (journalOpen) {
            journal.draw(batch, game, viewWidth);
        } else {
            if (trainingHall && !paused) {
                // combat feedback, drawn like in the clearing
                if (lastRune != null && lastRuneTimer > 0f) {
                    hud.drawRuneReadout(batch, game.loc, game.data, lastRune, lastRuneId, Math.min(1f, lastRuneTimer / 0.45f));
                }
                if (trainToastTimer > 0f && trainToast != null && runeDrawing == null) {
                    hud.boxTextCentered(batch, game.fonts.small, trainToast, viewWidth * 0.5f, 84f,
                            tmp.set(trainToastColor.r, trainToastColor.g, trainToastColor.b, Math.min(1f, trainToastTimer / 0.4f)));
                }
            }
            if (dialogue.isOpen()) {
                dialogue.draw(batch, game, game.art.white, viewWidth, mouseLogicalX, mouseLogicalY, wallTime);
            } else if (noticeTimer > 0f && noticeSpeakerKey != null) {
                drawNotice(batch);
            }
            if (paused && !game.updateOverlay.isOpen()) {
                hud.drawPause(batch, game.loc, viewWidth, true, game.updates != null ? game.updates.availableBadge() : null);
            } else if (!paused && !dialogue.isOpen()) {
                drawTooltip(batch);
            }
        }
        if (game.updateOverlay.isOpen()) {
            game.updateOverlay.draw(batch, game.art.white, viewWidth);
            game.updateOverlay.drawCursor(batch, game.art.white);
        } else {
            if (game.updateOverlay.bannerVisible()) game.updateOverlay.drawBanner(batch, game.art.white, 10f, 320f);
            // in the training hall the aim reticle replaces the arrow while the fight is on
            if (!trainingHall || paused || journalOpen || dialogue.isOpen() || book.isOpen()) drawCursor(batch);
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
        if (trainingHall && dashTimer > 0f) {
            // dash toward the pointer: the same speed, cost and cooldown as in the clearing
            dashTimer -= dt;
            dashFxAccum += dt;
            while (dashFxAccum >= 0.022f) {
                dashFxAccum -= 0.022f;
                fx.dashDust(player.pos.x, player.pos.y + 5f, dashDirX, dashDirY);
            }
            float dashSpeed = SandboxWorld.DASH_SPEED * trainMods.weapon.dashDistanceMul();
            map.colliders.slideMove(player.pos, dashDirX * dashSpeed * dt, dashDirY * dashSpeed * dt, player.radius);
            if (dashTimer <= 0f) dashTimer = 0f;
            player.moving = false;
            player.animDir = player.facingDir;
            return;
        }
        float speed = player.speed;
        if (trainingHall) {
            if (trainCharging) speed *= 0.62f;
            if (runeDrawing != null) speed *= 0.45f;
        }
        if (player.moving) {
            player.walkTime += dt;
            player.animDir = dirFrom(mx, my);
            player.facingDir = player.animDir;
            map.colliders.slideMove(player.pos, mx * speed * dt, my * speed * dt, player.radius);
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

    private boolean nearWall(InteriorMap.WallDecor w) {
        return map.dist(player.pos.x, player.pos.y, w.x, w.y + 8f) <= 46f;
    }

    private boolean nearExit() {
        return map.doorTrigger.contains(player.pos.x, player.pos.y)
                || map.dist(player.pos.x, player.pos.y, map.doorX, 18f) <= 50f;
    }

    private boolean hoverInRange() {
        if (hoverNpc != null) return nearNpc(hoverNpc);
        if (hoverProp != null) return nearProp(hoverProp);
        if (hoverWall != null) return nearWall(hoverWall);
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

    /** True when the HUD hero button is hovered and clickable right now (under HP/MP in the training hall). */
    private boolean treeButtonHover() {
        return !paused && !journalOpen && !book.isOpen() && !dialogue.isOpen() && !game.updateOverlay.isOpen()
                && hud.treeButtonHover(mouseLogicalX, mouseLogicalY, viewWidth, trainingHall);
    }

    /** Recomputes what the pointer is over; the HUD hero button swallows the pointer completely. */
    private void updateHover() {
        hoverProp = null;
        hoverNpc = null;
        hoverWall = null;
        hoverExit = false;
        if (dialogue.isOpen()) return;
        if (hud.treeButtonHover(mouseLogicalX, mouseLogicalY, viewWidth, trainingHall)) return;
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
            for (int i = map.wallDecor.size - 1; i >= 0; i--) {
                InteriorMap.WallDecor w = map.wallDecor.get(i);
                if (!w.clickable) continue;
                if (mouseWorldX > w.x - w.halfW && mouseWorldX < w.x + w.halfW
                        && mouseWorldY > w.y - 2f && mouseWorldY < w.y + w.height) {
                    hoverWall = w;
                    break;
                }
            }
        }
        if (hoverNpc == null && hoverProp == null && hoverWall == null) {
            hoverExit = Math.abs(mouseWorldX - map.doorX) <= 24f && mouseWorldY <= 34f && mouseWorldY >= 0f;
        }
    }

    /** Hover + click interaction of the peaceful rooms. Returns true when the door / a prop led to another screen. */
    private boolean handleMouse(boolean lmb, boolean clicked) {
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
            hoverWall = null;
            hoverExit = false;
            return false;
        }
        updateHover();
        boolean handled = false;
        if (clicked) {
            if (hud.treeButtonHover(mouseLogicalX, mouseLogicalY, viewWidth, false)) {
                // the HUD hero button swallows the pointer: no world target / tooltip underneath it
                openHero(TreeScreen.TAB_SUMMARY, TreeScreen.DESK_NONE);
                return true;
            }
            if (hoverExit && nearExit()) {
                exitToTown();
                return true;
            }
            if (hoverNpc != null && nearNpc(hoverNpc)) {
                openDialog(hoverNpc);
            } else if (hoverProp != null && nearProp(hoverProp)) {
                if (interactProp(hoverProp)) return true;
            } else if (hoverWall != null && nearWall(hoverWall)) {
                interactWall(hoverWall);
            } else if (hoverNpc != null || hoverProp != null || hoverWall != null || hoverExit) {
                game.audio.play("ui_switch", 0.3f, 0.55f); // too far away: muted click
            }
        }
        return handled;
    }

    /** Clicks a prop: opens the matching screen (returns true when the screen switched) or shows its notice. */
    private boolean interactProp(InteriorMap.Prop p) {
        if ("forge_runeplate".equals(p.name)) {
            // the rune plate opens the Sigil Forge
            game.run.save();
            game.audio.play("ui_switch", 0.6f, 1.1f);
            game.switchScreen(new SigilForgeScreen(game, options, player.pos.x, player.pos.y));
            return true;
        }
        if ("forge_crucible".equals(p.name)) {
            // the crucible opens the Orb Crucible: the only place where orbs are fused into other orbs
            game.run.save();
            game.audio.play("ui_switch", 0.6f, 1.1f);
            game.switchScreen(new OrbCrucibleScreen(game, options, player.pos.x, player.pos.y));
            return true;
        }
        if ("lib_pedestal".equals(p.name)) {
            // the glowing book opens the Book of Knowledge overlay
            game.audio.play("ui_switch", 0.5f, 1.05f);
            book.openBook(game);
            return false;
        }
        if (p.name != null && p.name.startsWith("chest_")) {
            openChest(p.name, p);
            return false;
        }
        if ("desk_weapon".equals(p.name)) {
            openDesk(false, p);
            return true;
        }
        if ("desk_rune".equals(p.name)) {
            openDesk(true, p);
            return true;
        }
        if ("school_altar".equals(p.name)) {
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
        if ("shop_barrel".equals(p.name)) {
            // Marta lets the hero take one apple from the barrel per run
            if (game.run.hasFlag("treat_apple")) {
                game.audio.play("ui_switch", 0.35f, 0.7f);
                showNotice(p, "prop.barrel.taken", null, 4.6f);
            } else if (!Items.add(game.run, "apple")) {
                game.audio.play("ui_switch", 0.3f, 0.55f);
                noticeSpeakerKey = "prop.barrel.name";
                noticeTextKey = "notice.chest.full";
                noticeTextOverride = null;
                noticeTimer = 4.6f;
            } else {
                game.run.setFlag("treat_apple");
                game.run.save();
                game.audio.play("orb_power", 0.6f, 1.12f);
                for (int i = 0; i < 10; i++) {
                    fx.ambient(p.x + rand(-10f, 10f), p.y + 18f + rand(-6f, 8f), rand(-18f, 18f), rand(16f, 34f),
                            rand(0.4f, 0.8f), 2f, 1f, 0.7f, 0.36f, 0.95f, true);
                }
                showNotice(p, null, game.loc.f("notice.chest.found", game.loc.t(Items.byId("apple").nameKey)), 4.6f);
            }
            return false;
        }
        if (propReaction(p)) {
            showNotice(p, p.noticeKey, null, 4.6f);
            return false;
        }
        if ("school_cabinet".equals(p.name)) {
            RunState r = game.run;
            String text = game.loc.f("prop.cabinet.notice2",
                    r.elementOrbs[0], r.elementOrbs[1], r.elementOrbs[2], r.elementOrbs[3], r.powerOrbs);
            if (r.darkOrbs > 0) text += game.loc.f("prop.cabinet.dark", r.darkOrbs);
            showNotice(p, null, text, 6.0f);
            return false;
        }
        showNotice(p, p.noticeKey, null, 4.6f);
        return false;
    }

    private void showNotice(InteriorMap.Prop p, String textKey, String override, float time) {
        noticeSpeakerKey = p.nameKey;
        noticeTextKey = textKey;
        noticeTextOverride = override;
        noticeTimer = time;
        game.audio.play("ui_switch", 0.5f, 0.9f);
    }

    /**
     * Small living reactions of the interactive props (particles + sound); the text comes from the
     * prop's notice. Returns true when the prop is one of these hand-made interactions.
     */
    private boolean propReaction(InteriorMap.Prop p) {
        switch (p.name) {
            case "shop_cat": {
                for (int i = 0; i < 6; i++) {
                    fx.ambient(p.x + rand(-8f, 8f), p.y + rand(8f, 18f), rand(-8f, 8f), rand(14f, 26f),
                            rand(0.6f, 1.0f), 2f, 1f, 0.55f, 0.6f, 0.95f, true);
                }
                return true;
            }
            case "forge_quench": {
                // a splash of steam out of the quench barrel
                for (int i = 0; i < 10; i++) {
                    fx.ambient(p.x + rand(-8f, 8f), p.y + 22f, rand(-6f, 6f), rand(12f, 24f), rand(0.9f, 1.6f), 3f,
                            0.78f, 0.82f, 0.9f, 0.42f, false);
                }
                for (int i = 0; i < 6; i++) {
                    fx.ambient(p.x + rand(-6f, 6f), p.y + 22f, rand(-20f, 20f), rand(30f, 52f), rand(0.2f, 0.4f), 1.4f,
                            0.7f, 0.9f, 1f, 0.9f, true);
                }
                return true;
            }
            case "forge_coalpit": {
                // the coals flare up with a handful of embers
                for (int i = 0; i < 14; i++) {
                    fx.ambient(p.x + rand(-12f, 12f), p.y + 10f, rand(-16f, 16f), rand(26f, 60f), rand(0.5f, 0.9f), 1.6f,
                            1f, rand(0.5f, 0.82f), 0.28f, 0.95f, true);
                }
                game.audio.play("cast_quick", 0.3f, 0.6f);
                return true;
            }
            case "forge_grindstone": {
                // a fan of sparks from the wheel
                for (int i = 0; i < 12; i++) {
                    fx.ambient(p.x + rand(-4f, 6f), p.y + 16f, rand(18f, 56f), rand(4f, 30f), rand(0.3f, 0.6f), 1.4f,
                            1f, rand(0.62f, 0.86f), 0.34f, 0.95f, true);
                }
                return true;
            }
            case "lib_globe": {
                for (int i = 0; i < 8; i++) {
                    fx.ambient(p.x + rand(-12f, 12f), p.y + rand(16f, 30f), rand(-10f, 10f), rand(8f, 20f), rand(0.5f, 0.9f), 1.6f,
                            0.78f, 0.72f, 1f, 0.85f, true);
                }
                return true;
            }
            case "school_hearth": {
                for (int i = 0; i < 12; i++) {
                    fx.ambient(p.x + rand(-14f, 14f), p.y + 26f + rand(-6f, 8f), rand(-8f, 8f), rand(18f, 40f), rand(0.5f, 0.9f), 1.8f,
                            1f, rand(0.55f, 0.8f), 0.3f, 0.9f, true);
                }
                return true;
            }
            case "train_sandbag": {
                tmp.set(1f, 0.86f, 0.55f, 1f);
                fx.impact(p.x + rand(-4f, 4f), p.y + 20f, tmp);
                fx.ambient(p.x + rand(-6f, 6f), p.y + 22f, rand(-10f, 10f), rand(8f, 20f), rand(0.4f, 0.7f), 2f, 0.86f, 0.76f, 0.56f, 0.8f, false);
                return true;
            }
            default:
                return false;
        }
    }

    /** Wall-mounted notes (the school chalk board): same tooltip and notice language as props. */
    private void interactWall(InteriorMap.WallDecor w) {
        noticeSpeakerKey = w.nameKey;
        noticeTextKey = w.noticeKey;
        noticeTextOverride = null;
        noticeTimer = 4.6f;
        game.audio.play("ui_switch", 0.5f, 0.9f);
    }

    /**
     * One-time loot chests of the interiors: the find goes straight into the bag and the chest
     * stays open. Unknown or full cases are explained in a notice.
     */
    private void openChest(String chestName, InteriorMap.Prop chest) {
        String item = "chest_forge".equals(chestName) ? "crystal_focus"
                : ("chest_training".equals(chestName) ? "warden_coat" : "rune_striders");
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
        if (trainingHall && combatRenderer != null) {
            if (runeDrawing != null) combatRenderer.drawRuneGlow(batch, runeDrawing);
            for (TrainWave w : waves) {
                if (w.delay > 0f) continue;
                float r = Math.min(w.maxRadius, w.speed * w.age);
                combatRenderer.drawWaveRing(batch, w.x, w.y, r, Math.min(1f, w.age * w.speed / w.maxRadius), w.cr, w.cg, w.cb);
            }
            // dummy hit flashes + projectile halos
            for (int i = 0; i < DUMMIES.length; i++) {
                if (dummyFlash[i] > 0f) {
                    float a = Math.min(1f, dummyFlash[i] / 0.2f);
                    batch.setColor(1f, 0.66f, 0.32f, 0.5f * a);
                    batch.draw(game.art.glow, DUMMIES[i][0] - 26f, DUMMIES[i][1] - 26f, 52f, 52f);
                }
            }
            for (Bolt b : bolts) {
                float s = b.charged ? 30f : 20f;
                batch.setColor(1f, 0.62f, 0.3f, 0.5f);
                batch.draw(game.art.glow, b.x - s * 0.5f, b.y - s * 0.5f, s, s);
            }
            if (trainCharging) {
                float pr = Math.min(1f, trainCharge / Math.max(0.05f, trainChargeFull));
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
        if (trainingHall && trainCharging) {
            float pr = Math.min(1f, trainCharge / Math.max(0.05f, trainChargeFull));
            Draw.pixelCircle(batch, game.art.white, Math.round(player.pos.x), Math.round(player.pos.y + 8f), 10f + 8f * pr, 2,
                    tmp.set(1f, 0.86f, 0.52f, 0.6f + 0.35f * pr));
        }
        if (trainingHall && runeDrawing != null && combatRenderer != null) combatRenderer.drawRuneOverlay(batch, runeDrawing);
        batch.setColor(Color.WHITE);
        fx.drawText(batch);
        if (!book.isOpen() && !journalOpen) drawHoverHighlight(batch);
        // cozy vignette framing the room
        batch.setColor(1f, 1f, 1f, 0.62f);
        batch.draw(game.art.vignette, camX - halfW, camY - halfH, halfW * 2f, halfH * 2f);
        batch.setColor(Color.WHITE);
        // the clearing's aim reticle while the practice is on (replaces the arrow cursor)
        if (trainingHall && combatRenderer != null && !paused && !journalOpen && !book.isOpen() && !dialogue.isOpen()
                && !game.updateOverlay.isOpen()) {
            drawCombatReticle(batch);
        }
    }

    /** Aim reticle of the clearing: element colour, charge ring, blast preview, crisp dot while tracing. */
    private void drawCombatReticle(SpriteBatch batch) {
        boolean tracing = runeDrawing != null;
        Color c = new Color(1f, 0.72f, 0.38f, 1f);
        boolean charging = false;
        float progress = 0f;
        SpellDef sp = activeSpellDef();
        if (trainCharging) {
            charging = true;
            c.set(1f, 0.9f, 0.62f, 1f);
            progress = Math.min(1f, trainCharge / Math.max(0.05f, trainChargeFull));
        } else if (sp != null) {
            ElementDef el = game.data.visual(sp.element);
            c.set(Colors.hex(el.color));
        }
        if (!tracing && sp != null && "blast".equals(sp.archetype)) {
            boolean chargingThis = trainCharging && trainChargeSpell == activeSpell;
            float pr = chargingThis ? progress : 1f;
            float radius;
            float maxRange;
            if (chargingThis) {
                float power = 0.55f + 0.45f * pr;
                radius = sp.charged.radius * (0.82f + 0.18f * power);
                maxRange = sp.charged.range;
            } else {
                radius = sp.quick.radius;
                maxRange = sp.quick.range;
            }
            combatRenderer.drawBlastPreview(batch, player.pos.x, player.pos.y + 7f, mouseWorldX, mouseWorldY, radius, maxRange, pr, chargingThis, c);
        }
        combatRenderer.drawAimReticle(batch, mouseWorldX, mouseWorldY, c, charging, progress, tracing);
    }

    // =========================================================================
    // Hover highlight, markers, tooltip, dialogue, notice, cursor
    // =========================================================================

    private void drawHoverHighlight(SpriteBatch batch) {
        float pulse = 0.75f + 0.25f * MathUtils.sin(wallTime * 6f);
        Color thin = tmp.set(1f, 0.86f, 0.56f, 0.34f + 0.16f * pulse);
        boolean hn = hoverNpc != null && nearNpc(hoverNpc);
        boolean hp = hoverProp != null && nearProp(hoverProp);
        boolean hw = hoverWall != null && nearWall(hoverWall);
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
        for (InteriorMap.WallDecor w : map.wallDecor) {
            if (!w.clickable || !nearWall(w)) continue;
            int x0 = Math.round(w.x - w.halfW);
            int y0 = Math.round(w.y - 2f);
            int x1 = Math.round(w.x + w.halfW);
            int y1 = Math.min(Math.round(w.y + w.height), viewTop - 4);
            if (hw && w == hoverWall) {
                bracket(batch, x0 - 3, y0 - 2, x1 + 3, y1 + 3, tmp.set(1f, 0.84f, 0.5f, 0.72f + 0.28f * pulse));
            } else {
                Draw.frame(batch, game.art.white, x0 - 1, y0 - 1, (x1 - x0) + 2, (y1 - y0) + 2, 1f, thin);
            }
            drawInteractSpark(batch, w.x, Math.min(w.y + w.height + 9f, viewTop - 12f));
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
        } else if (hoverWall != null) {
            nameKey = hoverWall.nameKey;
            actionKey = hoverWall.actionKey;
            inRange = nearWall(hoverWall);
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
    // Training hall: live practice with the combat rules and HUD of the clearing
    // =========================================================================

    /** (Re)starts the live practice of the hall: full mana, clean field, fresh build modifiers. */
    private void resetPractice() {
        trainMods = PlayerMods.compute(game.run);
        trainMaxMana = 100f + Math.max(0, game.run.bonusMaxMana) + trainMods.maxMana;
        trainMana = trainMaxMana;
        activeSpell = 0;
        trainCharging = false;
        trainCharge = 0f;
        trainChargeFx = 0f;
        runeDrawing = null;
        prevRuneHeld = -1;
        lastRune = null;
        lastRuneTimer = 0f;
        manaDeniedFlash = 0f;
        trainToast = null;
        trainToastTimer = 0f;
        dashCooldown = 0f;
        dashTimer = 0f;
        delayedBlasts.clear();
        waves.clear();
        bolts.clear();
        dummyFlash[0] = dummyFlash[1] = 0f;
        trainDemoQuick = 0.45f;
        trainDemoCharge = 1.3f;
        trainDemoRune = 3.0f;
        demoTarget = 0;
        demoRuneSlot = -1;
    }

    private String spellId(int slot) {
        String[] ids = Loadout.spellIds(game.run, game.data);
        return slot >= 0 && slot < ids.length ? ids[slot] : null;
    }

    private String runeId(int slot) {
        String[] ids = Loadout.runeIds(game.run, game.data);
        return slot >= 0 && slot < ids.length ? ids[slot] : null;
    }

    private SpellDef activeSpellDef() {
        String id = spellId(activeSpell);
        return id == null ? null : game.data.spell(id);
    }

    /** Full charge time of the spell's charged form with the current cast speed bonuses (same as in the clearing). */
    private float chargeTime(SpellDef spell) {
        return Math.max(0.05f, spell.charged.chargeTime / trainMods.castSpeedMul());
    }

    private void denyMana() {
        manaDeniedFlash = 0.45f;
        trainToast = game.loc.t("ui.notEnoughMana");
        trainToastColor.set(1f, 0.48f, 0.42f, 1f);
        trainToastTimer = 1.7f;
        game.audio.play("ui_switch", 0.6f, 0.55f);
    }

    private void ritualNotice() {
        noticeSpeakerKey = "prop.altar.name";
        noticeTextKey = "notice.ritual.training";
        noticeTextOverride = null;
        noticeTimer = 5.0f;
        game.audio.play("ui_switch", 0.3f, 0.55f);
    }

    /** The hall's HUD state for the shared battle HUD (HP/MP panel, orb tray, slot bar). */
    private void fillCombatHud() {
        combatHud.reset();
        combatHud.hp = combatHud.maxHp = 100f + Math.max(0, game.run.bonusMaxHp) + trainMods.maxHp;
        combatHud.mana = trainMana;
        combatHud.maxMana = trainMaxMana;
        combatHud.manaDeniedFlash = manaDeniedFlash;
        combatHud.spellIds[0] = spellId(0);
        combatHud.spellIds[1] = spellId(1);
        combatHud.runeIds[0] = runeId(0);
        combatHud.runeIds[1] = runeId(1);
        combatHud.activeSpell = activeSpell;
        combatHud.charging = trainCharging;
        combatHud.chargingSpell = trainChargeSpell;
        combatHud.chargeElapsed = trainCharge;
        combatHud.chargeFull = trainChargeFull;
        combatHud.tracingSlot = runeDrawing != null ? runeDrawing.slot : -1;
        combatHud.manaCostMul = trainMods.manaCostMul();
    }

    /** Clicks the hero button / door / NPC / props, then runs the combat frame of the hall. */
    private boolean updateTraining(float realDt, boolean lmb, boolean clicked) {
        boolean switched = updateTrainingFrame(realDt, lmb, clicked);
        prevLmb = lmb && !scriptedClickFrame;
        scriptedClickFrame = false;
        return switched;
    }

    private boolean updateTrainingFrame(float realDt, boolean lmb, boolean clicked) {
        if (dialogue.isOpen()) {
            if (clicked) {
                if (dialogue.isChoosing()) {
                    int hov = dialogue.hoverOption(game, mouseLogicalX, mouseLogicalY, viewWidth);
                    if (hov >= 0) dialogue.choose(game, hov);
                } else {
                    dialogue.advance(game);
                }
            }
            return false;
        }
        boolean consumed = false;
        if (clicked) {
            if (hud.treeButtonHover(mouseLogicalX, mouseLogicalY, viewWidth, true)) {
                openHero(TreeScreen.TAB_SUMMARY, TreeScreen.DESK_NONE);
                return true;
            }
            if (hoverExit && nearExit()) {
                exitToTown();
                return true;
            }
            if (hoverNpc != null && nearNpc(hoverNpc)) {
                openDialog(hoverNpc);
                consumed = true;
            } else if (hoverProp != null && nearProp(hoverProp)) {
                if (interactProp(hoverProp)) return true;
                consumed = true;
            } else if (hoverWall != null && nearWall(hoverWall)) {
                interactWall(hoverWall);
                consumed = true;
            } else if (hoverNpc != null || hoverProp != null || hoverWall != null || hoverExit) {
                game.audio.play("ui_switch", 0.3f, 0.55f); // too far away: muted click
                consumed = true;
            }
        }
        updateCombat(realDt, lmb, clicked && !consumed && !scriptedClickFrame);
        return false;
    }

    /** One frame of the clearing's combat rules inside the training hall. */
    private void updateCombat(float realDt, boolean lmb, boolean castClick) {
        boolean rmb = Gdx.input.isButtonPressed(Input.Buttons.RIGHT);
        boolean space = Gdx.input.isKeyPressed(Input.Keys.SPACE);
        boolean rmbPress = rmb && !prevRmb;
        boolean spacePress = space && !prevSpace;
        prevRmb = rmb;
        prevSpace = space;
        float dt = realDt * (runeDrawing != null ? runeDrawing.slow : 1f);

        if (Gdx.input.isKeyJustPressed(Input.Keys.NUM_1) || Gdx.input.isKeyJustPressed(Input.Keys.NUMPAD_1)) activeSpell = 0;
        if ((Gdx.input.isKeyJustPressed(Input.Keys.NUM_2) || Gdx.input.isKeyJustPressed(Input.Keys.NUMPAD_2)) && spellId(1) != null) {
            activeSpell = 1;
        }
        // mana: only passive regeneration, exactly like the clearing
        trainMana = Math.min(trainMaxMana, trainMana + 11f * trainMods.manaRegenMul() * dt);
        manaDeniedFlash = Math.max(0f, manaDeniedFlash - realDt);
        if (trainToastTimer > 0f) trainToastTimer = Math.max(0f, trainToastTimer - realDt);
        if (lastRuneTimer > 0f) lastRuneTimer = Math.max(0f, lastRuneTimer - realDt);
        for (int i = 0; i < DUMMIES.length; i++) dummyFlash[i] = Math.max(0f, dummyFlash[i] - dt);
        dashCooldown = Math.max(0f, dashCooldown - dt);

        // aim + facing
        float ax = mouseWorldX - player.pos.x;
        float ay = mouseWorldY - (player.pos.y + 8f);
        if (ax * ax + ay * ay > 1f) {
            player.facing = MathUtils.atan2(ay, ax);
            player.facingDir = dirFrom(MathUtils.cos(player.facing), MathUtils.sin(player.facing));
        }

        // dash toward the pointer (Space): spends mana and respects the Weapon Tree
        if (spacePress && dashCooldown <= 0f && dashTimer <= 0f && runeDrawing == null) {
            float dashCost = SandboxWorld.DASH_COST * trainMods.manaCostMul();
            if (trainMana + 1e-3f < dashCost) {
                denyMana();
            } else {
                float dx = mouseWorldX - player.pos.x;
                float dy = mouseWorldY - (player.pos.y + 6f);
                float len = (float) Math.sqrt(dx * dx + dy * dy);
                if (len < 2f) {
                    dx = MathUtils.cos(player.facing);
                    dy = MathUtils.sin(player.facing);
                    len = 1f;
                }
                trainMana -= dashCost;
                dashDirX = dx / len;
                dashDirY = dy / len;
                dashTimer = SandboxWorld.DASH_TIME;
                dashCooldown = SandboxWorld.DASH_COOLDOWN * trainMods.weapon.dashCooldownMul();
                dashFxAccum = 0f;
                game.audio.play("dash", 0.8f, 0.95f + rng.nextFloat() * 0.1f);
                fx.dashDust(player.pos.x, player.pos.y + 5f, dashDirX, dashDirY);
            }
        }

        // ---- combat rune tracing (keys 3/4 held), identical to the clearing ----
        int held = -1;
        if (runeDrawing == null) {
            if (Gdx.input.isKeyPressed(Input.Keys.NUM_3) || Gdx.input.isKeyPressed(Input.Keys.NUMPAD_3)) held = 0;
            else if (Gdx.input.isKeyPressed(Input.Keys.NUM_4) || Gdx.input.isKeyPressed(Input.Keys.NUMPAD_4)) held = 1;
            if (options.trainDemo) {
                trainDemoRune -= realDt;
                RuneDef demoRune = runeId(0) != null ? game.data.rune(runeId(0)) : null;
                if (trainDemoRune <= 0f && demoRune != null && trainMana >= demoRune.manaCost * trainMods.manaCostMul()) {
                    trainDemoRune = 6.5f;
                    demoRuneSlot = 0;
                    demoJitter = wallTime * 3.1f;
                    // aim the captured rune direction at the left dummy
                    player.facing = MathUtils.atan2(DUMMIES[0][1] - (player.pos.y + 7f), DUMMIES[0][0] - player.pos.x);
                    player.facingDir = dirFrom(MathUtils.cos(player.facing), MathUtils.sin(player.facing));
                    demoRuneDuration = MathUtils.clamp(demoRune.timeLimit * trainMods.runes.traceTimeMul() * 0.55f, 1.25f, 1.7f);
                    held = 0;
                }
            }
            if (held >= 0 && held < 2 && runeId(held) != null && held != prevRuneHeld) startRune(held);
            // before the ritual there is nothing to cast: a click reminds about the Altar of the Elements
            if (castClick && held < 0) {
                SpellDef sp = activeSpellDef();
                if (sp == null) {
                    if (!game.run.elementChosen) ritualNotice();
                } else if (!trainCharging && trainMana + 1e-3f >= sp.quick.manaCost * trainMods.manaCostMul()) {
                    castSpell(sp, false, 1f, mouseWorldX, mouseWorldY);
                } else if (!trainCharging) {
                    denyMana();
                }
            }
        } else {
            RuneDrawing rd = runeDrawing;
            boolean pointer = lmb;
            if (options.trainDemo && demoRuneSlot >= 0) {
                // dev autopilot: the pointer follows the rune contour like the clearing demo pilot
                float progress = Math.min(1f, (rd.elapsed + realDt) / demoRuneDuration);
                float[] pt = WorldRenderer.pointOnPolyline(rd.rune.glyph, progress);
                mouseWorldX = rd.worldX(pt[0] + MathUtils.sin(progress * 23f + demoJitter) * 0.012f);
                mouseWorldY = rd.worldY(pt[1] + MathUtils.cos(progress * 19f + demoJitter) * 0.012f);
                held = demoRuneSlot;
                pointer = progress < 1f;
                if (!pointer) {
                    demoRuneSlot = -1;
                    held = -1;
                }
            } else if (options.trainDemo) {
                demoRuneSlot = -1;
            }
            if (rd.lmbEngaged && !pointer) {
                // LMB released after being held: the rune is evaluated
                finishRune();
            } else {
                if (pointer) {
                    rd.lmbEngaged = true;
                    int before = rd.points.size();
                    rd.addPointer(mouseWorldX, mouseWorldY, false);
                    if (rd.started && rd.points.size() > before) {
                        runeSparkAccum += realDt;
                        while (runeSparkAccum >= 0.025f) {
                            runeSparkAccum -= 0.025f;
                            fx.runeSpark(mouseWorldX, mouseWorldY, Colors.EMBER);
                        }
                    }
                }
                rd.elapsed += realDt;
                if (held != rd.slot || rd.elapsed >= rd.timeLimit) finishRune();
            }
        }
        prevRuneHeld = held;

        // ---- spells (1/2 select, LMB quick cast, RMB hold for a charged cast) ----
        if (options.trainDemo) {
            // scripted practice for screenshots: quick bolts + charged blasts alternating between both dummies
            trainMana = trainMaxMana;
            trainDemoQuick -= realDt;
            if (trainDemoQuick <= 0f) {
                trainDemoQuick = 0.55f;
                if (runeDrawing == null) {
                    activeSpell = 0;
                    SpellDef sp = activeSpellDef();
                    if (sp != null) castSpell(sp, false, 1f, DUMMIES[demoTarget][0], DUMMIES[demoTarget][1] + rand(-4f, 4f));
                    demoTarget = 1 - demoTarget;
                }
            }
            trainDemoCharge -= realDt;
            if (trainDemoCharge <= 0f) {
                trainDemoCharge = 2.4f;
                if (runeDrawing == null) {
                    activeSpell = spellId(1) != null ? 1 : 0;
                    SpellDef sp = activeSpellDef();
                    if (sp != null) {
                        castSpell(sp, true, 1f, DUMMIES[1 - demoTarget][0] + rand(-10f, 10f), DUMMIES[1 - demoTarget][1] + rand(-6f, 6f));
                    }
                    activeSpell = 0;
                }
            }
            trainCharging = false;
        } else if (runeDrawing == null) {
            if (trainCharging) {
                SpellDef spell = activeSpellDef();
                if (trainChargeSpell != activeSpell || spell == null) {
                    trainCharging = false;
                } else if (rmb && !hud.treeButtonHover(mouseLogicalX, mouseLogicalY, viewWidth, true)) {
                    trainCharge += dt;
                    trainChargeFull = chargeTime(spell);
                    trainChargeFx += dt;
                    ElementDef el = game.data.visual(spell.element);
                    Color c = Colors.hex(el.color);
                    float fx0 = player.pos.x + MathUtils.cos(player.facing) * 8f;
                    float fy0 = player.pos.y + 8f + MathUtils.sin(player.facing) * 8f;
                    while (trainChargeFx >= 0.035f) {
                        trainChargeFx -= 0.035f;
                        fx.chargeMote(player.pos.x, player.pos.y + 8f, fx0, fy0, c);
                    }
                } else {
                    trainCharging = false;
                    float power = 0.55f + 0.45f * Math.min(1f, trainCharge / Math.max(0.05f, trainChargeFull));
                    castSpell(spell, true, power, mouseWorldX, mouseWorldY);
                }
            }
            if (rmbPress && !trainCharging) {
                SpellDef spell = activeSpellDef();
                if (spell == null) {
                    if (!game.run.elementChosen) ritualNotice();
                } else if (trainMana + 1e-3f < spell.charged.manaCost * trainMods.manaCostMul()) {
                    denyMana();
                } else {
                    trainCharging = true;
                    trainChargeSpell = activeSpell;
                    trainCharge = 0f;
                    trainChargeFx = 0f;
                    trainChargeFull = chargeTime(spell);
                    game.audio.play("charge_up", 0.55f, 0.95f + rng.nextFloat() * 0.1f);
                }
            }
        }

        updateBolts(dt);
        updateWaves(dt);
        updateDelayedBlasts(dt);
    }

    private void startRune(int slot) {
        RuneDef rune = game.data.rune(runeId(slot));
        float manaCost = rune.manaCost * trainMods.manaCostMul();
        if (trainMana + 1e-3f < manaCost) {
            denyMana();
            return;
        }
        trainMana -= manaCost;
        trainCharging = false;
        runeSparkAccum = 0f;
        // the big rune overlay stays clear of the HUD strip (bottom) and the top edge of the room
        float half = SandboxWorld.RUNE_SIZE * 0.5f;
        float halfViewW = viewWidth * 0.5f;
        float minX = camX - halfViewW + 28f + half;
        float maxX = camX + halfViewW - 28f - half;
        float minY = 66f + half;
        float maxY = VIEW_H - 28f - half;
        float ox = MathUtils.clamp(player.pos.x, minX, Math.max(minX, maxX));
        float oy = MathUtils.clamp(player.pos.y + SandboxWorld.RUNE_OFFSET_Y, minY, Math.max(minY, maxY));
        RuneMods rm = trainMods.runes;
        runeDrawing = new RuneDrawing(rune, slot, ox, oy, SandboxWorld.RUNE_SIZE, MathUtils.cos(player.facing), MathUtils.sin(player.facing),
                rune.timeLimit * rm.traceTimeMul(), rm.threshold(rune.threshold), rm.traceSlow());
        game.audio.play("rune_draw", 0.9f, 1f);
    }

    private void finishRune() {
        RuneDrawing rd = runeDrawing;
        if (rd == null) return;
        runeDrawing = null;
        RuneMatcher.Result result = RuneMatcher.evaluate(rd.rune.glyph, rd.normalizedPath(), rd.elapsed, rd.timeLimit, rd.threshold);
        // the readout and the effect both use the effective power (Rune Tree "perfect stroke" included)
        if (result.success) result.power = trainMods.runes.runePower(result.power);
        lastRune = result;
        lastRuneId = rd.rune.id;
        lastRuneTimer = 2.8f;
        float cx = player.pos.x;
        float cy = player.pos.y + 10f;
        if (result.success) {
            game.audio.play("rune_success", 1f, 1f);
            fx.runeSuccess(cx, cy, Colors.EMBER);
            applyRuneEffect(rd, result.power);
        } else {
            game.audio.play("rune_fail", 0.9f, 1f);
            fx.runeFail(cx, cy);
        }
    }

    /** The same rune effects as in the clearing, aimed at the two straw dummies. */
    private void applyRuneEffect(RuneDrawing rd, float power) {
        RuneDef r = rd.rune;
        ElementDef el = game.data.visual(r.element);
        Color color = Colors.hex(el.color);
        RuneMods rm = trainMods.runes;
        float radius = r.radius * trainMods.radiusMul();
        if ("lance".equals(r.archetype)) {
            float dmg = r.damage * power * trainMods.damageMul() * rm.lanceDmgMul();
            float speed = r.speed * rm.lanceSpeedMul();
            float life = r.lifetime * rm.lanceLifeMul();
            spawnLance(rd, 0f, speed, life, dmg, color, 1f);
            if (rm.tripleLance) {
                spawnLance(rd, 0.105f, speed, life, dmg * 0.55f, color, 0.9f);
                spawnLance(rd, -0.105f, speed, life, dmg * 0.55f, color, 0.9f);
            }
        } else if ("nova".equals(r.archetype)) {
            float dmg = r.damage * power * trainMods.damageMul() * rm.novaDmgMul() * (rm.secondNova ? 1.2f : 1f);
            float nRadius = radius * rm.novaRadiusMul();
            float nx = player.pos.x, ny = player.pos.y + 6f;
            explodeAt(nx, ny, nRadius, dmg, color.r, color.g, color.b);
            if (rm.secondNova) addDelayedBlast(nx, ny, nRadius, dmg * 0.5f, 0.32f, color.r, color.g, color.b);
        } else if ("wave".equals(r.archetype)) {
            float wDmg = r.damage * power * trainMods.damageMul() * rm.waveDmgMul();
            float wRadius = radius * rm.waveRadiusMul();
            float sx = player.pos.x, sy = player.pos.y + 6f;
            addWave(sx, sy, wRadius, wDmg, 0f, color.r, color.g, color.b);
            if (rm.waveEcho) addWave(sx, sy, wRadius, wDmg * 0.6f, 0.34f, color.r, color.g, color.b);
            game.audio.play("explosion", 0.9f, 0.82f);
        }
    }

    /** One lance of the rune: rotated by {@code angle} radians relative to the captured aim direction. */
    private void spawnLance(RuneDrawing rd, float angle, float speed, float life, float dmg, Color color, float scale) {
        float c = MathUtils.cos(angle), sn = MathUtils.sin(angle);
        float ax = rd.aimX * c - rd.aimY * sn;
        float ay = rd.aimX * sn + rd.aimY * c;
        float ox = player.pos.x, oy = player.pos.y + 7f;
        Bolt b = newBolt(ox + ax * 8f, oy + ay * 6f, ax * speed, ay * speed, life, dmg, 0f, 0f,
                rd.rune.sprite, rd.rune.spriteScale * scale, color);
        b.pierceLeft = rd.rune.pierce;
        bolts.add(b);
        if (angle == 0f) fx.muzzle(ox + ax * 10f, oy + ay * 8f, MathUtils.atan2(ay, ax), color);
    }

    private void addWave(float x, float y, float radius, float damage, float delay, float cr, float cg, float cb) {
        TrainWave w = new TrainWave();
        w.x = x;
        w.y = y;
        w.maxRadius = Math.max(20f, radius);
        w.speed = Math.max(180f, radius / 0.46f);
        w.delay = delay;
        w.damage = damage;
        w.cr = cr;
        w.cg = cg;
        w.cb = cb;
        waves.add(w);
    }

    private void addDelayedBlast(float x, float y, float radius, float dmg, float delay, float r, float g, float b) {
        DelayedBlast d = new DelayedBlast();
        d.x = x;
        d.y = y;
        d.radius = radius;
        d.dmg = dmg;
        d.timer = delay;
        d.r = r;
        d.g = g;
        d.b = b;
        delayedBlasts.add(d);
    }

    private Bolt newBolt(float x, float y, float vx, float vy, float life, float dmg, float expRadius, float expDmg,
                         String sprite, float scale, Color color) {
        Bolt b = new Bolt();
        b.x = x;
        b.y = y;
        b.vx = vx;
        b.vy = vy;
        b.life = life;
        b.dmg = dmg;
        b.expRadius = expRadius;
        b.expDmg = expDmg;
        b.r = color.r;
        b.g = color.g;
        b.b = color.b;
        b.region = game.art.projectile(sprite);
        b.scale = scale;
        return b;
    }

    /** Quick / charged cast of the active spell with the build modifiers of the run (same numbers as the clearing). */
    private void castSpell(SpellDef spell, boolean charged, float power, float aimX, float aimY) {
        SpellStage st = charged ? spell.charged : spell.quick;
        float cost = st.manaCost * trainMods.manaCostMul();
        if (trainMana + 1e-3f < cost) {
            denyMana();
            return;
        }
        trainMana -= cost;
        ElementDef el = game.data.visual(spell.element);
        Color color = Colors.hex(el.color);
        float ox = player.pos.x, oy = player.pos.y + 7f;
        float dx = aimX - ox, dy = aimY - oy;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        float dirX = MathUtils.cos(player.facing), dirY = MathUtils.sin(player.facing);
        if (len > 0.5f) {
            dirX = dx / len;
            dirY = dy / len;
        }
        float hx = ox + dirX * 7f, hy = oy + dirY * 7f;
        float ang = MathUtils.atan2(dirY, dirX);
        float dmgMul = trainMods.damageMul() * (charged ? trainMods.weapon.chargedDmgMul() : trainMods.weapon.quickDmgMul());
        if ("projectile".equals(spell.archetype)) {
            float dmg = st.damage * power * dmgMul;
            float speed = st.projectileSpeed * trainMods.weapon.projSpeedMul();
            float explRad = st.explosionRadius * trainMods.radiusMul() * trainMods.weapon.explRadiusMul();
            float explDmg = st.explosionDamage * power * dmgMul;
            float expR = st.explosionRadius > 0f ? explRad : 0f;
            bolts.add(newBolt(hx, hy, dirX * speed, dirY * speed, st.lifetime, dmg, expR, explDmg,
                    st.sprite, st.spriteScale * (charged ? 1.12f : 1f), color));
            if (!charged && trainMods.weapon.secondBolt) {
                // «Двойная искра»: a lighter second bolt fans out to the other side on every quick cast
                trainVolleySide = -trainVolleySide;
                float fan = ang + 0.13f * trainVolleySide;
                float sx = MathUtils.cos(fan), sy = MathUtils.sin(fan);
                bolts.add(newBolt(ox + sx * 7f, oy + sy * 7f, sx * speed, sy * speed, st.lifetime, dmg * 0.65f,
                        expR, explDmg * 0.65f, st.sprite, st.spriteScale * 0.88f, color));
            }
            fx.muzzle(hx, hy, ang, color);
        } else {
            float range = st.range * trainMods.weapon.blastRangeMul();
            float tx, ty;
            if (len > 0.5f) {
                float cl = Math.min(len, range);
                tx = ox + dx / len * cl;
                ty = oy + dy / len * cl;
            } else {
                tx = ox + dirX * range * 0.5f;
                ty = oy + dirY * range * 0.5f;
            }
            float dmg = st.damage * power * dmgMul;
            float radius = st.radius * trainMods.radiusMul() * trainMods.weapon.blastRadiusMul() * (charged ? (0.82f + 0.18f * power) : 1f);
            fx.muzzle(hx, hy, ang, color);
            explodeAt(tx, ty, radius, dmg, color.r, color.g, color.b);
            if (charged && trainMods.weapon.secondBlast) {
                // «Сдвоенный взрыв»: a delayed second detonation at a bit over half damage
                addDelayedBlast(tx, ty, radius, dmg * 0.55f, 0.3f, color.r, color.g, color.b);
            }
        }
        if (charged) {
            game.audio.play("cast_charged", 0.9f, 0.95f + rng.nextFloat() * 0.1f);
        } else {
            game.audio.play("cast_quick", 0.7f, 0.94f + rng.nextFloat() * 0.12f);
        }
    }

    private void updateBolts(float dt) {
        for (int i = bolts.size() - 1; i >= 0; i--) {
            Bolt b = bolts.get(i);
            b.x += b.vx * dt;
            b.y += b.vy * dt;
            b.life -= dt;
            tmp.set(b.r, b.g, b.b, 1f);
            fx.fireTrail(b.x, b.y, tmp);
            boolean remove = false;
            for (int k = 0; k < DUMMIES.length; k++) {
                int bit = 1 << k;
                if ((b.hitMask & bit) != 0) continue;
                if (map.dist(b.x, b.y, DUMMIES[k][0], DUMMIES[k][1]) > DUMMY_HIT_R + (b.pierceLeft > 0 ? 6f : 0f)) continue;
                b.hitMask |= bit;
                if (b.expRadius > 0f) {
                    // charged projectile bursts on the dummy like in the clearing
                    explodeAt(b.x, b.y, b.expRadius, b.dmg + b.expDmg, b.r, b.g, b.b);
                    remove = true;
                    break;
                }
                fx.impact(b.x, b.y, tmp);
                applyDummyHit(k, b.dmg, b.charged, b.r, b.g, b.b);
                if (b.pierceLeft > 0) {
                    b.pierceLeft--;
                } else {
                    remove = true;
                    break;
                }
            }
            if (remove || b.life <= 0f || b.x < 10f || b.x > map.width - 10f || b.y < 14f || b.y > map.floorTop - 2f) {
                bolts.remove(i);
            }
        }
    }

    /** Expanding ultimate wave runes: the ring hurts every dummy it reaches, once (like the clearing). */
    private void updateWaves(float dt) {
        waveSparkAccum += dt;
        boolean sparks = waveSparkAccum >= 0.035f;
        if (sparks) waveSparkAccum = 0f;
        for (int i = waves.size() - 1; i >= 0; i--) {
            TrainWave w = waves.get(i);
            if (w.delay > 0f) {
                w.delay -= dt;
                if (w.delay > 0f) continue;
            }
            w.age += dt;
            float r = Math.min(w.maxRadius, w.speed * w.age);
            for (int k = 0; k < DUMMIES.length; k++) {
                int bit = 1 << k;
                if ((w.hitMask & bit) != 0) continue;
                float dx = DUMMIES[k][0] - w.x, dy = DUMMIES[k][1] - w.y;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                if (d <= r + 14f) {
                    w.hitMask |= bit;
                    // full damage near the hero, slightly less at the very edge of the wave
                    float falloff = 1f - 0.22f * Math.min(1f, d / w.maxRadius);
                    applyDummyHit(k, w.damage * falloff, w.damage >= 24f, w.cr, w.cg, w.cb);
                }
            }
            if (sparks) {
                for (int k = 0; k < 5; k++) {
                    float a = rng.nextFloat() * MathUtils.PI2;
                    float px = w.x + MathUtils.cos(a) * r;
                    float py = w.y + MathUtils.sin(a) * r * 0.82f + 3f;
                    fx.ambient(px, py, MathUtils.cos(a) * 26f, MathUtils.sin(a) * 18f + 14f, rand(0.22f, 0.55f),
                            rand(1.4f, 2.6f), Math.min(1f, w.cr + 0.25f), Math.min(1f, w.cg + 0.22f),
                            Math.min(1f, w.cb + 0.25f), 0.85f, true);
                }
            }
            if (w.age * w.speed >= w.maxRadius + 26f) waves.remove(i);
        }
    }

    private void updateDelayedBlasts(float dt) {
        for (int i = delayedBlasts.size() - 1; i >= 0; i--) {
            DelayedBlast d = delayedBlasts.get(i);
            d.timer -= dt;
            if (d.timer <= 0f) {
                delayedBlasts.remove(i);
                explodeAt(d.x, d.y, d.radius, d.dmg, d.r, d.g, d.b);
            }
        }
    }

    /** Explosion of any kind (spell blast, nova, charged burst): every dummy inside the radius is hit. */
    private void explodeAt(float x, float y, float radius, float dmg, float cr, float cg, float cb) {
        fx.explosion(x, y, radius, cr, cg, cb);
        game.audio.play("explosion", 0.85f, 0.92f + rng.nextFloat() * 0.16f);
        for (int i = 0; i < DUMMIES.length; i++) {
            float d = map.dist(x, y, DUMMIES[i][0], DUMMIES[i][1]);
            if (d <= radius + 10f) applyDummyHit(i, dmg, dmg >= 24f, cr, cg, cb);
        }
    }

    private void applyDummyHit(int idx, float dmg, boolean big, float r, float g, float b) {
        float v = dmg * (0.92f + rng.nextFloat() * 0.16f);
        dummyFlash[idx] = 0.2f;
        tmp.set(r, g, b, 1f);
        fx.damageNumber(DUMMIES[idx][0] + rand(-4f, 4f), DUMMIES[idx][1] + 26f, String.valueOf(Math.round(v)), tmp, big);
        fx.impact(DUMMIES[idx][0] + rand(-4f, 4f), DUMMIES[idx][1] + rand(-6f, 6f), tmp);
        game.audio.play("hit_enemy", 0.4f, 0.95f + rng.nextFloat() * 0.15f);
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
