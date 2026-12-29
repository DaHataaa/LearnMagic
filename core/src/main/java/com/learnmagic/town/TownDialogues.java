package com.learnmagic.town;

import com.learnmagic.core.LearnMagicGame;
import com.learnmagic.core.RunState;
import com.learnmagic.gameplay.Quests;
import com.learnmagic.gameplay.SigilData;
import com.learnmagic.gameplay.Teaching;
import com.learnmagic.i18n.Loc;

import java.util.ArrayList;

/**
 * Content of every Hearthglen conversation: per-NPC greeting (depends on the
 * current quest state), a list of topics with pages of lines, and dialogue
 * actions that change the run (accept / report a quest). All text lives in
 * assets/i18n; this class only wires topics, conditions and actions, so plots
 * can be rewritten in one place.
 *
 * NPC ids: director, merchant, smith, villager, librarian, trainer, dark.
 *
 * <p>Knowledge comes only from teachers: director Silas teaches the kit of the hero's own
 * element (bloom spell, lance rune, ring rune — one lesson after another), the hooded dark
 * mentor by the stairs teaches dark magic for dark orbs and opens the way to the dark lands.
 */
public final class TownDialogues {
    private TownDialogues() {
    }

    // =========================================================================
    // Greeting
    // =========================================================================

    public static String greetingKey(LearnMagicGame game, String npcId) {
        RunState run = game.run;
        if ("director".equals(npcId)) {
            if (!run.elementChosen) return "dlg.director.greet.ritual";
            Quests.Def q = Quests.def(Quests.FIRST_STEPS);
            if (Quests.isDone(run, Quests.FIRST_STEPS)) return "dlg.director.greet.done";
            if (Quests.isActive(run, Quests.FIRST_STEPS)) {
                return Quests.readyToReport(run, q) ? "dlg.director.greet.ready" : "dlg.director.greet.active";
            }
            return "dlg.director.greet.new";
        }
        return "dlg." + npcId + ".greet";
    }

    // =========================================================================
    // Topics
    // =========================================================================

    /** What the director's first topic ("What should I do?") does in the current run state. */
    public static final int DIR_TASK_RITUAL = 0, DIR_TASK_ACCEPT = 1, DIR_TASK_NONE = 2;

    /**
     * The very first step of every run is the ritual of the element, so before it the director
     * only reminds the hero about the rune circle and never hands out the first quest (the hero
     * would go to the clearing without a single spell). Once the element is chosen and the quest
     * is neither active nor done, the topic offers the first steps quest.
     */
    public static int directorTaskKind(RunState run) {
        if (run == null || !run.elementChosen) return DIR_TASK_RITUAL;
        if (Quests.isActive(run, Quests.FIRST_STEPS) || Quests.isDone(run, Quests.FIRST_STEPS)) return DIR_TASK_NONE;
        return DIR_TASK_ACCEPT;
    }

    public static ArrayList<DialogueBox.Option> options(LearnMagicGame game, String npcId) {
        ArrayList<DialogueBox.Option> list = new ArrayList<>();
        RunState run = game.run;
        Loc loc = game.loc;
        switch (npcId) {
            case "director": {
                Quests.Def q = Quests.def(Quests.FIRST_STEPS);
                boolean active = Quests.isActive(run, Quests.FIRST_STEPS);
                boolean done = Quests.isDone(run, Quests.FIRST_STEPS);
                int taskKind = directorTaskKind(run);
                if (taskKind == DIR_TASK_RITUAL) {
                    // the very first step of every run is the ritual of the element: no tasks before it
                    list.add(opt(loc, "dlg.director.task.t", "dlg.director.ritual", null));
                } else if (taskKind == DIR_TASK_ACCEPT) {
                    list.add(opt(loc, "dlg.director.task.t", "dlg.director.task", "accept_first"));
                } else if (active) {
                    if (Quests.readyToReport(run, q)) {
                        list.add(opt(loc, "dlg.director.report.t", "dlg.director.report", "report_first"));
                    }
                    String prefix;
                    if (Quests.stepDone(run, q.steps[0]) && Quests.stepDone(run, q.steps[1])) prefix = "dlg.director.remind.ready";
                    else if (Quests.stepDone(run, q.steps[0])) prefix = "dlg.director.remind.sigil";
                    else prefix = "dlg.director.remind.orbs";
                    list.add(opt(loc, "dlg.director.remind.t", prefix, null));
                }
                list.add(opt(loc, "dlg.director.school.t", "dlg.director.school", null));
                list.add(opt(loc, "dlg.director.sigils.t", "dlg.director.sigils", null));
                list.add(opt(loc, "dlg.director.tree.t", "dlg.director.tree", null));
                // lessons: the bolt comes from the ritual of the element, the rest is taught here
                if (run.elementChosen) {
                    String lesson = nextElementalLesson(game);
                    if (lesson != null) list.add(lessonOption(loc, game, lesson, false));
                }
                break;
            }
            case "merchant": {
                // opens Marta's shop counter
                list.add(new DialogueBox.Option("dlg.merchant.buy.t", new String[0], "open_shop"));
                if (Quests.isActive(run, Quests.FIRST_STEPS)) {
                    Quests.Def q = Quests.def(Quests.FIRST_STEPS);
                    if (!Quests.stepDone(run, q.steps[0])) {
                        list.add(opt(loc, "dlg.merchant.task.t", "dlg.merchant.task", null));
                    }
                }
                list.add(opt(loc, "dlg.merchant.town.t", "dlg.merchant.town", null));
                list.add(opt(loc, "dlg.merchant.advice.t", "dlg.merchant.advice", null));
                break;
            }
            case "smith": {
                list.add(opt(loc, "dlg.smith.how.t", "dlg.smith.how", null));
                if (run.sigils != null && !run.sigils.isEmpty()) {
                    SigilData s = run.sigils.get(run.sigils.size() - 1);
                    String line1 = loc.f("dlg.smith.mysigil.1",
                            loc.t("sigil.epithet." + s.epithetId()),
                            loc.t("sigil.form." + s.formId()),
                            loc.t("forge.grade." + s.grade()),
                            s.score);
                    String line2 = loc.t(s.grade() <= 1 ? "dlg.smith.mysigil.low" : "dlg.smith.mysigil.good");
                    list.add(new DialogueBox.Option("dlg.smith.mysigil.t", new String[]{line1, line2}, null, true));
                }
                break;
            }
            case "villager": {
                list.add(opt(loc, "dlg.villager.life.t", "dlg.villager.life", null));
                list.add(opt(loc, "dlg.villager.tips.t", "dlg.villager.tips", null));
                break;
            }
            case "librarian": {
                list.add(opt(loc, "dlg.librarian.read.t", "dlg.librarian.read", null));
                list.add(opt(loc, "dlg.librarian.sigils.t", "dlg.librarian.sigils", null));
                break;
            }
            case "trainer": {
                // opens the practice mode on the training dummy right in the hall
                list.add(new DialogueBox.Option("dlg.trainer.practice.t", new String[0], "start_training"));
                list.add(opt(loc, "dlg.trainer.train.t", "dlg.trainer.train", null));
                list.add(opt(loc, "dlg.trainer.sigils.t", "dlg.trainer.sigils", null));
                break;
            }
            case "dark": {
                // the dark mentor by the stairs: dark lands, dark magic lessons for dark orbs
                list.add(opt(loc, "dlg.dark.about.t", "dlg.dark.about", null));
                list.add(opt(loc, "dlg.dark.lands.t", "dlg.dark.lands", null));
                if (run.elementChosen) {
                    list.add(new DialogueBox.Option("dlg.dark.travel.t", new String[0], "travel_dark"));
                    String lesson = nextDarkLesson(game);
                    if (lesson != null) list.add(lessonOption(loc, game, lesson, true));
                } else {
                    list.add(opt(loc, "dlg.dark.wait.t", "dlg.dark.wait", null));
                }
                break;
            }
            default:
                break;
        }
        return list;
    }

    /** Next unlearned lesson of the director for the hero's own element: bloom -> lance -> ring. */
    private static String nextElementalLesson(LearnMagicGame game) {
        RunState run = game.run;
        String[] kit = {Teaching.bloomSpell(game.data, run.elementId), Teaching.lanceRune(game.data, run.elementId),
                Teaching.ringRune(game.data, run.elementId)};
        for (String id : kit) if (id != null && !Teaching.isLearned(run, id)) return id;
        return null;
    }

    /** Next unlearned dark lesson: dark spell -> dark rune. */
    private static String nextDarkLesson(LearnMagicGame game) {
        String[] kit = {Teaching.darkSpell(game.data), Teaching.darkRune(game.data)};
        for (String id : kit) if (id != null && !Teaching.isLearned(game.run, id)) return id;
        return null;
    }

    /** Lesson option: literal title with the spell / rune name (and the dark tuition), action "learn:<id>". */
    private static DialogueBox.Option lessonOption(Loc loc, LearnMagicGame game, String id, boolean dark) {
        String name = loc.t(Teaching.nameKey(game.data, id));
        int cost = Teaching.lessonCost(game.data, id);
        String prefix;
        if (dark) {
            prefix = "dlg.dark.lesson";
        } else if (Teaching.spellOrNull(game.data, id) != null) {
            prefix = "dlg.director.lesson.bloom";
        } else if (id.equals(Teaching.lanceRune(game.data, game.run.elementId))) {
            prefix = "dlg.director.lesson.lance";
        } else {
            prefix = "dlg.director.lesson.ring";
        }
        DialogueBox.Option o = opt(loc, "dlg.lesson.t", prefix, "learn:" + id);
        o.title = dark ? loc.f("dlg.dark.lesson.t", name, cost) : loc.f("dlg.lesson.t", name);
        return o;
    }

    private static DialogueBox.Option opt(Loc loc, String titleKey, String prefix, String action) {
        ArrayList<String> keys = new ArrayList<>();
        for (int i = 1; i <= 9; i++) {
            String k = prefix + "." + i;
            if (loc.t(k).equals(k)) break;
            keys.add(k);
        }
        return new DialogueBox.Option(titleKey, keys.toArray(new String[0]), action);
    }

    // =========================================================================
    // Actions
    // =========================================================================

    /** Outcome of a dialogue action: optional reward notice and/or a screen to open. */
    public static final class Result {
        public final String[] notice;
        public final String openScreen;
        /** Optional already-localized body of the notice (e.g. "Выучено: Огненный всполох"). */
        public final String noticeText;

        public Result(String[] notice, String openScreen) {
            this(notice, openScreen, null);
        }

        public Result(String[] notice, String openScreen, String noticeText) {
            this.notice = notice;
            this.openScreen = openScreen;
            this.noticeText = noticeText;
        }
    }

    /** Applies a dialogue action to the run. Returns null when nothing happened. */
    public static Result apply(LearnMagicGame game, String action) {
        if (action == null) return null;
        RunState run = game.run;
        if (action.startsWith("learn:")) {
            // teacher lesson: knowledge for free (director) or for dark orbs (dark mentor)
            String id = action.substring("learn:".length());
            if (!Teaching.exists(game.data, id)) return null;
            String name = game.loc.t(Teaching.nameKey(game.data, id));
            boolean dark = Teaching.isDarkLesson(game.data, id);
            String speaker = dark ? "npc.dark.name" : "npc.director.name";
            if (Teaching.isLearned(run, id)) {
                return new Result(new String[]{speaker, "dlg.learn.done"}, null, game.loc.f("dlg.learn.already", name));
            }
            int cost = Teaching.lessonCost(game.data, id);
            if (cost > 0 && run.darkOrbs < cost) {
                game.audio.play("ui_switch", 0.35f, 0.55f);
                return new Result(new String[]{speaker, "dlg.dark.need"}, null, game.loc.f("dlg.dark.need", name, cost, run.darkOrbs));
            }
            if (cost > 0) run.darkOrbs -= cost;
            Teaching.learn(run, id);
            game.audio.play("orb_power", 0.7f, dark ? 0.8f : 1.12f);
            return new Result(new String[]{speaker, "dlg.learn.done"}, null,
                    game.loc.f(dark ? "dlg.dark.learned" : "dlg.learn.done", name, cost));
        }
        switch (action) {
            case "accept_first": {
                if (directorTaskKind(run) != DIR_TASK_ACCEPT) return null;
                Quests.start(run, Quests.FIRST_STEPS);
                game.audio.play("ui_switch", 0.55f, 1.18f);
                return null;
            }
            case "report_first": {
                Quests.Def q = Quests.def(Quests.FIRST_STEPS);
                if (!Quests.isActive(run, Quests.FIRST_STEPS) || !Quests.readyToReport(run, q)) return null;
                run.setFlag(Quests.FLAG_FS_REPORT);
                Quests.complete(run, Quests.FIRST_STEPS);
                game.audio.play("orb_power", 0.7f, 1.0f);
                return new Result(Quests.applyReward(run, Quests.FIRST_STEPS), null);
            }
            case "open_shop":
                return new Result(null, "shop");
            case "start_training":
                return new Result(null, "training");
            case "travel_dark": {
                game.audio.play("ui_switch", 0.6f, 0.8f);
                return new Result(null, "dark_lands");
            }
            default:
                return null;
        }
    }
}
