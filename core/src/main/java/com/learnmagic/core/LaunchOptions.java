package com.learnmagic.core;

/** Command-line switches used by DesktopLauncher (mostly for dev screenshots). */
public final class LaunchOptions {
    /** Starting language from the dev flag --lang; null = not given (the saved setting or the default "ru" wins). */
    public String lang;
    /** Drive the hero automatically: useful for automated visual checks. */
    public boolean demo;
    /** Dev: with --demo keep the current save (fight with the built loadout; the run is still not saved). */
    public boolean keepRun;
    /** Dev: open the Updates modal right away (screenshots / flow checks). */
    public boolean openUpdates;
    /** Dev: start with the pause menu open (screenshots). */
    public boolean openPaused;
    /** Internal: wait for this process id to exit before starting (used when restarting into a downloaded update). */
    public long afterUpdatePid = -1;
    /** Close after N seconds; <= 0 disables. */
    public float autoClose = -1f;
    /** Path to save a PNG screenshot of the back buffer. */
    public String screenshot;
    public float screenshotAfter = 3f;
    /** Exit right after taking the screenshot. */
    public boolean exitAfterShot = true;
    /** Dev: kill the hero automatically at N seconds (to check death/respawn flow). */
    public float demoKillAt = -1f;
    /** Starting window size (dev switch --window WxH); the viewport letterboxes as needed. */
    public int windowWidth = 1280;
    public int windowHeight = 720;
    /** Dev: start in fullscreen right away (to verify fullscreen scaling). */
    public boolean fullscreen;
    /** Dev: toggle fullscreen at these elapsed seconds (e.g. {1.0f, 2.2f} to test fullscreen -> windowed). */
    public float[] testToggleFullscreenAt;
    /** Dev: pause automatically at N seconds (to verify the pause overlay). */
    public float testPauseAt = -1f;
    /** Dev: ignore the saved run and start fresh (new orbs = 0, default town/clearing start). */
    public boolean freshRun;
    /** Dev: force start scene "town" or "clearing" (overrides the save). */
    public String scene;
    /** Dev: "X,Y" spawn point override in the current scene (for screenshots/inspection). */
    public String spawn;
    /** Dev: force custom cursor position in logical HUD coordinates "X,Y" (for hover screenshots). */
    public String uiMouse;
    /** Dev: sigil forge screen auto-traces a scripted stroke and shows the result (screenshots). */
    public boolean forgeDemo;
    /** Dev: open the dialogue of this NPC id right away in town/interiors (screenshots). */
    public String devDialog;
    /** Dev: in that dialogue automatically choose topic N (0-based) once it is open. */
    public int devDialogChoose = -1;
    /** Dev: open the town journal overlay right away (screenshots). */
    public boolean devJournal;
    /** Dev: add N orbs of EVERY element on start (to reach quest/tree states in screenshots). */
    public int giveOrbs;
    /** Dev: pretend the newest GitHub release is this version (no network; updater screenshots). */
    public String fakeUpdate;
    /** Dev: together with fakeUpdate: the update is already downloaded and ready to restart. */
    public boolean fakeUpdateReady;
    /** Dev: add N orbs of power on start (Core Tree sockets, screenshots). */
    public int givePower;
    /** Dev: add N dark (corrupted) orbs on start (orb crucible / tray screenshots). */
    public int giveDark;
    /** Dev: the clearing is started as a DARK location (dark sky, dark-orb floor spots and drops). */
    public boolean darkZone;
    /** Dev: preselect the hero's own element ("fire"/"water"/"earth"/"air") — the ritual is auto-done. */
    public String element;
    /** Dev: teach every spell and rune at start (Slots tab / loadout screenshots). */
    public boolean learnAll;
    /** Dev: open the main menu even when a dev scene / flag would normally skip it. */
    public boolean menu;
    /** Dev: tab of the hero window for --scene tree ("summary", "core", "weapon", "runes"). */
    public String treeTab;
    /** Dev: open the seal cognition overlay for this spell / rune id (cognition desk mode is implied). */
    public String devSeal;
    /** Dev: with --seal: trace the seal automatically (screenshots / flow checks). */
    public boolean sealDemo;
    /** Dev: comma-separated item ids put into the bag on start ("apprentice_wand,apple,..."). */
    public String giveItems;
    /** Dev: training-dummy practice auto-casts spells at the dummy (screenshots). */
    public boolean trainDemo;
    /** Dev: initial pan of the tree layer in the hero window (x,y, screenshots of the panned tree). */
    public String treePan;
    /** Dev: open the Book of Knowledge overlay right away in the library (screenshots). */
    public boolean devBook;
    /** Dev: shop screen auto-buys an apple and a loaf of bread once (screenshots). */
    public boolean shopDemo;
    /** Dev: sub-screens (shop, sigil forge) leave back to their origin after N seconds (flow checks). */
    public float autoBackAt = -1f;
    /**
     * Dev: scripted left clicks for end-to-end flow checks, "t:x,y;t:x,y" where t is the
     * screen's wall-clock second and x,y are logical coordinates (the cursor is moved there).
     */
    public String devClicks;
    public float[] devClickTimes;
    public float[] devClickX;
    public float[] devClickY;
}
