package com.learnmagic.sandbox;

/** Per-frame input snapshot. Filled either from real devices or by DemoDriver. */
public final class InputState {
    /** Desired movement direction (not necessarily normalized). */
    public float moveX;
    public float moveY;
    /** Aim point in world coordinates (mouse cursor position projected into the arena). */
    public float aimWorldX;
    public float aimWorldY;

    public boolean quickPressed;
    /** True while the left mouse button is held (also used to trace combat runes). */
    public boolean pointerHeld;
    public boolean chargePressed;
    public boolean chargeHeld;
    /** Space pressed this frame (dash toward the aim point). */
    public boolean dashPressed;

    /** 0/1 when spell slot 1/2 was pressed this frame, else -1. */
    public int selectSpell = -1;
    /** Rune slot currently held (0/1) or -1. */
    public int runeHeld = -1;

    public boolean toggleLang;
    public boolean reset;
    public boolean toggleFullscreen;

    public void clearEdges() {
        quickPressed = false;
        chargePressed = false;
        dashPressed = false;
        selectSpell = -1;
        toggleLang = false;
        reset = false;
        toggleFullscreen = false;
    }
}
