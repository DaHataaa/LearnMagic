package com.learnmagic.town;

import com.learnmagic.core.RunState;

/**
 * Marta's shop catalogue and the pure purchase rules. Prices are paid in
 * elemental orbs of any element (taken from the largest stacks first),
 * purchases are permanent for the current run and are saved immediately.
 * Goods are deliberately simple (max HP / max mana bonuses) so the shop is
 * useful right now; the catalogue can be swapped later without touching the UI
 * or the save format.
 *
 * <p>Orbs are NOT converted here: the old "4 any orbs -> 1 orb of power" exchange
 * was removed. Conversion happens only at the Orb Crucible in Bran's forge
 * (see {@link com.learnmagic.gameplay.OrbCrafting}).
 */
public final class ShopItems {
    public static final int RESULT_OK = 0;
    public static final int RESULT_NO_ORBS = 1;
    public static final int RESULT_LIMIT = 2;

    public static final int KIND_APPLE = 0;
    public static final int KIND_BREAD = 1;

    public static final class Item {
        public final int kind;
        public final String id;
        public final String nameKey;
        public final String descKey;
        public final int price;
        public final int maxCount;
        public final String boughtKey;

        Item(int kind, String id, String nameKey, String descKey, int price, int maxCount, String boughtKey) {
            this.kind = kind;
            this.id = id;
            this.nameKey = nameKey;
            this.descKey = descKey;
            this.price = price;
            this.maxCount = maxCount;
            this.boughtKey = boughtKey;
        }
    }

    private static final Item[] ALL = {
            new Item(KIND_APPLE, "apple", "shop.item.apple.name", "shop.item.apple.desc", 2, 3, "shop.bought.apple"),
            new Item(KIND_BREAD, "bread", "shop.item.bread.name", "shop.item.bread.desc", 2, 2, "shop.bought.bread")
    };

    private ShopItems() {
    }

    public static Item[] all() {
        return ALL;
    }

    public static int owned(RunState run, Item it) {
        return it.kind == KIND_APPLE ? run.applesBought : run.breadsBought;
    }

    public static int buy(RunState run, Item it) {
        if (owned(run, it) >= it.maxCount) return RESULT_LIMIT;
        if (!run.spendElementOrbs(it.price)) return RESULT_NO_ORBS;
        if (it.kind == KIND_APPLE) {
            run.applesBought++;
            run.bonusMaxHp += 5;
        } else {
            run.breadsBought++;
            run.bonusMaxMana += 5;
        }
        return RESULT_OK;
    }
}
