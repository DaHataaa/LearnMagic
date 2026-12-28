package com.learnmagic.gfx;

import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.utils.viewport.Viewport;

/**
 * Adaptive pixel viewport. The logical height is fixed at 360 world units and
 * the logical width follows the real window aspect ratio (560x360 on 16:10,
 * 640x360 on 16:9, 840x360 on 21:9, ...). The full window is always used, so
 * there are NEVER black bars in windowed, maximized or fullscreen modes on
 * any monitor (ultrawide included); wider screens simply see more of the world.
 *
 * Nearest filtering keeps pixel edges hard. Integer scales (720p => x2,
 * 1080p => x3, 1440p => x4) give perfectly uniform pixels.
 */
public final class PixelViewport extends Viewport {
    private final float baseHeight;
    private float logicalWidth = 640f;

    public PixelViewport(float baseHeight, Camera camera) {
        super();
        this.baseHeight = baseHeight;
        setWorldSize(640f, baseHeight);
        setCamera(camera);
    }

    /** Updates logical/camera dimensions for the given window and fills it completely. */
    public float updateToWindow(int screenWidth, int screenHeight, boolean centerCamera) {
        if (screenWidth <= 0 || screenHeight <= 0) return logicalWidth;
        float aspect = screenWidth / (float) screenHeight;
        float lw = Math.max(440f, baseHeight * aspect); // don't squeeze absurdly narrow windows
        logicalWidth = lw;
        setWorldSize(lw, baseHeight);
        setScreenBounds(0, 0, screenWidth, screenHeight);
        apply(centerCamera);
        return lw;
    }

    public float logicalWidth() {
        return logicalWidth;
    }

    @Override
    public void update(int screenWidth, int screenHeight, boolean centerCamera) {
        updateToWindow(screenWidth, screenHeight, centerCamera);
    }
}
