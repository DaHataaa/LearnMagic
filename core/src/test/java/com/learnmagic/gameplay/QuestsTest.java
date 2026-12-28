package com.learnmagic.gameplay;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.learnmagic.core.RunState;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Quest progress logic + dialogue/i18n consistency checks. */
class QuestsTest {

    @Test
    void firstStepsFollowRunState() {
        RunState run = new RunState();
        Quests.Def q = Quests.def(Quests.FIRST_STEPS);
        assertNotNull(q);
        assertEquals(3, q.steps.length);
        assertFalse(Quests.isActive(run, Quests.FIRST_STEPS));
        assertFalse(Quests.readyToReport(run, q), "nothing done yet");

        Quests.start(run, Quests.FIRST_STEPS);
        assertTrue(Quests.isActive(run, Quests.FIRST_STEPS));
        assertFalse(Quests.stepDone(run, q.steps[0]));

        run.elementOrbs[0] = 2;
        assertFalse(Quests.stepDone(run, q.steps[0]), "2 orbs are not enough");
        run.elementOrbs[2] = 1;
        assertTrue(Quests.stepDone(run, q.steps[0]), "3 orbs of any elements count");
        assertFalse(Quests.readyToReport(run, q));

        SigilData s = new SigilData();
        s.formId = "spark";
        run.sigils.add(s);
        assertTrue(Quests.stepDone(run, q.steps[1]));
        assertTrue(Quests.readyToReport(run, q), "orbs + sigil = ready to report");
        assertFalse(Quests.stepDone(run, q.steps[2]), "report flag is set only by the dialogue");

        run.setFlag(Quests.FLAG_FS_REPORT);
        assertTrue(Quests.stepDone(run, q.steps[2]));
        assertEquals(3, Quests.stepsDone(run, q));
    }

    @Test
    void rewardCompletesQuestOnce() {
        RunState run = new RunState();
        run.setFlag(Quests.FLAG_FS_REPORT);
        assertNull(run.questsDone.size() > 0 ? "x" : null);
        Quests.start(run, Quests.FIRST_STEPS);
        Quests.complete(run, Quests.FIRST_STEPS);
        assertFalse(Quests.isActive(run, Quests.FIRST_STEPS));
        assertTrue(Quests.isDone(run, Quests.FIRST_STEPS));
        String[] notice = Quests.applyReward(run, Quests.FIRST_STEPS);
        assertNotNull(notice);
        assertEquals(1, run.powerOrbs);
        // re-accepting a finished quest must not restart it
        Quests.start(run, Quests.FIRST_STEPS);
        assertFalse(Quests.isActive(run, Quests.FIRST_STEPS));
    }

    @Test
    void flagsVisitedAndTotalsWork() {
        RunState run = new RunState();
        assertFalse(run.hasFlag("a"));
        run.setFlag("a");
        run.setFlag("a");
        assertTrue(run.hasFlag("a"));
        assertEquals(1, run.flags.size());
        assertFalse(run.visited("forge"));
        run.visit("forge");
        run.visit("forge");
        assertTrue(run.visited("forge"));
        assertEquals(1, run.visited.size());
        assertEquals(0, run.totalOrbs());
        run.elementOrbs = new int[]{1, 2, 3, 4};
        assertEquals(10, run.totalOrbs());
    }

    @Test
    void dialogueAndQuestKeysExistInBothLanguages() {
        for (String lang : new String[]{"ru", "en"}) {
            JsonValue root = new JsonReader().parse(read("/i18n/" + lang + ".json"));
            // common
            need(root, lang, "dlg.leave", "pause.journal", "dlg.journal.title", "dlg.journal.close");
            // per-NPC greetings + topics
            for (String npc : new String[]{"merchant", "smith", "villager", "librarian", "trainer"}) {
                need(root, lang, "dlg." + npc + ".greet");
            }
            need(root, lang, "dlg.director.greet.new", "dlg.director.greet.active", "dlg.director.greet.ready",
                    "dlg.director.greet.done");
            prefix(root, lang, "dlg.director.task", 3, true);
            prefix(root, lang, "dlg.director.report", 2, true);
            need(root, lang, "dlg.director.remind.t");
            prefix(root, lang, "dlg.director.remind.orbs", 2, false);
            prefix(root, lang, "dlg.director.remind.sigil", 2, false);
            prefix(root, lang, "dlg.director.remind.ready", 2, false);
            prefix(root, lang, "dlg.director.school", 2, true);
            prefix(root, lang, "dlg.director.sigils", 2, true);
            prefix(root, lang, "dlg.merchant.town", 2, true);
            prefix(root, lang, "dlg.merchant.advice", 2, true);
            prefix(root, lang, "dlg.merchant.task", 2, true);
            prefix(root, lang, "dlg.smith.how", 3, true);
            need(root, lang, "dlg.smith.mysigil.1", "dlg.smith.mysigil.good", "dlg.smith.mysigil.low");
            prefix(root, lang, "dlg.villager.life", 2, true);
            prefix(root, lang, "dlg.villager.tips", 2, true);
            prefix(root, lang, "dlg.librarian.read", 2, true);
            prefix(root, lang, "dlg.librarian.sigils", 2, true);
            prefix(root, lang, "dlg.trainer.train", 2, true);
            prefix(root, lang, "dlg.trainer.sigils", 1, true);
            // quests
            need(root, lang, "quest.rewardTitle", "quest.reward.first_steps", "dlg.journal.noquests", "dlg.journal.nosigils");
            for (Quests.Def q : Quests.all()) {
                need(root, lang, q.titleKey, q.summaryKey, q.rewardKey);
                for (Quests.Step st : q.steps) need(root, lang, st.textKey, st.hintKey);
            }
        }
    }

    private static void prefix(JsonValue root, String lang, String prefix, int lines, boolean withTitle) {
        if (withTitle) need(root, lang, prefix + ".t");
        for (int i = 1; i <= lines; i++) need(root, lang, prefix + "." + i);
    }

    private static void need(JsonValue root, String lang, String... keys) {
        for (String k : keys) {
            JsonValue v = root.get(k);
            assertNotNull(v, "missing i18n key in " + lang + ": " + k);
            assertTrue(v.asString().trim().length() > 0, "empty i18n value in " + lang + ": " + k);
            assertFalse(v.asString().equals(k), "untranslated key in " + lang + ": " + k);
        }
    }

    private static String read(String resource) {
        try (InputStream in = QuestsTest.class.getResourceAsStream(resource)) {
            assertNotNull(in, "missing resource " + resource);
            try (Scanner sc = new Scanner(in, StandardCharsets.UTF_8.name()).useDelimiter("\\A")) {
                return sc.hasNext() ? sc.next() : "";
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
