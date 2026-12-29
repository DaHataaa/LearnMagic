package com.learnmagic.gameplay;

import com.learnmagic.core.RunState;
import com.learnmagic.town.LibraryBook;
import com.learnmagic.town.ShopItems;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-logic checks for the town mechanics: the shop (goods go into the bag) and library knowledge. */
class TownMechanicsTest {

    @Test
    void spendElementOrbsTakesFromLargestStacksAndNeverGoesNegative() {
        RunState run = new RunState();
        run.elementOrbs = new int[]{1, 4, 0, 2};
        assertFalse(run.spendElementOrbs(8), "7 orbs are not enough for 8");
        assertEquals(7, run.totalOrbs(), "failed spend must not change anything");
        assertTrue(run.spendElementOrbs(5));
        assertEquals(2, run.totalOrbs());
        assertEquals(0, run.elementOrbs[0]);
        assertEquals(1, run.elementOrbs[1]);
        assertEquals(1, run.elementOrbs[3]);
        assertTrue(run.spendElementOrbs(0));
        assertTrue(run.spendElementOrbs(2));
        assertEquals(0, run.totalOrbs());
        assertFalse(run.spendElementOrbs(1));
    }

    @Test
    void shopGoodsGoIntoTheBagAndPayWithOwnElementOrbs() {
        RunState run = new RunState(); // own element = fire
        Items.Def apple = Items.byId(Items.APPLE);
        Items.Def bread = Items.byId(Items.BREAD);
        assertEquals(ShopItems.RESULT_NO_ORBS, ShopItems.buy(run, apple));
        assertTrue(run.inventory.isEmpty(), "a failed purchase adds nothing");
        // another element's orbs do not pay: the price is in orbs of the hero's own element
        run.elementOrbs = new int[]{0, 5, 0, 0};
        assertEquals(ShopItems.RESULT_NO_ORBS, ShopItems.buy(run, apple));
        run.elementOrbs = new int[]{2, 5, 0, 0};
        assertEquals(ShopItems.RESULT_OK, ShopItems.buy(run, apple));
        assertEquals(1, Items.count(run, Items.APPLE), "the apple is in the bag, not eaten yet");
        assertEquals(0, run.applesBought);
        assertEquals(0, run.bonusMaxHp);
        assertEquals(0, run.elementOrbs[0]);
        assertEquals(5, run.elementOrbs[1], "water orbs are untouched");
        // eating it grants +5 max HP and counts towards the limit of 3
        assertTrue(Items.use(run, Items.APPLE));
        assertEquals(1, run.applesBought);
        assertEquals(5, run.bonusMaxHp);
        assertEquals(0, Items.count(run, Items.APPLE));
        // apples: two more may be bought; the stock equals the remaining limit
        run.elementOrbs = new int[]{10, 0, 0, 0};
        assertEquals(2, ShopItems.stock(run, apple));
        assertEquals(ShopItems.RESULT_OK, ShopItems.buy(run, apple));
        assertEquals(ShopItems.RESULT_OK, ShopItems.buy(run, apple));
        assertEquals(0, ShopItems.stock(run, apple));
        assertEquals(ShopItems.RESULT_LIMIT, ShopItems.buy(run, apple));
        assertEquals(2, Items.count(run, Items.APPLE), "two apples wait in one stack");
        assertTrue(Items.use(run, Items.APPLE));
        assertTrue(Items.use(run, Items.APPLE));
        assertEquals(3, run.applesBought);
        assertEquals(15, run.bonusMaxHp);
        assertEquals(0, ShopItems.stock(run, apple), "the limit of 3 apples is reached");
        assertEquals(ShopItems.RESULT_LIMIT, ShopItems.buy(run, apple));
        // bread: limit of 2 loaves, +5 max mana each
        run.elementOrbs = new int[]{10, 0, 0, 0};
        assertEquals(2, ShopItems.stock(run, bread));
        assertEquals(ShopItems.RESULT_OK, ShopItems.buy(run, bread));
        assertEquals(ShopItems.RESULT_OK, ShopItems.buy(run, bread));
        assertEquals(ShopItems.RESULT_LIMIT, ShopItems.buy(run, bread));
        assertTrue(Items.use(run, Items.BREAD));
        assertTrue(Items.use(run, Items.BREAD));
        assertFalse(Items.use(run, Items.BREAD), "nothing left to eat");
        assertEquals(2, run.breadsBought);
        assertEquals(10, run.bonusMaxMana);
        assertEquals(6, run.elementOrbs[0], "only the 4 orbs for the two loaves were spent");
    }

    @Test
    void weaponsAndArmourAreSoldOnceAndEquipFromTheBag() {
        RunState run = new RunState();
        run.elementOrbs = new int[]{30, 0, 0, 0};
        Items.Def wand = Items.byId("apprentice_wand");
        Items.Def hood = Items.byId("apprentice_hood");
        assertEquals(6, wand.price);
        assertEquals(1, ShopItems.stock(run, wand));
        assertEquals(ShopItems.RESULT_OK, ShopItems.buy(run, wand));
        assertEquals(24, run.elementOrbs[0]);
        assertEquals(1, Items.count(run, "apprentice_wand"));
        assertEquals(0, ShopItems.stock(run, wand), "a second wand is not sold while the hero owns one");
        assertEquals(ShopItems.RESULT_LIMIT, ShopItems.buy(run, wand));
        assertEquals(24, run.elementOrbs[0], "a refused purchase never spends orbs");
        // the wand goes from the bag into the hands, bare hands come back conceptually (not in the bag)
        assertTrue(Items.equipWeapon(run, "apprentice_wand"));
        assertEquals("apprentice_wand", Items.equippedWeapon(run));
        assertEquals(0, Items.count(run, "apprentice_wand"));
        assertEquals(0, Items.count(run, Items.HANDS), "bare hands are never stored in the bag");
        assertTrue(Items.owns(run, "apprentice_wand"));
        assertEquals(ShopItems.RESULT_OK, ShopItems.buy(run, hood));
        assertTrue(Items.equipArmor(run, "apprentice_hood"));
        assertEquals("apprentice_hood", Items.equippedArmor(run, Items.SLOT_HEAD));
        // switching back to bare hands returns the wand to the bag; switching to bare hands needs room only when full
        assertTrue(Items.equipWeapon(run, Items.HANDS));
        assertEquals("hands", Items.equippedWeapon(run));
        assertEquals(1, Items.count(run, "apprentice_wand"));
    }

    @Test
    void knowledgeChaptersAreRecordedOnce() {
        RunState run = new RunState();
        assertEquals(5, LibraryBook.chapters().length, "four old chapters + the chapter about the dark and the crucible");
        for (LibraryBook.Chapter c : LibraryBook.chapters()) {
            assertFalse(run.learned(c.id));
        }
        run.learn("elements");
        run.learn("elements");
        assertTrue(run.learned("elements"));
        assertEquals(1, run.knowledge.size());
        assertFalse(run.learned("sigils"));
    }

    @Test
    void shopCatalogueIsConsistent() {
        ArrayList<Items.Def> goods = ShopItems.goods();
        ArrayList<Items.Def> gear = ShopItems.gear();
        assertEquals(2, goods.size(), "apples and bread");
        assertEquals(8, gear.size(), "two weapons and six armour pieces");
        for (Items.Def d : goods) assertTrue(d.consumable() && d.price > 0);
        for (Items.Def d : gear) {
            assertTrue(d.price > 0);
            assertFalse(d.consumable());
            assertTrue(d.weapon() || d.armor());
        }
        // every sold item has a unique id and a place in the registry
        for (Items.Def d : ShopItems.goods()) assertNotNull(Items.byId(d.id));
        for (Items.Def d : ShopItems.gear()) assertNotNull(Items.byId(d.id));
        // the weapons come before the armour in the gear tab (weapons first, then head, body, legs, boots)
        assertTrue(gear.get(0).weapon() && gear.get(1).weapon());
    }

    @Test
    void shopBookAndTrainingKeysExistInBothLanguages() {
        for (String lang : new String[]{"ru", "en"}) {
            com.badlogic.gdx.utils.JsonValue root = readJson("/i18n/" + lang + ".json");
            String[] fixed = {
                    "act.read", "dlg.merchant.buy.t", "dlg.trainer.hall.t", "dlg.trainer.hall.1", "dlg.trainer.hall.2",
                    "dlg.trainer.hall.3", "int.train.line2", "act.pet", "act.take", "act.stoke", "act.spin", "act.hit",
                    "prop.cat.name", "prop.cat.notice", "prop.barrel.name", "prop.barrel.notice", "prop.barrel.taken",
                    "prop.quench.name", "prop.quench.notice", "prop.coalpit.name", "prop.coalpit.notice",
                    "prop.grindstone.name", "prop.grindstone.notice", "prop.globe.name", "prop.globe.notice",
                    "prop.scrollrack.name", "prop.scrollrack.notice", "prop.board.name", "prop.board.notice",
                    "prop.hearth.name", "prop.hearth.notice", "prop.target.name", "prop.target.notice",
                    "prop.rack.name", "prop.rack.notice", "prop.sandbag.name", "prop.sandbag.notice",
                    "shop.title", "shop.buy", "shop.owned", "shop.hint", "shop.noOrbs", "shop.limit", "shop.full",
                    "shop.bought", "shop.left", "shop.hint.orbs", "shop.tab.goods", "shop.tab.gear",
                    "book.title", "book.close", "book.hint", "book.page", "book.read",
                    "prop.cabinet.notice2", "dlg.journal.knowledge", "dlg.journal.knowledge.none", "dlg.journal.knowledge.count",
                    "book.dark.title", "book.dark.body", "act.altar", "ritual.title"
            };
            for (String k : fixed) need(root, lang, k);
            for (Items.Def d : ShopItems.goods()) need(root, lang, "item." + d.id + ".name", "item." + d.id + ".desc", "item." + d.id + ".gain");
            for (Items.Def d : ShopItems.gear()) need(root, lang, "item." + d.id + ".name", "item." + d.id + ".short", "item." + d.id + ".desc");
            for (LibraryBook.Chapter c : LibraryBook.chapters()) need(root, lang, c.titleKey, c.bodyKey);
            // placeholders referenced by code
            assertTrue(root.get("shop.bought").asString().contains("{0}"));
            assertTrue(root.get("shop.left").asString().contains("{0}"));
            assertTrue(root.get("prop.cabinet.notice2").asString().contains("{4}"));
            assertTrue(root.get("dlg.journal.knowledge.count").asString().contains("{1}"));
        }
    }

    private static void need(com.badlogic.gdx.utils.JsonValue root, String lang, String... keys) {
        for (String k : keys) {
            com.badlogic.gdx.utils.JsonValue v = root.get(k);
            assertTrue(v != null, "missing i18n key in " + lang + ": " + k);
            assertFalse(v.asString().trim().isEmpty(), "empty i18n value in " + lang + ": " + k);
        }
    }

    private static com.badlogic.gdx.utils.JsonValue readJson(String resource) {
        try (java.io.InputStream in = TownMechanicsTest.class.getResourceAsStream(resource)) {
            assertTrue(in != null, "missing resource " + resource);
            try (java.util.Scanner sc = new java.util.Scanner(in, java.nio.charset.StandardCharsets.UTF_8.name()).useDelimiter("\\A")) {
                return new com.badlogic.gdx.utils.JsonReader().parse(sc.hasNext() ? sc.next() : "");
            }
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }
}
