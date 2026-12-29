package com.learnmagic.data;

import com.learnmagic.gameplay.RuneMatcher;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameDataTest {
    @Test
    void loadsAllSandboxContent() {
        GameData data = GameData.loadFromClasspath();
        assertEquals(4, data.elements.size());
        assertEquals(4, data.effects.size());
        // 4 elemental kits (bolt + bloom each) + the dark spark; 4 rune triples (lance + ring + ultimate wave) + the dark rift
        assertEquals(9, data.spells.size());
        assertEquals(13, data.runes.size());
        for (ElementDef el : data.elements) {
            int waves = 0;
            for (RuneDef r : data.runes) if (el.id.equals(r.element) && "wave".equals(r.archetype)) waves++;
            assertEquals(1, waves, el.id + " has one ultimate wave rune");
        }
        assertEquals("wave", data.rune("rune_flame_wave").archetype);
        assertEquals("wave", data.rune("rune_gale_wave").archetype);
        assertTrue(data.rune("rune_flame_wave").glyph.length >= 12, "the ultimate seals are long");
        for (ElementDef el : data.elements) {
            int spellsOfElement = 0;
            for (SpellDef s : data.spells) if (el.id.equals(s.element)) spellsOfElement++;
            assertEquals(2, spellsOfElement, el.id + " has a bolt and a bloom");
        }
        assertEquals("dark_spark", data.spell("dark_spark").id);
        assertEquals("dark", data.spell("dark_spark").element);
        assertEquals("dark", data.rune("rune_dark_rift").element);
        assertEquals(2, data.enemies.size());

        assertEquals("burn", data.element("fire").statusEffect);
        assertNotNull(data.effect("burn"));
        assertTrue(data.effect("burn").isDot());
        assertTrue(data.effect("slow").isSlow());
        assertTrue(data.effect("stagger").isStun());
        assertTrue(data.effect("knockback").isInstant());

        SpellDef spark = data.spell("fire_spark");
        assertEquals("projectile", spark.archetype);
        assertNotNull(spark.quick);
        assertNotNull(spark.charged);
        assertEquals("fire_bloom", data.spell("fire_bloom").id);
        assertEquals("blast", data.spell("fire_bloom").archetype);

        RuneDef lance = data.rune("rune_ember_lance");
        assertEquals("lance", lance.archetype);
        assertTrue(lance.glyph.length >= 2);
        assertTrue(lance.timeLimit > 0f);
        assertEquals("nova", data.rune("rune_cinder_ring").archetype);

        EnemyDef imp = data.enemy("cinder_imp");
        assertEquals("melee", imp.ai);
        assertEquals("ranged", data.enemy("ash_wisp").ai);
        assertTrue(imp.orbsMax >= imp.orbsMin);
    }

    @Test
    void everyShippedCombatRuneCanBeTracedSuccessfully() {
        GameData data = GameData.loadFromClasspath();
        for (RuneDef rune : data.runes) {
            float[][] traced = RuneMatcher.resample(rune.glyph, 60);
            for (int i = 0; i < traced.length; i++) {
                // small hand wobble, like a real player following the contour
                traced[i][0] += (float) Math.sin(i * 0.7) * 0.012f;
                traced[i][1] += (float) Math.cos(i * 0.9) * 0.012f;
            }
            RuneMatcher.Result res = RuneMatcher.evaluate(rune.glyph, traced, rune.timeLimit * 0.5f, rune.timeLimit, rune.threshold);
            assertTrue(res.success, rune.id + " should be traceable: score=" + res.score + " acc=" + res.accuracy);
            assertTrue(res.power > 1.0f, rune.id + " should get a power bonus when traced well");
        }
    }
}
