package com.learnmagic.sandbox;

import com.learnmagic.data.GameData;
import com.learnmagic.data.RuneDef;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RuneDrawingTest {
    @Test
    void penOnlyStartsNearContourEndpointAndThenCollectsStroke() {
        RuneDef rune = GameData.loadFromClasspath().rune("rune_ember_lance");
        RuneDrawing rd = new RuneDrawing(rune, 0, 100f, 100f, 100f, 1f, 0f);

        // pointer far from both contour endpoints: nothing is collected (aiming before tracing is fine)
        rd.addPointer(rd.worldX(0.5f), rd.worldY(0.56f), false);
        assertFalse(rd.started);
        assertEquals(0, rd.points.size());

        // touching the start point starts the stroke and snaps to the contour start
        float[] first = rune.glyph[0];
        rd.addPointer(rd.worldX(first[0] + 0.04f), rd.worldY(first[1] - 0.03f), false);
        assertTrue(rd.started);
        assertEquals(1, rd.points.size());
        assertEquals(first[0], rd.points.get(0)[0], 1e-4f);
        assertEquals(first[1], rd.points.get(0)[1], 1e-4f);

        // subsequent movement adds normalized points
        rd.addPointer(rd.worldX(0.30f), rd.worldY(0.22f), false);
        assertTrue(rd.points.size() >= 2);
        float[] last = rd.points.get(rd.points.size() - 1);
        assertEquals(0.30f, last[0], 0.02f);
    }

    @Test
    void tracingMayAlsoStartFromTheEndPoint() {
        RuneDef rune = GameData.loadFromClasspath().rune("rune_cinder_ring");
        RuneDrawing rd = new RuneDrawing(rune, 1, 0f, 0f, 100f, 0f, 1f);
        float[] end = rune.glyph[rune.glyph.length - 1];
        rd.addPointer(rd.worldX(end[0]), rd.worldY(end[1]), false);
        assertTrue(rd.started);
        assertEquals(1, rd.points.size());
        assertEquals(end[0], rd.points.get(0)[0], 1e-4f);
        assertEquals(end[1], rd.points.get(0)[1], 1e-4f);
    }
}
