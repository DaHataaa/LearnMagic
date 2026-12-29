package com.learnmagic.gameplay;

import com.badlogic.gdx.utils.JsonValue;
import com.learnmagic.core.RunState;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-logic checks for the Weapon Tree: rules, modifiers and their integration with PlayerMods. */
class WeaponTreeTest {

    @Test
    void freshWeaponTreeIsNeutralAndOnlyTierOneIsOpen() {
        RunState run = new RunState();
        WeaponMods w = WeaponMods.compute(run);
        for (String id : WeaponTree.STAT_IDS) assertEquals(0f, w.total(id), "fresh run must not have " + id);
        assertFalse(w.secondBolt);
        assertFalse(w.secondBlast);
        assertEquals(1f, w.projSpeedMul());
        assertEquals(1f, w.explRadiusMul());
        assertEquals(1f, w.blastRadiusMul());
        assertEquals(1f, w.blastRangeMul());
        assertEquals(1f, w.knockbackMul());
        assertEquals(1f, w.quickDmgMul());
        assertEquals(1f, w.chargedDmgMul());
        assertEquals(0f, w.manaCostPct);
        assertEquals(1f, PlayerMods.compute(run).manaCostMul());
        assertEquals(1f, w.dashCooldownMul());
        assertEquals(1f, w.dashDistanceMul());
        assertFalse(PlayerMods.compute(run).weapon.secondBolt);
        for (TreeDef.Node n : WeaponTree.all()) {
            assertEquals(0, WeaponTree.level(run, n.id));
            assertEquals(n.tier == 1, WeaponTree.unlocked(run, n), n.id + " unlock state");
            int expected = n.tier == 1 ? WeaponTree.RESULT_NO_ORBS : WeaponTree.RESULT_LOCKED;
            assertEquals(expected, WeaponTree.canBuy(run, n), n.id + " canBuy");
        }
        // a locked node rejects purchases and stays at zero even with plenty of orbs
        run.elementOrbs = new int[]{20, 0, 0, 3};
        run.powerOrbs = 3;
        TreeDef.Node pierce = WeaponTree.byId("bolt_pierce");
        assertEquals(WeaponTree.RESULT_LOCKED, WeaponTree.buy(run, pierce));
        assertEquals(0, WeaponTree.level(run, "bolt_pierce"));
        assertEquals(23, run.totalOrbs(), "20 fire + 3 air untouched by the locked attempt");
        assertEquals(3, run.powerOrbs);
    }

    @Test
    void weaponPurchasesFollowCostsRequirementsAndLimits() {
        RunState run = new RunState(); // own element = fire
        run.elementOrbs = new int[]{7, 0, 0, 0};
        TreeDef.Node swift = WeaponTree.byId("bolt_swift");   // 2 fire per level
        TreeDef.Node pierce = WeaponTree.byId("bolt_pierce"); // 2 fire + 1 air per level
        TreeDef.Node shards = WeaponTree.byId("bolt_shards"); // 3 fire + 1 earth per level
        TreeDef.Node twin = WeaponTree.byId("bolt_twin");     // 1 orb of power

        assertEquals(WeaponTree.RESULT_OK, WeaponTree.buy(run, swift));
        assertEquals(WeaponTree.RESULT_OK, WeaponTree.buy(run, swift));
        assertEquals(WeaponTree.RESULT_OK, WeaponTree.buy(run, swift));
        assertEquals(1, run.totalOrbs());
        assertEquals(WeaponTree.RESULT_NO_ORBS, WeaponTree.buy(run, swift));
        assertEquals(3, WeaponTree.level(run, "bolt_swift"));
        assertEquals(0, run.coreLevels.size(), "weapon purchases never touch the core tree state");

        run.elementOrbs = new int[]{30, 0, 0, 2}; // 30 fire, 2 air
        assertEquals(WeaponTree.RESULT_OK, WeaponTree.buy(run, swift));
        assertEquals(4, WeaponTree.level(run, "bolt_swift"));
        int orbs = run.totalOrbs();
        assertEquals(WeaponTree.RESULT_MAXED, WeaponTree.buy(run, swift));
        assertEquals(orbs, run.totalOrbs());

        // pierce: 2 fire + 1 air, max 2
        assertEquals(WeaponTree.RESULT_OK, WeaponTree.buy(run, pierce));
        assertEquals(WeaponTree.RESULT_OK, WeaponTree.buy(run, pierce));
        assertEquals(WeaponTree.RESULT_MAXED, WeaponTree.buy(run, pierce));
        assertEquals(2, WeaponTree.level(run, "bolt_pierce"));
        assertEquals(24, run.elementOrbs[0]);
        assertEquals(0, run.elementOrbs[3], "both air orbs were spent on pierce");

        // shards: 3 fire + 1 earth; it needs pierce 1 (met); twin needs shards 2
        run.elementOrbs[2] = 2;
        assertEquals(WeaponTree.RESULT_OK, WeaponTree.buy(run, shards));
        assertEquals(21, run.elementOrbs[0]);
        assertEquals(1, run.elementOrbs[2]);
        assertEquals(WeaponTree.RESULT_LOCKED, WeaponTree.buy(run, twin));
        assertEquals(WeaponTree.RESULT_OK, WeaponTree.buy(run, shards));
        assertTrue(WeaponTree.unlocked(run, twin));
        assertEquals(18, run.elementOrbs[0]);
        assertEquals(0, run.elementOrbs[2]);

        // branch ends are bought with orbs of power only
        run.powerOrbs = 0;
        orbs = run.totalOrbs();
        assertEquals(WeaponTree.RESULT_NO_ORBS, WeaponTree.buy(run, twin));
        assertEquals(orbs, run.totalOrbs());
        run.powerOrbs = 1;
        assertEquals(WeaponTree.RESULT_OK, WeaponTree.buy(run, twin));
        assertEquals(1, WeaponTree.level(run, "bolt_twin"));
        assertEquals(0, run.powerOrbs);
        assertEquals(orbs, run.totalOrbs(), "a branch end is paid with power orbs, not elemental ones");
        assertEquals(WeaponTree.RESULT_MAXED, WeaponTree.buy(run, twin));
    }

    @Test
    void weaponModsAggregateLevelsAndReachPlayerMods() {
        RunState run = new RunState();
        run.weaponLevels.put("bolt_swift", 2);      // +24% projectile speed
        run.weaponLevels.put("bolt_pierce", 2);     // +2 pierce (capped level)
        run.weaponLevels.put("bolt_shards", 2);     // +50% impact blast radius
        run.weaponLevels.put("bolt_twin", 1);       // twin bolt
        run.weaponLevels.put("blast_wide", 4);      // +20% blast radius
        run.weaponLevels.put("blast_range", 2);     // +20% blast range
        run.weaponLevels.put("blast_push", 1);      // +25% knockback
        run.weaponLevels.put("blast_twin", 1);      // double blast
        run.weaponLevels.put("grip_quick", 3);      // +15% quick damage
        run.weaponLevels.put("grip_charged", 2);    // +10% charged damage
        run.weaponLevels.put("grip_ignite", 2);     // +6% thrift (cheaper spells)
        run.weaponLevels.put("grip_dash", 1);       // dash mastery
        WeaponMods w = WeaponMods.compute(run);
        assertEquals(24f, w.projSpeedPct);
        assertEquals(2, w.pierce);
        assertEquals(50f, w.explRadiusPct);
        assertTrue(w.secondBolt);
        assertEquals(20f, w.blastRadiusPct);
        assertEquals(20f, w.blastRangePct);
        assertEquals(25f, w.knockbackPct);
        assertTrue(w.secondBlast);
        assertEquals(15f, w.quickDmgPct);
        assertEquals(10f, w.chargedDmgPct);
        assertEquals(6f, w.manaCostPct);
        assertEquals(30f, w.dashPts);
        assertEquals(1.24f, w.projSpeedMul(), 1e-4f);
        assertEquals(1.50f, w.explRadiusMul(), 1e-4f);
        assertEquals(1.20f, w.blastRadiusMul(), 1e-4f);
        assertEquals(1.20f, w.blastRangeMul(), 1e-4f);
        assertEquals(1.25f, w.knockbackMul(), 1e-4f);
        assertEquals(1.15f, w.quickDmgMul(), 1e-4f);
        assertEquals(1.10f, w.chargedDmgMul(), 1e-4f);
        assertEquals(0.94f, PlayerMods.compute(run).manaCostMul(), 1e-4f, "thrift folds into the spell cost");
        assertEquals(0.94f, PlayerMods.compute(run).weapon.manaCostMul(), 1e-4f);
        assertEquals(0.70f, w.dashCooldownMul(), 1e-4f);
        assertEquals(1.15f, w.dashDistanceMul(), 1e-4f);

        // the combat world reads everything through PlayerMods, which carries the weapon part
        PlayerMods pm = PlayerMods.compute(run);
        assertEquals(1.15f, pm.weapon.quickDmgMul(), 1e-4f);
        assertTrue(pm.weapon.secondBolt && pm.weapon.secondBlast);
        // an empty weapon tree leaves PlayerMods neutral
        PlayerMods bare = PlayerMods.compute(new RunState());
        assertEquals(1f, bare.weapon.projSpeedMul());
        assertFalse(bare.weapon.secondBlast);
        // the generic totals sheet agrees with the typed modifiers
        Map<String, Float> totals = TreeDef.totals(WeaponTree.DEF, run.weaponLevels);
        assertEquals(24f, totals.get(WeaponTree.ST_PROJ_SPEED));
        assertEquals(2f, totals.get(WeaponTree.ST_PIERCE));
        assertEquals(1f, totals.get(WeaponTree.ST_SECOND_BOLT));
        assertEquals(1f, totals.get(WeaponTree.ST_SECOND_BLAST));
        assertEquals(6f, totals.get(WeaponTree.ST_CAST_ECO));
        assertEquals(12, totals.size(), "every weapon stat appears on the totals sheet");
    }

    @Test
    void weaponMultipliersClampExtremeValues() {
        WeaponMods w = new WeaponMods();
        w.projSpeedPct = -500f;
        w.explRadiusPct = -500f;
        w.blastRadiusPct = -500f;
        w.blastRangePct = -500f;
        w.knockbackPct = -500f;
        w.quickDmgPct = -500f;
        w.chargedDmgPct = -500f;
        w.manaCostPct = 500f;
        w.dashPts = 500f;
        assertEquals(0.35f, w.projSpeedMul(), 1e-4f);
        assertEquals(0.3f, w.explRadiusMul(), 1e-4f);
        assertEquals(0.3f, w.blastRadiusMul(), 1e-4f);
        assertEquals(0.3f, w.blastRangeMul(), 1e-4f);
        assertEquals(0.2f, w.knockbackMul(), 1e-4f);
        assertEquals(0.2f, w.quickDmgMul(), 1e-4f);
        assertEquals(0.2f, w.chargedDmgMul(), 1e-4f);
        assertEquals(0.35f, w.manaCostMul(), 1e-4f, "spell cost can never drop below 35%");
        assertEquals(0.25f, w.dashCooldownMul(), 1e-4f);
        w.dashPts = -100f;
        assertEquals(0.5f, w.dashDistanceMul(), 1e-4f);
    }

    @Test
    void genericNormalizeDropsBrokenEntries() {
        java.util.TreeMap<String, Integer> levels = new java.util.TreeMap<>();
        levels.put("bolt_swift", 99);
        levels.put("bolt_pierce", -3);
        levels.put("flame_heat", 2); // belongs to the core tree, not the weapon tree
        levels.put("bogus", 1);
        levels.put("bolt_shards", 0);
        TreeDef.normalize(levels, WeaponTree.DEF);
        assertEquals(1, levels.size());
        assertEquals(4, levels.get("bolt_swift"), "over-max levels are clamped to maxLevel");
        TreeDef.normalize(null, WeaponTree.DEF); // must not throw
    }

    @Test
    void weaponTreeDefinitionsAreConsistent() {
        HashSet<String> ids = new HashSet<>();
        int[] perBranch = new int[3];
        int powerEnds = 0;
        for (TreeDef.Node n : WeaponTree.all()) {
            assertTrue(ids.add(n.id), "duplicate node id " + n.id);
            assertNotNull(WeaponTree.byId(n.id));
            assertTrue(n.branch >= 0 && n.branch < 3);
            assertTrue(n.tier >= 1 && n.tier <= 4);
            perBranch[n.branch]++;
            assertFalse(n.socket, "sigil sockets live in the core tree only");
            assertTrue(n.maxLevel >= 1);
            assertTrue(n.costOwn > 0 || n.costPower > 0);
            assertTrue(n.nameKey.startsWith("weapon.") && n.descKey.startsWith("weapon."));
            if (TreeDef.ROOT.equals(n.parent)) {
                assertEquals(1, n.tier, n.id + " only tier 1 may hang off the root");
                assertEquals(0, n.parentLevel);
            } else {
                TreeDef.Node p = WeaponTree.byId(n.parent);
                assertNotNull(p, n.id + " parent must exist");
                assertEquals(p.branch, n.branch, n.id + " stays in its branch");
                assertEquals(p.tier + 1, n.tier, n.id + " tier must follow its parent");
                assertTrue(n.parentLevel >= 1 && n.parentLevel <= p.maxLevel, n.id + " parent level must be reachable");
            }
            if (n.tier == 4) {
                powerEnds++;
                assertEquals(1, n.maxLevel, n.id + " branch end is a single purchase");
                assertEquals(1, n.costPower, n.id + " branch end costs an orb of power");
                assertEquals(0, n.costOwn);
                assertFalse(n.hasExtraCost(), n.id);
            } else {
                assertEquals(0, n.costPower, n.id + " regular nodes cost elemental orbs");
                assertTrue(n.costOwn > 0, n.id);
            }
            assertTrue(n.stats.length >= 1, n.id + " must grant a stat");
            assertEquals(n.stats.length, n.perLevel.length);
            for (String stat : n.stats) {
                assertTrue(WeaponTree.statIndex(stat) >= 0, "unknown weapon stat " + stat);
                assertTrue(CoreTree.statIndex(stat) < 0, "weapon stat " + stat + " must not clash with a core stat");
            }
            for (float v : n.perLevel) assertTrue(v > 0f, n.id + " effect values are positive");
        }
        assertEquals(12, WeaponTree.all().length);
        for (int b = 0; b < 3; b++) assertEquals(4, perBranch[b], "branch " + b + " node count");
        assertEquals(3, powerEnds, "one power-orb capstone per branch");
        // every weapon stat is actually granted by some node
        for (String stat : WeaponTree.STAT_IDS) {
            boolean used = false;
            for (TreeDef.Node n : WeaponTree.all()) {
                for (String s : n.stats) if (s.equals(stat)) used = true;
            }
            assertTrue(used, "weapon stat " + stat + " is never granted");
            assertTrue(CoreTree.statIndex(stat) < 0);
        }
        // the two live trees are separate definitions with their own tab labels
        assertEquals("core", CoreTree.DEF.id);
        assertEquals("weapon", WeaponTree.DEF.id);
        assertFalse(CoreTree.DEF.tabKey.equals(WeaponTree.DEF.tabKey));
        assertNotNull(WeaponTree.DEF.sheetStatIds);
        assertEquals(WeaponTree.STAT_IDS.length, WeaponTree.DEF.sheetStatIds.length);
    }

    @Test
    void weaponTreeTextsExistInBothLanguages() {
        String[] fixed = {
                "weapon.title", "weapon.summary", "weapon.summary.hint", "weapon.root.name", "weapon.root.desc",
                "tree.yes", "tree.no", "tree.tab.weapon"
        };
        for (String lang : new String[]{"ru", "en"}) {
            JsonValue root = readJson("/i18n/" + lang + ".json");
            for (String k : fixed) need(root, lang, k);
            for (String b : WeaponTree.BRANCH_NAME_KEYS) need(root, lang, b);
            for (TreeDef.Node n : WeaponTree.all()) need(root, lang, n.nameKey, n.descKey);
            for (String stat : WeaponTree.STAT_IDS) need(root, lang, "tree.stat." + stat, "tree.short." + stat);
            // the generic tree texts are shared by both trees
            for (String k : new String[]{"tree.level", "tree.need", "tree.effect.delta", "tree.effect.max",
                    "tree.cost.orbs", "tree.cost.power", "tree.btn.upgrade", "tree.btn.upgradePower",
                    "tree.btn.max", "tree.btn.locked", "tree.btn.noOrbs", "tree.toast.bought", "tree.toast.max",
                    "tree.toast.locked", "tree.toast.noOrbs", "tree.wallet.power", "tree.sigils.count"}) {
                need(root, lang, k);
            }
        }
    }

    private static void need(JsonValue root, String lang, String... keys) {
        ArrayList<String> missing = new ArrayList<>();
        for (String k : keys) {
            JsonValue v = root.get(k);
            if (v == null || v.asString().trim().isEmpty()) missing.add(k);
        }
        assertTrue(missing.isEmpty(), "missing/empty i18n keys in " + lang + ": " + missing);
    }

    private static JsonValue readJson(String resource) {
        try (java.io.InputStream in = WeaponTreeTest.class.getResourceAsStream(resource)) {
            assertNotNull(in, "missing resource " + resource);
            try (java.util.Scanner sc = new java.util.Scanner(in, java.nio.charset.StandardCharsets.UTF_8.name()).useDelimiter("\\A")) {
                return new com.badlogic.gdx.utils.JsonReader().parse(sc.hasNext() ? sc.next() : "");
            }
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }
}
