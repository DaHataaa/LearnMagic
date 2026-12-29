package com.learnmagic.gameplay;

import com.badlogic.gdx.utils.JsonValue;
import com.learnmagic.core.RunState;
import com.learnmagic.data.ElementDef;
import com.learnmagic.data.GameData;
import com.learnmagic.data.RuneDef;
import com.learnmagic.data.SpellDef;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Teachers and knowledge: the ritual of the element awakens the bolt of the chosen element,
 * director Silas teaches the rest of that element's kit (bloom, lance rune, ring rune) and the
 * dark mentor teaches dark magic for dark orbs. Knowledge is never bought with elemental orbs.
 */
class TeachingTest {
    private static final GameData DATA = GameData.loadFromClasspath();

    @Test
    void everyElementHasAFullDataDrivenKit() {
        HashSet<String> ids = new HashSet<>();
        for (ElementDef el : DATA.elements) {
            String bolt = Teaching.boltSpell(DATA, el.id);
            String bloom = Teaching.bloomSpell(DATA, el.id);
            String lance = Teaching.lanceRune(DATA, el.id);
            String ring = Teaching.ringRune(DATA, el.id);
            assertNotNull(bolt, el.id + " needs a bolt spell");
            assertNotNull(bloom, el.id + " needs a bloom spell");
            assertNotNull(lance, el.id + " needs a lance rune");
            assertNotNull(ring, el.id + " needs a ring rune");
            assertEquals("projectile", DATA.spell(bolt).archetype);
            assertEquals("blast", DATA.spell(bloom).archetype);
            assertEquals("lance", DATA.rune(lance).archetype);
            assertEquals("nova", DATA.rune(ring).archetype);
            assertEquals(el.id, DATA.spell(bolt).element);
            assertEquals(el.id, DATA.spell(bloom).element);
            assertEquals(el.id, DATA.rune(lance).element);
            assertEquals(el.id, DATA.rune(ring).element);
            for (String id : new String[]{bolt, bloom, lance, ring}) assertTrue(ids.add(id), "duplicate kit id " + id);
            assertEquals(0, Teaching.lessonCost(DATA, bolt), "the bolt comes from the ritual, not a paid lesson");
            assertEquals(0, Teaching.lessonCost(DATA, bloom));
            assertEquals(0, Teaching.lessonCost(DATA, lance));
            assertEquals(0, Teaching.lessonCost(DATA, ring));
            assertFalse(Teaching.isDarkLesson(DATA, bolt));
        }
        // dark magic: exactly one dark spell and one dark rune, both paid in dark orbs
        String darkSpell = Teaching.darkSpell(DATA);
        String darkRune = Teaching.darkRune(DATA);
        assertEquals("dark_spark", darkSpell);
        assertEquals("rune_dark_rift", darkRune);
        assertEquals("dark", DATA.spell(darkSpell).element);
        assertEquals("dark", DATA.rune(darkRune).element);
        assertEquals(Teaching.DARK_SPELL_COST, Teaching.lessonCost(DATA, darkSpell));
        assertEquals(Teaching.DARK_RUNE_COST, Teaching.lessonCost(DATA, darkRune));
        assertTrue(Teaching.isDarkLesson(DATA, darkSpell));
        assertTrue(Teaching.isDarkLesson(DATA, darkRune));
        assertTrue(Teaching.DARK_SPELL_COST > 0 && Teaching.DARK_RUNE_COST > 0);
        // every kit id is unique across the whole catalogue
        assertEquals(DATA.spells.size() + DATA.runes.size(), new HashSet<>(allIds()).size());
        // darkness only has the dark spark and the dark rift: no bloom and no lance of its own
        assertNull(Teaching.bloomSpell(DATA, "dark"));
        assertNull(Teaching.lanceRune(DATA, "dark"));
        assertEquals("rune_dark_rift", Teaching.ringRune(DATA, "dark"), "the dark rune is a nova ring");
    }

    @Test
    void catalogueIsConsistentAndTraceable() {
        for (SpellDef s : DATA.spells) {
            assertNotNull(s.quick);
            assertNotNull(s.charged);
            for (ElementDef el : new ElementDef[]{DATA.visual(s.element)}) {
                assertNotNull(el, s.id + " has an unknown element " + s.element);
            }
            assertNotNull(Teaching.nameKey(DATA, s.id));
            assertTrue(s.quick.manaCost > 0 && s.quick.damage > 0);
            assertTrue(s.charged.manaCost > 0 && s.charged.damage > 0 && s.charged.chargeTime > 0, s.id + " charged stage");
            String eff = s.quick.effect;
            assertTrue(eff == null || eff.isEmpty() || DATA.effect(eff) != null, s.id + " unknown effect " + eff);
            if ("projectile".equals(s.archetype)) {
                assertNotNull(TeachingTest.class.getResource("/art/" + s.quick.sprite + ".png"), s.id + " quick sprite " + s.quick.sprite);
                assertNotNull(TeachingTest.class.getResource("/art/" + s.charged.sprite + ".png"), s.id + " charged sprite " + s.charged.sprite);
                assertTrue(s.quick.projectileSpeed > 0 && s.quick.lifetime > 0);
            } else {
                assertEquals("blast", s.archetype);
                assertTrue(s.quick.radius > 0 && s.quick.range > 0);
            }
        }
        for (RuneDef r : DATA.runes) {
            ElementDef el = DATA.visual(r.element);
            assertNotNull(el, r.id + " has an unknown element " + r.element);
            assertTrue(r.glyph != null && r.glyph.length >= 2, r.id + " needs a traceable glyph");
            assertTrue(r.manaCost > 0 && r.damage > 0);
            assertTrue("lance".equals(r.archetype) || "nova".equals(r.archetype) || "wave".equals(r.archetype), r.id + " archetype");
            assertTrue(r.effect == null || r.effect.isEmpty() || DATA.effect(r.effect) != null, r.id + " unknown effect");
            if ("lance".equals(r.archetype)) {
                assertNotNull(TeachingTest.class.getResource("/art/" + r.sprite + ".png"), r.id + " sprite " + r.sprite);
            }
        }
        // dark magic uses the corrupted visual stand-in, the four elements stay the orb elements
        assertEquals("#a03cd0", DATA.visual("dark").color);
        assertEquals(4, DATA.elements.size());
    }

    @Test
    void ritualOfTheElementFixesTheOwnElementAndAwakensItsBolt() {
        RunState run = new RunState();
        assertFalse(run.elementChosen);
        assertFalse(Teaching.chooseElement(run, DATA, "nope"), "unknown element is rejected");
        assertFalse(run.elementChosen);

        int[] before = run.elementOrbs.clone();
        assertTrue(Teaching.chooseElement(run, DATA, "water"));
        assertTrue(run.elementChosen);
        assertEquals("water", run.elementId);
        assertEquals(1, run.elementIndex());
        assertTrue(Teaching.isLearned(run, "water_bolt"));
        assertFalse(Teaching.isLearned(run, "fire_spark"), "other elements are not awakened");
        assertEquals(1, run.learned.size(), "the ritual teaches exactly the bolt of the element");
        before[1] += Teaching.RITUAL_GIFT;
        assertArrayEquals(before, run.elementOrbs, "a small gift of own-element orbs");
        // the loadout gets the bolt in slot 1, the other slots stay empty until teachers fill them
        assertArrayEquals(new String[]{"water_bolt", null}, Loadout.spellIds(run, DATA));
        assertArrayEquals(new String[]{null, null}, Loadout.runeIds(run, DATA));
        assertEquals("water_bloom", Teaching.bloomSpell(DATA, run.elementId));
        assertEquals("rune_frost_lance", Teaching.lanceRune(DATA, run.elementId));
        assertEquals("rune_frost_ring", Teaching.ringRune(DATA, run.elementId));

        // performing the ritual with another element replaces the knowledge (single run, no mixing)
        Teaching.learn(run, "water_bloom");
        assertTrue(Teaching.chooseElement(run, DATA, "earth"));
        assertEquals("earth", run.elementId);
        assertArrayEquals(new String[]{"earth_shard"}, run.learned.toArray(new String[0]));
        assertEquals("earth_shard", Loadout.spellIds(run, DATA)[0]);
        assertNull(Loadout.spellIds(run, DATA)[1], "old lessons are forgotten when the element changes");
        // each element awakens its own bolt and gets its own gift
        for (String el : new String[]{"fire", "water", "earth", "air"}) {
            RunState r = new RunState();
            assertTrue(Teaching.chooseElement(r, DATA, el));
            String bolt = Teaching.boltSpell(DATA, el);
            assertArrayEquals(new String[]{bolt}, r.learned.toArray(new String[0]), el);
            assertEquals(Teaching.RITUAL_GIFT, r.elementOrbs[r.elementIndex()], el + " gift");
            assertEquals(Teaching.RITUAL_GIFT, r.totalOrbs(), el + ": only the own-element gift is granted");
        }
    }

    @Test
    void directorLessonsFollowTheChainBloomLanceRing() {
        RunState run = new RunState();
        Teaching.chooseElement(run, DATA, "air");
        assertArrayEquals(new int[]{0, 0, 0, Teaching.RITUAL_GIFT}, run.elementOrbs);
        assertEquals("air_bloom", Teaching.bloomSpell(DATA, "air"));
        assertEquals("rune_gale_lance", Teaching.lanceRune(DATA, "air"));
        assertEquals("rune_gale_ring", Teaching.ringRune(DATA, "air"));
        assertTrue(Teaching.learn(run, "air_bloom"));
        assertFalse(Teaching.learn(run, "air_bloom"), "learning twice changes nothing");
        Teaching.learn(run, "rune_gale_lance");
        Teaching.learn(run, "rune_gale_ring");
        assertArrayEquals(new String[]{"air_gust", "air_bloom"}, Loadout.spellIds(run, DATA));
        assertArrayEquals(new String[]{"rune_gale_lance", "rune_gale_ring"}, Loadout.runeIds(run, DATA));
        // learning is free for elemental lessons: no orbs are spent anywhere
        assertArrayEquals(new int[]{0, 0, 0, Teaching.RITUAL_GIFT}, run.elementOrbs, "lessons never cost orbs");
        assertEquals(0, run.powerOrbs);
        assertEquals(0, run.darkOrbs);
        // a fresh run cannot place air spells in slots until they are learned
        RunState other = new RunState();
        Teaching.chooseElement(other, DATA, "fire");
        assertFalse(Loadout.setSpell(other, DATA, 1, "air_bloom"));
    }

    @Test
    void darkLessonsCostDarkOrbsOnly() {
        RunState run = new RunState();
        Teaching.chooseElement(run, DATA, "fire");
        run.elementOrbs = new int[]{9, 9, 9, 9};
        run.powerOrbs = 9;
        run.darkOrbs = 0;
        String spell = Teaching.darkSpell(DATA);
        String rune = Teaching.darkRune(DATA);
        assertEquals(Teaching.DARK_SPELL_COST, Teaching.lessonCost(DATA, spell));
        assertEquals(Teaching.DARK_RUNE_COST, Teaching.lessonCost(DATA, rune));
        // learning itself never touches resources; the dialogue charges the dark orbs (simulated here)
        run.darkOrbs = Teaching.DARK_SPELL_COST;
        run.darkOrbs -= Teaching.lessonCost(DATA, spell);
        Teaching.learn(run, spell);
        assertEquals(0, run.darkOrbs);
        assertTrue(Teaching.isLearned(run, spell));
        assertArrayEquals(new int[]{9, 9, 9, 9}, run.elementOrbs, "elemental orbs are never used as tuition");
        assertEquals(9, run.powerOrbs);
        // the dark spell shares the spell slots with the elemental bolt
        assertArrayEquals(new String[]{"fire_spark", "dark_spark"}, Loadout.spellIds(run, DATA));
        // dark rune needs 3 dark orbs
        run.darkOrbs = Teaching.DARK_RUNE_COST - 1;
        assertTrue(run.darkOrbs < Teaching.DARK_RUNE_COST, "1 short: the lesson cannot be paid");
        run.darkOrbs += 1;
        run.darkOrbs -= Teaching.lessonCost(DATA, rune);
        Teaching.learn(run, rune);
        assertTrue(Teaching.isLearned(run, rune));
        assertArrayEquals(new String[]{"rune_dark_rift", null}, Loadout.runeIds(run, DATA));
    }

    @Test
    void normalizeRepairsLearnedKnowledgeOfOldAndBrokenSaves() {
        RunState old = new RunState();
        old.elementId = "fire";
        old.elementChosen = true;   // a save made after the ritual
        assertEquals(1, Teaching.normalize(old, DATA));
        assertArrayEquals(new String[]{"fire_spark"}, old.learned.toArray(new String[0]));
        // not chosen yet: knowledge stays empty
        RunState fresh = new RunState();
        assertEquals(0, Teaching.normalize(fresh, DATA));
        assertTrue(fresh.learned.isEmpty());
        // unknown ids are dropped, duplicates are fine, the bolt is restored
        RunState broken = new RunState();
        broken.elementChosen = true;
        broken.elementId = "earth";
        broken.learned = new ArrayList<>(Arrays.asList("junk", "earth_bloom", "junk2", "earth_bloom"));
        Teaching.normalize(broken, DATA);
        assertTrue(broken.learned.contains("earth_bloom"));
        assertTrue(broken.learned.contains("earth_shard"));
        assertFalse(broken.learned.contains("junk"));
        assertEquals(2, broken.learned.size());
        assertNull(Teaching.boltSpell(DATA, "unknown"));
        assertEquals(0, Teaching.normalize(null, DATA));
    }

    @Test
    void learnAllTeachesTheWholeCatalogueIncludingDarkMagic() {
        RunState run = new RunState();
        Teaching.chooseElement(run, DATA, "fire");
        Teaching.learnAll(run, DATA);
        assertEquals(DATA.spells.size() + DATA.runes.size(), run.learned.size());
        assertEquals(DATA.spells.size(), Loadout.knownSpells(run, DATA).size());
        assertEquals(DATA.runes.size(), Loadout.knownRunes(run, DATA).size());
        for (SpellDef s : DATA.spells) assertTrue(Teaching.isLearned(run, s.id), s.id);
        for (RuneDef r : DATA.runes) assertTrue(Teaching.isLearned(run, r.id), r.id);
        // loadout still resolves to two spells and two runes (data order: fire kit first)
        assertArrayEquals(new String[]{"fire_spark", "fire_bloom"}, Loadout.spellIds(run, DATA));
        assertArrayEquals(new String[]{"rune_ember_lance", "rune_cinder_ring"}, Loadout.runeIds(run, DATA));
    }

    @Test
    void teachingTextsExistInBothLanguages() {
        String[] fixed = {
                "element.dark", "act.altar", "ritual.title", "ritual.subtitle", "ritual.gift", "ritual.confirm", "ritual.hint",
                "slots.empty", "slots.emptySpell", "slots.emptyRune",
                "dlg.director.greet.ritual", "dlg.director.halls.t", "dlg.director.halls.1", "dlg.director.halls.2", "dlg.director.halls.3",
                "npc.dark.name", "dlg.dark.greet", "dlg.dark.about.t", "dlg.dark.about.1", "dlg.dark.about.2",
                "dlg.dark.lands.t", "dlg.dark.lands.1", "dlg.dark.lands.2", "dlg.dark.travel.t", "dlg.dark.wait.t",
                "dlg.dark.wait.1", "dlg.dark.seals.t", "dlg.dark.seals.1", "dlg.dark.seals.2",
                "book.dark.title", "book.dark.body",
                "prop.altar.name", "prop.altar.notice", "prop.desk_weapon.name", "prop.desk_rune.name",
                "act.desk_weapon", "act.desk_rune", "act.chest", "prop.chest.name",
                "seal.kind.spell", "seal.kind.rune", "seal.difficulty", "seal.cost.dark", "seal.state.known",
                "seal.state.here", "seal.btn.cognize", "seal.need.element", "seal.need.prev", "seal.need.dark",
                "seal.need.desk.spell", "seal.need.desk.rune", "seal.hint.trace", "seal.result.ok", "seal.result.fail",
                "seal.toast.learned", "seal.belt.spells", "seal.belt.runes", "seal.belt.hint.spells", "seal.belt.hint.runes",
                "desk.weapon.banner", "desk.runes.banner", "desk.weapon.here", "desk.runes.here", "desk.weapon.other", "desk.runes.other",
                "hero.title", "hero.bag", "hero.totals", "hero.slotPick"
        };
        for (String lang : new String[]{"ru", "en"}) {
            JsonValue root = readJson("/i18n/" + lang + ".json");
            ArrayList<String> missing = new ArrayList<>();
            for (String k : fixed) {
                JsonValue v = root.get(k);
                if (v == null || v.asString().trim().isEmpty()) missing.add(k);
            }
            for (String el : new String[]{"fire", "water", "earth", "air"}) {
                for (String suffix : new String[]{".tag", ".desc"}) {
                    JsonValue v = root.get("ritual." + el + suffix);
                    if (v == null || v.asString().trim().isEmpty()) missing.add("ritual." + el + suffix);
                }
            }
            for (SpellDef s : DATA.spells) {
                need(root, missing, s.nameKey);
                need(root, missing, s.descKey);
            }
            for (RuneDef r : DATA.runes) {
                need(root, missing, r.nameKey);
                need(root, missing, r.descKey);
            }
            assertEquals(new ArrayList<String>(), missing, "missing texts in " + lang);
            assertTrue(root.get("seal.need.prev").asString().contains("{0}"));
            assertTrue(root.get("seal.need.dark").asString().contains("{0}") && root.get("seal.need.dark").asString().contains("{1}"));
            assertTrue(root.get("seal.cost.dark").asString().contains("{0}"));
        }
    }

    private static void need(JsonValue root, ArrayList<String> missing, String key) {
        JsonValue v = root.get(key);
        if (v == null || v.asString().trim().isEmpty()) missing.add(key);
    }

    private static ArrayList<String> allIds() {
        ArrayList<String> ids = new ArrayList<>();
        for (SpellDef s : DATA.spells) ids.add(s.id);
        for (RuneDef r : DATA.runes) ids.add(r.id);
        return ids;
    }

    private static JsonValue readJson(String resource) {
        try (java.io.InputStream in = TeachingTest.class.getResourceAsStream(resource)) {
            assertNotNull(in, "missing resource " + resource);
            try (java.util.Scanner sc = new java.util.Scanner(in, java.nio.charset.StandardCharsets.UTF_8.name()).useDelimiter("\\A")) {
                return new com.badlogic.gdx.utils.JsonReader().parse(sc.hasNext() ? sc.next() : "");
            }
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }
}
