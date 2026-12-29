package com.learnmagic.town;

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
import com.learnmagic.engine.Light2D;
import com.learnmagic.engine.SceneRenderer;
import com.learnmagic.gfx.Art;
import com.learnmagic.gfx.PixelText;
import com.learnmagic.gfx.Colors;
import com.learnmagic.gfx.Draw;
import com.learnmagic.gfx.HeroLook;
import com.learnmagic.gfx.Fx;
import com.learnmagic.gfx.PixelViewport;
import com.learnmagic.i18n.Loc;
import com.learnmagic.interior.InteriorMap;
import com.learnmagic.interior.InteriorScreen;
import com.learnmagic.sandbox.Hud;
import com.learnmagic.sandbox.Player;
import com.learnmagic.tree.TreeScreen;
import com.learnmagic.core.MainMenuScreen;
import com.learnmagic.sandbox.SandboxScreen;

import java.util.Random;

/**
 * Hearthglen town square: a peaceful hub with the school, library, forge, shop,
 * training hall, portal and a couple of NPCs. Walk into the portal to travel to
 * the clearing (combat sandbox); walk into the return portal there to come back.
 * Orbs picked up in the clearing persist in RunState and are visible here.
 */
public final class TownScreen extends ScreenAdapter {
    private static final int VIEW_W = 640;
    private static final int VIEW_H = 360;

    private static final int K_BUILDING = 0;
    private static final int K_PROP = 1;
    private static final int K_NPC = 2;
    private static final int K_PORTAL = 3;
    private static final int K_PLAYER = 4;

    private static final class Item {
        int kind;
        float sortY;
        TownMap.Building building;
        TownMap.Prop prop;
        TownMap.Npc npc;
    }

    private final LearnMagicGame game;
    private final LaunchOptions options;
    private final TownMap map;
    private final Player player = new Player();
    private final Fx fx;
    private final Hud hud;
    private final OrthographicCamera worldCam = new OrthographicCamera(VIEW_W, VIEW_H);
    private final OrthographicCamera hudCam = new OrthographicCamera(VIEW_W, VIEW_H);
    private final PixelViewport viewport;
    private final SpriteBatch batch;
    private final SceneRenderer sceneRenderer;
    private final Color clearColor = new Color(0.03f, 0.025f, 0.045f, 1f);
    private final GlyphLayout layout = new GlyphLayout();
    private final Color tmp = new Color();
    private final Color tmp2 = new Color();
    private final Random rng = new Random(0x70A1);
    private final Array<Item> items = new Array<>();
    private final Array<Item> itemPool = new Array<>();

    private float viewWidth = VIEW_W;
    private float camX;
    private float camY;
    private float wallTime;
    private float elapsed;
    private float portalCooldown = 0.9f;
    private float ambientTimer = 0.3f;
    private float leafTimer = 1.2f;
    private float forgeSmokeTimer = 0.2f;
    private float portalMoteAccum;
    private boolean paused;
    private boolean shotTaken;
    private int windowedWidth = 1280;
    private int windowedHeight = 720;
    private int fsToggleIndex;

    private final DialogueBox dialogue = new DialogueBox();
    private final JournalOverlay journal = new JournalOverlay();
    private boolean journalOpen;
    private boolean devDialogOpened;
    private boolean devDialogChosen;
    private float devDialogTime;
    private boolean cursorHidden;
    private String noticeSpeakerKey;
    private String noticeTextKey;
    /** Already-localized body of the current notice (e.g. "Выучено: ..."), or null to use the key. */
    private String noticeTextOverride;
    private final java.util.ArrayList<String> noticeLines = new java.util.ArrayList<>();
    private float noticeTimer;

    private TownMap.Building hoverBuilding;
    private TownMap.Npc hoverNpc;
    private boolean hoverPortal;
    private float mouseLogicalX;
    private float mouseLogicalY;
    private float mouseWorldX;
    private float mouseWorldY;
    private int devClickIdx;

    /** Dev harness: fires the scripted clicks (--clicks) that are due. Movement is via updateMouseCoords. */
    private boolean devClick(float time) {
        if (options.devClickTimes == null) return false;
        boolean fired = false;
        while (devClickIdx < options.devClickTimes.length && time >= options.devClickTimes[devClickIdx]) {
            forcedMouseX = options.devClickX[devClickIdx];
            forcedMouseY = options.devClickY[devClickIdx];
            devClickIdx++;
            fired = true;
        }
        return fired;
    }

    private boolean prevLmb;
    private float forcedMouseX = Float.NaN;
    private float forcedMouseY = Float.NaN;

    public TownScreen(LearnMagicGame game, LaunchOptions options) {
        this(game, options, Float.NaN, Float.NaN);
    }

    /** Opens the town with the hero at an explicit spot (e.g. right in front of the door he just left). */
    public TownScreen(LearnMagicGame game, LaunchOptions options, float atX, float atY) {
        this.game = game;
        this.options = options;
        this.map = new TownMap(game.art);
        this.fx = new Fx(game.art, game.fonts);
        this.hud = new Hud(game.art, game.fonts, game.data);
        this.viewport = new PixelViewport(VIEW_H, worldCam);
        this.batch = new SpriteBatch();
        this.sceneRenderer = new SceneRenderer(game.art);

        player.pos.set(map.spawnX, map.spawnY);
        player.radius = 5f;
        player.speed = 82f * com.learnmagic.gameplay.PlayerMods.compute(game.run).moveSpeedMul();
        player.facingDir = 3;
        player.animDir = 3;
        player.elementId = game.run.elementId;

        if (!Float.isNaN(atX) && !Float.isNaN(atY)) {
            player.pos.set(atX, atY);
        }
        // dev spawn override (e.g. --spawn 400,398 to inspect the school steps)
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
        camX = player.pos.x;
        camY = player.pos.y + 14f;
        hudCam.position.set(VIEW_W * 0.5f, VIEW_H * 0.5f, 0f);
        hudCam.update();
        if (options.devJournal) journalOpen = true;
        if (options.openUpdates || options.openPaused) paused = true;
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
    public void resize(int width, int height) {
        if (width > 0 && height > 0) {
            viewWidth = viewport.updateToWindow(width, height, false);
        }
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

        if (!game.updateOverlay.isOpen() && Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            if (dialogue.isOpen()) {
                dialogue.close();
            } else if (journalOpen) {
                journalOpen = false;
            } else {
                paused = !paused;
                game.audio.play("ui_switch", 0.5f, paused ? 0.7f : 1.1f);
            }
            prevLmb = Gdx.input.isButtonPressed(Input.Buttons.LEFT);
        }
        if (!paused && !journalOpen && !dialogue.isOpen() && Gdx.input.isKeyJustPressed(Input.Keys.J)) {
            journalOpen = true;
            game.audio.play("ui_switch", 0.5f, 1.0f);
            prevLmb = Gdx.input.isButtonPressed(Input.Buttons.LEFT);
        }
        if (!paused && !journalOpen && !dialogue.isOpen()
                && (Gdx.input.isKeyJustPressed(Input.Keys.F) || Gdx.input.isKeyJustPressed(Input.Keys.T))) {
            prevLmb = Gdx.input.isButtonPressed(Input.Buttons.LEFT);
            openHero();
            return;
        }

        if (!paused && !journalOpen) {
            elapsed += dt;
            updateDevDialog(dt);
            updatePlayer(dt);
            if (updateDialog(dt)) return; // opened the shop
            handleDialogueKeys();
            // the notice timer waits for the conversation to end: "Выучено: ..." stays on screen for its full time
            if (!dialogue.isOpen()) updateNotice(dt);
            updateCamera(dt);
            updateMouseCoords();
            if (handleMouse()) {
                return; // portal click already switched the screen
            }
            updateAmbient(dt);
            fx.update(dt);
            if (updatePortal(dt)) {
                return; // screen already switched and old screen disposed
            }
        } else if (paused) {
            // pause keys are handled here; the "Обновления" modal inside the pause is mouse-driven
            boolean lmb = Gdx.input.isButtonPressed(Input.Buttons.LEFT);
            boolean scripted = devClick(wallTime);
            if (scripted) updateMouseCoords();
            boolean clicked = (lmb && !prevLmb) || scripted;
            prevLmb = lmb && !scripted;
            boolean escOnly = Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE);
            boolean uKey = Gdx.input.isKeyJustPressed(Input.Keys.U);
            boolean escKey = escOnly || uKey;
            if (game.updateOverlay.isOpen()) {
                game.updateOverlay.update(dt, mouseLogicalX, mouseLogicalY, lmb, clicked, escKey,
                        Gdx.input.isKeyJustPressed(Input.Keys.ENTER) || Gdx.input.isKeyJustPressed(Input.Keys.SPACE),
                        Gdx.input.isKeyJustPressed(Input.Keys.R), viewWidth);
                if (Gdx.input.isKeyJustPressed(Input.Keys.F1)) game.toggleLanguage();
            } else {
                if (uKey) {
                    game.audio.play("ui_switch", 0.5f, 1.05f);
                    game.updateOverlay.open();
                    prevLmb = lmb;
                }
                if (Gdx.input.isKeyJustPressed(Input.Keys.F) || Gdx.input.isKeyJustPressed(Input.Keys.T)) {
                    openHero();
                    return;
                }
                if (Gdx.input.isKeyJustPressed(Input.Keys.F1)) {
                    game.toggleLanguage();
                }
                if (Gdx.input.isKeyJustPressed(Input.Keys.Q)) {
                    Gdx.app.exit();
                    return;
                }
                if (Gdx.input.isKeyJustPressed(Input.Keys.M)) {
                    // back to the main menu: the town square is saved as the last place (demo runs never save)
                    if (!options.demo) {
                        game.run.savedAt = "town";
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

        // engine pipeline: lit world pass -> light map pass -> multiply composite
        ScreenUtils.clear(0.022f, 0.018f, 0.032f, 1f);
        sceneRenderer.beginWorld(clearColor);
        batch.setProjectionMatrix(worldCam.combined);
        batch.begin();
        renderWorld(batch);
        batch.end();
        sceneRenderer.endWorld();

        // per-frame dynamic lights (portal pulse) + the hero as a dynamic shadow occluder:
        // stand between a lamp and the street and the hero casts a real shadow away from the lamp
        map.lighting.beginFrame();
        float portalPulse = 0.5f + 0.5f * MathUtils.sin(wallTime * 2.4f);
        Light2D pulse = map.lighting.addDynamic(map.portalX, map.portalY + 28f, 84f, 0.62f, 0.48f, 1f, 0.18f + 0.2f * portalPulse);
        pulse.castShadows = false;
        // a faint personal warmth around the hero so the silhouette stays readable in dark lanes
        Light2D aura = map.lighting.addDynamic(player.pos.x, player.pos.y + 8f, 34f, 1f, 0.84f, 0.62f, 0.13f);
        aura.castShadows = false;
        aura.core = 0.5f;
        // hero sprite is 16x20 drawn at (x-8, y-2): torso centre (x, y+8), half-width ~4.6
        map.lighting.addDynamicCircle(player.pos.x, player.pos.y + 8f, 4.6f);
        sceneRenderer.renderLighting(batch, map.lighting, worldCam, wallTime);
        sceneRenderer.composite();

        // unlit overlay: emissive glows, additive particles, floating text, interaction markers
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
            hud.drawTreeButton(batch, game.loc, game.run, viewWidth, false, treeButtonHover(), wallTime);
        }
        if (journalOpen) {
            journal.draw(batch, game, viewWidth);
        } else {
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
            movePlayer(mx * player.speed * dt, my * player.speed * dt);
        } else {
            player.animDir = player.facingDir;
        }
    }

    private void movePlayer(float dx, float dy) {
        // push-out sliding: diagonal movement keeps its tangential part when brushing trees, lamps or walls
        map.moveWithSlide(player.pos, dx, dy, player.radius);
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
            for (TownMap.Npc n : map.npcs) {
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

    private void openDialog(TownMap.Npc n) {
        dialogue.open(game, n.dialogueId, n.nameKey, n.x, n.y);
        noticeTimer = 0f;
        noticeTextOverride = null;
        game.audio.play("ui_switch", 0.5f, 1.05f);
    }

    /** Opens the Core Tree screen; Back returns to the town at the spot where the hero stood. */
    /** Opens the hero window (F / T / HUD button): always lands on the summary tab. */
    private void openHero() {
        game.run.save();
        game.audio.play("ui_switch", 0.6f, 1.1f);
        game.switchScreen(new TreeScreen(game, options, null, player.pos.x, player.pos.y,
                TreeScreen.TAB_SUMMARY, TreeScreen.DESK_NONE));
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
                game.switchScreen(new ShopScreen(game, options, false, player.pos.x, player.pos.y));
                return true;
            }
        }
        return false;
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

    private void updateNotice(float dt) {
        if (noticeTimer > 0f) {
            noticeTimer -= dt;
            if (noticeTimer <= 0f) {
                noticeTimer = 0f;
                noticeSpeakerKey = null;
                noticeTextKey = null;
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

    // ---- interaction ranges: you can only talk / inspect / use something when the hero is close ----------
    private boolean nearNpc(TownMap.Npc n) {
        return map.distTo(player.pos.x, player.pos.y, n.x, n.y) <= 36f;
    }

    private boolean nearBuilding(TownMap.Building b) {
        float dx = player.pos.x - b.x;
        float dy = player.pos.y - b.y;
        return dx * dx + dy * dy <= 48f * 48f;
    }

    private boolean nearPortal() {
        return map.inPortal(player.pos.x, player.pos.y)
                || map.distTo(player.pos.x, player.pos.y, map.portalX, map.portalY + 8f) <= 40f;
    }

    private boolean hoverInRange() {
        if (hoverBuilding != null) return nearBuilding(hoverBuilding);
        if (hoverNpc != null) return nearNpc(hoverNpc);
        return hoverPortal && nearPortal();
    }

    /** Buildings with a furnished interior: the hero can walk in by clicking the door up close. */
    private static boolean enterable(TownMap.Building b) {
        return b != null && InteriorMap.isInterior(b.id);
    }

    private void enterInterior(String id) {
        game.run.savedAt = "int_" + id;
        game.run.save();
        game.audio.play("ui_switch", 0.6f, 1.15f);
        game.switchScreen(new InteriorScreen(game, options, id));
    }

    /** Hover detection + mouse interaction (click houses/NPCs/portal). Returns true if travel started. */
    private boolean handleMouse() {
        boolean lmb = Gdx.input.isButtonPressed(Input.Buttons.LEFT);
        boolean scripted = devClick(wallTime);
        if (scripted) updateMouseCoords();
        boolean clicked = (lmb && !prevLmb) || scripted;
        prevLmb = lmb && !scripted;
        if (dialogue.isOpen()) {
            // while talking the mouse only drives the dialogue: pick a topic or advance a page
            if (clicked) {
                if (dialogue.isChoosing()) {
                    int hov = dialogue.hoverOption(game, mouseLogicalX, mouseLogicalY, viewWidth);
                    if (hov >= 0) dialogue.choose(game, hov);
                } else {
                    dialogue.advance(game);
                }
            }
            hoverBuilding = null;
            hoverNpc = null;
            hoverPortal = false;
            return false;
        }
        if (hud.treeButtonHover(mouseLogicalX, mouseLogicalY, viewWidth, false)) {
            // the HUD trees button swallows the pointer: no world target / tooltip underneath it
            hoverBuilding = null;
            hoverNpc = null;
            hoverPortal = false;
            if (clicked) {
                openHero();
                return true;
            }
            return false;
        }
        hoverBuilding = map.buildingAt(mouseWorldX, mouseWorldY);
        hoverNpc = hoverBuilding == null ? map.npcAt(mouseWorldX, mouseWorldY) : null;
        hoverPortal = hoverBuilding == null && hoverNpc == null && map.portalAt(mouseWorldX, mouseWorldY);
        if (!clicked) return false;

        // All interactions require the hero to be close enough; clicking from afar gives a soft "no" click.
        if (hoverPortal && nearPortal()) {
            travelToClearing();
            return true;
        }
        if (hoverNpc != null && nearNpc(hoverNpc)) {
            openDialog(hoverNpc);
            return false;
        }
        if (hoverBuilding != null && nearBuilding(hoverBuilding)) {
            if (enterable(hoverBuilding)) {
                enterInterior(hoverBuilding.id);
                return true;
            }
            noticeSpeakerKey = hoverBuilding.nameKey;
            noticeTextKey = hoverBuilding.noticeKey;
            noticeTextOverride = null;
            noticeTimer = 4.5f;
            game.audio.play("ui_switch", 0.5f, 0.9f);
            return false;
        }
        if (hoverBuilding != null || hoverNpc != null || hoverPortal) {
            game.audio.play("ui_switch", 0.3f, 0.55f); // too far away: muted click, nothing happens
        }
        return false;
    }

    private void travelToClearing() {
        if (!game.run.elementChosen) {
            // a run starts with the ritual of the element: no spells yet, so the clearing stays closed
            noticeSpeakerKey = "prop.altar.name";
            noticeTextKey = "notice.ritual.first";
            noticeTextOverride = null;
            noticeTimer = 5f;
            game.audio.play("ui_switch", 0.3f, 0.55f);
            return;
        }
        game.run.savedAt = "clearing";
        game.run.save();
        game.audio.play("ui_switch", 0.8f, 1.25f);
        game.switchScreen(new SandboxScreen(game, options));
    }

    /** Returns true when the portal sent the player to the clearing. */
    private boolean updatePortal(float dt) {
        portalCooldown = Math.max(0f, portalCooldown - dt);
        if (portalCooldown > 0f) return false;
        if (!map.inPortal(player.pos.x, player.pos.y)) return false;
        if (!game.run.elementChosen) {
            // standing in the arch before the ritual: show the hint once, do not spam it every frame
            portalCooldown = 2.5f;
            if (noticeTimer <= 0f) travelToClearing();
            return false;
        }
        travelToClearing();
        return true;
    }

    private void updateAmbient(float dt) {
        // fireflies drifting over the square
        ambientTimer -= dt;
        while (ambientTimer <= 0f) {
            ambientTimer += 0.55f + rng.nextFloat() * 0.7f;
            float x = player.pos.x + rand(-200f, 200f);
            float y = player.pos.y + rand(-90f, 110f);
            if (x > 12f && x < TownMap.WIDTH - 12f && y > 12f && y < TownMap.HEIGHT - 12f) {
                fx.ambient(x, y, rand(-5f, 5f), rand(1f, 6f), rand(1.5f, 3f), 2f, 0.78f, 0.86f, 0.62f, 0.55f, true);
            }
        }
        // rare leaves
        leafTimer -= dt;
        while (leafTimer <= 0f) {
            leafTimer += 3.2f + rng.nextFloat() * 2.6f;
            float x = player.pos.x + rand(-180f, 200f);
            float y = player.pos.y + rand(50f, 140f);
            if (x > 16f && x < TownMap.WIDTH - 16f && y > 20f && y < TownMap.HEIGHT - 16f) {
                fx.ambient(x, y, rand(-10f, -5f), rand(-8f, -3f), rand(3f, 4.4f), 2f, 0.52f, 0.42f, 0.3f, 0.5f, false);
            }
        }
        // violet motes swirling out of the portal
        portalMoteAccum += dt;
        while (portalMoteAccum >= 0.16f) {
            portalMoteAccum -= 0.16f;
            fx.ambient(map.portalX + rand(-15f, 15f), map.portalY + rand(8f, 42f), rand(-4f, 4f), rand(6f, 16f),
                    rand(0.6f, 1.3f), 2f, 0.72f, 0.6f, 1f, 0.75f, true);
        }
        // a wisp of smoke from the forge chimney
        forgeSmokeTimer -= dt;
        while (forgeSmokeTimer <= 0f) {
            forgeSmokeTimer += 0.28f + rng.nextFloat() * 0.2f;
            fx.ambient(869f + rand(-1f, 1.5f), 458f, rand(1f, 4f), rand(7f, 13f), rand(1.2f, 1.9f), 2f,
                    0.42f, 0.38f, 0.46f, 0.42f, false);
        }
        // occasional warm spark from street lamps (not from window lights)
        for (Light2D l : map.lighting.lights) {
            if (l.radius >= TownMap.LAMP_RADIUS - 1f && rng.nextFloat() < dt * 1.2f) {
                fx.ambient(l.x + rand(-2f, 2f), l.y + rand(-2f, 2f), rand(-3f, 3f), rand(5f, 10f), rand(0.5f, 0.9f),
                        2f, 1f, 0.84f, 0.5f, 0.55f, true);
            }
        }
    }

    private void updateCamera(float dt) {
        float halfW = viewWidth * 0.5f;
        float halfH = VIEW_H * 0.5f;
        float tx = player.pos.x;
        float ty = player.pos.y + 10f;
        float minX = halfW;
        float maxX = TownMap.WIDTH - halfW;
        if (minX > maxX) {
            tx = TownMap.WIDTH * 0.5f;
            camX = tx;
        } else {
            tx = MathUtils.clamp(tx, minX, maxX);
        }
        ty = MathUtils.clamp(ty, halfH, TownMap.HEIGHT - halfH);
        float k = 1f - (float) Math.exp(-6.5f * dt);
        camX += (tx - camX) * k;
        camY += (ty - camY) * k;
        camX = minX > maxX ? TownMap.WIDTH * 0.5f : MathUtils.clamp(camX, minX, maxX);
        camY = MathUtils.clamp(camY, halfH, TownMap.HEIGHT - halfH);
        // full-precision (sub-logical-pixel) camera: motion is smooth instead of stepping whole pixels
        worldCam.position.set(camX, camY, 0f);
        worldCam.update();
    }

    // =========================================================================
    // Rendering (world)
    // =========================================================================

    private Item obtain() {
        return itemPool.size > 0 ? itemPool.pop() : new Item();
    }

    private void recycleItems() {
        for (Item it : items) {
            it.building = null;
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
        float left = cx - halfW - 26f;
        float right = cx + halfW + 26f;
        float bottom = cy - halfH - 26f;
        float top = cy + halfH + 26f;
        float time = wallTime;

        // ground tiles (engine TileMap draws only the visible slice of the grid)
        map.groundMap.draw(batch, game.art.townTiles, worldCam, 26f);
        fx.drawGround(batch);

        // shadows
        for (TownMap.Building b : map.buildings) {
            int w = b.region.getRegionWidth();
            if (b.x + w < left || b.x - w > right || b.y > top + 20 || b.y + 100 < bottom) continue;
            batch.setColor(1f, 1f, 1f, 0.9f);
            batch.draw(game.art.shadow, b.x - w * 0.44f, b.y - 10f, w * 0.88f, 20f);
        }
        for (TownMap.Prop p : map.props) {
            if (p.x < left - 30 || p.x > right + 30 || p.y < bottom - 20 || p.y > top + 50) continue;
            float w;
            float h;
            if (p.region == game.art.townLamp) { w = 12f; h = 6f; }
            else if (p.region == game.art.townWell) { w = 22f; h = 10f; }
            else if (p.region == game.art.townBench) { w = 22f; h = 8f; }
            else if (p.region == game.art.townStall) { w = 42f; h = 14f; }
            else if (p.region == game.art.townBarrel) { w = 11f; h = 6f; }
            else if (p.region == game.art.townCrate) { w = 15f; h = 6f; }
            else if (p.region == game.art.townSignpost) { w = 10f; h = 5f; }
            else if (p.region == game.art.tree1) { w = 26f; h = 11f; }
            else if (p.region == game.art.tree2) { w = 22f; h = 10f; }
            else if (p.region == game.art.bush) { w = 14f; h = 6f; }
            else { w = 12f; h = 6f; }
            batch.setColor(1f, 1f, 1f, 0.82f);
            batch.draw(game.art.shadow, p.x - w * 0.5f, p.y - h * 0.5f + 2f, w, h);
        }
        for (TownMap.Npc n : map.npcs) {
            if (n.x < left - 20 || n.x > right + 20 || n.y < bottom - 20 || n.y > top + 30) continue;
            batch.setColor(1f, 1f, 1f, 0.82f);
            batch.draw(game.art.shadow, n.x - 6f, n.y - 4f, 12f, 5f);
        }
        batch.setColor(1f, 1f, 1f, 0.9f);
        batch.draw(game.art.shadow, player.pos.x - 7f, player.pos.y - 3f, 14f, 6f);
        batch.draw(game.art.shadow, map.portalX - 27f, map.portalY - 5f, 54f, 12f);
        batch.setColor(Color.WHITE);

        // y-sorted sprites
        items.clear();
        for (TownMap.Building b : map.buildings) {
            Item it = obtain();
            it.kind = K_BUILDING;
            it.building = b;
            it.prop = null;
            it.npc = null;
            it.sortY = b.y;
            items.add(it);
        }
        for (TownMap.Prop p : map.props) {
            if (p.x < left - 40 || p.x > right + 40 || p.y < bottom - 20 || p.y > top + 70) continue;
            Item it = obtain();
            it.kind = K_PROP;
            it.prop = p;
            it.building = null;
            it.npc = null;
            it.sortY = p.sortY;
            items.add(it);
        }
        for (TownMap.Npc n : map.npcs) {
            Item it = obtain();
            it.kind = K_NPC;
            it.npc = n;
            it.building = null;
            it.prop = null;
            it.sortY = n.y;
            items.add(it);
        }
        {
            Item it = obtain();
            it.kind = K_PORTAL;
            it.building = null;
            it.prop = null;
            it.npc = null;
            it.sortY = map.portalY;
            items.add(it);
        }
        {
            Item it = obtain();
            it.kind = K_PLAYER;
            it.building = null;
            it.prop = null;
            it.npc = null;
            it.sortY = player.pos.y;
            items.add(it);
        }
        items.sort((a, b) -> Float.compare(b.sortY, a.sortY));

        for (Item it : items) {
            switch (it.kind) {
                case K_BUILDING: {
                    TownMap.Building b = it.building;
                    TextureRegion reg = b.region;
                    batch.setColor(Color.WHITE);
                    batch.draw(reg, Math.round(b.x - reg.getRegionWidth() * 0.5f), Math.round(b.y));
                    break;
                }
                case K_PROP: {
                    TownMap.Prop p = it.prop;
                    TextureRegion reg = p.region;
                    batch.setColor(Color.WHITE);
                    batch.draw(reg, Math.round(p.x - reg.getRegionWidth() * 0.5f), Math.round(p.y));
                    break;
                }
                case K_NPC: {
                    TownMap.Npc n = it.npc;
                    TextureRegion reg = n.region;
                    batch.setColor(Color.WHITE);
                    batch.draw(reg, Math.round(n.x - reg.getRegionWidth() * 0.5f), Math.round(n.y - 2f));
                    break;
                }
                case K_PORTAL: {
                    batch.setColor(Color.WHITE);
                    batch.draw(game.art.townPortal, Math.round(map.portalX - game.art.townPortal.getRegionWidth() * 0.5f),
                            Math.round(map.portalY));
                    break;
                }
                case K_PLAYER:
                default: {
                    int row = player.moving ? player.animDir : player.facingDir;
                    int col;
                    if (player.moving) {
                        col = 2 + ((int) (player.walkTime * 10f) & 3);
                    } else {
                        col = (time % 3.6f) < 0.12f ? 1 : 0;
                    }
                    batch.setColor(Color.WHITE);
                    // drawn at fractional world coordinates so the hero glides smoothly with the sub-pixel camera
                    batch.draw(game.art.hero[row][col], player.pos.x - 8f, player.pos.y - 2f);
                    HeroLook.drawArmor(batch, game.art.white, player.pos.x - 8f, player.pos.y - 2f, 1f, game.run, tmp);
                    break;
                }
            }
        }
        recycleItems();
        batch.setColor(Color.WHITE);

        // non-additive particles (forge smoke, pale dust) are part of the lit world
        fx.drawNormal(batch);
    }

    /**
     * Unlit overlay pass drawn straight to the backbuffer after the lighting
     * composite: emissive blooms, additive particles, floating text and the
     * interaction markers stay bright even where the street is dark.
     */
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

        // additive pass: soft bloom around street lamps and the portal, fireflies, motes, sparks
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
        for (Light2D l : map.lighting.lights) {
            if (l.radius < TownMap.LAMP_RADIUS - 1f) continue; // only actual street lamps get a visible flame halo
            // only a faint air-haze bloom: the actual light on surfaces comes from the light map
            float bloom = l.radius * 0.5f;
            if (l.x + bloom < left || l.x - bloom > right || l.y + bloom < bottom || l.y - bloom > top) continue;
            float flick = l.intensityAt(time) / TownMap.LAMP_INTENSITY;
            batch.setColor(l.r, l.g, l.b, 0.09f * flick + 0.015f);
            batch.draw(game.art.glow, l.x - bloom, l.y - bloom, bloom * 2f, bloom * 2f);
            batch.setColor(1f, 0.86f, 0.6f, 0.11f * flick);
            batch.draw(game.art.glow, l.x - 6f, l.y - 6f, 12f, 12f);
        }
        float pp = 0.5f + 0.5f * MathUtils.sin(time * 2.4f);
        batch.setColor(0.52f, 0.4f, 1f, 0.2f + 0.1f * pp);
        batch.draw(game.art.glow, map.portalX - 36f, map.portalY + 27f - 36f, 72f, 72f);
        batch.setColor(0.8f, 0.7f, 1f, 0.2f + 0.12f * MathUtils.sin(time * 5.2f));
        batch.draw(game.art.glow, map.portalX - 18f, map.portalY + 27f - 22f, 36f, 40f);
        fx.drawAdditive(batch);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        batch.setColor(Color.WHITE);
        fx.drawText(batch);
        drawHoverHighlight(batch);
    }

    // =========================================================================
    // Hover highlight, dialogue/notice boxes, tooltip, custom cursor
    // =========================================================================

    private void drawHoverHighlight(SpriteBatch batch) {
        float pulse = 0.75f + 0.25f * MathUtils.sin(wallTime * 6f);
        Color thin = tmp.set(1f, 0.86f, 0.56f, 0.34f + 0.16f * pulse);
        boolean hb = hoverBuilding != null && nearBuilding(hoverBuilding);
        boolean hn = hoverNpc != null && nearNpc(hoverNpc);
        boolean hp = hoverPortal && nearPortal();

        for (TownMap.Building b : map.buildings) {
            if (!nearBuilding(b)) continue;
            if (hb && b == hoverBuilding) {
                // chosen target: bold golden corner brackets
                com.badlogic.gdx.math.Rectangle r = b.spriteBounds;
                bracket(batch, Math.round(r.x) - 4, Math.round(r.y) - 4, Math.round(r.x + r.width) + 4,
                        Math.round(r.y + r.height) + 4, tmp.set(1f, 0.84f, 0.5f, 0.72f + 0.28f * pulse));
            } else {
                // in range but not chosen: a simple, thin demonstrative outline around the whole building
                Draw.frame(batch, game.art.white, Math.round(b.spriteBounds.x) - 1, Math.round(b.spriteBounds.y) - 1,
                        Math.round(b.spriteBounds.width) + 2, Math.round(b.spriteBounds.height) + 2, 1f, thin);
            }
            drawInteractSpark(batch, b.x, b.y - 16f);
        }
        for (TownMap.Npc n : map.npcs) {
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
        if (nearPortal()) {
            if (hp) {
                bracket(batch, Math.round(map.portalX) - 28, Math.round(map.portalY) - 4,
                        Math.round(map.portalX) + 28, Math.round(map.portalY) + 64, tmp.set(0.86f, 0.76f, 1f, 0.72f + 0.28f * pulse));
            } else {
                Draw.frame(batch, game.art.white, Math.round(map.portalX) - 25, Math.round(map.portalY) - 1, 50f, 62f, 1f, thin);
            }
            drawInteractSpark(batch, map.portalX, map.portalY + 74f);
        }
        batch.setColor(Color.WHITE);
    }

    /** Bigger bobbing pixel rune-spark (11x9) shown over objects the hero is close enough to click. */
    private void drawInteractSpark(SpriteBatch batch, float wx, float wy) {
        int ix = Math.round(wx);
        int iy = Math.round(wy + MathUtils.sin(wallTime * 4.2f + wx * 0.05f) * 2.6f);
        float pulse = 0.8f + 0.2f * MathUtils.sin(wallTime * 6.5f + wx * 0.1f);
        Color dark = tmp.set(0.05f, 0.035f, 0.06f, 0.86f);
        // dark outer diamond: rows of widths 1,3,5,7,9,7,5,3,1
        int[] halfD = {0, 1, 2, 3, 4, 3, 2, 1, 0};
        for (int k = 0; k < halfD.length; k++) {
            int dy = 4 - k;
            int hw = halfD[k];
            Draw.rect(batch, game.art.white, ix - hw, iy + dy, hw * 2 + 1, 1f, dark);
        }
        // golden middle diamond: rows of widths 1,3,5,7,5,3,1
        Color gold = tmp.set(1f, 0.82f, 0.46f, pulse);
        int[] halfG = {0, 1, 2, 3, 2, 1, 0};
        for (int k = 0; k < halfG.length; k++) {
            int dy = 3 - k;
            int hw = halfG[k];
            Draw.rect(batch, game.art.white, ix - hw, iy + dy, hw * 2 + 1, 1f, gold);
        }
        // bright core diamond + white center pixel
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
        wrapNotice(game.fonts.small, body, bw - 36f);
        int lines = Math.min(3, Math.max(1, noticeLines.size()));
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

    /** Greedy word-wrap for notices (long texts wrap inside the panel). */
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
        if (hoverBuilding != null) {
            nameKey = hoverBuilding.nameKey;
            actionKey = enterable(hoverBuilding) ? "act.enter" : "act.inspect";
            inRange = nearBuilding(hoverBuilding);
        } else if (hoverNpc != null) {
            nameKey = hoverNpc.nameKey;
            actionKey = "act.talk";
            inRange = nearNpc(hoverNpc);
        } else if (hoverPortal) {
            nameKey = "hover.portal";
            actionKey = "act.enter";
            inRange = nearPortal();
        }
        if (nameKey == null) return;
        // action word only when the hero is actually close enough to click; otherwise just the name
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

    // pixel-art arrow cursor (hotspot at the top-left tip), shaded parchment + rune-blue gem;
    // the "active" palette turns it warm gold and adds a small rune sparkle when pointing at something in reach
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
    private static final Color CUR_GEM = Colors.hex("#e3a04c"); // warm ember inlay (no cold blue pixels)
    private static final Color CUR_HI_ACTIVE = Colors.hex("#fff7dc");
    private static final Color CUR_FILL_ACTIVE = Colors.hex("#ffd584");
    private static final Color CUR_SHADE_ACTIVE = Colors.hex("#d5974c");
    private static final Color CUR_GEM_ACTIVE = Colors.hex("#fff0b8");

    /** True when the global trees button is hovered and clickable right now. */
    private boolean treeButtonHover() {
        return !paused && !journalOpen && !dialogue.isOpen() && !game.updateOverlay.isOpen()
                && hud.treeButtonHover(mouseLogicalX, mouseLogicalY, viewWidth, false);
    }

    private void drawCursor(SpriteBatch batch) {
        int tx = Math.round(mouseLogicalX);
        int ty = Math.round(mouseLogicalY);
        boolean active = !paused && !journalOpen && (dialogue.isOpen()
                ? (dialogue.isChoosing() && dialogue.hoverOption(game, mouseLogicalX, mouseLogicalY, viewWidth) >= 0)
                : (hoverInRange() || treeButtonHover()));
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
        // subtle glint near the tip; pulse the rune gem a little in the default state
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

    private void text(SpriteBatch batch, BitmapFont font, String s, float x, float y, Color color, boolean shadow) {
        PixelText.draw(batch, layout, font, s, x, y, color, shadow);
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
        // explicit dev --window WxH is honoured as-is (used to verify non-16:9 adaptive canvases)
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

    private float rand(float min, float max) {
        return min + rng.nextFloat() * (max - min);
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
