package com.learnmagic.gameplay;

import com.learnmagic.core.RunState;
import com.learnmagic.town.LibraryBook;
import com.learnmagic.town.ShopItems;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-logic checks for the town mechanics: shop purchases, orb exchange, knowledge. */
class TownMechanicsTest {

    @Test
    void spendElementOrbsTakesFromLargestStacksAndNeverGoesNegative() {
        RunState run = new RunState();
        run.elementOrbs = new int[]{1, 4, 0, 2};
        assertFalse(run.spendElementOrbs(8), "7 orbs are not enough for 8");
        assertEquals(7, run.totalOrbs(), "failed spend must not change anything");
        assertTrue(run.spendElementOrbs(5));
        assertEquals(2, run.totalOrbs());
        // taken from the largest stacks first: water loses 3, air loses 1, and the last one is taken
        // from the first stack that is still the largest at that moment
        assertEquals(0, run.elementOrbs[0]);
        assertEquals(1, run.elementOrbs[1]);
        assertEquals(1, run.elementOrbs[3]);
        assertTrue(run.spendElementOrbs(0));
        assertTrue(run.spendElementOrbs(2));
        assertEquals(0, run.totalOrbs());
        assertFalse(run.spendElementOrbs(1));
    }

    @Test
    void shopPurchaseAppliesBonusesAndRespectsLimits() {
        RunState run = new RunState();
        ShopItems.Item apple = ShopItems.all()[0];
        ShopItems.Item bread = ShopItems.all()[1];
        assertEquals(ShopItems.RESULT_NO_ORBS, ShopItems.buy(run, apple));
        assertEquals(0, run.bonusMaxHp);
        run.elementOrbs[0] = 2;
        assertEquals(ShopItems.RESULT_OK, ShopItems.buy(run, apple));
        assertEquals(5, run.bonusMaxHp);
        assertEquals(1, run.applesBought);
        assertEquals(0, run.totalOrbs());
        // bread costs 2; give 10 orbs and buy up to the limit
        run.elementOrbs[1] = 10;
        for (int i = 0; i < bread.maxCount; i++) {
            assertEquals(ShopItems.RESULT_OK, ShopItems.buy(run, bread));
        }
        assertEquals(ShopItems.RESULT_LIMIT, ShopItems.buy(run, bread));
        assertEquals(2, run.breadsBought);
        assertEquals(10, run.bonusMaxMana);
        assertEquals(6, run.totalOrbs(), "limit hit must not spend orbs");
        // apples: two more allowed, then capped at 3
        assertEquals(ShopItems.RESULT_OK, ShopItems.buy(run, apple));
        assertEquals(ShopItems.RESULT_OK, ShopItems.buy(run, apple));
        assertEquals(ShopItems.RESULT_LIMIT, ShopItems.buy(run, apple));
        assertEquals(3, run.applesBought);
        assertEquals(15, run.bonusMaxHp);
        assertEquals(2, run.totalOrbs());
    }

    @Test
    void exchangeConvertsFourElementalOrbsIntoOnePowerOrb() {
        RunState run = new RunState();
        run.elementOrbs = new int[]{3, 3, 0, 0};
        assertEquals(ShopItems.RESULT_OK, ShopItems.exchange(run));
        assertEquals(1, run.powerOrbs);
        assertEquals(2, run.totalOrbs());
        assertEquals(ShopItems.RESULT_NO_ORBS, ShopItems.exchange(run));
        assertEquals(1, run.powerOrbs);
        assertEquals(0, ShopItems.EXCHANGE_COST - 4);
    }

    @Test
    void knowledgeChaptersAreRecordedOnce() {
        RunState run = new RunState();
        assertEquals(4, LibraryBook.chapters().length);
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
    void shopItemDefinitionsAreConsistent() {
        for (ShopItems.Item it : ShopItems.all()) {
            assertTrue(it.price > 0);
            assertTrue(it.maxCount >= 1);
            assertTrue(it.nameKey.startsWith("shop.item."));
            assertTrue(it.descKey.startsWith("shop.item."));
            assertTrue(it.boughtKey.startsWith("shop.bought."));
        }
    }

    @Test
    void shopBookAndTrainingKeysExistInBothLanguages() {
        for (String lang : new String[]{"ru", "en"}) {
            com.badlogic.gdx.utils.JsonValue root = readJson("/i18n/" + lang + ".json");
            String[] fixed = {
                    "act.read", "act.train", "dlg.merchant.buy.t", "dlg.trainer.practice.t",
                    "shop.title", "shop.buy", "shop.max", "shop.owned", "shop.hint", "shop.noOrbs", "shop.limit",
                    "shop.power", "shop.bought.apple", "shop.bought.bread", "shop.exchange.name", "shop.exchange.desc",
                    "shop.exchange.btn", "shop.exchange.done",
                    "train.title", "train.end", "train.mana", "train.stats",
                    "book.title", "book.close", "book.hint", "book.page", "book.read",
                    "prop.cabinet.notice2", "dlg.journal.knowledge", "dlg.journal.knowledge.none", "dlg.journal.knowledge.count"
            };
            for (String k : fixed) need(root, lang, k);
            for (ShopItems.Item it : ShopItems.all()) need(root, lang, it.nameKey, it.descKey, it.boughtKey);
            for (LibraryBook.Chapter c : LibraryBook.chapters()) need(root, lang, c.titleKey, c.bodyKey);
            // placeholders referenced by code
            assertTrue(root.get("shop.owned").asString().contains("{0}") && root.get("shop.owned").asString().contains("{1}"));
            assertTrue(root.get("train.stats").asString().contains("{2}"));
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
