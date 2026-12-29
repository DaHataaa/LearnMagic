package com.learnmagic.town;

import com.learnmagic.core.RunState;
import com.learnmagic.gameplay.Items;
import com.learnmagic.gameplay.TreeDef;

import java.util.ArrayList;

/**
 * Marta's shop catalogue and the pure purchase rules. Goods are the items of
 * {@link Items} with a price (consumables, weapons, armour pieces), paid in orbs of the
 * hero's OWN element and put straight into the small bag. Consumables have a small stock
 * (the permanent apple / bread limits, counting what is already in the bag); weapons and
 * armour pieces are sold once.
 *
 * <p>Orbs are NOT converted here: conversion happens only at the Orb Crucible in Bran's
 * forge (see {@link com.learnmagic.gameplay.OrbCrafting}).
 */
public final class ShopItems {
    public static final int RESULT_OK = 0, RESULT_NO_ORBS = 1, RESULT_LIMIT = 2, RESULT_FULL = 3;

    private ShopItems() {
    }

    /** Consumables sold by Marta (the "goods" tab). */
    public static ArrayList<Items.Def> goods() {
        ArrayList<Items.Def> out = new ArrayList<>();
        for (Items.Def d : Items.shopGoods()) if (d.consumable()) out.add(d);
        return out;
    }

    /** Weapons and armour pieces sold by Marta (the "gear" tab). */
    public static ArrayList<Items.Def> gear() {
        ArrayList<Items.Def> out = new ArrayList<>();
        for (Items.Def d : Items.shopGoods()) if (!d.consumable()) out.add(d);
        return out;
    }

    /** How many more copies Marta will sell (0 = sold out or already owned). */
    public static int stock(RunState run, Items.Def d) {
        if (run == null || d == null || d.price <= 0) return 0;
        if (d.consumable()) return Math.max(0, Items.remainingUses(run, d.id) - Items.count(run, d.id));
        return Items.owns(run, d.id) ? 0 : 1;
    }

    /** True when the hero has enough orbs of their own element for one copy. */
    public static boolean canAfford(RunState run, Items.Def d) {
        if (run == null || d == null) return false;
        return run.elementOrbs[TreeDef.ownIndex(run)] >= d.price;
    }

    public static int buy(RunState run, Items.Def d) {
        if (run == null || d == null || d.price <= 0) return RESULT_LIMIT;
        if (stock(run, d) <= 0) return RESULT_LIMIT;
        if (!Items.canAdd(run, d.id)) return RESULT_FULL;
        int own = TreeDef.ownIndex(run);
        if (run.elementOrbs[own] < d.price) return RESULT_NO_ORBS;
        run.elementOrbs[own] -= d.price;
        Items.add(run, d.id);
        return RESULT_OK;
    }
}
