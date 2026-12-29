package com.learnmagic.core;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.learnmagic.gameplay.CoreTree;
import com.learnmagic.gameplay.RuneTree;
import com.learnmagic.gameplay.TreeDef;
import com.learnmagic.gameplay.WeaponTree;
import com.learnmagic.gameplay.SigilData;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/**
 * One playthrough ("заход"): elemental orbs, orbs of power, chosen element and the
 * last scene. One save = one run, no rollback: it is overwritten on important
 * events (portal travel, exit) and never offers older snapshots.
 */
public final class RunState {
    private static final String PATH = ".learnmagic/run.json";

    /** Elemental orb counts in data.elements order: fire, water, earth, air. */
    public int[] elementOrbs = new int[]{0, 0, 0, 0};
    public int powerOrbs;
    /** Dark (corrupted) orbs: dropped only in dark locations, otherwise crafted in the orb crucible. */
    public int darkOrbs;
    /** Chosen base element id (fixed for the run by the ritual of the element). */
    public String elementId = "fire";
    /** True once the ritual of the element (rune circle in the school) has been performed. */
    public boolean elementChosen;
    /**
     * Knowledge learned from teachers: spell and rune ids (see gameplay.Teaching / Loadout).
     * A fresh run knows nothing until the ritual awakens the bolt of the chosen element.
     */
    public ArrayList<String> learned = new ArrayList<>();
    /** Last scene: "town", "clearing" or "int_<room>". */
    public String savedAt = "town";
    /**
     * Hidden per-run seed for sigil rolls: the result of forging a form is
     * deterministic for this run (reloading can't reroll it), but the seed is
     * never shown, so the exact bonuses can't be predicted in advance.
     */
    public long runSeed;
    /** Sigils forged in this run (each form can be forged once; never reforged). */
    public ArrayList<SigilData> sigils = new ArrayList<>();
    /** Active / completed quest ids (see gameplay.Quests). */
    public ArrayList<String> questsActive = new ArrayList<>();
    public ArrayList<String> questsDone = new ArrayList<>();
    /** Generic story flags set by dialogues and world events. */
    public ArrayList<String> flags = new ArrayList<>();
    /** Interiors the hero has entered at least once ("shop", "forge", ...). */
    public ArrayList<String> visited = new ArrayList<>();
    /** Permanent-for-this-run bonuses bought in Marta's shop. */
    public int bonusMaxHp;
    public int bonusMaxMana;
    public int applesBought;
    public int breadsBought;
    /** Library chapters that have been read (see town.LibraryBook). */
    public ArrayList<String> knowledge = new ArrayList<>();
    /** Core Tree progress: node id -> bought levels (absent = 0), see gameplay.CoreTree. */
    public TreeMap<String, Integer> coreLevels = new TreeMap<>();
    /** Core Tree sigil sockets: socket node id -> sigil form id placed there. */
    public TreeMap<String, String> coreSockets = new TreeMap<>();
    /** Weapon Tree progress: node id -> bought levels (absent = 0), see gameplay.WeaponTree. */
    public TreeMap<String, Integer> weaponLevels = new TreeMap<>();
    /** Rune Tree progress: node id -> bought levels (absent = 0), see gameplay.RuneTree. */
    public TreeMap<String, Integer> runeLevels = new TreeMap<>();
    /**
     * Battle loadout: spell ids placed in slots 1-2 (see gameplay.Loadout). Empty / incomplete
     * lists are repaired from data order, so old saves simply keep the default loadout.
     */
    public ArrayList<String> spellSlots = new ArrayList<>();
    /** Battle loadout: rune ids placed in slots 3-4 (see gameplay.Loadout). */
    public ArrayList<String> runeSlots = new ArrayList<>();
    /** Equipped weapon id: "hands" (bare hands) at the start, other weapons live in the bag. */
    public String weaponId = "hands";
    /** Equipped armour per slot: head, body, legs, boots (null = empty), see gameplay.Items. */
    public String[] armor = new String[4];
    /** Small bag: item ids in pickup order (stackables repeat, at most 8 per kind). */
    public ArrayList<String> inventory = new ArrayList<>();

    /** True when a save file exists on disk (the main menu offers "Continue" only then). */
    public static boolean hasSave() {
        try {
            return Gdx.files.external(PATH).exists();
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Reads the saved run from disk as-is for the main menu (element, last scene) without
     * normalizing or saving anything; null when there is no save or it cannot be parsed.
     */
    public static RunState peekSaved() {
        try {
            FileHandle fh = Gdx.files.external(PATH);
            if (!fh.exists()) return null;
            return new Gson().fromJson(fh.readString("UTF-8"), RunState.class);
        } catch (Exception e) {
            return null;
        }
    }

    public static RunState loadOrNew(boolean fresh) {
        RunState r = null;
        if (!fresh) {
            try {
                FileHandle fh = Gdx.files.external(PATH);
                if (fh.exists()) {
                    r = new Gson().fromJson(fh.readString("UTF-8"), RunState.class);
                }
            } catch (Exception e) {
                Gdx.app.log("RunState", "Ignoring unreadable save: " + e.getMessage());
            }
        }
        if (r == null) r = new RunState();
        if (r.elementOrbs == null || r.elementOrbs.length < 4) r.elementOrbs = new int[]{0, 0, 0, 0};
        for (int i = 0; i < r.elementOrbs.length; i++) r.elementOrbs[i] = Math.max(0, r.elementOrbs[i]);
        r.powerOrbs = Math.max(0, r.powerOrbs);
        r.darkOrbs = Math.max(0, r.darkOrbs);
        if (r.elementId == null) r.elementId = "fire";
        if (r.learned == null) r.learned = new ArrayList<>();
        if (r.savedAt == null) r.savedAt = "town";
        if (r.sigils == null) r.sigils = new ArrayList<>();
        r.sigils.removeIf(s -> s == null || s.formId == null);
        for (SigilData s : r.sigils) {
            if (s.stats == null || s.stats.length < 5) s.stats = new int[]{0, 0, 0, 0, 0};
            if (s.glyph == null) s.glyph = new float[0];
        }
        if (r.runSeed == 0L) r.runSeed = new Random().nextLong() | 1L;
        if (r.questsActive == null) r.questsActive = new ArrayList<>();
        if (r.questsDone == null) r.questsDone = new ArrayList<>();
        if (r.flags == null) r.flags = new ArrayList<>();
        if (r.visited == null) r.visited = new ArrayList<>();
        if (r.knowledge == null) r.knowledge = new ArrayList<>();
        r.bonusMaxHp = Math.max(0, r.bonusMaxHp);
        r.bonusMaxMana = Math.max(0, r.bonusMaxMana);
        r.applesBought = Math.max(0, r.applesBought);
        r.breadsBought = Math.max(0, r.breadsBought);
        if (r.spellSlots == null) r.spellSlots = new ArrayList<>();
        if (r.runeSlots == null) r.runeSlots = new ArrayList<>();
        com.learnmagic.gameplay.Items.normalize(r);
        normalizeTree(r);
        return r;
    }

    /** Drops unknown / impossible tree entries from older or hand-edited saves. */
    private static void normalizeTree(RunState r) {
        if (r.coreLevels == null) r.coreLevels = new TreeMap<>();
        TreeDef.normalize(r.coreLevels, CoreTree.DEF);
        if (r.weaponLevels == null) r.weaponLevels = new TreeMap<>();
        TreeDef.normalize(r.weaponLevels, WeaponTree.DEF);
        if (r.runeLevels == null) r.runeLevels = new TreeMap<>();
        TreeDef.normalize(r.runeLevels, RuneTree.DEF);
        if (r.coreSockets == null) r.coreSockets = new TreeMap<>();
        Iterator<Map.Entry<String, String>> sit = r.coreSockets.entrySet().iterator();
        ArrayList<String> usedForms = new ArrayList<>();
        while (sit.hasNext()) {
            Map.Entry<String, String> e = sit.next();
            TreeDef.Node n = CoreTree.byId(e.getKey());
            String formId = e.getValue();
            boolean ok = n != null && n.socket && CoreTree.level(r, n.id) >= 1
                    && formId != null && !usedForms.contains(formId) && r.hasSigilForm(formId);
            if (!ok) {
                sit.remove();
            } else {
                usedForms.add(formId);
            }
        }
    }

    public void save() {
        try {
            FileHandle fh = Gdx.files.external(PATH);
            fh.parent().mkdirs();
            fh.writeString(new GsonBuilder().setPrettyPrinting().create().toJson(this), false, "UTF-8");
        } catch (Exception e) {
            Gdx.app.log("RunState", "Save failed: " + e.getMessage());
        }
    }

    /** Index (0..3) of the chosen element in {@code TreeDef.ELEMENTS} / data.elements order. */
    public int elementIndex() {
        for (int i = 0; i < TreeDef.ELEMENTS.length; i++) {
            if (TreeDef.ELEMENTS[i].equals(elementId)) return i;
        }
        return 0;
    }

    /** True when {@code elementId} is the hero's own (chosen) element. */
    public boolean isOwnElement(String elementId) {
        return elementId != null && elementId.equals(this.elementId);
    }

    /** Total number of elemental orbs collected in this run (any elements). */
    public int totalOrbs() {
        int n = 0;
        for (int v : elementOrbs) n += Math.max(0, v);
        return n;
    }

    public boolean hasFlag(String flag) {
        return flags != null && flags.contains(flag);
    }

    public void setFlag(String flag) {
        if (flags == null) flags = new ArrayList<>();
        if (!flags.contains(flag)) flags.add(flag);
    }

    public void visit(String interiorId) {
        if (visited == null) visited = new ArrayList<>();
        if (!visited.contains(interiorId)) visited.add(interiorId);
    }

    public boolean visited(String interiorId) {
        return visited != null && visited.contains(interiorId);
    }

    /**
     * Spends {@code count} elemental orbs of any elements, taking from the
     * largest stacks first. Returns false (and changes nothing) when there are
     * not enough orbs.
     */
    public boolean spendElementOrbs(int count) {
        if (count <= 0) return true;
        if (totalOrbs() < count) return false;
        for (int left = count; left > 0; left--) {
            int best = 0;
            for (int i = 1; i < elementOrbs.length; i++) {
                if (elementOrbs[i] > elementOrbs[best]) best = i;
            }
            if (elementOrbs[best] <= 0) return false;
            elementOrbs[best]--;
        }
        return true;
    }

    public boolean learned(String chapterId) {
        return knowledge != null && knowledge.contains(chapterId);
    }

    public void learn(String chapterId) {
        if (knowledge == null) knowledge = new ArrayList<>();
        if (!knowledge.contains(chapterId)) knowledge.add(chapterId);
    }

    /** True when the form has already been forged in this run (forging is one-shot). */
    public boolean hasSigilForm(String formId) {
        for (SigilData s : sigils) if (formId.equals(s.formId)) return true;
        return false;
    }

    public void clearOrbs() {
        for (int i = 0; i < elementOrbs.length; i++) elementOrbs[i] = 0;
        powerOrbs = 0;
        darkOrbs = 0;
    }
}
