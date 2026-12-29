package com.learnmagic.gameplay;

import com.badlogic.gdx.utils.JsonValue;
import com.learnmagic.core.RunState;
import com.learnmagic.sandbox.Arena;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Orb crafting at the Orb Crucible: the light orb of power is fused from one orb of every
 * element, the corrupted dark orb is tempered from 10 orbs of power, and dark orbs only
 * ever drop in a dark location. Also checks the art sheet / texts that back the feature.
 */
class OrbCraftingTest {
    private static final String[] CRUCIBLE_KEYS = {
            "crucible.title", "crucible.hint",
            "crucible.power.name", "crucible.power.tag", "crucible.power.desc", "crucible.power.can", "crucible.power.need",
            "crucible.dark.name", "crucible.dark.tag", "crucible.dark.desc", "crucible.dark.can", "crucible.dark.need",
            "crucible.btn.fuse", "crucible.btn.temper", "crucible.btn.all", "crucible.noOrbs",
            "crucible.power.done", "crucible.dark.done",
            "orb.power", "orb.dark", "ui.orb.dark", "act.melt", "prop.crucible.name", "prop.crucible.notice",
            "prop.cabinet.dark", "shop.hint.orbs"
    };

    @Test
    void powerOrbNeedsOneOrbOfEveryElement() {
        RunState run = new RunState();
        run.elementOrbs = new int[]{3, 2, 0, 4};
        assertEquals(0, OrbCrafting.maxPowerCrafts(run), "without earth nothing can be fused");
        assertEquals(OrbCrafting.RESULT_MISSING, OrbCrafting.craftPower(run));
        assertEquals(0, run.powerOrbs);
        assertArrayEqualsInts(new int[]{3, 2, 0, 4}, run.elementOrbs, "a failed fuse must not spend anything");

        run.elementOrbs = new int[]{3, 2, 5, 4};
        assertEquals(2, OrbCrafting.maxPowerCrafts(run), "limited by the scarcest element (2 water)");
        // one batch: exactly 1 orb of each element goes in, 1 orb of power comes out
        assertEquals(OrbCrafting.RESULT_OK, OrbCrafting.craftPower(run));
        assertArrayEqualsInts(new int[]{2, 1, 4, 3}, run.elementOrbs);
        assertEquals(OrbCrafting.POWER_OUT, run.powerOrbs);
        assertEquals(0, run.darkOrbs, "fusing a light orb never creates dark orbs");
        assertEquals(1, OrbCrafting.maxPowerCrafts(run));
        run.elementOrbs[1] = 0; // no water left
        assertEquals(0, OrbCrafting.maxPowerCrafts(run));
        assertEquals(OrbCrafting.RESULT_MISSING, OrbCrafting.craftPower(run));
        assertArrayEqualsInts(new int[]{2, 0, 4, 3}, run.elementOrbs, "fire / earth / air stay untouched when water is missing");
        assertEquals(1, run.powerOrbs);
    }

    @Test
    void craftAllFusesEveryPossibleBatch() {
        RunState run = new RunState();
        run.elementOrbs = new int[]{5, 2, 7, 3};
        assertEquals(2, OrbCrafting.maxPowerCrafts(run));
        assertEquals(2, OrbCrafting.craftAllPower(run));
        assertArrayEqualsInts(new int[]{3, 0, 5, 1}, run.elementOrbs);
        assertEquals(2 * OrbCrafting.POWER_OUT, run.powerOrbs);
        assertEquals(0, OrbCrafting.craftAllPower(run), "nothing left to fuse");
        assertEquals(2, run.powerOrbs);
    }

    @Test
    void darkOrbNeedsTenOrbsOfPower() {
        RunState run = new RunState();
        run.powerOrbs = 9;
        assertEquals(0, OrbCrafting.maxDarkCrafts(run));
        assertEquals(OrbCrafting.RESULT_MISSING, OrbCrafting.craftDark(run));
        assertEquals(9, run.powerOrbs);
        assertEquals(0, run.darkOrbs);

        run.powerOrbs = 25;
        assertEquals(2, OrbCrafting.maxDarkCrafts(run));
        assertEquals(OrbCrafting.RESULT_OK, OrbCrafting.craftDark(run));
        assertEquals(15, run.powerOrbs);
        assertEquals(1, run.darkOrbs);
        assertEquals(1, OrbCrafting.maxDarkCrafts(run));
        assertEquals(OrbCrafting.RESULT_OK, OrbCrafting.craftDark(run));
        assertEquals(5, run.powerOrbs);
        assertEquals(2, run.darkOrbs);
        assertEquals(OrbCrafting.RESULT_MISSING, OrbCrafting.craftDark(run));
        assertEquals(5, run.powerOrbs, "the leftover 5 orbs of power stay");
        assertEquals(2, run.darkOrbs);
        // crafting dark orbs never touches the elemental orbs
        assertArrayEqualsInts(new int[]{0, 0, 0, 0}, run.elementOrbs);
    }

    @Test
    void craftAllDarkTemperingUsesFullTensOnly() {
        RunState run = new RunState();
        run.powerOrbs = 37;
        assertEquals(3, OrbCrafting.craftAllDark(run));
        assertEquals(7, run.powerOrbs);
        assertEquals(3, run.darkOrbs);
        assertEquals(0, OrbCrafting.craftAllDark(run));
    }

    @Test
    void craftingNeverGoesNegativeOrCreatesOrbsFromNothing() {
        RunState empty = new RunState();
        assertEquals(0, OrbCrafting.maxPowerCrafts(empty));
        assertEquals(0, OrbCrafting.maxDarkCrafts(empty));
        assertEquals(OrbCrafting.RESULT_MISSING, OrbCrafting.craftPower(empty));
        assertEquals(OrbCrafting.RESULT_MISSING, OrbCrafting.craftDark(empty));
        assertEquals(0, empty.totalOrbs());
        assertEquals(0, empty.powerOrbs);
        assertEquals(0, empty.darkOrbs);
        assertEquals(0, OrbCrafting.maxPowerCrafts(null));
        assertEquals(0, OrbCrafting.maxDarkCrafts(null));
        assertEquals(OrbCrafting.RESULT_MISSING, OrbCrafting.craftPower(null));
        assertEquals(OrbCrafting.RESULT_MISSING, OrbCrafting.craftDark(null));
        // orbs of power consumed for a dark orb never come back as something else
        RunState run = new RunState();
        run.powerOrbs = 10;
        for (int i = 0; i < 4; i++) run.elementOrbs[i] = 1;
        assertEquals(OrbCrafting.RESULT_OK, OrbCrafting.craftDark(run));
        assertEquals(0, run.powerOrbs);
        assertEquals(1, run.darkOrbs);
        assertArrayEqualsInts(new int[]{1, 1, 1, 1}, run.elementOrbs, "elemental orbs are not touched by dark tempering");
        // RunState.clearOrbs clears dark orbs as well
        run.clearOrbs();
        assertEquals(0, run.darkOrbs);
    }

    @Test
    void darkOrbsDropOnlyInADarkLocation() {
        // loot rule
        assertFalse(OrbCrafting.dropsInZone(OrbCrafting.DARK, false), "dark orbs never drop outside a dark location");
        assertTrue(OrbCrafting.dropsInZone(OrbCrafting.DARK, true));
        for (String kind : new String[]{"fire", "water", "earth", "air", "power"}) {
            assertTrue(OrbCrafting.dropsInZone(kind, false), kind + " may drop anywhere");
            assertTrue(OrbCrafting.dropsInZone(kind, true), kind + " may also drop in the dark location");
        }
        // the normal clearing has no dark spots and is not a dark location
        Arena normal = new Arena(false);
        assertFalse(normal.darkZone);
        HashMap<String, Integer> normalSpots = countSpots(normal);
        assertEquals(0, normalSpots.getOrDefault("dark", 0), "no dark orb spots in the normal clearing");
        for (String el : TreeDef.ELEMENTS) assertTrue(normalSpots.getOrDefault(el, 0) >= 1, el);
        assertTrue(normalSpots.getOrDefault("power", 0) >= 1);
        // the dark location variant grows dark orbs on the ground (and keeps the other kinds)
        Arena dark = new Arena(true);
        assertTrue(dark.darkZone);
        HashMap<String, Integer> darkSpots = countSpots(dark);
        assertTrue(darkSpots.getOrDefault("dark", 0) >= 2, "dark location floor spots: " + darkSpots);
        assertEquals(normalSpots.getOrDefault("fire", 0), darkSpots.getOrDefault("fire", 0), "fire spots unchanged");
        assertEquals(normalSpots.getOrDefault("power", 0), darkSpots.getOrDefault("power", 0));
        assertNotNull(dark.lighting);
    }

    @Test
    void crucibleTextsAndRecipesArePresentInBothLanguages() {
        for (String lang : new String[]{"ru", "en"}) {
            JsonValue root = readJson("/i18n/" + lang + ".json");
            StringBuilder missing = new StringBuilder();
            for (String k : CRUCIBLE_KEYS) {
                JsonValue v = root.get(k);
                if (v == null || v.asString().trim().isEmpty()) missing.append(k).append(' ');
            }
            assertEquals("", missing.toString(), "missing texts in " + lang);
            // the old shop exchange is gone: orbs are converted only at the crucible
            for (String gone : new String[]{"shop.exchange.name", "shop.exchange.desc", "shop.exchange.btn", "shop.exchange.done"}) {
                assertTrue(root.get(gone) == null, gone + " must be removed from " + lang + " (exchange moved to the crucible)");
            }
            assertTrue(root.get("crucible.power.done").asString().contains("{0}"));
            assertTrue(root.get("crucible.dark.done").asString().contains("{0}"));
            assertTrue(root.get("crucible.dark.need").asString().contains("{0}"));
            assertTrue(root.get("crucible.btn.all").asString().contains("{0}"));
            assertTrue(root.get("crucible.power.can").asString().contains("{0}"));
            assertTrue(root.get("prop.cabinet.dark").asString().contains("{0}"));
        }
    }

    @Test
    void orbSheetHasSixKindsIncludingLightPowerAndDark() throws Exception {
        // 6 kinds x 4 frames x 12 px: fire, water, earth, air, power (light), dark (corrupted)
        BufferedImage sheet = javax.imageio.ImageIO.read(OrbCraftingTest.class.getResourceAsStream("/art/orbs.png"));
        assertNotNull(sheet, "missing /art/orbs.png");
        assertEquals(12, sheet.getHeight());
        assertEquals(12 * 4 * 6, sheet.getWidth(), "the orb sheet must hold all six kinds");
        // the crucible prop of the forge exists as its own interior sprite
        BufferedImage crucible = javax.imageio.ImageIO.read(OrbCraftingTest.class.getResourceAsStream("/art/interior/forge_crucible.png"));
        assertNotNull(crucible, "missing /art/interior/forge_crucible.png");
        assertEquals(40, crucible.getWidth());
        assertEquals(36, crucible.getHeight());
    }

    private static HashMap<String, Integer> countSpots(Arena arena) {
        HashMap<String, Integer> counts = new HashMap<>();
        for (Arena.ItemSpot s : arena.itemSpots) counts.merge(s.kind, 1, Integer::sum);
        return counts;
    }

    private static void assertArrayEqualsInts(int[] expected, int[] actual) {
        org.junit.jupiter.api.Assertions.assertArrayEquals(expected, actual);
    }

    private static void assertArrayEqualsInts(int[] expected, int[] actual, String msg) {
        org.junit.jupiter.api.Assertions.assertArrayEquals(expected, actual, msg);
    }

    private static JsonValue readJson(String resource) {
        try (java.io.InputStream in = OrbCraftingTest.class.getResourceAsStream(resource)) {
            assertNotNull(in, "missing resource " + resource);
            try (java.util.Scanner sc = new java.util.Scanner(in, java.nio.charset.StandardCharsets.UTF_8.name()).useDelimiter("\\A")) {
                return new com.badlogic.gdx.utils.JsonReader().parse(sc.hasNext() ? sc.next() : "");
            }
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }
}
