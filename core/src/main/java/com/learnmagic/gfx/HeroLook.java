package com.learnmagic.gfx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.learnmagic.core.RunState;
import com.learnmagic.gameplay.Items;

/**
 * Armour on the hero sprite: the equipped head, body, legs and boots pieces are drawn as small
 * pixel overlays aligned with the 16x20 hero frame. The same call serves the world (one sprite
 * pixel = 1 world unit) and the big hero preview of the hero window (one sprite pixel = 4 px).
 */
public final class HeroLook {
    private HeroLook() {
    }

    /**
     * Draws the equipped armour over a hero frame whose bottom-left corner is (x, y) and whose
     * sprite pixel is {@code px} logical pixels wide. {@code tmp} is a scratch colour.
     */
    public static void drawArmor(SpriteBatch batch, TextureRegion white, float x, float y, float px, RunState run, Color tmp) {
        if (run == null) return;
        int[] order = {Items.SLOT_LEGS, Items.SLOT_BOOTS, Items.SLOT_BODY, Items.SLOT_HEAD};
        for (int slot : order) {
            String id = Items.equippedArmor(run, slot);
            if (id == null) continue;
            if (slot == Items.SLOT_LEGS) {
                rect(batch, white, x, y, px, 5, 16, 2, 2, tint(id, 1f, 0f, 0.94f, tmp));
                rect(batch, white, x, y, px, 9, 16, 2, 2, tint(id, 1f, 0f, 0.94f, tmp));
            } else if (slot == Items.SLOT_BOOTS) {
                rect(batch, white, x, y, px, 4, 17, 3, 2, tint(id, 0.95f, 0f, 0.96f, tmp));
                rect(batch, white, x, y, px, 9, 17, 3, 2, tint(id, 0.95f, 0f, 0.96f, tmp));
                rect(batch, white, x, y, px, 4, 18, 3, 1, tint(id, 0.55f, 0f, 0.96f, tmp));
                rect(batch, white, x, y, px, 9, 18, 3, 1, tint(id, 0.55f, 0f, 0.96f, tmp));
            } else if (slot == Items.SLOT_BODY) {
                rect(batch, white, x, y, px, 5, 9, 6, 5, tint(id, 1f, 0f, 0.74f, tmp));
                rect(batch, white, x, y, px, 4, 9, 2, 2, tint(id, 0.82f, 0f, 0.86f, tmp));
                rect(batch, white, x, y, px, 10, 9, 2, 2, tint(id, 0.82f, 0f, 0.86f, tmp));
                rect(batch, white, x, y, px, 6, 9, 4, 1, tint(id, 1.1f, 0.1f, 0.85f, tmp));
                rect(batch, white, x, y, px, 5, 13, 6, 1, tint(id, 0.58f, 0f, 0.88f, tmp));
                rect(batch, white, x, y, px, 7, 11, 2, 1, tint(id, 1.2f, 0.14f, 0.95f, tmp));
            } else if (slot == Items.SLOT_HEAD) {
                rect(batch, white, x, y, px, 4, 2, 8, 2, tint(id, 1f, 0f, 0.86f, tmp));
                rect(batch, white, x, y, px, 5, 1, 6, 1, tint(id, 0.78f, 0f, 0.82f, tmp));
                rect(batch, white, x, y, px, 7, 2, 2, 1, tint(id, 1.2f, 0.16f, 0.96f, tmp));
            }
        }
    }

    /** One rectangle in sprite pixel coordinates (row 0 = top of the 16x20 frame). */
    private static void rect(SpriteBatch batch, TextureRegion white, float x, float y, float px,
                             int col, int row, int w, int h, Color c) {
        Draw.rect(batch, white, x + col * px, y + (20 - row - h) * px, w * px, h * px, c);
    }

    private static Color tint(String id, float mul, float add, float alpha, Color out) {
        Items.Def d = Items.byId(id);
        Color c = d == null ? Colors.hex("#d9c49a") : Colors.hex(d.tintHex);
        out.set(Math.min(1f, c.r * mul + add), Math.min(1f, c.g * mul + add), Math.min(1f, c.b * mul + add), alpha);
        return out;
    }
}
