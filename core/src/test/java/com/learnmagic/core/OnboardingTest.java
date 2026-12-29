package com.learnmagic.core;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.learnmagic.data.GameData;
import com.learnmagic.data.RuneDef;
import com.learnmagic.data.SpellDef;
import com.learnmagic.gameplay.Quests;
import com.learnmagic.gameplay.Teaching;
import com.learnmagic.town.TownDialogues;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Scanner;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Start-to-finish onboarding of a new run: the very first step is always the ritual of the
 * element (no quests, no clearing, no training hall before it), the director only hands out
 * the first quest after the ritual, and every text the player meets on the way exists in both
 * languages with matching placeholders.
 */
class OnboardingTest {
    private static final GameData DATA = GameData.loadFromClasspath();
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\d+\\}");

    @Test
    void freshRunIsGuidedToTheRitualBeforeAnyQuest() {
        RunState run = new RunState();
        // brand-new run: nothing learned, no element, the director only reminds about the rune circle
        assertFalse(run.elementChosen);
        assertEquals(0, run.learned.size());
        assertEquals(TownDialogues.DIR_TASK_RITUAL, TownDialogues.directorTaskKind(run));
        // ... and the hero really has no spells before the ritual (the clearing / training stay closed)
        assertTrue(com.learnmagic.gameplay.Loadout.spellIds(run, DATA)[0] == null);
        assertTrue(com.learnmagic.gameplay.Loadout.runeIds(run, DATA)[0] == null);

        // the ritual wakes the bolt of the chosen element and nothing else can be cast yet
        assertTrue(Teaching.chooseElement(run, DATA, "water"));
        assertTrue(run.elementChosen);
        assertEquals("water", run.elementId);
        assertEquals(Teaching.RITUAL_GIFT, run.elementOrbs[1], "the ritual grants own-element orbs");
        assertEquals(1, run.learned.size());
        assertEquals(Teaching.boltSpell(DATA, "water"), run.learned.get(0));
        assertEquals(Teaching.boltSpell(DATA, "water"), com.learnmagic.gameplay.Loadout.spellIds(run, DATA)[0]);
        assertEquals(null, com.learnmagic.gameplay.Loadout.spellIds(run, DATA)[1], "the bloom spell is still a lesson away");
        assertEquals(null, com.learnmagic.gameplay.Loadout.runeIds(run, DATA)[0], "runes are still lessons away");

        // after the ritual the director offers the first quest
        assertEquals(TownDialogues.DIR_TASK_ACCEPT, TownDialogues.directorTaskKind(run));
        Quests.start(run, Quests.FIRST_STEPS);
        assertEquals(TownDialogues.DIR_TASK_NONE, TownDialogues.directorTaskKind(run), "no second copy of an active quest");
        Quests.complete(run, Quests.FIRST_STEPS);
        assertEquals(TownDialogues.DIR_TASK_NONE, TownDialogues.directorTaskKind(run), "a finished quest is never offered again");

        // unknown elements never count as a ritual
        RunState other = new RunState();
        assertFalse(Teaching.chooseElement(other, DATA, "dark"));
        assertFalse(other.elementChosen);
        assertEquals(TownDialogues.DIR_TASK_RITUAL, TownDialogues.directorTaskKind(other));
    }

    @Test
    void theThreeElementalLessonsThenUnlockTheWholeKit() {
        RunState run = new RunState();
        Teaching.chooseElement(run, DATA, "earth");
        String[] kit = {
                Teaching.bloomSpell(DATA, "earth"),
                Teaching.lanceRune(DATA, "earth"),
                Teaching.ringRune(DATA, "earth")
        };
        for (String id : kit) {
            assertNotNull(id);
            assertFalse(Teaching.isLearned(run, id));
            assertEquals(0, Teaching.lessonCost(DATA, id), "the director's lessons are free");
            assertTrue(Teaching.learn(run, id));
            assertTrue(Teaching.isLearned(run, id));
        }
        assertEquals(4, run.learned.size(), "bolt + bloom + lance + ring");
        String[] spells = com.learnmagic.gameplay.Loadout.spellIds(run, DATA);
        String[] runes = com.learnmagic.gameplay.Loadout.runeIds(run, DATA);
        assertEquals(Teaching.boltSpell(DATA, "earth"), spells[0]);
        assertEquals(Teaching.bloomSpell(DATA, "earth"), spells[1]);
        assertEquals(Teaching.lanceRune(DATA, "earth"), runes[0]);
        assertEquals(Teaching.ringRune(DATA, "earth"), runes[1]);
    }

    @Test
    void onboardingTextsExistInBothLanguages() {
        String[] fixed = {
                "dlg.director.ritual.1", "dlg.director.ritual.2", "dlg.director.greet.ritual",
                "dlg.director.task.t", "notice.ritual.first", "notice.ritual.training",
                "dlg.journal.noquests", "dlg.journal.noquests.ritual", "prop.altar.name",
                "dlg.dark.wait.t", "dlg.dark.wait.1", "update.idle"
        };
        for (String lang : new String[]{"ru", "en"}) {
            JsonValue root = readJson("/i18n/" + lang + ".json");
            List<String> missing = new ArrayList<>();
            for (String k : fixed) {
                JsonValue v = root.get(k);
                if (v == null || v.asString().trim().isEmpty()) missing.add(k);
            }
            assertEquals("", String.join(" ", missing), "missing onboarding texts in " + lang);
            String noQuests = root.get("dlg.journal.noquests.ritual").asString().toLowerCase();
            assertTrue(noQuests.contains("ритуал") || noQuests.contains("ritual"),
                    "the empty journal should point a fresh run to the ritual: " + noQuests);
            // the director's "what should I do" reminder before the ritual is about the rune circle
            String ritual = (root.get("dlg.director.ritual.1").asString() + " " + root.get("dlg.director.ritual.2").asString()).toLowerCase();
            assertTrue(ritual.contains("алтар") || ritual.contains("altar"), "the reminder should name the Altar of the Elements");
        }
    }

    @Test
    void russianAndEnglishSheetsHaveTheSameKeysAndPlaceholders() {
        JsonValue ru = readJson("/i18n/ru.json");
        JsonValue en = readJson("/i18n/en.json");
        Set<String> ruKeys = new TreeSet<>();
        Set<String> enKeys = new TreeSet<>();
        for (JsonValue c = ru.child; c != null; c = c.next) ruKeys.add(c.name);
        for (JsonValue c = en.child; c != null; c = c.next) enKeys.add(c.name);
        Set<String> onlyRu = new TreeSet<>(ruKeys);
        onlyRu.removeAll(enKeys);
        Set<String> onlyEn = new TreeSet<>(enKeys);
        onlyEn.removeAll(ruKeys);
        assertTrue(onlyRu.isEmpty(), "keys missing in en.json: " + onlyRu);
        assertTrue(onlyEn.isEmpty(), "keys missing in ru.json: " + onlyEn);

        List<String> badPlaceholders = new ArrayList<>();
        List<String> empty = new ArrayList<>();
        for (String k : ruKeys) {
            String a = ru.get(k).asString();
            String b = en.get(k).asString();
            if (a.trim().isEmpty() || b.trim().isEmpty()) empty.add(k);
            if (!placeholders(a).equals(placeholders(b))) badPlaceholders.add(k + " " + placeholders(a) + " vs " + placeholders(b));
        }
        assertEquals("", String.join(", ", empty), "empty texts");
        assertEquals("", String.join(", ", badPlaceholders), "placeholder mismatch between ru and en");
    }

    @Test
    void everySpellAndRuneHasNameAndDescriptionInBothLanguages() {
        JsonValue ru = readJson("/i18n/ru.json");
        JsonValue en = readJson("/i18n/en.json");
        List<String> missing = new ArrayList<>();
        for (SpellDef s : DATA.spells) {
            checkText(ru, en, s.nameKey, missing);
            checkText(ru, en, s.descKey, missing);
        }
        for (RuneDef r : DATA.runes) {
            checkText(ru, en, r.nameKey, missing);
            checkText(ru, en, r.descKey, missing);
        }
        assertEquals("", String.join(", ", missing));
    }

    private static void checkText(JsonValue ru, JsonValue en, String key, List<String> missing) {
        if (key == null) return;
        for (JsonValue sheet : new JsonValue[]{ru, en}) {
            JsonValue v = sheet.get(key);
            if (v == null || v.asString().trim().isEmpty()) missing.add(key);
        }
    }

    private static Set<String> placeholders(String s) {
        Set<String> out = new HashSet<>();
        Matcher m = PLACEHOLDER.matcher(s == null ? "" : s);
        while (m.find()) out.add(m.group());
        return out;
    }

    private static JsonValue readJson(String resource) {
        try (InputStream in = OnboardingTest.class.getResourceAsStream(resource)) {
            assertNotNull(in, "missing resource " + resource);
            try (Scanner sc = new Scanner(in, StandardCharsets.UTF_8.name()).useDelimiter("\\A")) {
                return new JsonReader().parse(sc.hasNext() ? sc.next() : "");
            }
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }
}
