package com.learnmagic.gameplay;

import com.learnmagic.core.RunState;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;

/**
 * Items of a run: weapons, armour pieces and stackable consumables, plus the small bag and
 * the equipment rules. State lives in {@link RunState#inventory} (item ids in pickup order),
 * {@link RunState#weaponId} and {@link RunState#armor} (three slots: head, body, feet/boots),
 * so old saves load as-is: the starter weapon is bare hands ({@code "hands"}, never stored in
 * the bag) and every armour slot starts empty.
 *
 * <p>Rules: the bag holds {@link #CAPACITY} cells. Non-stackable items take one cell each;
 * stackable consumables hold up to {@link #MAX_STACK} per cell. Weapons and armour are
 * equipped from the bag and return there when replaced. Every armour piece carries at most
 * ONE named effect ({@link Def#effectKey}); its numbers live in the same stat list as the
 * piece's plain bonuses.
 */
public final class Items {
    public static final int CAPACITY = 12;
    public static final int MAX_STACK = 8;
    public static final int ARMOR_SLOTS = 3;
    public static final int SLOT_HEAD = 0, SLOT_BODY = 1, SLOT_BOOTS = 2;
    public static final String[] ARMOR_SLOT_IDS = {"head", "body", "boots"};
    public static final String HANDS = "hands";
    public static final int KIND_WEAPON = 0, KIND_ARMOR = 1, KIND_CONSUMABLE = 2;
    public static final String APPLE = "apple", BREAD = "bread";
    public static final int APPLE_LIMIT = 3, BREAD_LIMIT = 2, APPLE_HP = 5, BREAD_MANA = 5;

    public static final class Def {
        public final String id;
        public final String nameKey, shortKey, descKey, icon, tintHex;
        public final int kind;
        /** Armour slot index 0..2 for armour, -1 otherwise. */
        public final int armorSlot;
        public final int maxStack;
        public final String[] stats;
        public final float[] values;
        /** i18n key of the single effect name (e.g. "Ясность"), or null when the piece has no effect. */
        public final String effectKey;
        /** Shop price in orbs of the hero's own element (0 = not sold in the shop). */
        public final int price;

        Def(String id, int kind, int armorSlot, int maxStack, String icon, String tintHex, int price,
            String effectKey, String[] stats, float[] values) {
            this.id = id;
            this.kind = kind;
            this.armorSlot = armorSlot;
            this.maxStack = maxStack;
            this.icon = icon;
            this.tintHex = tintHex;
            this.price = price;
            this.effectKey = effectKey;
            this.stats = stats == null ? new String[0] : stats;
            this.values = values == null ? new float[0] : values;
            this.nameKey = "item." + id + ".name";
            this.shortKey = "item." + id + ".short";
            this.descKey = "item." + id + ".desc";
        }

        public boolean stackable() {
            return maxStack > 1;
        }

        public boolean weapon() {
            return kind == KIND_WEAPON;
        }

        public boolean armor() {
            return kind == KIND_ARMOR;
        }

        public boolean consumable() {
            return kind == KIND_CONSUMABLE;
        }
    }

    private static final String DMG = CoreTree.ST_DAMAGE, CAST = CoreTree.ST_CAST, RAD = CoreTree.ST_RADIUS;
    private static final String MANA = CoreTree.ST_MANA, HP = CoreTree.ST_MAX_HP, MP = CoreTree.ST_MAX_MANA;
    private static final String CHARGED = WeaponTree.ST_CHARGED_DMG, PROJ = WeaponTree.ST_PROJ_SPEED;
    private static final String KNOCK = WeaponTree.ST_KNOCKBACK, DASH = WeaponTree.ST_DASH;
    private static final String GUARD = PlayerMods.ST_GUARD, PACE = PlayerMods.ST_PACE;

    private static final Def[] ALL = {
            // ---- weapons: bare hands are always with the hero and never take a bag cell ----
            new Def(HANDS, KIND_WEAPON, -1, 1, "hands", "#f0cf98", 0, null, null, null),
            new Def("apprentice_wand", KIND_WEAPON, -1, 1, "wand", "#f2c66a", 6, null,
                    new String[]{DMG, CAST}, new float[]{6f, 5f}),
            new Def("oak_staff", KIND_WEAPON, -1, 1, "staff", "#c98a48", 12, null,
                    new String[]{DMG, RAD, KNOCK}, new float[]{4f, 10f, 12f}),
            new Def("crystal_focus", KIND_WEAPON, -1, 1, "focus", "#c9a2ff", 0, null,
                    new String[]{CHARGED, MANA, PROJ}, new float[]{10f, 6f, 6f}),
            // ---- armour: head ----
            new Def("apprentice_hood", KIND_ARMOR, SLOT_HEAD, 1, "hood", "#d6bd8c", 4, "item.effect.clarity",
                    new String[]{MP, CAST}, new float[]{6f, 5f}),
            new Def("sage_circlet", KIND_ARMOR, SLOT_HEAD, 1, "circlet", "#f0cf6a", 10, "item.effect.resonance",
                    new String[]{MP, RAD}, new float[]{10f, 7f}),
            // ---- armour: body ----
            new Def("apprentice_robe", KIND_ARMOR, SLOT_BODY, 1, "robe", "#e0c898", 5, "item.effect.channel",
                    new String[]{HP, DMG}, new float[]{8f, 5f}),
            new Def("warden_coat", KIND_ARMOR, SLOT_BODY, 1, "coat", "#a09aa8", 0, "item.effect.warden",
                    new String[]{HP, GUARD}, new float[]{14f, 10f}),
            new Def("wind_cloak", KIND_ARMOR, SLOT_BODY, 1, "coat", "#7fb0a8", 12, "item.effect.gale",
                    new String[]{PACE, DASH}, new float[]{8f, 10f}),
            // ---- armour: boots ("feet": one lower slot, no separate trousers) ----
            new Def("travel_boots", KIND_ARMOR, SLOT_BOOTS, 1, "boots", "#a8743f", 4, "item.effect.focus",
                    new String[]{MANA, PACE}, new float[]{5f, 4f}),
            new Def("ember_boots", KIND_ARMOR, SLOT_BOOTS, 1, "boots", "#d06a3c", 8, "item.effect.spurt",
                    new String[]{HP, CAST}, new float[]{4f, 4f}),
            new Def("rune_striders", KIND_ARMOR, SLOT_BOOTS, 1, "boots", "#9a84c0", 0, "item.effect.readiness",
                    new String[]{HP, DASH}, new float[]{6f, 15f}),
            // ---- consumables: stack up to 8; the permanent bonuses have their own small limits ----
            new Def(APPLE, KIND_CONSUMABLE, -1, MAX_STACK, "apple", "#e2604a", 2, null, null, null),
            new Def(BREAD, KIND_CONSUMABLE, -1, MAX_STACK, "bread", "#e2b45a", 2, null, null, null),
    };

    private Items() {
    }

    public static Def[] all() {
        return ALL;
    }

    public static Def byId(String id) {
        if (id == null) return null;
        for (Def d : ALL) if (d.id.equals(id)) return d;
        return null;
    }

    /** Goods sold by Marta, in shop order. */
    public static ArrayList<Def> shopGoods() {
        ArrayList<Def> out = new ArrayList<>();
        for (Def d : ALL) if (d.price > 0) out.add(d);
        return out;
    }

    // =========================================================================
    // Bag
    // =========================================================================

    public static final class Cell {
        public final String id;
        public final int count;

        Cell(String id, int count) {
            this.id = id;
            this.count = count;
        }
    }

    /** Bag cells in pickup order: one cell per kind (stackables) or per single item. */
    public static ArrayList<Cell> cells(RunState run) {
        ArrayList<Cell> out = new ArrayList<>();
        if (run == null || run.inventory == null) return out;
        LinkedHashMap<String, Integer> order = new LinkedHashMap<>();
        for (String id : run.inventory) {
            if (byId(id) != null) order.merge(id, 1, Integer::sum);
        }
        for (Map.Entry<String, Integer> e : order.entrySet()) out.add(new Cell(e.getKey(), e.getValue()));
        return out;
    }

    public static int count(RunState run, String id) {
        if (run == null || run.inventory == null || id == null) return 0;
        int n = 0;
        for (String s : run.inventory) if (id.equals(s)) n++;
        return n;
    }

    /** True when one more copy of the item fits into the bag (stack room or a free cell). */
    public static boolean canAdd(RunState run, String id) {
        Def d = byId(id);
        if (run == null || d == null) return false;
        int have = count(run, id);
        // an existing stack only needs room in the stack; a new kind always needs a free cell
        if (have > 0) return d.stackable() && have < d.maxStack;
        return cells(run).size() < CAPACITY;
    }

    public static boolean add(RunState run, String id) {
        if (!canAdd(run, id)) return false;
        if (run.inventory == null) run.inventory = new ArrayList<>();
        run.inventory.add(id);
        return true;
    }

    public static boolean remove(RunState run, String id) {
        if (run == null || run.inventory == null || id == null) return false;
        for (int i = run.inventory.size() - 1; i >= 0; i--) {
            if (id.equals(run.inventory.get(i))) {
                run.inventory.remove(i);
                return true;
            }
        }
        return false;
    }

    /** True when the run owns the item in any way: in the bag or equipped (hands always count). */
    public static boolean owns(RunState run, String id) {
        if (run == null || id == null) return false;
        if (count(run, id) > 0) return true;
        if (id.equals(run.weaponId)) return true;
        for (int i = 0; i < ARMOR_SLOTS; i++) if (id.equals(equippedArmor(run, i))) return true;
        return false;
    }

    // =========================================================================
    // Equipment
    // =========================================================================

    public static String equippedWeapon(RunState run) {
        return run == null || run.weaponId == null ? HANDS : run.weaponId;
    }

    /** Equips a weapon from the bag (or bare hands); the previous weapon returns to the bag. */
    public static boolean equipWeapon(RunState run, String id) {
        Def d = byId(id);
        if (run == null || d == null || !d.weapon()) return false;
        String old = equippedWeapon(run);
        if (id.equals(old)) return false;
        if (!HANDS.equals(id)) {
            if (count(run, id) <= 0) return false;
        } else if (HANDS.equals(old)) {
            return false;
        } else if (!canAdd(run, old)) {
            return false; // no free cell for the weapon being put away
        }
        if (!HANDS.equals(id)) remove(run, id);
        if (!HANDS.equals(old)) add(run, old);
        run.weaponId = id;
        return true;
    }

    public static String equippedArmor(RunState run, int slot) {
        if (run == null || run.armor == null || slot < 0 || slot >= run.armor.length) return null;
        Def d = byId(run.armor[slot]);
        return d != null && d.armor() && d.armorSlot == slot ? d.id : null;
    }

    /** Equips an armour piece from the bag into its slot; the replaced piece returns to the bag. */
    public static boolean equipArmor(RunState run, String id) {
        Def d = byId(id);
        if (run == null || d == null || !d.armor()) return false;
        if (count(run, id) <= 0) return false;
        ensureArmor(run);
        int slot = d.armorSlot;
        if (id.equals(run.armor[slot])) return false;
        String old = run.armor[slot];
        remove(run, id);
        run.armor[slot] = id;
        if (old != null && byId(old) != null) add(run, old); // swaps one cell for one cell: always fits
        return true;
    }

    /** Takes the piece out of the slot back into the bag (false when the bag is full). */
    public static boolean unequipArmor(RunState run, int slot) {
        ensureArmor(run);
        if (slot < 0 || slot >= ARMOR_SLOTS) return false;
        String old = equippedArmor(run, slot);
        if (old == null) return false;
        if (!canAdd(run, old)) return false;
        add(run, old);
        run.armor[slot] = null;
        return true;
    }

    private static void ensureArmor(RunState run) {
        if (run.armor == null || run.armor.length != ARMOR_SLOTS) {
            String[] a = new String[ARMOR_SLOTS];
            if (run.armor != null) {
                if (run.armor.length >= 4) {
                    // legacy four-slot save (head, body, legs, boots): the legs/trousers slot is gone,
                    // the boots move into the third slot
                    a[SLOT_HEAD] = run.armor[0];
                    a[SLOT_BODY] = run.armor[1];
                    a[SLOT_BOOTS] = run.armor[3];
                } else {
                    for (int i = 0; i < Math.min(a.length, run.armor.length); i++) a[i] = run.armor[i];
                }
            }
            run.armor = a;
        }
    }

    // =========================================================================
    // Consumables
    // =========================================================================

    /** How many more of the consumable may still be used (apples / loaves have small limits). */
    public static int remainingUses(RunState run, String id) {
        if (run == null) return 0;
        if (APPLE.equals(id)) return Math.max(0, APPLE_LIMIT - run.applesBought);
        if (BREAD.equals(id)) return Math.max(0, BREAD_LIMIT - run.breadsBought);
        return 0;
    }

    /** Uses one consumable from the bag: apples add +5 max HP (up to 3), bread +5 max mana (up to 2). */
    public static boolean use(RunState run, String id) {
        Def d = byId(id);
        if (run == null || d == null || !d.consumable() || count(run, id) <= 0) return false;
        if (remainingUses(run, id) <= 0) return false;
        if (APPLE.equals(id)) {
            run.applesBought++;
            run.bonusMaxHp += APPLE_HP;
        } else if (BREAD.equals(id)) {
            run.breadsBought++;
            run.bonusMaxMana += BREAD_MANA;
        } else {
            return false;
        }
        remove(run, id);
        return true;
    }

    // =========================================================================
    // Save repair
    // =========================================================================

    /** Repairs loaded/old saves: unknown ids, over-stacked items, overflow cells and bad equipment. */
    public static void normalize(RunState run) {
        if (run == null) return;
        if (run.inventory == null) run.inventory = new ArrayList<>();
        LinkedHashMap<String, Integer> seen = new LinkedHashMap<>();
        for (String id : run.inventory) {
            Def d = byId(id);
            if (d == null) continue;
            int n = seen.getOrDefault(id, 0);
            if (n >= d.maxStack) continue;
            seen.put(id, n + 1);
        }
        ArrayList<String> clean = new ArrayList<>();
        LinkedHashSet<String> kinds = new LinkedHashSet<>();
        for (Map.Entry<String, Integer> e : seen.entrySet()) {
            if (kinds.size() >= CAPACITY) break;
            kinds.add(e.getKey());
            for (int i = 0; i < e.getValue(); i++) clean.add(e.getKey());
        }
        run.inventory = clean;
        ensureArmor(run);
        for (int i = 0; i < ARMOR_SLOTS; i++) {
            Def d = byId(run.armor[i]);
            if (d == null || !d.armor() || d.armorSlot != i || count(run, d.id) > 0) run.armor[i] = null;
        }
        // the equipped weapon is never stored in the bag as well; unknown weapons fall back to bare hands
        Def w = byId(run.weaponId);
        if (w == null || !w.weapon()) {
            run.weaponId = HANDS;
        } else if (!HANDS.equals(w.id) && count(run, w.id) > 0) {
            remove(run, w.id);
        }
    }
}
