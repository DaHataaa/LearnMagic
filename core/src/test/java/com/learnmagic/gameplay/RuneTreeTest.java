package com.learnmagic.gameplay;

import com.badlogic.gdx.utils.JsonValue;
import com.learnmagic.core.RunState;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-logic checks for the Rune Tree: rules, modifiers, refunds and their integration with PlayerMods. */
class RuneTreeTest {

    @Test
    void freshRuneTreeIsNeutralAndOnlyTierOneIsOpen() {
        RunState run = new RunState();
        RuneMods m = RuneMods.compute(run);
        for (String id : RuneTree.STAT_IDS) assertEquals(0f, m.total(id), "fresh run must not have " + id);
        assertFalse(m.tripleLance);
        assertFalse(m.perfect);
        assertFalse(m.secondNova);
        assertEquals(1f, m.lanceSpeedMul());
        assertEquals(1f, m.lanceDmgMul());
        assertEquals(1f, m.lanceLifeMul());
        assertEquals(1f, m.novaRadiusMul());
        assertEquals(1f, m.novaDmgMul());
        assertEquals(1f, m.novaKnockMul());
        assertEquals(1f, m.traceTimeMul());
        assertEquals(0.62f, m.threshold(0.62f), 1e-5f, "threshold is untouched without Steady Hand");
        assertEquals(0.5f, m.traceSlow(), 1e-5f, "world slows to 0.5x while tracing by default");
        assertEquals(0.94f, m.runePower(0.94f), 1e-5f, "perfect stroke is off by default");
        assertFalse(PlayerMods.compute(run).runes.perfect);
        for (TreeDef.Node n : RuneTree.all()) {
            assertEquals(0, RuneTree.level(run, n.id));
            assertEquals(n.tier == 1, RuneTree.unlocked(run, n), n.id + " unlock state");
            int expected = n.tier == 1 ? RuneTree.RESULT_NO_ORBS : RuneTree.RESULT_LOCKED;
            assertEquals(expected, RuneTree.canBuy(run, n), n.id + " canBuy");
        }
        // a locked node rejects purchases and spends nothing
        run.elementOrbs = new int[]{20, 0, 0, 0};
        run.powerOrbs = 3;
        TreeDef.Node edge = RuneTree.byId("rune_lance_edge");
        assertEquals(RuneTree.RESULT_LOCKED, RuneTree.buy(run, edge));
        assertEquals(0, RuneTree.level(run, "rune_lance_edge"));
        assertEquals(20, run.totalOrbs());
        assertEquals(3, run.powerOrbs);
    }

    @Test
    void runePurchasesFollowCostsRequirementsAndLimits() {
        RunState run = new RunState();
        run.elementOrbs = new int[]{0, 0, 0, 7}; // any element pays
        TreeDef.Node flight = RuneTree.byId("rune_lance_flight");
        TreeDef.Node lanceEdge = RuneTree.byId("rune_lance_edge");
        TreeDef.Node reach = RuneTree.byId("rune_lance_reach");
        TreeDef.Node fan = RuneTree.byId("rune_lance_fan");

        assertEquals(RuneTree.RESULT_OK, RuneTree.buy(run, flight));
        assertEquals(RuneTree.RESULT_OK, RuneTree.buy(run, flight));
        assertEquals(RuneTree.RESULT_OK, RuneTree.buy(run, flight));
        assertEquals(1, run.totalOrbs());
        assertEquals(RuneTree.RESULT_NO_ORBS, RuneTree.buy(run, flight));
        assertEquals(3, RuneTree.level(run, "rune_lance_flight"));
        assertEquals(0, run.coreLevels.size(), "rune purchases never touch the core tree state");
        assertEquals(0, run.weaponLevels.size(), "rune purchases never touch the weapon tree state");

        run.elementOrbs = new int[]{0, 0, 0, 0};
        run.elementOrbs[0] = 40;
        assertEquals(RuneTree.RESULT_OK, RuneTree.buy(run, flight));
        assertEquals(4, RuneTree.level(run, "rune_lance_flight"));
        int orbs = run.totalOrbs();
        assertEquals(RuneTree.RESULT_MAXED, RuneTree.buy(run, flight));
        assertEquals(orbs, run.totalOrbs());

        // edge: 2 orbs per level, max 4
        for (int i = 0; i < 4; i++) assertEquals(RuneTree.RESULT_OK, RuneTree.buy(run, lanceEdge));
        assertEquals(RuneTree.RESULT_MAXED, RuneTree.buy(run, lanceEdge));
        // reach needs Edge level 2; fan needs Reach level 2
        assertTrue(RuneTree.unlocked(run, reach));
        assertEquals(RuneTree.RESULT_OK, RuneTree.buy(run, reach));
        assertEquals(RuneTree.RESULT_LOCKED, RuneTree.buy(run, fan));
        assertEquals(RuneTree.RESULT_OK, RuneTree.buy(run, reach));

        // branch ends are bought with orbs of power only
        run.powerOrbs = 0;
        orbs = run.totalOrbs();
        assertEquals(RuneTree.RESULT_NO_ORBS, RuneTree.buy(run, fan));
        assertEquals(orbs, run.totalOrbs());
        run.powerOrbs = 1;
        assertEquals(RuneTree.RESULT_OK, RuneTree.buy(run, fan));
        assertEquals(1, RuneTree.level(run, "rune_lance_fan"));
        assertEquals(0, run.powerOrbs);
        assertEquals(orbs, run.totalOrbs(), "a branch end is paid with power orbs, not elemental ones");
        assertEquals(RuneTree.RESULT_MAXED, RuneTree.buy(run, fan));
    }

    @Test
    void runeModsAggregateLevelsAndReachPlayerMods() {
        RunState run = new RunState();
        run.runeLevels.put("rune_lance_flight", 2);  // +30% lance speed
        run.runeLevels.put("rune_lance_edge", 2);    // +20% lance damage
        run.runeLevels.put("rune_lance_reach", 2);   // +24% lance distance
        run.runeLevels.put("rune_lance_fan", 1);     // triple lance
        run.runeLevels.put("rune_trace_time", 3);    // +36% trace time
        run.runeLevels.put("rune_trace_ease", 3);    // -9% threshold
        run.runeLevels.put("rune_trace_focus", 2);   // +12% focus
        run.runeLevels.put("rune_trace_perfect", 1); // perfect stroke
        run.runeLevels.put("rune_nova_girth", 2);    // +20% ring radius
        run.runeLevels.put("rune_nova_hit", 2);      // +24% ring damage
        run.runeLevels.put("rune_nova_knock", 2);    // +50% ring knockback
        run.runeLevels.put("rune_nova_second", 1);   // second ring
        RuneMods m = RuneMods.compute(run);
        assertEquals(30f, m.lanceSpeedPct);
        assertEquals(20f, m.lanceDmgPct);
        assertEquals(24f, m.lanceLifePct);
        assertTrue(m.tripleLance);
        assertEquals(36f, m.traceTimePct);
        assertEquals(9f, m.easePts);
        assertEquals(12f, m.focusPts);
        assertTrue(m.perfect);
        assertEquals(20f, m.novaRadiusPct);
        assertEquals(24f, m.novaDmgPct);
        assertEquals(50f, m.novaKnockPct);
        assertTrue(m.secondNova);
        assertEquals(1.30f, m.lanceSpeedMul(), 1e-4f);
        assertEquals(1.20f, m.lanceDmgMul(), 1e-4f);
        assertEquals(1.24f, m.lanceLifeMul(), 1e-4f);
        assertEquals(1.20f, m.novaRadiusMul(), 1e-4f);
        assertEquals(1.24f, m.novaDmgMul(), 1e-4f);
        assertEquals(1.50f, m.novaKnockMul(), 1e-4f);
        assertEquals(1.36f, m.traceTimeMul(), 1e-4f);
        assertEquals(0.53f, m.threshold(0.62f), 1e-4f, "steady hand lowers the threshold from 0.62 to 0.53");
        assertEquals(0.34f, m.threshold(0.43f), 1e-4f);
        assertEquals(0.38f, m.traceSlow(), 1e-4f, "focus slows the world to 0.38 while tracing");
        assertEquals(1.15f * 1.15f, m.runePower(0.85f), 1e-4f, "perfect stroke forces max power and adds 15%");
        assertEquals(1.15f * 1.15f, m.runePower(1.15f), 1e-4f);

        // without the perfect stroke the evaluated power is used as is
        run.runeLevels.remove("rune_trace_perfect");
        RuneMods normal = RuneMods.compute(run);
        assertFalse(normal.perfect);
        assertEquals(0.85f, normal.runePower(0.85f), 1e-4f);
        assertEquals(1.0f, normal.runePower(1.0f), 1e-4f);
        assertEquals(0.53f, normal.threshold(0.62f), 1e-4f, "steady hand still applies without the capstone");

        // the combat world reads everything through PlayerMods, which carries the rune part
        run.runeLevels.put("rune_trace_perfect", 1);
        PlayerMods pm = PlayerMods.compute(run);
        assertTrue(pm.runes.perfect && pm.runes.tripleLance && pm.runes.secondNova);
        assertEquals(1.30f, pm.runes.lanceSpeedMul(), 1e-4f);
        PlayerMods bare = PlayerMods.compute(new RunState());
        assertFalse(bare.runes.secondNova);
        assertEquals(0.5f, bare.runes.traceSlow(), 1e-4f);

        // the generic totals sheet agrees with the typed modifiers
        Map<String, Float> totals = TreeDef.totals(RuneTree.DEF, run.runeLevels);
        assertEquals(30f, totals.get(RuneTree.ST_LANCE_SPEED));
        assertEquals(9f, totals.get(RuneTree.ST_EASE));
        assertEquals(1f, totals.get(RuneTree.ST_TRIPLE_LANCE));
        assertEquals(1f, totals.get(RuneTree.ST_PERFECT));
        assertEquals(1f, totals.get(RuneTree.ST_SECOND_NOVA));
        assertEquals(12, totals.size(), "every rune stat appears on the totals sheet");
    }

    @Test
    void runeMultipliersClampExtremeValues() {
        RuneMods m = new RuneMods();
        m.lanceSpeedPct = -500f;
        m.lanceDmgPct = -500f;
        m.lanceLifePct = -500f;
        m.novaRadiusPct = -500f;
        m.novaDmgPct = -500f;
        m.novaKnockPct = -500f;
        m.traceTimePct = -500f;
        m.easePts = 500f;
        m.focusPts = 500f;
        assertEquals(0.35f, m.lanceSpeedMul(), 1e-4f);
        assertEquals(0.2f, m.lanceDmgMul(), 1e-4f);
        assertEquals(0.35f, m.lanceLifeMul(), 1e-4f);
        assertEquals(0.3f, m.novaRadiusMul(), 1e-4f);
        assertEquals(0.2f, m.novaDmgMul(), 1e-4f);
        assertEquals(0.2f, m.novaKnockMul(), 1e-4f);
        assertEquals(0.5f, m.traceTimeMul(), 1e-4f);
        assertEquals(0.3f, m.threshold(0.62f), 1e-4f, "the threshold never drops below 0.3");
        assertEquals(0.3f, m.threshold(0.32f), 1e-4f);
        assertEquals(0.25f, m.traceSlow(), 1e-4f, "tracing never freezes the world completely");
        m.focusPts = 0f;
        m.easePts = -50f;
        assertEquals(0.5f, m.traceSlow(), 1e-4f);
        assertEquals(0.62f, m.threshold(0.62f), 1e-4f, "a negative ease never raises the threshold");
        m.perfect = true;
        assertEquals(1.15f * 1.15f, m.runePower(0.5f), 1e-4f);
    }

    @Test
    void spentAndRefundMathAddsUpForEveryTree() {
        RunState run = new RunState();
        run.coreLevels.put("flame_heat", 2);   // 2 x 2 = 4
        run.coreLevels.put("flame_embers", 1); // 2
        run.coreLevels.put("socket_flame", 1); // 1 power
        run.weaponLevels.put("bolt_swift", 4); // 8
        run.weaponLevels.put("bolt_pierce", 2);// 6
        run.weaponLevels.put("bolt_twin", 1);  // 1 power
        run.runeLevels.put("rune_trace_time", 3); // 6
        run.runeLevels.put("rune_trace_ease", 2); // 6
        run.runeLevels.put("rune_nova_second", 1); // 1 power
        int[] core = TreeDef.spent(CoreTree.DEF, run.coreLevels);
        int[] weapon = TreeDef.spent(WeaponTree.DEF, run.weaponLevels);
        int[] runes = TreeDef.spent(RuneTree.DEF, run.runeLevels);
        assertEquals(6, core[0]);
        assertEquals(1, core[1]);
        assertEquals(14, weapon[0]);
        assertEquals(1, weapon[1]);
        assertEquals(12, runes[0]);
        assertEquals(1, runes[1]);
        // clearing the levels refunds the whole spent amount back to zero
        run.runeLevels.clear();
        int[] after = TreeDef.spent(RuneTree.DEF, run.runeLevels);
        assertEquals(0, after[0]);
        assertEquals(0, after[1]);
        int[] empty = TreeDef.spent(null, new TreeMap<>());
        assertEquals(0, empty[0] + empty[1]);
    }

    @Test
    void runeTreeDefinitionsAreConsistent() {
        HashSet<String> ids = new HashSet<>();
        for (TreeDef.Node n : CoreTree.all()) ids.add(n.id);
        for (TreeDef.Node n : WeaponTree.all()) ids.add(n.id);
        int[] perBranch = new int[3];
        int powerEnds = 0;
        for (TreeDef.Node n : RuneTree.all()) {
            assertTrue(ids.add(n.id), "duplicate node id " + n.id);
            assertNotNull(RuneTree.byId(n.id));
            assertTrue(n.branch >= 0 && n.branch < 3);
            assertTrue(n.tier >= 1 && n.tier <= 4);
            perBranch[n.branch]++;
            assertFalse(n.socket, "sigil sockets live in the core tree only");
            assertTrue(n.maxLevel >= 1);
            assertTrue(n.costOrbs > 0 || n.costPower > 0);
            assertTrue(n.nameKey.startsWith("rune.") && n.descKey.startsWith("rune."));
            if (TreeDef.ROOT.equals(n.parent)) {
                assertEquals(1, n.tier, n.id + " only tier 1 may hang off the root");
                assertEquals(0, n.parentLevel);
            } else {
                TreeDef.Node p = RuneTree.byId(n.parent);
                assertNotNull(p, n.id + " parent must exist");
                assertEquals(p.branch, n.branch, n.id + " stays in its branch");
                assertEquals(p.tier + 1, n.tier, n.id + " tier must follow its parent");
                assertTrue(n.parentLevel >= 1 && n.parentLevel <= p.maxLevel, n.id + " parent level must be reachable");
            }
            if (n.tier == 4) {
                powerEnds++;
                assertEquals(1, n.maxLevel, n.id + " branch end is a single purchase");
                assertEquals(1, n.costPower, n.id + " branch end costs an orb of power");
                assertEquals(0, n.costOrbs);
            } else {
                assertEquals(0, n.costPower, n.id + " regular nodes cost elemental orbs");
            }
            assertTrue(n.stats.length >= 1, n.id + " must grant a stat");
            assertEquals(n.stats.length, n.perLevel.length);
            for (String stat : n.stats) {
                assertTrue(RuneTree.statIndex(stat) >= 0, "unknown rune stat " + stat);
                assertTrue(CoreTree.statIndex(stat) < 0, "rune stat " + stat + " must not clash with a core stat");
                assertTrue(WeaponTree.statIndex(stat) < 0, "rune stat " + stat + " must not clash with a weapon stat");
            }
            for (float v : n.perLevel) assertTrue(v > 0f, n.id + " effect values are positive");
        }
        assertEquals(12, RuneTree.all().length);
        for (int b = 0; b < 3; b++) assertEquals(4, perBranch[b], "branch " + b + " node count");
        assertEquals(3, powerEnds, "one power-orb capstone per branch");
        for (String stat : RuneTree.STAT_IDS) {
            boolean used = false;
            for (TreeDef.Node n : RuneTree.all()) {
                for (String s : n.stats) if (s.equals(stat)) used = true;
            }
            assertTrue(used, "rune stat " + stat + " is never granted");
        }
        // three live trees with distinct ids, titles and tab labels
        HashSet<String> defIds = new HashSet<>();
        HashSet<String> tabKeys = new HashSet<>();
        for (TreeDef.Def d : new TreeDef.Def[]{CoreTree.DEF, WeaponTree.DEF, RuneTree.DEF}) {
            assertTrue(defIds.add(d.id));
            assertTrue(tabKeys.add(d.tabKey));
            assertNotNull(d.titleKey);
            assertNotNull(d.branchColors);
            assertEquals(3, d.branchColors.length);
            assertEquals(3, d.branchNameKeys.length);
        }
        assertNotNull(RuneTree.DEF.sheetStatIds);
        assertEquals(RuneTree.STAT_IDS.length, RuneTree.DEF.sheetStatIds.length);
    }

    @Test
    void runeTreeTextsExistInBothLanguages() {
        String[] fixed = {
                "rune.title", "rune.summary", "rune.summary.hint", "rune.root.name", "rune.root.desc",
                "tree.tab.runes", "tree.reset.btn", "tree.reset.confirmBtn", "tree.reset.confirm",
                "tree.reset.refund", "tree.reset.orbs", "tree.reset.power", "tree.reset.done", "pause.tree"
        };
        for (String lang : new String[]{"ru", "en"}) {
            JsonValue root = readJson("/i18n/" + lang + ".json");
            for (String k : fixed) need(root, lang, k);
            for (String b : RuneTree.BRANCH_NAME_KEYS) need(root, lang, b);
            for (TreeDef.Node n : RuneTree.all()) need(root, lang, n.nameKey, n.descKey);
            for (String stat : RuneTree.STAT_IDS) need(root, lang, "tree.stat." + stat, "tree.short." + stat);
            assertTrue(root.get("tree.reset.refund").asString().contains("{0}"));
            assertTrue(root.get("tree.reset.done").asString().contains("{0}"));
            assertTrue(root.get("tree.reset.orbs").asString().contains("{0}"));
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
        try (java.io.InputStream in = RuneTreeTest.class.getResourceAsStream(resource)) {
            assertNotNull(in, "missing resource " + resource);
            try (java.util.Scanner sc = new java.util.Scanner(in, java.nio.charset.StandardCharsets.UTF_8.name()).useDelimiter("\\A")) {
                return new com.badlogic.gdx.utils.JsonReader().parse(sc.hasNext() ? sc.next() : "");
            }
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }
}
