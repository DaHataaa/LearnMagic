package com.learnmagic.engine;

import com.badlogic.gdx.math.Vector2;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-logic checks for the Learn Magic engine: push-out sliding and light flicker. */
class EngineTest {

    @Test
    void circleColliderSlidesAlongMovement() {
        Colliders c = new Colliders(0f, 0f, 100f, 100f);
        c.addCircle(50f, 50f, 10f);
        Vector2 pos = new Vector2(20f, 36f);
        // move right and slightly up into the bottom of the circle
        c.slideMove(pos, 30f, 4f, 5f);
        float dx = pos.x - 50f;
        float dy = pos.y - 50f;
        float dist = (float) Math.sqrt(dx * dx + dy * dy);
        assertTrue(dist >= 15f - 0.01f, "circle must stay outside the collider");
        assertTrue(pos.x > 45f, "horizontal motion should survive, not stop dead");
        assertTrue(pos.y < 36f, "collision pushes the hero below the circle");
    }

    @Test
    void rectColliderSlidesAlongWall() {
        Colliders c = new Colliders(0f, 0f, 100f, 100f);
        c.addRect(60f, 0f, 10f, 100f);
        Vector2 pos = new Vector2(50f, 50f);
        // diagonal move into a vertical wall: vertical (tangential) motion continues
        c.slideMove(pos, 8f, 10f, 4f);
        assertTrue(pos.x <= 56f + 0.01f, "hero must not penetrate the wall");
        assertEquals(60f, pos.y, 0.01f, "tangential part of the diagonal move is kept");
        assertFalse(c.hits(pos.x, pos.y, 4f));
    }

    @Test
    void worldBoundsClampMovement() {
        Colliders c = new Colliders(8f, 8f, 100f, 100f);
        Vector2 pos = new Vector2(12f, 50f);
        c.slideMove(pos, -20f, 5f, 5f);
        assertEquals(13f, pos.x, 0.001f);
        assertEquals(55f, pos.y, 0.001f);
    }

    @Test
    void flickerStaysInStableRange() {
        Light2D steady = new Light2D(0f, 0f, 10f, 1f, 1f, 1f, 0.8f);
        assertEquals(0.8f, steady.intensityAt(3.3f), 0.0001f);
        Light2D flame = new Light2D(0f, 0f, 10f, 1f, 1f, 1f, 1.0f);
        flame.flickerSpeed = 1f;
        for (float t = 0f; t < 20f; t += 0.137f) {
            float v = flame.intensityAt(t);
            assertTrue(v >= 0.64f - 0.001f && v <= 1.0f + 0.001f, "flicker out of range: " + v);
        }
    }
}
