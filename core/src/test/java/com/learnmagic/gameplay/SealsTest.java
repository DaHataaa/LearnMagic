package com.learnmagic.gameplay;

import com.learnmagic.core.RunState;
import com.learnmagic.data.ElementDef;
import com.learnmagic.data.GameData;
import com.learnmagic.data.RuneDef;
import com.learnmagic.data.SpellDef;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Seals of knowledge: every spell and rune has a seal; a rune's seal is its own glyph, a
 * spell's seal is a different, longer knot; later knowledge is longer and harder to trace;
 * the ritual and the dark orbs gate what can be cognized.
 */
class SealsTest {
    private static final GameData DATA = GameData.loadFromClasspath();

    @Test
    void everySpellAndRuneHasASealWithItsOwnRules() {
        for (SpellDef s : DATA.spells) {
            Seals.Seal seal = Seals.forId(DATA, s.id);
            assertNotNull(seal, s.id);
            assertFalse(seal.rune, s.id + " is a spell seal");
            assertTrue(seal.glyph.length >= 8, s.id + " seal is a real glyph");
            assertTrue(seal.timeLimit > 0f && seal.threshold > 0f, s.id);
            assertEquals(Seals.spellTier(s), seal.tier, s.id);
        }
        for (RuneDef r : DATA.runes) {
            Seals.Seal seal = Seals.forId(DATA, r.id);
            assertNotNull(seal, r.id);
            assertTrue(seal.rune, r.id + " is a rune seal");
            assertTrue(seal.glyph == r.glyph, r.id + ": a rune's seal is the rune's own glyph");
            assertEquals(r.timeLimit, seal.timeLimit, 1e-6f, r.id);
            assertEquals(r.threshold, seal.threshold, 1e-6f, r.id);
        }
        assertNull(Seals.forId(DATA, "no_such_thing"));
    }

    @Test
    void spellSealsDifferFromRuneSealsAndLaterOnesAreLongerAndHarder() {
        for (ElementDef el : DATA.elements) {
            Seals.Seal bolt = Seals.forId(DATA, Teaching.boltSpell(DATA, el.id));
            Seals.Seal bloom = Seals.forId(DATA, Teaching.bloomSpell(DATA, el.id));
            Seals.Seal lance = Seals.forId(DATA, Teaching.lanceRune(DATA, el.id));
            Seals.Seal ring = Seals.forId(DATA, Teaching.ringRune(DATA, el.id));
            Seals.Seal wave = Seals.forId(DATA, Teaching.waveRune(DATA, el.id));
            float lBolt = RuneMatcher.polylineLength(bolt.glyph);
            float lBloom = RuneMatcher.polylineLength(bloom.glyph);
            float lLance = RuneMatcher.polylineLength(lance.glyph);
            float lRing = RuneMatcher.polylineLength(ring.glyph);
            float lWave = RuneMatcher.polylineLength(wave.glyph);
            assertTrue(lBloom > lBolt * 1.5f, el.id + ": the bloom seal is much longer than the bolt seal");
            assertTrue(lLance > lBolt, el.id + ": the lance rune is a longer stroke than the bolt seal");
            assertTrue(lRing > lLance, el.id + ": the ring glyph is longer than the lance glyph");
            assertTrue(lWave > lRing, el.id + ": the ultimate wave glyph is the longest rune");
            assertTrue(lBloom > 2.0f, el.id + ": spell seals are drawn out (length " + lBloom + ")");
            assertTrue(bloom.tier > bolt.tier && bloom.timeLimit > bolt.timeLimit, el.id);
            assertTrue(wave.tier > ring.tier && wave.tier > lance.tier, el.id);
            assertTrue(wave.timeLimit > ring.timeLimit && ring.timeLimit > lance.timeLimit, el.id);
            assertTrue(wave.threshold > lance.threshold, el.id + ": the ultimate seal demands a cleaner stroke");
        }
        Seals.Seal darkSpark = Seals.forId(DATA, Teaching.darkSpell(DATA));
        Seals.Seal bloom = Seals.forId(DATA, Teaching.bloomSpell(DATA, "fire"));
        assertTrue(RuneMatcher.polylineLength(darkSpark.glyph) > RuneMatcher.polylineLength(bloom.glyph),
                "the dark seal is longer than the first bloom seals");
        assertEquals(2, darkSpark.tier);
        assertTrue(darkSpark.timeLimit > bloom.timeLimit && darkSpark.threshold > bloom.threshold);
        Seals.Seal darkRift = Seals.forId(DATA, Teaching.darkRune(DATA));
        Seals.Seal ring = Seals.forId(DATA, Teaching.ringRune(DATA, "fire"));
        assertTrue(RuneMatcher.polylineLength(darkRift.glyph) > RuneMatcher.polylineLength(ring.glyph),
                "the dark rift glyph is longer than a light ring glyph");
        assertEquals(3, darkRift.tier);
        assertTrue(darkRift.threshold > ring.threshold);
    }

    @Test
    void sealsOfDifferentSpellsAreDifferent() {
        String[] blooms = new String[4];
        for (int i = 0; i < 4; i++) blooms[i] = Teaching.bloomSpell(DATA, DATA.elements.get(i).id);
        for (int i = 0; i < 4; i++) {
            float[][] a = Seals.forId(DATA, blooms[i]).glyph;
            for (int j = i + 1; j < 4; j++) {
                float[][] b = Seals.forId(DATA, blooms[j]).glyph;
                float diff = 0f;
                for (int k = 0; k < Math.min(a.length, b.length); k++) diff += Math.abs(a[k][0] - b[k][0]) + Math.abs(a[k][1] - b[k][1]);
                assertTrue(diff > 0.05f, blooms[i] + " and " + blooms[j] + " share the same seal");
            }
        }
    }

    @Test
    void beltsListOwnKitAndDarkSeals() {
        RunState run = new RunState();
        assertEquals(new ArrayList<String>(java.util.Arrays.asList(Teaching.darkSpell(DATA))), Seals.weaponSeals(run, DATA),
                "before the ritual only the dark spell is listed (and locked)");
        assertEquals(new ArrayList<String>(java.util.Arrays.asList(Teaching.darkRune(DATA))), Seals.runeSeals(run, DATA));
        Teaching.chooseElement(run, DATA, "earth");
        assertEquals(java.util.Arrays.asList("earth_shard", "earth_bloom", "dark_spark"), Seals.weaponSeals(run, DATA));
        assertEquals(java.util.Arrays.asList("rune_stone_lance", "rune_stone_ring", "rune_quake_wave", "rune_dark_rift"),
                Seals.runeSeals(run, DATA));
    }

    @Test
    void statesFollowTheRitualTheChainAndDarkTuition() {
        RunState run = new RunState();
        // no element yet: nothing can be cognized
        assertEquals(Seals.ST_LOCKED, Seals.state(run, DATA, "water_bloom"));
        assertEquals(Seals.NEED_ELEMENT, Seals.needKey(run, DATA, "rune_dark_rift"));
        assertFalse(Seals.cognize(run, DATA, "water_bloom"));

        Teaching.chooseElement(run, DATA, "water");
        assertEquals(Seals.ST_KNOWN, Seals.state(run, DATA, "water_bolt"), "the ritual awakens the bolt");
        assertEquals(Seals.ST_AVAILABLE, Seals.state(run, DATA, "water_bloom"));
        assertEquals(Seals.ST_AVAILABLE, Seals.state(run, DATA, "rune_frost_lance"));
        // the chain: ring after lance, ultimate wave after ring
        assertEquals(Seals.ST_LOCKED, Seals.state(run, DATA, "rune_frost_ring"));
        assertEquals(Teaching.lanceRune(DATA, "water"), Seals.prereqId(DATA, "rune_frost_ring"));
        assertEquals(Seals.NEED_PREV, Seals.needKey(run, DATA, "rune_frost_ring"));
        assertEquals(Seals.NEED_PREV, Seals.needKey(run, DATA, "rune_tide_wave"));
        assertEquals(Teaching.ringRune(DATA, "water"), Seals.prereqId(DATA, "rune_tide_wave"));
        // dark seals: tuition in dark orbs, the rift also needs the dark spark first
        assertEquals(Seals.ST_LOCKED, Seals.state(run, DATA, "dark_spark"));
        assertEquals(Seals.NEED_DARK, Seals.needKey(run, DATA, "dark_spark"));
        assertEquals(Seals.DARK_SPELL_COST, Seals.darkCost(DATA, "dark_spark"));
        assertEquals(Seals.DARK_RUNE_COST, Seals.darkCost(DATA, "rune_dark_rift"));
        assertEquals(0, Seals.darkCost(DATA, "water_bloom"));
        assertEquals(0, Seals.darkCost(DATA, "rune_frost_lance"));
        Teaching.learn(run, "dark_spark");
        assertEquals(Seals.NEED_DARK, Seals.needKey(run, DATA, "rune_dark_rift"), "rift: first the spark, then 3 dark orbs");
        assertEquals(Teaching.darkSpell(DATA), Seals.prereqId(DATA, "rune_dark_rift"));
        run.darkOrbs = Seals.DARK_RUNE_COST;
        assertEquals(Seals.ST_AVAILABLE, Seals.state(run, DATA, "rune_dark_rift"));
    }

    @Test
    void cognizingLearnsAndPaysDarkOrbsOnlyOnSuccess() {
        RunState run = new RunState();
        Teaching.chooseElement(run, DATA, "water");
        int[] orbsBefore = run.elementOrbs.clone();
        assertTrue(Seals.cognize(run, DATA, "water_bloom"));
        assertTrue(Teaching.isLearned(run, "water_bloom"));
        assertFalse(Seals.cognize(run, DATA, "water_bloom"), "already known");
        assertArrayEquals(orbsBefore, run.elementOrbs); // the light seals are free
        // chain enforced
        assertFalse(Seals.cognize(run, DATA, "rune_frost_ring"));
        assertTrue(Seals.cognize(run, DATA, "rune_frost_lance"));
        assertTrue(Seals.cognize(run, DATA, "rune_frost_ring"));
        assertTrue(Seals.cognize(run, DATA, "rune_tide_wave"));
        assertFalse(Seals.cognize(run, DATA, "rune_frost_lance"));
        // dark seals: no orbs, no knowledge; two orbs for the spark, three for the rift
        assertFalse(Seals.cognize(run, DATA, "dark_spark"));
        assertFalse(Teaching.isLearned(run, "dark_spark"));
        run.darkOrbs = 4;
        assertTrue(Seals.cognize(run, DATA, "dark_spark"));
        assertEquals(2, run.darkOrbs, "2 dark orbs spent");
        assertTrue(Teaching.isLearned(run, "dark_spark"));
        assertFalse(Seals.cognize(run, DATA, "rune_dark_rift"), "only 2 dark orbs left, the rift needs 3");
        assertEquals(2, run.darkOrbs, "a failed attempt never spends orbs");
        run.darkOrbs = 3;
        assertTrue(Seals.cognize(run, DATA, "rune_dark_rift"));
        assertEquals(0, run.darkOrbs);
        assertTrue(Teaching.isLearned(run, "rune_dark_rift"));
        assertArrayEquals(orbsBefore, run.elementOrbs); // elemental orbs are never tuition
        // the learned kit feeds the battle loadout: water bolt + bloom, frost lance + ring
        assertArrayEquals(new String[]{"water_bolt", "water_bloom"}, Loadout.spellIds(run, DATA));
        assertArrayEquals(new String[]{"rune_frost_lance", "rune_frost_ring"}, Loadout.runeIds(run, DATA));
    }

    @Test
    void everySealCanBeTracedByASteadyHandAndRejectsAScribble() {
        ArrayList<String> ids = new ArrayList<>();
        for (SpellDef s : DATA.spells) ids.add(s.id);
        for (RuneDef r : DATA.runes) ids.add(r.id);
        for (String id : ids) {
            Seals.Seal seal = Seals.forId(DATA, id);
            float[][] traced = RuneMatcher.resample(seal.glyph, 80);
            for (int i = 0; i < traced.length; i++) {
                traced[i][0] += (float) Math.sin(i * 0.7) * 0.010f;
                traced[i][1] += (float) Math.cos(i * 0.9) * 0.010f;
            }
            RuneMatcher.Result ok = RuneMatcher.evaluate(seal.glyph, traced, seal.timeLimit * 0.55f, seal.timeLimit, seal.threshold);
            assertTrue(ok.success, id + " seal should be traceable: score=" + ok.score + " acc=" + ok.accuracy);
            assertTrue(ok.power > 1.0f, id + " rewards a clean trace");
            // a tiny scribble in the middle of the plate never passes
            float[][] scribble = new float[16][2];
            for (int i = 0; i < scribble.length; i++) {
                scribble[i][0] = 0.45f + 0.06f * (i % 3);
                scribble[i][1] = 0.45f + 0.05f * (i % 4);
            }
            RuneMatcher.Result bad = RuneMatcher.evaluate(seal.glyph, scribble, 0.5f, seal.timeLimit, seal.threshold);
            assertFalse(bad.success, id + " seal must reject a scribble");
            // tracing too slowly also fails
            RuneMatcher.Result slow = RuneMatcher.evaluate(seal.glyph, traced, seal.timeLimit * 1.2f, seal.timeLimit, seal.threshold);
            assertFalse(slow.success, id + " seal must respect its time limit");
        }
    }
}
