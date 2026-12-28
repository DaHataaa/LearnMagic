package com.learnmagic.engine;

import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;

/**
 * Simple integer tile grid rendered from a palette of TextureRegions. Used by
 * Hearthglen now and ready for future zones (multiple layers can be drawn by
 * simply calling draw with different tile arrays / palettes).
 */
public final class TileMap {
    public final int cols;
    public final int rows;
    public final int tileSize;
    public final int[][] tiles;

    public TileMap(int cols, int rows, int tileSize) {
        this.cols = cols;
        this.rows = rows;
        this.tileSize = tileSize;
        this.tiles = new int[cols][rows];
    }

    public float worldWidth() {
        return cols * (float) tileSize;
    }

    public float worldHeight() {
        return rows * (float) tileSize;
    }

    public int get(int x, int y) {
        if (x < 0 || y < 0 || x >= cols || y >= rows) return 0;
        return tiles[x][y];
    }

    public void set(int x, int y, int tile) {
        if (x < 0 || y < 0 || x >= cols || y >= rows) return;
        tiles[x][y] = tile;
    }

    /** Draws only the tiles visible through the camera (plus a small margin). */
    public void draw(SpriteBatch batch, TextureRegion[] palette, OrthographicCamera cam, float margin) {
        float cx = cam.position.x;
        float cy = cam.position.y;
        float halfW = cam.viewportWidth * 0.5f;
        float halfH = cam.viewportHeight * 0.5f;
        int x0 = Math.max(0, (int) Math.floor((cx - halfW - margin) / tileSize));
        int x1 = Math.min(cols - 1, (int) Math.floor((cx + halfW + margin) / tileSize));
        int y0 = Math.max(0, (int) Math.floor((cy - halfH - margin) / tileSize));
        int y1 = Math.min(rows - 1, (int) Math.floor((cy + halfH + margin) / tileSize));
        batch.setColor(1f, 1f, 1f, 1f);
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                int t = tiles[x][y];
                TextureRegion region = palette[t % palette.length];
                batch.draw(region, x * tileSize, y * tileSize, tileSize, tileSize);
            }
        }
    }
}
