package com.learnmagic.gameplay;

import com.badlogic.gdx.utils.JsonValue;
import com.learnmagic.core.RunState;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-logic checks for the Core Tree: rules, sockets and the combat modifiers they produce. */
class CoreTreeTest {

    private static SigilData sigil(String formId, int... stats) {
        SigilData s = new SigilData();
        s.formId = formId;
        s.epithetId = "keen";
        s.grade = 4;
        s.score = 95;
        s.stats = stats.clone();
        s.glyph = new float[]{0f, 0f, 1f, 1f};
        return s;
    }

    @Test
    void freshCoreHasNoBonusesAndOnlyTierOneIsOpen() {
        RunState run = new RunState();
        PlayerMods mods = PlayerMods.compute(run);
        for (String id : CoreTree.STAT_IDS) assertEquals(0f, mods.total(id), "fresh run must not have " + id);
        assertEquals(1f, mods.damageMul());
        assertEquals(1f, mods.radiusMul());
        assertEquals(1f, mods.castSpeedMul());
        assertEquals(1f, mods.manaCostMul());
        assertEquals(1f, mods.burnDurationMul());
        assertEquals(1f, mods.manaRegenMul());
        for (TreeDef.Node n : CoreTree.all()) {
            assertEquals(0, CoreTree.level(run, n.id));
            assertEquals(n.tier == 1, CoreTree.unlocked(run, n), n.id + " unlock state");
            int expected = n.tier == 1 ? CoreTree.RESULT_NO_ORBS : CoreTree.RESULT_LOCKED;
            assertEquals(expected, CoreTree.canBuy(run, n), n.id + " canBuy");
        }
        // buying a locked tier-2 node changes nothing
        TreeDef.Node embers = CoreTree.byId("flame_embers");
        run.elementOrbs = new int[]{10, 0, 0, 0};
        assertEquals(CoreTree.RESULT_LOCKED, CoreTree.buy(run, embers));
        assertEquals(0, CoreTree.level(run, "flame_embers"));
        assertEquals(10, run.totalOrbs());
    }

    @Test
    void buyingRespectsCostsRequirementsAndLimits() {
        RunState run = new RunState(); // own element = fire
        TreeDef.Node heat = CoreTree.byId("flame_heat");
        TreeDef.Node embers = CoreTree.byId("flame_embers");
        TreeDef.Node blaze = CoreTree.byId("flame_blaze");
        TreeDef.Node socket = CoreTree.byId("socket_flame");

        // only water in stock: Fire Heat needs 2 orbs of the own (fire) element, so nothing happens
        run.elementOrbs = new int[]{0, 5, 0, 0};
        assertEquals(CoreTree.RESULT_NO_ORBS, CoreTree.buy(run, heat));
        assertEquals(0, CoreTree.level(run, "flame_heat"));
        assertEquals(5, run.totalOrbs());

        run.elementOrbs = new int[]{5, 0, 0, 0};
        assertEquals(CoreTree.RESULT_OK, CoreTree.buy(run, heat));
        assertEquals(1, CoreTree.level(run, "flame_heat"));
        assertEquals(3, run.elementOrbs[0]);
        assertEquals(CoreTree.RESULT_OK, CoreTree.buy(run, heat));
        assertEquals(2, CoreTree.level(run, "flame_heat"));
        assertEquals(1, run.elementOrbs[0]);
        // not enough orbs: nothing changes
        assertEquals(CoreTree.RESULT_NO_ORBS, CoreTree.buy(run, heat));
        assertEquals(2, CoreTree.level(run, "flame_heat"));
        assertEquals(1, run.elementOrbs[0]);

        // 20 fire + 2 air: Embers costs 2 fire + 1 air per level; Blaze 3 fire + 1 air
        run.elementOrbs = new int[]{20, 0, 0, 2};
        assertTrue(CoreTree.unlocked(run, embers)); // needs Heat level 1 (already met)
        assertEquals(CoreTree.RESULT_OK, CoreTree.buy(run, embers));
        assertEquals(18, run.elementOrbs[0]);
        assertEquals(1, run.elementOrbs[3]);
        // blaze needs Embers level 2: locked at level 1
        assertEquals(CoreTree.RESULT_LOCKED, CoreTree.buy(run, blaze));
        assertEquals(19, run.totalOrbs(), "nothing was spent by the locked attempt");
        assertEquals(CoreTree.RESULT_OK, CoreTree.buy(run, embers));
        assertEquals(16, run.elementOrbs[0]);
        assertEquals(0, run.elementOrbs[3]);
        assertTrue(CoreTree.unlocked(run, blaze));
        // the air is gone: Blaze cannot be bought even though there is plenty of fire
        assertEquals(CoreTree.RESULT_NO_ORBS, CoreTree.buy(run, blaze));
        assertEquals(16, run.elementOrbs[0]);
        run.elementOrbs[3] = 1;
        assertEquals(CoreTree.RESULT_OK, CoreTree.buy(run, blaze));
        assertEquals(13, run.elementOrbs[0]);
        assertEquals(0, run.elementOrbs[3]);

        // Heat caps at level 4 and a blocked purchase never spends
        assertEquals(CoreTree.RESULT_OK, CoreTree.buy(run, heat));
        assertEquals(CoreTree.RESULT_OK, CoreTree.buy(run, heat));
        assertEquals(4, CoreTree.level(run, "flame_heat"));
        int orbs = run.totalOrbs();
        assertEquals(CoreTree.RESULT_MAXED, CoreTree.buy(run, heat));
        assertEquals(4, CoreTree.level(run, "flame_heat"));
        assertEquals(orbs, run.totalOrbs());

        // the socket is bought with an orb of power only
        assertTrue(CoreTree.unlocked(run, socket));
        run.powerOrbs = 0;
        assertEquals(CoreTree.RESULT_NO_ORBS, CoreTree.buy(run, socket));
        run.powerOrbs = 1;
        orbs = run.totalOrbs();
        assertEquals(CoreTree.RESULT_OK, CoreTree.buy(run, socket));
        assertEquals(1, CoreTree.level(run, "socket_flame"));
        assertEquals(0, run.powerOrbs);
        assertEquals(orbs, run.totalOrbs(), "a socket is paid with power orbs, not elemental ones");
        assertEquals(CoreTree.RESULT_MAXED, CoreTree.buy(run, socket));
    }

    @Test
    void pricesAreMostlyOwnElementWithThematicExtras() {
        RunState fire = new RunState(); // own element = fire
        TreeDef.Node heat = CoreTree.byId("flame_heat");
        TreeDef.Node embers = CoreTree.byId("flame_embers");
        assertArrayEquals(new int[]{2, 0, 0, 0}, TreeDef.costVector(fire, heat), "tier-1 Heat is pure own element");
        assertFalse(heat.hasExtraCost());
        assertArrayEquals(new int[]{2, 0, 0, 1}, TreeDef.costVector(fire, embers), "Embers adds 1 air per level");
        assertTrue(embers.hasExtraCost());
        assertEquals(3, TreeDef.totalElementCost(fire, embers));

        // choosing another element moves the "own" part of every regular price
        RunState water = new RunState();
        water.elementId = "water";
        assertEquals(1, water.elementIndex());
        assertEquals(1, TreeDef.ownIndex(water));
        assertArrayEquals(new int[]{0, 2, 0, 0}, TreeDef.costVector(water, heat));
        assertArrayEquals(new int[]{0, 2, 0, 1}, TreeDef.costVector(water, embers));
        // and it is really paid in water: 2 water buys Heat, air is not touched
        water.elementOrbs = new int[]{5, 2, 0, 1};
        assertEquals(TreeDef.RESULT_OK, TreeDef.buy(water, water.coreLevels, heat));
        assertArrayEquals(new int[]{5, 0, 0, 1}, water.elementOrbs);
        assertEquals(TreeDef.RESULT_NO_ORBS, TreeDef.buy(water, water.coreLevels, embers), "Embers needs 2 water + 1 air");

        // every regular node of all three trees: own element is the bulk, extras are a small addition
        boolean sawMixed = false;
        for (TreeDef.Def d : new TreeDef.Def[]{CoreTree.DEF, WeaponTree.DEF, RuneTree.DEF}) {
            for (TreeDef.Node n : d.nodes) {
                if (n.costPower > 0) {
                    assertEquals(0, n.costOwn, n.id + ": power capstones cost no own orbs");
                    assertEquals(0, TreeDef.totalElementCost(fire, n), n.id);
                    assertFalse(n.hasExtraCost(), n.id);
                    continue;
                }
                int extra = 0;
                for (int v : n.costExtra) extra += v;
                if (extra > 0) sawMixed = true;
                assertTrue(n.costOwn > extra, n.id + ": the own element must be the bulk of the price");
                assertTrue(extra <= 1, n.id + ": at most a little (1 orb) of another element");
                assertTrue(n.costOwn > 0, n.id + ": regular nodes always cost own-element orbs");
                int[] vec = TreeDef.costVector(fire, n);
                assertEquals(n.costOwn, vec[0], n.id);
                assertEquals(extra, TreeDef.totalElementCost(fire, n) - n.costOwn, n.id);
                // an off-element price never asks for fire itself (fire is the own element in this check)
                assertEquals(0, n.costExtra[0], n.id + ": fire is the own element and must not be an extra");
            }
        }
        assertTrue(sawMixed, "several nodes should ask for a little of another element");
    }

    @Test
    void socketingAndUnsocketingSigils() {
        RunState run = new RunState();
        run.elementOrbs = new int[]{20, 0, 0, 5}; // fire + air for Embers / Blaze
        run.powerOrbs = 2;
        SigilData spark = sigil("spark", 10, 4, 6, 3, 8);
        SigilData coil = sigil("coil", 2, -2, 0, 1, 0);
        run.sigils.add(spark);
        run.sigils.add(coil);
        TreeDef.Node flameSocket = CoreTree.byId("socket_flame");
        TreeDef.Node sourceSocket = CoreTree.byId("socket_source");

        // a closed socket never takes a sigil
        assertFalse(CoreTree.socket(run, flameSocket, spark));
        assertNull(CoreTree.socketed(run, "socket_flame"));
        // open the flame branch up to its socket
        for (String id : new String[]{"flame_heat", "flame_embers", "flame_embers", "flame_blaze", "socket_flame"}) {
            assertEquals(CoreTree.RESULT_OK, CoreTree.buy(run, CoreTree.byId(id)), "buy " + id);
        }
        assertEquals(1, run.powerOrbs);
        assertEquals(2, CoreTree.freeSigils(run).size());

        assertTrue(CoreTree.socket(run, flameSocket, spark));
        assertTrue(CoreTree.isSocketed(run, spark));
        assertFalse(CoreTree.isSocketed(run, coil));
        assertEquals(spark, CoreTree.socketed(run, "socket_flame"));
        assertEquals(1, CoreTree.freeSigils(run).size());
        assertEquals(coil, CoreTree.freeSigils(run).get(0));
        assertEquals(1, CoreTree.socketedCount(run));

        // the same sigil cannot be placed twice; a still-closed socket rejects sigils too
        assertFalse(CoreTree.socket(run, flameSocket, spark));
        assertFalse(CoreTree.socket(run, sourceSocket, coil));
        // taking it out returns the sigil to the free pool
        assertEquals(spark, CoreTree.unsocket(run, "socket_flame"));
        assertNull(CoreTree.socketed(run, "socket_flame"));
        assertFalse(CoreTree.isSocketed(run, spark));
        assertEquals(2, CoreTree.freeSigils(run).size());
        assertNull(CoreTree.unsocket(run, "socket_flame"));
    }

    @Test
    void playerModsAggregateTreeAndOnlySocketedSigils() {
        RunState run = new RunState();
        run.coreLevels.put("flame_heat", 2);      // +10% damage
        run.coreLevels.put("flame_embers", 1);    // +10% burn
        run.coreLevels.put("source_well", 2);     // +12 hp, +8 mana
        run.coreLevels.put("source_flow", 1);     // +8% regen
        run.coreLevels.put("source_swift", 1);    // +6% cast speed
        run.coreLevels.put("form_span", 1);       // +4% radius
        run.coreLevels.put("form_thrift", 1);     // +3% cheaper mana
        SigilData spark = sigil("spark", 10, 4, 6, 3, 8);
        run.sigils.add(spark);

        // a forged but not socketed sigil does nothing
        PlayerMods treeOnly = PlayerMods.compute(run);
        assertEquals(10f, treeOnly.damagePct);
        assertEquals(10f, treeOnly.burnPct);
        assertEquals(12f, treeOnly.maxHp);
        assertEquals(8f, treeOnly.maxMana);
        assertEquals(8f, treeOnly.manaRegenPct);
        assertEquals(6f, treeOnly.castSpeedPct);
        assertEquals(4f, treeOnly.radiusPct);
        assertEquals(3f, treeOnly.manaCostPct);

        run.coreLevels.put("socket_flame", 1);
        // socket is open but empty: still tree only
        assertEquals(10f, PlayerMods.compute(run).damagePct);
        assertTrue(CoreTree.socket(run, CoreTree.byId("socket_flame"), spark));
        PlayerMods mods = PlayerMods.compute(run);
        assertEquals(20f, mods.damagePct);
        assertEquals(8f, mods.radiusPct);
        assertEquals(12f, mods.castSpeedPct);
        assertEquals(6f, mods.manaCostPct);
        assertEquals(18f, mods.burnPct);
        assertEquals(12f, mods.maxHp);
        assertEquals(8f, mods.maxMana);
        assertEquals(8f, mods.manaRegenPct);
        assertEquals(1.20f, mods.damageMul(), 1e-4f);
        assertEquals(1.08f, mods.radiusMul(), 1e-4f);
        assertEquals(1.12f, mods.castSpeedMul(), 1e-4f);
        assertEquals(0.94f, mods.manaCostMul(), 1e-4f);
        assertEquals(1.18f, mods.burnDurationMul(), 1e-4f);
        assertEquals(1.08f, mods.manaRegenMul(), 1e-4f);
        assertEquals(3.0f * 1.18f, mods.effectDuration("burn", 3.0f), 1e-4f);
        assertEquals(2.5f, mods.effectDuration("slow", 2.5f), 1e-4f, "only burn duration scales");

        // unsocketing removes the sigil bonuses again
        CoreTree.unsocket(run, "socket_flame");
        assertEquals(10f, PlayerMods.compute(run).damagePct);
        // a cracked sigil's flaw lowers the totals
        run.coreLevels.put("socket_form", 1);
        run.coreLevels.put("form_span", 2); // +8% radius
        SigilData flawed = sigil("coil", 0, -5, 0, 0, 0);
        run.sigils.add(flawed);
        assertTrue(CoreTree.socket(run, CoreTree.byId("socket_form"), flawed));
        PlayerMods withFlaw = PlayerMods.compute(run);
        assertEquals(3f, withFlaw.radiusPct);
    }

    @Test
    void multipliersClampExtremeAndNegativeTotals() {
        PlayerMods m = new PlayerMods();
        m.damagePct = -500f;
        m.radiusPct = -500f;
        m.castSpeedPct = -500f;
        m.manaCostPct = 500f;
        m.burnPct = -500f;
        m.manaRegenPct = -500f;
        assertEquals(0.2f, m.damageMul(), 1e-4f);
        assertEquals(0.35f, m.radiusMul(), 1e-4f);
        assertEquals(0.4f, m.castSpeedMul(), 1e-4f);
        assertEquals(0.35f, m.manaCostMul(), 1e-4f);
        assertEquals(0.25f, m.burnDurationMul(), 1e-4f);
        assertEquals(0.2f, m.manaRegenMul(), 1e-4f);
        // costs can never become free even with a huge discount
        m.manaCostPct = 99f;
        assertEquals(0.35f, m.manaCostMul(), 1e-4f);
    }

    @Test
    void coreTreeDefinitionsAreConsistent() {
        HashSet<String> ids = new HashSet<>();
        int[] perBranch = new int[CoreTree.BRANCHES];
        int sockets = 0;
        for (TreeDef.Node n : CoreTree.all()) {
            assertTrue(ids.add(n.id), "duplicate node id " + n.id);
            assertNotNull(CoreTree.byId(n.id));
            assertTrue(n.branch >= 0 && n.branch < CoreTree.BRANCHES);
            assertTrue(n.tier >= 1 && n.tier <= 4);
            perBranch[n.branch]++;
            assertTrue(n.costOwn > 0 || n.costPower > 0, n.id + " must cost something");
            assertTrue(n.maxLevel >= 1);
            assertTrue(n.nameKey.startsWith("tree.") && n.descKey.startsWith("tree."));
            if (CoreTree.ROOT.equals(n.parent)) {
                assertEquals(1, n.tier, n.id + " only tier 1 may hang off the root");
                assertEquals(0, n.parentLevel);
            } else {
                TreeDef.Node p = CoreTree.byId(n.parent);
                assertNotNull(p, n.id + " parent must exist");
                assertEquals(p.tier + 1, n.tier, n.id + " tier must follow its parent");
                assertTrue(n.parentLevel >= 1 && n.parentLevel <= p.maxLevel, n.id + " parent level must be reachable");
            }
            if (n.socket) {
                sockets++;
                assertEquals(1, n.maxLevel);
                assertEquals(1, n.costPower, "sockets cost orbs of power");
                assertEquals(0, n.costOwn);
                assertFalse(n.hasExtraCost(), n.id + ": sockets cost only an orb of power");
                assertEquals(0, n.stats.length);
                assertEquals(4, n.tier, "sockets sit at the branch ends");
            } else {
                assertEquals(0, n.costPower, "regular nodes cost elemental orbs");
                assertTrue(n.costOwn > 0, n.id + ": regular nodes cost own-element orbs");
                assertEquals(n.stats.length, n.perLevel.length);
                assertTrue(n.stats.length >= 1, n.id + " must grant at least one stat");
                for (String stat : n.stats) assertTrue(CoreTree.statIndex(stat) >= 0, "unknown stat " + stat);
                for (float v : n.perLevel) assertTrue(v > 0f, n.id + " effect values are positive (flaws come from sigils)");
            }
        }
        assertEquals(12, CoreTree.all().length);
        for (int b = 0; b < CoreTree.BRANCHES; b++) assertEquals(4, perBranch[b], "branch " + b + " node count");
        assertEquals(3, sockets, "one sigil socket per branch");
        assertEquals(CoreTree.STAT_IDS.length, CoreTree.STAT_FLAT.length);
        // the 5 sigil stats map onto the first five tree stats in the same order
        for (int i = 0; i < SigilForms.STAT_COUNT; i++) {
            assertEquals(SigilForms.STAT_IDS[i], CoreTree.STAT_IDS[i]);
            assertFalse(CoreTree.STAT_FLAT[i], "sigil stat " + i + " is a percentage");
        }
    }

    @Test
    void coreTreeTextsExistInBothLanguages() {
        String[] fixed = {
                "tree.core.title", "tree.tab.core", "tree.tab.weapon", "tree.tab.runes",
                "tree.wallet.power", "tree.sigils.count", "tree.summary", "tree.summary.hint",
                "tree.branch.flame", "tree.branch.source", "tree.branch.form", "tree.level", "tree.socketType",
                "tree.socket.desc", "tree.socketActive", "tree.need", "tree.effect.delta", "tree.effect.max",
                "tree.cost.label", "tree.cost.mixed", "tree.cost.orbs", "tree.cost.power",
                "tree.btn.upgrade", "tree.btn.open", "tree.btn.max", "tree.btn.locked", "tree.btn.noOrbs",
                "tree.btn.unsocket", "tree.freeSigils",
                "tree.tab.summary", "tree.tab.core", "tree.tab.weapon", "tree.tab.runes", "hud.trees",
                "slots.slotSpell", "slots.slotRune", "slots.mana1", "slots.mana2", "slots.inslot", "slots.toast.set",
                "slots.empty", "slots.emptySpell", "slots.emptyRune",
                "tree.noFreeSigils", "tree.root.name", "tree.root.desc", "tree.toast.bought", "tree.toast.max",
                "tree.toast.locked", "tree.toast.noOrbs", "tree.toast.socketed", "tree.toast.unsocketed",
                "tree.toast.socketTaken", "pause.tree", "act.tree", "prop.altar.name", "prop.altar.chosen", "act.altar",
                "hero.title", "hero.slots", "hero.gear", "hero.bag", "seal.btn.cognize",
                "dlg.director.tree.t", "dlg.director.tree.1", "dlg.director.tree.2"
        };
        for (String lang : new String[]{"ru", "en"}) {
            JsonValue root = readJson("/i18n/" + lang + ".json");
            for (String k : fixed) need(root, lang, k);
            for (String stat : CoreTree.STAT_IDS) {
                need(root, lang, "tree.stat." + stat, "tree.short." + stat);
            }
            for (String b : CoreTree.BRANCH_NAME_KEYS) need(root, lang, b);
            for (TreeDef.Node n : CoreTree.all()) need(root, lang, n.nameKey, n.descKey);
            assertTrue(root.get("tree.effect.delta").asString().contains("{2}"));
            assertTrue(root.get("tree.need").asString().contains("{1}"));
            assertTrue(root.get("dlg.director.tree.3") == null, "director tree topic has exactly two pages");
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
        try (java.io.InputStream in = CoreTreeTest.class.getResourceAsStream(resource)) {
            assertNotNull(in, "missing resource " + resource);
            try (java.util.Scanner sc = new java.util.Scanner(in, java.nio.charset.StandardCharsets.UTF_8.name()).useDelimiter("\\A")) {
                return new com.badlogic.gdx.utils.JsonReader().parse(sc.hasNext() ? sc.next() : "");
            }
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }
}
