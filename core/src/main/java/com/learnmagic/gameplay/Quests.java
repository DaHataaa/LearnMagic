package com.learnmagic.gameplay;

import com.learnmagic.core.RunState;

import java.util.function.Predicate;

/**
 * Tiny data-driven quest registry for Hearthglen. A quest is a list of steps;
 * each step is either a dynamic predicate over the run state (orbs collected,
 * sigils forged...) or a story flag set by a dialogue action. All progress is
 * derived from the persistent run state, so nothing extra has to be synced.
 * The system is intentionally generic: temporary plots can be replaced without
 * touching the UI or the save format.
 */
public final class Quests {
    public static final String FIRST_STEPS = "first_steps";
    public static final String FLAG_FS_REPORT = "fs_report";

    public static final class Step {
        public final String id;
        public final String textKey;
        public final String hintKey;
        /** Dynamic completion check (null = flag only). */
        public final Predicate<RunState> done;

        Step(String id, String textKey, String hintKey, Predicate<RunState> done) {
            this.id = id;
            this.textKey = textKey;
            this.hintKey = hintKey;
            this.done = done;
        }
    }

    public static final class Def {
        public final String id;
        public final String titleKey;
        public final String summaryKey;
        public final String rewardKey;
        public final Step[] steps;

        Def(String id, String titleKey, String summaryKey, String rewardKey, Step... steps) {
            this.id = id;
            this.titleKey = titleKey;
            this.summaryKey = summaryKey;
            this.rewardKey = rewardKey;
            this.steps = steps;
        }
    }

    private static final Def[] ALL = {
            new Def(FIRST_STEPS,
                    "quest.first_steps.title",
                    "quest.first_steps.summary",
                    "quest.first_steps.reward",
                    new Step("fs_orbs", "quest.first_steps.step.fs_orbs", "quest.first_steps.hint.fs_orbs",
                            run -> run.totalOrbs() >= 3),
                    new Step("fs_sigil", "quest.first_steps.step.fs_sigil", "quest.first_steps.hint.fs_sigil",
                            run -> run.sigils != null && run.sigils.size() >= 1),
                    new Step(FLAG_FS_REPORT, "quest.first_steps.step.fs_report", "quest.first_steps.hint.fs_report",
                            null))
    };

    private Quests() {
    }

    public static Def[] all() {
        return ALL;
    }

    public static Def def(String id) {
        for (Def d : ALL) if (d.id.equals(id)) return d;
        return null;
    }

    /** Step is complete when its flag is set or its predicate holds. */
    public static boolean stepDone(RunState run, Step s) {
        if (run.hasFlag(s.id)) return true;
        return s.done != null && s.done.test(run);
    }

    public static int stepsDone(RunState run, Def q) {
        int n = 0;
        for (Step s : q.steps) if (stepDone(run, s)) n++;
        return n;
    }

    /** Number of steps that must be finished before the quest can be reported/turned in. */
    public static int requiredSteps(Def q) {
        return Math.max(0, q.steps.length - 1);
    }

    public static boolean readyToReport(RunState run, Def q) {
        for (int i = 0; i < requiredSteps(q); i++) if (!stepDone(run, q.steps[i])) return false;
        return true;
    }

    public static boolean isActive(RunState run, String id) {
        return run.questsActive.contains(id);
    }

    public static boolean isDone(RunState run, String id) {
        return run.questsDone.contains(id);
    }

    public static void start(RunState run, String id) {
        if (run.questsDone.contains(id) || run.questsActive.contains(id)) return;
        run.questsActive.add(id);
    }

    public static void complete(RunState run, String id) {
        run.questsActive.remove(id);
        if (!run.questsDone.contains(id)) run.questsDone.add(id);
    }

    /** Applies the quest reward to the run. Returns an i18n notice pair {speakerKey, textKey} or null. */
    public static String[] applyReward(RunState run, String id) {
        if (FIRST_STEPS.equals(id)) {
            run.powerOrbs += 1;
            return new String[]{"quest.rewardTitle", "quest.reward.first_steps"};
        }
        return null;
    }
}
