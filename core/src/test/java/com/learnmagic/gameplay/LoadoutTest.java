package com.learnmagic.gameplay;

import com.learnmagic.core.RunState;
import com.learnmagic.data.GameData;
import com.learnmagic.sandbox.Arena;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Battle loadout (slots 1-2 spells, 3-4 runes) on top of the knowledge learned from teachers,
 * and the orb sources that pay the mixed element prices of the trees. Pure logic, data from
 * the classpath.
 */
class LoadoutTest {
    private static final GameData DATA = GameData.loadFromClasspath();
    private static final String[] FIRE_KIT = {"fire_spark", "fire_bloom", "rune_ember_lance", "rune_cinder_ring"};

    /** A run that has been taught the classic fire kit (the equivalent of an old 1.1 save). */
    private static RunState fireRun() {
        RunState run = new RunState();
        run.elementChosen = true;
        run.learned = new ArrayList<>(Arrays.asList(FIRE_KIT));
        return run;
    }

    @Test
    void freshRunKnowsNothingAndSlotsStayEmpty() {
        RunState run = new RunState();
        assertFalse(run.elementChosen);
        assertTrue(run.learned.isEmpty(), "a fresh run knows no spells or runes yet");
        assertArrayEquals(new String[]{null, null}, Loadout.spellIds(run, DATA), "empty spell slots");
        assertArrayEquals(new String[]{null, null}, Loadout.runeIds(run, DATA), "empty rune slots");
        assertTrue(Loadout.knownSpells(run, DATA).isEmpty());
        assertTrue(Loadout.knownRunes(run, DATA).isEmpty());
        assertFalse(Loadout.setSpell(run, DATA, 0, "fire_spark"), "nothing learned -> nothing to place");
        assertFalse(Loadout.setRune(run, DATA, 0, "rune_ember_lance"));
    }

    @Test
    void taughtRunUsesTheLearnedKitInDataOrder() {
        RunState run = fireRun();
        assertArrayEquals(new String[]{"fire_spark", "fire_bloom"}, Loadout.spellIds(run, DATA));
        assertArrayEquals(new String[]{"rune_ember_lance", "rune_cinder_ring"}, Loadout.runeIds(run, DATA));
        assertEquals(Arrays.asList("fire_spark", "fire_bloom"), Loadout.knownSpells(run, DATA));
        assertEquals(0, Loadout.slotOf(Loadout.spellIds(run, DATA), "fire_spark"));
        assertEquals(1, Loadout.slotOf(Loadout.spellIds(run, DATA), "fire_bloom"));
        assertEquals(-1, Loadout.slotOf(Loadout.spellIds(run, DATA), "rune_ember_lance"));
        // only the bolt is known: the second slot stays empty instead of inventing a spell
        RunState boltOnly = new RunState();
        boltOnly.learned = new ArrayList<>(Arrays.asList("fire_spark"));
        assertArrayEquals(new String[]{"fire_spark", null}, Loadout.spellIds(boltOnly, DATA));
        assertArrayEquals(new String[]{null, null}, Loadout.runeIds(boltOnly, DATA));
    }

    @Test
    void pickingASpellSwapsItWithTheOtherSpellSlot() {
        RunState run = fireRun();
        // put the bloom into slot 1: the spark moves to slot 2
        assertTrue(Loadout.setSpell(run, DATA, 0, "fire_bloom"));
        assertArrayEquals(new String[]{"fire_bloom", "fire_spark"}, Loadout.spellIds(run, DATA));
        assertEquals(Arrays.asList("fire_bloom", "fire_spark"), run.spellSlots, "the choice is stored in the run save");
        // picking the spark again (for slot 1) swaps them back
        assertTrue(Loadout.setSpell(run, DATA, 0, "fire_spark"));
        assertArrayEquals(new String[]{"fire_spark", "fire_bloom"}, Loadout.spellIds(run, DATA));
        // a no-op choice reports "nothing changed"
        assertFalse(Loadout.setSpell(run, DATA, 0, "fire_spark"));
        // runes are a separate list
        assertArrayEquals(new String[]{"rune_ember_lance", "rune_cinder_ring"}, Loadout.runeIds(run, DATA));
    }

    @Test
    void theOnlyKnownSpellCanBeMovedToSlotTwo() {
        RunState run = new RunState();
        run.learned = new ArrayList<>(Arrays.asList("water_bolt"));
        assertArrayEquals(new String[]{"water_bolt", null}, Loadout.spellIds(run, DATA));
        assertTrue(Loadout.setSpell(run, DATA, 1, "water_bolt"), "the only spell can be placed into slot 2");
        assertArrayEquals(new String[]{null, "water_bolt"}, Loadout.spellIds(run, DATA));
        assertEquals(Arrays.asList("", "water_bolt"), run.spellSlots, "the empty slot is saved as an empty string");
        // and back into slot 1
        assertTrue(Loadout.setSpell(run, DATA, 0, "water_bolt"));
        assertArrayEquals(new String[]{"water_bolt", null}, Loadout.spellIds(run, DATA));
        // a second slot cannot take a spell that is not known
        assertFalse(Loadout.setSpell(run, DATA, 0, "fire_spark"));
    }

    @Test
    void pickingARuneSwapsItWithTheOtherRuneSlot() {
        RunState run = fireRun();
        assertTrue(Loadout.setRune(run, DATA, 1, "rune_ember_lance"));
        assertArrayEquals(new String[]{"rune_cinder_ring", "rune_ember_lance"}, Loadout.runeIds(run, DATA));
        assertEquals(Arrays.asList("rune_cinder_ring", "rune_ember_lance"), run.runeSlots);
        // spells were not touched by moving runes
        assertTrue(run.spellSlots.isEmpty());
        assertTrue(Loadout.setRune(run, DATA, 0, "rune_ember_lance"));
        assertArrayEquals(new String[]{"rune_ember_lance", "rune_cinder_ring"}, Loadout.runeIds(run, DATA));
        assertFalse(Loadout.setRune(run, DATA, 0, "rune_ember_lance"));
    }

    @Test
    void onlyLearnedItemsOfTheRightKindCanBePlaced() {
        RunState run = fireRun();
        // water magic has not been taught in this run
        assertFalse(Loadout.setSpell(run, DATA, 0, "water_bolt"), "an unlearned spell cannot be placed");
        assertFalse(Loadout.setSpell(run, DATA, 0, "dark_spark"), "dark magic must be learned from the dark mentor");
        assertFalse(Loadout.setRune(run, DATA, 0, "rune_frost_lance"));
        assertFalse(Loadout.setSpell(run, DATA, 0, "no_such_spell"));
        assertFalse(Loadout.setSpell(run, DATA, 0, "rune_ember_lance"), "a rune cannot go into a spell slot");
        assertFalse(Loadout.setSpell(run, DATA, 2, "fire_bloom"), "there are only two spell slots");
        assertFalse(Loadout.setSpell(run, DATA, -1, "fire_bloom"));
        assertFalse(Loadout.setRune(run, DATA, 0, "fire_spark"));
        assertFalse(Loadout.setRune(run, DATA, 5, "rune_cinder_ring"));
        assertFalse(Loadout.setSpell(null, DATA, 0, "fire_bloom"));
        assertTrue(run.spellSlots.isEmpty());
        assertTrue(run.runeSlots.isEmpty());
        assertArrayEquals(new String[]{"fire_spark", "fire_bloom"}, Loadout.spellIds(run, DATA));
    }

    @Test
    void savedSlotsAreRepairedFromTheLearnedList() {
        RunState run = fireRun();
        // unknown id in slot 1 + a valid pick in slot 2: slot 1 falls back to the first unused learned spell
        run.spellSlots = new ArrayList<>(Arrays.asList("old_removed_spell", "fire_bloom"));
        assertArrayEquals(new String[]{"fire_spark", "fire_bloom"}, Loadout.spellIds(run, DATA));
        // duplicates keep the first occurrence and fill the rest in data order
        run.spellSlots = new ArrayList<>(Arrays.asList("fire_bloom", "fire_bloom"));
        assertArrayEquals(new String[]{"fire_bloom", "fire_spark"}, Loadout.spellIds(run, DATA));
        // too many / null entries never break the list
        run.spellSlots = new ArrayList<>(Arrays.asList(null, "fire_bloom", "fire_spark", "junk"));
        assertArrayEquals(new String[]{"fire_spark", "fire_bloom"}, Loadout.spellIds(run, DATA));
        // a valid pick keeps its slot
        run.spellSlots = new ArrayList<>(Arrays.asList("fire_bloom", "fire_spark"));
        assertArrayEquals(new String[]{"fire_bloom", "fire_spark"}, Loadout.spellIds(run, DATA));
        // a saved spell the hero does not know is dropped
        run.spellSlots = new ArrayList<>(Arrays.asList("water_bolt", "fire_spark"));
        // the known pick stays in its slot (2), the unknown one is replaced by the remaining learned spell
        assertArrayEquals(new String[]{"fire_bloom", "fire_spark"}, Loadout.spellIds(run, DATA));
        // repair of the rune list works the same way
        run.runeSlots = new ArrayList<>(Arrays.asList("nope"));
        assertArrayEquals(new String[]{"rune_ember_lance", "rune_cinder_ring"}, Loadout.runeIds(run, DATA));
    }

    @Test
    void resolveHandlesFewerKnownItemsThanSlots() {
        ArrayList<String> known = new ArrayList<>(Arrays.asList("a", "b"));
        assertArrayEquals(new String[]{"a", "b", null}, Loadout.resolve(null, known, 3));
        assertArrayEquals(new String[]{"b", "a", null}, Loadout.resolve(Arrays.asList("b"), known, 3));
        assertArrayEquals(new String[]{null, null}, Loadout.resolve(null, new ArrayList<>(), 2));
        assertArrayEquals(new String[]{"a", "b"}, Loadout.resolve(Arrays.asList("x", "y"), known, 2));
        String[] two = Loadout.resolve(null, known, 2);
        assertEquals("a", two[0]);
        assertEquals("b", two[1]);
    }

    @Test
    void orbsOfEveryElementCanBeObtainedInTheClearing() {
        Arena arena = new Arena();
        HashMap<String, Integer> counts = new HashMap<>();
        for (Arena.ItemSpot s : arena.itemSpots) counts.merge(s.kind, 1, Integer::sum);
        for (String el : TreeDef.ELEMENTS) {
            assertTrue(counts.getOrDefault(el, 0) >= 1, "floor spots must grow " + el + " orbs: " + counts);
        }
        assertTrue(counts.getOrDefault("power", 0) >= 1, "a power orb spot exists");
        assertTrue(counts.getOrDefault("fire", 0) > counts.getOrDefault("water", 0), "fire stays the most common floor orb");
        // the imp drops fire, the ash wisp drops air; half of the drops are swapped for the hero's own element in the spawner
        HashMap<String, String> drops = new HashMap<>();
        for (com.learnmagic.data.EnemyDef e : DATA.enemies) drops.put(e.id, e.orbType);
        assertEquals("fire", drops.get("cinder_imp"));
        assertEquals("air", drops.get("ash_wisp"));
        for (String kind : drops.values()) {
            assertNotNull(kind);
            boolean ok = "power".equals(kind) || Arrays.asList(TreeDef.ELEMENTS).contains(kind);
            assertTrue(ok, "enemy drops an unknown orb kind: " + kind);
        }
    }
}
