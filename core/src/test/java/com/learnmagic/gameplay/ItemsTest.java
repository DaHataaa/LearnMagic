package com.learnmagic.gameplay;

import com.badlogic.gdx.utils.JsonValue;
import com.learnmagic.core.RunState;
import com.learnmagic.tree.TreeIcons;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Items: the small bag (12 cells, non-stackables once, stackables up to 8), weapons and the
 * four armour slots, the single effect of every armour piece and how the equipped gear feeds
 * PlayerMods.
 */
class ItemsTest {

    @Test
    void freshRunStartsWithBareHandsAndAnEmptyBag() {
        RunState run = new RunState();
        assertEquals(Items.HANDS, Items.equippedWeapon(run));
        assertTrue(Items.cells(run).isEmpty());
        for (int s = 0; s < Items.ARMOR_SLOTS; s++) assertNull(Items.equippedArmor(run, s));
        PlayerMods m = PlayerMods.compute(run);
        assertEquals(1f, m.damageMul(), 1e-5f);
        assertEquals(1f, m.damageTakenMul(), 1e-5f);
        assertEquals(1f, m.moveSpeedMul(), 1e-5f);
        assertEquals(1f, m.manaCostMul(), 1e-5f);
    }

    @Test
    void bagHoldsTwelveCellsWithStacksOfEightAndSingleItemsOnce() {
        RunState run = new RunState();
        // stackable: up to 8 per kind, all in one cell
        for (int i = 0; i < Items.MAX_STACK; i++) assertTrue(Items.add(run, Items.APPLE));
        assertFalse(Items.add(run, Items.APPLE), "a stack never exceeds 8");
        assertEquals(8, Items.count(run, Items.APPLE));
        assertEquals(1, Items.cells(run).size());
        // non-stackable: only one copy, one cell each
        assertTrue(Items.add(run, "apprentice_wand"));
        assertFalse(Items.add(run, "apprentice_wand"));
        assertEquals(2, Items.cells(run).size());
        // fill the remaining cells with the other kinds
        String[] fill = {"bread", "oak_staff", "crystal_focus", "apprentice_hood", "sage_circlet",
                "apprentice_robe", "warden_coat", "wind_cloak", "rune_striders", "travel_boots"};
        for (String id : fill) assertTrue(Items.add(run, id), id);
        assertEquals(12, Items.cells(run).size());
        // the bag is full: a new kind is refused, but an existing stack can still grow
        assertFalse(Items.add(run, "ember_boots"), "no free cell for a new kind");
        assertTrue(Items.add(run, Items.BREAD), "the bread stack still has room");
        assertFalse(Items.add(run, "no_such_item"));
        // removing an item frees its cell
        assertTrue(Items.remove(run, "warden_coat"));
        assertFalse(Items.remove(run, "warden_coat"));
        assertTrue(Items.add(run, "ember_boots"));
    }

    @Test
    void normalizeRepairsBrokenBagsAndEquipment() {
        RunState run = new RunState();
        run.inventory = new ArrayList<>();
        for (int i = 0; i < 12; i++) run.inventory.add(Items.APPLE);   // over-stacked
        run.inventory.add("junk");
        run.inventory.add("apprentice_wand");
        run.inventory.add("apprentice_wand");                           // duplicated non-stackable
        Items.normalize(run);
        assertEquals(Items.MAX_STACK, Items.count(run, Items.APPLE));
        assertEquals(1, Items.count(run, "apprentice_wand"));
        assertEquals(0, Items.count(run, "junk"));
        // wrong slot, unknown id and an item that is also in the bag are dropped from the armour
        run.armor = new String[]{"apprentice_robe", "nonsense", "rune_striders"};
        run.inventory.add("rune_striders");
        run.weaponId = "nonsense";
        Items.normalize(run);
        assertNull(Items.equippedArmor(run, 0), "a robe cannot sit in the head slot");
        assertNull(Items.equippedArmor(run, 1));
        assertNull(Items.equippedArmor(run, 2), "the same piece cannot be equipped and in the bag at once");
        assertEquals(Items.HANDS, Items.equippedWeapon(run), "unknown weapons fall back to bare hands");
    }

    @Test
    void legacyFourSlotArmourMigratesToThreeSlots() {
        RunState run = new RunState();
        // old save: head, body, legs (trousers), boots; the legs slot is gone, boots move into the third slot
        run.armor = new String[]{"apprentice_hood", "apprentice_robe", "cloth_trousers", "travel_boots"};
        run.inventory = new ArrayList<>();
        run.inventory.add("cloth_trousers");
        run.inventory.add("rune_greaves");
        run.inventory.add("apple");
        Items.normalize(run);
        assertEquals(3, run.armor.length);
        assertEquals("apprentice_hood", Items.equippedArmor(run, Items.SLOT_HEAD));
        assertEquals("apprentice_robe", Items.equippedArmor(run, Items.SLOT_BODY));
        assertEquals("travel_boots", Items.equippedArmor(run, Items.SLOT_BOOTS));
        assertEquals(0, Items.count(run, "cloth_trousers"), "removed trousers are dropped from the bag");
        assertEquals(0, Items.count(run, "rune_greaves"), "removed greaves are dropped from the bag");
        assertEquals(1, Items.count(run, Items.APPLE));
    }

    @Test
    void equipmentSwapsPiecesThroughTheBag() {
        RunState run = new RunState();
        Items.add(run, "apprentice_wand");
        Items.add(run, "oak_staff");
        Items.add(run, "apprentice_hood");
        Items.add(run, "sage_circlet");
        assertTrue(Items.equipWeapon(run, "apprentice_wand"));
        assertEquals("apprentice_wand", Items.equippedWeapon(run));
        assertEquals(0, Items.count(run, "apprentice_wand"));
        assertFalse(Items.equipWeapon(run, "apprentice_wand"), "already in hand");
        assertFalse(Items.equipWeapon(run, "crystal_focus"), "not in the bag");
        // switching weapons returns the old one to the bag
        assertTrue(Items.equipWeapon(run, "oak_staff"));
        assertEquals("oak_staff", Items.equippedWeapon(run));
        assertEquals(1, Items.count(run, "apprentice_wand"));
        assertEquals(0, Items.count(run, "oak_staff"));
        // bare hands put the weapon away
        assertTrue(Items.equipWeapon(run, Items.HANDS));
        assertEquals(Items.HANDS, Items.equippedWeapon(run));
        assertEquals(1, Items.count(run, "oak_staff"));
        // armour: same slot swaps, other slots stay
        assertTrue(Items.equipArmor(run, "apprentice_hood"));
        assertEquals("apprentice_hood", Items.equippedArmor(run, Items.SLOT_HEAD));
        assertTrue(Items.equipArmor(run, "sage_circlet"));
        assertEquals("sage_circlet", Items.equippedArmor(run, Items.SLOT_HEAD));
        assertEquals(1, Items.count(run, "apprentice_hood"), "the replaced hood is back in the bag");
        assertNull(Items.equippedArmor(run, Items.SLOT_BODY));
        assertTrue(Items.unequipArmor(run, Items.SLOT_HEAD));
        assertNull(Items.equippedArmor(run, Items.SLOT_HEAD));
        assertEquals(1, Items.count(run, "sage_circlet"));
        assertFalse(Items.unequipArmor(run, Items.SLOT_HEAD), "nothing to take off");
        // a full bag refuses to take a piece off
        RunState full = new RunState();
        Items.add(full, "apprentice_hood");
        assertTrue(Items.equipArmor(full, "apprentice_hood"));
        String[] kinds = {"bread", "apprentice_wand", "oak_staff", "crystal_focus", "sage_circlet", "apprentice_robe",
                "warden_coat", "wind_cloak", "rune_striders", "travel_boots", "ember_boots", Items.APPLE};
        for (String id : kinds) assertTrue(Items.add(full, id));
        assertEquals(12, Items.cells(full).size());
        assertFalse(Items.unequipArmor(full, Items.SLOT_HEAD), "no free cell for the hood");
        assertEquals("apprentice_hood", Items.equippedArmor(full, Items.SLOT_HEAD));
    }

    @Test
    void equippedGearFeedsPlayerMods() {
        RunState run = new RunState();
        // weapon: apprentice wand = +6% damage, +5% cast speed
        Items.add(run, "apprentice_wand");
        assertTrue(Items.equipWeapon(run, "apprentice_wand"));
        PlayerMods m = PlayerMods.compute(run);
        assertEquals(6f, m.damagePct, 1e-5f);
        assertEquals(5f, m.castSpeedPct, 1e-5f);
        assertEquals(1.06f, m.damageMul(), 1e-5f);
        assertEquals(1.05f, m.castSpeedMul(), 1e-5f);
        // armour: robe (+8 HP, +5% damage), hood (+6 mana, +5% cast), travel boots (-5% mana cost, +4% pace)
        for (String id : new String[]{"apprentice_robe", "apprentice_hood", "travel_boots"}) {
            Items.add(run, id);
            assertTrue(Items.equipArmor(run, id), id);
        }
        m = PlayerMods.compute(run);
        assertEquals(8f, m.maxHp, 1e-5f);
        assertEquals(6f, m.maxMana, 1e-5f);
        assertEquals(11f, m.damagePct, 1e-5f);
        assertEquals(10f, m.castSpeedPct, 1e-5f);
        assertEquals(4f, m.pacePct, 1e-5f);
        assertEquals(5f, m.manaCostPct, 1e-5f);
        assertEquals(0.95f, m.manaCostMul(), 1e-5f);
        assertEquals(1.04f, m.moveSpeedMul(), 1e-5f);
        // effects: warden coat (guard 10% -> 10% less damage taken, +14 HP), rune striders (dash, +6 HP), crystal focus
        Items.add(run, "warden_coat");
        assertTrue(Items.equipArmor(run, "warden_coat"));
        Items.add(run, "rune_striders");
        assertTrue(Items.equipArmor(run, "rune_striders"));
        m = PlayerMods.compute(run);
        assertEquals(10f, m.guardPct, 1e-5f);
        assertEquals(0.90f, m.damageTakenMul(), 1e-5f);
        assertEquals(20f, m.maxHp, 1e-5f);
        assertEquals(15f, m.weapon.dashPts, 1e-5f);
        assertEquals(0.85f, m.weapon.dashCooldownMul(), 1e-5f);
        Items.add(run, "crystal_focus");
        assertTrue(Items.equipWeapon(run, "crystal_focus"));
        m = PlayerMods.compute(run);
        assertEquals("crystal_focus", Items.equippedWeapon(run));
        assertEquals(1, Items.count(run, "apprentice_wand"), "the old wand went back to the bag");
        assertEquals(1.10f, m.weapon.chargedDmgMul(), 1e-5f);
        assertEquals(1.06f, m.weapon.projSpeedMul(), 1e-5f);
        assertEquals(0.94f, m.manaCostMul(), 1e-5f, "crystal focus makes spells 6% cheaper");
        assertEquals(6f, m.manaCostPct, 1e-5f);
        // removing every piece brings the modifiers back to neutral
        Items.equipWeapon(run, Items.HANDS);
        for (int slot = 0; slot < Items.ARMOR_SLOTS; slot++) Items.unequipArmor(run, slot);
        m = PlayerMods.compute(run);
        assertEquals(0f, m.damagePct, 1e-5f);
        assertEquals(0f, m.maxHp, 1e-5f);
        assertEquals(0f, m.maxMana, 1e-5f);
        assertEquals(0f, m.castSpeedPct, 1e-5f);
        assertEquals(0f, m.guardPct, 1e-5f);
        assertEquals(0f, m.pacePct, 1e-5f);
        assertEquals(1f, m.manaCostMul(), 1e-5f);
        assertEquals(1f, m.damageTakenMul(), 1e-5f);
        assertEquals(1f, m.moveSpeedMul(), 1e-5f);
        assertEquals(0f, m.weapon.dashPts, 1e-5f);
    }

    @Test
    void everyItemDefinitionIsConsistentAndTranslated() {
        Set<String> ids = new HashSet<>();
        for (Items.Def d : Items.all()) {
            assertTrue(ids.add(d.id), "duplicate item id " + d.id);
            assertTrue(TreeIcons.has(d.icon), d.id + " uses an unknown icon " + d.icon);
            assertTrue(d.tintHex.matches("#[0-9a-fA-F]{6}"), d.id + " tint");
            assertEquals(d.stats.length, d.values.length, d.id);
            assertEquals(d.maxStack > 1, d.stackable(), d.id);
            if (d.armor()) {
                assertTrue(d.armorSlot >= 0 && d.armorSlot < Items.ARMOR_SLOTS, d.id);
                assertEquals(1, d.maxStack);
            } else {
                assertEquals(-1, d.armorSlot, d.id);
            }
            if (d.weapon()) assertEquals(1, d.maxStack, d.id);
            if (d.consumable()) assertEquals(Items.MAX_STACK, d.maxStack, d.id);
        }
        // at least one weapon and one armour piece for every slot; every consumable is sold
        for (int slot = 0; slot < Items.ARMOR_SLOTS; slot++) {
            int n = 0;
            for (Items.Def d : Items.all()) if (d.armor() && d.armorSlot == slot) n++;
            assertTrue(n >= 2, "armour slot " + slot + " has enough pieces");
        }
        for (String lang : new String[]{"ru", "en"}) {
            JsonValue root = readJson("/i18n/" + lang + ".json");
            for (Items.Def d : Items.all()) {
                need(root, lang, d.nameKey, d.shortKey, d.descKey);
                if (d.effectKey != null) need(root, lang, d.effectKey);
            }
            for (String eff : new String[]{"clarity", "resonance", "channel", "warden", "gale", "focus", "spurt", "readiness"}) {
                need(root, lang, "item.effect." + eff);
            }
        }
    }

    private static void need(JsonValue root, String lang, String... keys) {
        for (String k : keys) {
            JsonValue v = root.get(k);
            assertTrue(v != null && !v.asString().trim().isEmpty(), "missing i18n key in " + lang + ": " + k);
        }
    }

    private static JsonValue readJson(String resource) {
        try (java.io.InputStream in = ItemsTest.class.getResourceAsStream(resource)) {
            assertNotNull(in, "missing resource " + resource);
            try (java.util.Scanner sc = new java.util.Scanner(in, java.nio.charset.StandardCharsets.UTF_8.name()).useDelimiter("\\A")) {
                return new com.badlogic.gdx.utils.JsonReader().parse(sc.hasNext() ? sc.next() : "");
            }
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }
}
